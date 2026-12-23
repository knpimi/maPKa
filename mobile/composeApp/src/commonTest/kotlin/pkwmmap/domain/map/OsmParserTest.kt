package pkwmmap.domain.map

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OsmParserTest {
    private val xml =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <osm version="0.6">
         <bounds minlat="50.0" minlon="20.0" maxlat="50.1" maxlon="20.1"/>
         <node id="1" lat="50.01" lon="20.01"/>
         <node id="2" lat="50.01" lon="20.02"/>
         <node id="3" lat="50.02" lon="20.02"/>
         <node id="4" lat="50.02" lon="20.01"/>
         <way id="10" visible="true">
          <nd ref="1"/><nd ref="2"/><nd ref="3"/><nd ref="4"/><nd ref="1"/>
          <tag k="building" v="university"/>
          <tag k="name" v="A &amp; B"/>
         </way>
         <relation id="99"><member type="way" ref="10" role="outer"/><tag k="type" v="multipolygon"/></relation>
        </osm>
        """.trimIndent()

    @Test
    fun parsesBoundsWaysAndTags() {
        val data = OsmParser.parse(xml)
        assertEquals(50.0, data.bounds.minLat)
        assertEquals(20.1, data.bounds.maxLon)
        val way = data.ways.single()
        assertEquals(5, way.points.size)
        assertTrue(way.isClosed)
        assertEquals("A & B", way.tags["name"])
        assertEquals(2, way.tags.size, "relation tags must not leak into the way")
    }

    @Test
    fun buildsBuildingFeature() {
        val scene = MapSceneBuilder.build(OsmParser.parse(xml))
        assertEquals(FeatureKind.Building, scene.features.single().kind)
    }

    @Test
    fun mercatorOriginAndMonotonic() {
        assertEquals(0.0, WebMercator.x(0.0))
        assertTrue(abs(WebMercator.y(0.0)) < 1e-9)
        assertTrue(WebMercator.y(50.1) > WebMercator.y(50.0))
        // 1 degree of longitude at the equator is ~111.32 km.
        assertTrue(abs(WebMercator.x(1.0) - 111319.49) < 1.0)
        assertNotNull(WebMercator.project(pkwmmap.domain.model.GeoPoint(50.0, 20.0)))
    }
}
