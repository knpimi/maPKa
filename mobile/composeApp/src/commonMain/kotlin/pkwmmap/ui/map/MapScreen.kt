package pkwmmap.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import pkwmmap.domain.map.FeatureKind
import pkwmmap.domain.map.MapFeature
import pkwmmap.domain.map.MapScene
import pkwmmap.domain.map.WebMercator
import pkwmmap.domain.navigation.OutOfBoundsNavigationPolicy
import pkwmmap.platform.ble.FakeBleScanner
import pkwmmap.platform.location.GeoLocation
import pkwmmap.platform.location.LocationProvider
import pkwmmap.platform.location.LocationStatus
import pkwmmap.platform.location.rememberLocationProvider
import pkwmmap.ui.ble.BleSensorsPanel
import pkwmmap.ui.theme.appFontFamily
import kotlin.math.max
import kotlin.math.roundToInt

/** Margin (degrees, ~110 m) around the OSM bounds in which a fix is still considered "on the map". */
private const val ON_MAP_MARGIN_DEG = 0.001

@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    viewModel: MapViewModel = viewModel { MapViewModel() }
) {
    val locationProvider = rememberLocationProvider()
    val state by viewModel.state.collectAsState()
    Box(modifier.fillMaxSize().background(MapStyle.background)) {
        when (val s = state) {
            MapUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is MapUiState.Error -> Text(s.message, Modifier.align(Alignment.Center).padding(24.dp))
            is MapUiState.Ready -> MapContent(s.scene, locationProvider)
        }
    }
}

@Composable
private fun MapContent(
    scene: MapScene,
    locationProvider: LocationProvider
) {
    val location by locationProvider.location.collectAsState()
    val status by locationProvider.status.collectAsState()
    val centerLat = (scene.bounds.minLat + scene.bounds.maxLat) / 2
    val stretch = WebMercator.groundToMercatorFactor(centerLat)

    val onMap = location?.point?.let { scene.bounds.contains(it, ON_MAP_MARGIN_DEG) } == true
    val outOfBounds = location?.point?.let { OutOfBoundsNavigationPolicy.isOutOfBounds(it, scene.bounds) } == true
    var showOutOfBoundsDialog by remember(scene) { mutableStateOf(false) }
    var dismissedOutOfBounds by remember(scene) { mutableStateOf(false) }

    LaunchedEffect(location, outOfBounds) {
        if (outOfBounds) {
            if (!dismissedOutOfBounds) {
                showOutOfBoundsDialog = true
            }
        } else {
            dismissedOutOfBounds = false
            showOutOfBoundsDialog = false
        }
    }

    // Simulated beacons for now; swap FakeBleScanner for the Android/iOS scanner when it exists.
    val bleScanner = remember { FakeBleScanner() }
    val bleReadings by remember(bleScanner) { bleScanner.readings() }.collectAsState(emptyList())
    var bleExpanded by remember { mutableStateOf(false) }
    val sensors =
        buildList {
            add(
                gpsChip(
                    status = status,
                    location = location,
                    onMap = onMap,
                    outOfBounds = outOfBounds,
                    onAsk = locationProvider::requestPermission,
                    onOutOfBoundsClick = { showOutOfBoundsDialog = true },
                ),
            )
            add(SensorChipState("BLE: ${bleReadings.size} (symulacja)", Tone.Warn) { bleExpanded = !bleExpanded })
        }
    val frameShape = RoundedCornerShape(20.dp)

    // Fixed screen layout: header on top, a map "window" below it. Only the content inside the window
    // pans and zooms; the window itself never moves.
    Column(Modifier.fillMaxSize().background(MapStyle.surround).safeDrawingPadding()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            SearchBarPlaceholder()
            SensorStatusRow(sensors, Modifier.padding(top = 10.dp))
        }
        MapViewport(
            scene = scene,
            location = location,
            locationProvider = locationProvider,
            onMap = onMap,
            stretch = stretch,
            frameShape = frameShape,
            modifier = Modifier.weight(1f)
        )
        BleSensorsPanel(
            readings = bleReadings,
            simulated = true,
            expanded = bleExpanded,
            onToggle = { bleExpanded = !bleExpanded },
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        )
    }

    if (showOutOfBoundsDialog && outOfBounds) {
        location?.let { currentLoc ->
            OutOfBoundsNavigationDialog(
                departure = currentLoc.point,
                arrival = scene.arrivalPoint,
                onDismiss = {
                    showOutOfBoundsDialog = false
                    dismissedOutOfBounds = true
                },
            )
        }
    }
}

