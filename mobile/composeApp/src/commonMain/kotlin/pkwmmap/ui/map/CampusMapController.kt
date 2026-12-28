package pkwmmap.ui.map

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pkwmmap.data.repository.OsmMapSource
import pkwmmap.domain.map.OsmBuildingDetector
import pkwmmap.domain.map.OsmMapParser
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.LocationSourceMode
import pkwmmap.domain.model.MapDisplayMode
import pkwmmap.domain.model.OsmBuilding
import pkwmmap.domain.model.OsmMapData
import pkwmmap.domain.navigation.CampusArrivalPoint
import pkwmmap.domain.navigation.OutOfBoundsNavigationPolicy
import pkwmmap.platform.location.LocationTracker

data class CampusMapUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val mapData: OsmMapData? = null,
    val userLocation: GeoPoint = DEFAULT_CAMPUS_OUTDOOR_LOCATION,
    val locationSource: LocationSourceMode = LocationSourceMode.GPS,
    val hasLocationPermission: Boolean = false,
    val hasGpsFix: Boolean = false,
    val isOutOfMapBounds: Boolean = false,
    val showOutOfBoundsDialog: Boolean = false,
    val arrivalPointSouthOfBuildingA: GeoPoint = CampusArrivalPoint.FALLBACK_SOUTH_OF_BUILDING_A,
    val mapMode: MapDisplayMode = MapDisplayMode.OutdoorOsm
) {
    val quickJumpBuildings: List<OsmBuilding>
        get() =
            mapData
                ?.buildings
                .orEmpty()
                .filter { !it.isElevatedOnly && !it.name.isNullOrBlank() }
                .sortedWith(
                    compareBy<OsmBuilding> { it.campusCode == null }
                        .thenBy { it.campusCode ?: it.displayName }
                )

    companion object {
        // Outdoor campus walkway near Bud. A & Bud. B in map.osm
        val DEFAULT_CAMPUS_OUTDOOR_LOCATION = GeoPoint(lat = 50.07535, lon = 19.99690)
    }
}

/**
 * State controller loading `map.osm` and switching between [MapDisplayMode.OutdoorOsm]
 * and [MapDisplayMode.IndoorBuildingPlan] whenever the user's position enters an OSM building.
 */
