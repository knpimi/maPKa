package pkwmmap.domain.navigation

import pkwmmap.domain.map.OsmData
import pkwmmap.domain.model.GeoBounds
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.OsmBounds
import pkwmmap.domain.model.OsmBuilding
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Supported external navigation systems for guiding users who are outside `map.osm` bounds
 * toward the campus area near Building A.
 */
enum class ExternalNavigationProvider(
    val displayName: String,
    val subtitle: String,
    val preferBrowser: Boolean = false,
) {
    GOOGLE_MAPS(
        displayName = "Google Maps",
        subtitle = "Trasa piesza, komunikacja lub samochód",
    ),
    JAKDOJADE(
        displayName = "Jakdojade.pl",
        subtitle = "Komunikacja miejska (przeglądarka jakdojade.pl)",
        preferBrowser = true,
    ),
    APPLE_MAPS(
        displayName = "Apple Maps",
        subtitle = "Nawigacja Apple",
    ),
    WAZE(
        displayName = "Waze",
        subtitle = "Nawigacja samochodowa",
    ),
    OPENSTREETMAP(
        displayName = "OpenStreetMap",
        subtitle = "Wyznaczanie trasy w przeglądarce",
    ),
}

/**
 * Resolves the campus arrival target located slightly south of Building A (`Bud. A`).
 */
object CampusArrivalPoint {
    private const val BUILDING_A_WAY_ID = 101318626L
    private const val SOUTH_OFFSET_DEGREES = 0.00015

    /** Fallback coordinate just south of Building A (`Bud. A`) in `map.osm`. */
    val FALLBACK_SOUTH_OF_BUILDING_A = GeoPoint(lat = 50.07450, lon = 19.99765)

    fun southOfBuildingA(buildings: List<OsmBuilding>): GeoPoint {
        val buildingA =
            buildings.firstOrNull { it.campusCode == "a" }
                ?: buildings.firstOrNull { it.id == BUILDING_A_WAY_ID }
                ?: buildings.firstOrNull { it.name?.trim()?.equals("Bud. A", ignoreCase = true) == true }
                ?: return FALLBACK_SOUTH_OF_BUILDING_A

        return GeoPoint(
            lat = buildingA.bounds.minLat - SOUTH_OFFSET_DEGREES,
            lon = buildingA.centroid.lon,
        )
    }

    fun southOfBuildingA(data: OsmData): GeoPoint {
        val wayA =
            data.ways.firstOrNull { it.id == BUILDING_A_WAY_ID }
                ?: data.ways.firstOrNull {
                    it.tags.containsKey("building") &&
                        it.tags["name"]?.trim()?.equals("Bud. A", ignoreCase = true) == true
                }
                ?: return FALLBACK_SOUTH_OF_BUILDING_A

        val points = wayA.points
        if (points.isEmpty()) return FALLBACK_SOUTH_OF_BUILDING_A
        val polygon =
            if (points.first() == points.last() && points.size > 3) {
                points.dropLast(1)
            } else {
                points
            }
        val minLat = polygon.minOf { it.lat }
        val avgLon = polygon.sumOf { it.lon } / polygon.size
        return GeoPoint(
            lat = minLat - SOUTH_OFFSET_DEGREES,
            lon = avgLon,
        )
    }
}

/**
 * Evaluates whether a GPS coordinate lies outside the bounds of `map.osm`.
 */
object OutOfBoundsNavigationPolicy {
    fun isOutOfBounds(
        point: GeoPoint,
        bounds: GeoBounds?
    ): Boolean = bounds != null && !bounds.contains(point)

    fun isOutOfBounds(
        point: GeoPoint,
        bounds: OsmBounds?
    ): Boolean = bounds != null && !bounds.contains(point)
}

/**
 * Builds navigation URLs / deep links with user GPS departure and campus arrival coordinates.
 */
object ExternalNavigationUrlBuilder {
    fun buildUrl(
        provider: ExternalNavigationProvider,
        departure: GeoPoint,
        arrival: GeoPoint,
    ): String {
        val depLat = formatCoordinate(departure.lat)
        val depLon = formatCoordinate(departure.lon)
        val arrLat = formatCoordinate(arrival.lat)
        val arrLon = formatCoordinate(arrival.lon)

        return when (provider) {
            ExternalNavigationProvider.GOOGLE_MAPS ->
                "https://www.google.com/maps/dir/?api=1&origin=$depLat,$depLon&destination=$arrLat,$arrLon"

            ExternalNavigationProvider.JAKDOJADE ->
                "https://jakdojade.pl/krakow/Moja%20lokalizacja/Budynek%20A%20PK" +
                    "?fc=$depLat:$depLon&tc=$arrLat:$arrLon" +
                    "&ft=COORDINATE&tt=COORDINATE" +
                    "&fn=Moja%20lokalizacja&tn=Budynek%20A%20PK"

            ExternalNavigationProvider.APPLE_MAPS ->
                "https://maps.apple.com/?saddr=$depLat,$depLon&daddr=$arrLat,$arrLon"

            ExternalNavigationProvider.WAZE ->
                "https://www.waze.com/ul?ll=$arrLat%2C$arrLon&from=$depLat%2C$depLon&navigate=yes"

            ExternalNavigationProvider.OPENSTREETMAP ->
                "https://www.openstreetmap.org/directions?route=$depLat%2C$depLon%3B$arrLat%2C$arrLon"
        }
    }

    internal fun formatCoordinate(value: Double): String {
        val scaled = (value * 1_000_000.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = abs(scaled)
        val integerPart = absScaled / 1_000_000L
        val fractionalPart = (absScaled % 1_000_000L).toString().padStart(6, '0')
        return "$sign$integerPart.$fractionalPart"
    }
}
