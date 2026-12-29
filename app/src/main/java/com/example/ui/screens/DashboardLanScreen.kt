package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.LanAnomalyDetector
import com.example.model.ActiveNetworkInfo
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.model.PortInfo
import com.example.ui.DeviceFilter
import com.example.ui.components.DeviceBrandBadge
import com.example.ui.components.FastNetQuickTile
import com.example.ui.components.FastNetScanPulseButton
import com.example.ui.components.FastNetSignalArc
import com.example.ui.components.MonospaceMetricTile
import com.example.ui.components.PermissionBannerCard
import com.example.ui.components.copyToClipboard
import com.example.ui.components.openUrlInBrowser
import com.example.ui.components.signalQualityLabel
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardLanScreen(
    networkInfo: ActiveNetworkInfo,
    discoveredDevices: List<DiscoveredDevice>,
    deviceFilter: DeviceFilter,
    isScanning: Boolean,
    scanProgress: Float,
    scanStatus: String,
    customSubnetPrefix: String,
    deepScanResults: Map<String, List<PortInfo>>,
    isDeepScanningIp: String?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onSubnetPrefixChange: (String) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onFilterChange: (DeviceFilter) -> Unit,
    onOpenQrScanner: () -> Unit,
    onPingIp: (String) -> Unit,
    onOpenRtspForDevice: (DiscoveredDevice) -> Unit,
    onDeepPortScan: (String) -> Unit,
    onCopyDevicesReport: () -> Unit = {},
    onSendWol: (String) -> Unit = {},
    onOpenQuickConfigForDevice: (DiscoveredDevice) -> Unit = {},
    onOpenSpeedTest: () -> Unit = {},
    onOpenQuickConfigTab: () -> Unit = {},
    onOpenCalculatorsTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedDevice by remember { mutableStateOf<DiscoveredDevice?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshNetwork()
    }

    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshNetwork()
        onStartScan()
    }

    val anomalyReport = remember(discoveredDevices, networkInfo.localIp) {
        LanAnomalyDetector.analyze(discoveredDevices, networkInfo.localIp)
    }

    val filteredDevices = remember(discoveredDevices, deviceFilter) {
        when (deviceFilter) {
            DeviceFilter.ALL -> discoveredDevices
            DeviceFilter.CCTV -> discoveredDevices.filter {
                it.category == DeviceCategory.CAMERA || it.category == DeviceCategory.NVR_DVR
            }
            DeviceFilter.NETWORK -> discoveredDevices.filter {
                it.category == DeviceCategory.ROUTER || it.category == DeviceCategory.NETWORK_DEVICE
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_field_banner),
                    contentDescription = "Banner kỹ thuật mạng và camera",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xEE07111E),
                                    Color(0xCC07111E),
                                    Color(0x6607111E)
                                )
                            )
                        )
                )

                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = Color.White,
                                shape = CircleShape,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(52.dp)
                                    .border(1.5.dp, Color(0xFF38BDF8), CircleShape)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ltp_logo_emblem),
                                    contentDescription = "Logo Long Thiên Phát LTP",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LTP TechNet",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Long Thiên Phát • Camera & LAN",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFBAE6FD),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier.testTag("toggle_theme_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Đổi giao diện sáng tối",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = onRefreshNetwork,
                                modifier = Modifier.testTag("refresh_network_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Làm mới thông tin mạng",
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    val (signalLabel, signalColor) = signalQualityLabel(networkInfo.rssiDbm)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = if (networkInfo.isConnected) EmeraldOk.copy(alpha = 0.2f) else CoralError.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (networkInfo.isConnected) EmeraldOk else CoralError)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = networkInfo.ssid,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = ElectricCyan.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (networkInfo.isWifi && networkInfo.rssiDbm > -110) {
                                    Surface(
                                        color = signalColor.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "$signalLabel • Ch ${networkInfo.channel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            FastNetSignalArc(
                                rssiDbm = networkInfo.rssiDbm,
                                isConnected = networkInfo.isConnected,
                                color = signalColor
                            )
                        }

                        FastNetScanPulseButton(
                            isScanning = isScanning,
                            progress = scanProgress,
                            deviceCount = discoveredDevices.size,
                            onClick = {
                                if (isScanning) {
                                    onStopScan()
                                } else if (networkInfo.localNetworkPermissionMissing && Build.VERSION.SDK_INT >= 37) {
                                    val perms = buildList {
                                        add("android.permission.ACCESS_LOCAL_NETWORK")
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.NEARBY_WIFI_DEVICES)
                                        }
                                    }.toTypedArray()
                                    localNetworkPermissionLauncher.launch(perms)
                                } else {
                                    onStartScan()
                                }
                            }
                        )
                    }

                    if (scanStatus.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        val isWarning = scanStatus.startsWith("Chưa kết nối") ||
                            scanStatus.startsWith("Dải IP không hợp lệ") ||
                            scanStatus.startsWith("Cần cấp quyền") ||
                            scanStatus.contains("bị chặn")
                        Text(
                            text = scanStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isWarning) AmberWarn else Color(0xFFE0F2FE),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Permission rationale if Location / Nearby WiFi not yet granted
        if (networkInfo.locationPermissionMissing) {
            item {
                PermissionBannerCard(
                    title = "Cấp quyền xem tên WiFi & quét AP",
                    description = "Cho phép truy cập vị trí / thiết bị WiFi lân cận để hiển thị đúng SSID và phân tích kênh nhiễu.",
                    buttonLabel = "Cấp quyền",
                    testTag = "grant_wifi_permission_button",
                    onRequestPermission = {
                        val perms = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                            }
                            if (Build.VERSION.SDK_INT >= 37) {
                                add("android.permission.ACCESS_LOCAL_NETWORK")
                            }
                        }.toTypedArray()
                        locationPermissionLauncher.launch(perms)
                    }
                )
            }
        }

        // Android 17+ Local Network Permission banner (required to open LAN sockets to cameras/routers)
        if (networkInfo.localNetworkPermissionMissing) {
            item {
                PermissionBannerCard(
                    title = "Cấp quyền truy cập mạng LAN",
                    description = "Android 17+ yêu cầu quyền Mạng cục bộ (Thiết bị lân cận) để ứng dụng kết nối và quét Camera / Router nội bộ.",
                    buttonLabel = "Cho phép LAN",
                    testTag = "grant_local_network_permission_button",
                    onRequestPermission = {
                        val perms = buildList {
                            if (Build.VERSION.SDK_INT >= 37) {
                                add("android.permission.ACCESS_LOCAL_NETWORK")
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                            }
                        }.toTypedArray()
                        if (perms.isNotEmpty()) {
                            localNetworkPermissionLauncher.launch(perms)
                        } else {
                            onRefreshNetwork()
                        }
                    }
                )
            }
        }

        // FastNet 4-Tile Quick Actions
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FastNetQuickTile(
                    title = "Tốc độ",
                    subtitle = "Speed Test",
                    icon = Icons.Rounded.Speed,
                    accent = ElectricCyan,
                    onClick = onOpenSpeedTest,
                    testTag = "quick_speed_tile",
                    modifier = Modifier.weight(1f)
                )
                FastNetQuickTile(
                    title = "Quét QR",
                    subtitle = "WiFi / Cam",
                    icon = Icons.Rounded.QrCodeScanner,
                    accent = EmeraldOk,
                    onClick = onOpenQrScanner,
                    testTag = "quick_qr_scan_button",
                    modifier = Modifier.weight(1f)
                )
                FastNetQuickTile(
                    title = "IP nhanh",
                    subtitle = "ONVIF",
                    icon = Icons.Rounded.Tune,
                    accent = Color(0xFF38BDF8),
                    onClick = onOpenQuickConfigTab,
                    testTag = "quick_config_tile",
                    modifier = Modifier.weight(1f)
                )
                FastNetQuickTile(
                    title = "Sụt áp",
                    subtitle = "DORI / UPS",
                    icon = Icons.Rounded.Bolt,
                    accent = AmberWarn,
                    onClick = onOpenCalculatorsTab,
                    testTag = "quick_calc_tile",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Compact Network Telemetry & Subnet Bar
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Kết nối hiện tại",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (networkInfo.gatewayIp != "--") {
                            AssistChip(
                                onClick = { openUrlInBrowser(context, "http://${networkInfo.gatewayIp}") },
                                label = { Text("Mở Modem", maxLines = 1) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("open_gateway_web_chip")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonospaceMetricTile(
                            label = "IP LAN",
                            value = networkInfo.localIp,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Gateway",
                            value = networkInfo.gatewayIp,
                            accent = EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonospaceMetricTile(
                            label = "IP WAN",
                            value = networkInfo.wanIp ?: "Chưa có",
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customSubnetPrefix,
                            onValueChange = onSubnetPrefixChange,
                            label = { Text("Dải quét (.1–254)") },
                            placeholder = { Text("192.168.1") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("subnet_prefix_input")
                        )
                    }
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DeviceFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        DeviceFilter.ALL -> discoveredDevices.size
                        DeviceFilter.CCTV -> discoveredDevices.count {
                            it.category == DeviceCategory.CAMERA || it.category == DeviceCategory.NVR_DVR
                        }
                        DeviceFilter.NETWORK -> discoveredDevices.count {
                            it.category == DeviceCategory.ROUTER || it.category == DeviceCategory.NETWORK_DEVICE
                        }
                    }
                    FilterChip(
                        selected = deviceFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text("${filter.labelVi} ($count)") },
                        modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                    )
                }
                if (discoveredDevices.isNotEmpty()) {
                    AssistChip(
                        onClick = onCopyDevicesReport,
                        label = { Text("Sao chép DS") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("copy_lan_report_chip")
                    )
                }
            }
        }

        if (anomalyReport.hasIssues) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = AmberWarn.copy(alpha = 0.14f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmberWarn.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        .testTag("lan_anomaly_warning_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AmberWarn,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Phát hiện bất thường mạng LAN",
                                style = MaterialTheme.typography.titleSmall,
                                color = AmberWarn
                            )
                        }
                        anomalyReport.duplicateMacGroups.forEach { (mac, ips) ->
                            Text(
                                text = "• Trùng MAC $mac trên IP: ${ips.joinToString(", ")} (nghi vấn xung đột IP / proxy)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (anomalyReport.apipaIps.isNotEmpty()) {
                            Text(
                                text = "• Thiết bị chưa nhận DHCP (APIPA): ${anomalyReport.apipaIps.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (anomalyReport.outOfSubnetIps.isNotEmpty()) {
                            Text(
                                text = "• Khác dải mạng hiện tại: ${anomalyReport.outOfSubnetIps.joinToString(", ")} (nên cấu hình lại IP tĩnh cùng lớp)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Empty State or Device List
        if (filteredDevices.isEmpty() && !isScanning) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Chưa có thiết bị nào được quét",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Kết nối vào WiFi khách hàng rồi nhấn \"Quét LAN & ONVIF\" để tìm Camera IP, Đầu ghi NVR/DVR và Router.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredDevices, key = { it.ip }) { device ->
                DiscoveredDeviceCard(
                    device = device,
                    onClick = { selectedDevice = device }
                )
            }
        }
    }

    // Device Detail Bottom Sheet
    selectedDevice?.let { device ->
        val deepPorts = deepScanResults[device.ip]
        val isDeepRunning = isDeepScanningIp == device.ip

        ModalBottomSheet(
            onDismissRequest = { selectedDevice = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DeviceBrandBadge(
                        vendorHint = device.vendorHint,
                        macAddress = device.macAddress,
                        category = device.category,
                        isThisPhone = device.isThisPhone,
                        size = 46.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.ip,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = buildString {
                                append(device.category.labelVi)
                                if (!device.vendorHint.isNullOrBlank()) append(" • ${device.vendorHint}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { copyToClipboard(context, "IP", device.ip) },
                        modifier = Modifier.testTag("copy_device_ip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Sao chép IP",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (!device.macAddress.isNullOrBlank() || !device.httpTitle.isNullOrBlank() || !device.hostname.isNullOrBlank() || !device.onvifUrl.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            device.macAddress?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = "MAC: $it",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                            device.hostname?.let {
                                Text("Hostname: $it", style = MaterialTheme.typography.bodySmall)
                            }
                            device.httpTitle?.let {
                                Text("HTTP Server: $it", style = MaterialTheme.typography.bodySmall)
                            }
                            device.onvifUrl?.let {
                                Text(
                                    "ONVIF: $it",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                val shownPorts = deepPorts ?: device.openPorts
                Text(
                    text = if (deepPorts != null) "Cổng đang mở (Quét sâu ${deepPorts.size} cổng):"
                    else "Cổng phát hiện (${shownPorts.size}):",
                    style = MaterialTheme.typography.titleSmall
                )

                if (shownPorts.isEmpty()) {
                    Text(
                        text = "Không có cổng TCP phổ biến nào mở (phản hồi qua ICMP/ONVIF).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        shownPorts.forEach { port ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${port.port} (${port.serviceName})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Action Buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    device.preferredWebUrl?.let { url ->
                        Button(
                            onClick = { openUrlInBrowser(context, url) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sheet_open_web_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Mở Web")
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            selectedDevice = null
                            onPingIp(device.ip)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_ping_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NetworkCheck,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Ping")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onDeepPortScan(device.ip) },
                        enabled = !isDeepRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sheet_deep_port_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsInputComponent,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isDeepRunning) "Đang quét..." else "Quét 25 Port")
                    }

                    if (device.category == DeviceCategory.CAMERA ||
                        device.category == DeviceCategory.NVR_DVR ||
                        device.openPorts.any { it.port == 554 || it.port == 8000 || it.port == 37777 }
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedDevice = null
                                onOpenRtspForDevice(device)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sheet_test_rtsp_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Test RTSP")
                        }
                    }
                }

                if (!device.macAddress.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = {
                            val mac = device.macAddress
                            selectedDevice = null
                            onSendWol(mac)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_wol_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Bật máy từ xa (Wake-on-LAN)")
                    }
                }

                if (device.category == DeviceCategory.CAMERA ||
                    device.category == DeviceCategory.NVR_DVR ||
                    device.onvifUrl != null ||
                    device.openPorts.any { it.port == 554 || it.port == 8000 || it.port == 37777 || it.port == 8899 }
                ) {
                    FilledTonalButton(
                        onClick = {
                            selectedDevice = null
                            onOpenQuickConfigForDevice(device)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_quick_config_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Cấu hình nhanh (Giờ / IP tĩnh)")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceCard(
    device: DiscoveredDevice,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("device_card_${device.ip}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DeviceBrandBadge(
                vendorHint = device.vendorHint,
                macAddress = device.macAddress,
                category = device.category,
                isThisPhone = device.isThisPhone,
                size = 44.dp
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = device.ip,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (device.isGateway) {
                        Surface(
                            color = EmeraldOk.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "GW",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (device.isThisPhone) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Máy này",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = buildString {
                        append(device.vendorHint ?: device.category.labelVi)
                        if (device.openPorts.isNotEmpty()) {
                            append(" • Ports: ")
                            append(device.openPorts.take(4).joinToString(",") { it.port.toString() })
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${device.rttMs} ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (device.rttMs < 20) EmeraldOk else AmberWarn
                )
                if (device.onvifUrl != null) {
                    Text(
                        text = "ONVIF",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}