@Composable
private fun MapViewport(
    scene: MapScene,
    location: GeoLocation?,
    locationProvider: LocationProvider,
    onMap: Boolean,
    stretch: Double,
    frameShape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
            .shadow(6.dp, frameShape)
            .clip(frameShape)
            .background(MapStyle.background)
            .border(1.5.dp, MapStyle.frame, frameShape),
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        // Cover scale: the data always fills the whole window, so no cut-off edge is ever visible.
        val coverScale = max(widthPx / scene.width, heightPx / scene.height)
        var camera by remember(scene) {
            mutableStateOf(
                MapCamera(
                    (scene.minX + scene.maxX) / 2,
                    (scene.minY + scene.maxY) / 2,
                    coverScale.coerceAtMost(8.0)
                )
            )
        }
        var centeredOnFirstFix by remember(scene) { mutableStateOf(false) }
        var following by remember { mutableStateOf(false) }
        var selected by remember(scene) { mutableStateOf<MapFeature?>(null) }
        val minScale = coverScale.coerceAtMost(8.0)
        val maxScale = 8.0

        // Follow mode: keep the user's dot in the middle while fixes arrive.
        LaunchedEffect(location, following) {
            val loc = location ?: return@LaunchedEffect
            if (following && onMap) {
                camera =
                    camera.copy(
                        centerX = WebMercator.x(loc.point.lon),
                        centerY = WebMercator.y(loc.point.lat),
                    )
            }
        }

        LaunchedEffect(location) {
            val loc = location ?: return@LaunchedEffect
            if (!centeredOnFirstFix && onMap) {
                centeredOnFirstFix = true
                camera =
                    MapCamera(
                        centerX = WebMercator.x(loc.point.lon),
                        centerY = WebMercator.y(loc.point.lat),
                        scale = (widthPx / (250.0 * stretch)).coerceIn(minScale, maxScale),
                    ).clampedTo(scene, widthPx, heightPx)
            }
        }

        fun zoomBy(factor: Double) {
            camera =
                camera
                    .zoomed(factor, widthPx / 2, heightPx / 2, widthPx, heightPx, minScale, maxScale)
                    .clampedTo(scene, widthPx, heightPx)
        }

        val textMeasurer = rememberTextMeasurer(cacheSize = 256)
        val labelFont = appFontFamily()
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(scene) {
                    detectTapGestures { tap ->
                        selected = scene.buildingAt(camera, tap, size.width.toFloat(), size.height.toFloat())
                    }
                }.pointerInput(scene) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        following = false
                        camera =
                            camera
                                .zoomed(
                                    zoom.toDouble(),
                                    centroid.x,
                                    centroid.y,
                                    size.width.toFloat(),
                                    size.height.toFloat(),
                                    minScale,
                                    maxScale
                                ).panned(pan.x, pan.y)
                                .clampedTo(scene, size.width.toFloat(), size.height.toFloat())
                    }
                },
        ) {
            drawScene(scene, camera, stretch, selected?.id)
            drawLabels(scene, camera, textMeasurer, labelFont)
            location?.takeIf { onMap }?.let { drawUser(it, camera, stretch) }
        }

        // Overlays inside the window: map controls, info card, attribution.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            MapControls(
                following = following,
                onZoomIn = { zoomBy(1.6) },
                onZoomOut = { zoomBy(1 / 1.6) },
                onLocate = {
                    val loc = location
                    when {
                        loc == null -> locationProvider.requestPermission()
                        onMap -> {
                            following = true
                            val targetScale = (widthPx / (200.0 * stretch)).coerceIn(minScale, maxScale)
                            camera =
                                MapCamera(
                                    centerX = WebMercator.x(loc.point.lon),
                                    centerY = WebMercator.y(loc.point.lat),
                                    scale = max(camera.scale, targetScale),
                                )
                        }
                    }
                },
            )
            selected?.let { b ->
                BuildingInfoCard(
                    title = b.name ?: "Budynek bez nazwy",
                    subtitle = "Szczegóły pięter i sal pojawią się tutaj",
                    onClose = { selected = null },
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            Attribution(Modifier.align(Alignment.Start).padding(top = 6.dp))
        }
    }
}

