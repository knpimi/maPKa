package pkwmmap.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import pkwmmap.data.repository.BuildingFloorRegistry
import pkwmmap.domain.map.FeatureKind
import pkwmmap.domain.map.MapFeature
import pkwmmap.domain.map.MapScene
import pkwmmap.domain.map.WebMercator
import pkwmmap.domain.navigation.OutOfBoundsNavigationPolicy
import pkwmmap.platform.ble.rememberHardwareBleController
import pkwmmap.platform.location.GeoLocation
import pkwmmap.platform.location.LocationProvider
import pkwmmap.platform.location.LocationStatus
import pkwmmap.platform.location.rememberLocationProvider
import pkwmmap.ui.ble.BeaconBackendBottomSheet
import pkwmmap.ui.ble.BleScanStatusBanner
import pkwmmap.ui.ble.buildRealBeaconTelemetry
import pkwmmap.ui.components.MiniMapSwitchCard
import pkwmmap.ui.components.NavigationModeSwitch
import pkwmmap.ui.components.NavigationSearchBar
import pkwmmap.ui.components.WmPkTopHeader
import pkwmmap.ui.theme.AppColors
import pkwmmap.ui.theme.appFontFamily
import kotlin.math.max
import kotlin.math.roundToInt

/** Margin (degrees, ~110 m) around the OSM bounds in which a fix is still considered "on the map". */
private const val ON_MAP_MARGIN_DEG = 0.001

