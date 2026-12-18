package com.example.model

import kotlinx.serialization.Serializable

data class ActiveNetworkInfo(
    val isConnected: Boolean = false,
    val isWifi: Boolean = false,
    val ssid: String = "Chưa kết nối",
    val bssid: String = "--",
    val localIp: String = "--",
    val subnetMask: String = "255.255.255.0",
    val subnetPrefix: String = "192.168.1",
    val gatewayIp: String = "--",
    val dnsServers: List<String> = emptyList(),
    val rssiDbm: Int = -127,
    val linkSpeedMbps: Int = 0,
    val frequencyMhz: Int = 0,
    val channel: Int = 0,
    val interfaceName: String = "--",
    val wanIp: String? = null,
    val locationPermissionMissing: Boolean = false,
    val localNetworkPermissionMissing: Boolean = false
)

enum class DeviceCategory(val labelVi: String) {
    ROUTER("Router / Gateway"),
    CAMERA("Camera IP"),
    NVR_DVR("Đầu ghi NVR / DVR"),
    NETWORK_DEVICE("Switch / AP / Server"),
    UNKNOWN("Thiết bị LAN")
}

data class PortInfo(
    val port: Int,
    val serviceName: String,
    val isOpen: Boolean = true
)

data class DiscoveredDevice(
    val ip: String,
    val hostname: String? = null,
    val vendorHint: String? = null,
    val category: DeviceCategory = DeviceCategory.UNKNOWN,
    val openPorts: List<PortInfo> = emptyList(),
    val rttMs: Long = 0L,
    val onvifUrl: String? = null,
    val httpTitle: String? = null,
    val macAddress: String? = null,
    val isGateway: Boolean = false,
    val isThisPhone: Boolean = false
) {
    val preferredWebUrl: String?
        get() {
            val portNumbers = openPorts.map { it.port }
            return when {
                80 in portNumbers -> "http://$ip"
                8080 in portNumbers -> "http://$ip:8080"
                443 in portNumbers -> "https://$ip"
                8000 in portNumbers -> "http://$ip:8000"
                else -> null
            }
        }
}

data class WifiApInfo(
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val bandLabel: String,
    val security: String,
    val channelWidthMhz: Int,
    val vendorHint: String? = null
)

data class ChannelCongestion(
    val channel: Int,
    val networkCount: Int,
    val strongestRssi: Int,
    val congestionScore: Float
)

data class PingSample(
    val sequence: Int,
    val rttMs: Long?,
    val timestampMs: Long,
    val success: Boolean
)

data class PingSessionState(
    val targetHost: String = "8.8.8.8",
    val isRunning: Boolean = false,
    val samples: List<PingSample> = emptyList(),
    val sentCount: Int = 0,
    val receivedCount: Int = 0,
    val minMs: Long? = null,
    val avgMs: Long? = null,
    val maxMs: Long? = null,
    val jitterMs: Long? = null
) {
    val packetLossPercent: Int
        get() = if (sentCount == 0) 0 else (((sentCount - receivedCount) * 100f) / sentCount).toInt()
}

data class DnsLookupResult(
    val domain: String,
    val resolvedIps: List<String> = emptyList(),
    val lookupMs: Long = 0L,
    val error: String? = null
)

enum class CameraBrand(
    val displayName: String,
    val defaultRtspPort: Int,
    val defaultSdkPort: Int,
    val defaultWebPort: Int,
    val defaultUser: String
) {
    HIKVISION("Hikvision / HiLook", 554, 8000, 80, "admin"),
    DAHUA("Dahua / KBVision", 554, 37777, 80, "admin"),
    IMOU("Imou (WiFi)", 554, 37777, 80, "admin"),
    EZVIZ("Ezviz (WiFi)", 554, 8000, 80, "admin"),
    UNV("Uniview (UNV)", 554, 80, 80, "admin"),
    XMEYE("XMeye / V380", 554, 34567, 80, "admin"),
    YOOSEE("Yoosee (P2P)", 554, 554, 80, "admin"),
    ONVIF("ONVIF Chuẩn", 554, 8899, 80, "admin");

    fun buildRtspUrl(
        ip: String,
        port: Int,
        user: String,
        pass: String,
        channel: Int,
        isSubStream: Boolean
    ): String {
        val auth = if (user.isNotBlank()) {
            if (pass.isNotBlank()) "$user:$pass@" else "$user@"
        } else ""
        val cleanIp = ip.ifBlank { "192.168.1.64" }
        val streamSubType = if (isSubStream) 1 else 0
        val hikChannel = channel * 100 + if (isSubStream) 2 else 1
        return when (this) {
            HIKVISION, EZVIZ -> "rtsp://${auth}$cleanIp:$port/Streaming/Channels/$hikChannel"
            DAHUA, IMOU -> "rtsp://${auth}$cleanIp:$port/cam/realmonitor?channel=$channel&subtype=$streamSubType"
            UNV -> "rtsp://${auth}$cleanIp:$port/unicast/c$channel/s$streamSubType/live"
            XMEYE -> "rtsp://${auth}$cleanIp:$port/user=${user}&password=${pass}&channel=$channel&stream=${streamSubType}.sdp"
            YOOSEE -> "rtsp://${auth}$cleanIp:$port/onvif${if (isSubStream) "2" else "1"}"
            ONVIF -> "rtsp://${auth}$cleanIp:$port/live/ch${channel}_$streamSubType"
        }
    }
}

data class RtspProbeResult(
    val isReachable: Boolean,
    val statusLine: String,
    val serverHeader: String? = null,
    val rttMs: Long = 0L,
    val messageVi: String
)

enum class QrContentType(val labelVi: String) {
    WIFI("Cấu hình WiFi"),
    CAMERA_DEVICE("Thiết bị Camera / Đầu ghi"),
    URL("Đường dẫn Web / P2P"),
    TEXT("Dữ liệu Serial / Văn bản")
}

data class ParsedQrResult(
    val rawValue: String,
    val type: QrContentType,
    val wifiSsid: String? = null,
    val wifiPassword: String? = null,
    val wifiEncryption: String? = null,
    val extractedIp: String? = null,
    val extractedSerial: String? = null,
    val extractedVerificationCode: String? = null
)

enum class VideoResolution(val label: String, val baseMbpsH264: Double) {
    HD_720P("1MP (720p)", 1.5),
    FHD_1080P("2MP (1080p)", 2.5),
    QHD_2K("4MP (2K)", 4.0),
    UHD_4K("8MP (4K)", 8.0)
}

enum class VideoCodec(val label: String, val multiplier: Double) {
    H264("H.264", 1.0),
    H265("H.265", 0.55),
    H265_PLUS("H.265+ / Smart", 0.35)
}

@Serializable
data class ChecklistItemState(
    val id: String,
    val category: String,
    val title: String,
    val detail: String,
    val isDone: Boolean = false
)

data class BrandPortReference(
    val brand: String,
    val defaultIp: String,
    val webPort: Int,
    val sdkPort: Int,
    val rtspPort: Int,
    val defaultUser: String,
    val noteVi: String
)
