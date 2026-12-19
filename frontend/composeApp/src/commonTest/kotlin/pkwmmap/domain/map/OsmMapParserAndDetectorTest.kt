package pkwmmap.domain.map

import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.MapDisplayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OsmMapParserAndDetectorTest {
    private val sampleOsmXml =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <osm version="0.6">
         <bounds minlat="50.0740" minlon="19.9940" maxlat="50.0765" maxlon="19.9990"/>
         <node id="1" lat="50.0750" lon="19.9970"/>
         <node id="2" lat="50.0750" lon="19.9980"/>
         <node id="3" lat="50.0755" lon="19.9980"/>
         <node id="4" lat="50.0755" lon="19.9970"/>
         <node id="5" lat="50.0745" lon="19.9950"/>
         <node id="6" lat="50.0745" lon="19.9956"/>
         <node id="7" lat="50.0749" lon="19.9956"/>
         <node id="8" lat="50.0749" lon="19.9950"/>
         <node id="9" lat="50.0746" lon="19.9960"/>
         <node id="10" lat="50.0746" lon="19.9964"/>
         <node id="11" lat="50.0748" lon="19.9964"/>
         <node id="12" lat="50.0748" lon="19.9960"/>
         <node id="13" lat="50.0742" lon="19.9945"/>
         <node id="14" lat="50.0760" lon="19.9985"/>
         <way id="101318626">
          <nd ref="1"/><nd ref="2"/><nd ref="3"/><nd ref="4"/><nd ref="1"/>
          <tag k="building" v="university"/>
          <tag k="building:levels" v="7"/>
          <tag k="name" v="Bud. A"/>
         </way>
         <way id="200">
          <nd ref="5"/><nd ref="6"/><nd ref="7"/><nd ref="8"/><nd ref="5"/>
          <tag k="building" v="yes"/>
         </way>
         <way id="201">
          <nd ref="9"/><nd ref="10"/><nd ref="11"/><nd ref="12"/><nd ref="9"/>
          <tag k="building" v="university"/>
          <tag k="building:min_level" v="1"/>
         </way>
         <way id="300">
          <nd ref="13"/><nd ref="14"/>
          <tag k="highway" v="footway"/>
         </way>
        </osm>
        """.trimIndent()

    @Test
    fun `parses buildings roads and campus codes from OSM XML`() {
        val data = OsmMapParser.parse(sampleOsmXml)

        assertEquals(3, data.buildings.size)
        assertEquals(1, data.roads.size)

        val budA = data.buildings.first { it.id == 101318626L }
        assertEquals("Bud. A", budA.displayName)
        assertEquals("a", budA.campusCode)
        assertEquals(7, budA.levels)
        assertFalse(budA.isElevatedOnly)

        val unnamed = data.buildings.first { it.id == 200L }
        assertEquals("Budynek #200", unnamed.displayName)
        assertNull(unnamed.campusCode)

        val skybridge = data.buildings.first { it.id == 201L }
        assertTrue(skybridge.isElevatedOnly)
    }

    @Test
    fun `switches mode to IndoorBuildingPlan inside named or unnamed building and back to OutdoorOsm outside`() {
        val data = OsmMapParser.parse(sampleOsmXml)

        val insideBudA = GeoPoint(lat = 50.07525, lon = 19.99750)
        val budAMode = OsmBuildingDetector.resolveMapMode(insideBudA, data.buildings)
        assertIs<MapDisplayMode.IndoorBuildingPlan>(budAMode)
        assertEquals("Bud. A", budAMode.building.displayName)

        val insideUnnamed = GeoPoint(lat = 50.07470, lon = 19.99530)
        val unnamedMode = OsmBuildingDetector.resolveMapMode(insideUnnamed, data.buildings)
        assertIs<MapDisplayMode.IndoorBuildingPlan>(unnamedMode)
        assertEquals(200L, unnamedMode.building.id)

        val outdoors = GeoPoint(lat = 50.07620, lon = 19.99850)
        assertIs<MapDisplayMode.OutdoorOsm>(
            OsmBuildingDetector.resolveMapMode(outdoors, data.buildings)
        )
    }

    @Test
    fun `ignores elevated skybridges at ground level unless includeElevated is enabled`() {
        val data = OsmMapParser.parse(sampleOsmXml)
        val underSkybridge = GeoPoint(lat = 50.07470, lon = 19.99620)

        assertIs<MapDisplayMode.OutdoorOsm>(
            OsmBuildingDetector.resolveMapMode(underSkybridge, data.buildings, includeElevated = false)
        )
        assertIs<MapDisplayMode.IndoorBuildingPlan>(
            OsmBuildingDetector.resolveMapMode(underSkybridge, data.buildings, includeElevated = true)
        )
    }

    @Test
    fun `pointJustOutside lands outside building polygon`() {
        val data = OsmMapParser.parse(sampleOsmXml)
        val budA = data.buildings.first { it.id == 101318626L }

        val outside = OsmBuildingDetector.pointJustOutside(budA, data.buildings)
        assertNull(OsmBuildingDetector.findBuildingAt(outside, data.buildings))
    }
}
