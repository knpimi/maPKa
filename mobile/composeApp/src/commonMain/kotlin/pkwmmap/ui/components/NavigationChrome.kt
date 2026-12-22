package pkwmmap.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pkwmmap.data.repository.BuildingFloorRegistry
import pkwmmap.data.repository.FloorInfo
import pkwmmap.data.repository.RoomSearchMatch
import pkwmmap.ui.theme.AppColors

@Composable
fun WmPkTopHeader(
    modeBadgeText: String,
    isIndoor: Boolean,
    onBadgeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AppColors.TopBarBg,
        border = BorderStroke(1.dp, AppColors.BorderSubtle.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PkEmblem(modifier = Modifier.size(28.dp))

            Text(
                text = "WM PK • NAWIGACJA",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isIndoor) AppColors.CyanTintBg else AppColors.SurfaceElevated,
                border =
                    BorderStroke(
                        width = 1.dp,
                        color = if (isIndoor) AppColors.CyanBorder else AppColors.BorderStrong,
                    ),
                modifier = Modifier.clickable(onClick = onBadgeClick),
            ) {
                Text(
                    text = modeBadgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isIndoor) AppColors.CyanAccent else AppColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun PkEmblem(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White)
                .border(1.dp, AppColors.BorderStrong, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(modifier = Modifier.size(width = 20.dp, height = 8.dp)) {
                val ink = Color(0xFF0A111D)
                val merlonW = size.width / 5f
                drawRect(ink, Offset(0f, 0f), Size(merlonW, size.height * 0.55f))
                drawRect(ink, Offset(merlonW * 2f, 0f), Size(merlonW, size.height * 0.55f))
                drawRect(ink, Offset(merlonW * 4f, 0f), Size(merlonW, size.height * 0.55f))
                drawRect(ink, Offset(0f, size.height * 0.48f), Size(size.width, size.height * 0.52f))
            }
            Text(
                text = "PK",
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0A111D),
            )
        }
    }
}

@Composable
fun NavigationModeSwitch(
    isIndoor: Boolean,
    onSelectOutdoor: () -> Unit,
    onSelectIndoor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, AppColors.BorderSubtle),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ModeSegment(
                label = "Zewnątrz (GPS)",
                selected = !isIndoor,
                onClick = onSelectOutdoor,
                modifier = Modifier.weight(1f),
            )
            ModeSegment(
                label = "Wewnątrz (Plan Pożarowy)",
                selected = isIndoor,
                onClick = onSelectIndoor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (selected) AppColors.SurfacePill else Color.Transparent
    val border = if (selected) BorderStroke(1.dp, AppColors.BorderStrong) else null
    Surface(
        modifier =
            modifier
                .clip(RoundedCornerShape(9.dp))
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = bgColor,
        border = border,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 9.dp),
        )
    }
}

