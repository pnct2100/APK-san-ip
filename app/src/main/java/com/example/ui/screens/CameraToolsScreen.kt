package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.HikActivationState
import com.example.data.HikSadpDevice
import com.example.data.NetworkMonitorEngine
import com.example.data.QuickConfigState
import com.example.model.ActiveNetworkInfo
import com.example.model.CameraBrand
import com.example.model.DiscoveredDevice
import com.example.model.RtspProbeResult
import com.example.model.VideoCodec
import com.example.model.VideoResolution
import com.example.ui.CctvConfigState
import com.example.ui.StorageCalcState
import com.example.ui.components.MonospaceMetricTile
import com.example.ui.components.copyToClipboard
import com.example.ui.components.openUrlInBrowser
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraToolsScreen(
    cctvConfig: CctvConfigState,
    rtspProbeResult: RtspProbeResult?,
    isProbingRtsp: Boolean,
    storageCalc: StorageCalcState,
    onSelectBrand: (CameraBrand) -> Unit,
    onUpdateRtspFields: (
        ip: String,
        port: String,
        user: String,
        pass: String,
        channel: Int,
        isSub: Boolean
    ) -> Unit,
    onProbeRtsp: () -> Unit,
    onUpdateStorageCalc: ((StorageCalcState) -> StorageCalcState) -> Unit,
    onOpenQrScanner: () -> Unit,
    onPingIp: (String) -> Unit,
    defaultSubnetIp: String = "192.168.1.1",
    networkInfo: ActiveNetworkInfo = ActiveNetworkInfo(),
    discoveredDevices: List<DiscoveredDevice> = emptyList(),
    quickConfigState: QuickConfigState = QuickConfigState(),
    requestedTab: Int? = null,
    onTabHandled: () -> Unit = {},
    onUpdateQuickConfig: ((QuickConfigState) -> QuickConfigState) -> Unit = {},
    onSelectQuickConfigDevice: (DiscoveredDevice) -> Unit = {},
    onFetchQuickConfigInfo: () -> Unit = {},
    onSyncQuickConfigTime: () -> Unit = {},
    onApplyQuickConfigNetwork: () -> Unit = {},
    onFillQuickConfigNetwork: () -> Unit = {},
    onSuggestQuickConfigFreeIp: () -> Unit = {},
    onRebootQuickConfigDevice: () -> Unit = {},
    hikActivationState: HikActivationState = HikActivationState(),
    onUpdateHikActivation: ((HikActivationState) -> HikActivationState) -> Unit = {},
    onScanHikSadp: () -> Unit = {},
    onSelectHikSadpDevice: (HikSadpDevice) -> Unit = {},
    onCheckHikStatus: () -> Unit = {},
    onGenerateHikPassword: () -> Unit = {},
    onActivateHikDevice: () -> Unit = {},
    onOpenQuickConfigFromHik: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Cài đặt RTSP", "Ổ cứng / PoE", "IP & Port Hãng", "Subnet & Cáp", "Cấu hình nhanh", "Sụt áp & DORI", "Kích hoạt Hik")

    LaunchedEffect(requestedTab) {
        if (requestedTab != null && requestedTab in tabs.indices) {
            selectedTab = requestedTab
            onTabHandled()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Công cụ Camera & Đầu ghi",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Cấu hình nhanh giờ/IP tĩnh, RTSP, HDD & sơ đồ mạng",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onOpenQrScanner,
                modifier = Modifier.testTag("tools_open_qr_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = "Quét QR thiết bị",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Quét QR")
            }
        }

        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("cctv_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = "Chọn hãng Camera / Đầu ghi",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CameraBrand.entries.forEach { brand ->
                                FilterChip(
                                    selected = cctvConfig.brand == brand,
                                    onClick = { onSelectBrand(brand) },
                                    label = { Text(brand.displayName) }
                                )
                            }
                        }
                    }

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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = cctvConfig.ip,
                                        onValueChange = {
                                            onUpdateRtspFields(
                                                it, cctvConfig.port, cctvConfig.username,
                                                cctvConfig.password, cctvConfig.channel, cctvConfig.isSubStream
                                            )
                                        },
                                        label = { Text("IP Thiết bị") },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        modifier = Modifier
                                            .weight(1.7f)
                                            .testTag("rtsp_ip_input")
                                    )
                                    OutlinedTextField(
                                        value = cctvConfig.port,
                                        onValueChange = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, it, cctvConfig.username,
                                                cctvConfig.password, cctvConfig.channel, cctvConfig.isSubStream
                                            )
                                        },
                                        label = { Text("Port") },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("rtsp_port_input")
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = cctvConfig.username,
                                        onValueChange = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, cctvConfig.port, it,
                                                cctvConfig.password, cctvConfig.channel, cctvConfig.isSubStream
                                            )
                                        },
                                        label = { Text("Tài khoản") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = cctvConfig.password,
                                        onValueChange = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, cctvConfig.port, cctvConfig.username,
                                                it, cctvConfig.channel, cctvConfig.isSubStream
                                            )
                                        },
                                        label = { Text("Mật khẩu") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Kênh ${cctvConfig.channel}:", style = MaterialTheme.typography.titleSmall)
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, cctvConfig.port, cctvConfig.username,
                                                cctvConfig.password, cctvConfig.channel - 1, cctvConfig.isSubStream
                                            )
                                        },
                                        enabled = cctvConfig.channel > 1,
                                        modifier = Modifier.testTag("rtsp_channel_minus_button")
                                    ) { Text("-") }
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, cctvConfig.port, cctvConfig.username,
                                                cctvConfig.password, cctvConfig.channel + 1, cctvConfig.isSubStream
                                            )
                                        },
                                        enabled = cctvConfig.channel < 64,
                                        modifier = Modifier.testTag("rtsp_channel_plus_button")
                                    ) { Text("+") }
                                    Spacer(Modifier.weight(1f))
                                    FilterChip(
                                        selected = !cctvConfig.isSubStream,
                                        onClick = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, cctvConfig.port, cctvConfig.username,
                                                cctvConfig.password, cctvConfig.channel, false
                                            )
                                        },
                                        label = { Text("Main") }
                                    )
                                    FilterChip(
                                        selected = cctvConfig.isSubStream,
                                        onClick = {
                                            onUpdateRtspFields(
                                                cctvConfig.ip, cctvConfig.port, cctvConfig.username,
                                                cctvConfig.password, cctvConfig.channel, true
                                            )
                                        },
                                        label = { Text("Sub") }
                                    )
                                }
                            }
                        }
                    }

                    // Generated RTSP Output + Probe
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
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
                                    Text("Đường dẫn RTSP", style = MaterialTheme.typography.titleSmall)
                                    IconButton(
                                        onClick = { copyToClipboard(context, "RTSP URL", cctvConfig.rtspUrl) },
                                        modifier = Modifier.testTag("copy_rtsp_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Sao chép RTSP URL",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = cctvConfig.rtspUrl,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onProbeRtsp,
                                        enabled = !isProbingRtsp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("probe_rtsp_button")
                                    ) {
                                        if (isProbingRtsp) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isProbingRtsp) "Đang test..." else "Test kết nối RTSP")
                                    }

                                    val cleanCamIp = cctvConfig.ip.trim()
                                    OutlinedButton(
                                        onClick = { openUrlInBrowser(context, "http://$cleanCamIp") },
                                        enabled = cleanCamIp.isNotBlank(),
                                        modifier = Modifier.testTag("open_cam_web_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Web UI")
                                    }
                                }

                                rtspProbeResult?.let { probe ->
                                    val color = if (probe.isReachable) EmeraldOk else CoralError
                                    Surface(
                                        color = color.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = "${probe.statusLine} (${probe.rttMs} ms)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = color
                                            )
                                            Text(
                                                text = probe.messageVi,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            probe.serverHeader?.let { srv ->
                                                Text(
                                                    text = "Server: $srv",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Ước tính Ổ cứng, Băng thông & Nguồn PoE",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MonospaceMetricTile(
                                        label = "Dung lượng cần thiết",
                                        value = "${String.format(Locale.US, "%.2f", storageCalc.totalTerabytes)} TB",
                                        accent = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MonospaceMetricTile(
                                        label = "Khuyên dùng HDD",
                                        value = "${storageCalc.recommendedHddTb} TB",
                                        accent = EmeraldOk,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MonospaceMetricTile(
                                        label = "Tổng băng thông LAN/WAN",
                                        value = "${String.format(Locale.US, "%.1f", storageCalc.totalBandwidthMbps)} Mbps",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MonospaceMetricTile(
                                        label = "Nguồn PoE / 12V khuyên dùng",
                                        value = "${storageCalc.recommendedPsuWatts} W",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Số lượng Camera: ${storageCalc.cameraCount} mắt", style = MaterialTheme.typography.titleSmall)
                                Slider(
                                    value = storageCalc.cameraCount.toFloat(),
                                    onValueChange = { v -> onUpdateStorageCalc { it.copy(cameraCount = v.roundToInt()) } },
                                    valueRange = 1f..32f,
                                    steps = 30
                                )

                                Text("Độ phân giải", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VideoResolution.entries.forEach { res ->
                                        FilterChip(
                                            selected = storageCalc.resolution == res,
                                            onClick = { onUpdateStorageCalc { it.copy(resolution = res) } },
                                            label = { Text(res.label) }
                                        )
                                    }
                                }

                                Text("Chuẩn nén hình ảnh", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VideoCodec.entries.forEach { codec ->
                                        FilterChip(
                                            selected = storageCalc.codec == codec,
                                            onClick = { onUpdateStorageCalc { it.copy(codec = codec) } },
                                            label = { Text(codec.label) }
                                        )
                                    }
                                }

                                Text("Số ngày lưu trữ: ${storageCalc.recordingDays} ngày", style = MaterialTheme.typography.titleSmall)
                                Slider(
                                    value = storageCalc.recordingDays.toFloat(),
                                    onValueChange = { v -> onUpdateStorageCalc { it.copy(recordingDays = v.roundToInt()) } },
                                    valueRange = 1f..90f
                                )

                                Text("Công suất mỗi Camera (PoE/12V): ${storageCalc.poeWattsPerCamera}W", style = MaterialTheme.typography.titleSmall)
                                Slider(
                                    value = storageCalc.poeWattsPerCamera.toFloat(),
                                    onValueChange = { v -> onUpdateStorageCalc { it.copy(poeWattsPerCamera = v.roundToInt()) } },
                                    valueRange = 4f..25f
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(NetworkMonitorEngine.brandPortReferences, key = { it.brand }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Videocam,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(item.brand, style = MaterialTheme.typography.titleSmall)
                                    }
                                    Text(
                                        text = item.defaultIp,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Text(
                                    text = buildString {
                                        append("Web: ${item.webPort} • SDK: ${item.sdkPort}")
                                        if (item.rtspPort > 0) append(" • RTSP: ${item.rtspPort}")
                                        append(" • User: ${item.defaultUser}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = item.noteVi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { openUrlInBrowser(context, "http://${item.defaultIp}:${item.webPort}") },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mở Web")
                                    }
                                    OutlinedButton(
                                        onClick = { onPingIp(item.defaultIp) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.NetworkCheck,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Ping IP")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                SubnetAndCableTab(defaultIp = defaultSubnetIp)
            }

            4 -> {
                QuickConfigTab(
                    state = quickConfigState,
                    networkInfo = networkInfo,
                    discoveredDevices = discoveredDevices,
                    onUpdateState = onUpdateQuickConfig,
                    onSelectDevice = onSelectQuickConfigDevice,
                    onFetchInfo = onFetchQuickConfigInfo,
                    onSyncTime = onSyncQuickConfigTime,
                    onApplyNetworkConfig = onApplyQuickConfigNetwork,
                    onFillCurrentNetwork = onFillQuickConfigNetwork,
                    onSuggestFreeIp = onSuggestQuickConfigFreeIp,
                    onRebootDevice = onRebootQuickConfigDevice
                )
            }

            5 -> {
                FieldCalculatorsTab()
            }

            6 -> {
                HikvisionActivationTab(
                    state = hikActivationState,
                    onUpdateState = onUpdateHikActivation,
                    onScanSadp = onScanHikSadp,
                    onSelectSadpDevice = onSelectHikSadpDevice,
                    onCheckStatus = onCheckHikStatus,
                    onGenerateStrongPassword = onGenerateHikPassword,
                    onActivateDevice = onActivateHikDevice,
                    onOpenQuickConfig = onOpenQuickConfigFromHik
                )
            }
        }
    }
}
