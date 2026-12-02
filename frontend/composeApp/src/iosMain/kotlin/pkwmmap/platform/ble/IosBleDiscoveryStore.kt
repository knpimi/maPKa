package pkwmmap.platform.ble

import platform.Foundation.NSDate
import platform.Foundation.NSLock
import platform.Foundation.timeIntervalSince1970
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.domain.model.EddystoneFrame
import pkwmmap.domain.positioning.RssiDistanceEstimator

/**
 * Thread-safe store for CoreBluetooth-discovered beacons, telemetry frames, and stale pruning.
 */
internal class IosBleDiscoveryStore {
    private val stateLock = NSLock()
    private val discoveredBeacons = LinkedHashMap<String, DetectedBeacon>()
    private val allDiscoveredBle = LinkedHashMap<String, DetectedBeacon>()
    private val telemetryByPeripheral = LinkedHashMap<String, EddystoneFrame.TlmFrame>()

    fun record(ad: IosBleAdvertisement) {
        val now = currentTimeMillis()
        stateLock.lock()
        try {
            val rawFrame = EddystoneFrame.InodeFrame(ad.deviceName.ifBlank { ad.peripheralUuid }, ad.manufacturerHex)
            allDiscoveredBle["BLE:${ad.peripheralUuid}"] =
                buildBeacon(
                    beaconId = "BLE:${ad.peripheralUuid}",
                    macAddress = ad.peripheralUuid,
                    label = ad.deviceName.ifBlank { "BLE ${ad.peripheralUuid}" },
                    rssi = ad.rssi,
                    txPowerAt0m = ad.fallbackTx,
                    frame = rawFrame,
                    now = now
                )

            if (ad.hasEddystoneServiceData) {
                ad.eddystoneFrame?.let { recordEddystoneFrame(it, ad, now) }
                return
            }

            if (ad.manufacturerFrame != null) {
                recordManufacturerFrame(ad.manufacturerFrame, ad, now)
                return
            }

            if (ad.deviceName.contains("inode", ignoreCase = true)) {
                val beaconId = "INODE:${ad.peripheralUuid}"
                discoveredBeacons[beaconId] =
                    buildBeacon(
                        beaconId = beaconId,
                        macAddress = ad.peripheralUuid,
                        label = ad.deviceName.ifBlank { "iNode ${ad.peripheralUuid}" },
                        rssi = ad.rssi,
                        txPowerAt0m = ad.fallbackTx,
                        frame = EddystoneFrame.InodeFrame(ad.deviceName, ad.manufacturerHex),
                        now = now
                    )
            }
        } finally {
            stateLock.unlock()
        }
    }

    fun snapshot(
        placedNodes: List<BeaconNode>,
        includeAllBle: Boolean,
        maxAgeMillis: Long
    ): List<DetectedBeacon> {
        val now = currentTimeMillis()
        val placedById = placedNodes.associateBy { it.beaconId.lowercase() }
        val placedByMac =
            placedNodes
                .mapNotNull { node -> node.macAddress?.lowercase()?.let { it to node } }
                .toMap()

        stateLock.lock()
        val source =
            try {
                pruneStale(discoveredBeacons, now, maxAgeMillis)
                pruneStale(allDiscoveredBle, now, maxAgeMillis)

                if (includeAllBle) {
                    val merged = LinkedHashMap<String, DetectedBeacon>()
                    allDiscoveredBle.values.forEach { merged[it.macAddress] = it }
                    discoveredBeacons.values.forEach { merged[it.macAddress] = it }
                    merged.values.toList()
                } else {
                    discoveredBeacons.values.toList()
                }
            } finally {
                stateLock.unlock()
            }

        return source
            .map { beacon ->
                val placed =
                    placedById[beacon.beaconId.lowercase()]
                        ?: placedByMac[beacon.macAddress.lowercase()]
                if (placed != null) beacon.copy(label = placed.label) else beacon
            }.sortedByDescending { it.rssi }
    }

    private fun recordEddystoneFrame(
        frame: EddystoneFrame,
        ad: IosBleAdvertisement,
        now: Long
    ) {
        when (frame) {
            is EddystoneFrame.TlmFrame -> {
                telemetryByPeripheral[ad.peripheralUuid] = frame
                discoveredBeacons.entries.forEach { (key, existing) ->
                    if (existing.macAddress == ad.peripheralUuid) {
                        discoveredBeacons[key] = existing.copy(telemetry = frame, rssi = ad.rssi, lastSeenMillis = now)
                    }
                }
            }
            is EddystoneFrame.UidFrame -> {
                val beaconId = "UID:${frame.instanceId}"
                val label = ad.deviceName.ifBlank { "Eddystone ${frame.instanceId.takeLast(6)}" }
                discoveredBeacons[beaconId] =
                    buildBeacon(beaconId, ad.peripheralUuid, label, ad.rssi, frame.rangingDataTxPower, frame, now)
            }
            is EddystoneFrame.UrlFrame -> {
                val beaconId = "URL:${ad.peripheralUuid}"
                val label = ad.deviceName.ifBlank { frame.url.removePrefix("https://").removePrefix("http://") }
                discoveredBeacons[beaconId] =
                    buildBeacon(beaconId, ad.peripheralUuid, label, ad.rssi, frame.rangingDataTxPower, frame, now)
            }
            is EddystoneFrame.IBeaconFrame,
            is EddystoneFrame.InodeFrame,
            is EddystoneFrame.UnknownFrame -> Unit
        }
    }

    private fun recordManufacturerFrame(
        frame: EddystoneFrame,
        ad: IosBleAdvertisement,
        now: Long
    ) {
        when (frame) {
            is EddystoneFrame.IBeaconFrame -> {
                val txAt0m = RssiDistanceEstimator.txPowerAt1mTo0m(frame.txPowerAt1m)
                val beaconId = "IBEACON:${frame.uuid}:${frame.major}:${frame.minor}"
                val label = ad.deviceName.ifBlank { "iBeacon ${frame.major}:${frame.minor}" }
                discoveredBeacons[beaconId] =
                    buildBeacon(beaconId, ad.peripheralUuid, label, ad.rssi, txAt0m, frame, now)
            }
            is EddystoneFrame.InodeFrame -> {
                val beaconId = "INODE:${ad.peripheralUuid}"
                val label = ad.deviceName.ifBlank { "iNode ${ad.peripheralUuid}" }
                val normalized = frame.copy(deviceName = ad.deviceName.ifBlank { ad.peripheralUuid })
                discoveredBeacons[beaconId] =
                    buildBeacon(beaconId, ad.peripheralUuid, label, ad.rssi, ad.fallbackTx, normalized, now)
            }
            else -> Unit
        }
    }

    private fun buildBeacon(
        beaconId: String,
        macAddress: String,
        label: String,
        rssi: Int,
        txPowerAt0m: Int,
        frame: EddystoneFrame,
        now: Long
    ): DetectedBeacon =
        DetectedBeacon(
            beaconId = beaconId,
            macAddress = macAddress,
            label = label,
            rssi = rssi,
            txPowerAt0m = txPowerAt0m,
            estimatedDistanceMeters = RssiDistanceEstimator.estimateDistanceMeters(rssi, txPowerAt0m),
            frame = frame,
            telemetry = telemetryByPeripheral[macAddress],
            lastSeenMillis = now
        )

    private fun pruneStale(
        map: MutableMap<String, DetectedBeacon>,
        now: Long,
        maxAgeMillis: Long
    ) {
        val iterator = map.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value.lastSeenMillis > maxAgeMillis) {
                iterator.remove()
            }
        }
    }

    private fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
}
