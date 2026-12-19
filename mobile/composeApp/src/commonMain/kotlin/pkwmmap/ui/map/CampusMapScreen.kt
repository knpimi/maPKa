package pkwmmap.ui.map

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.LocationSourceMode
import pkwmmap.domain.model.MapDisplayMode
import pkwmmap.domain.model.OsmBuilding
import pkwmmap.domain.navigation.ExternalNavigationUrlBuilder

/**
 * Main map screen switching between the OpenStreetMap canvas and the indoor building placeholder.
 */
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
    onOpenOutOfBoundsDialog: () -> Unit = {}
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color(0xFFF2EFE9))
                .safeDrawingPadding()
    ) {
        MapModeHeader(
            uiState = uiState,
            onLocationSourceSelect = onLocationSourceSelect,
            onRequestLocationPermission = onRequestLocationPermission
        )

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
        ) {
            when {
                uiState.isLoading -> LoadingContent()
                uiState.errorMessage != null -> ErrorContent(message = uiState.errorMessage)
                uiState.mapData != null -> {
                    when (val mode = uiState.mapMode) {
                        MapDisplayMode.OutdoorOsm -> {
                            OsmMapCanvas(
                                mapData = uiState.mapData,
                                userLocation = uiState.userLocation,
                                onMapTap = onMapTap
                            )
                        }

                        is MapDisplayMode.IndoorBuildingPlan -> {
                            IndoorBuildingPlaceholder(
                                building = mode.building,
                                userLocation = uiState.userLocation,
                                locationSource = uiState.locationSource,
                                onStepOutside = onStepOutsideBuilding
                            )
                        }
                    }
                }
            }

            if (uiState.isOutOfMapBounds) {
                OutOfBoundsNoticeBanner(
                    onClick = onOpenOutOfBoundsDialog,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        if (uiState.mapMode is MapDisplayMode.OutdoorOsm && uiState.mapData != null) {
            OutdoorQuickJumpBar(
                buildings = uiState.quickJumpBuildings,
                userLocation = uiState.userLocation,
                onBuildingSelect = onEnterBuildingPreview
            )
        }
    }

    if (uiState.showOutOfBoundsDialog && uiState.isOutOfMapBounds) {
        OutOfBoundsNavigationDialog(
            departure = uiState.userLocation,
            arrival = uiState.arrivalPointSouthOfBuildingA,
            onDismiss = onDismissOutOfBoundsDialog
        )
    }
}

@Composable
private fun OutOfBoundsNoticeBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFF3E0),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GPS poza granicami map.osm",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE65100),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Nawiguj do kampusu",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFBF360C)
            )
        }
    }
}

@Composable
private fun MapModeHeader(
    uiState: CampusMapUiState,
    onLocationSourceSelect: (LocationSourceMode) -> Unit,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIndoor = uiState.mapMode is MapDisplayMode.IndoorBuildingPlan
    val modeLabel =
        when (val mode = uiState.mapMode) {
            MapDisplayMode.OutdoorOsm -> "OpenStreetMap (na zewnątrz)"
            is MapDisplayMode.IndoorBuildingPlan -> "Plan budynku: ${mode.building.displayName}"
        }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isIndoor) Color(0xFF0D47A1) else Color(0xFF263238),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = modeLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = uiState.locationSource == LocationSourceMode.SIMULATED,
                    onClick = { onLocationSourceSelect(LocationSourceMode.SIMULATED) },
                    label = { Text(text = "Symulacja") }
                )
                FilterChip(
                    selected = uiState.locationSource == LocationSourceMode.GPS,
                    onClick = {
                        if (!uiState.hasLocationPermission) {
                            onRequestLocationPermission()
                        }
                        onLocationSourceSelect(LocationSourceMode.GPS)
                    },
                    label = { Text(text = "GPS") }
                )
            }
        }
    }
}

@Composable
private fun OutdoorQuickJumpBar(
    buildings: List<OsmBuilding>,
    userLocation: GeoPoint,
    onBuildingSelect: (OsmBuilding) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val coordsText =
                "${formatGeoCoordinate(userLocation.lat)}, ${formatGeoCoordinate(userLocation.lon)}"
            Text(
                text = "Dotknij mapy lub wybierz budynek ($coordsText)",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF546E7A)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (building in buildings.take(12)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFECEFF1)
                    ) {
                        TextButton(onClick = { onBuildingSelect(building) }) {
                            Text(
                                text = building.displayName,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "Wczytywanie map.osm...")
        }
    }
}

@Composable
private fun ErrorContent(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

internal fun formatGeoCoordinate(value: Double): String =
    ExternalNavigationUrlBuilder.formatCoordinate(value)
