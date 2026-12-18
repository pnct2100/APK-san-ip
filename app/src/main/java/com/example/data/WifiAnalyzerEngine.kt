package com.example.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import com.example.model.ChannelCongestion
import com.example.model.WifiApInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class WifiAnalyzerEngine(private val context: Context) {

    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    @SuppressLint("MissingPermission")
    fun getCachedScanResults(): List<WifiApInfo> {
        return runCatching {
            mapResults(wifiManager.scanResults)
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun triggerScanAndObserve(): Flow<List<WifiApInfo>> = callbackFlow {
        // Emit cached results immediately
        trySend(getCachedScanResults())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val results = runCatching { mapResults(wifiManager.scanResults) }.getOrDefault(emptyList())
                trySend(results)
            }
        }

        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }

        @Suppress("DEPRECATION")
        runCatching { wifiManager.startScan() }

        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    @Suppress("DEPRECATION")
    private fun mapResults(rawResults: List<ScanResult>): List<WifiApInfo> {
        return rawResults
            .filter { it.level > -110 }
            .map { res ->
                val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    res.wifiSsid?.toString()?.removeSurrounding("\"")?.ifBlank { "(Ẩn SSID)" } ?: "(Ẩn SSID)"
                } else {
                    res.SSID?.ifBlank { "(Ẩn SSID)" } ?: "(Ẩn SSID)"
                }
                val band = when {
                    res.frequency in 2400..2500 -> "2.4 GHz"
                    res.frequency in 5000..5900 -> "5 GHz"
                    res.frequency >= 5925 -> "6 GHz"
                    else -> "--"
                }
                val width = when (res.channelWidth) {
                    ScanResult.CHANNEL_WIDTH_20MHZ -> 20
                    ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                    ScanResult.CHANNEL_WIDTH_80MHZ -> 80
                    ScanResult.CHANNEL_WIDTH_160MHZ -> 160
                    else -> 20
                }
                val bssid = res.BSSID ?: "--"
                val vendorHint = DeviceBrandRegistry.resolveBrand(
                    macAddress = bssid,
                    ssid = ssid
                )?.displayName
                WifiApInfo(
                    ssid = ssid,
                    bssid = bssid,
                    rssiDbm = res.level,
                    frequencyMhz = res.frequency,
                    channel = LanScannerEngine.frequencyToChannel(res.frequency),
                    bandLabel = band,
                    security = parseSecurity(res.capabilities),
                    channelWidthMhz = width,
                    vendorHint = vendorHint
                )
            }
            .sortedByDescending { it.rssiDbm }
    }

    private fun parseSecurity(capabilities: String?): String {
        val cap = capabilities.orEmpty()
        return when {
            "SAE" in cap -> "WPA3"
            "WPA2" in cap -> "WPA2"
            "WPA" in cap -> "WPA"
            "WEP" in cap -> "WEP"
            else -> "Open"
        }
    }

    fun analyze24GhzCongestion(aps: List<WifiApInfo>): List<ChannelCongestion> {
        val band24 = aps.filter { it.frequencyMhz in 2400..2500 }
        return (1..13).map { ch ->
            val onChannel = band24.filter { it.channel == ch }
            val overlapping = band24.filter { kotlin.math.abs(it.channel - ch) <= 2 }
            val strongest = onChannel.maxOfOrNull { it.rssiDbm } ?: -100
            val score = overlapping.sumOf { ap ->
                val weight = when (kotlin.math.abs(ap.channel - ch)) {
                    0 -> 1.0
                    1 -> 0.55
                    else -> 0.25
                }
                val strengthFactor = ((ap.rssiDbm + 100).coerceIn(5, 70)) / 70.0
                weight * strengthFactor
            }.toFloat()
            ChannelCongestion(
                channel = ch,
                networkCount = onChannel.size,
                strongestRssi = strongest,
                congestionScore = score
            )
        }
    }

    fun recommendBest24GhzChannel(congestion: List<ChannelCongestion>): Int {
        val nonOverlapping = congestion.filter { it.channel in listOf(1, 6, 11) }
        return nonOverlapping.minByOrNull { it.congestionScore }?.channel ?: 1
    }
}
