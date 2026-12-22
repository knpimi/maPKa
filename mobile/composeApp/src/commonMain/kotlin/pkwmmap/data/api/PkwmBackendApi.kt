package pkwmmap.data.api

import pkwmmap.domain.model.BeaconNode

data class BackendBeaconDto(
    val id: String,
    val mac: String?,
    val name: String,
    val buildingId: String?,
    val floorId: String?,
    val x: Float,
    val y: Float,
    val txPower: Int,
    val isActive: Boolean = true,
    val notes: String? = null,
) {
    fun toBeaconNode(): BeaconNode =
        BeaconNode(
            id = id,
            beaconId = id,
            label = name.ifBlank { id },
            x = x,
            y = y,
            frameType = "iNode",
            macAddress = mac,
            buildingId = buildingId,
            floorId = floorId,
            txPowerAt1m = txPower,
        )
}

data class BackendRoutePointDto(
    val x: Float,
    val y: Float,
)

data class BackendRouteStepDto(
    val stepIndex: Int,
    val buildingId: String?,
    val floorId: String,
    val isOutdoor: Boolean,
    val transitionType: String?,
    val instruction: String,
    val points: List<BackendRoutePointDto>,
)

data class BackendRouteDto(
    val destinationRoomId: String,
    val steps: List<BackendRouteStepDto>,
)

data class BackendFloorDto(
    val id: String,
    val buildingId: String?,
    val number: Int,
    val name: String,
    val widthMeters: Float?,
    val heightMeters: Float?,
    val pathLossExponent: Double?,
    val beacons: List<BackendBeaconDto>,
)

data class BackendSyncResult(
    val reachable: Boolean,
    val healthOk: Boolean,
    val beacons: List<BackendBeaconDto>,
    val statusMessage: String,
)

/**
 * Read-only REST client for PKWMmap Go backend (`/health` and `/api/v1/...`),
 * matching `docs/api-contract.md`.
 */
