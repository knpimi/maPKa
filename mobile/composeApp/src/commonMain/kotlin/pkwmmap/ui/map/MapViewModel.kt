package pkwmmap.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import pkwmmap.data.api.BackendRouteDto
import pkwmmap.data.api.BackendSyncResult
import pkwmmap.data.api.PkwmBackendApi
import pkwmmap.data.api.loadSavedBackendBaseUrl
import pkwmmap.data.api.saveBackendBaseUrl
import pkwmmap.data.repository.BeaconRepository
import pkwmmap.data.repository.FakeBeaconRepository
import pkwmmap.data.repository.RemoteBeaconRepository
import pkwmmap.domain.map.MapScene
import pkwmmap.domain.map.MapSceneBuilder
import pkwmmap.domain.map.OsmParser
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.domain.model.EddystoneFrame
import pkwmmap.domain.positioning.BeaconTrilaterator
import pkwmmap.domain.positioning.RssiDistanceEstimator
import pkwmmap.generated.resources.Res
import pkwmmap.platform.ble.BleScanStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

sealed interface MapUiState {
    data object Loading : MapUiState

    data class Ready(
        val scene: MapScene
    ) : MapUiState

    data class Error(
        val message: String
    ) : MapUiState
}

enum class BleSourceMode {
    REAL_BLE,
    MOCK,
}

data class IndoorPositioningUiState(
    val activeFloorId: String = "a-f1",
    val bleSourceMode: BleSourceMode = BleSourceMode.REAL_BLE,
    val scanStatus: BleScanStatus = BleScanStatus.IDLE,
    val scanStatusDetail: String = "Skaner BLE gotowy",
    val floorBeacons: List<BeaconNode> = emptyList(),
    val detectedBeacons: List<DetectedBeacon> = emptyList(),
    val userPosition: Pair<Float, Float>? = null,
    val matchedBeaconCount: Int = 0,
    val backendBaseUrl: String = PkwmBackendApi.DEFAULT_BASE_URL,
    val backendSync: BackendSyncResult? = null,
    val isSyncingBackend: Boolean = false,
    val activeRoute: BackendRouteDto? = null,
    val routeInstruction: String? = null,
)

