package com.example.data

import android.content.Context
import android.net.Network
import android.net.wifi.WifiManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAKeyGenParameterSpec
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

enum class HikActivationStatus(val labelVi: String) {
    UNKNOWN("Chưa kiểm tra"),
    INACTIVE("Chưa kích hoạt"),
    ACTIVE("Đã kích hoạt")
}

data class HikSadpDevice(
    val ip: String,
    val port: Int = 80,
    val mac: String = "--",
    val serialNumber: String = "--",
    val deviceDescription: String = "Camera / NVR Hikvision",
    val softwareVersion: String = "--",
    val subnetMask: String = "255.255.255.0",
    val gateway: String = "--",
    val dhcpEnabled: Boolean = false,
    val isActivated: Boolean = false
)

data class HikPasswordValidation(
    val isValid: Boolean,
    val charClassesCount: Int,
    val isStrong: Boolean,
    val issuesVi: List<String>
)

data class HikActivationResult(
    val success: Boolean,
    val message: String,
    val status: HikActivationStatus = HikActivationStatus.UNKNOWN
)

data class HikActivationState(
    val ip: String = "192.168.1.64",
    val port: String = "80",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isBusy: Boolean = false,
    val isScanningSadp: Boolean = false,
    val checkedStatus: HikActivationStatus = HikActivationStatus.UNKNOWN,
    val sadpDevices: List<HikSadpDevice> = emptyList(),
    val sadpMessage: String? = null,
    val lastResult: HikActivationResult? = null
)

