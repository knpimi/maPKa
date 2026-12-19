package pkwmmap.ui.ble

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pkwmmap.platform.ble.BleReading
import pkwmmap.ui.theme.AppColors
import kotlin.math.roundToInt

/**
 * Collapsible panel under the map listing the iNode beacons in range, strongest first.
 * Collapsed it is a single summary row; tap the header to expand the list.
 */
@Composable
fun BleSensorsPanel(
    readings: List<BleReading>,
    simulated: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
        Column {
            Header(readings, simulated, expanded, onToggle)
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (readings.isEmpty()) {
                    Text(
                        "Nie wykryto żadnych nadajników iNode",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    Column(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                        readings.forEachIndexed { i, r ->
                            BeaconRow(r, strongest = i == 0)
                            if (i <
                                readings.lastIndex
                            ) {
                                HorizontalDivider(
                                    Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    readings: List<BleReading>,
    simulated: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(9.dp).background(
                if (readings.isEmpty()) {
                    AppColors.Idle
                } else if (simulated) {
                    AppColors.Warn
                } else {
                    AppColors.Ok
                },
                CircleShape
            )
        )
        Column(Modifier.weight(1f)) {
            Text(
                "Czujniki BLE (${readings.size})" + if (simulated) " · symulacja" else "",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            val best = readings.firstOrNull()
            Text(
                if (best == null) "Skanowanie…" else "Najsilniejszy: ${best.id}, ${best.rssi} dBm",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        Canvas(Modifier.size(14.dp)) {
            val p =
                Path().apply {
                    if (expanded) {
                        moveTo(0f, size.height * 0.35f)
                        lineTo(size.width / 2, size.height * 0.75f)
                        lineTo(
                            size.width,
                            size.height * 0.35f
                        )
                    } else {
                        moveTo(0f, size.height * 0.75f)
                        lineTo(size.width / 2, size.height * 0.35f)
                        lineTo(size.width, size.height * 0.75f)
                    }
                }
            drawPath(
                p,
                tint,
                style =
                    androidx.compose.ui.graphics.drawscope.Stroke(
                        2.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
            )
        }
    }
}

@Composable
private fun BeaconRow(
    r: BleReading,
    strongest: Boolean
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SignalBars(r.rssi)
        Text(r.id, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "${r.rssi} dBm",
            Modifier.width(72.dp),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            color = if (strongest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "~" + formatMeters(r.approxDistanceMeters),
            Modifier.width(64.dp),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatMeters(m: Double): String {
    val tenths = (m * 10).roundToInt()
    return "${tenths / 10},${tenths % 10} m"
}

/** 4-bar signal indicator: -55 dBm and above = full, -90 and below = one bar. */
@Composable
private fun SignalBars(rssi: Int) {
    val level =
        when {
            rssi >= -60 -> 4
            rssi >= -70 -> 3
            rssi >= -80 -> 2
            else -> 1
        }
    val on =
        if (level >= 3) {
            AppColors.Ok
        } else if (level == 2) {
            AppColors.Warn
        } else {
            AppColors.Error
        }
    val off = Color(0xFFDADCE0)
    Canvas(Modifier.size(width = 22.dp, height = 16.dp)) {
        val bw = size.width / 4.6f
        for (i in 0 until 4) {
            val h = size.height * (0.35f + 0.65f * i / 3f)
            drawRoundRect(
                color = if (i < level) on else off,
                topLeft = Offset(i * (bw * 1.2f), size.height - h),
                size = Size(bw, h),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
        }
    }
}
