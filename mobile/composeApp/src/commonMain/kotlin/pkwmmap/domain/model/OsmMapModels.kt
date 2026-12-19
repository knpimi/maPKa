package pkwmmap.domain.model

/**
 * Geographic WGS-84 coordinate in decimal degrees.
 */
data class GeoPoint(
    val lat: Double,
    val lon: Double
)

/**
 * Geographic bounding box in WGS-84 coordinates.
 */
data class OsmBounds(
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double
) {
    fun contains(point: GeoPoint): Boolean = point.lat in minLat..maxLat && point.lon in minLon..maxLon

    val center: GeoPoint
        get() =
            GeoPoint(
                lat = (minLat + maxLat) / 2.0,
                lon = (minLon + maxLon) / 2.0
            )
}

/**
 * Building footprint extracted from an OSM `way` tagged with `building=*`.
 */
data class OsmBuilding(
    val id: Long,
    val name: String?,
    val buildingType: String,
    val levels: Int? = null,
    val minLevel: Int? = null,
    val campusCode: String? = null,
    val polygon: List<GeoPoint>,
    val centroid: GeoPoint,
    val bounds: OsmBounds
) {
    val displayName: String
        get() = name?.takeIf { it.isNotBlank() } ?: "Budynek #$id"

    val isElevatedOnly: Boolean
        get() = minLevel != null && minLevel > 0
}

/**
 * Road, footway, or path polyline extracted from an OSM `way` tagged with `highway=*`.
 */
data class OsmRoad(
    val id: Long,
    val highwayType: String,
    val name: String?,
    val points: List<GeoPoint>
)

/**
 * Landuse/leisure/amenity area kind rendered as background fill on the OSM map.
 */
enum class OsmAreaKind {
    CAMPUS,
    GRASS,
    FOREST,
    PARK,
    PARKING
}

/**
 * Polygon area extracted from OSM `landuse`, `leisure`, `natural`, or `amenity` tags.
 */
data class OsmArea(
    val id: Long,
    val kind: OsmAreaKind,
    val name: String?,
    val polygon: List<GeoPoint>
)

/**
 * Parsed OpenStreetMap dataset loaded from `map.osm`.
 */
data class OsmMapData(
    val bounds: OsmBounds,
    val buildings: List<OsmBuilding>,
    val roads: List<OsmRoad>,
    val areas: List<OsmArea>
)

/**
 * Active map display mode. Entering an OSM building switches off [OutdoorOsm]
 * and displays [IndoorBuildingPlan].
 */
sealed interface MapDisplayMode {
    data object OutdoorOsm : MapDisplayMode

    data class IndoorBuildingPlan(
        val building: OsmBuilding
    ) : MapDisplayMode
}

/**
 * Source of user coordinates displayed on the map.
 */
enum class LocationSourceMode {
    SIMULATED,
    GPS
}
