package pkwmmap.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.OsmArea
import pkwmmap.domain.model.OsmAreaKind
import pkwmmap.domain.model.OsmBounds
import pkwmmap.domain.model.OsmBuilding
import pkwmmap.domain.model.OsmMapData
import pkwmmap.domain.model.OsmRoad
import kotlin.math.PI
import kotlin.math.cos

private val MapBackgroundColor = Color(0xFFF2EFE9)
private val CampusFillColor = Color(0xFFEBE4D4)
private val GrassFillColor = Color(0xFFCDEBB0)
private val ForestFillColor = Color(0xFFADD19E)
private val ParkFillColor = Color(0xFFC8FACC)
private val ParkingFillColor = Color(0xFFEEEEEE)
private val BuildingFillColor = Color(0xFFD9D0C9)
private val BuildingStrokeColor = Color(0xFFB3A69B)
private val CampusBuildingFillColor = Color(0xFFE8CDB5)
private val CampusBuildingStrokeColor = Color(0xFF8C5A3C)
private val PrimaryRoadColor = Color(0xFFFCD6A4)
private val RoadCasingColor = Color(0xFFCFC8BD)
private val MinorRoadColor = Color(0xFFFFFFFF)
private val FootwayColor = Color(0xFFB87E62)
private val UserDotColor = Color(0xFF1A73E8)
private val UserHaloColor = Color(0x331A73E8)
private val LabelTextColor = Color(0xFF3E2723)

/**
 * Equirectangular projection centered on [bounds] with pan/zoom support.
 */
private class MapProjection(
    private val bounds: OsmBounds,
    private val canvasWidth: Float,
    private val canvasHeight: Float,
    private val zoom: Float,
    private val panOffset: Offset
) {
    private val centerLat = bounds.center.lat
    private val centerLon = bounds.center.lon
    private val cosLat = cos(centerLat * PI / 180.0).coerceAtLeast(0.1)
    private val baseScale: Double

    init {
        val lonSpan = (bounds.maxLon - bounds.minLon) * cosLat
        val latSpan = bounds.maxLat - bounds.minLat
        val scaleX = if (lonSpan > 0.0) canvasWidth / lonSpan else 1.0
        val scaleY = if (latSpan > 0.0) canvasHeight / latSpan else 1.0
        baseScale = minOf(scaleX, scaleY) * 1.15
    }

    fun toScreen(point: GeoPoint): Offset {
        val dx = (point.lon - centerLon) * cosLat * baseScale * zoom
        val dy = (centerLat - point.lat) * baseScale * zoom
        return Offset(
            x = (canvasWidth / 2.0 + dx + panOffset.x).toFloat(),
            y = (canvasHeight / 2.0 + dy + panOffset.y).toFloat()
        )
    }

    fun toGeo(screen: Offset): GeoPoint {
        val dx = (screen.x - canvasWidth / 2.0 - panOffset.x) / (baseScale * zoom)
        val dy = (screen.y - canvasHeight / 2.0 - panOffset.y) / (baseScale * zoom)
        return GeoPoint(
            lat = centerLat - dy,
            lon = centerLon + dx / cosLat
        )
    }
}

/**
 * Interactive offline OpenStreetMap vector renderer backed by parsed `map.osm` data.
 * Tapping anywhere moves the simulated user position to that coordinate.
 */
@Composable
fun OsmMapCanvas(
    mapData: OsmMapData,
    userLocation: GeoPoint,
    onMapTap: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    var zoom by remember { mutableFloatStateOf(2.4f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    val textMeasurer = rememberTextMeasurer()

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(MapBackgroundColor)
                .clipToBounds()
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val newZoom = (zoom * gestureZoom).coerceIn(0.8f, 14f)
                            zoom = newZoom
                            panX += pan.x
                            panY += pan.y
                        }
                    }.pointerInput(mapData.bounds) {
                        detectTapGestures { tapOffset ->
                            val projection =
                                MapProjection(
                                    bounds = mapData.bounds,
                                    canvasWidth = size.width.toFloat(),
                                    canvasHeight = size.height.toFloat(),
                                    zoom = zoom,
                                    panOffset = Offset(panX, panY)
                                )
                            onMapTap(projection.toGeo(tapOffset))
                        }
                    }
        ) {
            val projection =
                MapProjection(
                    bounds = mapData.bounds,
                    canvasWidth = size.width,
                    canvasHeight = size.height,
                    zoom = zoom,
                    panOffset = Offset(panX, panY)
                )
            drawAreas(mapData.areas, projection)
            drawRoads(mapData.roads, projection, zoom)
            drawBuildings(mapData.buildings, projection, zoom, textMeasurer)
            drawUserMarker(userLocation, projection)
        }
    }
}

