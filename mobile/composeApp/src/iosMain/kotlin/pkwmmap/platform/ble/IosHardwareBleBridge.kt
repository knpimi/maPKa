package pkwmmap.platform.ble

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon

/**
 * iOS hardware BLE bridge placeholder; keeps shared KMP code compiling cleanly on iOS targets
 * while CoreBluetooth scanning is integrated on the dedicated iOS BLE branch.
 */
private class IosHardwareBleController : HardwareBleController {
    private val _status = MutableStateFlow(BleScanStatus.IDLE)
    override val status: StateFlow<BleScanStatus> = _status.asStateFlow()

    private val _statusDetail = MutableStateFlow("CoreBluetooth: uruchom na urządzeniu iOS z uprawnieniem BLE")
    override val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

    private val _detectedBeacons = MutableStateFlow<List<DetectedBeacon>>(emptyList())
    override val detectedBeacons: StateFlow<List<DetectedBeacon>> = _detectedBeacons.asStateFlow()

    private val _includeAllBle = MutableStateFlow(false)
    override val includeAllBle: StateFlow<Boolean> = _includeAllBle.asStateFlow()

    override fun setIncludeAllBle(enabled: Boolean) {
        _includeAllBle.value = enabled
    }

    override fun updatePlacedNodes(nodes: List<BeaconNode>) = Unit

    override fun requestPermissionsAndStart() {
        _status.value = BleScanStatus.IDLE
    }

    override fun startScanning() = Unit

    override fun stopScanning() = Unit
}

@Composable
actual fun rememberHardwareBleController(): HardwareBleController = remember { IosHardwareBleController() }
