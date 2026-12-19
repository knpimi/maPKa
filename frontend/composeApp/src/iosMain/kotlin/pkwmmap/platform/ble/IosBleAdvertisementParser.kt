package pkwmmap.platform.ble

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreBluetooth.CBAdvertisementDataLocalNameKey
import platform.CoreBluetooth.CBAdvertisementDataManufacturerDataKey
import platform.CoreBluetooth.CBAdvertisementDataServiceDataKey
import platform.CoreBluetooth.CBAdvertisementDataTxPowerLevelKey
import platform.CoreBluetooth.CBPeripheral
import platform.CoreBluetooth.CBUUID
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.posix.memcpy
import pkwmmap.domain.model.EddystoneFrame

internal data class IosBleAdvertisement(
    val peripheralUuid: String,
    val deviceName: String,
    val rssi: Int,
    val fallbackTx: Int,
    val manufacturerHex: String,
    val hasEddystoneServiceData: Boolean,
    val eddystoneFrame: EddystoneFrame?,
    val manufacturerFrame: EddystoneFrame?
)

/**
 * Parses CoreBluetooth peripheral discovery payloads into normalized Eddystone, iBeacon,
 * or iNode advertisement records.
 */
internal object IosBleAdvertisementParser {
    private const val EDDYSTONE_UUID_SHORT = "FEAA"
    private const val EDDYSTONE_UUID_FULL = "0000FEAA-0000-1000-8000-00805F9B34FB"
    private const val UNAVAILABLE_RSSI = 127
    private const val DEFAULT_TX_POWER_AT_0M = -20

    fun parse(
        peripheral: CBPeripheral,
        advertisementData: Map<Any?, *>,
        rssiValue: Int
    ): IosBleAdvertisement? {
        if (rssiValue == UNAVAILABLE_RSSI || rssiValue > 0) return null

        val peripheralUuid = peripheral.identifier.UUIDString
        val deviceName =
            (advertisementData[CBAdvertisementDataLocalNameKey] as? String)
                ?: peripheral.name.orEmpty()
        val fallbackTx =
            (advertisementData[CBAdvertisementDataTxPowerLevelKey] as? NSNumber)?.intValue
                ?: DEFAULT_TX_POWER_AT_0M

        val mfgBytes = (advertisementData[CBAdvertisementDataManufacturerDataKey] as? NSData)?.toByteArray()
        val companyId = extractCompanyId(mfgBytes)
        val mfgPayload =
            if (mfgBytes != null && mfgBytes.size > 2) {
                mfgBytes.copyOfRange(2, mfgBytes.size)
            } else {
                ByteArray(0)
            }
        val mfgHex =
            if (companyId != null) {
                EddystonePacketParser.formatManufacturerHex(companyId, mfgPayload)
            } else {
                ""
            }

        val eddystoneData = extractEddystoneServiceData(advertisementData)
        val eddystoneFrame = eddystoneData?.let { EddystonePacketParser.parse(it) }
        val manufacturerFrame =
            if (eddystoneData == null && companyId != null) {
                EddystonePacketParser.parseManufacturerData(companyId, mfgPayload, deviceName)
            } else {
                null
            }

        return IosBleAdvertisement(
            peripheralUuid = peripheralUuid,
            deviceName = deviceName,
            rssi = rssiValue,
            fallbackTx = fallbackTx,
            manufacturerHex = mfgHex,
            hasEddystoneServiceData = eddystoneData != null,
            eddystoneFrame = eddystoneFrame,
            manufacturerFrame = manufacturerFrame
        )
    }

    private fun extractEddystoneServiceData(advertisementData: Map<Any?, *>): ByteArray? {
        val serviceData = advertisementData[CBAdvertisementDataServiceDataKey] as? Map<*, *> ?: return null
        for ((key, value) in serviceData) {
            val uuid = (key as? CBUUID)?.UUIDString?.uppercase() ?: continue
            if (uuid == EDDYSTONE_UUID_SHORT || uuid == EDDYSTONE_UUID_FULL) {
                return (value as? NSData)?.toByteArray()
            }
        }
        return null
    }

    private fun extractCompanyId(manufacturerData: ByteArray?): Int? {
        if (manufacturerData == null || manufacturerData.size < 2) return null
        return (manufacturerData[0].toInt() and 0xFF) or ((manufacturerData[1].toInt() and 0xFF) shl 8)
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun NSData.toByteArray(): ByteArray {
        val size = length.toInt()
        if (size == 0) return ByteArray(0)
        val bytes = ByteArray(size)
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), this.bytes, length)
        }
        return bytes
    }
}
