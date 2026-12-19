package pkwmmap.domain.map

import pkwmmap.domain.model.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.tan

/** Spherical Web Mercator (EPSG:3857) in meters. OSM data and GPS fixes both use WGS84, so they line up. */
object WebMercator {
    private const val RADIUS = 6378137.0
    private const val DEG = PI / 180.0

    fun x(longitude: Double): Double = RADIUS * longitude * DEG

    /** Mercator Y grows to the north. */
    fun y(latitude: Double): Double = RADIUS * ln(tan(PI / 4 + latitude * DEG / 2))

    /** Mercator meters are stretched by 1/cos(lat) compared to ground meters. */
    fun groundToMercatorFactor(latitude: Double): Double = 1.0 / cos(latitude * DEG)

    fun project(p: GeoPoint): MercatorPoint = MercatorPoint(x(p.lon), y(p.lat))
}

data class MercatorPoint(
    val x: Double,
    val y: Double
)