class CampusMapController(
    private val mapSource: OsmMapSource,
    private val locationTracker: LocationTracker,
    private val scope: CoroutineScope,
    private val parseDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val _uiState =
        MutableStateFlow(
            CampusMapUiState(hasLocationPermission = locationTracker.hasLocationPermission())
        )
    val uiState: StateFlow<CampusMapUiState> = _uiState.asStateFlow()

    private var gpsJob: Job? = null
    private var outsideTickCount = 0
    private var dismissedOutOfBoundsPrompt: Boolean = false

    fun initialize() {
        if (_uiState.value.mapData != null) return
        scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val xml = mapSource.loadOsmXml()
                withContext(parseDispatcher) {
                    OsmMapParser.parse(xml)
                }
            }.onSuccess { parsed ->
                val arrivalPoint = CampusArrivalPoint.southOfBuildingA(parsed.buildings)
                _uiState.update { current ->
                    val mode = OsmBuildingDetector.resolveMapMode(current.userLocation, parsed.buildings)
                    current.copy(
                        isLoading = false,
                        mapData = parsed,
                        mapMode = mode,
                        arrivalPointSouthOfBuildingA = arrivalPoint
                    )
                }
                if (_uiState.value.locationSource == LocationSourceMode.GPS &&
                    _uiState.value.hasLocationPermission
                ) {
                    startGpsTracking()
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Nie udało się wczytać mapy OSM"
                    )
                }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted && _uiState.value.locationSource == LocationSourceMode.GPS) {
            startGpsTracking()
        }
    }

    fun setLocationSource(source: LocationSourceMode) {
        when (source) {
            LocationSourceMode.SIMULATED -> {
                outsideTickCount = 0
                dismissedOutOfBoundsPrompt = false
                _uiState.update {
                    it.copy(
                        locationSource = source,
                        hasGpsFix = false,
                        isOutOfMapBounds = false,
                        showOutOfBoundsDialog = false
                    )
                }
                stopGpsTracking()
            }
            LocationSourceMode.GPS -> {
                outsideTickCount = 0
                val permitted = locationTracker.hasLocationPermission()
                _uiState.update {
                    it.copy(
                        locationSource = source,
                        hasLocationPermission = permitted,
                        hasGpsFix = false,
                        isOutOfMapBounds = false,
                        showOutOfBoundsDialog = false
                    )
                }
                if (permitted) {
                    startGpsTracking()
                }
            }
        }
    }

    fun updateSimulatedLocation(point: GeoPoint) {
        outsideTickCount = 0
        dismissedOutOfBoundsPrompt = false
        _uiState.update { current ->
            val buildings = current.mapData?.buildings.orEmpty()
            current.copy(
                locationSource = LocationSourceMode.SIMULATED,
                userLocation = point,
                hasGpsFix = false,
                isOutOfMapBounds = false,
                showOutOfBoundsDialog = false,
                mapMode = OsmBuildingDetector.resolveMapMode(point, buildings)
            )
        }
        stopGpsTracking()
    }

    fun enterBuildingForPreview(building: OsmBuilding) {
        updateSimulatedLocation(building.centroid)
    }

    fun stepOutsideActiveBuilding() {
        val current = _uiState.value
        val activeMode = current.mapMode
        if (activeMode is MapDisplayMode.IndoorBuildingPlan) {
            val buildings = current.mapData?.buildings.orEmpty()
            val outsidePoint = OsmBuildingDetector.pointJustOutside(activeMode.building, buildings)
            updateSimulatedLocation(outsidePoint)
        }
    }

    fun updateGpsLocation(point: GeoPoint) {
        _uiState.update { current ->
            if (current.locationSource != LocationSourceMode.GPS) return@update current
            val buildings = current.mapData?.buildings.orEmpty()
            val activeBuilding = (current.mapMode as? MapDisplayMode.IndoorBuildingPlan)?.building
            val candidateMode =
                OsmBuildingDetector.resolveMapModeSticky(
                    point,
                    buildings,
                    activeBuilding
                )
            val newMode =
                if (activeBuilding != null && candidateMode is MapDisplayMode.OutdoorOsm) {
                    outsideTickCount++
                    if (outsideTickCount >= EXIT_BUILDING_TICKS) {
                        outsideTickCount = 0
                        candidateMode
                    } else {
                        current.mapMode
                    }
                } else {
                    outsideTickCount = 0
                    candidateMode
                }

            val outOfBounds = OutOfBoundsNavigationPolicy.isOutOfBounds(point, current.mapData?.bounds)
            if (!outOfBounds) {
                dismissedOutOfBoundsPrompt = false
            }
            val shouldShowDialog = outOfBounds && !dismissedOutOfBoundsPrompt

            current.copy(
                userLocation = point,
                hasGpsFix = true,
                isOutOfMapBounds = outOfBounds,
                showOutOfBoundsDialog = shouldShowDialog,
                mapMode = newMode
            )
        }
    }

    fun dismissOutOfBoundsDialog() {
        dismissedOutOfBoundsPrompt = true
        _uiState.update { it.copy(showOutOfBoundsDialog = false) }
    }

    fun openOutOfBoundsDialog() {
        _uiState.update { current ->
            if (current.isOutOfMapBounds) current.copy(showOutOfBoundsDialog = true) else current
        }
    }

    companion object {
        private const val EXIT_BUILDING_TICKS = 3
    }

    private fun startGpsTracking() {
        if (gpsJob?.isActive == true) return
        gpsJob =
            scope.launch {
                locationTracker.observeLocations().collect { point ->
                    updateGpsLocation(point)
                }
            }
    }

    private fun stopGpsTracking() {
        gpsJob?.cancel()
        gpsJob = null
    }
}