class HikvisionActivationEngine(
    private val context: Context? = null,
    private val lanNetworkProvider: () -> Network? = { null }
) {
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    private fun buildClient(timeoutSec: Long = 6L): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .writeTimeout(timeoutSec, TimeUnit.SECONDS)
        lanNetworkProvider()?.let { net ->
            builder.socketFactory(net.socketFactory)
        }
        return builder.build()
    }

    suspend fun discoverSadpDevices(timeoutMs: Int = 2200): List<HikSadpDevice> =
        withContext(Dispatchers.IO) {
            val wifiManager = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("ltp_technet_sadp")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            val found = linkedMapOf<String, HikSadpDevice>()
            try {
                val probeXml = buildSadpInquiryXml(UUID.randomUUID().toString().uppercase())
                val probeBytes = probeXml.toByteArray(Charsets.UTF_8)
                val lanNet = lanNetworkProvider()

                DatagramSocket(null).use { socket ->
                    socket.reuseAddress = true
                    socket.broadcast = true
                    socket.bind(InetSocketAddress(0))
                    socket.soTimeout = 450
                    if (lanNet != null) {
                        runCatching { lanNet.bindSocket(socket) }
                    }

                    val multicastAddr = InetAddress.getByName("239.255.255.250")
                    val broadcastAddr = InetAddress.getByName("255.255.255.255")
                    runCatching { socket.send(DatagramPacket(probeBytes, probeBytes.size, multicastAddr, 37020)) }
                    runCatching { socket.send(DatagramPacket(probeBytes, probeBytes.size, broadcastAddr, 37020)) }

                    val buffer = ByteArray(8192)
                    val deadline = System.currentTimeMillis() + timeoutMs
                    while (isActive && System.currentTimeMillis() < deadline) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        try {
                            socket.receive(packet)
                            val xml = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                            val device = parseSadpProbeMatchXml(xml, packet.address?.hostAddress)
                            if (device != null) {
                                val key = if (device.serialNumber != "--") device.serialNumber else "${device.ip}:${device.mac}"
                                found[key] = device
                            }
                        } catch (_: SocketTimeoutException) {
                            // Continue waiting until deadline
                        }
                    }
                }
            } finally {
                runCatching {
                    if (multicastLock?.isHeld == true) multicastLock.release()
                }
            }
            found.values.sortedWith(compareBy<HikSadpDevice> { it.isActivated }.thenBy { it.ip })
        }

    suspend fun checkActivationStatus(rawIp: String, rawPort: Int): HikActivationResult =
        withContext(Dispatchers.IO) {
            val ip = rawIp.trim()
            if (SubnetCalculator.parseIpv4ToLong(ip) == null) {
                return@withContext HikActivationResult(
                    success = false,
                    message = "Địa chỉ IP thiết bị không hợp lệ (ví dụ: 192.168.1.64)."
                )
            }
            if (rawPort !in 1..65535) {
                return@withContext HikActivationResult(
                    success = false,
                    message = "Cổng HTTP phải nằm trong khoảng 1–65535 (mặc định 80)."
                )
            }

            val client = buildClient()
            val endpoints = listOf(
                "http://$ip:$rawPort/SDK/activateStatus",
                "http://$ip:$rawPort/ISAPI/System/activateStatus"
            )

            for (url in endpoints) {
                val res = runCatching {
                    val req = Request.Builder().url(url).get().build()
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        when {
                            resp.code == 401 -> HikActivationStatus.ACTIVE to resp.code
                            resp.isSuccessful -> parseActivateStatusXml(body) to resp.code
                            else -> HikActivationStatus.UNKNOWN to resp.code
                        }
                    }
                }.getOrElse { err ->
                    if (err is CancellationException) throw err
                    return@withContext HikActivationResult(
                        success = false,
                        message = "Không kết nối được tới $ip:$rawPort (${err.localizedMessage ?: "Timeout / khác dải IP"})."
                    )
                }

                when (res.first) {
                    HikActivationStatus.INACTIVE -> return@withContext HikActivationResult(
                        success = true,
                        status = HikActivationStatus.INACTIVE,
                        message = "Thiết bị $ip:$rawPort đang ở trạng thái CHƯA KÍCH HOẠT (mặc định). Bạn có thể đặt mật khẩu admin và kích hoạt ngay."
                    )
                    HikActivationStatus.ACTIVE -> return@withContext HikActivationResult(
                        success = true,
                        status = HikActivationStatus.ACTIVE,
                        message = "Thiết bị $ip:$rawPort ĐÃ KÍCH HOẠT trước đó. Hãy dùng tab Cấu hình nhanh để đổi giờ / IP tĩnh."
                    )
                    HikActivationStatus.UNKNOWN -> Unit
                }
            }

            HikActivationResult(
                success = false,
                status = HikActivationStatus.UNKNOWN,
                message = "Thiết bị $ip:$rawPort không phản hồi chuẩn Hikvision ISAPI (kiểm tra đúng IP, cổng HTTP và hãng thiết bị)."
            )
        }

    suspend fun activateDevice(
        rawIp: String,
        rawPort: Int,
        newPassword: String
    ): HikActivationResult = withContext(Dispatchers.IO) {
        val ip = rawIp.trim()
        if (SubnetCalculator.parseIpv4ToLong(ip) == null) {
            return@withContext HikActivationResult(false, "Địa chỉ IP thiết bị không hợp lệ.")
        }
        if (rawPort !in 1..65535) {
            return@withContext HikActivationResult(false, "Cổng HTTP phải nằm trong khoảng 1–65535.")
        }
        val pwCheck = validateHikPassword(newPassword)
        if (!pwCheck.isValid) {
            return@withContext HikActivationResult(
                success = false,
                message = "Mật khẩu chưa đạt chuẩn Hikvision: ${pwCheck.issuesVi.joinToString("; ")}."
            )
        }

        val statusCheck = checkActivationStatus(ip, rawPort)
        if (statusCheck.status == HikActivationStatus.ACTIVE) {
            return@withContext statusCheck.copy(success = false)
        }

        val client = buildClient(timeoutSec = 8L)

        // 1. Modern Hikvision firmware: RSA-1024 + AES-128-ECB challenge handshake
        val challengeAttempt = runCatching {
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(RSAKeyGenParameterSpec(1024, RSAKeyGenParameterSpec.F4), secureRandom)
            val keyPair = kpg.generateKeyPair()
            val rsaPub = keyPair.public as RSAPublicKey
            val modulus128 = stripToExactLength(rsaPub.modulus.toByteArray(), 128)
            val pubKeyB64 = base64Encode(encodeHex(modulus128).toByteArray(Charsets.US_ASCII))

            val challengeReq = Request.Builder()
                .url("http://$ip:$rawPort/ISAPI/Security/challenge")
                .post(buildChallengeRequestXml(pubKeyB64).toRequestBody(xmlMediaType))
                .build()

            val encryptedChallengeB64 = client.newCall(challengeReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching resp.code to null
                val body = resp.body?.string().orEmpty()
                resp.code to OnvifQuickConfigEngine.parseXmlTagValue(body, "key")
            }

            val code = encryptedChallengeB64.first
            val challengeKeyStr = encryptedChallengeB64.second
            if (code == 404 || code == 405) {
                return@runCatching -1 to null // Signal legacy plaintext fallback
            }
            if (challengeKeyStr.isNullOrBlank()) {
                return@runCatching code to "Thiết bị không trả về mã challenge (HTTP $code)."
            }

            val rawDecoded = base64Decode(challengeKeyStr.trim())
            val rsaCipherBytes = if (rawDecoded.size == 256 && isAsciiHex(rawDecoded)) {
                decodeHex(String(rawDecoded, Charsets.US_ASCII))
            } else {
                rawDecoded
            }

            val rsaCipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            rsaCipher.init(Cipher.DECRYPT_MODE, keyPair.private)
            val decryptedChallengeBytes = rsaCipher.doFinal(rsaCipherBytes)
            val challengeText = String(decryptedChallengeBytes, Charsets.US_ASCII).trim('\u0000', ' ', '\r', '\n')
            val aesKey16Text = challengeText.take(16)
            if (aesKey16Text.length < 16) {
                return@runCatching 0 to "Dữ liệu challenge giải mã quá ngắn."
            }

            val aesKeyBytes = aesKey16Text.toByteArray(Charsets.US_ASCII)
            val plaintext = zeroPad16((aesKey16Text + newPassword).toByteArray(Charsets.UTF_8))
            val aesCipher = Cipher.getInstance("AES/ECB/NoPadding")
            aesCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"))
            val encryptedPw = aesCipher.doFinal(plaintext)
            val encryptedPwB64 = base64Encode(encodeHex(encryptedPw).toByteArray(Charsets.US_ASCII))

            // Send ActivateInfo first; fall back to AdminAccess for firmware variants
            val payloads = listOf(
                buildActivateRequestXml(encryptedPwB64, useAdminAccessTag = false),
                buildActivateRequestXml(encryptedPwB64, useAdminAccessTag = true)
            )
            var lastErr = "Không thể kích hoạt thiết bị."
            for (payload in payloads) {
                val actReq = Request.Builder()
                    .url("http://$ip:$rawPort/ISAPI/System/activate")
                    .put(payload.toRequestBody(xmlMediaType))
                    .build()
                val outcome = client.newCall(actReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val ok = resp.isSuccessful && parseIsapiResponseStatus(body)
                    Triple(ok, resp.code, body)
                }
                if (outcome.first) {
                    return@withContext HikActivationResult(
                        success = true,
                        status = HikActivationStatus.ACTIVE,
                        message = "Kích hoạt thành công thiết bị Hikvision $ip:$rawPort (mã hóa RSA/AES). Tài khoản: admin."
                    )
                }
                lastErr = extractIsapiErrorText(outcome.third, outcome.second)
            }
            0 to lastErr
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            0 to "Lỗi mã hóa / kết nối khi kích hoạt: ${err.localizedMessage ?: "Timeout"}"
        }

        // 2. Legacy firmware fallback (only when challenge endpoint is missing)
        if (challengeAttempt.first == -1) {
            return@withContext runCatching {
                val escapedPw = OnvifQuickConfigEngine.xmlEscape(newPassword)
                val req = Request.Builder()
                    .url("http://$ip:$rawPort/ISAPI/System/activate")
                    .put(buildActivateRequestXml(escapedPw, useAdminAccessTag = false).toRequestBody(xmlMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && parseIsapiResponseStatus(body)) {
                        HikActivationResult(
                            success = true,
                            status = HikActivationStatus.ACTIVE,
                            message = "Kích hoạt thành công thiết bị Hikvision $ip:$rawPort. Tài khoản: admin."
                        )
                    } else {
                        HikActivationResult(
                            success = false,
                            status = statusCheck.status,
                            message = extractIsapiErrorText(body, resp.code)
                        )
                    }
                }
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                HikActivationResult(
                    success = false,
                    message = "Không gửi được lệnh kích hoạt tới $ip:$rawPort: ${err.localizedMessage ?: "Timeout"}"
                )
            }
        }

        HikActivationResult(
            success = false,
            status = statusCheck.status,
            message = challengeAttempt.second ?: "Không thể kích hoạt thiết bị Hikvision."
        )
    }

    companion object {
        private const val HEX_CHARS = "0123456789abcdef"
        private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        fun validateHikPassword(password: String): HikPasswordValidation {
            val issues = mutableListOf<String>()
            if (password.length < 8) issues.add("Tối thiểu 8 ký tự")
            if (password.length > 16) issues.add("Tối đa 16 ký tự")
            if (password.contains("admin", ignoreCase = true)) issues.add("Không được chứa 'admin'")
            if (password.contains(' ')) issues.add("Không được chứa dấu cách")

            val hasUpper = password.any { it in 'A'..'Z' }
            val hasLower = password.any { it in 'a'..'z' }
            val hasDigit = password.any { it in '0'..'9' }
            val hasSpecial = password.any { it !in 'A'..'Z' && it !in 'a'..'z' && it !in '0'..'9' && it != ' ' }
            val classCount = listOf(hasUpper, hasLower, hasDigit, hasSpecial).count { it }
            if (classCount < 2) {
                issues.add("Cần ít nhất 2 nhóm: chữ HOA, thường, số hoặc ký tự đặc biệt")
            }

            return HikPasswordValidation(
                isValid = issues.isEmpty(),
                charClassesCount = classCount,
                isStrong = issues.isEmpty() && classCount >= 3 && password.length >= 10,
                issuesVi = issues
            )
        }

        fun generateStrongPassword(random: SecureRandom = SecureRandom()): String {
            val digits = "23456789"
            val specials = "@#$%&"
            val letters = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
            val sb = StringBuilder("Ltp")
            sb.append(specials[random.nextInt(specials.length)])
            repeat(4) { sb.append(digits[random.nextInt(digits.length)]) }
            repeat(2) { sb.append(letters[random.nextInt(letters.length)]) }
            return sb.toString()
        }

        fun buildSadpInquiryXml(uuid: String): String =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?><Probe><Uuid>$uuid</Uuid><Types>inquiry</Types></Probe>"

        fun buildChallengeRequestXml(base64HexModulus: String): String =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><PublicKey><key>$base64HexModulus</key></PublicKey>"

        fun buildActivateRequestXml(encodedPassword: String, useAdminAccessTag: Boolean = false): String {
            val root = if (useAdminAccessTag) "AdminAccess" else "ActivateInfo"
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><$root><password>$encodedPassword</password></$root>"
        }

        fun parseActivateStatusXml(xml: String): HikActivationStatus {
            val flag = OnvifQuickConfigEngine.parseXmlTagValue(xml, "Activated")?.trim()?.lowercase()
            return when (flag) {
                "false", "0" -> HikActivationStatus.INACTIVE
                "true", "1" -> HikActivationStatus.ACTIVE
                else -> HikActivationStatus.UNKNOWN
            }
        }

        fun parseSadpProbeMatchXml(xml: String, fallbackIp: String? = null): HikSadpDevice? {
            if (!xml.contains("ProbeMatch", ignoreCase = true) &&
                !xml.contains("DeviceSN", ignoreCase = true) &&
                !xml.contains("IPv4Address", ignoreCase = true)
            ) {
                return null
            }
            val ip = OnvifQuickConfigEngine.parseXmlTagValue(xml, "IPv4Address")
                ?.takeIf { SubnetCalculator.parseIpv4ToLong(it) != null }
                ?: fallbackIp?.takeIf { SubnetCalculator.parseIpv4ToLong(it) != null }
                ?: return null
            val httpPort = OnvifQuickConfigEngine.parseXmlTagValue(xml, "HttpPort")?.toIntOrNull()
                ?.takeIf { it in 1..65535 } ?: 80
            val mac = OnvifQuickConfigEngine.parseXmlTagValue(xml, "MAC")?.uppercase() ?: "--"
            val serial = OnvifQuickConfigEngine.parseXmlTagValue(xml, "DeviceSN") ?: "--"
            val desc = OnvifQuickConfigEngine.parseXmlTagValue(xml, "DeviceDescription")
                ?.ifBlank { null } ?: "Camera / NVR Hikvision"
            val version = OnvifQuickConfigEngine.parseXmlTagValue(xml, "SoftwareVersion") ?: "--"
            val mask = OnvifQuickConfigEngine.parseXmlTagValue(xml, "IPv4SubnetMask") ?: "255.255.255.0"
            val gateway = OnvifQuickConfigEngine.parseXmlTagValue(xml, "IPv4Gateway") ?: "--"
            val dhcp = OnvifQuickConfigEngine.parseXmlTagValue(xml, "DHCP")?.equals("true", ignoreCase = true) == true
            val activated = OnvifQuickConfigEngine.parseXmlTagValue(xml, "Activated")
                ?.equals("true", ignoreCase = true) == true

            return HikSadpDevice(
                ip = ip,
                port = httpPort,
                mac = mac,
                serialNumber = serial,
                deviceDescription = desc,
                softwareVersion = version,
                subnetMask = mask,
                gateway = gateway,
                dhcpEnabled = dhcp,
                isActivated = activated
            )
        }

        fun parseIsapiResponseStatus(xml: String): Boolean {
            val statusCode = OnvifQuickConfigEngine.parseXmlTagValue(xml, "statusCode")?.trim()
            val statusString = OnvifQuickConfigEngine.parseXmlTagValue(xml, "statusString")?.trim()
            val statusValue = OnvifQuickConfigEngine.parseXmlTagValue(xml, "statusValue")?.trim()
            if (statusCode == "1" || statusString.equals("OK", ignoreCase = true)) return true
            if (statusValue == "200" || statusValue == "0") return true
            return xml.isBlank()
        }

        private fun extractIsapiErrorText(xml: String, httpCode: Int): String {
            val subStatus = OnvifQuickConfigEngine.parseXmlTagValue(xml, "subStatusCode")
            val statusStr = OnvifQuickConfigEngine.parseXmlTagValue(xml, "statusString")
            val detail = listOfNotNull(statusStr, subStatus).joinToString(" / ")
            return if (detail.isNotBlank()) {
                "Không kích hoạt được (HTTP $httpCode): $detail"
            } else {
                "Không kích hoạt được thiết bị (HTTP $httpCode). Kiểm tra firmware hoặc mật khẩu."
            }
        }

        fun stripToExactLength(bytes: ByteArray, length: Int): ByteArray {
            if (bytes.size == length) return bytes
            if (bytes.size > length) {
                return bytes.copyOfRange(bytes.size - length, bytes.size)
            }
            val padded = ByteArray(length)
            System.arraycopy(bytes, 0, padded, length - bytes.size, bytes.size)
            return padded
        }

        fun zeroPad16(bytes: ByteArray): ByteArray {
            val rem = bytes.size % 16
            if (rem == 0) return bytes
            return bytes.copyOf(bytes.size + (16 - rem))
        }

        fun encodeHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX_CHARS[v ushr 4]
                out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(out)
        }

        fun decodeHex(hex: String): ByteArray {
            val clean = hex.trim()
            require(clean.length % 2 == 0) { "Hex length must be even" }
            return ByteArray(clean.length / 2) { idx ->
                clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }

        private fun isAsciiHex(bytes: ByteArray): Boolean = bytes.all { b ->
            val c = b.toInt().toChar()
            c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
        }

        fun base64Encode(input: ByteArray): String {
            val out = StringBuilder(((input.size + 2) / 3) * 4)
            var i = 0
            while (i < input.size) {
                val b0 = input[i].toInt() and 0xFF
                val b1 = if (i + 1 < input.size) input[i + 1].toInt() and 0xFF else 0
                val b2 = if (i + 2 < input.size) input[i + 2].toInt() and 0xFF else 0
                out.append(BASE64_ALPHABET[b0 ushr 2])
                out.append(BASE64_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
                out.append(if (i + 1 < input.size) BASE64_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
                out.append(if (i + 2 < input.size) BASE64_ALPHABET[b2 and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }

        fun base64Decode(input: String): ByteArray {
            val clean = input.filter { !it.isWhitespace() }
            if (clean.isEmpty()) return ByteArray(0)
            val rev = IntArray(128) { -1 }
            BASE64_ALPHABET.forEachIndexed { idx, ch -> rev[ch.code] = idx }
            val out = ArrayList<Byte>((clean.length * 3) / 4)
            var buffer = 0
            var bits = 0
            for (ch in clean) {
                if (ch == '=') break
                val code = ch.code
                val val6 = if (code in rev.indices) rev[code] else -1
                if (val6 < 0) continue
                buffer = (buffer shl 6) or val6
                bits += 6
                if (bits >= 8) {
                    bits -= 8
                    out.add(((buffer shr bits) and 0xFF).toByte())
                }
            }
            return out.toByteArray()
        }
    }
}
