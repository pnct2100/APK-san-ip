package com.example.data

import android.net.Network
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class OnvifDeviceSnapshot(
    val endpointUrl: String,
    val manufacturer: String? = null,
    val model: String? = null,
    val firmware: String? = null,
    val serialNumber: String? = null,
    val deviceTimeLabel: String? = null,
    val timeZoneLabel: String? = null,
    val timeMode: String? = null,
    val interfaceToken: String? = null,
    val currentIp: String? = null,
    val prefixLength: Int? = null,
    val macAddress: String? = null,
    val dhcpEnabled: Boolean? = null
)

data class QuickConfigResult(
    val success: Boolean,
    val message: String,
    val snapshot: OnvifDeviceSnapshot? = null
)

data class QuickConfigState(
    val ip: String = "192.168.1.64",
    val port: String = "80",
    val onvifUrlOverride: String = "",
    val username: String = "admin",
    val password: String = "",
    val useNtp: Boolean = false,
    val ntpServer: String = "vn.pool.ntp.org",
    val useDhcp: Boolean = false,
    val staticIp: String = "192.168.1.108",
    val subnetMask: String = "255.255.255.0",
    val gatewayIp: String = "192.168.1.1",
    val dnsIp: String = "8.8.8.8",
    val interfaceToken: String = "",
    val isBusy: Boolean = false,
    val snapshot: OnvifDeviceSnapshot? = null,
    val lastResult: QuickConfigResult? = null
)

