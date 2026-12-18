package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ActiveNetworkInfo
import com.example.model.ChannelCongestion
import com.example.model.WifiApInfo
import com.example.ui.components.ChannelCongestionChart
import com.example.ui.components.MonospaceMetricTile
import com.example.ui.components.PermissionBannerCard
import com.example.ui.components.RssiSignalGauge
import com.example.ui.components.WifiBrandBadge
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun WifiAnalyzerScreen(
    networkInfo: ActiveNetworkInfo,
    wifiAps: List<WifiApInfo>,
    isScanningWifi: Boolean,
    channelCongestion24: List<ChannelCongestion>,
    recommended24Channel: Int,
    onLoadCachedWifi: () -> Unit,
    onStartWifiScan: () -> Unit,
    onRefreshNetwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshNetwork()
        onStartWifiScan()
    }

    LaunchedEffect(networkInfo.locationPermissionMissing) {
        if (!networkInfo.locationPermissionMissing && wifiAps.isEmpty()) {
            onLoadCachedWifi()
            onStartWifiScan()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Phân tích WiFi & Sóng",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Đi bộ đo vùng chết sóng và chọn kênh ít nhiễu nhất",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onStartWifiScan,
                    enabled = !isScanningWifi,
                    modifier = Modifier.testTag("scan_wifi_aps_button")
                ) {
                    if (isScanningWifi) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isScanningWifi) "Đang quét" else "Quét AP")
                }
            }
        }

        if (networkInfo.locationPermissionMissing) {
            item {
                PermissionBannerCard(
                    title = "Cấp quyền quét WiFi xung quanh",
                    description = "Cần quyền Vị trí / Thiết bị WiFi lân cận để quét danh sách AP và biểu đồ nhiễu kênh.",
                    buttonLabel = "Cấp quyền",
                    testTag = "wifi_screen_permission_button",
                    onRequestPermission = {
                        val perms = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                            }
                        }.toTypedArray()
                        permissionLauncher.launch(perms)
                    }
                )
            }
        }

        // Live Walk-Test Signal Meter
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = networkInfo.ssid,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "BSSID: ${networkInfo.bssid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))
                    RssiSignalGauge(rssiDbm = networkInfo.rssiDbm)
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonospaceMetricTile(
                            label = "Tốc độ liên kết",
                            value = if (networkInfo.linkSpeedMbps > 0) "${networkInfo.linkSpeedMbps} Mbps" else "--",
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Băng tần / Kênh",
                            value = if (networkInfo.frequencyMhz > 0) {
                                "${if (networkInfo.frequencyMhz > 4900) "5G" else "2.4G"} • Ch ${networkInfo.channel}"
                            } else "--",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2.4GHz Channel Congestion Chart
        if (channelCongestion24.isNotEmpty()) {
            item {
                ChannelCongestionChart(
                    congestion = channelCongestion24,
                    recommendedChannel = recommended24Channel
                )
            }
        }

        item {
            Text(
                text = "Điểm phát WiFi xung quanh (${wifiAps.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (wifiAps.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiFind,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Chưa có dữ liệu điểm phát WiFi",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Bật WiFi và Vị trí trên điện thoại, sau đó nhấn \"Quét AP\" để xem kênh phát và cường độ sóng.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(wifiAps, key = { "${it.bssid}_${it.frequencyMhz}" }) { ap ->
                WifiApCard(ap = ap)
            }
        }
    }
}

@Composable
private fun WifiApCard(ap: WifiApInfo) {
    val signalColor = when {
        ap.rssiDbm >= -60 -> EmeraldOk
        ap.rssiDbm >= -75 -> AmberWarn
        else -> CoralError
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WifiBrandBadge(
                ssid = ap.ssid,
                bssid = ap.bssid,
                vendorHint = ap.vendorHint,
                signalColor = signalColor,
                size = 42.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ap.ssid,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (!ap.vendorHint.isNullOrBlank()) {
                            append(ap.vendorHint)
                            append(" • ")
                        }
                        append(ap.bssid)
                        append(" • ")
                        append(ap.security)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${ap.bandLabel} • Ch ${ap.channel}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${ap.channelWidthMhz} MHz",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = "${ap.rssiDbm} dBm",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = signalColor
            )
        }
    }
}