@Composable
fun NavigationSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<RoomSearchMatch>,
    onSelectResult: (RoomSearchMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = AppColors.SurfaceCard,
            border =
                BorderStroke(
                    width = 1.dp,
                    color = if (query.isNotBlank()) AppColors.CyanBorder else AppColors.BorderSubtle,
                ),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Canvas(modifier = Modifier.size(16.dp)) {
                    val tint = AppColors.TextSecondary
                    val radius = size.minDimension * 0.34f
                    val center = Offset(size.width * 0.42f, size.height * 0.42f)
                    drawCircle(tint, radius, center, style = Stroke(1.8.dp.toPx()))
                    drawLine(
                        color = tint,
                        start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
                        end = Offset(size.width * 0.92f, size.height * 0.92f),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Szukaj sali, laboratorium, dziekanatu...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextPrimary),
                        cursorBrush = SolidColor(AppColors.CyanAccent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (query.isNotEmpty()) {
                    Text(
                        text = "✕",
                        style = MaterialTheme.typography.labelLarge,
                        color = AppColors.TextSecondary,
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .clickable { onQueryChange("") }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (query.isNotBlank()) {
            SearchResultsDropdown(
                results = results,
                onSelectResult = onSelectResult,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun SearchResultsDropdown(
    results: List<RoomSearchMatch>,
    onSelectResult: (RoomSearchMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.SurfaceElevated,
        border = BorderStroke(1.dp, AppColors.BorderStrong),
        shadowElevation = 8.dp,
    ) {
        if (results.isEmpty()) {
            Text(
                text = "Brak pasujących sal w rejestrze kampusu",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                results.forEachIndexed { idx, match ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelectResult(match) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = match.room.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = AppColors.TextPrimary,
                            )
                            Text(
                                text =
                                    "${match.building.name} • ${match.floor.label} • " +
                                        BuildingFloorRegistry.roomTypePolish(match.room.type),
                                style = MaterialTheme.typography.labelSmall,
                                color = AppColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Prowadź →",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppColors.CyanAccent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (idx < results.lastIndex) {
                        HorizontalDivider(color = AppColors.BorderSubtle)
                    }
                }
            }
        }
    }
}

@Composable
fun VerticalFloorRail(
    floors: List<FloorInfo>,
    selectedIndex: Int,
    onSelectFloor: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val indexedFloorsDesc = floors.indices.reversed().toList()
    Surface(
        modifier = modifier.width(104.dp),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.SurfaceCard.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, AppColors.BorderStrong),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .heightIn(max = 176.dp)
                    .verticalScroll(rememberScrollState()),
        ) {
            indexedFloorsDesc.forEachIndexed { pos, floorIndex ->
                val floor = floors[floorIndex]
                val isSelected = floorIndex == selectedIndex
                val shortLabel =
                    when (floor.number) {
                        0 -> "Parter"
                        else -> "P${floor.number}"
                    }
                val displayText = if (isSelected) "$shortLabel (Aktywne)" else shortLabel

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) AppColors.SurfacePill else Color.Transparent)
                            .clickable { onSelectFloor(floorIndex) }
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) AppColors.TextPrimary else AppColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (pos < indexedFloorsDesc.lastIndex) {
                    HorizontalDivider(color = AppColors.BorderSubtle)
                }
            }
        }
    }
}

@Composable
fun MiniMapSwitchCard(
    isIndoor: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .width(104.dp)
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.SurfaceCard.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, AppColors.BorderStrong),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MiniMapPreviewGraphic(
                isIndoor = isIndoor,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(8.dp)),
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = if (isIndoor) "Przełącz na GPS /\nOpenStreetMap" else "Przełącz na\nPlan Wewnętrzny",
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.TextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 12.sp,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun MiniMapPreviewGraphic(
    isIndoor: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (isIndoor) {
            drawRect(
                brush =
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFE9E5D8), Color(0xFFD5E6C8)),
                    ),
            )
            // Stylized campus blocks & walkways
            drawRoundRect(
                color = Color(0xFFC2DCAE),
                topLeft = Offset(size.width * 0.08f, size.height * 0.12f),
                size = Size(size.width * 0.35f, size.height * 0.4f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            drawRoundRect(
                color = Color(0xFFD2C7B8),
                topLeft = Offset(size.width * 0.56f, size.height * 0.18f),
                size = Size(size.width * 0.32f, size.height * 0.36f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            drawLine(
                color = Color.White,
                start = Offset(0f, size.height * 0.65f),
                end = Offset(size.width, size.height * 0.32f),
                strokeWidth = 5f,
            )
            drawLine(
                color = Color(0xFFF6C684),
                start = Offset(size.width * 0.25f, 0f),
                end = Offset(size.width * 0.62f, size.height),
                strokeWidth = 4f,
            )
            // Location pin
            val pinCenter = Offset(size.width * 0.52f, size.height * 0.44f)
            drawCircle(Color(0xFF1D4ED8), radius = 8.5f, center = pinCenter)
            drawCircle(Color.White, radius = 3.2f, center = pinCenter)
            val tail =
                Path().apply {
                    moveTo(pinCenter.x - 6f, pinCenter.y + 4f)
                    lineTo(pinCenter.x + 6f, pinCenter.y + 4f)
                    lineTo(pinCenter.x, pinCenter.y + 15f)
                    close()
                }
            drawPath(tail, Color(0xFF1D4ED8))
        } else {
            drawRect(AppColors.FloorCanvasBg)
            val wall = AppColors.BorderStrong
            drawRect(
                color = wall,
                topLeft = Offset(size.width * 0.12f, size.height * 0.15f),
                size = Size(size.width * 0.76f, size.height * 0.7f),
                style = Stroke(width = 2.5f),
            )
            drawLine(wall, Offset(size.width * 0.48f, size.height * 0.15f), Offset(size.width * 0.48f, size.height * 0.85f), 2f)
            drawLine(wall, Offset(size.width * 0.12f, size.height * 0.52f), Offset(size.width * 0.88f, size.height * 0.52f), 2f)
            drawCircle(AppColors.CyanAccent, radius = 5f, center = Offset(size.width * 0.3f, size.height * 0.34f))
            drawCircle(AppColors.AmberRoute, radius = 4f, center = Offset(size.width * 0.7f, size.height * 0.68f))
        }
    }
}
