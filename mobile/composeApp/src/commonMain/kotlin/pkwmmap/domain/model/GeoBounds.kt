package pkwmmap.domain.model

data class GeoBounds(
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
) {
    fun contains(
        point: GeoPoint,
        marginDegrees: Double = 0.0
    ): Boolean =
        point.lat in (minLat - marginDegrees)..(maxLat + marginDegrees) &&
            point.lon in (minLon - marginDegrees)..(maxLon + marginDegrees)
}
