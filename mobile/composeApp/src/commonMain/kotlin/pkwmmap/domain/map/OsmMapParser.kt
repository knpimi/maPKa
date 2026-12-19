package pkwmmap.domain.map

import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.OsmArea
import pkwmmap.domain.model.OsmAreaKind
import pkwmmap.domain.model.OsmBounds
import pkwmmap.domain.model.OsmBuilding
import pkwmmap.domain.model.OsmMapData
import pkwmmap.domain.model.OsmRoad

/**
 * Pure Kotlin OpenStreetMap XML parser supporting `<bounds>`, `<node>`, and `<way>` elements.
 * Designed for KMP `commonMain` without JVM/Android XML dependencies.
 */
object OsmMapParser {
    private val campusBuildingCodeMap =
        mapOf(
            "bud. a" to "a",
            "bud. b" to "b",
            "bud. c" to "c",
            "bud. d" to "d",
            "hala lab. e" to "e",
            "bud. e" to "e",
            "bud. f" to "f",
            "bud. g" to "g",
            "hala sport. h" to "h",
            "bud. j" to "j",
            "bud. k" to "k",
            "bud. l" to "l",
            "bud. m" to "m",
            "bud. o" to "o",
            "bud. t" to "t"
        )

    fun parse(xml: String): OsmMapData {
        val state = ParseAccumulator()
        var index = 0
        val length = xml.length

        while (index < length) {
            val ltIndex = xml.indexOf('<', index)
            if (ltIndex < 0) break
            index = processElement(xml, ltIndex, state)
        }

        val resolvedBounds = state.bounds ?: computeBoundsFromNodes(state.nodes.values)
        return OsmMapData(
            bounds = resolvedBounds,
            buildings = state.buildings,
            roads = state.roads,
            areas = state.areas
        )
    }

    private fun processElement(
        xml: String,
        ltIndex: Int,
        state: ParseAccumulator
    ): Int {
        if (ltIndex + 1 >= xml.length) return xml.length
        val nextChar = xml[ltIndex + 1]
        if (nextChar == '?' || nextChar == '!') {
            val endTag = xml.indexOf('>', ltIndex + 2)
            return if (endTag < 0) xml.length else endTag + 1
        }

        val gtIndex = findTagEnd(xml, ltIndex + 1)
        if (gtIndex < 0) return xml.length

        val tagContent = xml.substring(ltIndex + 1, gtIndex).trim()
        val isSelfClosing = tagContent.endsWith("/")
        val cleanTag = if (isSelfClosing) tagContent.dropLast(1).trim() else tagContent

        handleCleanTag(cleanTag, isSelfClosing, state)
        return gtIndex + 1
    }

    private fun handleCleanTag(
        cleanTag: String,
        isSelfClosing: Boolean,
        state: ParseAccumulator
    ) {
        when {
            cleanTag.startsWith("/way") -> state.finishWay()
            cleanTag.startsWith("bounds") -> state.bounds = parseBounds(cleanTag)
            cleanTag.startsWith("node") ->
                parseNode(cleanTag)?.let { (id, point) ->
                    state.nodes[id] = point
                }
            cleanTag.startsWith("way") -> {
                val wayId = readAttribute(cleanTag, "id")?.toLongOrNull()
                if (wayId != null && !isSelfClosing) {
                    state.startWay(wayId)
                }
            }
            cleanTag.startsWith("nd") && state.currentWayId != null -> {
                readAttribute(cleanTag, "ref")?.toLongOrNull()?.let { ref ->
                    state.currentWayRefs.add(ref)
                }
            }
            cleanTag.startsWith("tag") && state.currentWayId != null -> {
                val key = readAttribute(cleanTag, "k")
                val value = readAttribute(cleanTag, "v")
                if (key != null && value != null) {
                    state.currentWayTags[key] = value
                }
            }
        }
    }