private fun gpsChip(
    status: LocationStatus,
    location: GeoLocation?,
    onMap: Boolean,
    outOfBounds: Boolean,
    onAsk: () -> Unit,
    onOutOfBoundsClick: () -> Unit,
): SensorChipState =
    when (status) {
        LocationStatus.PermissionRequired -> SensorChipState("GPS: brak zgody – dotknij", Tone.Error, onAsk)
        LocationStatus.PermissionDenied -> SensorChipState("GPS: zgoda odrzucona – dotknij", Tone.Error, onAsk)
        LocationStatus.ServicesDisabled -> SensorChipState("GPS: włącz lokalizację w telefonie", Tone.Error)
        LocationStatus.Searching -> SensorChipState("GPS: szukam sygnału…", Tone.Warn)
        LocationStatus.Active ->
            when {
                location == null -> SensorChipState("GPS: szukam sygnału…", Tone.Warn)
                !onMap || outOfBounds -> SensorChipState("GPS: poza obszarem mapy – nawiguj", Tone.Warn, onOutOfBoundsClick)
                location.accuracyMeters != null -> SensorChipState("GPS ±${location.accuracyMeters.roundToInt()} m", Tone.Ok)
                else -> SensorChipState("GPS", Tone.Ok)
            }
    }

/** Topmost building under a screen point (point-in-polygon in Web Mercator space). */
private fun MapScene.buildingAt(
    camera: MapCamera,
    tap: Offset,
    w: Float,
    h: Float
): MapFeature? {
    val wx = camera.centerX + (tap.x - w / 2) / camera.scale
    val wy = camera.centerY - (tap.y - h / 2) / camera.scale
    return features.lastOrNull { f ->
        f.kind == FeatureKind.Building &&
            wx >= f.minX &&
            wx <= f.maxX &&
            wy >= f.minY &&
            wy <= f.maxY &&
            pointInPolygon(f.coords, wx, wy)
    }
}

private fun pointInPolygon(
    c: DoubleArray,
    x: Double,
    y: Double
): Boolean {
    var inside = false
    val n = c.size / 2
    var j = n - 1
    for (i in 0 until n) {
        val xi = c[i * 2]
        val yi = c[i * 2 + 1]
        val xj = c[j * 2]
        val yj = c[j * 2 + 1]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

private fun DrawScope.drawScene(
    scene: MapScene,
    camera: MapCamera,
    stretch: Double,
    selectedId: Long?
) {
    val w = size.width
    val h = size.height
    val halfW = w / 2.0 / camera.scale
    val halfH = h / 2.0 / camera.scale
    val viewMinX = camera.centerX - halfW
    val viewMaxX = camera.centerX + halfW
    val viewMinY = camera.centerY - halfH
    val viewMaxY = camera.centerY + halfH

    val path = Path()
    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))

    // Pass 1: filled areas. Pass 2 (below, per kind order) lines are drawn casing-first by kind group.
    val lineKinds = HashMap<FeatureKind, MutableList<MapFeature>>()

    for (f in scene.features) {
        if (!f.isInViewport(viewMinX, viewMaxX, viewMinY, viewMaxY)) continue
        if (f.isArea) {
            drawAreaFeature(f, path, camera, selectedId)
        } else {
            lineKinds.getOrPut(f.kind) { ArrayList() }.add(f)
        }
    }

    // Lines in layer (enum) order; casings of one kind are drawn before its fills.
    for (kind in FeatureKind.entries) {
        val feats = lineKinds[kind]
        val line = MapStyle.line(kind)
        if (feats != null && line != null) {
            drawLineGroup(feats, line, path, camera, stretch, dashes)
        }
    }
}

