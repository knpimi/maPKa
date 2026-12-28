@file:Suppress("MatchingDeclarationName")

package pkwmmap.ui.ble

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pkwmmap.data.api.BackendSyncResult
import pkwmmap.data.api.PkwmBackendApi
import pkwmmap.domain.model.BeaconNode
import pkwmmap.domain.model.DetectedBeacon
import pkwmmap.domain.model.EddystoneFrame
import pkwmmap.platform.ble.BleScanStatus
import pkwmmap.ui.theme.AppColors
import kotlin.math.roundToInt

data class BeaconTelemetryUi(
    val displayName: String,
    val macAddress: String,
    val primaryIdLabel: String,
    val primaryIdValue: String,
    val secondaryLine: String,
    val rssiDbm: Int?,
    val qualityLabel: String,
    val accuracyMeters: Double?,
    val batteryLabel: String,
    val connected: Boolean,
    val matchedBackendCount: Int,
    val totalDetectedCount: Int,
    val statusBadgeText: String,
    val statusColor: Color,
)

@Suppress("CyclomaticComplexMethod")
fun buildRealBeaconTelemetry(
    detectedBeacons: List<DetectedBeacon>,
    backendNodes: List<BeaconNode>,
    scanStatus: BleScanStatus,
    scanStatusDetail: String,
): BeaconTelemetryUi {
    val backendByMac = backendNodes.mapNotNull { n -> n.macAddress?.lowercase()?.let { it to n } }.toMap()
    val backendById = backendNodes.associateBy { it.beaconId.lowercase() }

    val matchedCount =
        detectedBeacons.count { b ->
            backendByMac.containsKey(b.macAddress.lowercase()) || backendById.containsKey(b.beaconId.lowercase())
        }
    val strongest = detectedBeacons.firstOrNull()
    val matchedNode =
        strongest?.let { b ->
            backendByMac[b.macAddress.lowercase()] ?: backendById[b.beaconId.lowercase()]
        }

    val (badgeText, badgeColor) =
        when {
            scanStatus == BleScanStatus.MISSING_PERMISSIONS -> "• BRAK ZGODY BLE" to AppColors.Error
            scanStatus == BleScanStatus.BLUETOOTH_OFF -> "• BLUETOOTH WYŁ." to AppColors.Error
            scanStatus == BleScanStatus.NO_HARDWARE -> "• BRAK BLE" to AppColors.Error
            scanStatus == BleScanStatus.ERROR -> "• BŁĄD BLE" to AppColors.Error
            strongest != null -> "• POŁĄCZONO (${detectedBeacons.size})" to AppColors.Ok
            scanStatus == BleScanStatus.SCANNING -> "• SKANOWANIE BLE" to AppColors.Warn
            else -> "• BEZCZYNNOŚĆ" to AppColors.Idle
        }

    if (strongest == null) {
        return BeaconTelemetryUi(
            displayName = scanStatusDetail.ifBlank { "Brak wykrytych nadajników iNode / BLE" },
            macAddress = "—",
            primaryIdLabel = "Status",
            primaryIdValue = "Dotknij „Skanuj BLE”, aby uruchomić lub nadać uprawnienia",
            secondaryLine = "Dopasowane z backendu: 0 / ${backendNodes.size}",
            rssiDbm = null,
            qualityLabel = "—",
            accuracyMeters = null,
            batteryLabel = "—",
            connected = false,
            matchedBackendCount = 0,
            totalDetectedCount = 0,
            statusBadgeText = badgeText,
            statusColor = badgeColor,
        )
    }

    val rssi = strongest.rssi
    val quality =
        when {
            rssi >= -68 -> "Dobra"
            rssi >= -80 -> "Średnia"
            else -> "Słaba"
        }
    val (idLabel, idValue, secondary) =
        when (val frame = strongest.frame) {
            is EddystoneFrame.IBeaconFrame ->
                Triple(
                    "UUID",
                    frame.uuid,
                    "Major: ${frame.major}   Minor: ${frame.minor}   (iBeacon)",
                )
            is EddystoneFrame.UidFrame ->
                Triple(
                    "Namespace",
                    frame.namespaceId,
                    "Instance: ${frame.instanceId}   (Eddystone UID)",
                )
            is EddystoneFrame.UrlFrame ->
                Triple(
                    "URL",
                    frame.url,
                    "Typ ramki: Eddystone URL",
                )
            is EddystoneFrame.InodeFrame ->
                Triple(
                    "Ramka iNode",
                    frame.manufacturerHex.ifBlank { strongest.beaconId },
                    "Nazwa BLE: ${frame.deviceName}   (iNode)",
                )
            is EddystoneFrame.TlmFrame ->
                Triple(
                    "Telemetria",
                    "${frame.batteryMv} mV / ${formatOneDecimal(frame.temperatureCelsius.toDouble())} °C",
                    "PDU: ${frame.pduCount}",
                )
            is EddystoneFrame.UnknownFrame ->
                Triple(
                    "ID",
                    strongest.beaconId,
                    "Ramka: ${frame.frameTypeLabel}",
                )
        }

    val batteryLabel =
        strongest.telemetry?.let { tlm ->
            val volts = tlm.batteryMv / 1000.0
            "${formatOneDecimal(volts)} V"
        } ?: "—"

    val displayName = matchedNode?.let { "${it.label} (${strongest.label})" } ?: strongest.label

    return BeaconTelemetryUi(
        displayName = displayName,
        macAddress = strongest.macAddress,
        primaryIdLabel = idLabel,
        primaryIdValue = idValue,
        secondaryLine = secondary,
        rssiDbm = rssi,
        qualityLabel = quality,
        accuracyMeters = strongest.estimatedDistanceMeters.coerceIn(0.2, 40.0),
        batteryLabel = batteryLabel,
        connected = true,
        matchedBackendCount = matchedCount,
        totalDetectedCount = detectedBeacons.size,
        statusBadgeText = badgeText,
        statusColor = badgeColor,
    )
}

