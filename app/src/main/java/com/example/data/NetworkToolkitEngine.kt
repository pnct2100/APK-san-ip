package com.example.data

import android.net.Network
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class SubnetCalcResult(
    val inputIp: String,
    val cidr: Int,
    val networkAddress: String,
    val broadcastAddress: String,
    val subnetMask: String,
    val wildcardMask: String,
    val firstUsableIp: String,
    val lastUsableIp: String,
    val totalAddresses: Long,
    val usableHosts: Long,
    val ipScopeLabel: String,
    val error: String? = null
)

data class SpeedTestState(
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val currentMbps: Double = 0.0,
    val peakMbps: Double = 0.0,
    val finalMbps: Double? = null,
    val latencyMs: Long? = null,
    val bytesDownloaded: Long = 0L,
    val statusMessage: String = "Sẵn sàng đo tốc độ đường truyền mạng tại công trình",
    val cctvAdvice: String? = null,
    val isError: Boolean = false
)

data class TracerouteHop(
    val ttl: Int,
    val ip: String?,
    val rttMs: Long?,
    val reachedTarget: Boolean = false
)

data class WolResult(
    val success: Boolean,
    val message: String
)

data class Rj45Pin(
    val pin: Int,
    val colorNameVi: String,
    val primaryHex: Long,
    val stripeHex: Long?,
    val signal100M: String,
    val poeNote: String
)

object SubnetCalculator {

    fun calculate(rawIp: String, rawCidr: Int): SubnetCalcResult {
        val cleanIp = rawIp.trim()
        val cidr = rawCidr.coerceIn(0, 32)
        val ipLong = parseIpv4ToLong(cleanIp)
            ?: return SubnetCalcResult(
                inputIp = cleanIp,
                cidr = cidr,
                networkAddress = "--",
                broadcastAddress = "--",
                subnetMask = "--",
                wildcardMask = "--",
                firstUsableIp = "--",
                lastUsableIp = "--",
                totalAddresses = 0L,
                usableHosts = 0L,
                ipScopeLabel = "--",
                error = "Địa chỉ IPv4 không hợp lệ (ví dụ: 192.168.1.10)"
            )

        val maskLong = if (cidr == 0) 0L else (0xFFFFFFFFL shl (32 - cidr)) and 0xFFFFFFFFL
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val networkLong = ipLong and maskLong
        val broadcastLong = networkLong or wildcardLong
        val total = 1L shl (32 - cidr)

        val (firstUsable, lastUsable, usableCount) = when (cidr) {
            32 -> Triple(networkLong, networkLong, 1L)
            31 -> Triple(networkLong, broadcastLong, 2L)
            else -> Triple(networkLong + 1L, broadcastLong - 1L, max(0L, total - 2L))
        }

        return SubnetCalcResult(
            inputIp = cleanIp,
            cidr = cidr,
            networkAddress = longToIpv4(networkLong),
            broadcastAddress = longToIpv4(broadcastLong),
            subnetMask = longToIpv4(maskLong),
            wildcardMask = longToIpv4(wildcardLong),
            firstUsableIp = longToIpv4(firstUsable),
            lastUsableIp = longToIpv4(lastUsable),
            totalAddresses = total,
            usableHosts = usableCount,
            ipScopeLabel = classifyScope(ipLong)
        )
    }

    fun parseIpv4ToLong(ip: String): Long? {
        val parts = ip.split('.')
        if (parts.size != 4) return null
        var result = 0L
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 || !part.all { it.isDigit() }) return null
            val num = part.toIntOrNull() ?: return null
            if (num !in 0..255) return null
            result = (result shl 8) or num.toLong()
        }
        return result
    }

    fun longToIpv4(value: Long): String {
        val a = (value ushr 24) and 0xFF
        val b = (value ushr 16) and 0xFF
        val c = (value ushr 8) and 0xFF
        val d = value and 0xFF
        return "$a.$b.$c.$d"
    }

    private fun classifyScope(ipLong: Long): String {
        val o1 = ((ipLong ushr 24) and 0xFF).toInt()
        val o2 = ((ipLong ushr 16) and 0xFF).toInt()
        return when {
            o1 == 10 -> "IP Nội bộ (Class A)"
            o1 == 172 && o2 in 16..31 -> "IP Nội bộ (Class B)"
            o1 == 192 && o2 == 168 -> "IP Nội bộ (Class C)"
            o1 == 127 -> "Loopback (Localhost)"
            o1 == 169 && o2 == 254 -> "Link-Local (APIPA)"
            o1 in 224..239 -> "Multicast (ONVIF/mDNS)"
            else -> "IP Công cộng (WAN)"
        }
    }
}

