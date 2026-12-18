package com.example.data

import com.example.model.ParsedQrResult
import com.example.model.QrContentType

object QrPayloadParser {

    fun parse(raw: String): ParsedQrResult {
        val trimmed = raw.trim()

        // 1. Standard WiFi QR: WIFI:S:MyNetwork;T:WPA;P:secret123;;
        if (trimmed.startsWith("WIFI:", ignoreCase = true)) {
            val ssid = extractWifiField(trimmed, "S")
            val auth = extractWifiField(trimmed, "T") ?: "WPA"
            val pass = extractWifiField(trimmed, "P")
            return ParsedQrResult(
                rawValue = trimmed,
                type = QrContentType.WIFI,
                wifiSsid = ssid,
                wifiPassword = pass,
                wifiEncryption = auth
            )
        }

        // 2. IP address extraction if present
        val ipRegex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
        val foundIp = ipRegex.find(trimmed)?.value

        // 3. Camera / NVR JSON or structured sticker (Ezviz, Imou, Hikvision, Dahua)
        val snMatch = Regex("""(?:SN|Serial|S/N|UID|DT)[:=\s"]+([A-Za-z0-9_-]{6,32})""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)
        val codeMatch = Regex("""(?:VC|Code|Verify|SC|Pwd|Password)[:=\s"]+([A-Za-z0-9_-]{4,24})""", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)

        if (snMatch != null || codeMatch != null ||
            trimmed.contains("hikvision", true) ||
            trimmed.contains("dahua", true) ||
            trimmed.contains("imou", true) ||
            trimmed.contains("ezviz", true) ||
            trimmed.matches(Regex("""^[A-Z0-9]{9,20}$"""))
        ) {
            return ParsedQrResult(
                rawValue = trimmed,
                type = QrContentType.CAMERA_DEVICE,
                extractedIp = foundIp,
                extractedSerial = snMatch ?: trimmed.takeIf { it.matches(Regex("""^[A-Z0-9]{9,20}$""")) },
                extractedVerificationCode = codeMatch
            )
        }

        // 4. Web / RTSP / P2P URL
        if (trimmed.startsWith("http://", true) ||
            trimmed.startsWith("https://", true) ||
            trimmed.startsWith("rtsp://", true)
        ) {
            return ParsedQrResult(
                rawValue = trimmed,
                type = QrContentType.URL,
                extractedIp = foundIp
            )
        }

        return ParsedQrResult(
            rawValue = trimmed,
            type = QrContentType.TEXT,
            extractedIp = foundIp
        )
    }

    private fun extractWifiField(payload: String, key: String): String? {
        val regex = Regex("""(?:^|[:;])$key:([^;]+)""")
        return regex.find(payload)?.groupValues?.getOrNull(1)
            ?.replace("\\;", ";")
            ?.replace("\\:", ":")
            ?.replace("\\\\", "\\")
    }
}