private fun MapFeature.isInViewport(
    viewMinX: Double,
    viewMaxX: Double,
    viewMinY: Double,
    viewMaxY: Double
): Boolean {
    val overlapsX = maxX >= viewMinX && minX <= viewMaxX
    val overlapsY = maxY >= viewMinY && minY <= viewMaxY
    return overlapsX && overlapsY
}

private fun DrawScope.drawAreaFeature(
    feature: MapFeature,
    path: Path,
    camera: MapCamera,
    selectedId: Long?
) {
    val fill = MapStyle.fill(feature.kind) ?: return
    buildPath(path, feature.coords, camera, size.width, size.height, close = true)
    drawPath(path, fill)
    when (feature.kind) {
        FeatureKind.Building -> drawBuildingOutline(feature, path, selectedId)
        FeatureKind.Parking -> drawPath(path, MapStyle.parkingOutline, style = Stroke(1.dp.toPx()))
        else -> Unit
    }
}

private fun DrawScope.drawBuildingOutline(
    feature: MapFeature,
    path: Path,
    selectedId: Long?
) {
    if (feature.id == selectedId) {
        drawPath(path, MapStyle.selectedFill)
        drawPath(path, MapStyle.selected, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
    } else {
        drawPath(path, MapStyle.buildingOutline, style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.drawLineGroup(
    feats: List<MapFeature>,
    line: MapStyle.Line,
    path: Path,
    camera: MapCamera,
    stretch: Double,
    dashes: PathEffect
) {
    val fillPx = max(line.minDp.dp.toPx(), (line.meters * stretch * camera.scale).toFloat())
    if (line.casing != null) {
        val casingPx = fillPx + 2.dp.toPx()
        for (f in feats) {
            buildPath(path, f.coords, camera, size.width, size.height, close = false)
            drawPath(path, line.casing, style = Stroke(casingPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    val stroke =
        Stroke(
            width = fillPx,
            cap = if (line.dashed) StrokeCap.Butt else StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (line.dashed) dashes else null,
        )
    for (f in feats) {
        buildPath(path, f.coords, camera, size.width, size.height, close = false)
        drawPath(path, line.color, style = stroke)
    }
}

private fun buildPath(
    path: Path,
    coords: DoubleArray,
    camera: MapCamera,
    w: Float,
    h: Float,
    close: Boolean
) {
    path.rewind()
    var i = 0
    while (i < coords.size) {
        val sx = camera.toScreenX(coords[i], w)
        val sy = camera.toScreenY(coords[i + 1], h)
        if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        i += 2
    }
    if (close) path.close()
}

private fun DrawScope.drawUser(
    location: GeoLocation,
    camera: MapCamera,
    stretch: Double
) {
    val center =
        Offset(
            camera.toScreenX(WebMercator.x(location.point.lon), size.width),
            camera.toScreenY(WebMercator.y(location.point.lat), size.height),
        )
    val dotRadius = 8.dp.toPx()
    location.accuracyMeters?.let { acc ->
        val accPx = (acc * stretch * camera.scale).toFloat()
        if (accPx > dotRadius) {
            drawCircle(MapStyle.userAccuracy, accPx, center)
            drawCircle(MapStyle.userDot.copy(alpha = 0.5f), accPx, center, style = Stroke(1.dp.toPx()))
        }
    }
    drawCircle(Color.White, dotRadius + 2.5.dp.toPx(), center)
    drawCircle(MapStyle.userDot, dotRadius, center)
}
