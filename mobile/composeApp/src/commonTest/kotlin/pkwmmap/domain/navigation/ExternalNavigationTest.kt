package pkwmmap.domain.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pkwmmap.domain.map.OsmMapParser
import pkwmmap.domain.map.OsmParser
import pkwmmap.domain.model.GeoBounds
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.OsmBounds

class ExternalNavigationTest {
    private val sampleOsm =
        """
        <osm version="0.6">
         <bounds minlat="50.0735" minlon="19.9917" maxlat="50.0782" maxlon="20.0044"/>
         <node id="1" lat="50.0746494" lon="19.9976050"/>
         <node id="2" lat="50.0746629" lon="19.9978211"/>
         <node id="3" lat="50.0755253" lon="19.9976906"/>
         <node id="4" lat="50.0755118" lon="19.9974745"/>
         <way id="101318626">
          <nd ref="1"/><nd ref="2"/><nd ref="3"/><nd ref="4"/><nd ref="1"/>
          <tag k="building" v="university"/>
          <tag k="name" v="Bud. A"/>
         </way>
        </osm>
        """.trimIndent()

    @Test
    fun `southOfBuildingA computes point south of Bud A from both parsers`() {
        val mapData = OsmMapParser.parse(sampleOsm)
        val osmData = OsmParser.parse(sampleOsm)
        val buildingA = mapData.buildings.first()

        val arrivalFromBuildings = CampusArrivalPoint.southOfBuildingA(mapData.buildings)
        val arrivalFromOsmData = CampusArrivalPoint.southOfBuildingA(osmData)

        assertTrue(arrivalFromBuildings.lat < buildingA.bounds.minLat)
        assertTrue(mapData.bounds.contains(arrivalFromBuildings))
        assertEquals(arrivalFromBuildings.lat, arrivalFromOsmData.lat, 1e-6)
        assertEquals(arrivalFromBuildings.lon, arrivalFromOsmData.lon, 1e-6)
    }

    @Test
    fun `southOfBuildingA falls back when Bud A is missing`() {
        assertEquals(
            CampusArrivalPoint.FALLBACK_SOUTH_OF_BUILDING_A,
            CampusArrivalPoint.southOfBuildingA(emptyList()),
        )
    }

    @Test
    fun `out of bounds policy detects points outside GeoBounds and OsmBounds`() {
        val geoBounds = GeoBounds(minLat = 50.0735, minLon = 19.9917, maxLat = 50.0782, maxLon = 20.0044)
        val osmBounds = OsmBounds(minLat = 50.0735, minLon = 19.9917, maxLat = 50.0782, maxLon = 20.0044)
        val inside = GeoPoint(lat = 50.0750, lon = 19.9976)
        val outside = GeoPoint(lat = 50.0670, lon = 19.9450)

        assertFalse(OutOfBoundsNavigationPolicy.isOutOfBounds(inside, geoBounds))
        assertFalse(OutOfBoundsNavigationPolicy.isOutOfBounds(inside, osmBounds))
        assertTrue(OutOfBoundsNavigationPolicy.isOutOfBounds(outside, geoBounds))
        assertTrue(OutOfBoundsNavigationPolicy.isOutOfBounds(outside, osmBounds))
    }

    @Test
    fun `builds provider URLs with GPS departure and south-of-Bud-A arrival`() {
        val departure = GeoPoint(lat = 50.067123, lon = 19.944987)
        val arrival = GeoPoint(lat = 50.074500, lon = 19.997650)

        val googleUrl = ExternalNavigationUrlBuilder.buildUrl(ExternalNavigationProvider.GOOGLE_MAPS, departure, arrival)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=50.067123,19.944987&destination=50.074500,19.997650",
            googleUrl,
        )

        val jakdojadeUrl = ExternalNavigationUrlBuilder.buildUrl(ExternalNavigationProvider.JAKDOJADE, departure, arrival)
        assertEquals(
            "https://jakdojade.pl/krakow/Moja%20lokalizacja/Budynek%20A%20PK" +
                "?fc=50.067123:19.944987&tc=50.074500:19.997650" +
                "&ft=COORDINATE&tt=COORDINATE" +
                "&fn=Moja%20lokalizacja&tn=Budynek%20A%20PK",
            jakdojadeUrl,
        )

        val appleUrl = ExternalNavigationUrlBuilder.buildUrl(ExternalNavigationProvider.APPLE_MAPS, departure, arrival)
        assertEquals(
            "https://maps.apple.com/?saddr=50.067123,19.944987&daddr=50.074500,19.997650",
            appleUrl,
        )

        val wazeUrl = ExternalNavigationUrlBuilder.buildUrl(ExternalNavigationProvider.WAZE, departure, arrival)
        assertEquals(
            "https://www.waze.com/ul?ll=50.074500%2C19.997650&from=50.067123%2C19.944987&navigate=yes",
            wazeUrl,
        )

        val osmUrl = ExternalNavigationUrlBuilder.buildUrl(ExternalNavigationProvider.OPENSTREETMAP, departure, arrival)
        assertEquals(
            "https://www.openstreetmap.org/directions?route=50.067123%2C19.944987%3B50.074500%2C19.997650",
            osmUrl,
        )

        assertTrue(ExternalNavigationProvider.JAKDOJADE.preferBrowser)
        assertFalse(ExternalNavigationProvider.GOOGLE_MAPS.preferBrowser)
    }
}
