package pkwmmap.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.navigation.ExternalNavigationProvider
import pkwmmap.domain.navigation.ExternalNavigationUrlBuilder
import pkwmmap.platform.navigation.rememberExternalNavigationLauncher

/**
 * Popup shown when the user's GPS position is outside `map.osm` bounds,
 * allowing them to forward navigation to an external app toward a point south of Building A.
 */
@Composable
fun OutOfBoundsNavigationDialog(
    departure: GeoPoint,
    arrival: GeoPoint,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenUri: ((String) -> Unit)? = null,
) {
    val externalLauncher = rememberExternalNavigationLauncher()
    var selectedProvider by remember { mutableStateOf(ExternalNavigationProvider.GOOGLE_MAPS) }
    var launchError by remember { mutableStateOf<String?>(null) }

    val departureText =
        "${ExternalNavigationUrlBuilder.formatCoordinate(departure.lat)}, " +
            ExternalNavigationUrlBuilder.formatCoordinate(departure.lon)
    val arrivalText =
        "${ExternalNavigationUrlBuilder.formatCoordinate(arrival.lat)}, " +
            ExternalNavigationUrlBuilder.formatCoordinate(arrival.lon)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = {
            Text(
                text = "Poza obszarem mapy kampusu",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text =
                        "Twoja bieżąca pozycja GPS znajduje się poza granicami map.osm. " +
                            "Wybierz zewnętrzną nawigację, aby wyznaczyć trasę na kampus (okolice Bud. A).",
                    style = MaterialTheme.typography.bodyMedium,
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Start (GPS): $departureText",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Cel (na południe od Bud. A): $arrivalText",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                ExternalNavigationProvider.entries.forEach { provider ->
                    val isSelected = provider == selectedProvider
                    ProviderOptionRow(
                        provider = provider,
                        selected = isSelected,
                        onSelect = {
                            selectedProvider = provider
                            launchError = null
                        },
                    )
                }

                launchError?.let { errorMsg ->
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val url = ExternalNavigationUrlBuilder.buildUrl(selectedProvider, departure, arrival)
                    val result =
                        runCatching {
                            if (onOpenUri != null) {
                                onOpenUri(url)
                            } else {
                                externalLauncher.open(url, selectedProvider.preferBrowser)
                            }
                        }
                    if (result.isSuccess) {
                        onDismiss()
                    } else {
                        launchError = "Nie udało się otworzyć aplikacji ${selectedProvider.displayName}."
                    }
                },
            ) {
                Text(text = "Otwórz nawigację")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Zostań w aplikacji")
            }
        },
    )
}

@Composable
private fun ProviderOptionRow(
    provider: ExternalNavigationProvider,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            Color.Transparent
        }

    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onSelect),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(
                    text = provider.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
