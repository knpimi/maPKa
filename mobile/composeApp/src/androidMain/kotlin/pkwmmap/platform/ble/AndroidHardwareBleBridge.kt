package pkwmmap.platform.ble

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon

private class AndroidHardwareBleController(
    private val scanner: RealBleEddystoneScanner,
    private val requestPermissions: () -> Unit,
) : HardwareBleController {
    override val status: StateFlow<BleScanStatus> = scanner.status
    override val statusDetail: StateFlow<String> = scanner.statusDetail

    private val _detectedBeacons = MutableStateFlow<List<DetectedBeacon>>(emptyList())
    override val detectedBeacons: StateFlow<List<DetectedBeacon>> = _detectedBeacons.asStateFlow()

    private val _includeAllBle = MutableStateFlow(false)
    override val includeAllBle: StateFlow<Boolean> = _includeAllBle.asStateFlow()

    @Volatile
    private var placedNodes: List<BeaconNode> = emptyList()

    override fun setIncludeAllBle(enabled: Boolean) {
        _includeAllBle.value = enabled
        refreshSnapshot()
    }

    override fun updatePlacedNodes(nodes: List<BeaconNode>) {
        placedNodes = nodes
        refreshSnapshot()
    }

    override fun requestPermissionsAndStart() {
        if (scanner.hasRequiredPermissions()) {
            scanner.startScanning()
        } else {
            requestPermissions()
        }
    }

    override fun startScanning() {
        scanner.startScanning()
    }

    override fun stopScanning() {
        scanner.stopScanning()
    }

    fun refreshSnapshot() {
        _detectedBeacons.value =
            scanner.snapshot(
                placedNodes = placedNodes,
                includeAllBle = _includeAllBle.value,
            )
    }
}

@Composable
actual fun rememberHardwareBleController(): HardwareBleController {
    val context = LocalContext.current.applicationContext
    val scanner = remember(context) { RealBleEddystoneScanner(context) }
    var launchPermissionRequest: (() -> Unit)? = null

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            scanner.startScanning()
        }
    launchPermissionRequest = {
        permissionLauncher.launch(RealBleEddystoneScanner.requiredPermissions().toTypedArray())
    }

    val controller =
        remember(scanner) {
            AndroidHardwareBleController(
                scanner = scanner,
                requestPermissions = { launchPermissionRequest?.invoke() },
            )
        }

    LaunchedEffect(controller) {
        if (scanner.hasRequiredPermissions()) {
            scanner.startScanning()
        }
        while (true) {
            controller.refreshSnapshot()
            // ~6.7 Hz live snapshot rate (within the 5-10 Hz BLE positioning target)
            delay(150L)
        }
    }

    DisposableEffect(controller) {
        onDispose {
            controller.stopScanning()
        }
    }

    return controller
}
