package pkwmmap.platform.ble

import kotlin.math.pow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.random.Random

/** One iNode advertisement as seen by the phone. */
data class BleReading(
    val id: String,
    val rssi: Int,
    val timestampMillis: Long,
) {
    /** Rough distance from RSSI (log-distance path loss, 1 m reference power -59 dBm, n = 2.5). */
    val approxDistanceMeters: Double get() = 10.0.pow((-59 - rssi) / (10.0 * 2.5))
}

/** BLE scanner abstraction. Real Android/iOS scanners implement this in platform source sets. */
interface BleScanner {
    /** Emits the latest reading per beacon about once a second while collected. */
    fun readings(): Flow<List<BleReading>>
}

/** Simulated beacons so UI and positioning can be developed without hardware (see AGENTS.md). */
class FakeBleScanner(
    private val ids: List<String> = listOf("iNode-0A1F", "iNode-3C72", "iNode-5B08", "iNode-91D4", "iNode-E6A0"),
    private val random: Random = Random(42),
) : BleScanner {
    override fun readings(): Flow<List<BleReading>> = flow {
        val rssi = ids.associateWith { random.nextInt(-90, -55).toDouble() }.toMutableMap()
        var tick = 0L
        while (true) {
            tick++
            val out = ids.mapNotNull { id ->
                // Random walk; occasionally a beacon drops out of range.
                val next = (rssi.getValue(id) + random.nextDouble(-3.0, 3.0)).coerceIn(-95.0, -45.0)
                rssi[id] = next
                if (next < -92.0) null else BleReading(id, next.toInt(), tick * 1000)
            }
            emit(out.sortedByDescending { it.rssi })
            delay(1000)
        }
    }
}
