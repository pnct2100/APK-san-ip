package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PingQualityEvaluator
import com.example.data.PingQualityLevel
import com.example.data.SpeedTestState
import com.example.data.TracerouteHop
import com.example.data.WebSecurityResult
import com.example.data.WolResult
import com.example.model.ActiveNetworkInfo
import com.example.model.DiscoveredDevice
import com.example.model.DnsLookupResult
import com.example.model.PingSessionState
import com.example.model.PortInfo
import com.example.ui.components.MonospaceMetricTile
import com.example.ui.components.PingLatencyChart
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NetworkMonitorScreen(
    networkInfo: ActiveNetworkInfo,
    discoveredDevices: List<DiscoveredDevice>,
    pingState: PingSessionState,
    portScanTarget: String,
    portScanResults: List<PortInfo>,
    isPortScanning: Boolean,
    dnsDomainInput: String,
    dnsResult: DnsLookupResult?,
    isResolvingDns: Boolean,
    webSecurityTarget: String = "google.com",
    webSecurityResult: WebSecurityResult? = null,
    isCheckingWebSecurity: Boolean = false,
    speedTestState: SpeedTestState,
    tracerouteTarget: String,
    tracerouteHops: List<TracerouteHop>,
    isTracingRoute: Boolean,
    wolMacInput: String,
    wolBroadcastInput: String,
    wolResult: WolResult?,
    onPingTargetChange: (String) -> Unit,
    onTogglePing: () -> Unit,
    onPortScanTargetChange: (String) -> Unit,
    onRunPortScan: () -> Unit,
    onDnsDomainChange: (String) -> Unit,
    onRunDnsLookup: () -> Unit,
    onWebSecurityTargetChange: (String) -> Unit = {},
    onRunWebSecurityCheck: () -> Unit = {},
    onToggleSpeedTest: () -> Unit,
    onTracerouteTargetChange: (String) -> Unit,
    onToggleTraceroute: () -> Unit,
    onWolMacChange: (String) -> Unit,
    onWolBroadcastChange: (String) -> Unit,
    onSendWol: () -> Unit,
    requestedTab: Int? = null,
    onTabHandled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(3) }
    val tabs = listOf("Ping", "Quét Port", "DNS & SSL", "Tốc độ & WoL")

    androidx.compose.runtime.LaunchedEffect(requestedTab) {
        if (requestedTab != null && requestedTab in tabs.indices) {
            selectedTab = requestedTab
            onTabHandled()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "Giám sát & Chẩn đoán mạng",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Ping, Quét Port, DNS, Speed Test, Traceroute & Wake-on-LAN",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("monitor_tab_$index")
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
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = pingState.targetHost,
                                        onValueChange = onPingTargetChange,
                                        label = { Text("IP / Tên miền / DDNS") },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ping_target_input")
                                    )
                                    Button(
                                        onClick = onTogglePing,
                                        colors = if (pingState.isRunning) {
                                            ButtonDefaults.buttonColors(containerColor = CoralError)
                                        } else {
                                            ButtonDefaults.buttonColors()
                                        },
                                        modifier = Modifier.testTag("toggle_ping_button")
                                    ) {
                                        Icon(
                                            imageVector = if (pingState.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (pingState.isRunning) "Dừng" else "Ping")
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                val quickHosts = buildList {
                                    if (networkInfo.gatewayIp != "--") add("Gateway (${networkInfo.gatewayIp})" to networkInfo.gatewayIp)
                                    add("Google DNS (8.8.8.8)" to "8.8.8.8")
                                    add("Cloudflare (1.1.1.1)" to "1.1.1.1")
                                    discoveredDevices.take(3).forEach { dev ->
                                        if (dev.ip != networkInfo.gatewayIp) {
                                            add(dev.ip to dev.ip)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickHosts.forEach { (label, host) ->
                                        AssistChip(
                                            onClick = { onPingTargetChange(host) },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        PingLatencyChart(samples = pingState.samples)
                    }

                    item {
                        val lossColor = when {
                            pingState.packetLossPercent == 0 -> EmeraldOk
                            pingState.packetLossPercent <= 10 -> AmberWarn
                            else -> CoralError
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MonospaceMetricTile(
                                    label = "Trung bình / Min",
                                    value = "${pingState.avgMs ?: "--"} / ${pingState.minMs ?: "--"} ms",
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                MonospaceMetricTile(
                                    label = "Max / Jitter",
                                    value = "${pingState.maxMs ?: "--"} / ${pingState.jitterMs ?: "--"} ms",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MonospaceMetricTile(
                                    label = "Gói gửi / Nhận",
                                    value = "${pingState.sentCount} / ${pingState.receivedCount}",
                                    modifier = Modifier.weight(1f)
                                )
                                MonospaceMetricTile(
                                    label = "Mất gói (Loss)",
                                    value = "${pingState.packetLossPercent}%",
                                    accent = lossColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            val quality = PingQualityEvaluator.evaluate(
                                avgMs = pingState.avgMs,
                                jitterMs = pingState.jitterMs,
                                lossPercent = pingState.packetLossPercent,
                                sampleCount = pingState.samples.size
                            )
                            val qualityAccent = when (quality.level) {
                                PingQualityLevel.EXCELLENT -> EmeraldOk
                                PingQualityLevel.GOOD -> AmberWarn
                                PingQualityLevel.POOR -> CoralError
                                PingQualityLevel.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = qualityAccent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, qualityAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .testTag("ping_quality_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (quality.level == PingQualityLevel.POOR) Icons.Rounded.Warning else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = qualityAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = quality.titleVi,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = qualityAccent
                                        )
                                        Text(
                                            text = quality.detailVi,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Kiểm tra cổng mở (Port Scanner)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Quét 25 cổng chuyên dụng (80, 443, 554 RTSP, 8000 Hik, 37777 Dahua, 34567 XM, 8899 ONVIF...)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = portScanTarget,
                                    onValueChange = onPortScanTargetChange,
                                    label = { Text("IP Thiết bị hoặc Tên miền") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("port_scan_target_input")
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = onRunPortScan,
                                    enabled = !isPortScanning,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("run_port_scan_button")
                                ) {
                                    if (isPortScanning) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.SettingsInputComponent,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isPortScanning) "Đang quét cổng..." else "Quét Port ngay")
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
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Kết quả cổng mở (${portScanResults.size})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(Modifier.height(8.dp))
                                if (portScanResults.isEmpty()) {
                                    Text(
                                        text = "Chưa phát hiện cổng mở. Nhấn \"Quét Port ngay\" để kiểm tra.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        portScanResults.forEach { port ->
                                            Surface(
                                                color = EmeraldOk.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.border(
                                                    1.dp,
                                                    EmeraldOk.copy(alpha = 0.4f),
                                                    RoundedCornerShape(10.dp)
                                                )
                                            ) {
                                                Text(
                                                    text = "${port.port} • ${port.serviceName}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = EmeraldOk,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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

            2 -> {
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
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Kiểm tra phân giải DNS / DDNS Camera",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Kiểm tra xem tên miền DDNS (Hik-Connect, DynDNS, No-IP...) có trỏ về đúng WAN IP nhà khách hay không.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = dnsDomainInput,
                                    onValueChange = onDnsDomainChange,
                                    label = { Text("Tên miền / DDNS") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dns_domain_input")
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = onRunDnsLookup,
                                    enabled = !isResolvingDns,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("run_dns_lookup_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isResolvingDns) "Đang phân giải..." else "Tra cứu DNS")
                                }
                            }
                        }
                    }

                    dnsResult?.let { result ->
                        item {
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Dns,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = result.domain,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    if (result.error != null) {
                                        Text(
                                            text = result.error,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CoralError
                                        )
                                    } else {
                                        Text(
                                            text = "Thời gian phân giải: ${result.lookupMs} ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldOk
                                        )
                                        result.resolvedIps.forEach { ip ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = ip,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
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
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                .testTag("web_security_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Kiểm tra SSL/TLS & Header bảo mật",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Kiểm tra hạn chứng chỉ HTTPS, phiên bản TLS và các header HSTS / CSP / X-Frame.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = webSecurityTarget,
                                    onValueChange = onWebSecurityTargetChange,
                                    label = { Text("Tên miền / URL HTTPS") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("web_security_target_input")
                                )

                                Button(
                                    onClick = onRunWebSecurityCheck,
                                    enabled = !isCheckingWebSecurity,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("run_web_security_check_button")
                                ) {
                                    if (isCheckingWebSecurity) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isCheckingWebSecurity) "Đang kiểm tra SSL..." else "Kiểm tra SSL & Header")
                                }

                                webSecurityResult?.let { sec ->
                                    if (sec.error != null) {
                                        Text(
                                            text = sec.error,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CoralError
                                        )
                                    } else {
                                        val daysColor = when {
                                            (sec.certDaysRemaining ?: 0L) > 30L -> EmeraldOk
                                            (sec.certDaysRemaining ?: 0L) > 7L -> AmberWarn
                                            else -> CoralError
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MonospaceMetricTile(
                                                label = "HTTP / TLS",
                                                value = "${sec.httpCode ?: "--"} • ${sec.tlsVersion ?: "--"}",
                                                accent = EmeraldOk,
                                                modifier = Modifier.weight(1f)
                                            )
                                            MonospaceMetricTile(
                                                label = "Hạn chứng chỉ",
                                                value = sec.certDaysRemaining?.let { "$it ngày" } ?: "--",
                                                accent = daysColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Text(
                                            text = "Cấp cho: ${sec.certSubjectCn ?: "--"}\nNhà phát hành: ${sec.certIssuerCn ?: "--"}\nHết hạn: ${sec.certExpiresAt ?: "--"} • SHA-256: ${sec.certSha256Short ?: "--"}" +
                                                (sec.serverHeader?.let { "\nServer: $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Header bảo mật: ${sec.securityScore}/${sec.maxSecurityScore}",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            sec.headers.forEach { header ->
                                                val badgeColor = if (header.isPresent) EmeraldOk else AmberWarn
                                                Surface(
                                                    color = badgeColor.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.border(
                                                        1.dp,
                                                        badgeColor.copy(alpha = 0.4f),
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                ) {
                                                    Text(
                                                        text = "${if (header.isPresent) "✓" else "✗"} ${header.name}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                        color = badgeColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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
            }

            3 -> {
                SpeedAndTracerouteTab(
                    speedTestState = speedTestState,
                    tracerouteTarget = tracerouteTarget,
                    tracerouteHops = tracerouteHops,
                    isTracingRoute = isTracingRoute,
                    wolMacInput = wolMacInput,
                    wolBroadcastInput = wolBroadcastInput,
                    wolResult = wolResult,
                    onToggleSpeedTest = onToggleSpeedTest,
                    onTracerouteTargetChange = onTracerouteTargetChange,
                    onToggleTraceroute = onToggleTraceroute,
                    onWolMacChange = onWolMacChange,
                    onWolBroadcastChange = onWolBroadcastChange,
                    onSendWol = onSendWol
                )
            }
        }
    }
}
