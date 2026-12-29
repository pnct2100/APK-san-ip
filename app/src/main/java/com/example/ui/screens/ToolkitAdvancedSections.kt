package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Rj45Pin
import com.example.data.Rj45PinoutReference
import com.example.data.SpeedTestPhase
import com.example.data.SpeedTestState
import com.example.data.SubnetCalculator
import com.example.data.TracerouteHop
import com.example.data.WolResult
import com.example.ui.components.FastNetSpeedGauge
import com.example.ui.components.MonospaceMetricTile
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SpeedAndTracerouteTab(
    speedTestState: SpeedTestState,
    tracerouteTarget: String,
    tracerouteHops: List<TracerouteHop>,
    isTracingRoute: Boolean,
    wolMacInput: String,
    wolBroadcastInput: String,
    wolResult: WolResult?,
    onToggleSpeedTest: () -> Unit,
    onTracerouteTargetChange: (String) -> Unit,
    onToggleTraceroute: () -> Unit,
    onWolMacChange: (String) -> Unit,
    onWolBroadcastChange: (String) -> Unit,
    onSendWol: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Speed Test Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Đo tốc độ Internet (Speed Test)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = when (speedTestState.phase) {
                                    SpeedTestPhase.DOWNLOAD -> "Đang đo tốc độ Tải xuống (Download)..."
                                    SpeedTestPhase.UPLOAD -> "Đang đo tốc độ Tải lên (Upload)..."
                                    else -> "Đo tốc độ Tải xuống, Tải lên & đánh giá xem camera từ xa"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val shownSpeed = when (speedTestState.phase) {
                        SpeedTestPhase.UPLOAD -> speedTestState.uploadMbps ?: speedTestState.currentMbps
                        else -> speedTestState.finalMbps ?: speedTestState.currentMbps
                    }
                    FastNetSpeedGauge(
                        speedMbps = shownSpeed,
                        isRunning = speedTestState.isRunning,
                        latencyMs = speedTestState.latencyMs
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonospaceMetricTile(
                            label = "Đỉnh tải xuống",
                            value = if (speedTestState.peakMbps > 0.0) {
                                "${String.format(Locale.US, "%.1f", speedTestState.peakMbps)}"
                            } else "--",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Tải lên (Mbps)",
                            value = speedTestState.uploadMbps?.let {
                                String.format(Locale.US, "%.1f", it)
                            } ?: "--",
                            accent = AmberWarn,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("speed_test_upload_tile")
                        )
                        MonospaceMetricTile(
                            label = "Ping TTFB",
                            value = speedTestState.latencyMs?.let { "${it}ms" } ?: "--",
                            accent = EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AnimatedVisibility(visible = speedTestState.isRunning && speedTestState.progress > 0f) {
                        LinearProgressIndicator(
                            progress = { speedTestState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    Text(
                        text = speedTestState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (speedTestState.isError) CoralError else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    speedTestState.cctvAdvice?.let { advice ->
                        Surface(
                            color = EmeraldOk.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, EmeraldOk.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = advice,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldOk,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onToggleSpeedTest,
                        colors = if (speedTestState.isRunning) {
                            ButtonDefaults.buttonColors(containerColor = CoralError)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("run_speed_test_button")
                    ) {
                        Icon(
                            imageVector = if (speedTestState.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (speedTestState.isRunning) "Dừng đo tốc độ" else "Đo tốc độ ngay")
                    }
                }
            }
        }

        // 2. Traceroute Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Route,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Traceroute (Dò tuyến gói tin)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Xác định điểm nghẽn / rớt mạng qua từng hop tới máy chủ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = tracerouteTarget,
                            onValueChange = onTracerouteTargetChange,
                            label = { Text("IP / Tên miền") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("traceroute_target_input")
                        )
                        Button(
                            onClick = onToggleTraceroute,
                            colors = if (isTracingRoute) {
                                ButtonDefaults.buttonColors(containerColor = CoralError)
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("run_traceroute_button")
                        ) {
                            Text(if (isTracingRoute) "Dừng" else "Dò")
                        }
                    }

                    if (tracerouteHops.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            tracerouteHops.forEach { hop ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (hop.reachedTarget) EmeraldOk.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "#${hop.ttl}  ${hop.ip ?: "* * * (Timeout)"}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = when {
                                            hop.reachedTarget -> EmeraldOk
                                            hop.ip == null -> AmberWarn
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = hop.rttMs?.let { "$it ms" } ?: "--",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Wake-on-LAN Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = EmeraldOk,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wake-on-LAN (Bật máy từ xa)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Gửi gói Magic Packet UDP (cổng 9 & 7) đánh thức PC giám sát / NVR",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = wolMacInput,
                        onValueChange = onWolMacChange,
                        label = { Text("Địa chỉ MAC") },
                        placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wol_mac_input")
                    )
                    OutlinedTextField(
                        value = wolBroadcastInput,
                        onValueChange = onWolBroadcastChange,
                        label = { Text("IP Broadcast") },
                        placeholder = { Text("192.168.1.255") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wol_broadcast_input")
                    )

                    Button(
                        onClick = onSendWol,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("send_wol_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Gửi gói Wake-on-LAN")
                    }

                    wolResult?.let { res ->
                        Text(
                            text = res.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.success) EmeraldOk else CoralError
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SubnetAndCableTab(
    defaultIp: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var ipInput by rememberSaveable { mutableStateOf(defaultIp.takeIf { it.count { c -> c == '.' } == 3 } ?: "192.168.1.1") }
    var cidrValue by rememberSaveable { mutableStateOf(24) }
    var useT568B by rememberSaveable { mutableStateOf(true) }

    val calc = remember(ipInput, cidrValue) {
        SubnetCalculator.calculate(ipInput, cidrValue)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Subnet / CIDR Calculator
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tính Subnet / CIDR IPv4",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (calc.error == null) {
                            IconButton(
                                onClick = {
                                    val summary = buildString {
                                        appendLine("${calc.inputIp}/${calc.cidr} (${calc.ipScopeLabel})")
                                        appendLine("Network: ${calc.networkAddress}")
                                        appendLine("Subnet Mask: ${calc.subnetMask}")
                                        appendLine("Broadcast: ${calc.broadcastAddress}")
                                        appendLine("Dải IP dùng được: ${calc.firstUsableIp} - ${calc.lastUsableIp} (${calc.usableHosts} host)")
                                    }
                                    copyToClipboard(context, "Subnet", summary)
                                },
                                modifier = Modifier.testTag("copy_subnet_result_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Sao chép thông số Subnet",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = ipInput,
                        onValueChange = { ipInput = it },
                        label = { Text("Địa chỉ IPv4") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subnet_calc_ip_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(24, 25, 26, 27, 28, 30, 16).forEach { preset ->
                            AssistChip(
                                onClick = { cidrValue = preset },
                                label = { Text("/$preset") },
                                modifier = Modifier.testTag("subnet_preset_$preset")
                            )
                        }
                    }

                    Text(
                        text = "Prefix CIDR: /$cidrValue (${calc.usableHosts} thiết bị khả dụng)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = cidrValue.toFloat(),
                        onValueChange = { cidrValue = it.roundToInt() },
                        valueRange = 8f..32f,
                        steps = 23
                    )

                    if (calc.error != null) {
                        Text(
                            text = calc.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralError
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MonospaceMetricTile(
                                label = "Network ID",
                                value = calc.networkAddress,
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MonospaceMetricTile(
                                label = "Broadcast",
                                value = calc.broadcastAddress,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MonospaceMetricTile(
                                label = "Subnet Mask",
                                value = calc.subnetMask,
                                modifier = Modifier.weight(1f)
                            )
                            MonospaceMetricTile(
                                label = "Wildcard Mask",
                                value = calc.wildcardMask,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MonospaceMetricTile(
                                label = "IP đầu khả dụng",
                                value = calc.firstUsableIp,
                                accent = EmeraldOk,
                                modifier = Modifier.weight(1f)
                            )
                            MonospaceMetricTile(
                                label = "IP cuối khả dụng",
                                value = calc.lastUsableIp,
                                accent = EmeraldOk,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Loại IP: ${calc.ipScopeLabel} • Tổng địa chỉ: ${calc.totalAddresses}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Visual RJ-45 Pinout Reference Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Cable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Chuẩn bấm dây mạng RJ-45", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "T-568B phổ biến nhất tại Việt Nam • Dùng 2 đầu giống nhau (bấm thẳng)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = useT568B,
                            onClick = { useT568B = true },
                            label = { Text("Chuẩn T-568B") },
                            modifier = Modifier.testTag("rj45_chip_b")
                        )
                        FilterChip(
                            selected = !useT568B,
                            onClick = { useT568B = false },
                            label = { Text("Chuẩn T-568A") },
                            modifier = Modifier.testTag("rj45_chip_a")
                        )
                    }

                    val pins = if (useT568B) Rj45PinoutReference.t568B else Rj45PinoutReference.t568A
                    pins.forEach { pin ->
                        Rj45PinRow(pin = pin)
                    }
                }
            }
        }
    }
}

@Composable
private fun Rj45PinRow(pin: Rj45Pin) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = "${pin.pin}",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(20.dp)
        )
        Box(
            modifier = Modifier
                .size(width = 30.dp, height = 14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(pin.primaryHex))
                .border(1.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
        ) {
            pin.stripeHex?.let { stripe ->
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(Color(stripe)))
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(Color(pin.primaryHex)))
                    Box(modifier = Modifier.weight(1f).height(14.dp).background(Color(stripe)))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pin.colorNameVi,
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = "${pin.signal100M} • ${pin.poeNote}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
