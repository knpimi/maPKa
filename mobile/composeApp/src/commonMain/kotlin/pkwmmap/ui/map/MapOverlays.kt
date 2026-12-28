package pkwmmap.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pkwmmap.ui.theme.AppColors

enum class Tone { Ok, Warn, Error, Idle }

/** One entry of the sensor status row (GPS now; BLE beacons etc. plug in by adding another entry). */
data class SensorChipState(
    val label: String,
    val tone: Tone,
    val onClick: (() -> Unit)? = null
)

private fun Tone.color(): Color =
    when (this) {
        Tone.Ok -> AppColors.Ok
        Tone.Warn -> AppColors.Warn
        Tone.Error -> AppColors.Error
        Tone.Idle -> AppColors.Idle
    }

@Composable
fun SearchBarPlaceholder(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = CircleShape,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val tint = MaterialTheme.colorScheme.onSurfaceVariant
            Canvas(Modifier.size(20.dp)) {
                val r = size.minDimension * 0.34f
                val c = Offset(size.width * 0.42f, size.height * 0.42f)
                drawCircle(tint, r, c, style = Stroke(2.dp.toPx()))
                drawLine(
                    tint,
                    Offset(c.x + r * 0.72f, c.y + r * 0.72f),
                    Offset(size.width * 0.92f, size.height * 0.92f),
                    2.dp.toPx(),
                    StrokeCap.Round
                )
            }
            Text(
                "Szukaj sali, budynku, wykładowcy…",
                color = tint,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SensorStatusRow(
    sensors: List<SensorChipState>,
    modifier: Modifier = Modifier
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        sensors.forEach { SensorChip(it) }
    }
}

@Composable
private fun SensorChip(state: SensorChipState) {
    Surface(
        shape = CircleShape,
        shadowElevation = 3.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = if (state.onClick != null) Modifier.clickable(onClick = state.onClick) else Modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(Modifier.size(9.dp).background(state.tone.color(), CircleShape))
            Text(state.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun MapControls(
    following: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onLocate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(14.dp), shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
            Column {
                ControlButton(onZoomIn) { tint -> drawPlusMinus(tint, plus = true) }
                HorizontalDivider(Modifier.width(44.dp), color = MaterialTheme.colorScheme.outlineVariant)
                ControlButton(onZoomOut) { tint -> drawPlusMinus(tint, plus = false) }
            }
        }
        Surface(
            shape = CircleShape,
            shadowElevation = 6.dp,
            color = if (following) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
        ) {
            val tint = if (following) Color.White else MaterialTheme.colorScheme.primary
            ControlButton(onLocate, 52.dp) { drawLocate(tint) }
        }
    }
}

@Composable
private fun ControlButton(
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit
) {
    val tint = MaterialTheme.colorScheme.onSurface
    Box(Modifier.size(size).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) { draw(tint) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlusMinus(
    tint: Color,
    plus: Boolean
) {
    val w = 2.dp.toPx()
    val m = size.width * 0.1f
    drawLine(tint, Offset(m, size.height / 2), Offset(size.width - m, size.height / 2), w, StrokeCap.Round)
    if (plus) drawLine(tint, Offset(size.width / 2, m), Offset(size.width / 2, size.height - m), w, StrokeCap.Round)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLocate(tint: Color) {
    val c = Offset(size.width / 2, size.height / 2)
    val r = size.minDimension * 0.30f
    val w = 2.dp.toPx()
    drawCircle(tint, r, c, style = Stroke(w))
    drawCircle(tint, r * 0.45f, c)
    val gap = r * 1.25f
    val end = size.minDimension / 2
    drawLine(tint, Offset(c.x, c.y - gap), Offset(c.x, c.y - end), w, StrokeCap.Round)
    drawLine(tint, Offset(c.x, c.y + gap), Offset(c.x, c.y + end), w, StrokeCap.Round)
    drawLine(tint, Offset(c.x - gap, c.y), Offset(c.x - end, c.y), w, StrokeCap.Round)
    drawLine(tint, Offset(c.x + gap, c.y), Offset(c.x + end, c.y), w, StrokeCap.Round)
}

/** Bottom card shown after tapping a building. Room list, floors and routing will plug in here. */
@Composable
fun BuildingInfoCard(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(Modifier.padding(start = 20.dp, top = 16.dp, bottom = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.size(44.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                val tint = MaterialTheme.colorScheme.onSurfaceVariant
                Canvas(Modifier.size(14.dp)) {
                    val w = 2.dp.toPx()
                    drawLine(tint, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
                    drawLine(tint, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
fun Attribution(modifier: Modifier = Modifier) {
    Text(
        "© współtwórcy OpenStreetMap",
        fontSize = 10.sp,
        fontFamily = pkwmmap.ui.theme.appFontFamily(),
        color = Color(0xFF444444),
        modifier = modifier
    )
}
