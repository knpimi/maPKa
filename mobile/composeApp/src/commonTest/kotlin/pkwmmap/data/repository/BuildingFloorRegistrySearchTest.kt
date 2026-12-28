package pkwmmap.data.repository

import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.domain.model.EddystoneFrame
import pkwmmap.platform.ble.BleScanStatus
import pkwmmap.ui.ble.buildRealBeaconTelemetry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuildingFloorRegistrySearchTest {
    @Test
    fun `searchRooms finds room A104 in Building A floor 1`() {
        val matches = BuildingFloorRegistry.searchRooms("A104")
        assertTrue(matches.isNotEmpty())
        val first = matches.first()
        assertEquals("A", first.building.code)
        assertEquals(1, first.floor.number)
        assertEquals("A104", first.room.id)
    }

    @Test
    fun `searchRooms returns empty list for blank query`() {
        assertTrue(BuildingFloorRegistry.searchRooms("   ").isEmpty())
    }

    @Test
    fun `allBuildings contains all eight campus buildings`() {
        val codes = BuildingFloorRegistry.allBuildings().map { it.code }.toSet()
        assertEquals(setOf("A", "B", "C", "D", "E", "G", "J", "K"), codes)
    }

    @Test
    fun `buildRealBeaconTelemetry maps live iNode reading and backend MAC match`() {
        val detected =
            listOf(
                DetectedBeacon(
                    beaconId = "INODE:D0:39:72:A1:B2:C3",
                    macAddress = "D0:39:72:A1:B2:C3",
                    label = "iNode Care #1",
                    rssi = -64,
                    txPowerAt0m = -20,
                    estimatedDistanceMeters = 1.4,
                    frame = EddystoneFrame.InodeFrame(deviceName = "iNode Care #1", manufacturerHex = "0x9082:AABBCC"),
                ),
            )
        val backendNodes =
            listOf(
                BeaconNode(
                    id = "inode-a1-01",
                    beaconId = "inode-a1-01",
                    label = "Korytarz A-1",
                    x = 0.55f,
                    y = 0.30f,
                    macAddress = "d0:39:72:a1:b2:c3",
                    floorId = "a-f1",
                ),
            )

        val telemetry =
            buildRealBeaconTelemetry(
                detectedBeacons = detected,
                backendNodes = backendNodes,
                scanStatus = BleScanStatus.SCANNING,
                scanStatusDetail = "Scanning",
            )
        assertTrue(telemetry.connected)
        assertEquals(-64, telemetry.rssiDbm)
        assertEquals("Dobra", telemetry.qualityLabel)
        assertEquals(1, telemetry.matchedBackendCount)
        assertEquals("D0:39:72:A1:B2:C3", telemetry.macAddress)
        assertTrue(telemetry.displayName.contains("Korytarz A-1"))

        val disconnected =
            buildRealBeaconTelemetry(
                detectedBeacons = emptyList(),
                backendNodes = backendNodes,
                scanStatus = BleScanStatus.SCANNING,
                scanStatusDetail = "Scanning",
            )
        assertFalse(disconnected.connected)
        assertEquals(0, disconnected.matchedBackendCount)
    }
}
