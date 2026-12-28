package pkwmmap.data.repository

import pkwmmap.data.api.BackendSyncResult
import pkwmmap.data.api.PkwmBackendApi
import pkwmmap.domain.model.BeaconNode

/**
 * Read-only repository supplying cached floor beacons for 5–10 Hz local BLE trilateration.
 */
interface BeaconRepository {
    suspend fun getBeaconsForFloor(
        floorId: String,
        forceRefresh: Boolean = false,
    ): List<BeaconNode>

    suspend fun getAllBeacons(forceRefresh: Boolean = false): List<BeaconNode>

    suspend fun getBeaconPlacement(id: String): BeaconNode?

    fun clearCache()
}

/**
 * KMP remote repository backed by [PkwmBackendApi] (`GET /api/v1/beacons`, `GET /api/v1/floors/{id}`,
 * `GET /api/v1/beacon/place?id={id}`) with in-memory per-floor caching so live positioning runs
 * locally without per-packet network calls.
 */
class RemoteBeaconRepository(
    private val api: PkwmBackendApi,
    private val baseUrlProvider: () -> String,
) : BeaconRepository {
    private val floorCache = mutableMapOf<String, List<BeaconNode>>()
    private var allCache: List<BeaconNode>? = null

    suspend fun sync(floorId: String? = null): BackendSyncResult {
        val result = api.syncWithBackend(baseUrl = baseUrlProvider(), floorId = null)
        if (result.reachable && result.beacons.isNotEmpty()) {
            val allNodes = result.beacons.map { it.toBeaconNode() }
            allCache = allNodes
            floorCache.clear()
            allNodes.groupBy { it.floorId?.lowercase().orEmpty() }.forEach { (fid, nodes) ->
                if (fid.isNotEmpty()) {
                    floorCache[fid] = nodes
                }
            }
        }
        if (floorId != null && !floorCache.containsKey(floorId.lowercase()) && result.reachable) {
            val floorBeacons =
                runCatching {
                    api
                        .getFloor(baseUrlProvider(), floorId)
                        ?.beacons
                        ?.map { it.toBeaconNode() }
                        .orEmpty()
                }.getOrDefault(emptyList())
            if (floorBeacons.isNotEmpty()) {
                floorCache[floorId.lowercase()] = floorBeacons
            }
        }
        return result
    }

    override suspend fun getBeaconsForFloor(
        floorId: String,
        forceRefresh: Boolean,
    ): List<BeaconNode> {
        val key = floorId.lowercase()
        if (!forceRefresh) {
            floorCache[key]?.let { return it }
            allCache?.let { cachedAll ->
                val filtered = cachedAll.filter { it.floorId == null || it.floorId.equals(floorId, ignoreCase = true) }
                if (filtered.isNotEmpty()) {
                    floorCache[key] = filtered
                    return filtered
                }
            }
        }

        val remote =
            runCatching {
                api.getBeacons(baseUrl = baseUrlProvider(), floorId = floorId).map { it.toBeaconNode() }
            }.getOrElse {
                runCatching {
                    api
                        .getFloor(baseUrl = baseUrlProvider(), floorId = floorId)
                        ?.beacons
                        ?.map { it.toBeaconNode() }
                        .orEmpty()
                }.getOrDefault(emptyList())
            }

        if (remote.isNotEmpty()) {
            floorCache[key] = remote
            return remote
        }
        return allCache?.filter { it.floorId == null || it.floorId.equals(floorId, ignoreCase = true) }.orEmpty()
    }

    override suspend fun getAllBeacons(forceRefresh: Boolean): List<BeaconNode> {
        if (!forceRefresh) {
            allCache?.let { return it }
        }
        val remote =
            runCatching {
                api.getBeacons(baseUrl = baseUrlProvider()).map { it.toBeaconNode() }
            }.getOrDefault(emptyList())
        if (remote.isNotEmpty()) {
            allCache = remote
        }
        return allCache.orEmpty()
    }

    override suspend fun getBeaconPlacement(id: String): BeaconNode? {
        allCache
            ?.find { it.id.equals(id, ignoreCase = true) || it.macAddress.equals(id, ignoreCase = true) }
            ?.let { return it }
        return runCatching {
            api.getBeaconPlace(baseUrl = baseUrlProvider(), id = id)?.toBeaconNode()
        }.getOrNull()
    }

    override fun clearCache() {
        floorCache.clear()
        allCache = null
    }
}