private fun DrawScope.drawAreas(
    areas: List<OsmArea>,
    projection: MapProjection
) {
    for (area in areas) {
        val color =
            when (area.kind) {
                OsmAreaKind.CAMPUS -> CampusFillColor
                OsmAreaKind.GRASS -> GrassFillColor
                OsmAreaKind.FOREST -> ForestFillColor
                OsmAreaKind.PARK -> ParkFillColor
                OsmAreaKind.PARKING -> ParkingFillColor
            }
        val path = buildPolygonPath(area.polygon, projection)
        drawPath(path = path, color = color)
    }
}

private fun DrawScope.drawRoads(
    roads: List<OsmRoad>,
    projection: MapProjection,
    zoom: Float
) {
    val footwayDash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
    for (road in roads) {
        if (road.points.size < 2) continue
        val path = buildPolylinePath(road.points, projection)
        val isFootway = road.highwayType in setOf("footway", "path", "steps", "cycleway", "pedestrian")
        val isMajor = road.highwayType in setOf("secondary", "secondary_link", "tertiary")
        val strokeWidth =
            when {
                isMajor -> (5f * zoom).coerceIn(4f, 22f)
                isFootway -> (1.6f * zoom).coerceIn(1.5f, 6f)
                else -> (3.2f * zoom).coerceIn(2.5f, 14f)
            }

        if (!isFootway) {
            drawPath(path = path, color = RoadCasingColor, style = Stroke(width = strokeWidth + 2f))
        }
        drawPath(
            path = path,
            color =
                when {
                    isMajor -> PrimaryRoadColor
                    isFootway -> FootwayColor
                    else -> MinorRoadColor
                },
            style =
                Stroke(
                    width = strokeWidth,
                    pathEffect = if (isFootway) footwayDash else null
                )
        )
    }
}

private fun DrawScope.drawBuildings(
    buildings: List<OsmBuilding>,
    projection: MapProjection,
    zoom: Float,
    textMeasurer: TextMeasurer
) {
    val labelStyle =
        TextStyle(
            color = LabelTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    for (building in buildings) {
        val path = buildPolygonPath(building.polygon, projection)
        val isCampus = building.campusCode != null
        drawPath(
            path = path,
            color = if (isCampus) CampusBuildingFillColor else BuildingFillColor
        )
        drawPath(
            path = path,
            color = if (isCampus) CampusBuildingStrokeColor else BuildingStrokeColor,
            style = Stroke(width = if (isCampus) 2f else 1.2f)
        )
        if ((isCampus || zoom >= 2.2f) && !building.name.isNullOrBlank()) {
            drawBuildingLabel(building, projection, textMeasurer, labelStyle)
        }
    }
}

private fun DrawScope.drawBuildingLabel(
    building: OsmBuilding,
    projection: MapProjection,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle
) {
    val label = building.name ?: return
    val center = projection.toScreen(building.centroid)
    val offscreenX = center.x < -100f || center.x > size.width + 100f
    val offscreenY = center.y < -50f || center.y > size.height + 50f
    if (offscreenX || offscreenY) {
        return
    }
    val measured = textMeasurer.measure(text = label, style = labelStyle)
    drawText(
        textLayoutResult = measured,
        topLeft =
            Offset(
                x = center.x - measured.size.width / 2f,
                y = center.y - measured.size.height / 2f
            )
    )
}

private fun DrawScope.drawUserMarker(
    userLocation: GeoPoint,
    projection: MapProjection
) {
    val pos = projection.toScreen(userLocation)
    drawCircle(color = UserHaloColor, radius = 26f, center = pos)
    drawCircle(color = Color.White, radius = 12f, center = pos)
    drawCircle(color = UserDotColor, radius = 8.5f, center = pos)
}

private fun buildPolygonPath(
    polygon: List<GeoPoint>,
    projection: MapProjection
): Path {
    val path = Path()
    if (polygon.isEmpty()) return path
    val first = projection.toScreen(polygon.first())
    path.moveTo(first.x, first.y)
    for (i in 1 until polygon.size) {
        val pt = projection.toScreen(polygon[i])
        path.lineTo(pt.x, pt.y)
    }
    path.close()
    return path
}

private fun buildPolylinePath(
    points: List<GeoPoint>,
    projection: MapProjection
): Path {
    val path = Path()
    if (points.isEmpty()) return path
    val first = projection.toScreen(points.first())
    path.moveTo(first.x, first.y)
    for (i in 1 until points.size) {
        val pt = projection.toScreen(points[i])
        path.lineTo(pt.x, pt.y)
    }
    return path
}