object WakeOnLan {

    fun parseMacBytes(rawMac: String): ByteArray? {
        val hex = rawMac.trim().uppercase().replace(":", "").replace("-", "").replace(".", "")
        if (hex.length != 12 || !hex.all { it in '0'..'9' || it in 'A'..'F' }) return null
        return ByteArray(6) { idx ->
            hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    fun buildMagicPacket(macBytes: ByteArray): ByteArray {
        require(macBytes.size == 6) { "MAC address must be 6 bytes" }
        val packet = ByteArray(102)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (rep in 0 until 16) {
            System.arraycopy(macBytes, 0, packet, 6 + rep * 6, 6)
        }
        return packet
    }

    suspend fun send(
        rawMac: String,
        broadcastIp: String = "255.255.255.255",
        lanNetwork: Network? = null,
        localIp: String? = null
    ): WolResult = withContext(Dispatchers.IO) {
        val macBytes = parseMacBytes(rawMac)
            ?: return@withContext WolResult(false, "Địa chỉ MAC không hợp lệ (ví dụ: AA:BB:CC:DD:EE:FF).")

        val targetIp = broadcastIp.trim().ifBlank { "255.255.255.255" }
        if (SubnetCalculator.parseIpv4ToLong(targetIp) == null) {
            return@withContext WolResult(false, "Địa chỉ Broadcast không hợp lệ (ví dụ: 192.168.1.255).")
        }

        val magic = buildMagicPacket(macBytes)
        runCatching {
            val destAddr = InetAddress.getByName(targetIp)
            val fallbackAddr = InetAddress.getByName("255.255.255.255")
            DatagramSocket().use { socket ->
                val bound = if (lanNetwork != null) {
                    runCatching { lanNetwork.bindSocket(socket); true }.getOrDefault(false)
                } else false
                if (!bound && !localIp.isNullOrBlank() && localIp.count { it == '.' } == 3) {
                    runCatching { socket.bind(InetSocketAddress(InetAddress.getByName(localIp), 0)) }
                }
                socket.broadcast = true
                // Send on both standard WoL ports (9 and 7) to directed subnet + global broadcast
                listOf(9, 7).forEach { port ->
                    socket.send(DatagramPacket(magic, magic.size, destAddr, port))
                    if (targetIp != "255.255.255.255") {
                        runCatching { socket.send(DatagramPacket(magic, magic.size, fallbackAddr, port)) }
                    }
                }
            }
            WolResult(true, "Đã gửi gói tin Wake-on-LAN tới ${rawMac.trim().uppercase()} ($targetIp).")
        }.getOrElse { err ->
            WolResult(false, "Không gửi được gói tin WoL: ${err.localizedMessage ?: "Lỗi mạng LAN"}")
        }
    }
}

class SpeedTestEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun runDownloadTest(
        onUpdate: (SpeedTestState) -> Unit
    ): SpeedTestState = withContext(Dispatchers.IO) {
        onUpdate(
            SpeedTestState(
                isRunning = true,
                progress = 0.05f,
                statusMessage = "Đang đo độ trễ (TTFB) tới máy chủ kiểm tra..."
            )
        )

        val targetBytes = 4_000_000L
        val testUrl = "https://speed.cloudflare.com/__down?bytes=$targetBytes"
        val startNs = System.nanoTime()

        return@withContext runCatching {
            val req = Request.Builder()
                .url(testUrl)
                .header("Cache-Control", "no-store")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching SpeedTestState(
                        isRunning = false,
                        progress = 0f,
                        isError = true,
                        statusMessage = "Máy chủ đo tốc độ phản hồi lỗi (HTTP ${resp.code}). Kiểm tra Internet."
                    )
                }

                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val body = resp.body ?: return@runCatching SpeedTestState(
                    isRunning = false,
                    progress = 0f,
                    isError = true,
                    statusMessage = "Không nhận được dữ liệu kiểm tra từ máy chủ."
                )

                val streamStartNs = System.nanoTime()
                val buffer = ByteArray(16 * 1024)
                var totalRead = 0L
                var peakMbps = 0.0
                var lastEmitMs = 0L

                body.byteStream().use { input ->
                    while (isActive) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalRead += read
                        val elapsedSec = ((System.nanoTime() - streamStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                        val mbps = (totalRead * 8.0) / (elapsedSec * 1_000_000.0)
                        if (mbps > peakMbps) peakMbps = mbps

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs > 120L) {
                            lastEmitMs = nowMs
                            val progress = (0.1f + (totalRead.toFloat() / targetBytes) * 0.9f).coerceIn(0.1f, 0.98f)
                            onUpdate(
                                SpeedTestState(
                                    isRunning = true,
                                    progress = progress,
                                    currentMbps = mbps,
                                    peakMbps = peakMbps,
                                    latencyMs = latencyMs,
                                    bytesDownloaded = totalRead,
                                    statusMessage = "Đang tải dữ liệu kiểm tra (${totalRead / 1024} KB)..."
                                )
                            )
                        }
                    }
                }

                val totalElapsedSec = ((System.nanoTime() - streamStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                val finalMbps = (totalRead * 8.0) / (totalElapsedSec * 1_000_000.0)
                val advice = evaluateCctvBandwidth(finalMbps)
                SpeedTestState(
                    isRunning = false,
                    progress = 1f,
                    currentMbps = finalMbps,
                    peakMbps = peakMbps.coerceAtLeast(finalMbps),
                    finalMbps = finalMbps,
                    latencyMs = latencyMs,
                    bytesDownloaded = totalRead,
                    statusMessage = "Hoàn tất đo tốc độ (${totalRead / 1024} KB) • Độ trễ TTFB: ${latencyMs} ms",
                    cctvAdvice = advice,
                    isError = false
                )
            }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            SpeedTestState(
                isRunning = false,
                progress = 0f,
                isError = true,
                statusMessage = "Không thể đo tốc độ (mất Internet hoặc bị chặn): ${err.localizedMessage ?: "Timeout"}"
            )
        }
    }

    companion object {
        fun evaluateCctvBandwidth(mbps: Double): String = when {
            mbps >= 50.0 -> "Rất tốt: Đủ xem đồng thời 8+ camera 2K/4K và backup cloud mượt mà."
            mbps >= 20.0 -> "Tốt: Đủ xem ổn định 4–8 camera Full HD / 2K từ xa."
            mbps >= 8.0 -> "Khá: Đủ xem 2–4 camera luồng phụ (Sub-stream) hoặc 1–2 luồng chính."
            else -> "Yếu: Nên giảm bitrate / dùng luồng phụ (Sub-stream H.265) khi xem qua mạng."
        }
    }
}

class TracerouteEngine {
    suspend fun runTraceroute(
        targetHost: String,
        maxHops: Int = 15,
        onHop: (TracerouteHop) -> Unit
    ): List<TracerouteHop> = withContext(Dispatchers.IO) {
        val cleanHost = targetHost.trim()
        if (cleanHost.isBlank()) return@withContext emptyList()

        val targetIp = runCatching {
            InetAddress.getByName(cleanHost).hostAddress
        }.getOrNull()

        val hops = mutableListOf<TracerouteHop>()
        var consecutiveTimeouts = 0

        for (ttl in 1..maxHops.coerceIn(1, 25)) {
            if (!isActive) break
            val hop = pingWithTtl(cleanHost, ttl, targetIp)
            hops.add(hop)
            onHop(hop)

            if (hop.reachedTarget) break
            if (hop.ip == null) {
                consecutiveTimeouts++
                if (consecutiveTimeouts >= 4) break
            } else {
                consecutiveTimeouts = 0
            }
        }
        hops
    }

