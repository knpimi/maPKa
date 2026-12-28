package pkwmmap.ui.map

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import pkwmmap.data.repository.OsmMapSource
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.LocationSourceMode
import pkwmmap.domain.model.MapDisplayMode
import pkwmmap.platform.location.LocationTracker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CampusMapControllerTest {
    private val sampleOsm =
        """
        <osm version="0.6">
         <bounds minlat="50.0740" minlon="19.9960" maxlat="50.0760" maxlon="19.9990"/>
         <node id="1" lat="50.0749" lon="19.9974"/>
         <node id="2" lat="50.0749" lon="19.9979"/>
         <node id="3" lat="50.0752" lon="19.9979"/>
         <node id="4" lat="50.0752" lon="19.9974"/>
         <way id="101318626">
          <nd ref="1"/><nd ref="2"/><nd ref="3"/><nd ref="4"/><nd ref="1"/>
          <tag k="building" v="university"/>
          <tag k="name" v="Bud. A"/>
         </way>
        </osm>
        """.trimIndent()

    private class FakeOsmMapSource(
        private val xml: String
    ) : OsmMapSource {
        override suspend fun loadOsmXml(): String = xml
    }

    private class FakeLocationTracker(
        private val permitted: Boolean = true
    ) : LocationTracker {
        override fun hasLocationPermission(): Boolean = permitted

        override fun observeLocations(): Flow<GeoPoint> = emptyFlow()
    }

    @Test
    fun `switches from OutdoorOsm to IndoorBuildingPlan when entering building and back on exit`() {
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val controller =
                CampusMapController(
                    mapSource = FakeOsmMapSource(sampleOsm),
                    locationTracker = FakeLocationTracker(),
                    scope = scope,
                    parseDispatcher = Dispatchers.Unconfined
                )

            controller.initialize()
            assertIs<MapDisplayMode.OutdoorOsm>(controller.uiState.value.mapMode)

            controller.updateSimulatedLocation(GeoPoint(lat = 50.07505, lon = 19.99765))
            val indoorMode = controller.uiState.value.mapMode
            assertIs<MapDisplayMode.IndoorBuildingPlan>(indoorMode)
            assertEquals("Bud. A", indoorMode.building.displayName)
            assertEquals("a", indoorMode.building.campusCode)

            controller.stepOutsideActiveBuilding()
            assertIs<MapDisplayMode.OutdoorOsm>(controller.uiState.value.mapMode)
            scope.cancel()
        }
    }

    @Test
    fun `updates mode automatically from GPS stream when GPS mode is active`() {
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val controller =
                CampusMapController(
                    mapSource = FakeOsmMapSource(sampleOsm),
                    locationTracker = FakeLocationTracker(),
                    scope = scope,
                    parseDispatcher = Dispatchers.Unconfined
                )

            controller.initialize()
            controller.setLocationSource(LocationSourceMode.GPS)

            controller.updateGpsLocation(GeoPoint(lat = 50.07505, lon = 19.99765))
            assertIs<MapDisplayMode.IndoorBuildingPlan>(controller.uiState.value.mapMode)

            val outsidePoint = GeoPoint(lat = 50.07550, lon = 19.99680)
            controller.updateGpsLocation(outsidePoint)
            assertIs<MapDisplayMode.IndoorBuildingPlan>(controller.uiState.value.mapMode)

            controller.updateGpsLocation(outsidePoint)
            assertIs<MapDisplayMode.IndoorBuildingPlan>(controller.uiState.value.mapMode)

            controller.updateGpsLocation(outsidePoint)
            assertIs<MapDisplayMode.OutdoorOsm>(controller.uiState.value.mapMode)
            scope.cancel()
        }
    }

    @Test
    fun `shows out of bounds popup when GPS is outside map bounds and respects dismiss until back inside`() {
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val controller =
                CampusMapController(
                    mapSource = FakeOsmMapSource(sampleOsm),
                    locationTracker = FakeLocationTracker(),
                    scope = scope,
                    parseDispatcher = Dispatchers.Unconfined
                )

            controller.initialize()
            controller.setLocationSource(LocationSourceMode.GPS)

            val outOfBoundsPoint = GeoPoint(lat = 50.0670, lon = 19.9450)
            controller.updateGpsLocation(outOfBoundsPoint)

            assertTrue(controller.uiState.value.hasGpsFix)
            assertTrue(controller.uiState.value.isOutOfMapBounds)
            assertTrue(controller.uiState.value.showOutOfBoundsDialog)
            assertTrue(controller.uiState.value.arrivalPointSouthOfBuildingA.lat < 50.0749)

            // Dismissing suppresses automatic re-opening on subsequent out-of-bounds GPS updates.
            controller.dismissOutOfBoundsDialog()
            assertFalse(controller.uiState.value.showOutOfBoundsDialog)

            controller.updateGpsLocation(GeoPoint(lat = 50.0675, lon = 19.9460))
            assertTrue(controller.uiState.value.isOutOfMapBounds)
            assertFalse(controller.uiState.value.showOutOfBoundsDialog)

            // Explicit user tap can re-open the dialog while out of bounds.
            controller.openOutOfBoundsDialog()
            assertTrue(controller.uiState.value.showOutOfBoundsDialog)

            // Returning inside map bounds clears out-of-bounds state and dismissal memory.
            controller.updateGpsLocation(GeoPoint(lat = 50.07550, lon = 19.99680))
            assertFalse(controller.uiState.value.isOutOfMapBounds)
            assertFalse(controller.uiState.value.showOutOfBoundsDialog)

            // Leaving bounds again shows the popup automatically.
            controller.updateGpsLocation(outOfBoundsPoint)
            assertTrue(controller.uiState.value.isOutOfMapBounds)
            assertTrue(controller.uiState.value.showOutOfBoundsDialog)
            scope.cancel()
        }
    }
}
