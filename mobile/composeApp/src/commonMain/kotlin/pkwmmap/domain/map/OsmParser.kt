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
    private class ParseState {
        val nodes = HashMap<Long, GeoPoint>()
        val ways = ArrayList<OsmWay>()
        var bounds: GeoBounds? = null
        var wayId = 0L
        var wayRefs: ArrayList<Long>? = null
        var wayTags: HashMap<String, String>? = null
    }

    fun parse(xml: String): OsmData {
        val state = ParseState()
        var i = 0
        val n = xml.length
        while (i < n) {
            val lt = xml.indexOf('<', i)
            val gt = if (lt >= 0) xml.indexOf('>', lt) else -1
            if (lt < 0 || gt < 0) break
            i = gt + 1
            processTag(xml, lt, gt, state)
        }

        val resolvedBounds = state.bounds ?: boundsOf(state.nodes.values)
        return OsmData(resolvedBounds, state.ways)
    }

    private fun processTag(
        xml: String,
        lt: Int,
        gt: Int,
        state: ParseState
    ) {
        val first = xml[lt + 1]
        when {
            first == '?' || first == '!' -> Unit
            first == '/' -> handleClosingTag(xml, lt, state)
            else -> handleOpeningTag(xml, lt, gt, state)
        }
    }

    private fun handleClosingTag(
        xml: String,
        lt: Int,
        state: ParseState
    ) {
        if (!xml.startsWith("/way", lt + 1)) return
        val refs = state.wayRefs
        val tags = state.wayTags
        if (refs != null && tags != null) {
            val pts = refs.mapNotNull { state.nodes[it] }
            if (pts.size >= 2) state.ways += OsmWay(state.wayId, pts, tags)
        }
        state.wayRefs = null
        state.wayTags = null
    }

    private fun handleOpeningTag(
        xml: String,
        lt: Int,
        gt: Int,
        state: ParseState
    ) {
        var nameEnd = lt + 1
        while (nameEnd < gt && !xml[nameEnd].isWhitespace() && xml[nameEnd] != '/') nameEnd++
        val name = xml.substring(lt + 1, nameEnd)
        val selfClosing = xml[gt - 1] == '/'
        val attrs = parseAttributes(xml, nameEnd, if (selfClosing) gt - 1 else gt)

        when (name) {
            "bounds" ->
                state.bounds =
                    GeoBounds(
                        minLat = attrs.getValue("minlat").toDouble(),
                        minLon = attrs.getValue("minlon").toDouble(),
                        maxLat = attrs.getValue("maxlat").toDouble(),
                        maxLon = attrs.getValue("maxlon").toDouble(),
                    )
            "node" -> {
                val lat = attrs["lat"]
                val lon = attrs["lon"]
                if (lat != null && lon != null) {
                    state.nodes[attrs.getValue("id").toLong()] = GeoPoint(lat.toDouble(), lon.toDouble())
                }
            }
            "way" ->
                if (!selfClosing) {
                    state.wayId = attrs.getValue("id").toLong()
                    state.wayRefs = ArrayList()
                    state.wayTags = HashMap()
                }
            "nd" -> state.wayRefs?.add(attrs.getValue("ref").toLong())
            "tag" -> state.wayTags?.put(attrs.getValue("k"), attrs.getValue("v"))
        }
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

    private fun parseAttributes(
        s: String,
        from: Int,
        to: Int
    ): Map<String, String> {
        val result = HashMap<String, String>(8)
        var p = from
        while (p in 0 until to) {
            p = readNextAttribute(s, p, to, result)
        }
        return result
    }

    private fun readNextAttribute(
        s: String,
        start: Int,
        to: Int,
        result: MutableMap<String, String>
    ): Int {
        var p = start
        while (p < to && s[p].isWhitespace()) p++
        val keyStart = p
        while (p < to && s[p] != '=' && !s[p].isWhitespace()) p++
        if (p >= to) return -1
        val key = s.substring(keyStart, p)
        while (p < to && (s[p] == '=' || s[p].isWhitespace())) p++
        if (p >= to) return -1
        val quote = s[p]
        if (quote != '"' && quote != '\'') return -1
        val valueStart = p + 1
        val valueEnd = s.indexOf(quote, valueStart)
        if (valueEnd < 0 || valueEnd > to) return -1
        result[key] = unescape(s.substring(valueStart, valueEnd))
        return valueEnd + 1
    }

    private fun unescape(v: String): String {
        if (v.indexOf('&') < 0) return v
        return v
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }
}
