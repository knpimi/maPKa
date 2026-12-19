package pkwmmap.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pkwmmap.domain.map.FeatureKind
import pkwmmap.domain.map.MapFeature
import pkwmmap.domain.map.MapScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val labelKinds = setOf(FeatureKind.Building, FeatureKind.RoadMajor, FeatureKind.RoadMinor, FeatureKind.Service)

/**
 * Draws building names (centered in the footprint) and street names (along the road) from the OSM
 * `name` tag. Labels that do not fit their feature or collide with an already placed label are skipped,
 * so more of them appear as the user zooms in.
 */
internal fun DrawScope.drawLabels(
    scene: MapScene,
    camera: MapCamera,
    measurer: TextMeasurer,
    fontFamily: FontFamily
) {
    val w = size.width
    val h = size.height
    val viewport = Rect(0f, 0f, w, h)
    val halfW = w / 2.0 / camera.scale
    val halfH = h / 2.0 / camera.scale
    val placed = ArrayList<Rect>()

    val buildingStyle =
        TextStyle(
            fontFamily = fontFamily,
            fontSize = 12.sp,
            color = Color(0xFF4A3B30),
            textAlign = TextAlign.Center
        )
    val roadStyle = TextStyle(fontFamily = fontFamily, fontSize = 11.sp, color = Color(0xFF2B2B2B))
    val maxBuildingLabelWidth = 110.dp.toPx().toInt()
    val minBuildingWidthPx = 24.dp.toPx()

    // scene.features is sorted by kind, so buildings are labeled before major roads, then minor ones.
    for (f in scene.features) {
        val name = f.name ?: continue
        val visible = f.kind in labelKinds && !f.isOutsideViewport(camera, halfW, halfH)
        if (visible) {
            if (f.kind == FeatureKind.Building) {
                drawBuildingLabel(
                    feature = f,
                    name = name,
                    camera = camera,
                    viewport = viewport,
                    measurer = measurer,
                    buildingStyle = buildingStyle,
                    maxWidth = maxBuildingLabelWidth,
                    minBuildingWidthPx = minBuildingWidthPx,
                    placed = placed
                )
            } else {
                drawRoadLabel(f, name, camera, measurer, roadStyle, placed)
            }
        }
    }
}

private fun MapFeature.isOutsideViewport(
    camera: MapCamera,
    halfW: Double,
    halfH: Double
): Boolean {
    val outsideX = maxX < camera.centerX - halfW || minX > camera.centerX + halfW
    val outsideY = maxY < camera.centerY - halfH || minY > camera.centerY + halfH
    return outsideX || outsideY
}

private fun DrawScope.drawBuildingLabel(
    feature: MapFeature,
    name: String,
    camera: MapCamera,
    viewport: Rect,
    measurer: TextMeasurer,
    buildingStyle: TextStyle,
    maxWidth: Int,
    minBuildingWidthPx: Float,
    placed: MutableList<Rect>
) {
    val bw = ((feature.maxX - feature.minX) * camera.scale).toFloat()
    val bh = ((feature.maxY - feature.minY) * camera.scale).toFloat()
    if (bw < minBuildingWidthPx) return
    val layout = measurer.measure(name, buildingStyle, constraints = Constraints(maxWidth = maxWidth))
    val fits = layout.size.width <= bw * 1.1f && layout.size.height <= bh * 1.1f
    if (!fits && camera.scale < 3.0) return
    val (cx, cy) = centroid(feature)
    val center = Offset(camera.toScreenX(cx, size.width), camera.toScreenY(cy, size.height))
    val rect =
        Rect(
            center.x - layout.size.width / 2f,
            center.y - layout.size.height / 2f,
            center.x + layout.size.width / 2f,
            center.y + layout.size.height / 2f
        )
    if (!viewport.contains(rect.center) || placed.any { it.overlaps(rect) }) return
    placed += rect
    val topLeft = rect.topLeft
    val haloLayout =
        measurer.measure(
            name,
            buildingStyle.copy(color = Color.White),
            constraints = Constraints(maxWidth = maxWidth)
        )
    drawHalo(haloLayout, topLeft)
    drawText(layout, topLeft = topLeft)
}

