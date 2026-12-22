package pkwmmap.domain.map

import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.navigation.CampusArrivalPoint
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Sanity check against the real bundled `map.osm` (unit tests run in the module directory). */
class BundledMapTest {
    @Test
    fun bundledMapParsesAndHasContent() {
        val file = File("src/commonMain/composeResources/files/map.osm")
        assertTrue(file.exists(), "map.osm not found at ${file.absolutePath}")
        val data = OsmParser.parse(file.readText())
        val scene = MapSceneBuilder.build(data)
        println("ways=${data.ways.size} features=${scene.features.size} bounds=${data.bounds}")
        assertTrue(data.ways.size > 900)
        assertTrue(scene.features.count { it.kind == FeatureKind.Building } > 50)
        assertTrue(scene.features.any { it.kind == FeatureKind.RoadMinor })
        // Campus of PK WM, Krakow.
        assertTrue(data.bounds.contains(GeoPoint(50.0759, 19.998)))

        // Arrival point for external navigation is inside map.osm bounds and south of Building A.
        val parsed = OsmMapParser.parse(file.readText())
        val buildingA = parsed.buildings.first { it.campusCode == "a" }
        val arrival = CampusArrivalPoint.southOfBuildingA(parsed.buildings)
        assertTrue(parsed.bounds.contains(arrival))
        assertTrue(arrival.lat < buildingA.bounds.minLat)
        assertTrue(data.bounds.contains(scene.arrivalPoint))
        assertTrue(scene.arrivalPoint.lat < buildingA.bounds.minLat)
    }
}