@Suppress("LongParameterList")
@Composable
fun BeaconBackendBottomSheet(
    telemetry: BeaconTelemetryUi,
    detectedBeacons: List<DetectedBeacon>,
    backendNodes: List<BeaconNode>,
    backendBaseUrl: String,
    backendSync: BackendSyncResult?,
    isSyncingBackend: Boolean,
    includeAllBle: Boolean,
    buildingName: String,
    targetRoomName: String?,
    routeActive: Boolean,
    routeInstruction: String?,
    expanded: Boolean,
    showBeaconList: Boolean,
    handoffText: String,
    onToggleExpand: () -> Unit,
    onScanBleClick: () -> Unit,
    onToggleIncludeAllBle: (Boolean) -> Unit,
    onRouteClick: () -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onRefreshBackend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showIssueDialog by remember { mutableStateOf(false) }
    var showBackendDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = AppColors.SheetBg,
        border = BorderStroke(1.dp, AppColors.BorderStrong.copy(alpha = 0.7f)),
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            SheetDragHandle(onClick = onToggleExpand)

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DANE Z BACKENDU • BEACON",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.TextMuted,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = "Lokalizacja z Backend",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppColors.TextPrimary,
                    )
                }

                StatusPill(
                    text = telemetry.statusBadgeText,
                    accent = telemetry.statusColor,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            BackendStatusRow(
                baseUrl = backendBaseUrl,
                sync = backendSync,
                isSyncing = isSyncingBackend,
                matchedCount = telemetry.matchedBackendCount,
                onConfigureClick = { showBackendDialog = true },
                onRefreshClick = onRefreshBackend,
            )

            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = AppColors.BorderSubtle)
                Spacer(modifier = Modifier.height(8.dp))

                BeaconMetadataSection(telemetry = telemetry)

                Spacer(modifier = Modifier.height(8.dp))

                BeaconMetricsRow(telemetry = telemetry)

                Spacer(modifier = Modifier.height(8.dp))

                HandoffBanner(text = routeInstruction?.takeIf { it.isNotBlank() } ?: handoffText)

                if (showBeaconList) {
                    Spacer(modifier = Modifier.height(8.dp))
                    DetectedBeaconsMiniList(
                        detectedBeacons = detectedBeacons,
                        backendNodes = backendNodes,
                        includeAllBle = includeAllBle,
                        onToggleIncludeAllBle = onToggleIncludeAllBle,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                BottomActionsRow(
                    targetRoomName = targetRoomName,
                    routeActive = routeActive,
                    onScanBleClick = onScanBleClick,
                    onRouteClick = onRouteClick,
                    onReportIssueClick = { showIssueDialog = true },
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                val rssiSummary = telemetry.rssiDbm?.let { "RSSI $it dBm" } ?: "Brak sygnału"
                HandoffBanner(text = "$handoffText  •  $rssiSummary")
            }
        }
    }

    if (showIssueDialog) {
        ReportIssueDialog(
            buildingName = buildingName,
            beaconName = telemetry.displayName,
            onDismiss = { showIssueDialog = false },
        )
    }

    if (showBackendDialog) {
        BackendConfigDialog(
            currentUrl = backendBaseUrl,
            lastStatus = backendSync?.statusMessage,
            onDismiss = { showBackendDialog = false },
            onSave = { newUrl ->
                showBackendDialog = false
                onSaveBackendUrl(newUrl)
            },
        )
    }
}

