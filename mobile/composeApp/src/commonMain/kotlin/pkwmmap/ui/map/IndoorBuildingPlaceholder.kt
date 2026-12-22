package pkwmmap.ui.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import pkwmmap.data.repository.BuildingFloorRegistry
import pkwmmap.data.repository.FloorInfo
import pkwmmap.data.repository.FloorRoom
import pkwmmap.domain.model.GeoPoint
import pkwmmap.domain.model.LocationSourceMode
import pkwmmap.domain.model.OsmBuilding

@Composable
fun IndoorBuildingPlaceholder(
    building: OsmBuilding,
    userLocation: GeoPoint,
    locationSource: LocationSourceMode,
    onStepOutside: () -> Unit,
    modifier: Modifier = Modifier
) {
    val campusCode = building.campusCode
    val buildingInfo = campusCode?.let { BuildingFloorRegistry.getBuilding(it) }

    if (buildingInfo == null || buildingInfo.floors.isEmpty()) {
        NoBuildingDataFallback(building, locationSource, onStepOutside, modifier)
        return
    }

    var selectedFloorIndex by remember { mutableIntStateOf(0) }
    val currentFloor = buildingInfo.floors[selectedFloorIndex]

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color(0xFFF6F7FB))
    ) {
        FloorSelector(
            buildingName = buildingInfo.name,
            floors = buildingInfo.floors,
            selectedIndex = selectedFloorIndex,
            onFloorSelect = { selectedFloorIndex = it }
        )

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
        ) {
            FloorPlanView(
                floor = currentFloor,
                modifier = Modifier.fillMaxSize()
            )
        }

        BottomBar(
            userLocation = userLocation,
            locationSource = locationSource,
            floorLabel = currentFloor.label,
            roomCount = currentFloor.rooms.size,
            onStepOutside = onStepOutside
        )
    }
}

@Composable
private fun FloorSelector(
    buildingName: String,
    floors: List<FloorInfo>,
    selectedIndex: Int,
    onFloorSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF0D47A1),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = buildingName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                floors.forEachIndexed { index, floor ->
                    FilterChip(
                        selected = index == selectedIndex,
                        onClick = { onFloorSelect(index) },
                        label = {
                            Text(
                                text = floor.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = Color(0xFF0D47A1),
                                containerColor = Color(0x33FFFFFF),
                                labelColor = Color.White
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun FloorPlanView(
    floor: FloorInfo,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedRoom by remember { mutableStateOf<FloorRoom?>(null) }

    Box(
        modifier =
            modifier
                .background(Color(0xFFF0EDE6))
                .onSizeChanged { containerSize = it }
                .pointerInput(floor) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.8f, 5f)
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }.pointerInput(floor) {
                    detectTapGestures(
                        onDoubleTap = {
                            scale = if (scale > 1.5f) 1f else 2.5f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        onTap = { tapOffset ->
                            if (containerSize.width <= 0 || containerSize.height <= 0) return@detectTapGestures
                            val normX = ((tapOffset.x - offsetX) / scale) / containerSize.width
                            val normY = ((tapOffset.y - offsetY) / scale) / containerSize.height
                            val hitRoom =
                                floor.rooms.find { room ->
                                    val dx = room.x - normX
                                    val dy = room.y - normY
                                    dx * dx + dy * dy < 0.0015f
                                }
                            selectedRoom = if (hitRoom == selectedRoom) null else hitRoom
                        }
                    )
                }
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
        ) {
            Image(
                painter = painterResource(floor.drawable),
                contentDescription = "Plan ${floor.label}",
                modifier =
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            drawContent()
                            val w = size.width
                            val h = size.height
                            for (room in floor.rooms) {
                                val cx = room.x * w
                                val cy = room.y * h
                                val isSelected = room == selectedRoom
                                val dotRadius = if (isSelected) 8f else 5f
                                val dotColor =
                                    when (room.type) {
                                        "classroom" -> Color(0xFF1565C0)
                                        "office" -> Color(0xFF2E7D32)
                                        else -> Color(0xFFE65100)
                                    }
                                drawCircle(
                                    color = if (isSelected) Color(0xFFFF6F00) else dotColor,
                                    radius = dotRadius / scale,
                                    center = Offset(cx, cy)
                                )
                                if (isSelected) {
                                    drawCircle(
                                        color = Color(0x44FF6F00),
                                        radius = 18f / scale,
                                        center = Offset(cx, cy)
                                    )
                                }
                            }
                        },
                contentScale = ContentScale.Fit
            )
        }

        if (selectedRoom != null) {
            RoomInfoBubble(
                room = selectedRoom!!,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
            )
        }

        Surface(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            color = Color(0xCC000000),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "${(scale * 100).toInt()}%",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun RoomInfoBubble(
    room: FloorRoom,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val dotColor =
                when (room.type) {
                    "classroom" -> Color(0xFF1565C0)
                    "office" -> Color(0xFF2E7D32)
                    else -> Color(0xFFE65100)
                }
            Box(
                modifier =
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF263238)
                )
                val typeLabel =
                    when (room.type) {
                        "classroom" -> "Sala zajęciowa"
                        "office" -> "Pokój / biuro"
                        else -> "Inne"
                    }
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF607D8B)
                )
            }
        }
    }
}

@Composable
private fun BottomBar(
    userLocation: GeoPoint,
    locationSource: LocationSourceMode,
    floorLabel: String,
    roomCount: Int,
    onStepOutside: () -> Unit,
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$floorLabel · $roomCount sal",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF546E7A)
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (locationSource == LocationSourceMode.SIMULATED) {
                Button(
                    onClick = onStepOutside,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF455A64)
                        ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(text = "Wyjdź z budynku")
                }
            } else {
                val coordsText =
                    "${formatGeoCoordinate(userLocation.lat)}, ${formatGeoCoordinate(userLocation.lon)}"
                Text(
                    text = "GPS: $coordsText",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF607D8B)
                )
            }
        }
    }
}

@Composable
private fun NoBuildingDataFallback(
    building: OsmBuilding,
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
        Text(
            text = building.displayName,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Plan pięter dla tego budynku nie jest jeszcze dostępny.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF607D8B),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (locationSource == LocationSourceMode.SIMULATED) {
            Button(onClick = onStepOutside) {
                Text(text = "Wyjdź z budynku")
            }
        }
    }
}