class PkwmBackendApi(
    private val transport: HttpTransport = createPlatformHttpTransport(),
) {
    suspend fun syncWithBackend(
        baseUrl: String,
        floorId: String? = null,
    ): BackendSyncResult {
        val root = normalizeBaseUrl(baseUrl)
        val health = runCatching { transport.get("$root/health") }
        val healthResp = health.getOrNull()
        if (healthResp == null) {
            val err = health.exceptionOrNull()?.message ?: "brak połączenia"
            return BackendSyncResult(
                reachable = false,
                healthOk = false,
                beacons = emptyList(),
                statusMessage = "Brak połączenia z $root ($err)",
            )
        }

        val healthOk =
            healthResp.isSuccess &&
                (SimpleJson.parseObjectOrNull(healthResp.body)?.str("status") == "ok" || healthResp.body.isNotBlank())

        val beaconsResult = runCatching { getBeacons(root, floorId = floorId) }
        val beacons = beaconsResult.getOrDefault(emptyList())
        val msg =
            when {
                beaconsResult.isSuccess && beacons.isNotEmpty() ->
                    "Połączono z backendem • ${beacons.size} beacon(ów)"
                beaconsResult.isSuccess && healthOk ->
                    "Backend /health OK • 0 beaconów w /api/v1/beacons"
                healthOk ->
                    "Backend /health OK • brak /api/v1/beacons (404)"
                else ->
                    "HTTP ${healthResp.statusCode} z $root"
            }

        return BackendSyncResult(
            reachable = true,
            healthOk = healthOk,
            beacons = beacons,
            statusMessage = msg,
        )
    }

    suspend fun getBeacons(
        baseUrl: String,
        floorId: String? = null,
        buildingId: String? = null,
    ): List<BackendBeaconDto> {
        val root = normalizeBaseUrl(baseUrl)
        val params =
            buildList {
                if (!floorId.isNullOrBlank()) add("floor_id=${encodeQueryParam(floorId)}")
                if (!buildingId.isNullOrBlank()) add("building_id=${encodeQueryParam(buildingId)}")
            }
        val query = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val resp = transport.get("$root/api/v1/beacons$query")
        check(resp.isSuccess) {
            "HTTP ${resp.statusCode} for /api/v1/beacons"
        }
        return parseBeaconsList(resp.body)
    }

    suspend fun getBeaconPlace(
        baseUrl: String,
        id: String,
    ): BackendBeaconDto? {
        val root = normalizeBaseUrl(baseUrl)
        val resp = transport.get("$root/api/v1/beacon/place?id=${encodeQueryParam(id)}")
        if (!resp.isSuccess) return null
        val obj = SimpleJson.parseObjectOrNull(resp.body) ?: return null
        return parseBeacon(obj)
    }

    suspend fun getFloor(
        baseUrl: String,
        floorId: String,
    ): BackendFloorDto? {
        val root = normalizeBaseUrl(baseUrl)
        val resp = transport.get("$root/api/v1/floors/${encodeQueryParam(floorId)}")
        if (!resp.isSuccess) return null
        val obj = SimpleJson.parseObjectOrNull(resp.body) ?: return null
        val beacons = obj.arr("beacons").orEmpty().mapNotNull { (it as? JsonValue.Obj)?.let(::parseBeacon) }
        return BackendFloorDto(
            id = obj.str("id") ?: floorId,
            buildingId = obj.str("building_id"),
            number = obj.int("number") ?: 0,
            name = obj.str("name") ?: floorId,
            widthMeters = obj.float("width_meters"),
            heightMeters = obj.float("height_meters"),
            pathLossExponent = obj.num("path_loss_exponent"),
            beacons = beacons,
        )
    }

    suspend fun getRoute(
        baseUrl: String,
        fromFloor: String,
        fromX: Float,
        fromY: Float,
        toRoomId: String,
        fromBuilding: String? = null,
        accessible: Boolean = false,
    ): BackendRouteDto? {
        val root = normalizeBaseUrl(baseUrl)
        val params =
            buildList {
                add("from_floor=${encodeQueryParam(fromFloor)}")
                add("from_x=$fromX")
                add("from_y=$fromY")
                add("to_room_id=${encodeQueryParam(toRoomId)}")
                if (!fromBuilding.isNullOrBlank()) add("from_building=${encodeQueryParam(fromBuilding)}")
                if (accessible) add("accessible=true")
            }
        val resp = transport.get("$root/api/v1/route?${params.joinToString("&")}")
        if (!resp.isSuccess) return null
        return parseRoute(resp.body)
    }

    internal fun parseBeaconsList(json: String): List<BackendBeaconDto> {
        val parsed = runCatching { SimpleJson.parse(json) }.getOrNull() ?: return emptyList()
        val array =
            when (parsed) {
                is JsonValue.Obj -> parsed.arr("beacons").orEmpty()
                is JsonValue.Arr -> parsed.items
                else -> emptyList()
            }
        return array
            .mapNotNull { (it as? JsonValue.Obj)?.let(::parseBeacon) }
            .filter { it.isActive }
    }

    internal fun parseRoute(json: String): BackendRouteDto? {
        val obj = SimpleJson.parseObjectOrNull(json) ?: return null
        val dest = obj.str("destination_room_id") ?: return null
        val steps =
            obj.arr("steps").orEmpty().mapIndexedNotNull { idx, item ->
                val stepObj = item as? JsonValue.Obj ?: return@mapIndexedNotNull null
                val floorId = stepObj.str("floor_id") ?: return@mapIndexedNotNull null
                val pts =
                    stepObj.arr("points").orEmpty().mapNotNull { ptVal ->
                        val ptObj = ptVal as? JsonValue.Obj ?: return@mapNotNull null
                        val x = ptObj.float("x") ?: return@mapNotNull null
                        val y = ptObj.float("y") ?: return@mapNotNull null
                        BackendRoutePointDto(x = x, y = y)
                    }
                BackendRouteStepDto(
                    stepIndex = stepObj.int("step_index") ?: idx,
                    buildingId = stepObj.str("building_id"),
                    floorId = floorId,
                    isOutdoor = stepObj.bool("is_outdoor") ?: false,
                    transitionType = stepObj.str("transition_type"),
                    instruction = stepObj.str("instruction").orEmpty(),
                    points = pts,
                )
            }
        return BackendRouteDto(destinationRoomId = dest, steps = steps)
    }

    private fun parseBeacon(obj: JsonValue.Obj): BackendBeaconDto? {
        val id = obj.str("id") ?: obj.str("mac") ?: return null
        return BackendBeaconDto(
            id = id,
            mac = obj.str("mac"),
            name = obj.str("name") ?: id,
            buildingId = obj.str("building_id"),
            floorId = obj.str("floor_id"),
            x = obj.float("x") ?: 0.5f,
            y = obj.float("y") ?: 0.5f,
            txPower = obj.int("tx_power") ?: -59,
            isActive = obj.bool("is_active") ?: true,
            notes = obj.str("notes"),
        )
    }

    companion object {
        const val DEFAULT_BASE_URL: String = "http://127.0.0.1:8080"

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return DEFAULT_BASE_URL
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }

        internal fun encodeQueryParam(value: String): String {
            val sb = StringBuilder()
            for (b in value.encodeToByteArray()) {
                val c = b.toInt() and 0xFF
                val safe =
                    (c in 'a'.code..'z'.code) ||
                        (c in 'A'.code..'Z'.code) ||
                        (c in '0'.code..'9'.code) ||
                        c == '-'.code ||
                        c == '_'.code ||
                        c == '.'.code ||
                        c == '~'.code
                if (safe) {
                    sb.append(c.toChar())
                } else {
                    val hex = c.toString(16).uppercase().padStart(2, '0')
                    sb.append('%').append(hex)
                }
            }
            return sb.toString()
        }
    }
}