private fun DrawScope.drawRoadLabel(
    feature: MapFeature,
    name: String,
    camera: MapCamera,
    measurer: TextMeasurer,
    roadStyle: TextStyle,
    placed: MutableList<Rect>
) {
    val layout = measurer.measure(name, roadStyle, maxLines = 1)
    val seg = longestVisibleSegment(feature, camera, size.width, size.height) ?: return
    if (seg.length < layout.size.width * 1.15f) return
    val haloLayout = measurer.measure(name, roadStyle.copy(color = Color.White), maxLines = 1)
    drawAlongRoad(layout, haloLayout, seg, placed)
}

private class Segment(
    val mid: Offset,
    val angleDeg: Float,
    val length: Float
)

private fun longestVisibleSegment(
    f: MapFeature,
    camera: MapCamera,
    w: Float,
    h: Float
): Segment? {
    var best: Segment? = null
    val c = f.coords
    var i = 0
    var px = camera.toScreenX(c[0], w)
    var py = camera.toScreenY(c[1], h)
    i = 2
    while (i < c.size) {
        val x = camera.toScreenX(c[i], w)
        val y = camera.toScreenY(c[i + 1], h)
        val mx = (px + x) / 2
        val my = (py + y) / 2
        val len = hypot(x - px, y - py)
        val inViewport = mx in 0f..w && my in 0f..h
        val isLonger = best == null || len > best.length
        if (inViewport && isLonger) {
            var deg = (atan2((y - py).toDouble(), (x - px).toDouble()) * 180 / PI).toFloat()
            if (deg > 90f) {
                deg -= 180f
            } else if (deg < -90f) {
                deg += 180f // keep text upright
            }
            best = Segment(Offset(mx, my), deg, len)
        }
        px = x
        py = y
        i += 2
    }
    return best
}

private fun DrawScope.drawAlongRoad(
    layout: TextLayoutResult,
    haloLayout: TextLayoutResult,
    seg: Segment,
    placed: MutableList<Rect>,
) {
    val tw = layout.size.width.toFloat()
    val th = layout.size.height.toFloat()
    val rad = seg.angleDeg * PI / 180
    val ex = (tw * abs(cos(rad)) + th * abs(sin(rad))).toFloat() / 2
    val ey = (tw * abs(sin(rad)) + th * abs(cos(rad))).toFloat() / 2
    val rect = Rect(seg.mid.x - ex, seg.mid.y - ey, seg.mid.x + ex, seg.mid.y + ey)
    if (placed.any { it.overlaps(rect) }) return
    placed += rect
    val topLeft = Offset(seg.mid.x - tw / 2, seg.mid.y - th / 2)
    rotate(seg.angleDeg, pivot = seg.mid) {
        drawHalo(haloLayout, topLeft)
        drawText(layout, topLeft = topLeft)
    }
}

/** Area centroid (shoelace); falls back to the bounding-box center for degenerate polygons. */
private fun centroid(f: MapFeature): Pair<Double, Double> {
    val c = f.coords
    var a = 0.0
    var cx = 0.0
    var cy = 0.0
    val n = c.size / 2
    // Shift to the bbox min to keep the numbers small.
    for (k in 0 until n - 1) {
        val x0 = c[k * 2] - f.minX
        val y0 = c[k * 2 + 1] - f.minY
        val x1 = c[(k + 1) * 2] - f.minX
        val y1 = c[(k + 1) * 2 + 1] - f.minY
        val cross = x0 * y1 - x1 * y0
        a += cross
        cx += (x0 + x1) * cross
        cy += (y0 + y1) * cross
    }
    if (abs(a) < 1e-9) return (f.minX + f.maxX) / 2 to (f.minY + f.maxY) / 2
    return f.minX + cx / (3 * a) to f.minY + cy / (3 * a)
}

/** White outline made of 8 copies of the (white) text shifted by ~1.3dp around the original. */
private fun DrawScope.drawHalo(
    white: TextLayoutResult,
    topLeft: Offset
) {
    val d = 1.3.dp.toPx()
    for ((dx, dy) in HALO_OFFSETS) drawText(white, topLeft = Offset(topLeft.x + dx * d, topLeft.y + dy * d))
}

private val HALO_OFFSETS =
    listOf(
        -1f to -1f,
        0f to -1f,
        1f to -1f,
        -1f to 0f,
        1f to 0f,
        -1f to 1f,
        0f to 1f,
        1f to 1f,
    )
