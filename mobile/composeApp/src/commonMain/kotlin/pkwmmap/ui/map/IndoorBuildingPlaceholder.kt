package pkwmmap.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.LocationSourceMode
import pkwmmap.domain.model.OsmBuilding

/**
 * Placeholder view displayed instead of OpenStreetMap whenever the user's location
 * enters an OSM building polygon.
 */
@Composable
fun IndoorBuildingPlaceholder(
    building: OsmBuilding,
    userLocation: GeoPoint,
    locationSource: LocationSourceMode,
    onStepOutside: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color(0xFFF6F7FB))
                .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = Color(0xFFE3F2FD),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = "TRYB WEWNĄTRZBUDYNKOWY",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0D47A1)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = building.displayName,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        val campusSubtitle =
            building.campusCode?.let { code ->
                "Rozpoznany budynek kampusu PK: ${code.uppercase()}"
            } ?: "Budynek OSM (${building.buildingType}, ID: ${building.id})"
        Text(
            text = campusSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF546E7A),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(220.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, Color(0xFFCFD8DC))
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Plan budynku (Placeholder)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF263238)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text =
                            "Mapa OpenStreetMap została wyłączona.\n" +
                                "Widok planu pięter i pozycjonowania BLE zostanie tutaj zaimplementowany.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF607D8B),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val coordsText =
            "${formatGeoCoordinate(userLocation.lat)}, ${formatGeoCoordinate(userLocation.lon)}"
        Text(
            text = "Pozycja: $coordsText",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF607D8B)
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (locationSource == LocationSourceMode.SIMULATED) {
            Button(onClick = onStepOutside) {
                Text(text = "Wyjdź z budynku (wróć do OSM)")
            }
        } else {
            Text(
                text = "Wyjście poza obrys budynku na GPS automatycznie przywróci mapę OSM.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF455A64),
                textAlign = TextAlign.Center
            )
        }
    }
}