@Composable
private fun BackendStatusRow(
    baseUrl: String,
    sync: BackendSyncResult?,
    isSyncing: Boolean,
    matchedCount: Int,
    onConfigureClick: () -> Unit,
    onRefreshClick: () -> Unit,
) {
    val dotColor =
        when {
            isSyncing -> AppColors.Warn
            sync == null -> AppColors.Idle
            sync.reachable && sync.healthOk -> AppColors.Ok
            sync.reachable -> AppColors.Warn
            else -> AppColors.Error
        }
    val summary =
        when {
            isSyncing -> "Łączenie z $baseUrl..."
            sync == null -> "Backend: $baseUrl"
            sync.reachable -> "${sync.statusMessage} • dopas. $matchedCount"
            else -> sync.statusMessage
        }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, AppColors.BorderSubtle),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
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
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onConfigureClick),
            )
            Text(
                text = "Odśwież",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.CyanAccent,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onRefreshClick)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
            )
            Text(
                text = "URL",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppColors.SurfaceElevated)
                        .clickable(onClick = onConfigureClick)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun SheetDragHandle(onClick: () -> Unit) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(AppColors.BorderStrong),
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    accent: Color,
) {
    val bg =
        when (accent) {
            AppColors.Ok -> AppColors.GreenConnectedBg
            AppColors.Error -> AppColors.DangerBg
            else -> AppColors.SurfaceElevated
        }
    val border =
        when (accent) {
            AppColors.Ok -> AppColors.GreenConnectedBorder
            AppColors.Error -> AppColors.DangerBorder
            else -> AppColors.BorderStrong
        }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun BeaconMetadataSection(telemetry: BeaconTelemetryUi) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = "NADAJNIK BEACON (BLE)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = AppColors.TextPrimary,
        )
        MetadataLine(label = "Nazwa", value = telemetry.displayName)
        MetadataLine(label = "Adres MAC", value = telemetry.macAddress)
        MetadataLine(label = telemetry.primaryIdLabel, value = telemetry.primaryIdValue)
        Text(
            text = telemetry.secondaryLine,
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetadataLine(
    label: String,
    value: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BeaconMetricsRow(telemetry: BeaconTelemetryUi) {
    val rssiText = telemetry.rssiDbm?.let { "RSSI: $it dBm (${telemetry.qualityLabel})" } ?: "RSSI: —"
    val accText = telemetry.accuracyMeters?.let { "Dokł.: ~${formatOneDecimal(it)} m" } ?: "Dokł.: —"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MetricBadge(text = rssiText, modifier = Modifier.weight(1.35f))
        MetricBadge(text = accText, modifier = Modifier.weight(1f))
        MetricBadge(text = "Bateria: ${telemetry.batteryLabel}", modifier = Modifier.weight(0.9f))
    }
}

@Composable
private fun MetricBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, AppColors.BorderSubtle),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun HandoffBanner(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, AppColors.BorderSubtle),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(AppColors.TextSecondary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "i",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.CanvasBg,
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = AppColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetectedBeaconsMiniList(
    detectedBeacons: List<DetectedBeacon>,
    backendNodes: List<BeaconNode>,
    includeAllBle: Boolean,
    onToggleIncludeAllBle: (Boolean) -> Unit,
) {
    val backendMacs = remember(backendNodes) { backendNodes.mapNotNull { it.macAddress?.lowercase() }.toSet() }
    val backendIds = remember(backendNodes) { backendNodes.map { it.beaconId.lowercase() }.toSet() }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, AppColors.CyanBorder.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Realny skaner BLE (${detectedBeacons.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.CyanAccent,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (includeAllBle) AppColors.CyanTintBg else AppColors.SurfaceElevated,
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color = if (includeAllBle) AppColors.CyanBorder else AppColors.BorderStrong,
                        ),
                    modifier = Modifier.clickable { onToggleIncludeAllBle(!includeAllBle) },
                ) {
                    Text(
                        text = if (includeAllBle) "Filtr: Wszystkie BLE" else "Filtr: iNode/iBeacon",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (includeAllBle) AppColors.CyanAccent else AppColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            if (detectedBeacons.isEmpty()) {
                Text(
                    text = "Brak wykrytych urządzeń. Włącz Bluetooth, przyznaj uprawnienia albo przełącz na „Wszystkie BLE”.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextMuted,
                )
            } else {
                detectedBeacons.forEach { beacon ->
                    val inBackend =
                        backendMacs.contains(beacon.macAddress.lowercase()) ||
                            backendIds.contains(beacon.beaconId.lowercase())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text =
                                    "${beacon.label} [${beacon.frame.frameTypeLabel}]" +
                                        if (inBackend) " ✓" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (inBackend) AppColors.Ok else AppColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = beacon.macAddress,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppColors.TextMuted,
                            )
                        }
                        Text(
                            text = "${beacon.rssi} dBm • ~${formatOneDecimal(beacon.estimatedDistanceMeters)} m",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomActionsRow(
    targetRoomName: String?,
    routeActive: Boolean,
    onScanBleClick: () -> Unit,
    onRouteClick: () -> Unit,
    onReportIssueClick: () -> Unit,
) {
    val routeLabel =
        when {
            targetRoomName == null -> "Wybierz salę"
            routeActive -> "Ukryj trasę ($targetRoomName)"
            else -> "Wyznacz Trasę do $targetRoomName"
        }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ActionOutlineButton(
            label = "Skanuj BLE",
            bg = AppColors.SurfaceCard,
            border = AppColors.CyanBorder,
            textColor = AppColors.CyanAccent,
            onClick = onScanBleClick,
            modifier = Modifier.weight(0.95f),
        )
        ActionOutlineButton(
            label = routeLabel,
            bg = if (routeActive) AppColors.BlueSoftBg else AppColors.SurfaceElevated,
            border = if (routeActive) AppColors.CyanAccent else AppColors.BorderStrong,
            textColor = AppColors.TextPrimary,
            onClick = onRouteClick,
            modifier = Modifier.weight(1.45f),
        )
        ActionOutlineButton(
            label = "Zgłoś Awarię",
            bg = AppColors.DangerBg,
            border = AppColors.DangerBorder,
            textColor = AppColors.DangerText,
            onClick = onReportIssueClick,
            modifier = Modifier.weight(0.95f),
        )
    }
}

@Composable
private fun ActionOutlineButton(
    label: String,
    bg: Color,
    border: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun BackendConfigDialog(
    currentUrl: String,
    lastStatus: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draftUrl by remember(currentUrl) { mutableStateOf(currentUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = {
            Text(
                text = "Połączenie z backendem PKWMmap",
                style = MaterialTheme.typography.titleMedium,
                color = AppColors.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text =
                        "Podaj adres serwera Go (np. http://192.168.1.50:8080 w Wi-Fi " +
                            "lub http://127.0.0.1:8080 z `adb reverse tcp:8080 tcp:8080`).",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary,
                )
                OutlinedTextField(
                    value = draftUrl,
                    onValueChange = { draftUrl = it },
                    singleLine = true,
                    label = { Text("Base URL") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PresetUrlChip(
                        label = "USB 127.0.0.1",
                        onClick = { draftUrl = PkwmBackendApi.DEFAULT_BASE_URL },
                    )
                    PresetUrlChip(
                        label = "Emulator 10.0.2.2",
                        onClick = { draftUrl = "http://10.0.2.2:8080" },
                    )
                }
                if (!lastStatus.isNullOrBlank()) {
                    Text(
                        text = "Ostatni status: $lastStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.TextMuted,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(PkwmBackendApi.normalizeBaseUrl(draftUrl)) }) {
                Text(text = "Zapisz i połącz", color = AppColors.CyanAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Anuluj", color = AppColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun PresetUrlChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = AppColors.SurfaceCard,
        border = BorderStroke(1.dp, AppColors.BorderStrong),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = AppColors.CyanAccent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ReportIssueDialog(
    buildingName: String,
    beaconName: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = {
            Text(
                text = "Zgłoszenie usterki",
                style = MaterialTheme.typography.titleMedium,
                color = AppColors.TextPrimary,
            )
        },
        text = {
            Text(
                text =
                    "Aplikacja mobilna działa jako cienki klient read-only (GET). " +
                        "Zgłoszenia awarii nadajników ($beaconName, $buildingName) " +
                        "obsługuje administrator systemu PKWMmap.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.TextSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Zamknij", color = AppColors.CyanAccent)
            }
        },
    )
}

private fun formatOneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}
