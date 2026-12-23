package pkwmmap.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import pkwmmap.data.repository.BuildingFloorRegistry
import pkwmmap.data.repository.BuildingInfo
import pkwmmap.data.repository.FloorRoom
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.LocationSourceMode
import pkwmmap.domain.model.MapDisplayMode
import pkwmmap.domain.model.OsmBuilding
import pkwmmap.domain.navigation.ExternalNavigationUrlBuilder
import pkwmmap.platform.ble.rememberHardwareBleController
import pkwmmap.ui.ble.BeaconBackendBottomSheet
import pkwmmap.ui.ble.BleScanStatusBanner
import pkwmmap.ui.ble.buildRealBeaconTelemetry
import pkwmmap.ui.components.MiniMapSwitchCard
import pkwmmap.ui.components.NavigationModeSwitch
import pkwmmap.ui.components.NavigationSearchBar
import pkwmmap.ui.components.WmPkTopHeader
import pkwmmap.ui.theme.AppColors

/**
 * Main PKWMmap navigation screen backed by [MapViewModel] for 5–10 Hz BLE positioning
 * (Real BLE / Mock toggle), cached [pkwmmap.data.repository.BeaconRepository], indoor floor plans,
 * outdoor OSM campus view, and backend beacon diagnostics.
 */
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod", "UnusedParameter")
@Composable
fun CampusMapScreen(
    uiState: CampusMapUiState,
    onMapTap: (GeoPoint) -> Unit,
    onLocationSourceSelect: (LocationSourceMode) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onEnterBuildingPreview: (OsmBuilding) -> Unit,
    onStepOutsideBuilding: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissOutOfBoundsDialog: () -> Unit = {},
    onOpenOutOfBoundsDialog: () -> Unit = {},
    mapViewModel: MapViewModel = viewModel { MapViewModel(autoLoadMap = false) },
) {
    val bleController = rememberHardwareBleController()
    val positioning by mapViewModel.positioning.collectAsState()

    val defaultBuilding = remember { BuildingFloorRegistry.getBuilding("a") ?: BuildingFloorRegistry.allBuildings().first() }
    var manualIndoorOverride by remember { mutableStateOf(false) }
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

    val controllerIndoor = uiState.mapMode as? MapDisplayMode.IndoorBuildingPlan
    LaunchedEffect(controllerIndoor?.building?.campusCode) {
        val code = controllerIndoor?.building?.campusCode ?: return@LaunchedEffect
        val info = BuildingFloorRegistry.getBuilding(code) ?: return@LaunchedEffect
        activeBuilding = info
        val nextFloor = if (info.floors.size > 1) 1 else 0
        selectedFloorIndex = nextFloor
        selectedRoom = info.floors[nextFloor].rooms.firstOrNull()
        manualIndoorOverride = false
    }

    val isIndoor = controllerIndoor != null || manualIndoorOverride
    val safeFloorIndex = selectedFloorIndex.coerceIn(0, activeBuilding.floors.lastIndex.coerceAtLeast(0))
    val currentFloor = activeBuilding.floors[safeFloorIndex]

    // Keep MapViewModel active floor & hardware BLE snapshots synchronized at 5–10 Hz
    LaunchedEffect(currentFloor.id) {
        mapViewModel.setActiveFloor(currentFloor.id)
    }
    LaunchedEffect(positioning.floorBeacons) {
        bleController.updatePlacedNodes(positioning.floorBeacons)
    }
    LaunchedEffect(hwBleStatus, hwBleDetail, hwDetectedBeacons) {
        mapViewModel.onRealBleSnapshot(
            status = hwBleStatus,
            statusDetail = hwBleDetail,
            detectedBeacons = hwDetectedBeacons,
        )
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
    val modeBadgeText =
        when {
            isIndoor && positioning.bleSourceMode == BleSourceMode.MOCK -> "TRYB: WEWNĄTRZ (Mock BLE)"
            isIndoor -> "TRYB: WEWNĄTRZ (iNode BLE)"
            else -> "TRYB: ZEWNĄTRZ (GPS)"
        }
    val handoffText =
        when {
            isIndoor && positioning.userPosition != null ->
                "Pozycja BLE aktywna • ${positioning.matchedBeaconCount} dopas. iNode (${activeBuilding.name})"
            isIndoor && positioning.detectedBeacons.isNotEmpty() ->
                "Wykryto ${positioning.detectedBeacons.size} BLE — zarejestruj ich MAC w backendzie dla pozycji (x, y)"
            isIndoor ->
                "Automatyczny Handoff: GPS → BLE (${activeBuilding.name})"
            !uiState.hasLocationPermission ->
                "GPS: dotknij badge'a trybu, aby przyznać uprawnienia"
            else ->
                "GPS aktywny • Wejdź do budynku dla handoffu BLE"
        }

    fun switchToIndoor(
        building: BuildingInfo = activeBuilding,
        floorIdx: Int = safeFloorIndex,
        room: FloorRoom? = selectedRoom
    ) {
        activeBuilding = building
        val clamped = floorIdx.coerceIn(0, building.floors.lastIndex.coerceAtLeast(0))
        selectedFloorIndex = clamped
        selectedRoom = room ?: building.floors[clamped].rooms.firstOrNull()
        val matchingOsm = uiState.quickJumpBuildings.find { it.campusCode.equals(building.code, ignoreCase = true) }
        if (matchingOsm != null) {
            onEnterBuildingPreview(matchingOsm)
        } else {
            manualIndoorOverride = true
        }
    }

    fun switchToOutdoor() {
        manualIndoorOverride = false
        onStepOutsideBuilding()
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(AppColors.CanvasBg)
                .safeDrawingPadding(),
    ) {
        WmPkTopHeader(
            modeBadgeText = modeBadgeText,
            isIndoor = isIndoor,
            onBadgeClick = {
                if (!uiState.hasLocationPermission) {
                    onRequestLocationPermission()
                } else if (isIndoor) {
                    switchToOutdoor()
                } else {
                    switchToIndoor()
                }
            },
        )

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NavigationModeSwitch(
                isIndoor = isIndoor,
                onSelectOutdoor = ::switchToOutdoor,
                onSelectIndoor = { switchToIndoor() },
            )

            NavigationSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                results = searchResults,
                onSelectResult = { match ->
                    searchQuery = ""
                    routeActive = true
                    switchToIndoor(
                        building = match.building,
                        floorIdx = match.floorIndex,
                        room = match.room,
                    )
                    mapViewModel.fetchRoute(match.building.code, match.room.id, match.room.name)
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
                    mapViewModel.setBleSourceMode(mode)
                    if (mode == BleSourceMode.REAL_BLE) {
                        bleController.requestPermissionsAndStart()
                    }
                },
                onRequestBlePermissions = { bleController.requestPermissionsAndStart() },
            )
        }

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
        ) {
            when {
                uiState.isLoading && !isIndoor -> LoadingContent()
                uiState.errorMessage != null && !isIndoor -> ErrorContent(message = uiState.errorMessage)
                isIndoor -> {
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
                            val nextIdx = if (chosen.floors.size > 1) 1 else 0
                            mapViewModel.clearRoute()
                            switchToIndoor(
                                building = chosen,
                                floorIdx = nextIdx,
                                room = chosen.floors[nextIdx].rooms.firstOrNull(),
                            )
                        },
                        onSelectFloor = { idx ->
                            selectedFloorIndex = idx
                            selectedRoom = activeBuilding.floors[idx].rooms.firstOrNull()
                            mapViewModel.clearRoute()
                        },
                        onSelectRoom = { room ->
                            selectedRoom = room
                            if (room != null) {
                                routeActive = true
                                mapViewModel.fetchRoute(activeBuilding.code, room.id, room.name)
                            } else {
                                routeActive = false
                                mapViewModel.clearRoute()
                            }
                        },
                        onSwitchToOutdoor = ::switchToOutdoor,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                uiState.mapData != null -> {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AppColors.FloorCanvasBg),
                    ) {
                        OsmMapCanvas(
                            mapData = uiState.mapData,
                            userLocation = uiState.userLocation,
                            onMapTap = onMapTap,
                            modifier = Modifier.fillMaxSize(),
                        )

                        MiniMapSwitchCard(
                            isIndoor = false,
                            onClick = { switchToIndoor() },
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                        )
                    }
                }
            }

            if (uiState.isOutOfMapBounds && !isIndoor) {
                OutOfBoundsNoticeBanner(
                    onClick = onOpenOutOfBoundsDialog,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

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
            handoffText = handoffText,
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
                    switchToIndoor()
                    selectedRoom?.let { mapViewModel.fetchRoute(activeBuilding.code, it.id, it.name) }
                } else {
                    if (selectedRoom == null) {
                        selectedRoom = currentFloor.rooms.firstOrNull()
                    }
                    val nextActive = !routeActive
                    routeActive = nextActive
                    if (nextActive) {
                        selectedRoom?.let { mapViewModel.fetchRoute(activeBuilding.code, it.id, it.name) }
                    } else {
                        mapViewModel.clearRoute()
                    }
                }
            },
            onSaveBackendUrl = mapViewModel::setBackendBaseUrl,
            onRefreshBackend = { mapViewModel.refreshBackend(forceRefresh = true) },
        )
    }

    if (uiState.showOutOfBoundsDialog && uiState.isOutOfMapBounds) {
        OutOfBoundsNavigationDialog(
            departure = uiState.userLocation,
            arrival = uiState.arrivalPointSouthOfBuildingA,
            onDismiss = onDismissOutOfBoundsDialog,
        )
    }
}

@Composable
private fun OutOfBoundsNoticeBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.SurfaceElevated.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, AppColors.Warn),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "GPS poza granicami map.osm",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Warn,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Nawiguj do kampusu",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = AppColors.CyanAccent,
            )
        }
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = AppColors.CyanAccent)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Wczytywanie mapy kampusu...",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun ErrorContent(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            color = AppColors.Error,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

internal fun formatGeoCoordinate(value: Double): String = ExternalNavigationUrlBuilder.formatCoordinate(value)