class MapViewModel(
    private val backendApi: PkwmBackendApi = PkwmBackendApi(),
    private val fakeBeaconRepository: BeaconRepository = FakeBeaconRepository(),
    initialBaseUrl: String = loadSavedBackendBaseUrl(PkwmBackendApi.DEFAULT_BASE_URL),
    private val autoLoadMap: Boolean = true,
    private val autoSyncBackend: Boolean = true,
    private val mockTickIntervalMillis: Long = 150L,
    private val externalScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope: CoroutineScope get() = externalScope ?: viewModelScope

    private val _state = MutableStateFlow<MapUiState>(MapUiState.Loading)
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private val _positioning =
        MutableStateFlow(
            IndoorPositioningUiState(backendBaseUrl = PkwmBackendApi.normalizeBaseUrl(initialBaseUrl)),
        )
    val positioning: StateFlow<IndoorPositioningUiState> = _positioning.asStateFlow()

    private val remoteBeaconRepository =
        RemoteBeaconRepository(
            api = backendApi,
            baseUrlProvider = { _positioning.value.backendBaseUrl },
        )

    private var mockLoopJob: Job? = null
    private var lastRealStatus: BleScanStatus = BleScanStatus.IDLE
    private var lastRealDetail: String = "Skaner BLE gotowy"
    private var lastRealBeacons: List<DetectedBeacon> = emptyList()
    private val mockRandom = Random(42)

    init {
        if (autoLoadMap) {
            loadMapScene()
        }
        if (autoSyncBackend) {
            refreshBackend()
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    @Suppress("TooGenericExceptionCaught")
    private fun loadMapScene() {
        scope.launch {
            _state.value =
                try {
                    val scene =
                        withContext(Dispatchers.Default) {
                            val xml = Res.readBytes("files/map.osm").decodeToString()
                            MapSceneBuilder.build(OsmParser.parse(xml))
                        }
                    MapUiState.Ready(scene)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MapUiState.Error(e.message ?: "Nie udało się wczytać mapy")
                }
        }
    }

    fun setBleSourceMode(mode: BleSourceMode) {
        if (_positioning.value.bleSourceMode == mode) return
        _positioning.update {
            it.copy(
                bleSourceMode = mode,
                userPosition = null,
                detectedBeacons = emptyList(),
                matchedBeaconCount = 0,
            )
        }
        when (mode) {
            BleSourceMode.MOCK -> startMockPositioningLoop()
            BleSourceMode.REAL_BLE -> {
                stopMockPositioningLoop()
                scope.launch {
                    val floorId = _positioning.value.activeFloorId
                    val cached = remoteBeaconRepository.getBeaconsForFloor(floorId)
                    _positioning.update { it.copy(floorBeacons = cached) }
                    applyBleSnapshot(lastRealStatus, lastRealDetail, lastRealBeacons)
                }
            }
        }
    }

    fun setActiveFloor(floorId: String) {
        if (_positioning.value.activeFloorId.equals(floorId, ignoreCase = true)) return
        _positioning.update {
            it.copy(
                activeFloorId = floorId,
                userPosition = null,
                activeRoute = null,
                routeInstruction = null,
            )
        }
        scope.launch {
            val repo = activeRepository()
            val floorNodes = repo.getBeaconsForFloor(floorId)
            _positioning.update { it.copy(floorBeacons = floorNodes) }
            if (_positioning.value.bleSourceMode == BleSourceMode.REAL_BLE) {
                applyBleSnapshot(lastRealStatus, lastRealDetail, lastRealBeacons)
            }
        }
    }

    fun setBackendBaseUrl(newUrl: String) {
        val normalized = PkwmBackendApi.normalizeBaseUrl(newUrl)
        saveBackendBaseUrl(normalized)
        remoteBeaconRepository.clearCache()
        _positioning.update { it.copy(backendBaseUrl = normalized) }
        refreshBackend(forceRefresh = true)
    }

    fun refreshBackend(forceRefresh: Boolean = true) {
        scope.launch {
            _positioning.update { it.copy(isSyncingBackend = true) }
            val floorId = _positioning.value.activeFloorId
            if (forceRefresh) {
                remoteBeaconRepository.clearCache()
            }
            val syncResult = remoteBeaconRepository.sync(floorId = floorId)
            val floorNodes =
                if (_positioning.value.bleSourceMode == BleSourceMode.REAL_BLE) {
                    remoteBeaconRepository.getBeaconsForFloor(floorId)
                } else {
                    fakeBeaconRepository.getBeaconsForFloor(floorId)
                }
            _positioning.update {
                it.copy(
                    backendSync = syncResult,
                    floorBeacons = floorNodes,
                    isSyncingBackend = false,
                )
            }
            if (_positioning.value.bleSourceMode == BleSourceMode.REAL_BLE) {
                applyBleSnapshot(lastRealStatus, lastRealDetail, lastRealBeacons)
            }
        }
    }

    /**
     * Feeds a live hardware BLE snapshot (~5–10 Hz) from Android/iOS into [BeaconTrilaterator].
     */
    fun onRealBleSnapshot(
        status: BleScanStatus,
        statusDetail: String,
        detectedBeacons: List<DetectedBeacon>,
    ) {
        lastRealStatus = status
        lastRealDetail = statusDetail
        lastRealBeacons = detectedBeacons
        if (_positioning.value.bleSourceMode == BleSourceMode.REAL_BLE) {
            applyBleSnapshot(status, statusDetail, detectedBeacons)
        }
    }

    fun fetchRoute(
        buildingCode: String,
        roomId: String,
        roomDisplayName: String,
    ) {
        val current = _positioning.value
        val start = current.userPosition ?: (0.5f to 0.5f)
        scope.launch {
            val remote =
                runCatching {
                    backendApi.getRoute(
                        baseUrl = current.backendBaseUrl,
                        fromFloor = current.activeFloorId,
                        fromX = start.first,
                        fromY = start.second,
                        toRoomId = roomId,
                        fromBuilding = buildingCode.lowercase(),
                    )
                }.getOrNull()
            val instruction =
                remote
                    ?.steps
                    ?.firstOrNull { it.floorId.equals(current.activeFloorId, ignoreCase = true) }
                    ?.instruction
                    ?: remote?.steps?.firstOrNull()?.instruction
                    ?: "Trasa podglądowa do $roomDisplayName (brak /api/v1/route na backendzie)"
            _positioning.update {
                it.copy(
                    activeRoute = remote,
                    routeInstruction = instruction,
                )
            }
        }
    }

    fun clearRoute() {
        _positioning.update { it.copy(activeRoute = null, routeInstruction = null) }
    }

    private fun activeRepository(): BeaconRepository =
        when (_positioning.value.bleSourceMode) {
            BleSourceMode.REAL_BLE -> remoteBeaconRepository
            BleSourceMode.MOCK -> fakeBeaconRepository
        }

    private fun applyBleSnapshot(
        status: BleScanStatus,
        statusDetail: String,
        detected: List<DetectedBeacon>,
    ) {
        val current = _positioning.value
        val floorNodes = current.floorBeacons
        val matchedCount = countMatchedBeacons(detected, floorNodes)
        val nextPosition =
            BeaconTrilaterator.estimateNormalizedPosition(
                detectedBeacons = detected,
                placedNodes = floorNodes,
                floorId = current.activeFloorId,
                previousPosition = current.userPosition,
                smoothingAlpha = 0.35f,
            )
        _positioning.update {
            it.copy(
                scanStatus = status,
                scanStatusDetail = statusDetail,
                detectedBeacons = detected,
                matchedBeaconCount = matchedCount,
                userPosition = nextPosition,
            )
        }
    }

    private fun startMockPositioningLoop() {
        stopMockPositioningLoop()
        mockLoopJob =
            scope.launch {
                var tick = 0L
                while (isActive && _positioning.value.bleSourceMode == BleSourceMode.MOCK) {
                    val floorId = _positioning.value.activeFloorId
                    val nodes = fakeBeaconRepository.getBeaconsForFloor(floorId)
                    if (_positioning.value.floorBeacons != nodes) {
                        _positioning.update { it.copy(floorBeacons = nodes) }
                    }
                    val simulated = buildMockBleSnapshot(nodes = nodes, tick = tick)
                    applyBleSnapshot(
                        status = BleScanStatus.SCANNING,
                        statusDetail = "Symulacja BLE (~6.7 Hz, ${nodes.size} iNode)",
                        detected = simulated,
                    )
                    tick++
                    delay(mockTickIntervalMillis)
                }
            }
    }

    private fun stopMockPositioningLoop() {
        mockLoopJob?.cancel()
        mockLoopJob = null
    }

    private fun buildMockBleSnapshot(
        nodes: List<BeaconNode>,
        tick: Long,
    ): List<DetectedBeacon> {
        val phase = (tick % 120L).toDouble() / 120.0 * 2.0 * PI
        val simX = (0.50 + 0.14 * cos(phase)).toFloat().coerceIn(0.15f, 0.85f)
        val simY = (0.50 + 0.24 * sin(phase)).toFloat().coerceIn(0.15f, 0.85f)
        val spanMeters = 25.0

        return nodes
            .map { node ->
                val distMeters =
                    (hypot((simX - node.x).toDouble(), (simY - node.y).toDouble()) * spanMeters)
                        .coerceAtLeast(0.6)
                val txAt0m = RssiDistanceEstimator.txPowerAt1mTo0m(node.txPowerAt1m)
                val baseRssi = RssiDistanceEstimator.rssiForDistanceMeters(distMeters, txAt0m)
                val noisyRssi = (baseRssi + mockRandom.nextInt(-2, 3)).coerceIn(-98, -35)
                val estDist = RssiDistanceEstimator.estimateDistanceMeters(noisyRssi, txAt0m)
                DetectedBeacon(
                    beaconId = node.beaconId,
                    macAddress = node.macAddress ?: node.beaconId,
                    label = node.label,
                    rssi = noisyRssi,
                    txPowerAt0m = txAt0m,
                    estimatedDistanceMeters = estDist,
                    frame =
                        EddystoneFrame.InodeFrame(
                            deviceName = node.label,
                            manufacturerHex = "0x9082:MOCK",
                        ),
                    telemetry =
                        EddystoneFrame.TlmFrame(
                            version = 0,
                            batteryMv = 3010,
                            temperatureCelsius = 22.4f,
                            pduCount = 1000L + tick,
                            uptimeSeconds = tick,
                        ),
                    lastSeenMillis = tick * mockTickIntervalMillis,
                )
            }.sortedByDescending { it.rssi }
    }

    private fun countMatchedBeacons(
        detected: List<DetectedBeacon>,
        placed: List<BeaconNode>,
    ): Int {
        if (detected.isEmpty() || placed.isEmpty()) return 0
        val byId = placed.map { it.id.lowercase() }.toSet()
        val byBeaconId = placed.map { it.beaconId.lowercase() }.toSet()
        val byMac = placed.mapNotNull { it.macAddress?.lowercase() }.toSet()
        return detected.count { b ->
            val id = b.beaconId.lowercase()
            val mac = b.macAddress.lowercase()
            id in byId || id in byBeaconId || mac in byMac
        }
    }

    override fun onCleared() {
        stopMockPositioningLoop()
        super.onCleared()
    }
}
