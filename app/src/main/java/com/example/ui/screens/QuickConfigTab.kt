package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.OnvifQuickConfigEngine
import com.example.data.QuickConfigState
import com.example.model.ActiveNetworkInfo
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun QuickConfigTab(
    state: QuickConfigState,
    networkInfo: ActiveNetworkInfo,
    discoveredDevices: List<DiscoveredDevice>,
    onUpdateState: ((QuickConfigState) -> QuickConfigState) -> Unit,
    onSelectDevice: (DiscoveredDevice) -> Unit,
    onFetchInfo: () -> Unit,
    onSyncTime: () -> Unit,
    onApplyNetworkConfig: () -> Unit,
    onFillCurrentNetwork: () -> Unit,
    onSuggestFreeIp: () -> Unit,
    onRebootDevice: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var confirmApplyIp by remember { mutableStateOf(false) }
    var confirmReboot by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val tz = remember { TimeZone.getDefault() }
    val offsetMin = tz.getOffset(nowMs) / 60_000
    val tzLabel = remember(offsetMin) {
        val sign = if (offsetMin >= 0) "+" else "-"
        val absM = kotlin.math.abs(offsetMin)
        val h = absM / 60
        val m = absM % 60
        if (m == 0) "UTC$sign$h" else "UTC$sign$h:${m.toString().padStart(2, '0')}"
    }
    val phoneTimeText = remember(nowMs) {
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date(nowMs))
    }

    val cameraCandidates = remember(discoveredDevices) {
        discoveredDevices.filter {
            it.category == DeviceCategory.CAMERA ||
                it.category == DeviceCategory.NVR_DVR ||
                it.onvifUrl != null ||
                it.openPorts.any { p -> p.port == 554 || p.port == 8000 || p.port == 37777 }
        }
    }

    val prefixLen = remember(state.subnetMask) {
        OnvifQuickConfigEngine.subnetMaskToPrefixLength(state.subnetMask)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Result status banner
        state.lastResult?.let { result ->
            item {
                val accent = if (result.success) EmeraldOk else CoralError
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .testTag("quick_config_result_banner")
                ) {
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // 1. Target Camera / NVR Connection Card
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
                            imageVector = Icons.Rounded.Lan,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kết nối Camera / Đầu ghi (ONVIF)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Hỗ trợ Hikvision, Dahua, Imou, Ezviz, UNV, XMeye có bật ONVIF",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (cameraCandidates.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            cameraCandidates.forEach { dev ->
                                AssistChip(
                                    onClick = { onSelectDevice(dev) },
                                    label = { Text(dev.ip) },
                                    modifier = Modifier.testTag("quick_pick_${dev.ip}")
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.ip,
                            onValueChange = { newIp -> onUpdateState { it.copy(ip = newIp, onvifUrlOverride = "") } },
                            label = { Text("IP thiết bị") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("quick_config_ip_input")
                        )
                        OutlinedTextField(
                            value = state.port,
                            onValueChange = { newPort ->
                                onUpdateState { it.copy(port = newPort.filter { ch -> ch.isDigit() }, onvifUrlOverride = "") }
                            },
                            label = { Text("Port") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("quick_config_port_input")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("80", "8080", "8899", "2020", "8000").forEach { presetPort ->
                            FilterChip(
                                selected = state.port == presetPort,
                                onClick = {
                                    onUpdateState { it.copy(port = presetPort, onvifUrlOverride = "") }
                                },
                                label = { Text("Port $presetPort") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.username,
                            onValueChange = { user -> onUpdateState { it.copy(username = user) } },
                            label = { Text("Tài khoản ONVIF") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_config_user_input")
                        )
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = { pass -> onUpdateState { it.copy(password = pass) } },
                            label = { Text("Mật khẩu") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showPassword) "Ẩn mật khẩu" else "Hiện mật khẩu",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("quick_config_pass_input")
                        )
                    }

                    FilledTonalButton(
                        onClick = onFetchInfo,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("quick_fetch_info_button")
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Đọc thông tin thiết bị (ONVIF)")
                    }

                    state.snapshot?.let { snap ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = listOfNotNull(snap.manufacturer, snap.model).joinToString(" ").ifBlank { "Thiết bị ONVIF" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            snap.serialNumber?.let {
                                Text("Serial: $it", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                            }
                            snap.firmware?.let {
                                Text("Firmware: $it", style = MaterialTheme.typography.labelSmall)
                            }
                            snap.deviceTimeLabel?.let {
                                Text(
                                    "Giờ thiết bị: $it • ${snap.timeZoneLabel ?: "--"} (${snap.timeMode ?: "--"})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            snap.currentIp?.let {
                                val mode = if (snap.dhcpEnabled == true) "DHCP" else "IP tĩnh"
                                Text(
                                    "Mạng hiện tại: $it/${snap.prefixLength ?: "--"} ($mode) • Token: ${snap.interfaceToken ?: "--"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Quick Time Sync Card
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
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = EmeraldOk,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Đồng bộ thời gian nhanh", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Giờ điện thoại: $phoneTimeText ($tzLabel)",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = EmeraldOk
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !state.useNtp,
                            onClick = { onUpdateState { it.copy(useNtp = false) } },
                            label = { Text("Giờ điện thoại") },
                            modifier = Modifier.testTag("time_mode_manual_chip")
                        )
                        FilterChip(
                            selected = state.useNtp,
                            onClick = { onUpdateState { it.copy(useNtp = true) } },
                            label = { Text("Tự động NTP") },
                            modifier = Modifier.testTag("time_mode_ntp_chip")
                        )
                    }

                    if (state.useNtp) {
                        OutlinedTextField(
                            value = state.ntpServer,
                            onValueChange = { s -> onUpdateState { it.copy(ntpServer = s) } },
                            label = { Text("Máy chủ NTP") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_ntp_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("vn.pool.ntp.org", "time.google.com", "pool.ntp.org", "time.windows.com").forEach { srv ->
                                AssistChip(
                                    onClick = { onUpdateState { it.copy(ntpServer = srv) } },
                                    label = { Text(srv) }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onSyncTime,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("quick_sync_time_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.useNtp) "Bật đồng bộ giờ NTP" else "Đồng bộ giờ điện thoại ngay")
                    }
                }
            }
        }

        // 3. Quick Static IP / DHCP Card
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
                            imageVector = Icons.Rounded.SettingsEthernet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Setup IP tĩnh / DHCP nhanh", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Mạng hiện tại: ${networkInfo.subnetPrefix}.0/24 • GW ${networkInfo.gatewayIp}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !state.useDhcp,
                            onClick = { onUpdateState { it.copy(useDhcp = false) } },
                            label = { Text("IP tĩnh (Static)") },
                            modifier = Modifier.testTag("ip_mode_static_chip")
                        )
                        FilterChip(
                            selected = state.useDhcp,
                            onClick = { onUpdateState { it.copy(useDhcp = true) } },
                            label = { Text("Tự động (DHCP)") },
                            modifier = Modifier.testTag("ip_mode_dhcp_chip")
                        )
                    }

                    if (!state.useDhcp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AssistChip(
                                onClick = onFillCurrentNetwork,
                                label = { Text("Lấy GW/DNS mạng này") },
                                modifier = Modifier.testTag("quick_fill_network_chip")
                            )
                            AssistChip(
                                onClick = onSuggestFreeIp,
                                label = { Text("Gợi ý IP trống") },
                                modifier = Modifier.testTag("quick_suggest_ip_chip")
                            )
                        }

                        OutlinedTextField(
                            value = state.staticIp,
                            onValueChange = { v -> onUpdateState { it.copy(staticIp = v) } },
                            label = { Text("IP tĩnh mới") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_static_ip_input")
                        )

                        OutlinedTextField(
                            value = state.subnetMask,
                            onValueChange = { v -> onUpdateState { it.copy(subnetMask = v) } },
                            label = {
                                Text(
                                    if (prefixLen != null) "Subnet Mask (/$prefixLen)" else "Subnet Mask (chưa hợp lệ)"
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_subnet_mask_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.gatewayIp,
                                onValueChange = { v -> onUpdateState { it.copy(gatewayIp = v) } },
                                label = { Text("Gateway") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_gateway_input")
                            )
                            OutlinedTextField(
                                value = state.dnsIp,
                                onValueChange = { v -> onUpdateState { it.copy(dnsIp = v) } },
                                label = { Text("DNS") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_dns_input")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.interfaceToken,
                        onValueChange = { v -> onUpdateState { it.copy(interfaceToken = v) } },
                        label = { Text("Card mạng (tự động đọc nếu để trống)") },
                        placeholder = { Text("eth0") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_interface_token_input")
                    )

                    Button(
                        onClick = { confirmApplyIp = true },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("quick_apply_ip_button")
                    ) {
                        Text(if (state.useDhcp) "Chuyển sang DHCP tự động" else "Áp dụng IP tĩnh ngay")
                    }

                    OutlinedButton(
                        onClick = { confirmReboot = true },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("quick_reboot_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Khởi động lại thiết bị")
                    }
                }
            }
        }
    }

    if (confirmApplyIp) {
        AlertDialog(
            onDismissRequest = { confirmApplyIp = false },
            title = { Text("Xác nhận đổi cấu hình mạng") },
            text = {
                Text(
                    if (state.useDhcp) {
                        "Thiết bị ${state.ip} sẽ chuyển sang nhận IP tự động (DHCP). Kết nối tới IP cũ có thể bị ngắt."
                    } else {
                        "Đổi thiết bị ${state.ip} sang IP tĩnh ${state.staticIp} (Mask ${state.subnetMask}, GW ${state.gatewayIp}). Sau khi đổi, hãy kết nối lại bằng IP mới."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmApplyIp = false
                        onApplyNetworkConfig()
                    }
                ) {
                    Text("Áp dụng")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmApplyIp = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    if (confirmReboot) {
        AlertDialog(
            onDismissRequest = { confirmReboot = false },
            title = { Text("Khởi động lại thiết bị?") },
            text = { Text("Gửi lệnh ONVIF SystemReboot tới ${state.ip}. Thiết bị sẽ tạm ngừng ghi hình trong 30–60 giây.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReboot = false
                        onRebootDevice()
                    }
                ) {
                    Text("Khởi động lại")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReboot = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}
