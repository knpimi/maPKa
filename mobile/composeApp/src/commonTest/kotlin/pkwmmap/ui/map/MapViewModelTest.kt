package pkwmmap.ui.map

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import pkwmmap.data.api.HttpResponse
import pkwmmap.data.api.HttpTransport
import pkwmmap.data.api.PkwmBackendApi
import pkwmmap.data.repository.FakeBeaconRepository
import pkwmmap.data.repository.RemoteBeaconRepository
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.domain.model.EddystoneFrame
import pkwmmap.platform.ble.BleScanStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MapViewModelTest {
    private class CountingHttpTransport(
        private val responses: Map<String, HttpResponse>,
    ) : HttpTransport {
        var calls = 0

        override suspend fun get(
            url: String,
            headers: Map<String, String>,
        ): HttpResponse {
            calls++
            return responses[url] ?: HttpResponse(404, """{"error":{"code":"NOT_FOUND","message":"not found"}}""")
        }
    }

    private val threeBeaconsJson =
        """
        {
          "beacons": [
            {"id": "inode-1", "mac": "D0:39:72:AA:00:01", "name": "iNode 1", "building_id": "a", "floor_id": "a-f1", "x": 0.25, "y": 0.25, "tx_power": -59, "is_active": true},
            {"id": "inode-2", "mac": "D0:39:72:AA:00:02", "name": "iNode 2", "building_id": "a", "floor_id": "a-f1", "x": 0.75, "y": 0.25, "tx_power": -59, "is_active": true},
            {"id": "inode-3", "mac": "D0:39:72:AA:00:03", "name": "iNode 3", "building_id": "a", "floor_id": "a-f1", "x": 0.50, "y": 0.80, "tx_power": -59, "is_active": true}
          ]
        }
        """.trimIndent()

    @Test
    fun `RemoteBeaconRepository caches per-floor beacons until forceRefresh`() =
        runBlocking {
            val transport =
                CountingHttpTransport(
                    mapOf(
                        "http://127.0.0.1:8080/api/v1/beacons?floor_id=a-f1" to HttpResponse(200, threeBeaconsJson),
                    ),
                )
            val repo = RemoteBeaconRepository(PkwmBackendApi(transport)) { "http://127.0.0.1:8080" }

            val first = repo.getBeaconsForFloor("a-f1")
            val second = repo.getBeaconsForFloor("a-f1")
            assertEquals(3, first.size)
            assertEquals(3, second.size)
            assertEquals(1, transport.calls)

            repo.getBeaconsForFloor("a-f1", forceRefresh = true)
            assertEquals(2, transport.calls)
        }

    @Test
    fun `MapViewModel computes smoothed normalized position from real BLE snapshots and supports Mock toggle`() =
        runBlocking {
            val transport =
                CountingHttpTransport(
                    mapOf(
                        "http://127.0.0.1:8080/health" to HttpResponse(200, """{"status":"ok"}"""),
                        "http://127.0.0.1:8080/api/v1/beacons" to HttpResponse(200, threeBeaconsJson),
                    ),
                )
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val vm =
                MapViewModel(
                    backendApi = PkwmBackendApi(transport),
                    fakeBeaconRepository = FakeBeaconRepository(),
                    initialBaseUrl = "http://127.0.0.1:8080",
                    autoLoadMap = false,
                    autoSyncBackend = false,
                    mockTickIntervalMillis = 20L,
                    externalScope = scope,
                )

            vm.refreshBackend(forceRefresh = true)
            assertEquals(3, vm.positioning.value.floorBeacons.size)

            val liveSnapshot =
                listOf(
                    DetectedBeacon(
                        "INODE:D0:39:72:AA:00:01",
                        "D0:39:72:AA:00:01",
                        "iNode 1",
                        -60,
                        -20,
                        1.1,
                        EddystoneFrame.InodeFrame("iNode 1", "0x9082:01")
                    ),
                    DetectedBeacon(
                        "INODE:D0:39:72:AA:00:02",
                        "D0:39:72:AA:00:02",
                        "iNode 2",
                        -67,
                        -20,
                        2.3,
                        EddystoneFrame.InodeFrame("iNode 2", "0x9082:02")
                    ),
                    DetectedBeacon(
                        "INODE:D0:39:72:AA:00:03",
                        "D0:39:72:AA:00:03",
                        "iNode 3",
                        -72,
                        -20,
                        3.6,
                        EddystoneFrame.InodeFrame("iNode 3", "0x9082:03")
                    ),
                )
            vm.onRealBleSnapshot(BleScanStatus.SCANNING, "Scanning", liveSnapshot)

            val realState = vm.positioning.value
            assertEquals(BleSourceMode.REAL_BLE, realState.bleSourceMode)
            assertEquals(3, realState.matchedBeaconCount)
            assertNotNull(realState.userPosition)
            assertTrue(realState.userPosition.first in 0.0f..1.0f)
            assertTrue(realState.userPosition.second in 0.0f..1.0f)

            // Toggle to Mock mode and confirm 5-10 Hz simulated updates populate position
            vm.setBleSourceMode(BleSourceMode.MOCK)
            delay(60L)
            val mockState = vm.positioning.value
            assertEquals(BleSourceMode.MOCK, mockState.bleSourceMode)
            assertTrue(mockState.floorBeacons.size >= 3)
            assertNotNull(mockState.userPosition)
            assertTrue(mockState.userPosition.first in 0.0f..1.0f)
            assertTrue(mockState.userPosition.second in 0.0f..1.0f)

            // Switch back to Real BLE
            vm.setBleSourceMode(BleSourceMode.REAL_BLE)
            assertEquals(BleSourceMode.REAL_BLE, vm.positioning.value.bleSourceMode)

            scope.cancel()
        }
}
