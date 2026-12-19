package pkwmmap.domain.map

import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.MapDisplayMode
import pkwmmap.domain.model.OsmBuilding
import kotlin.math.abs

/**
 * Geometric point-in-polygon detector for switching between OpenStreetMap outdoor mode
 * and indoor building plan mode.
 */
object OsmBuildingDetector {
    private const val BOUNDARY_EPSILON = 1e-10

    /**
     * Resolves the active [MapDisplayMode] for [point] against parsed OSM [buildings].
     */
    fun resolveMapMode(
        point: GeoPoint?,
        buildings: List<OsmBuilding>,
        includeElevated: Boolean = false
    ): MapDisplayMode {
        val building = point?.let { findBuildingAt(it, buildings, includeElevated) }
        return if (building != null) {
            MapDisplayMode.IndoorBuildingPlan(building)
        } else {
            MapDisplayMode.OutdoorOsm
        }
    }

    /**
     * Returns the OSM building whose footprint polygon contains [point], or `null` if outdoors.
     * Elevated-only structures (`building:min_level > 0`, e.g. skybridges) are ignored at ground
     * level unless [includeElevated] is `true`.
     */
    fun findBuildingAt(
        point: GeoPoint,
        buildings: List<OsmBuilding>,
        includeElevated: Boolean = false
    ): OsmBuilding? {
        val matches =
            buildings.filter { building ->
                (includeElevated || !building.isElevatedOnly) &&
                    building.bounds.contains(point) &&
                    containsPoint(building.polygon, point)
            }
        return matches.firstOrNull { !it.name.isNullOrBlank() } ?: matches.firstOrNull()
    }

    /**
     * Ray-casting point-in-polygon check (inclusive of polygon edges).
     */
    fun containsPoint(
        polygon: List<GeoPoint>,
        point: GeoPoint
    ): Boolean {
        if (polygon.size < 3) return false

        var inside = false
        var previousIndex = polygon.lastIndex
        for (currentIndex in polygon.indices) {
            val a = polygon[currentIndex]
            val b = polygon[previousIndex]
            if (isPointOnSegment(point, a, b)) return true

            val intersectsLat = (a.lat > point.lat) != (b.lat > point.lat)
            if (intersectsLat) {
                val intersectionLon =
                    (b.lon - a.lon) * (point.lat - a.lat) / (b.lat - a.lat) + a.lon
                if (point.lon < intersectionLon) {
                    inside = !inside
                }
            }
            previousIndex = currentIndex
        }
        return inside
    }

    /**
     * Computes a nearby point outside [building] (and outside any other ground-level building in [buildings]).
     */
    fun pointJustOutside(
        building: OsmBuilding,
        buildings: List<OsmBuilding> = emptyList(),
        marginDegrees: Double = 0.00012
    ): GeoPoint {
        val candidates =
            listOf(
                GeoPoint(lat = building.bounds.minLat - marginDegrees, lon = building.centroid.lon),
                GeoPoint(lat = building.bounds.maxLat + marginDegrees, lon = building.centroid.lon),
                GeoPoint(lat = building.centroid.lat, lon = building.bounds.minLon - marginDegrees),
                GeoPoint(lat = building.centroid.lat, lon = building.bounds.maxLon + marginDegrees)
            )
        return candidates.firstOrNull { findBuildingAt(it, buildings) == null } ?: candidates.first()
    }

    private fun isPointOnSegment(
        p: GeoPoint,
        a: GeoPoint,
        b: GeoPoint
    ): Boolean {
        val cross = (p.lat - a.lat) * (b.lon - a.lon) - (p.lon - a.lon) * (b.lat - a.lat)
        if (abs(cross) > BOUNDARY_EPSILON) return false

        val minLat = minOf(a.lat, b.lat) - BOUNDARY_EPSILON
        val maxLat = maxOf(a.lat, b.lat) + BOUNDARY_EPSILON
        val minLon = minOf(a.lon, b.lon) - BOUNDARY_EPSILON
        val maxLon = maxOf(a.lon, b.lon) + BOUNDARY_EPSILON
        return p.lat in minLat..maxLat && p.lon in minLon..maxLon
    }
}
