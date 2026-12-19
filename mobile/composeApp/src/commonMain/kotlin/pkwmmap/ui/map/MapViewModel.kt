package pkwmmap.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import pkwmmap.domain.map.MapScene
import pkwmmap.domain.map.MapSceneBuilder
import pkwmmap.domain.map.OsmParser
import pkwmmap.generated.resources.Res

sealed interface MapUiState {
    data object Loading : MapUiState

    data class Ready(
        val scene: MapScene
    ) : MapUiState

    data class Error(
        val message: String
    ) : MapUiState
}

class MapViewModel : ViewModel() {
    private val _state = MutableStateFlow<MapUiState>(MapUiState.Loading)
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    init {
        load()
    }

    @OptIn(ExperimentalResourceApi::class)
    @Suppress("TooGenericExceptionCaught")
    private fun load() {
        viewModelScope.launch {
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
}
