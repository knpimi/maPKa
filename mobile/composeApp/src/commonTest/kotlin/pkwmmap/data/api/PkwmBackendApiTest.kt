package pkwmmap.data.api

import kotlinx.coroutines.runBlocking
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.domain.model.EddystoneFrame
import pkwmmap.domain.positioning.BeaconTrilaterator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PkwmBackendApiTest {
    private class FakeHttpTransport(
        private val responses: Map<String, HttpResponse>,
    ) : HttpTransport {
        val requestedUrls = mutableListOf<String>()

        override suspend fun get(
            url: String,
            headers: Map<String, String>,
        ): HttpResponse {
            requestedUrls.add(url)
            return responses[url] ?: HttpResponse(404, """{"error":{"code":"NOT_FOUND","message":"not found"}}""")
        }
    }

    @Test
    fun `syncWithBackend parses health and 3 real iNode beacons and feeds trilateration`() =
        runBlocking {
            val beaconsJson =
                """
                {
                  "beacons": [
                    {"id": "inode-1", "mac": "D0:39:72:00:00:01", "name": "iNode #1", "building_id": "a", "floor_id": "a-f1", "x": 0.20, "y": 0.20, "tx_power": -59, "is_active": true},
                    {"id": "inode-2", "mac": "D0:39:72:00:00:02", "name": "iNode #2", "building_id": "a", "floor_id": "a-f1", "x": 0.80, "y": 0.20, "tx_power": -59, "is_active": true},
                    {"id": "inode-3", "mac": "D0:39:72:00:00:03", "name": "iNode #3", "building_id": "a", "floor_id": "a-f1", "x": 0.50, "y": 0.80, "tx_power": -59, "is_active": true},
                    {"id": "inode-dead", "mac": "D0:39:72:00:00:99", "name": "Dead", "building_id": "a", "floor_id": "a-f1", "x": 0.10, "y": 0.10, "tx_power": -59, "is_active": false}
                  ]
                }
                """.trimIndent()

            val transport =
                FakeHttpTransport(
                    mapOf(
                        "http://192.168.1.10:8080/health" to HttpResponse(200, """{"status":"ok"}"""),
                        "http://192.168.1.10:8080/api/v1/beacons" to HttpResponse(200, beaconsJson),
                    ),
                )
            val api = PkwmBackendApi(transport)
            val sync = api.syncWithBackend("192.168.1.10:8080")

            assertTrue(sync.reachable)
            assertTrue(sync.healthOk)
            assertEquals(3, sync.beacons.size)

            val nodes = sync.beacons.map { it.toBeaconNode() }
            val detected =
                listOf(
                    DetectedBeacon(
                        "INODE:D0:39:72:00:00:01",
                        "D0:39:72:00:00:01",
                        "iNode 1",
                        -60,
                        -20,
                        1.2,
                        EddystoneFrame.InodeFrame("iNode 1", "0x9082:01")
                    ),
                    DetectedBeacon(
                        "INODE:D0:39:72:00:00:02",
                        "D0:39:72:00:00:02",
                        "iNode 2",
                        -66,
                        -20,
                        2.2,
                        EddystoneFrame.InodeFrame("iNode 2", "0x9082:02")
                    ),
                    DetectedBeacon(
                        "INODE:D0:39:72:00:00:03",
                        "D0:39:72:00:00:03",
                        "iNode 3",
                        -72,
                        -20,
                        3.8,
                        EddystoneFrame.InodeFrame("iNode 3", "0x9082:03")
                    ),
                )

            val estimated =
                BeaconTrilaterator.estimateNormalizedPosition(
                    detectedBeacons = detected,
                    placedNodes = nodes,
                    floorId = "a-f1",
                )
            assertNotNull(estimated)
            assertTrue(estimated.first in 0.20f..0.80f)
            assertTrue(estimated.second in 0.20f..0.80f)
        }

    @Test
    fun `getRoute parses backend steps and waypoints`() =
        runBlocking {
            val routeJson =
                """
                {
                  "destination_room_id": "A104",
                  "steps": [
                    {
                      "step_index": 0,
                      "building_id": "a",
                      "floor_id": "a-f1",
                      "is_outdoor": false,
                      "transition_type": "walk",
                      "instruction": "Idź korytarzem do sali A104",
                      "points": [{"x": 0.50, "y": 0.70}, {"x": 0.50, "y": 0.24}, {"x": 0.34, "y": 0.24}]
                    }
                  ]
                }
                """.trimIndent()

            val url = "http://127.0.0.1:8080/api/v1/route?from_floor=a-f1&from_x=0.5&from_y=0.7&to_room_id=A104&from_building=a"
            val api = PkwmBackendApi(FakeHttpTransport(mapOf(url to HttpResponse(200, routeJson))))
            val route = api.getRoute("http://127.0.0.1:8080", "a-f1", 0.5f, 0.7f, "A104", "a")

            assertNotNull(route)
            assertEquals("A104", route.destinationRoomId)
            assertEquals(1, route.steps.size)
            assertEquals(
                3,
                route.steps
                    .first()
                    .points.size
            )
            assertEquals("Idź korytarzem do sali A104", route.steps.first().instruction)
        }

    @Test
    fun `syncWithBackend handles offline server gracefully`() =
        runBlocking {
            val failingTransport =
                object : HttpTransport {
                    override suspend fun get(
                        url: String,
                        headers: Map<String, String>
                    ): HttpResponse = error("Connection refused")
                }
            val api = PkwmBackendApi(failingTransport)
            val sync = api.syncWithBackend("http://127.0.0.1:8080")
            assertFalse(sync.reachable)
            assertFalse(sync.healthOk)
            assertTrue(sync.beacons.isEmpty())
        }
}
