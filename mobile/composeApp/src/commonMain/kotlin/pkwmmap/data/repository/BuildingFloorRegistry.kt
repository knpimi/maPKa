package pkwmmap.data.repository

import org.jetbrains.compose.resources.DrawableResource
import pkwmmap.generated.resources.Res
import pkwmmap.generated.resources.building_a_f0
import pkwmmap.generated.resources.building_a_f1
import pkwmmap.generated.resources.building_a_f2
import pkwmmap.generated.resources.building_a_f3
import pkwmmap.generated.resources.building_a_f4
import pkwmmap.generated.resources.building_a_f5
import pkwmmap.generated.resources.building_a_f6
import pkwmmap.generated.resources.building_b_f0
import pkwmmap.generated.resources.building_b_f1
import pkwmmap.generated.resources.building_b_f2
import pkwmmap.generated.resources.building_c_f0
import pkwmmap.generated.resources.building_c_f1
import pkwmmap.generated.resources.building_c_f2
import pkwmmap.generated.resources.building_d_f0
import pkwmmap.generated.resources.building_d_f1
import pkwmmap.generated.resources.building_d_f2
import pkwmmap.generated.resources.building_e_f0
import pkwmmap.generated.resources.building_g_f0
import pkwmmap.generated.resources.building_g_f1
import pkwmmap.generated.resources.building_j_f0
import pkwmmap.generated.resources.building_j_f1
import pkwmmap.generated.resources.building_j_f2
import pkwmmap.generated.resources.building_k_f0
import pkwmmap.generated.resources.building_k_f1
import pkwmmap.generated.resources.building_k_f2

data class FloorRoom(
    val id: String,
    val name: String,
    val type: String,
    val x: Float,
    val y: Float
)

data class FloorInfo(
    val id: String,
    val number: Int,
    val label: String,
    val drawable: DrawableResource,
    val rooms: List<FloorRoom>
)

data class BuildingInfo(
    val code: String,
    val name: String,
    val floors: List<FloorInfo>
)

data class RoomSearchMatch(
    val building: BuildingInfo,
    val floorIndex: Int,
    val floor: FloorInfo,
    val room: FloorRoom
)

object BuildingFloorRegistry {
    private val buildings: Map<String, BuildingInfo> by lazy { buildRegistry() }

    fun allBuildings(): List<BuildingInfo> = buildings.values.toList()

    fun getBuilding(campusCode: String): BuildingInfo? = buildings[campusCode.lowercase()]

    fun getFloor(
        campusCode: String,
        floorNumber: Int
    ): FloorInfo? = getBuilding(campusCode)?.floors?.find { it.number == floorNumber }

    fun defaultFloor(campusCode: String): FloorInfo? = getBuilding(campusCode)?.floors?.firstOrNull()

    fun searchRooms(
        query: String,
        limit: Int = 8
    ): List<RoomSearchMatch> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return emptyList()