/**
 * In-memory mock repository for offline UI & trilateration development in `commonMain`,
 * providing normalized (0.0..1.0) iNode beacon placements for any campus floor.
 */
class FakeBeaconRepository : BeaconRepository {
    private val presetByFloor: Map<String, List<BeaconNode>> =
        mapOf(
            "a-f1" to
                listOf(
                    BeaconNode(
                        id = "inode-a1-01",
                        beaconId = "INODE:D0:39:72:A1:01:01",
                        label = "iNode #01 (Korytarz Północ A-1)",
                        x = 0.52f,
                        y = 0.22f,
                        frameType = "iNode",
                        macAddress = "D0:39:72:A1:01:01",
                        buildingId = "a",
                        floorId = "a-f1",
                        txPowerAt1m = -59,
                    ),
                    BeaconNode(
                        id = "inode-a1-02",
                        beaconId = "INODE:D0:39:72:A1:01:02",
                        label = "iNode #02 (Korytarz Środek A-1)",
                        x = 0.56f,
                        y = 0.50f,
                        frameType = "iNode",
                        macAddress = "D0:39:72:A1:01:02",
                        buildingId = "a",
                        floorId = "a-f1",
                        txPowerAt1m = -59,
                    ),
                    BeaconNode(
                        id = "inode-a1-03",
                        beaconId = "INODE:D0:39:72:A1:01:03",
                        label = "iNode #03 (Korytarz Południe A-1)",
                        x = 0.52f,
                        y = 0.78f,
                        frameType = "iNode",
                        macAddress = "D0:39:72:A1:01:03",
                        buildingId = "a",
                        floorId = "a-f1",
                        txPowerAt1m = -59,
                    ),
                ),
        )

    override suspend fun getBeaconsForFloor(
        floorId: String,
        forceRefresh: Boolean,
    ): List<BeaconNode> {
        val key = floorId.lowercase()
        presetByFloor[key]?.let { return it }
        val buildingId = key.substringBefore("-", missingDelimiterValue = "a")
        val codeUpper = buildingId.uppercase()
        return listOf(
            BeaconNode(
                id = "inode-$key-01",
                beaconId = "INODE:D0:39:72:${codeUpper.first().code.toString(16).uppercase()}:00:01",
                label = "iNode #01 ($codeUpper $floorId)",
                x = 0.35f,
                y = 0.25f,
                frameType = "iNode",
                macAddress = "D0:39:72:00:01:01",
                buildingId = buildingId,
                floorId = floorId,
                txPowerAt1m = -59,
            ),
            BeaconNode(
                id = "inode-$key-02",
                beaconId = "INODE:D0:39:72:${codeUpper.first().code.toString(16).uppercase()}:00:02",
                label = "iNode #02 ($codeUpper $floorId)",
                x = 0.65f,
                y = 0.50f,
                frameType = "iNode",
                macAddress = "D0:39:72:00:01:02",
                buildingId = buildingId,
                floorId = floorId,
                txPowerAt1m = -59,
            ),
            BeaconNode(
                id = "inode-$key-03",
                beaconId = "INODE:D0:39:72:${codeUpper.first().code.toString(16).uppercase()}:00:03",
                label = "iNode #03 ($codeUpper $floorId)",
                x = 0.45f,
                y = 0.78f,
                frameType = "iNode",
                macAddress = "D0:39:72:00:01:03",
                buildingId = buildingId,
                floorId = floorId,
                txPowerAt1m = -59,
            ),
        )
    }

    override suspend fun getAllBeacons(forceRefresh: Boolean): List<BeaconNode> = presetByFloor.values.flatten()

    override suspend fun getBeaconPlacement(id: String): BeaconNode? =
        getAllBeacons().find { it.id.equals(id, ignoreCase = true) || it.macAddress.equals(id, ignoreCase = true) }

    override fun clearCache() = Unit
}