    private fun findTagEnd(
        xml: String,
        start: Int
    ): Int {
        var inSingleQuote = false
        var inDoubleQuote = false
        for (i in start until xml.length) {
            when (xml[i]) {
                '\'' -> if (!inDoubleQuote) inSingleQuote = !inSingleQuote
                '"' -> if (!inSingleQuote) inDoubleQuote = !inDoubleQuote
                '>' -> if (!inSingleQuote && !inDoubleQuote) return i
            }
        }
        return -1
    }

    private fun parseBounds(tag: String): OsmBounds? {
        val minLat = readAttribute(tag, "minlat")?.toDoubleOrNull() ?: return null
        val minLon = readAttribute(tag, "minlon")?.toDoubleOrNull() ?: return null
        val maxLat = readAttribute(tag, "maxlat")?.toDoubleOrNull() ?: return null
        val maxLon = readAttribute(tag, "maxlon")?.toDoubleOrNull() ?: return null
        return OsmBounds(minLat = minLat, minLon = minLon, maxLat = maxLat, maxLon = maxLon)
    }

    private fun parseNode(tag: String): Pair<Long, GeoPoint>? {
        val id = readAttribute(tag, "id")?.toLongOrNull() ?: return null
        val lat = readAttribute(tag, "lat")?.toDoubleOrNull() ?: return null
        val lon = readAttribute(tag, "lon")?.toDoubleOrNull() ?: return null
        return id to GeoPoint(lat = lat, lon = lon)
    }

    private class AttrScan(
        val name: String?,
        val value: String?,
        val nextIndex: Int
    )

    private fun readAttribute(
        tag: String,
        attrName: String
    ): String? {
        var i = 0
        val len = tag.length
        while (i in 0 until len) {
            val scan = scanNextAttribute(tag, i, len)
            if (scan.name == attrName && scan.value != null) {
                return unescapeXml(scan.value)
            }
            i = scan.nextIndex
        }
        return null
    }

    private fun scanNextAttribute(
        tag: String,
        start: Int,
        len: Int
    ): AttrScan {
        var i = start
        while (i < len && !tag[i].isWhitespace()) i++
        while (i < len && tag[i].isWhitespace()) i++
        if (i >= len) return AttrScan(null, null, -1)

        val eqIdx = tag.indexOf('=', i)
        if (eqIdx < 0) return AttrScan(null, null, -1)
        val name = tag.substring(i, eqIdx).trim()
        var valStart = eqIdx + 1
        while (valStart < len && tag[valStart].isWhitespace()) valStart++
        if (valStart >= len) return AttrScan(null, null, -1)

        val quote = tag[valStart]
        if (quote != '"' && quote != '\'') return AttrScan(null, null, valStart + 1)
        val valEnd = tag.indexOf(quote, valStart + 1)
        if (valEnd < 0) return AttrScan(null, null, -1)
        return AttrScan(name, tag.substring(valStart + 1, valEnd), valEnd + 1)
    }

