package pkwmmap.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import pkwmmap.data.repository.BuildingFloorRegistry
import pkwmmap.data.repository.BuildingInfo
import pkwmmap.data.repository.FloorInfo
import pkwmmap.data.repository.FloorRoom
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.ui.components.MiniMapSwitchCard
import pkwmmap.ui.components.VerticalFloorRail
import pkwmmap.ui.theme.AppColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Transforms light off-white architectural floor PNGs into the dark navy blueprint
 * aesthetic matching the PKWMmap navigation mockup while preserving crisp room labels.
 */
private val darkBlueprintColorFilter: ColorFilter =
    ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.78f,
                0f,
                0f,
                0f,
                214f,
                0f,
                -0.77f,
                0f,
                0f,
                224f,
                0f,
                0f,
                -0.74f,
                0f,
                235f,
                0f,
                0f,
                0f,
                1f,
                0f,
            ),
        ),
    )

@Suppress("LongParameterList")
@Composable
fun IndoorFloorPlanSection(
    building: BuildingInfo,
    floorIndex: Int,
    selectedRoom: FloorRoom?,
    routeActive: Boolean,
    beaconLabel: String,
    userNormPos: Pair<Float, Float>?,
    placedBeacons: List<BeaconNode>,
    detectedBeacons: List<DetectedBeacon>,
    backendRoutePoints: List<Pair<Float, Float>>?,
    onSelectBuilding: (BuildingInfo) -> Unit,
    onSelectFloor: (Int) -> Unit,
    onSelectRoom: (FloorRoom?) -> Unit,
    onSwitchToOutdoor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeFloorIndex = floorIndex.coerceIn(0, building.floors.lastIndex.coerceAtLeast(0))
    val currentFloor = building.floors[safeFloorIndex]
    val allBuildings = remember { BuildingFloorRegistry.allBuildings() }

    val floorBeacons =
        remember(placedBeacons, currentFloor.id) {
            placedBeacons.filter { it.floorId == null || it.floorId.equals(currentFloor.id, ignoreCase = true) }
        }
    val detectedMacs = remember(detectedBeacons) { detectedBeacons.map { it.macAddress.lowercase() }.toSet() }
    val detectedIds = remember(detectedBeacons) { detectedBeacons.map { it.beaconId.lowercase() }.toSet() }

    Column(modifier = modifier.fillMaxSize()) {
        FloorSectionHeader(
            building = building,
            floor = currentFloor,
            allBuildings = allBuildings,
            onSelectBuilding = onSelectBuilding,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppColors.FloorCanvasBg),
        ) {
            InteractiveFloorPlanCanvas(
                floor = currentFloor,
                selectedRoom = selectedRoom,
                routeActive = routeActive,
                userNormPos = userNormPos,
                floorBeacons = floorBeacons,
                detectedMacs = detectedMacs,
                detectedIds = detectedIds,
                backendRoutePoints = backendRoutePoints,
                onSelectRoom = onSelectRoom,
                modifier = Modifier.fillMaxSize(),
            )

            BlePositionCallout(
                hasLiveFix = userNormPos != null,
                beaconLabel = beaconLabel,
                selectedRoom = selectedRoom,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
            )

            Column(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                VerticalFloorRail(
                    floors = building.floors,
                    selectedIndex = safeFloorIndex,
                    onSelectFloor = onSelectFloor,
                )
                MiniMapSwitchCard(
                    isIndoor = true,
                    onClick = onSwitchToOutdoor,
                )
            }
        }
    }
}