    private fun pingWithTtl(host: String, ttl: Int, targetIp: String?): TracerouteHop {
        val startNs = System.nanoTime()
        return runCatching {
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-t", ttl.toString(), "-W", "1", host)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().use { it.readText() }
            val exited = proc.waitFor(2000, TimeUnit.MILLISECONDS)
            if (!exited) {
                proc.destroyForcibly()
                return@runCatching TracerouteHop(ttl = ttl, ip = null, rttMs = null)
            }
            val parsed = parsePingTtlOutput(output, ttl, targetIp)
            val fallbackRtt = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            if (parsed.ip != null && parsed.rttMs == null) {
                parsed.copy(rttMs = fallbackRtt)
            } else {
                parsed
            }
        }.getOrElse {
            TracerouteHop(ttl = ttl, ip = null, rttMs = null)
        }
    }

    companion object {
        fun parsePingTtlOutput(output: String, ttl: Int, targetIp: String? = null): TracerouteHop {
            val fromIp = Regex("From\\s+([0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+)", RegexOption.IGNORE_CASE)
                .find(output)?.groupValues?.getOrNull(1)
            val replyIp = Regex("bytes from\\s+(?:[^(\\s]+\\s*\\()?([0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+)", RegexOption.IGNORE_CASE)
                .find(output)?.groupValues?.getOrNull(1)
            val timeMs = Regex("time[=<]([0-9]+(?:\\.[0-9]+)?)\\s*ms", RegexOption.IGNORE_CASE)
                .find(output)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toLong()?.coerceAtLeast(1L)

            return when {
                replyIp != null -> TracerouteHop(ttl = ttl, ip = replyIp, rttMs = timeMs, reachedTarget = true)
                fromIp != null -> TracerouteHop(
                    ttl = ttl,
                    ip = fromIp,
                    rttMs = timeMs,
                    reachedTarget = targetIp != null && fromIp == targetIp
                )
                else -> TracerouteHop(ttl = ttl, ip = null, rttMs = null, reachedTarget = false)
            }
        }
    }
}

object Rj45PinoutReference {
    val t568B: List<Rj45Pin> = listOf(
        Rj45Pin(1, "Trắng Cam", 0xFFF97316, 0xFFFFFFFF, "TX+", "Dữ liệu +"),
        Rj45Pin(2, "Cam", 0xFFF97316, null, "TX-", "Dữ liệu -"),
        Rj45Pin(3, "Trắng Xanh lá", 0xFF22C55E, 0xFFFFFFFF, "RX+", "Dữ liệu +"),
        Rj45Pin(4, "Xanh dương", 0xFF2563EB, null, "Không dùng (GigE)", "PoE + (Mode B)"),
        Rj45Pin(5, "Trắng Xanh dương", 0xFF2563EB, 0xFFFFFFFF, "Không dùng (GigE)", "PoE + (Mode B)"),
        Rj45Pin(6, "Xanh lá", 0xFF22C55E, null, "RX-", "Dữ liệu -"),
        Rj45Pin(7, "Trắng Nâu", 0xFF92400E, 0xFFFFFFFF, "Không dùng (GigE)", "PoE - (Mode B)"),
        Rj45Pin(8, "Nâu", 0xFF92400E, null, "Không dùng (GigE)", "PoE - (Mode B)")
    )

    val t568A: List<Rj45Pin> = listOf(
        Rj45Pin(1, "Trắng Xanh lá", 0xFF22C55E, 0xFFFFFFFF, "TX+", "Dữ liệu +"),
        Rj45Pin(2, "Xanh lá", 0xFF22C55E, null, "TX-", "Dữ liệu -"),
        Rj45Pin(3, "Trắng Cam", 0xFFF97316, 0xFFFFFFFF, "RX+", "Dữ liệu +"),
        Rj45Pin(4, "Xanh dương", 0xFF2563EB, null, "Không dùng (GigE)", "PoE + (Mode B)"),
        Rj45Pin(5, "Trắng Xanh dương", 0xFF2563EB, 0xFFFFFFFF, "Không dùng (GigE)", "PoE + (Mode B)"),
        Rj45Pin(6, "Cam", 0xFFF97316, null, "RX-", "Dữ liệu -"),
        Rj45Pin(7, "Trắng Nâu", 0xFF92400E, 0xFFFFFFFF, "Không dùng (GigE)", "PoE - (Mode B)"),
        Rj45Pin(8, "Nâu", 0xFF92400E, null, "Không dùng (GigE)", "PoE - (Mode B)")
    )
}