    private fun unescapeXml(raw: String): String {
        if ('&' !in raw) return raw
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    private fun computeBoundsFromNodes(points: Collection<GeoPoint>): OsmBounds {
        if (points.isEmpty()) {
            return OsmBounds(minLat = 50.0735, minLon = 19.9917, maxLat = 50.0783, maxLon = 20.0045)
        }
        var minLat = Double.POSITIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (p in points) {
            if (p.lat < minLat) minLat = p.lat
            if (p.lon < minLon) minLon = p.lon
            if (p.lat > maxLat) maxLat = p.lat
            if (p.lon > maxLon) maxLon = p.lon
        }
        return OsmBounds(minLat = minLat, minLon = minLon, maxLat = maxLat, maxLon = maxLon)
    }

    internal fun resolveCampusCode(name: String?): String? {
        val normalized = name?.trim()?.lowercase() ?: return null
        return campusBuildingCodeMap[normalized]
    }

    private class ParseAccumulator {
        var bounds: OsmBounds? = null
        val nodes = HashMap<Long, GeoPoint>(8192)
        val buildings = mutableListOf<OsmBuilding>()
        val roads = mutableListOf<OsmRoad>()
        val areas = mutableListOf<OsmArea>()

        var currentWayId: Long? = null
        val currentWayRefs = mutableListOf<Long>()
        val currentWayTags = mutableMapOf<String, String>()

        fun startWay(id: Long) {
            currentWayId = id
            currentWayRefs.clear()
            currentWayTags.clear()
        }

        fun finishWay() {
            val wayId = currentWayId ?: return
            currentWayId = null
            if (currentWayRefs.size < 2 || currentWayTags.isEmpty()) return

            val points = currentWayRefs.mapNotNull { nodes[it] }
            if (points.size < 2) return

            val buildingTag = currentWayTags["building"]
            if (buildingTag != null && buildingTag != "no" && points.size >= 3) {
                buildings.add(buildOsmBuilding(wayId, buildingTag, currentWayTags, points))
                return
            }

            val highwayTag = currentWayTags["highway"]
            if (highwayTag != null) {
                roads.add(
                    OsmRoad(
                        id = wayId,
                        highwayType = highwayTag,
                        name = currentWayTags["name"],
                        points = points
                    )
                )
                return
            }

            if (points.size >= 3) {
                classifyAreaKind(currentWayTags)?.let { kind ->
                    areas.add(
                        OsmArea(
                            id = wayId,
                            kind = kind,
                            name = currentWayTags["name"],
                            polygon = points
                        )
                    )
                }
            }
        }

        private fun buildOsmBuilding(
            wayId: Long,
            buildingType: String,
            tags: Map<String, String>,
            points: List<GeoPoint>
        ): OsmBuilding {
            val cleanPolygon =
                if (points.first() == points.last() && points.size > 3) {
                    points.dropLast(1)
                } else {
                    points
                }
            val bounds = computePolygonBounds(cleanPolygon)
            val centroid = computeCentroid(cleanPolygon)
            val name = tags["name"]
            return OsmBuilding(
                id = wayId,
                name = name,
                buildingType = buildingType,
                levels = tags["building:levels"]?.toIntOrNull(),
                minLevel = tags["building:min_level"]?.toIntOrNull(),
                campusCode = resolveCampusCode(name),
                polygon = cleanPolygon,
                centroid = centroid,
                bounds = bounds
            )
        }

        private fun classifyAreaKind(tags: Map<String, String>): OsmAreaKind? {
            val amenity = tags["amenity"]
            val landuse = tags["landuse"]
            val leisure = tags["leisure"]
            val natural = tags["natural"]
            return when {
                amenity == "university" -> OsmAreaKind.CAMPUS
                amenity == "parking" -> OsmAreaKind.PARKING
                landuse == "forest" || natural == "wood" -> OsmAreaKind.FOREST
                leisure == "park" -> OsmAreaKind.PARK
                landuse == "grass" || landuse == "meadow" || natural == "grassland" -> OsmAreaKind.GRASS
                else -> null
            }
        }

        private fun computePolygonBounds(polygon: List<GeoPoint>): OsmBounds {
            var minLat = Double.POSITIVE_INFINITY
            var minLon = Double.POSITIVE_INFINITY
            var maxLat = Double.NEGATIVE_INFINITY
            var maxLon = Double.NEGATIVE_INFINITY
            for (p in polygon) {
                if (p.lat < minLat) minLat = p.lat
                if (p.lon < minLon) minLon = p.lon
                if (p.lat > maxLat) maxLat = p.lat
                if (p.lon > maxLon) maxLon = p.lon
            }
            return OsmBounds(minLat = minLat, minLon = minLon, maxLat = maxLat, maxLon = maxLon)
        }

        private fun computeCentroid(polygon: List<GeoPoint>): GeoPoint {
            val count = polygon.size.coerceAtLeast(1)
            val sumLat = polygon.sumOf { it.lat }
            val sumLon = polygon.sumOf { it.lon }
            return GeoPoint(lat = sumLat / count, lon = sumLon / count)
        }
    }
}
