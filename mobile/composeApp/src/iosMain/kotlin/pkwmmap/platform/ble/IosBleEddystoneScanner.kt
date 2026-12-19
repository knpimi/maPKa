package pkwmmap.platform.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.CoreBluetooth.CBCentralManager
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.CoreBluetooth.CBCentralManagerScanOptionAllowDuplicatesKey
import platform.CoreBluetooth.CBManager
import platform.CoreBluetooth.CBManagerAuthorizationAllowedAlways
import platform.CoreBluetooth.CBManagerAuthorizationDenied
import platform.CoreBluetooth.CBManagerAuthorizationNotDetermined
import platform.CoreBluetooth.CBManagerAuthorizationRestricted
import platform.CoreBluetooth.CBManagerState
import platform.CoreBluetooth.CBManagerStatePoweredOff
import platform.CoreBluetooth.CBManagerStatePoweredOn
import platform.CoreBluetooth.CBManagerStateResetting
import platform.CoreBluetooth.CBManagerStateUnauthorized
import platform.CoreBluetooth.CBManagerStateUnknown
import platform.CoreBluetooth.CBManagerStateUnsupported
import platform.CoreBluetooth.CBPeripheral
import platform.Foundation.NSNumber
import platform.darwin.NSObject
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon

/**
 * Real iOS CoreBluetooth BLE scanner for Eddystone (0xFEAA), iBeacon (when exposed),
 * and iNode BLE beacons.
 *
 * Requires `NSBluetoothAlwaysUsageDescription` in the iOS app's `Info.plist`.
 */
class IosBleEddystoneScanner : BleScanner {
    private val _status = MutableStateFlow(BleScanStatus.IDLE)
    override val status: StateFlow<BleScanStatus> = _status.asStateFlow()

    private val _statusDetail = MutableStateFlow("BLE scanner idle")
    override val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

    private val discoveryStore = IosBleDiscoveryStore()
    private var centralManager: CBCentralManager? = null
    private var isScanning = false
    private var pendingStartScan = false

    private val delegate =
        object : NSObject(), CBCentralManagerDelegateProtocol {
            override fun centralManagerDidUpdateState(central: CBCentralManager) {
                handleStateUpdate(central)
            }

            override fun centralManager(
                central: CBCentralManager,
                didDiscoverPeripheral: CBPeripheral,
                advertisementData: Map<Any?, *>,
                RSSI: NSNumber
            ) {
                IosBleAdvertisementParser
                    .parse(didDiscoverPeripheral, advertisementData, RSSI.intValue)
                    ?.let(discoveryStore::record)
            }
        }

    override fun hasRequiredPermissions(): Boolean =
        when (CBManager.authorization) {
            CBManagerAuthorizationAllowedAlways,
            CBManagerAuthorizationNotDetermined -> true
            CBManagerAuthorizationDenied,
            CBManagerAuthorizationRestricted -> false
            else -> false
        }

    override fun startScanning() {
        if (isScanning) return

        if (!hasRequiredPermissions()) {
            pendingStartScan = false
            updateStatus(
                BleScanStatus.MISSING_PERMISSIONS,
                "Grant Bluetooth permissions in iOS Settings to scan real beacons."
            )
            return
        }

        val manager = ensureCentralManager()
        when (manager.state) {
            CBManagerStatePoweredOn -> {
                pendingStartScan = false
                beginCoreBluetoothScan(manager)
            }
            CBManagerStateUnknown,
            CBManagerStateResetting -> {
                pendingStartScan = true
                updateStatus(BleScanStatus.IDLE, "Initializing CoreBluetooth...")
            }
            else -> {
                pendingStartScan = false
                applyInactiveState(manager.state, "Unexpected CoreBluetooth state (${manager.state}).")
            }
        }
    }

    override fun stopScanning() {
        pendingStartScan = false
        if (!isScanning) {
            if (_status.value == BleScanStatus.SCANNING) {
                updateStatus(BleScanStatus.IDLE, "BLE scanner idle")
            }
            return
        }
        centralManager?.stopScan()
        isScanning = false
        updateStatus(BleScanStatus.IDLE, "BLE scanner idle")
    }

    override fun snapshot(
        placedNodes: List<BeaconNode>,
        includeAllBle: Boolean,
        maxAgeMillis: Long
    ): List<DetectedBeacon> = discoveryStore.snapshot(placedNodes, includeAllBle, maxAgeMillis)

    private fun ensureCentralManager(): CBCentralManager {
        val existing = centralManager
        if (existing != null) return existing
        val created = CBCentralManager(delegate = delegate, queue = null)
        centralManager = created
        return created
    }

    private fun beginCoreBluetoothScan(manager: CBCentralManager) {
        val options = mapOf<Any?, Any>(CBCentralManagerScanOptionAllowDuplicatesKey to true)
        manager.scanForPeripheralsWithServices(serviceUUIDs = null, options = options)
        isScanning = true
        updateStatus(BleScanStatus.SCANNING, "Scanning CoreBluetooth for Eddystone & iNode beacons...")
    }

    private fun handleStateUpdate(central: CBCentralManager) {
        when (central.state) {
            CBManagerStatePoweredOn -> {
                if (pendingStartScan && !isScanning) {
                    pendingStartScan = false
                    beginCoreBluetoothScan(central)
                } else if (!isScanning) {
                    updateStatus(BleScanStatus.IDLE, "Bluetooth ready. Scanner idle.")
                }
            }
            CBManagerStateResetting,
            CBManagerStateUnknown -> {
                isScanning = false
                updateStatus(BleScanStatus.IDLE, "Resetting CoreBluetooth...")
            }
            else -> {
                isScanning = false
                pendingStartScan = false
                applyInactiveState(central.state, "CoreBluetooth state changed (${central.state}).")
            }
        }
    }

    private fun applyInactiveState(
        state: CBManagerState,
        fallbackMessage: String
    ) {
        when (state) {
            CBManagerStateUnsupported ->
                updateStatus(BleScanStatus.NO_HARDWARE, "No Bluetooth LE hardware on this iOS device.")
            CBManagerStateUnauthorized ->
                updateStatus(BleScanStatus.MISSING_PERMISSIONS, "Bluetooth permission denied. Enable it in iOS Settings.")
            CBManagerStatePoweredOff ->
                updateStatus(BleScanStatus.BLUETOOTH_OFF, "Bluetooth is turned off. Enable Bluetooth to scan.")
            else -> updateStatus(BleScanStatus.ERROR, fallbackMessage)
        }
    }

    private fun updateStatus(
        status: BleScanStatus,
        detail: String
    ) {
        _status.value = status
        _statusDetail.value = detail
    }
}