class OnvifQuickConfigEngine(
    private val lanNetworkProvider: () -> Network? = { null }
) {
    private val soapMediaType = "application/soap+xml; charset=utf-8".toMediaType()
    private val random = SecureRandom()

    private fun buildClient(username: String, password: String, timeoutSec: Long = 6L): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .writeTimeout(timeoutSec, TimeUnit.SECONDS)

        val lanNet = lanNetworkProvider()
        if (lanNet != null) {
            builder.socketFactory(lanNet.socketFactory)
        }

        if (username.isNotBlank()) {
            builder.authenticator(HttpDigestAuthenticator(username, password))
        }
        return builder.build()
    }

    private fun resolveEndpoint(ip: String, port: Int, overrideUrl: String): String {
        val trimmedOverride = overrideUrl.trim()
        if (trimmedOverride.startsWith("http://", ignoreCase = true) ||
            trimmedOverride.startsWith("https://", ignoreCase = true)
        ) {
            return trimmedOverride
        }
        return "http://${ip.trim()}:$port/onvif/device_service"
    }

    suspend fun fetchDeviceSnapshot(
        ip: String,
        port: Int,
        overrideUrl: String,
        username: String,
        password: String
    ): QuickConfigResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (SubnetCalculator.parseIpv4ToLong(cleanIp) == null) {
            return@withContext QuickConfigResult(false, "Địa chỉ IP thiết bị không hợp lệ (vd: 192.168.1.64).")
        }
        if (port !in 1..65535) {
            return@withContext QuickConfigResult(false, "Cổng ONVIF phải nằm trong khoảng 1–65535 (mặc định 80 / 8080 / 8899).")
        }

        val endpoint = resolveEndpoint(cleanIp, port, overrideUrl)
        val client = buildClient(username, password)

        val infoResp = sendSoap(
            client = client,
            endpoint = endpoint,
            action = "http://www.onvif.org/ver10/device/wsdl/GetDeviceInformation",
            bodyXml = "<tds:GetDeviceInformation/>",
            username = username,
            password = password
        )
        if (infoResp.isAuthError) {
            return@withContext QuickConfigResult(
                false,
                "Sai tài khoản/mật khẩu ONVIF (HTTP ${infoResp.httpCode}). Hãy bật người dùng ONVIF trên web camera/đầu ghi."
            )
        }

        val timeResp = sendSoap(
            client = client,
            endpoint = endpoint,
            action = "http://www.onvif.org/ver10/device/wsdl/GetSystemDateAndTime",
            bodyXml = "<tds:GetSystemDateAndTime/>",
            username = username,
            password = password
        )
        val netResp = sendSoap(
            client = client,
            endpoint = endpoint,
            action = "http://www.onvif.org/ver10/device/wsdl/GetNetworkInterfaces",
            bodyXml = "<tds:GetNetworkInterfaces/>",
            username = username,
            password = password
        )

        if (!infoResp.success && !timeResp.success && !netResp.success) {
            val detail = infoResp.errorMessage ?: netResp.errorMessage ?: timeResp.errorMessage ?: "Không phản hồi ONVIF."
            return@withContext QuickConfigResult(
                false,
                "Không đọc được ONVIF tại $endpoint: $detail"
            )
        }

        val infoXml = infoResp.responseBody.orEmpty()
        val timeXml = timeResp.responseBody.orEmpty()
        val netXml = netResp.responseBody.orEmpty()

        val year = parseXmlTagValue(timeXml, "Year")
        val month = parseXmlTagValue(timeXml, "Month")?.padStart(2, '0')
        val day = parseXmlTagValue(timeXml, "Day")?.padStart(2, '0')
        val hour = parseXmlTagValue(timeXml, "Hour")?.padStart(2, '0')
        val minute = parseXmlTagValue(timeXml, "Minute")?.padStart(2, '0')
        val second = parseXmlTagValue(timeXml, "Second")?.padStart(2, '0')
        val formattedTime = if (year != null && month != null && day != null && hour != null && minute != null) {
            "$day/$month/$year $hour:$minute:${second ?: "00"} (UTC)"
        } else null

        val token = parseNetworkInterfaceToken(netXml)
        val ipv4Block = extractXmlBlock(netXml, "IPv4") ?: netXml
        val currentAddr = parseXmlTagValue(ipv4Block, "Address")
        val prefixLen = parseXmlTagValue(ipv4Block, "PrefixLength")?.toIntOrNull()
        val dhcp = parseXmlTagValue(ipv4Block, "DHCP")?.equals("true", ignoreCase = true)
        val mac = parseXmlTagValue(netXml, "HwAddress")

        val snapshot = OnvifDeviceSnapshot(
            endpointUrl = endpoint,
            manufacturer = parseXmlTagValue(infoXml, "Manufacturer"),
            model = parseXmlTagValue(infoXml, "Model"),
            firmware = parseXmlTagValue(infoXml, "FirmwareVersion"),
            serialNumber = parseXmlTagValue(infoXml, "SerialNumber"),
            deviceTimeLabel = formattedTime,
            timeZoneLabel = parseXmlTagValue(timeXml, "TZ"),
            timeMode = parseXmlTagValue(timeXml, "DateTimeType"),
            interfaceToken = token,
            currentIp = currentAddr,
            prefixLength = prefixLen,
            macAddress = mac,
            dhcpEnabled = dhcp
        )

        QuickConfigResult(
            success = true,
            message = "Đã đọc thông tin ONVIF từ ${snapshot.model ?: cleanIp} (${endpoint}).",
            snapshot = snapshot
        )
    }

    suspend fun syncSystemTime(
        ip: String,
        port: Int,
        overrideUrl: String,
        username: String,
        password: String,
        useNtp: Boolean,
        ntpServer: String
    ): QuickConfigResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (SubnetCalculator.parseIpv4ToLong(cleanIp) == null) {
            return@withContext QuickConfigResult(false, "Địa chỉ IP thiết bị không hợp lệ.")
        }
        if (port !in 1..65535) {
            return@withContext QuickConfigResult(false, "Cổng ONVIF phải nằm trong khoảng 1–65535.")
        }
        val cleanNtp = ntpServer.trim()
        if (useNtp && cleanNtp.isBlank()) {
            return@withContext QuickConfigResult(false, "Hãy nhập địa chỉ máy chủ NTP (vd: vn.pool.ntp.org).")
        }

        val endpoint = resolveEndpoint(cleanIp, port, overrideUrl)
        val client = buildClient(username, password)
        val tz = TimeZone.getDefault()
        val nowMs = System.currentTimeMillis()
        val posixTz = buildPosixTimeZone(tz.getOffset(nowMs) / 60_000)
        val dst = tz.inDaylightTime(java.util.Date(nowMs))

        val setTimeBody = if (useNtp) {
            buildSetSystemTimeNtpSoap(posixTz = posixTz, daylightSavings = dst)
        } else {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            utcCal.timeInMillis = nowMs
            buildSetSystemTimeManualSoap(
                year = utcCal.get(Calendar.YEAR),
                month = utcCal.get(Calendar.MONTH) + 1,
                day = utcCal.get(Calendar.DAY_OF_MONTH),
                hour = utcCal.get(Calendar.HOUR_OF_DAY),
                minute = utcCal.get(Calendar.MINUTE),
                second = utcCal.get(Calendar.SECOND),
                posixTz = posixTz,
                daylightSavings = dst
            )
        }

        val timeResp = sendSoap(
            client = client,
            endpoint = endpoint,
            action = "http://www.onvif.org/ver10/device/wsdl/SetSystemDateAndTime",
            bodyXml = setTimeBody,
            username = username,
            password = password
        )

        if (!timeResp.success) {
            val hint = if (timeResp.isAuthError) {
                "Sai tài khoản/mật khẩu ONVIF (HTTP ${timeResp.httpCode})."
            } else {
                timeResp.errorMessage ?: "Thiết bị từ chối lệnh đồng bộ giờ."
            }
            return@withContext QuickConfigResult(false, "Đồng bộ thời gian thất bại: $hint")
        }

        if (useNtp) {
            val ntpResp = sendSoap(
                client = client,
                endpoint = endpoint,
                action = "http://www.onvif.org/ver10/device/wsdl/SetNTP",
                bodyXml = buildSetNtpSoap(cleanNtp),
                username = username,
                password = password
            )
            return@withContext if (ntpResp.success) {
                QuickConfigResult(true, "Đã bật đồng bộ giờ NTP ($cleanNtp, múi giờ $posixTz) cho $cleanIp.")
            } else {
                QuickConfigResult(
                    true,
                    "Đã chuyển chế độ NTP & múi giờ $posixTz (nhưng đặt server $cleanNtp bị từ chối: ${ntpResp.errorMessage})."
                )
            }
        }

        val localLabel = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(java.util.Date(nowMs))
        QuickConfigResult(true, "Đã đồng bộ giờ điện thoại ($localLabel, TZ: $posixTz) cho $cleanIp.")
    }

    suspend fun applyNetworkConfig(
        ip: String,
        port: Int,
        overrideUrl: String,
        username: String,
        password: String,
        interfaceToken: String,
        useDhcp: Boolean,
        staticIp: String,
        subnetMask: String,
        gatewayIp: String,
        dnsIp: String
    ): QuickConfigResult = withContext(Dispatchers.IO) {
        val cleanTargetIp = ip.trim()
        if (SubnetCalculator.parseIpv4ToLong(cleanTargetIp) == null) {
            return@withContext QuickConfigResult(false, "IP thiết bị hiện tại không hợp lệ.")
        }
        if (port !in 1..65535) {
            return@withContext QuickConfigResult(false, "Cổng ONVIF phải nằm trong khoảng 1–65535.")
        }

        val cleanNewIp = staticIp.trim()
        val cleanMask = subnetMask.trim()
        val cleanGateway = gatewayIp.trim()
        val cleanDns = dnsIp.trim()
        var prefixLen = 24

        if (!useDhcp) {
            if (SubnetCalculator.parseIpv4ToLong(cleanNewIp) == null) {
                return@withContext QuickConfigResult(false, "IP tĩnh mới không hợp lệ (vd: 192.168.1.108).")
            }
            val parsedPrefix = subnetMaskToPrefixLength(cleanMask)
                ?: return@withContext QuickConfigResult(false, "Subnet Mask không hợp lệ (vd: 255.255.255.0).")
            prefixLen = parsedPrefix
            if (cleanGateway.isNotBlank() && SubnetCalculator.parseIpv4ToLong(cleanGateway) == null) {
                return@withContext QuickConfigResult(false, "Gateway không hợp lệ (vd: 192.168.1.1).")
            }
            if (cleanDns.isNotBlank() && SubnetCalculator.parseIpv4ToLong(cleanDns) == null) {
                return@withContext QuickConfigResult(false, "DNS không hợp lệ (vd: 8.8.8.8).")
            }
        }

        val endpoint = resolveEndpoint(cleanTargetIp, port, overrideUrl)
        val client = buildClient(username, password, timeoutSec = 7L)

        // Resolve real InterfaceToken (e.g., eth0) if not provided yet
        var token = interfaceToken.trim()
        if (token.isBlank()) {
            val netResp = sendSoap(
                client = client,
                endpoint = endpoint,
                action = "http://www.onvif.org/ver10/device/wsdl/GetNetworkInterfaces",
                bodyXml = "<tds:GetNetworkInterfaces/>",
                username = username,
                password = password
            )
            if (netResp.isAuthError) {
                return@withContext QuickConfigResult(false, "Sai tài khoản/mật khẩu ONVIF (HTTP ${netResp.httpCode}).")
            }
            token = parseNetworkInterfaceToken(netResp.responseBody.orEmpty()).orEmpty()
        }
        if (token.isBlank()) {
            return@withContext QuickConfigResult(
                false,
                "Không tìm được tên card mạng (InterfaceToken). Hãy bấm \"Đọc thông tin\" trước hoặc kiểm tra cổng ONVIF."
            )
        }

        val notes = mutableListOf<String>()
        if (!useDhcp && cleanGateway.isNotBlank()) {
            val gwResp = sendSoap(
                client = client,
                endpoint = endpoint,
                action = "http://www.onvif.org/ver10/device/wsdl/SetNetworkDefaultGateway",
                bodyXml = buildSetGatewaySoap(cleanGateway),
                username = username,
                password = password
            )
            if (!gwResp.success) notes.add("Gateway chưa đổi được (${gwResp.errorMessage})")
        }
        if (!useDhcp && cleanDns.isNotBlank()) {
            val dnsResp = sendSoap(
                client = client,
                endpoint = endpoint,
                action = "http://www.onvif.org/ver10/device/wsdl/SetDNS",
                bodyXml = buildSetDnsSoap(cleanDns),
                username = username,
                password = password
            )
            if (!dnsResp.success) notes.add("DNS chưa đổi được (${dnsResp.errorMessage})")
        }

        val ifaceBody = buildSetIpv4Soap(
            interfaceToken = token,
            useDhcp = useDhcp,
            staticIp = cleanNewIp,
            prefixLength = prefixLen
        )
        val ipResp = sendSoap(
            client = client,
            endpoint = endpoint,
            action = "http://www.onvif.org/ver10/device/wsdl/SetNetworkInterfaces",
            bodyXml = ifaceBody,
            username = username,
            password = password
        )

        if (!ipResp.success) {
            // Changing a device's IP often drops the HTTP response immediately before returning SOAP OK
            val looksLikeIpSwitchDrop = !useDhcp && cleanNewIp != cleanTargetIp && ipResp.isNetworkDrop
            if (looksLikeIpSwitchDrop) {
                return@withContext QuickConfigResult(
                    true,
                    "Đã gửi lệnh đổi IP tĩnh sang $cleanNewIp/$prefixLen (kết nối cũ ngắt do thiết bị đang đổi IP). Hãy quét lại LAN sau vài giây."
                )
            }
            val hint = if (ipResp.isAuthError) {
                "Sai tài khoản/mật khẩu ONVIF (HTTP ${ipResp.httpCode})."
            } else {
                ipResp.errorMessage ?: "Thiết bị từ chối cấu hình mạng."
            }
            return@withContext QuickConfigResult(false, "Cấu hình IP thất bại: $hint")
        }

        val rebootNeeded = parseXmlTagValue(ipResp.responseBody.orEmpty(), "RebootNeeded")
            ?.equals("true", ignoreCase = true) == true
        val summary = if (useDhcp) {
            "Đã chuyển card mạng $token sang DHCP tự động."
        } else {
            "Đã cài IP tĩnh $cleanNewIp/$prefixLen (GW: ${cleanGateway.ifBlank { "--" }}, DNS: ${cleanDns.ifBlank { "--" }}) trên $token."
        }
        val extra = buildList {
            if (rebootNeeded) add("Thiết bị yêu cầu khởi động lại để áp dụng.")
            addAll(notes)
        }.joinToString(" ")

        QuickConfigResult(
            success = true,
            message = if (extra.isBlank()) summary else "$summary $extra"
        )
    }

    suspend fun rebootDevice(
        ip: String,
        port: Int,
        overrideUrl: String,
        username: String,
        password: String
    ): QuickConfigResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (SubnetCalculator.parseIpv4ToLong(cleanIp) == null) {
            return@withContext QuickConfigResult(false, "IP thiết bị không hợp lệ.")
        }
        val endpoint = resolveEndpoint(cleanIp, port, overrideUrl)
        val client = buildClient(username, password)
        val resp = sendSoap(
            client = client,
            endpoint = endpoint,
            action = "http://www.onvif.org/ver10/device/wsdl/SystemReboot",
            bodyXml = "<tds:SystemReboot/>",
            username = username,
            password = password
        )
        if (resp.success) {
            val deviceMsg = parseXmlTagValue(resp.responseBody.orEmpty(), "Message")
            QuickConfigResult(
                true,
                "Đã gửi lệnh khởi động lại tới $cleanIp${deviceMsg?.let { " ($it)" } ?: ""}. Đợi khoảng 30–60 giây."
            )
        } else {
            val hint = if (resp.isAuthError) {
                "Sai tài khoản/mật khẩu ONVIF (HTTP ${resp.httpCode})."
            } else {
                resp.errorMessage ?: "Không gửi được lệnh reboot."
            }
            QuickConfigResult(false, "Khởi động lại thất bại: $hint")
        }
    }

    private data class SoapCallOutcome(
        val success: Boolean,
        val httpCode: Int = 0,
        val responseBody: String? = null,
        val errorMessage: String? = null,
        val isAuthError: Boolean = false,
        val isNetworkDrop: Boolean = false
    )

    private fun sendSoap(
        client: OkHttpClient,
        endpoint: String,
        action: String,
        bodyXml: String,
        username: String,
        password: String
    ): SoapCallOutcome {
        val nonce = ByteArray(16).also { random.nextBytes(it) }
        val created = formatUtcIso(System.currentTimeMillis())
        val securityHeader = if (username.isNotBlank()) {
            buildWsSecurityHeader(username, password, nonce, created)
        } else {
            ""
        }
        val envelope = wrapSoapEnvelope(securityHeader, bodyXml)

        return try {
            val req = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/soap+xml; charset=utf-8; action=\"$action\"")
                .post(envelope.toRequestBody(soapMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code == 401 || resp.code == 403) {
                    return SoapCallOutcome(
                        success = false,
                        httpCode = resp.code,
                        responseBody = text,
                        errorMessage = "HTTP ${resp.code} Unauthorized",
                        isAuthError = true
                    )
                }
                val fault = parseSoapFaultReason(text)
                if (!resp.isSuccessful || fault != null) {
                    return SoapCallOutcome(
                        success = false,
                        httpCode = resp.code,
                        responseBody = text,
                        errorMessage = fault ?: "HTTP ${resp.code}"
                    )
                }
                SoapCallOutcome(success = true, httpCode = resp.code, responseBody = text)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (io: IOException) {
            SoapCallOutcome(
                success = false,
                errorMessage = io.localizedMessage ?: "Mất kết nối tới thiết bị",
                isNetworkDrop = true
            )
        } catch (t: Throwable) {
            SoapCallOutcome(
                success = false,
                errorMessage = t.localizedMessage ?: "Lỗi ONVIF"
            )
        }
    }

    /**
     * Minimal RFC 2617 HTTP Digest Authenticator for cameras/NVRs that require HTTP Digest
     * in addition to or instead of WS-Security PasswordDigest.
     */
    private class HttpDigestAuthenticator(
        private val username: String,
        private val password: String
    ) : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            if (response.priorResponse != null) return null
            val challenge = response.headers("WWW-Authenticate")
                .firstOrNull { it.startsWith("Digest ", ignoreCase = true) } ?: return null

            val params = parseDigestChallenge(challenge)
            val realm = params["realm"] ?: return null
            val nonce = params["nonce"] ?: return null
            val qop = params["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
            val opaque = params["opaque"]

            val uri = response.request.url.encodedPath +
                (response.request.url.encodedQuery?.let { "?$it" } ?: "")
            val ha1 = md5Hex("$username:$realm:$password")
            val ha2 = md5Hex("${response.request.method}:$uri")

            val cnonce = "technet01"
            val nc = "00000001"
            val digestResponse = if (qop != null) {
                md5Hex("$ha1:$nonce:$nc:$cnonce:$qop:$ha2")
            } else {
                md5Hex("$ha1:$nonce:$ha2")
            }

            val headerValue = buildString {
                append("Digest username=\"$username\", realm=\"$realm\", nonce=\"$nonce\", ")
                append("uri=\"$uri\", response=\"$digestResponse\"")
                if (qop != null) append(", qop=$qop, nc=$nc, cnonce=\"$cnonce\"")
                if (!opaque.isNullOrBlank()) append(", opaque=\"$opaque\"")
            }

            return response.request.newBuilder()
                .header("Authorization", headerValue)
                .build()
        }

        private fun parseDigestChallenge(header: String): Map<String, String> {
            val map = mutableMapOf<String, String>()
            val regex = Regex("""([A-Za-z0-9_]+)=("([^"]*)"|[^,\s]+)""")
            regex.findAll(header.removePrefix("Digest ").removePrefix("digest ")).forEach { match ->
                val key = match.groupValues[1].lowercase(Locale.US)
                val value = match.groupValues[3].ifEmpty { match.groupValues[2] }
                map[key] = value
            }
            return map
        }

        private fun md5Hex(input: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    companion object {
        fun xmlEscape(raw: String): String = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        /**
         * Converts a standard Java UTC offset (minutes, e.g., +420 for Vietnam UTC+7) into
         * POSIX TZ format required by ONVIF SetSystemDateAndTime (note inverted sign: UTC-7).
         */
        fun buildPosixTimeZone(offsetMinutes: Int): String {
            if (offsetMinutes == 0) return "UTC0"
            val sign = if (offsetMinutes > 0) "-" else "+"
            val absMin = kotlin.math.abs(offsetMinutes)
            val hours = absMin / 60
            val mins = absMin % 60
            return if (mins == 0) {
                "UTC$sign$hours"
            } else {
                "UTC$sign$hours:${mins.toString().padStart(2, '0')}"
            }
        }

        fun subnetMaskToPrefixLength(mask: String): Int? {
            val longMask = SubnetCalculator.parseIpv4ToLong(mask.trim()) ?: return null
            var seenZero = false
            var count = 0
            for (bit in 31 downTo 0) {
                val isOne = ((longMask ushr bit) and 1L) == 1L
                if (isOne) {
                    if (seenZero) return null // non-contiguous mask like 255.0.255.0
                    count++
                } else {
                    seenZero = true
                }
            }
            return count
        }

        fun suggestFreeIp(subnetPrefix: String, occupiedIps: Set<String>, preferredStart: Int = 101): String {
            val cleanPrefix = LanScannerEngine.normalizeSubnetPrefix(subnetPrefix) ?: "192.168.1"
            for (host in preferredStart..240) {
                val candidate = "$cleanPrefix.$host"
                if (candidate !in occupiedIps) return candidate
            }
            for (host in 2..254) {
                val candidate = "$cleanPrefix.$host"
                if (candidate !in occupiedIps) return candidate
            }
            return "$cleanPrefix.108"
        }

        fun computePasswordDigest(nonceBytes: ByteArray, createdUtcIso: String, password: String): String {
            val md = MessageDigest.getInstance("SHA-1")
            md.update(nonceBytes)
            md.update(createdUtcIso.toByteArray(Charsets.UTF_8))
            md.update(password.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(md.digest(), Base64.NO_WRAP)
        }

        fun buildWsSecurityHeader(
            username: String,
            password: String,
            nonceBytes: ByteArray,
            createdUtcIso: String
        ): String {
            val digest = computePasswordDigest(nonceBytes, createdUtcIso, password)
            val nonceB64 = Base64.encodeToString(nonceBytes, Base64.NO_WRAP)
            return """
                <wsse:Security s:mustUnderstand="1" xmlns:wsse="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd" xmlns:wsu="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd">
                  <wsse:UsernameToken>
                    <wsse:Username>${xmlEscape(username)}</wsse:Username>
                    <wsse:Password Type="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest">$digest</wsse:Password>
                    <wsse:Nonce EncodingType="http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary">$nonceB64</wsse:Nonce>
                    <wsu:Created>$createdUtcIso</wsu:Created>
                  </wsse:UsernameToken>
                </wsse:Security>
            """.trimIndent()
        }

        fun wrapSoapEnvelope(securityHeader: String, bodyXml: String): String = """
            <?xml version="1.0" encoding="UTF-8"?>
            <s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope"
                        xmlns:tds="http://www.onvif.org/ver10/device/wsdl"
                        xmlns:tt="http://www.onvif.org/ver10/schema">
              <s:Header>$securityHeader</s:Header>
              <s:Body>$bodyXml</s:Body>
            </s:Envelope>
        """.trimIndent()

        fun buildSetSystemTimeManualSoap(
            year: Int,
            month: Int,
            day: Int,
            hour: Int,
            minute: Int,
            second: Int,
            posixTz: String,
            daylightSavings: Boolean
        ): String = """
            <tds:SetSystemDateAndTime>
              <tds:DateTimeType>Manual</tds:DateTimeType>
              <tds:DaylightSavings>$daylightSavings</tds:DaylightSavings>
              <tds:TimeZone><tt:TZ>${xmlEscape(posixTz)}</tt:TZ></tds:TimeZone>
              <tds:UTCDateTime>
                <tt:Time>
                  <tt:Hour>$hour</tt:Hour>
                  <tt:Minute>$minute</tt:Minute>
                  <tt:Second>$second</tt:Second>
                </tt:Time>
                <tt:Date>
                  <tt:Year>$year</tt:Year>
                  <tt:Month>$month</tt:Month>
                  <tt:Day>$day</tt:Day>
                </tt:Date>
              </tds:UTCDateTime>
            </tds:SetSystemDateAndTime>
        """.trimIndent()

        fun buildSetSystemTimeNtpSoap(posixTz: String, daylightSavings: Boolean): String = """
            <tds:SetSystemDateAndTime>
              <tds:DateTimeType>NTP</tds:DateTimeType>
              <tds:DaylightSavings>$daylightSavings</tds:DaylightSavings>
              <tds:TimeZone><tt:TZ>${xmlEscape(posixTz)}</tt:TZ></tds:TimeZone>
            </tds:SetSystemDateAndTime>
        """.trimIndent()

        fun buildSetNtpSoap(ntpServer: String): String {
            val clean = ntpServer.trim()
            val isIpv4 = SubnetCalculator.parseIpv4ToLong(clean) != null
            val serverBlock = if (isIpv4) {
                "<tt:Type>IPv4</tt:Type><tt:IPv4Address>${xmlEscape(clean)}</tt:IPv4Address>"
            } else {
                "<tt:Type>DNS</tt:Type><tt:DNSname>${xmlEscape(clean)}</tt:DNSname>"
            }
            return """
                <tds:SetNTP>
                  <tds:FromDHCP>false</tds:FromDHCP>
                  <tds:NTPManual>$serverBlock</tds:NTPManual>
                </tds:SetNTP>
            """.trimIndent()
        }

        fun buildSetIpv4Soap(
            interfaceToken: String,
            useDhcp: Boolean,
            staticIp: String,
            prefixLength: Int
        ): String {
            val manualBlock = if (useDhcp) {
                ""
            } else {
                """
                  <tt:Manual>
                    <tt:Address>${xmlEscape(staticIp.trim())}</tt:Address>
                    <tt:PrefixLength>${prefixLength.coerceIn(0, 32)}</tt:PrefixLength>
                  </tt:Manual>
                """.trimIndent()
            }
            return """
                <tds:SetNetworkInterfaces>
                  <tds:InterfaceToken>${xmlEscape(interfaceToken)}</tds:InterfaceToken>
                  <tds:NetworkInterface>
                    <tt:Enabled>true</tt:Enabled>
                    <tt:IPv4>
                      <tt:Enabled>true</tt:Enabled>
                      $manualBlock
                      <tt:DHCP>$useDhcp</tt:DHCP>
                    </tt:IPv4>
                  </tds:NetworkInterface>
                </tds:SetNetworkInterfaces>
            """.trimIndent()
        }

        fun buildSetGatewaySoap(gatewayIp: String): String = """
            <tds:SetNetworkDefaultGateway>
              <tds:IPv4Address>${xmlEscape(gatewayIp.trim())}</tds:IPv4Address>
            </tds:SetNetworkDefaultGateway>
        """.trimIndent()

        fun buildSetDnsSoap(dnsIp: String): String = """
            <tds:SetDNS>
              <tds:FromDHCP>false</tds:FromDHCP>
              <tds:DNSManual>
                <tt:Type>IPv4</tt:Type>
                <tt:IPv4Address>${xmlEscape(dnsIp.trim())}</tt:IPv4Address>
              </tds:DNSManual>
            </tds:SetDNS>
        """.trimIndent()

        fun parseXmlTagValue(xml: String, localName: String): String? {
            if (xml.isBlank()) return null
            val regex = Regex(
                """<(?:[A-Za-z0-9_]+:)?$localName(?:\s[^>]*)?>([^<]*)</(?:[A-Za-z0-9_]+:)?$localName>""",
                RegexOption.IGNORE_CASE
            )
            return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

        fun extractXmlBlock(xml: String, localName: String): String? {
            if (xml.isBlank()) return null
            val regex = Regex(
                """<(?:[A-Za-z0-9_]+:)?$localName(?:\s[^>]*)?>([\s\S]*?)</(?:[A-Za-z0-9_]+:)?$localName>""",
                RegexOption.IGNORE_CASE
            )
            return regex.find(xml)?.groupValues?.getOrNull(1)
        }

        fun parseNetworkInterfaceToken(xml: String): String? {
            if (xml.isBlank()) return null
            val regex = Regex(
                """<(?:[A-Za-z0-9_]+:)?NetworkInterfaces[^>]*\btoken="([^"]+)"""",
                RegexOption.IGNORE_CASE
            )
            return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

        fun parseSoapFaultReason(xml: String): String? {
            if (!xml.contains("Fault", ignoreCase = true)) return null
            return parseXmlTagValue(xml, "Text")
                ?: parseXmlTagValue(xml, "faultstring")
                ?: parseXmlTagValue(xml, "Reason")
        }

        private fun formatUtcIso(timeMs: Long): String {
            return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(java.util.Date(timeMs))
        }
    }
}