@Composable
private fun FloorSectionHeader(
    building: BuildingInfo,
    floor: FloorInfo,
    allBuildings: List<BuildingInfo>,
    onSelectBuilding: (BuildingInfo) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Plan Ewakuacyjny / Pożarowy - ${floor.label}, ${building.name}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = AppColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            allBuildings.forEach { candidate ->
                val active = candidate.code.equals(building.code, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) AppColors.CyanTintBg else AppColors.SurfaceCard,
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color = if (active) AppColors.CyanBorder else AppColors.BorderSubtle,
                        ),
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectBuilding(candidate) },
                ) {
                    Text(
                        text = "Bud. ${candidate.code}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) AppColors.CyanAccent else AppColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun InteractiveFloorPlanCanvas(
    floor: FloorInfo,
    selectedRoom: FloorRoom?,
    routeActive: Boolean,
    userNormPos: Pair<Float, Float>?,
    floorBeacons: List<BeaconNode>,
    detectedMacs: Set<String>,
    detectedIds: Set<String>,
    backendRoutePoints: List<Pair<Float, Float>>?,
    onSelectRoom: (FloorRoom?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val painter = painterResource(floor.drawable)
    var scale by remember(floor.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(floor.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(floor.id) { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier =
            modifier
                .onSizeChanged { containerSize = it }
                .pointerInput(floor.id) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(0.85f, 4.5f)
                        scale = nextScale
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }.pointerInput(floor.id, selectedRoom) {
                    detectTapGestures(
                        onDoubleTap = {
                            scale = if (scale > 1.5f) 1f else 2.2f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        onTap = { tapOffset ->
                            val imageRect = computeFittedImageRect(containerSize, painter.intrinsicSize) ?: return@detectTapGestures
                            val cx = containerSize.width / 2f
                            val cy = containerSize.height / 2f
                            val untransformedX = (tapOffset.x - cx - offsetX) / scale + cx
                            val untransformedY = (tapOffset.y - cy - offsetY) / scale + cy
                            val normX = (untransformedX - imageRect.left) / imageRect.width
                            val normY = (untransformedY - imageRect.top) / imageRect.height

                            val hit =
                                floor.rooms
                                    .minByOrNull { room ->
                                        val dx = room.x - normX
                                        val dy = room.y - normY
                                        dx * dx + dy * dy
                                    }?.takeIf { room ->
                                        val dx = room.x - normX
                                        val dy = room.y - normY
                                        dx * dx + dy * dy < 0.008f
                                    }
                            onSelectRoom(hit)
                        },
                    )
                },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY,
                    ),
        ) {
            Image(
                painter = painter,
                contentDescription = "Plan ${floor.label}",
                colorFilter = darkBlueprintColorFilter,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(end = 96.dp, start = 8.dp, top = 6.dp, bottom = 34.dp)
                        .drawWithContent {
                            drawContent()
                            val rect =
                                computeFittedImageRect(
                                    IntSize(size.width.toInt(), size.height.toInt()),
                                    painter.intrinsicSize,
                                ) ?: Rect(Offset.Zero, size)

                            drawIndoorOverlays(
                                imageRect = rect,
                                rooms = floor.rooms,
                                selectedRoom = selectedRoom,
                                routeActive = routeActive,
                                userNormPos = userNormPos,
                                floorBeacons = floorBeacons,
                                detectedMacs = detectedMacs,
                                detectedIds = detectedIds,
                                backendRoutePoints = backendRoutePoints,
                                invScale = 1f / scale,
                            )
                        },
            )
        }
    }
}

@Suppress("LongParameterList", "NestedBlockDepth")
private fun DrawScope.drawIndoorOverlays(
    imageRect: Rect,
    rooms: List<FloorRoom>,
    selectedRoom: FloorRoom?,
    routeActive: Boolean,
    userNormPos: Pair<Float, Float>?,
    floorBeacons: List<BeaconNode>,
    detectedMacs: Set<String>,
    detectedIds: Set<String>,
    backendRoutePoints: List<Pair<Float, Float>>?,
    invScale: Float,
) {
    fun toCanvas(
        nx: Float,
        ny: Float
    ): Offset =
        Offset(
            x = imageRect.left + nx.coerceIn(0f, 1f) * imageRect.width,
            y = imageRect.top + ny.coerceIn(0f, 1f) * imageRect.height,
        )

    // 1. Selected room highlight box
    selectedRoom?.let { room ->
        val pt = toCanvas(room.x, room.y)
        val boxW = 36.dp.toPx() * invScale
        val boxH = 26.dp.toPx() * invScale
        drawRoundRect(
            color = AppColors.CyanAccent.copy(alpha = 0.24f),
            topLeft = Offset(pt.x - boxW / 2f, pt.y - boxH / 2f),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(6.dp.toPx() * invScale),
        )
        drawRoundRect(
            color = AppColors.CyanAccent,
            topLeft = Offset(pt.x - boxW / 2f, pt.y - boxH / 2f),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(6.dp.toPx() * invScale),
            style = Stroke(width = 1.8.dp.toPx() * invScale),
        )
    }

    // 2. Room dots
    for (room in rooms) {
        val pt = toCanvas(room.x, room.y)
        val isSelected = room == selectedRoom
        val dotColor =
            when {
                isSelected -> AppColors.CyanAccent
                room.type == "classroom" -> Color(0xFF60A5FA)
                room.type == "office" -> Color(0xFF34D399)
                else -> AppColors.AmberRoute
            }
        val radius = (if (isSelected) 5.5f else 3.2f).dp.toPx() * invScale
        drawCircle(color = dotColor, radius = radius, center = pt)
    }

    // 3. Route polyline: prefer real backend waypoints from GET /api/v1/route, else fallback preview
    if (routeActive) {
        val routeCanvasPoints =
            when {
                !backendRoutePoints.isNullOrEmpty() && backendRoutePoints.size >= 2 ->
                    backendRoutePoints.map { (x, y) -> toCanvas(x, y) }
                selectedRoom != null && userNormPos != null -> {
                    val start = toCanvas(userNormPos.first, userNormPos.second)
                    val dest = toCanvas(selectedRoom.x, selectedRoom.y)
                    val corridorX = imageRect.left + 0.50f * imageRect.width
                    listOf(start, Offset(corridorX, start.y), Offset(corridorX, dest.y), dest)
                }
                else -> emptyList()
            }

        if (routeCanvasPoints.size >= 2) {
            val path =
                Path().apply {
                    moveTo(routeCanvasPoints.first().x, routeCanvasPoints.first().y)
                    for (i in 1 until routeCanvasPoints.size) {
                        lineTo(routeCanvasPoints[i].x, routeCanvasPoints[i].y)
                    }
                }
            drawPath(
                path = path,
                color = AppColors.AmberRoute,
                style =
                    Stroke(
                        width = 3.dp.toPx() * invScale,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect =
                            PathEffect.dashPathEffect(
                                floatArrayOf(7.dp.toPx() * invScale, 5.dp.toPx() * invScale),
                            ),
                    ),
            )
            drawArrowHead(
                from = routeCanvasPoints[routeCanvasPoints.lastIndex - 1],
                to = routeCanvasPoints.last(),
                color = AppColors.AmberRoute,
                invScale = invScale,
            )
        }
    }

    // 4. All backend-placed beacons on this floor (orange waves when heard live via BLE, dim when silent)
    for (node in floorBeacons) {
        val center = toCanvas(node.x, node.y)
        val heardLive =
            (node.macAddress?.lowercase() in detectedMacs) ||
                (node.beaconId.lowercase() in detectedIds) ||
                (node.id.lowercase() in detectedIds)
        drawBeaconWaveMarker(center = center, active = heardLive, invScale = invScale)
    }

    // 5. Real trilaterated BLE user position dot
    userNormPos?.let { (ux, uy) ->
        val userPt = toCanvas(ux, uy)
        drawCircle(
            color = AppColors.BluePrimary.copy(alpha = 0.25f),
            radius = 18.dp.toPx() * invScale,
            center = userPt,
        )
        drawCircle(
            color = AppColors.CyanAccent.copy(alpha = 0.45f),
            radius = 12.dp.toPx() * invScale,
            center = userPt,
            style = Stroke(width = 1.4.dp.toPx() * invScale),
        )
        drawCircle(
            color = Color.White,
            radius = 7.5.dp.toPx() * invScale,
            center = userPt,
        )
        drawCircle(
            color = AppColors.BluePrimary,
            radius = 5.5.dp.toPx() * invScale,
            center = userPt,
        )
    }
}

private fun DrawScope.drawBeaconWaveMarker(
    center: Offset,
    active: Boolean,
    invScale: Float,
) {
    val waveColor = if (active) AppColors.AmberRoute else AppColors.TextMuted
    if (active) {
        for (ring in 1..3) {
            val radius = (5f + ring * 4.5f).dp.toPx() * invScale
            drawCircle(
                color = waveColor.copy(alpha = 0.85f - ring * 0.22f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.4.dp.toPx() * invScale),
            )
        }
    } else {
        drawCircle(
            color = waveColor.copy(alpha = 0.35f),
            radius = 8.dp.toPx() * invScale,
            center = center,
            style = Stroke(width = 1.dp.toPx() * invScale),
        )
    }
    drawCircle(
        color = waveColor,
        radius = 3.5.dp.toPx() * invScale,
        center = center,
    )
}

private fun DrawScope.drawArrowHead(
    from: Offset,
    to: Offset,
    color: Color,
    invScale: Float,
) {
    val angle = atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
    val headLen = 9.dp.toPx() * invScale
    val spread = 0.48
    val p1 =
        Offset(
            x = to.x - (headLen * cos(angle - spread)).toFloat(),
            y = to.y - (headLen * sin(angle - spread)).toFloat(),
        )
    val p2 =
        Offset(
            x = to.x - (headLen * cos(angle + spread)).toFloat(),
            y = to.y - (headLen * sin(angle + spread)).toFloat(),
        )
    val arrow =
        Path().apply {
            moveTo(to.x, to.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
    drawPath(arrow, color)
}

@Composable
private fun BlePositionCallout(
    hasLiveFix: Boolean,
    beaconLabel: String,
    selectedRoom: FloorRoom?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (hasLiveFix) AppColors.BlueSoftBg.copy(alpha = 0.92f) else AppColors.SurfaceCard.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, if (hasLiveFix) AppColors.CyanBorder else AppColors.BorderStrong),
        ) {
            Text(
                text = if (hasLiveFix) "TWOJA LOKALIZACJA (BLE)" else "BRAK FIXU BLE NA PIĘTRZE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (hasLiveFix) AppColors.TextPrimary else AppColors.TextMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = AppColors.SurfaceCard.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, AppColors.AmberRoute.copy(alpha = 0.7f)),
        ) {
            val label = selectedRoom?.let { "Cel: ${it.name}" } ?: beaconLabel
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.AmberRoute,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

private fun computeFittedImageRect(
    container: IntSize,
    intrinsic: Size,
): Rect? {
    if (container.width <= 0 || container.height <= 0) return null
    if (intrinsic == Size.Unspecified || intrinsic.width <= 0f || intrinsic.height <= 0f) {
        return Rect(Offset.Zero, Size(container.width.toFloat(), container.height.toFloat()))
    }
    val scale = min(container.width / intrinsic.width, container.height / intrinsic.height)
    val drawnW = intrinsic.width * scale
    val drawnH = intrinsic.height * scale
    val left = (container.width - drawnW) / 2f
    val top = (container.height - drawnH) / 2f
    return Rect(Offset(left, top), Size(drawnW, drawnH))
}
