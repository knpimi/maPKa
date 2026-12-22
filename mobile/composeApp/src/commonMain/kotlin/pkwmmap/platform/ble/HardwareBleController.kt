package pkwmmap.platform.ble

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon

/**
 * Cross-platform controller exposing real hardware BLE scanning (iNode, iBeacon, Eddystone)
 * and runtime permission requests to shared Compose UI in `commonMain`.
 */
interface HardwareBleController {
    val status: StateFlow<BleScanStatus>
    val statusDetail: StateFlow<String>
    val detectedBeacons: StateFlow<List<DetectedBeacon>>
    val includeAllBle: StateFlow<Boolean>

    fun setIncludeAllBle(enabled: Boolean)

    fun updatePlacedNodes(nodes: List<BeaconNode>)

    fun requestPermissionsAndStart()

    fun startScanning()

    fun stopScanning()
}

@Composable
expect fun rememberHardwareBleController(): HardwareBleController
