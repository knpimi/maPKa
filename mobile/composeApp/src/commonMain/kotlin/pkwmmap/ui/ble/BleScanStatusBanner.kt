package pkwmmap.ui.ble

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pkwmmap.platform.ble.BleScanStatus
import pkwmmap.ui.map.BleSourceMode
import pkwmmap.ui.theme.AppColors
import kotlin.math.roundToInt

@Composable
fun BleScanStatusBanner(
    sourceMode: BleSourceMode,
    scanStatus: BleScanStatus,
    statusDetail: String,
    detectedCount: Int,
    matchedCount: Int,
    userPosition: Pair<Float, Float>?,
    onSelectSourceMode: (BleSourceMode) -> Unit,
    onRequestBlePermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMock = sourceMode == BleSourceMode.MOCK
    val needsAction =
        !isMock &&
            (
                scanStatus == BleScanStatus.MISSING_PERMISSIONS ||
                    scanStatus == BleScanStatus.BLUETOOTH_OFF ||
                    scanStatus == BleScanStatus.IDLE
            )

    val dotColor =
        when {
            isMock -> AppColors.Warn
            scanStatus == BleScanStatus.MISSING_PERMISSIONS ||
                scanStatus == BleScanStatus.BLUETOOTH_OFF ||
                scanStatus == BleScanStatus.NO_HARDWARE ||
                scanStatus == BleScanStatus.ERROR -> AppColors.Error
            detectedCount > 0 -> AppColors.Ok
            scanStatus == BleScanStatus.SCANNING -> AppColors.CyanAccent
            else -> AppColors.Idle
        }

    val title =
        when {
            isMock -> "MOCK BLE (6.7 Hz) • $detectedCount iNode"
            scanStatus == BleScanStatus.MISSING_PERMISSIONS -> "Brak uprawnień BLE — dotknij, aby włączyć"
            scanStatus == BleScanStatus.BLUETOOTH_OFF -> "Bluetooth wyłączony — włącz BT"
            scanStatus == BleScanStatus.NO_HARDWARE -> "Brak modułu BLE w urządzeniu"
            scanStatus == BleScanStatus.ERROR -> "Błąd skanera BLE"
            detectedCount > 0 -> "BLE LIVE • wykryto $detectedCount (dopas. $matchedCount)"
            scanStatus == BleScanStatus.SCANNING -> "Skanowanie BLE (szukam iNode)..."
            else -> "Skaner BLE gotowy — dotknij"
        }

    val coordSubtitle =
        userPosition?.let { (x, y) ->
            "Pozycja (x=${formatTwoDecimals(x)}, y=${formatTwoDecimals(y)})"
        } ?: statusDetail

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, if (needsAction) AppColors.Warn.copy(alpha = 0.7f) else AppColors.BorderSubtle),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
            )

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(enabled = needsAction, onClick = onRequestBlePermissions),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = coordSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            BleModeMiniToggle(
                sourceMode = sourceMode,
                onSelect = onSelectSourceMode,
            )
        }
    }
}

@Composable
private fun BleModeMiniToggle(
    sourceMode: BleSourceMode,
    onSelect: (BleSourceMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = AppColors.CanvasBg,
        border = BorderStroke(1.dp, AppColors.BorderStrong),
    ) {
        Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MiniToggleChip(
                label = "Real BLE",
                selected = sourceMode == BleSourceMode.REAL_BLE,
                selectedColor = AppColors.CyanTintBg,
                selectedTextColor = AppColors.CyanAccent,
                onClick = { onSelect(BleSourceMode.REAL_BLE) },
            )
            MiniToggleChip(
                label = "Mock",
                selected = sourceMode == BleSourceMode.MOCK,
                selectedColor = AppColors.SurfacePill,
                selectedTextColor = AppColors.Warn,
                onClick = { onSelect(BleSourceMode.MOCK) },
            )
        }
    }
}

@Composable
private fun MiniToggleChip(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    selectedTextColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) selectedColor else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) selectedTextColor else AppColors.TextMuted,
        )
    }
}

private fun formatTwoDecimals(value: Float): String {
    val hundredths = (value.coerceIn(0f, 1f) * 100f).roundToInt()
    val whole = hundredths / 100
    val frac = (hundredths % 100).toString().padStart(2, '0')
    return "$whole.$frac"
}
