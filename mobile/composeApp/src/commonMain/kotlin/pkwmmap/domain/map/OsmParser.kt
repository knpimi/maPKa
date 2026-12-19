package pkwmmap.domain.map

import pkwmmap.domain.model.GeoBounds
import pkwmmap.domain.model.GeoPoint

/**
 * Minimal, dependency-free parser for OSM XML 0.6 files (the format of `map.osm`).
 *
 * It reads `<bounds>`, `<node>` coordinates and `<way>` geometry with tags.
 * Relations are skipped (their tags must not leak into the surrounding ways).
 */
object OsmParser {

    fun parse(xml: String): OsmData {
        val nodes = HashMap<Long, GeoPoint>()
        val ways = ArrayList<OsmWay>()
        var bounds: GeoBounds? = null

        var wayId = 0L
        var wayRefs: ArrayList<Long>? = null
        var wayTags: HashMap<String, String>? = null

        var i = 0
        val n = xml.length
        while (i < n) {
            val lt = xml.indexOf('<', i)
            if (lt < 0) break
            val gt = xml.indexOf('>', lt)
            if (gt < 0) break
            i = gt + 1

            val first = xml[lt + 1]
            if (first == '?' || first == '!') continue

            if (first == '/') {
                if (xml.startsWith("/way", lt + 1)) {
                    val refs = wayRefs
                    val tags = wayTags
                    if (refs != null && tags != null) {
                        val pts = refs.mapNotNull { nodes[it] }
                        if (pts.size >= 2) ways += OsmWay(wayId, pts, tags)
                    }
                    wayRefs = null
                    wayTags = null
                }
                continue
            }

            var nameEnd = lt + 1
            while (nameEnd < gt && !xml[nameEnd].isWhitespace() && xml[nameEnd] != '/') nameEnd++
            val name = xml.substring(lt + 1, nameEnd)
            val selfClosing = xml[gt - 1] == '/'
            val attrs = parseAttributes(xml, nameEnd, if (selfClosing) gt - 1 else gt)

            when (name) {
                "bounds" -> bounds = GeoBounds(
                    minLat = attrs.getValue("minlat").toDouble(),
                    minLon = attrs.getValue("minlon").toDouble(),
                    maxLat = attrs.getValue("maxlat").toDouble(),
                    maxLon = attrs.getValue("maxlon").toDouble(),
                )
                "node" -> {
                    val lat = attrs["lat"]
                    val lon = attrs["lon"]
                    if (lat != null && lon != null) {
                        nodes[attrs.getValue("id").toLong()] = GeoPoint(lat.toDouble(), lon.toDouble())
                    }
                }
                "way" -> if (!selfClosing) {
                    wayId = attrs.getValue("id").toLong()
                    wayRefs = ArrayList()
                    wayTags = HashMap()
                }
                "nd" -> wayRefs?.add(attrs.getValue("ref").toLong())
                "tag" -> wayTags?.put(attrs.getValue("k"), attrs.getValue("v"))
            }
        }

        val resolvedBounds = bounds ?: boundsOf(nodes.values)
        return OsmData(resolvedBounds, ways)
    }

    private fun boundsOf(points: Collection<GeoPoint>): GeoBounds {
        require(points.isNotEmpty()) { "OSM file contains no nodes and no <bounds>" }
        return GeoBounds(
            minLat = points.minOf { it.lat },
            minLon = points.minOf { it.lon },
            maxLat = points.maxOf { it.lat },
            maxLon = points.maxOf { it.lon },
        )
    }

    private fun parseAttributes(s: String, from: Int, to: Int): Map<String, String> {
        val result = HashMap<String, String>(8)
        var p = from
        while (p < to) {
            while (p < to && s[p].isWhitespace()) p++
            val keyStart = p
            while (p < to && s[p] != '=' && !s[p].isWhitespace()) p++
            if (p >= to) break
            val key = s.substring(keyStart, p)
            while (p < to && (s[p] == '=' || s[p].isWhitespace())) p++
            if (p >= to) break
            val quote = s[p]
            if (quote != '"' && quote != '\'') break
            val valueStart = p + 1
            val valueEnd = s.indexOf(quote, valueStart)
            if (valueEnd < 0 || valueEnd > to) break
            result[key] = unescape(s.substring(valueStart, valueEnd))
            p = valueEnd + 1
        }
        return result
    }

    private fun unescape(v: String): String {
        if (v.indexOf('&') < 0) return v
        return v.replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }
}