@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    viewModel: MapViewModel = viewModel { MapViewModel() },
) {
    val locationProvider = rememberLocationProvider()
    val state by viewModel.state.collectAsState()
    val positioning by viewModel.positioning.collectAsState()
    Box(modifier.fillMaxSize().background(AppColors.CanvasBg)) {
        when (val s = state) {
            MapUiState.Loading ->
                CircularProgressIndicator(
                    color = AppColors.CyanAccent,
                    modifier = Modifier.align(Alignment.Center),
                )
            is MapUiState.Error ->
                Text(
                    text = s.message,
                    color = AppColors.Error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            is MapUiState.Ready ->
                MapContent(
                    scene = s.scene,
                    locationProvider = locationProvider,
                    positioning = positioning,
                    onSetActiveFloor = viewModel::setActiveFloor,
                    onSetBleSourceMode = viewModel::setBleSourceMode,
                    onRealBleSnapshot = viewModel::onRealBleSnapshot,
                    onSetBackendBaseUrl = viewModel::setBackendBaseUrl,
                    onRefreshBackend = { viewModel.refreshBackend(forceRefresh = true) },
                    onFetchRoute = viewModel::fetchRoute,
                    onClearRoute = viewModel::clearRoute,
                )
        }
    }
}

@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
@Composable
private fun MapContent(
    scene: MapScene,
    locationProvider: LocationProvider,
    positioning: IndoorPositioningUiState,
    onSetActiveFloor: (String) -> Unit,
    onSetBleSourceMode: (BleSourceMode) -> Unit,
    onRealBleSnapshot: (pkwmmap.platform.ble.BleScanStatus, String, List<pkwmmap.domain.model.DetectedBeacon>) -> Unit,
    onSetBackendBaseUrl: (String) -> Unit,
    onRefreshBackend: () -> Unit,
    onFetchRoute: (String, String, String) -> Unit,
    onClearRoute: () -> Unit,
) {
    val bleController = rememberHardwareBleController()
    val currentOnSetActiveFloor by rememberUpdatedState(onSetActiveFloor)
    val currentOnRealBleSnapshot by rememberUpdatedState(onRealBleSnapshot)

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

    val defaultBuilding = remember { BuildingFloorRegistry.getBuilding("a") ?: BuildingFloorRegistry.allBuildings().first() }
    var isIndoor by remember { mutableStateOf(true) }
    var activeBuilding by remember { mutableStateOf(defaultBuilding) }
    var selectedFloorIndex by remember { mutableIntStateOf(1.coerceAtMost(defaultBuilding.floors.lastIndex)) }
    var selectedRoom by remember {
        val initialFloor = defaultBuilding.floors[1.coerceAtMost(defaultBuilding.floors.lastIndex)]
        mutableStateOf(initialFloor.rooms.find { it.id.equals("A104", ignoreCase = true) } ?: initialFloor.rooms.firstOrNull())
    }
    var routeActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sheetExpanded by remember { mutableStateOf(true) }
    var showBeaconList by remember { mutableStateOf(false) }

    val hwBleStatus by bleController.status.collectAsState()
    val hwBleDetail by bleController.statusDetail.collectAsState()
    val hwDetectedBeacons by bleController.detectedBeacons.collectAsState()
    val includeAllBle by bleController.includeAllBle.collectAsState()

    val safeFloorIndex = selectedFloorIndex.coerceIn(0, activeBuilding.floors.lastIndex.coerceAtLeast(0))
    val currentFloor = activeBuilding.floors[safeFloorIndex]

    LaunchedEffect(currentFloor.id) {
        currentOnSetActiveFloor(currentFloor.id)
    }
    LaunchedEffect(positioning.floorBeacons) {
        bleController.updatePlacedNodes(positioning.floorBeacons)
    }
    LaunchedEffect(hwBleStatus, hwBleDetail, hwDetectedBeacons) {
        currentOnRealBleSnapshot(hwBleStatus, hwBleDetail, hwDetectedBeacons)
    }

    val telemetry =
        remember(
            positioning.detectedBeacons,
            positioning.floorBeacons,
            positioning.scanStatus,
            positioning.scanStatusDetail,
        ) {
            buildRealBeaconTelemetry(
                detectedBeacons = positioning.detectedBeacons,
                backendNodes = positioning.floorBeacons,
                scanStatus = positioning.scanStatus,
                scanStatusDetail = positioning.scanStatusDetail,
            )
        }
    val currentFloorRoutePoints =
        remember(positioning.activeRoute, currentFloor.id) {
            positioning.activeRoute
                ?.steps
                ?.filter { it.floorId.equals(currentFloor.id, ignoreCase = true) }
                ?.flatMap { step -> step.points.map { pt -> pt.x to pt.y } }
                ?.takeIf { it.size >= 2 }
        }
    val searchResults = remember(searchQuery) { BuildingFloorRegistry.searchRooms(searchQuery) }
    val frameShape = RoundedCornerShape(14.dp)

    Column(Modifier.fillMaxSize().background(AppColors.CanvasBg).safeDrawingPadding()) {
        WmPkTopHeader(
            modeBadgeText =
                when {
                    isIndoor && positioning.bleSourceMode == BleSourceMode.MOCK -> "TRYB: WEWNĄTRZ (Mock BLE)"
                    isIndoor -> "TRYB: WEWNĄTRZ (iNode BLE)"
                    else -> "TRYB: ZEWNĄTRZ (GPS)"
                },
            isIndoor = isIndoor,
            onBadgeClick = {
                if (status == LocationStatus.PermissionRequired || status == LocationStatus.PermissionDenied) {
                    locationProvider.requestPermission()
                } else {
                    isIndoor = !isIndoor
                }
            },
        )

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NavigationModeSwitch(
                isIndoor = isIndoor,
                onSelectOutdoor = { isIndoor = false },
                onSelectIndoor = { isIndoor = true },
            )
            NavigationSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                results = searchResults,
                onSelectResult = { match ->
                    searchQuery = ""
                    activeBuilding = match.building
                    selectedFloorIndex = match.floorIndex
                    selectedRoom = match.room
                    routeActive = true
                    isIndoor = true
                    onFetchRoute(match.building.code, match.room.id, match.room.name)
                },
            )
            BleScanStatusBanner(
                sourceMode = positioning.bleSourceMode,
                scanStatus = positioning.scanStatus,
                statusDetail = positioning.scanStatusDetail,
                detectedCount = positioning.detectedBeacons.size,
                matchedCount = positioning.matchedBeaconCount,
                userPosition = positioning.userPosition,
                onSelectSourceMode = { mode ->
                    onSetBleSourceMode(mode)
                    if (mode == BleSourceMode.REAL_BLE) {
                        bleController.requestPermissionsAndStart()
                    }
                },
                onRequestBlePermissions = { bleController.requestPermissionsAndStart() },
            )
        }

        if (isIndoor) {
            IndoorFloorPlanSection(
                building = activeBuilding,
                floorIndex = safeFloorIndex,
                selectedRoom = selectedRoom,
                routeActive = routeActive,
                beaconLabel = positioning.detectedBeacons.firstOrNull()?.label ?: "Brak iNode",
                userNormPos = positioning.userPosition,
                placedBeacons = positioning.floorBeacons,
                detectedBeacons = positioning.detectedBeacons,
                backendRoutePoints = currentFloorRoutePoints,
                onSelectBuilding = { chosen ->
                    activeBuilding = chosen
                    val nextIdx = if (chosen.floors.size > 1) 1 else 0
                    selectedFloorIndex = nextIdx
                    selectedRoom = chosen.floors[nextIdx].rooms.firstOrNull()
                    onClearRoute()
                },
                onSelectFloor = { idx ->
                    selectedFloorIndex = idx
                    selectedRoom = activeBuilding.floors[idx].rooms.firstOrNull()
                    onClearRoute()
                },
                onSelectRoom = { room ->
                    selectedRoom = room
                    if (room != null) {
                        routeActive = true
                        onFetchRoute(activeBuilding.code, room.id, room.name)
                    } else {
                        routeActive = false
                        onClearRoute()
                    }
                },
                onSwitchToOutdoor = { isIndoor = false },
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            )
        } else {
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .shadow(6.dp, frameShape)
                    .clip(frameShape)
                    .background(MapStyle.background)
                    .border(1.dp, AppColors.BorderStrong, frameShape),
            ) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }

                val coverScale = max(widthPx / scene.width, heightPx / scene.height)
                var camera by remember(scene) {
                    mutableStateOf(
                        MapCamera((scene.minX + scene.maxX) / 2, (scene.minY + scene.maxY) / 2, coverScale.coerceAtMost(8.0)),
                    )
                }
                var centeredOnFirstFix by remember(scene) { mutableStateOf(false) }
                var following by remember { mutableStateOf(false) }
                var selected by remember(scene) { mutableStateOf<MapFeature?>(null) }
                val minScale = coverScale.coerceAtMost(8.0)
                val maxScale = 8.0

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
                                            maxScale,
                                        ).panned(pan.x, pan.y)
                                        .clampedTo(scene, size.width.toFloat(), size.height.toFloat())
                            }
                        },
                ) {
                    drawScene(scene, camera, stretch, selected?.id)
                    drawLabels(scene, camera, textMeasurer, labelFont)
                    location?.takeIf { onMap }?.let { drawUser(it, camera, stretch) }
                }

                MiniMapSwitchCard(
                    isIndoor = false,
                    onClick = { isIndoor = true },
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                )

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
                            subtitle = "Przełącz na tryb Wewnątrz, aby obejrzeć plan pięter",
                            onClose = { selected = null },
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    Attribution(Modifier.align(Alignment.Start).padding(top = 6.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val gpsStatusChip =
            gpsChip(
                status = status,
                location = location,
                onMap = onMap,
                outOfBounds = outOfBounds,
                onAsk = locationProvider::requestPermission,
                onOutOfBoundsClick = { showOutOfBoundsDialog = true },
            )

        BeaconBackendBottomSheet(
            telemetry = telemetry,
            detectedBeacons = positioning.detectedBeacons,
            backendNodes = positioning.floorBeacons,
            backendBaseUrl = positioning.backendBaseUrl,
            backendSync = positioning.backendSync,
            isSyncingBackend = positioning.isSyncingBackend,
            includeAllBle = includeAllBle,
            buildingName = activeBuilding.name,
            targetRoomName = selectedRoom?.name,
            routeActive = routeActive,
            routeInstruction = if (routeActive) positioning.routeInstruction else null,
            expanded = sheetExpanded,
            showBeaconList = showBeaconList,
            handoffText =
                if (isIndoor) {
                    "Automatyczny Handoff: GPS → BLE (${activeBuilding.name})"
                } else {
                    gpsStatusChip.label
                },
            onToggleExpand = { sheetExpanded = !sheetExpanded },
            onScanBleClick = {
                if (positioning.bleSourceMode == BleSourceMode.REAL_BLE) {
                    bleController.requestPermissionsAndStart()
                }
                if (!sheetExpanded) sheetExpanded = true
                showBeaconList = !showBeaconList
            },
            onToggleIncludeAllBle = bleController::setIncludeAllBle,
            onRouteClick = {
                if (!isIndoor) {
                    routeActive = true
                    isIndoor = true
                    selectedRoom?.let { onFetchRoute(activeBuilding.code, it.id, it.name) }
                } else {
                    if (selectedRoom == null) selectedRoom = currentFloor.rooms.firstOrNull()
                    val nextActive = !routeActive
                    routeActive = nextActive
                    if (nextActive) {
                        selectedRoom?.let { onFetchRoute(activeBuilding.code, it.id, it.name) }
                    } else {
                        onClearRoute()
                    }
                }
            },
            onSaveBackendUrl = onSetBackendBaseUrl,
            onRefreshBackend = onRefreshBackend,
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

@Suppress("NestedBlockDepth", "ComplexCondition", "LoopWithTooManyJumpStatements")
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
    val lineKinds = HashMap<FeatureKind, MutableList<pkwmmap.domain.map.MapFeature>>()

    for (f in scene.features) {
        if (f.maxX < viewMinX || f.minX > viewMaxX || f.maxY < viewMinY || f.minY > viewMaxY) continue
        if (f.isArea) {
            val fill = MapStyle.fill(f.kind) ?: continue
            buildPath(path, f.coords, camera, w, h, close = true)
            drawPath(path, fill)
            when (f.kind) {
                FeatureKind.Building ->
                    if (f.id == selectedId) {
                        drawPath(path, MapStyle.selectedFill)
                        drawPath(path, MapStyle.selected, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
                    } else {
                        drawPath(path, MapStyle.buildingOutline, style = Stroke(1.dp.toPx()))
                    }
                FeatureKind.Parking -> drawPath(path, MapStyle.parkingOutline, style = Stroke(1.dp.toPx()))
                else -> Unit
            }
        } else {
            lineKinds.getOrPut(f.kind) { ArrayList() }.add(f)
        }
    }

    // Lines in layer (enum) order; casings of one kind are drawn before its fills.
    for (kind in FeatureKind.entries) {
        val feats = lineKinds[kind] ?: continue
        val line = MapStyle.line(kind) ?: continue
        val fillPx = max(line.minDp.dp.toPx(), (line.meters * stretch * camera.scale).toFloat())
        if (line.casing != null) {
            val casingPx = fillPx + 2.dp.toPx()
            for (f in feats) {
                buildPath(path, f.coords, camera, w, h, close = false)
                drawPath(path, line.casing, style = Stroke(casingPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        for (f in feats) {
            buildPath(path, f.coords, camera, w, h, close = false)
            drawPath(
                path,
                line.color,
                style =
                    Stroke(
                        width = fillPx,
                        cap = if (line.dashed) StrokeCap.Butt else StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = if (line.dashed) dashes else null,
                    ),
            )
        }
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