        val matches = mutableListOf<RoomSearchMatch>()
        for (building in buildings.values) {
            building.floors.forEachIndexed { floorIndex, floor ->
                for (room in floor.rooms) {
                    val typeLabel = roomTypePolish(room.type)
                    val hay = "${room.name} ${room.id} ${building.name} ${building.code} ${floor.label} $typeLabel".lowercase()
                    if (hay.contains(trimmed)) {
                        matches.add(RoomSearchMatch(building, floorIndex, floor, room))
                        if (matches.size >= limit) return matches
                    }
                }
            }
        }
        return matches
    }

    fun roomTypePolish(type: String): String =
        when (type) {
            "classroom" -> "Sala zajęciowa / Laboratorium"
            "office" -> "Pokój / Dziekanat / Biuro"
            else -> "Strefa wspólna"
        }

    private fun buildRegistry(): Map<String, BuildingInfo> {
        val map = mutableMapOf<String, BuildingInfo>()

        map["a"] =
            BuildingInfo(
                "A",
                "Budynek A",
                listOf(
                    FloorInfo("a-f0", 0, "Parter", Res.drawable.building_a_f0, roomsAF0),
                    FloorInfo("a-f1", 1, "Piętro I", Res.drawable.building_a_f1, roomsAF1),
                    FloorInfo("a-f2", 2, "Piętro II", Res.drawable.building_a_f2, roomsAF2),
                    FloorInfo("a-f3", 3, "Piętro III", Res.drawable.building_a_f3, roomsAF3),
                    FloorInfo("a-f4", 4, "Piętro IV", Res.drawable.building_a_f4, roomsAF4),
                    FloorInfo("a-f5", 5, "Piętro V", Res.drawable.building_a_f5, roomsAF5),
                    FloorInfo("a-f6", 6, "Piętro VI", Res.drawable.building_a_f6, roomsAF6),
                )
            )

        map["b"] =
            BuildingInfo(
                "B",
                "Budynek B",
                listOf(
                    FloorInfo("b-f0", 0, "Parter", Res.drawable.building_b_f0, roomsBF0),
                    FloorInfo("b-f1", 1, "Piętro I", Res.drawable.building_b_f1, roomsBF1),
                    FloorInfo("b-f2", 2, "Piętro II", Res.drawable.building_b_f2, roomsBF2),
                )
            )

        map["c"] =
            BuildingInfo(
                "C",
                "Budynek C",
                listOf(
                    FloorInfo("c-f0", 0, "Parter", Res.drawable.building_c_f0, roomsCF0),
                    FloorInfo("c-f1", 1, "Piętro I", Res.drawable.building_c_f1, roomsCF1),
                    FloorInfo("c-f2", 2, "Piętro II", Res.drawable.building_c_f2, roomsCF2),
                )
            )

        map["d"] =
            BuildingInfo(
                "D",
                "Budynek D",
                listOf(
                    FloorInfo("d-f0", 0, "Parter", Res.drawable.building_d_f0, roomsDF0),
                    FloorInfo("d-f1", 1, "Piętro I", Res.drawable.building_d_f1, roomsDF1),
                    FloorInfo("d-f2", 2, "Piętro II", Res.drawable.building_d_f2, roomsDF2),
                )
            )

        map["e"] =
            BuildingInfo(
                "E",
                "Budynek E",
                listOf(
                    FloorInfo("e-f0", 0, "Parter", Res.drawable.building_e_f0, roomsEF0),
                )
            )

        map["g"] =
            BuildingInfo(
                "G",
                "Budynek G",
                listOf(
                    FloorInfo("g-f0", 0, "Parter", Res.drawable.building_g_f0, roomsGF0),
                    FloorInfo("g-f1", 1, "Piętro I", Res.drawable.building_g_f1, roomsGF1),
                )
            )

        map["j"] =
            BuildingInfo(
                "J",
                "Budynek J",
                listOf(
                    FloorInfo("j-f0", 0, "Parter", Res.drawable.building_j_f0, roomsJF0),
                    FloorInfo("j-f1", 1, "Piętro I", Res.drawable.building_j_f1, roomsJF1),
                    FloorInfo("j-f2", 2, "Piętro II", Res.drawable.building_j_f2, roomsJF2),
                )
            )

        map["k"] =
            BuildingInfo(
                "K",
                "Budynek K",
                listOf(
                    FloorInfo("k-f0", 0, "Parter", Res.drawable.building_k_f0, roomsKF0),
                    FloorInfo("k-f1", 1, "Piętro I", Res.drawable.building_k_f1, roomsKF1),
                    FloorInfo("k-f2", 2, "Piętro II", Res.drawable.building_k_f2, roomsKF2),
                )
            )

        return map
    }

    private fun r(
        id: String,
        x: Float,
        y: Float,
        type: String = "classroom"
    ) = FloorRoom(id, id, type, x, y)

    private val roomsAF0 =
        listOf(
            r("A07", 0.45f, 0.06f),
            r("A04", 0.30f, 0.14f),
            r("A03", 0.30f, 0.20f),
            r("A02", 0.30f, 0.27f),
            r("A22", 0.30f, 0.58f),
            r("A20", 0.30f, 0.68f),
            r("A08", 0.88f, 0.10f, "office"),
            r("A09", 0.88f, 0.16f, "office"),
            r("A10", 0.80f, 0.23f, "office"),
            r("A11", 0.90f, 0.23f, "office"),
            r("A14", 0.75f, 0.46f, "office"),
            r("A15", 0.75f, 0.50f, "office"),
            r("A19", 0.20f, 0.76f, "office"),
            r("A16", 0.68f, 0.80f, "office"),
            r("A17", 0.78f, 0.80f, "office"),
            r("A18", 0.88f, 0.80f, "office"),
        )

    private val roomsAF1 =
        listOf(
            r("A109", 0.40f, 0.05f),
            r("A104", 0.30f, 0.14f),
            r("A103", 0.30f, 0.20f),
            r("A102", 0.30f, 0.27f),
            r("A123", 0.40f, 0.56f, "other"),
            r("A124", 0.40f, 0.72f),
            r("A111", 0.72f, 0.10f, "office"),
            r("A112", 0.82f, 0.10f, "office"),
            r("A114", 0.82f, 0.17f, "office"),
            r("A115", 0.82f, 0.22f, "office"),
            r("A116", 0.82f, 0.27f, "office"),
            r("A117", 0.82f, 0.32f, "office"),
            r("A118", 0.80f, 0.39f, "office"),
            r("A137", 0.25f, 0.46f, "office"),
        )

    private val roomsAF2 =
        listOf(
            r("A209", 0.40f, 0.05f),
            r("A204", 0.30f, 0.14f),
            r("A203", 0.30f, 0.20f),
            r("A202", 0.30f, 0.27f),
            r("A230", 0.40f, 0.55f),
            r("A231", 0.40f, 0.63f),
            r("A232", 0.40f, 0.72f),
            r("A227", 0.45f, 0.92f),
            r("A210", 0.88f, 0.08f, "office"),
            r("A211", 0.88f, 0.11f, "office"),
            r("A212", 0.88f, 0.14f, "office"),
            r("A213", 0.88f, 0.17f, "office"),
            r("A233", 0.20f, 0.44f, "office"),
        )

    private val roomsAF3 =
        listOf(
            r("A307", 0.45f, 0.05f),
            r("A303", 0.30f, 0.14f),
            r("A302", 0.30f, 0.24f),
            r("A338", 0.40f, 0.52f),
            r("A336", 0.40f, 0.64f),
            r("A331", 0.45f, 0.93f),
            r("A317", 0.72f, 0.36f),
            r("A308", 0.88f, 0.09f, "office"),
            r("A309", 0.88f, 0.12f, "office"),
            r("A310", 0.88f, 0.15f, "office"),
            r("A340", 0.25f, 0.44f, "office"),
        )

    private val roomsAF4 =
        listOf(
            r("A409", 0.45f, 0.05f),
            r("A404", 0.30f, 0.14f),
            r("A403", 0.30f, 0.20f),
            r("A402", 0.30f, 0.27f),
            r("A440", 0.40f, 0.52f),
            r("A437", 0.40f, 0.64f),
            r("A433", 0.45f, 0.93f),
            r("A410", 0.88f, 0.08f, "office"),
            r("A441", 0.25f, 0.44f, "office"),
        )

    private val roomsAF5 =
        listOf(
            r("A507", 0.50f, 0.03f),
            r("A504", 0.30f, 0.14f),
            r("A503", 0.30f, 0.20f),
            r("A502", 0.30f, 0.27f),
            r("A538", 0.40f, 0.52f),
            r("A535", 0.40f, 0.64f),
            r("A531", 0.45f, 0.93f),
            r("A508", 0.88f, 0.09f, "office"),
            r("A539", 0.25f, 0.44f, "office"),
        )

    private val roomsAF6 =
        listOf(
            r("A607", 0.45f, 0.05f),
            r("A604", 0.30f, 0.14f),
            r("A602", 0.30f, 0.24f),
            r("A638", 0.40f, 0.50f),
            r("A636", 0.40f, 0.60f),
            r("A635", 0.40f, 0.66f),
            r("A608", 0.88f, 0.08f, "office"),
            r("A640", 0.25f, 0.42f, "office"),
        )

    private val roomsBF0 =
        listOf(
            r("B02", 0.68f, 0.14f),
            r("B04", 0.68f, 0.26f),
            r("B06", 0.68f, 0.38f),
            r("B08", 0.68f, 0.50f),
            r("B10", 0.68f, 0.62f),
            r("B12", 0.68f, 0.76f),
            r("B03", 0.22f, 0.22f, "office"),
            r("B05", 0.22f, 0.36f, "office"),
            r("B07", 0.22f, 0.46f, "office"),
            r("B09", 0.22f, 0.56f, "office"),
            r("B11", 0.22f, 0.72f, "office"),
            r("B13", 0.22f, 0.90f, "office"),
        )

    private val roomsBF1 =
        listOf(
            r("B102", 0.82f, 0.18f),
            r("B104", 0.82f, 0.28f),
            r("B106", 0.82f, 0.38f),
            r("B110", 0.82f, 0.58f),
            r("B112", 0.82f, 0.72f),
            r("B101", 0.60f, 0.18f, "office"),
            r("B103", 0.60f, 0.26f, "office"),
            r("B105a", 0.56f, 0.34f, "office"),
            r("B107", 0.56f, 0.46f, "office"),
            r("B114", 0.56f, 0.10f, "office"),
            r("B118", 0.15f, 0.08f, "office"),
        )

    private val roomsBF2 =
        listOf(
            r("B201", 0.72f, 0.04f),
            r("B202", 0.72f, 0.14f),
            r("B204", 0.72f, 0.24f),
            r("B206", 0.72f, 0.34f),
            r("B208", 0.72f, 0.42f),
            r("B210", 0.72f, 0.52f),
            r("B212", 0.72f, 0.64f),
            r("B216", 0.72f, 0.90f),
            r("B203", 0.22f, 0.16f, "office"),
            r("B209", 0.30f, 0.40f, "office"),
            r("B211", 0.30f, 0.52f, "office"),
            r("B213", 0.30f, 0.62f, "office"),
        )

    private val roomsCF0 =
        listOf(
            r("Aula C", 0.50f, 0.35f),
            r("C01", 0.40f, 0.68f),
        )

    private val roomsCF1 =
        listOf(
            r("C102", 0.72f, 0.50f),
            r("C104", 0.72f, 0.64f),
            r("C106", 0.72f, 0.78f),
            r("C101a", 0.25f, 0.50f, "office"),
            r("C101b", 0.25f, 0.55f, "office"),
            r("C103a", 0.25f, 0.62f, "office"),
            r("C105a", 0.25f, 0.72f, "office"),
            r("C107", 0.35f, 0.86f, "office"),
        )

    private val roomsCF2 =
        listOf(
            r("C201", 0.72f, 0.04f),
            r("C202", 0.72f, 0.14f),
            r("C204", 0.72f, 0.24f),
            r("C206", 0.72f, 0.34f),
            r("C208", 0.72f, 0.44f),
            r("C212", 0.72f, 0.64f),
            r("C216", 0.72f, 0.90f),
            r("C203", 0.25f, 0.14f, "office"),
            r("C213", 0.25f, 0.62f, "office"),
        )

    private val roomsDF0 =
        listOf(
            r("D02a", 0.72f, 0.10f),
            r("D02b", 0.72f, 0.20f),
            r("D04", 0.72f, 0.32f),
            r("D06", 0.72f, 0.46f),
            r("D08", 0.72f, 0.60f),
            r("D10", 0.72f, 0.76f),
            r("D01", 0.30f, 0.14f, "office"),
            r("D03", 0.30f, 0.24f, "office"),
            r("D05", 0.30f, 0.34f, "office"),
            r("D07", 0.30f, 0.48f, "office"),
            r("D09", 0.30f, 0.60f, "office"),
            r("D11", 0.30f, 0.72f, "office"),
        )

    private val roomsDF1 =
        listOf(
            r("D102", 0.75f, 0.12f),
            r("D104", 0.75f, 0.24f),
            r("D106", 0.75f, 0.36f),
            r("D108", 0.75f, 0.48f),
            r("D110", 0.75f, 0.58f),
            r("D112", 0.75f, 0.72f),
            r("D101a", 0.28f, 0.12f, "office"),
            r("D103", 0.28f, 0.24f, "office"),
            r("D105a", 0.28f, 0.32f, "office"),
            r("D107a", 0.28f, 0.44f, "office"),
            r("D109a", 0.28f, 0.56f, "office"),
            r("D111", 0.28f, 0.68f, "office"),
        )

    private val roomsDF2 =
        listOf(
            r("D201", 0.75f, 0.04f),
            r("D202", 0.75f, 0.14f),
            r("D204", 0.75f, 0.24f),
            r("D206", 0.75f, 0.34f),
            r("D208", 0.75f, 0.44f),
            r("D210", 0.75f, 0.56f),
            r("D212", 0.75f, 0.68f),
            r("D216", 0.75f, 0.90f),
            r("D203", 0.25f, 0.14f, "office"),
            r("D205", 0.25f, 0.24f, "office"),
            r("D207", 0.25f, 0.34f, "office"),
            r("D211", 0.25f, 0.54f, "office"),
        )

    private val roomsEF0 =
        listOf(
            r("E01", 0.13f, 0.15f),
            r("E02", 0.04f, 0.15f),
            r("E03", 0.13f, 0.40f),
            r("E04", 0.13f, 0.65f),
            r("E06", 0.50f, 0.68f),
            r("E07a", 0.50f, 0.15f),
            r("E08", 0.68f, 0.15f),
            r("E09", 0.72f, 0.48f),
            r("E10", 0.88f, 0.15f),
            r("E11", 0.88f, 0.38f),
            r("E12", 0.88f, 0.68f),
            r("E91", 0.26f, 0.78f),
            r("E92", 0.26f, 0.65f),
            r("E93", 0.30f, 0.40f),
        )

    private val roomsGF0 =
        listOf(
            r("G18", 0.42f, 0.22f),
            r("G19", 0.10f, 0.46f),
            r("G23", 0.42f, 0.68f),
            r("G25", 0.80f, 0.46f),
        )

    private val roomsGF1 =
        listOf(
            r("G110", 0.45f, 0.62f),
            r("G127", 0.55f, 0.48f),
            r("G140", 0.55f, 0.22f),
            r("G160", 0.55f, 0.06f),
            r("G121", 0.60f, 0.90f),
            r("G122", 0.42f, 0.90f),
            r("G102", 0.15f, 0.86f, "office"),
            r("G107", 0.15f, 0.62f, "office"),
            r("G109", 0.15f, 0.48f, "office"),
            r("G116", 0.85f, 0.56f, "office"),
            r("G131", 0.15f, 0.42f, "office"),
            r("G137", 0.15f, 0.14f, "office"),
            r("G150", 0.85f, 0.34f, "office"),
            r("G155", 0.85f, 0.12f, "office"),
        )

    private val roomsJF0 =
        listOf(
            r("J29", 0.30f, 0.16f),
            r("J37", 0.60f, 0.10f),
            r("ID:8", 0.35f, 0.30f),
            r("ID:9", 0.35f, 0.42f),
            r("ID:10", 0.35f, 0.52f),
            r("ID:11", 0.35f, 0.62f),
            r("ID:12", 0.35f, 0.74f),
            r("ID:13", 0.15f, 0.86f),
        )

    private val roomsJF1 =
        listOf(
            r("J108.1", 0.42f, 0.14f),
            r("J108.2", 0.55f, 0.26f),
            r("J113", 0.72f, 0.12f),
            r("J107.1", 0.55f, 0.42f),
            r("J107.2", 0.55f, 0.52f),
            r("J106", 0.55f, 0.68f),
            r("J105", 0.55f, 0.90f),
            r("J104", 0.15f, 0.90f),
            r("J101", 0.12f, 0.14f, "office"),
            r("J102", 0.12f, 0.26f, "office"),
        )

    private val roomsJF2 =
        listOf(
            r("J213", 0.75f, 0.04f),
            r("J212.2", 0.75f, 0.14f),
            r("J212.1", 0.75f, 0.22f),
            r("J211", 0.75f, 0.36f),
            r("J210", 0.75f, 0.50f),
            r("J209", 0.75f, 0.60f),
            r("J207.1", 0.55f, 0.90f),
            r("J201", 0.20f, 0.10f, "office"),
            r("J202", 0.25f, 0.24f, "office"),
            r("J205", 0.25f, 0.56f, "office"),
            r("J206", 0.25f, 0.68f, "office"),
        )

    private val roomsKF0 =
        listOf(
            r("1/21", 0.80f, 0.06f),
            r("1/23", 0.62f, 0.06f),
            r("1/24", 0.50f, 0.06f),
            r("K37", 0.42f, 0.22f),
            r("K38", 0.15f, 0.22f, "office"),
            r("ID:9", 0.38f, 0.38f),
            r("ID:10", 0.38f, 0.52f),
            r("ID:11", 0.38f, 0.64f),
            r("K42", 0.42f, 0.78f, "office"),
        )

    private val roomsKF1 =
        listOf(
            r("K120", 0.55f, 0.06f),
            r("K118", 0.50f, 0.42f),
            r("K117", 0.50f, 0.60f),
            r("K116", 0.50f, 0.80f),
            r("K111", 0.12f, 0.20f, "office"),
            r("K112", 0.12f, 0.28f, "office"),
            r("K113", 0.12f, 0.36f, "office"),
            r("K114", 0.12f, 0.44f, "office"),
            r("K115", 0.12f, 0.60f, "office"),
            r("K119a", 0.42f, 0.16f, "office"),
            r("K119b", 0.42f, 0.22f, "office"),
            r("ID:18", 0.68f, 0.06f),
            r("ID:19", 0.80f, 0.06f),
        )

    private val roomsKF2 =
        listOf(
            r("K227", 0.60f, 0.04f),
            r("K223", 0.75f, 0.36f),
            r("K222a", 0.75f, 0.52f),
            r("K222b", 0.75f, 0.44f),
            r("K214", 0.25f, 0.10f, "office"),
            r("K215", 0.25f, 0.18f, "office"),
            r("K216", 0.25f, 0.26f, "office"),
            r("K217a", 0.25f, 0.36f, "office"),
            r("K218", 0.25f, 0.50f, "office"),
            r("K219", 0.25f, 0.60f, "office"),
            r("K226a", 0.75f, 0.08f, "office"),
            r("K221", 0.75f, 0.62f, "office"),
        )
}
