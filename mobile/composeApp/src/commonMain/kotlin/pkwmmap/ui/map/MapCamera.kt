package pkwmmap.ui.map

import pkwmmap.domain.map.MapScene
import kotlin.math.max
import kotlin.math.min

/**
 * View onto the map: [centerX]/[centerY] is the Web Mercator point shown in the middle of the
 * viewport, [scale] is pixels per Mercator meter. North is always up.
 */
data class MapCamera(
    val centerX: Double,
    val centerY: Double,
    val scale: Double
) {
    fun toScreenX(
        x: Double,
        viewportWidth: Float
    ): Float = ((x - centerX) * scale + viewportWidth / 2f).toFloat()

    fun toScreenY(
        y: Double,
        viewportHeight: Float
    ): Float = (viewportHeight / 2f - (y - centerY) * scale).toFloat()

    /** Pan by a screen-space delta (finger moves right => map moves right). */
    fun panned(
        dxPx: Float,
        dyPx: Float
    ): MapCamera = copy(centerX = centerX - dxPx / scale, centerY = centerY + dyPx / scale)

    /** Zoom around a screen point so that the point under the fingers stays put. */
    fun zoomed(
        factor: Double,
        focusX: Float,
        focusY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        minScale: Double,
        maxScale: Double
    ): MapCamera {
        val newScale = (scale * factor).coerceIn(minScale, maxScale)
        val worldX = centerX + (focusX - viewportWidth / 2f) / scale
        val worldY = centerY - (focusY - viewportHeight / 2f) / scale
        return MapCamera(
            centerX = worldX - (focusX - viewportWidth / 2f) / newScale,
            centerY = worldY + (focusY - viewportHeight / 2f) / newScale,
            scale = newScale,
        )
    }

    /**
     * Keeps the map sheet on screen: when the sheet is larger than the viewport its edges cannot be
     * dragged inside the viewport (beyond a small margin); when smaller, it stays centered.
     */
    fun clampedTo(
        scene: MapScene,
        viewportWidth: Float,
        viewportHeight: Float,
        marginPx: Float = 48f
    ): MapCamera {
        fun axis(
            center: Double,
            min: Double,
            max: Double,
            viewportPx: Float
        ): Double {
            val half = viewportPx / 2.0 / scale
            val margin = marginPx / scale
            val lo = min + half - margin
            val hi = max - half + margin
            return if (lo > hi) (min + max) / 2 else center.coerceIn(lo, hi)
        }
        return copy(
            centerX = axis(centerX, scene.minX, scene.maxX, viewportWidth),
            centerY = axis(centerY, scene.minY, scene.maxY, viewportHeight),
        )
    }

    companion object {
        fun fit(
            scene: MapScene,
            viewportWidth: Float,
            viewportHeight: Float
        ): MapCamera {
            val s = min(viewportWidth / scene.width, viewportHeight / scene.height) * 0.95
            return MapCamera((scene.minX + scene.maxX) / 2, (scene.minY + scene.maxY) / 2, max(s, 1e-6))
        }
    }
}
