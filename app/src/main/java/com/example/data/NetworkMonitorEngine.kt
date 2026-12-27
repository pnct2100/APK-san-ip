package com.example.data

import android.net.Network
import com.example.model.BrandPortReference
import com.example.model.DnsLookupResult
import com.example.model.PingSample
import com.example.model.RtspProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

class NetworkMonitorEngine(
    private val lanNetworkProvider: () -> Network? = { null }
) {

    private fun isPrivateLanTarget(host: String): Boolean {
        if (host.startsWith("192.168.") || host.startsWith("10.")) return true
        if (host.startsWith("172.")) {
            val second = host.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
    }

    private fun bindIfLanTarget(socket: Socket, host: String) {
        if (isPrivateLanTarget(host)) {
            runCatching { lanNetworkProvider()?.bindSocket(socket) }
        }
    }

    suspend fun pingOnce(host: String, sequence: Int): PingSample = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val now = System.currentTimeMillis()
        if (cleanHost.isBlank()) {
            return@withContext PingSample(sequence, null, now, false)
        }

        // Try TCP connect (or TCP RST / ECONNREFUSED) on common infrastructure ports
        val probePorts = listOf(80, 443, 554, 53, 8000, 37777)
        for (port in probePorts) {
            val start = System.nanoTime()
            val alive = try {
                Socket().use { socket ->
                    bindIfLanTarget(socket, cleanHost)
                    socket.connect(InetSocketAddress(cleanHost, port), 1200)
                }
                true
            } catch (e: ConnectException) {
                val msg = e.message.orEmpty().uppercase()
                msg.contains("ECONNREFUSED") || msg.contains("CONNECTION REFUSED")
            } catch (_: Exception) {
                false
            }
            if (alive) {
                val rtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
                return@withContext PingSample(sequence, rtt, now, true)
            }
        }

        // Fallback to /system/bin/ping or InetAddress.isReachable
        val pingStart = System.nanoTime()
        val icmpOk = runCatching {
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", cleanHost)
                .redirectErrorStream(true)
                .start()
            val exited = proc.waitFor(1400, TimeUnit.MILLISECONDS)
            if (!exited) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        }.getOrDefault(false)
        if (icmpOk) {
            val rtt = ((System.nanoTime() - pingStart) / 1_000_000).coerceAtLeast(1L)
            return@withContext PingSample(sequence, rtt, now, true)
        }

        return@withContext try {
            val start = System.nanoTime()
            val addr = InetAddress.getByName(cleanHost)
            val ok = addr.isReachable(1200)
            val rtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
            if (ok) {
                PingSample(sequence, rtt, now, true)
            } else {
                PingSample(sequence, null, now, false)
            }
        } catch (_: Exception) {
            PingSample(sequence, null, now, false)
        }
    }

    suspend fun probeRtsp(ip: String, port: Int, rtspUrl: String): RtspProbeResult = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return@withContext RtspProbeResult(
                isReachable = false,
                statusLine = "Chưa nhập IP",
                messageVi = "Vui lòng nhập địa chỉ IP của camera hoặc đầu ghi."
            )
        }
        if (port !in 1..65535) {
            return@withContext RtspProbeResult(
                isReachable = false,
                statusLine = "Cổng không hợp lệ",
                messageVi = "Vui lòng nhập cổng RTSP từ 1 đến 65535 (mặc định 554)."
            )
        }

        try {
            val start = System.nanoTime()
            Socket().use { socket ->
                bindIfLanTarget(socket, cleanIp)
                socket.connect(InetSocketAddress(cleanIp, port), 2500)
                socket.soTimeout = 2500
                val rtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)

                val request = "OPTIONS $rtspUrl RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: TechNetField/1.0\r\n\r\n"
                socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
                socket.getOutputStream().flush()

                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val statusLine = reader.readLine() ?: "TCP mở (không phản hồi RTSP)"
                var serverHeader: String? = null
                repeat(8) {
                    val line = reader.readLine() ?: return@repeat
                    if (line.isBlank()) return@repeat
                    if (line.startsWith("Server:", ignoreCase = true)) {
                        serverHeader = line.substringAfter(":").trim()
                    }
                }

                val message = when {
                    "200" in statusLine -> "Luồng RTSP phản hồi 200 OK — Sẵn sàng phát video!"
                    "401" in statusLine -> "Cổng RTSP hoạt động (401 Yêu cầu xác thực user/pass)."
                    "404" in statusLine -> "Kết nối được RTSP nhưng sai đường dẫn kênh (404)."
                    else -> "Đã kết nối TCP cổng $port ($statusLine)."
                }

                RtspProbeResult(
                    isReachable = true,
                    statusLine = statusLine,
                    serverHeader = serverHeader,
                    rttMs = rtt,
                    messageVi = message
                )
            }
        } catch (e: Exception) {
            RtspProbeResult(
                isReachable = false,
                statusLine = "Không thể kết nối",
                messageVi = "Cổng $port tại $cleanIp không phản hồi (${e.localizedMessage ?: "Timeout"})."
            )
        }
    }

    suspend fun resolveDns(domain: String): DnsLookupResult = withContext(Dispatchers.IO) {
        val clean = domain.trim()
        if (clean.isBlank()) {
            return@withContext DnsLookupResult(domain = clean, error = "Vui lòng nhập tên miền / DDNS")
        }
        try {
            val start = System.nanoTime()
            val addrs = InetAddress.getAllByName(clean).mapNotNull { it.hostAddress }.distinct()
            val ms = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
            DnsLookupResult(domain = clean, resolvedIps = addrs, lookupMs = ms)
        } catch (e: Exception) {
            DnsLookupResult(
                domain = clean,
                error = "Không phân giải được tên miền (${e.localizedMessage ?: "Lỗi DNS"})"
            )
        }
    }

    companion object {
        val brandPortReferences = listOf(
            BrandPortReference(
                brand = "Hikvision / HiLook",
                defaultIp = "192.168.1.64",
                webPort = 80,
                sdkPort = 8000,
                rtspPort = 554,
                defaultUser = "admin",
                noteVi = "Dùng SADP / ONVIF để kích hoạt mật khẩu lần đầu."
            ),
            BrandPortReference(
                brand = "Dahua / KBVision",
                defaultIp = "192.168.1.108",
                webPort = 80,
                sdkPort = 37777,
                rtspPort = 554,
                defaultUser = "admin",
                noteVi = "Cổng 37777 TCP cho SmartPSS / DMSS / KBView."
            ),
            BrandPortReference(
                brand = "Uniview (UNV)",
                defaultIp = "192.168.1.13",
                webPort = 80,
                sdkPort = 80,
                rtspPort = 554,
                defaultUser = "admin",
                noteVi = "Mật khẩu mặc định thường là 123456 trước khi kích hoạt."
            ),
            BrandPortReference(
                brand = "XMeye / NetSurveillance",
                defaultIp = "192.168.1.10",
                webPort = 80,
                sdkPort = 34567,
                rtspPort = 554,
                defaultUser = "admin",
                noteVi = "Cổng 34567 là cổng Media SDK đặc trưng của đầu ghi XM."
            ),
            BrandPortReference(
                brand = "Router ONT (VNPT / Viettel / FPT)",
                defaultIp = "192.168.1.1",
                webPort = 80,
                sdkPort = 443,
                rtspPort = 0,
                defaultUser = "admin",
                noteVi = "Một số modem Huawei ONT dùng 192.168.100.1."
            ),
            BrandPortReference(
                brand = "MikroTik RouterOS",
                defaultIp = "192.168.88.1",
                webPort = 80,
                sdkPort = 8291,
                rtspPort = 0,
                defaultUser = "admin",
                noteVi = "Winbox mặc định dùng cổng 8291, WebFig cổng 80."
            ),
            BrandPortReference(
                brand = "Ruijie / Reyee Mesh AP",
                defaultIp = "192.168.110.1",
                webPort = 80,
                sdkPort = 443,
                rtspPort = 0,
                defaultUser = "admin",
                noteVi = "Cổng quản trị nội bộ thường dùng 192.168.110.1 hoặc 10.44.77.254."
            )
        )
    }
}
