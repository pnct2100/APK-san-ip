package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ActiveNetworkInfo
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.model.PortInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LanScannerEngine(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    fun hasWifiLocationPermission(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val nearbyGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
        return fineGranted || nearbyGranted
    }

    fun hasLocalNetworkPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 37) {
            ContextCompat.checkSelfPermission(
                context, "android.permission.ACCESS_LOCAL_NETWORK"
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Finds the active Wi-Fi or Ethernet [Network] even when cellular (4G/5G) is the system's
     * default activeNetwork (common on customer sites with no internet or Dual-Channel acceleration).
     */
    @Suppress("DEPRECATION")
    fun findLanNetwork(): Network? {
        val allNetworks = runCatching { connectivityManager.allNetworks }.getOrDefault(emptyArray())
        val wifiNet = allNetworks.firstOrNull { net ->
            val caps = connectivityManager.getNetworkCapabilities(net) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                connectivityManager.getLinkProperties(net)?.linkAddresses?.any {
                    it.address is Inet4Address && !it.address.isLoopbackAddress
                } == true
        } ?: allNetworks.firstOrNull { net ->
            connectivityManager.getNetworkCapabilities(net)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (wifiNet != null) return wifiNet

        return allNetworks.firstOrNull { net ->
            connectivityManager.getNetworkCapabilities(net)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        }
    }

    @Suppress("DEPRECATION")
    fun getActiveNetworkInfo(existingWanIp: String? = null): ActiveNetworkInfo {
        val lanNet = findLanNetwork()
        val targetNet = lanNet ?: connectivityManager.activeNetwork
        val caps = targetNet?.let { connectivityManager.getNetworkCapabilities(it) }
        val linkProps: LinkProperties? = targetNet?.let { connectivityManager.getLinkProperties(it) }

        var isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true

        var localIp = "--"
        var prefixLen = 24
        var interfaceName = linkProps?.interfaceName ?: "--"

        if (linkProps != null && (isWifi || isEthernet)) {
            for (linkAddr in linkProps.linkAddresses) {
                val addr = linkAddr.address
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    localIp = addr.hostAddress ?: "--"
                    prefixLen = linkAddr.prefixLength
                    break
                }
            }
        }

        // Fallback for local Wi-Fi Hotspot / tethering / custom LAN interfaces when activeNetwork is cellular
        if (localIp == "--") {
            val localIfaceAddr = findLocalLanInterfaceAddress()
            if (localIfaceAddr != null) {
                localIp = localIfaceAddr.first
                prefixLen = localIfaceAddr.second
                interfaceName = localIfaceAddr.third
                if (interfaceName.startsWith("wlan") || interfaceName.startsWith("ap") || interfaceName.startsWith("swlan")) {
                    isWifi = true
                }
            }
        }

        if (targetNet == null && localIp == "--") {
            return ActiveNetworkInfo(
                isConnected = false,
                locationPermissionMissing = !hasWifiLocationPermission(),
                localNetworkPermissionMissing = !hasLocalNetworkPermission()
            )
        }

        val gatewayIp = if (isWifi || isEthernet) {
            linkProps?.routes
                ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway?.hostAddress
                ?: deriveDefaultGateway(localIp)
        } else if (localIp != "--") {
            deriveDefaultGateway(localIp)
        } else {
            "--"
        }

        val dnsServers = linkProps?.dnsServers
            ?.filterIsInstance<Inet4Address>()
            ?.mapNotNull { it.hostAddress }
            ?: emptyList()

        val subnetPrefix = if (localIp.count { it == '.' } == 3) {
            localIp.substringBeforeLast('.')
        } else {
            "192.168.1"
        }

        val wifiInfo: WifiInfo? = if (isWifi) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (caps?.transportInfo as? WifiInfo) ?: wifiManager.connectionInfo
            } else {
                wifiManager.connectionInfo
            }
        } else null

        val rawSsid = wifiInfo?.ssid?.removeSurrounding("\"")
        val cleanSsid = when {
            !isWifi && isEthernet -> "Mạng dây (Ethernet)"
            !isWifi && localIp != "--" -> "Hotspot / LAN ($interfaceName)"
            !isWifi -> "Mạng di động (4G/5G)"
            rawSsid == null || rawSsid == "<unknown ssid>" -> {
                if (hasWifiLocationPermission()) "WiFi đã kết nối" else "Cần cấp quyền Vị trí để xem SSID"
            }
            else -> rawSsid
        }

        val freq = wifiInfo?.frequency ?: 0
        return ActiveNetworkInfo(
            isConnected = isWifi || isEthernet || localIp != "--" || caps != null,
            isWifi = isWifi,
            ssid = cleanSsid,
            bssid = wifiInfo?.bssid ?: "--",
            localIp = localIp,
            subnetMask = prefixToMask(prefixLen),
            subnetPrefix = subnetPrefix,
            gatewayIp = gatewayIp,
            dnsServers = dnsServers,
            rssiDbm = wifiInfo?.rssi ?: -127,
            linkSpeedMbps = wifiInfo?.linkSpeed ?: 0,
            frequencyMhz = freq,
            channel = frequencyToChannel(freq),
            interfaceName = interfaceName,
            wanIp = existingWanIp,
            locationPermissionMissing = !hasWifiLocationPermission(),
            localNetworkPermissionMissing = !hasLocalNetworkPermission()
        )
    }

    private fun findLocalLanInterfaceAddress(): Triple<String, Int, String>? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.orEmpty().lowercase()
                if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp")) continue
                for (ifaceAddr in iface.interfaceAddresses) {
                    val addr = ifaceAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val prefix = ifaceAddr.networkPrefixLength.toInt().coerceIn(8, 30)
                        return Triple(ip, prefix, iface.name)
                    }
                }
            }
            null
        }.getOrNull()
    }

    suspend fun fetchPublicWanIp(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("https://api.ipify.org").build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string()?.trim()?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }

    private data class OnvifHit(val ip: String, val xAddrs: String?, val vendorHint: String?)

    private suspend fun discoverOnvifMulticast(
        lanNetwork: Network?,
        netInterface: NetworkInterface?,
        subnetPrefix: String
    ): Map<String, OnvifHit> = withContext(Dispatchers.IO) {
        val hits = mutableMapOf<String, OnvifHit>()
        var multicastLock: WifiManager.MulticastLock? = null
        try {
            multicastLock = wifiManager.createMulticastLock("technet_onvif_lock").apply {
                setReferenceCounted(true)
                acquire()
            }
            val msgId = "uuid:${UUID.randomUUID()}"
            val probeXml = """
                <?xml version="1.0" encoding="utf-8"?>
                <Envelope xmlns:dn="http://www.onvif.org/ver10/network/wsdl" xmlns="http://www.w3.org/2003/05/soap-envelope">
                  <Header>
                    <wsa:MessageID xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">$msgId</wsa:MessageID>
                    <wsa:To xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">urn:schemas-xmlsoap-org:ws:2005:04:discovery</wsa:To>
                    <wsa:Action xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</wsa:Action>
                  </Header>
                  <Body>
                    <Probe xmlns="http://schemas.xmlsoap.org/ws/2005/04/discovery">
                      <Types>dn:NetworkVideoTransmitter</Types>
                    </Probe>
                  </Body>
                </Envelope>
            """.trimIndent().toByteArray(Charsets.UTF_8)

            MulticastSocket().use { socket ->
                runCatching { lanNetwork?.bindSocket(socket) }
                if (netInterface != null) {
                    runCatching { socket.networkInterface = netInterface }
                }
                socket.broadcast = true
                socket.timeToLive = 4
                socket.soTimeout = 300
                val group = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(probeXml, probeXml.size, group, 3702))
                // Also send directed subnet broadcast for cameras that ignore multicast on some switches
                runCatching {
                    val bcast = InetAddress.getByName("$subnetPrefix.255")
                    socket.send(DatagramPacket(probeXml, probeXml.size, bcast, 3702))
                }

                val buffer = ByteArray(8192)
                val endTime = System.currentTimeMillis() + 1400L
                while (System.currentTimeMillis() < endTime && isActive) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val senderIp = packet.address.hostAddress ?: continue
                        val payload = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val xAddr = Regex("<[^:>]*:?XAddrs>([^<]+)</", RegexOption.IGNORE_CASE)
                            .find(payload)?.groupValues?.getOrNull(1)?.trim()
                        val vendor = detectVendorFromText(payload) ?: "ONVIF Device"
                        hits[senderIp] = OnvifHit(senderIp, xAddr, vendor)
                    } catch (_: Exception) {
                        // Receive timeout window tick
                    }
                }
            }
        } catch (_: Exception) {
            // Multicast unavailable on cellular / restricted network
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
        hits
    }

    private sealed interface TcpProbeResult {
        data class Open(val rttMs: Long) : TcpProbeResult
        data class RefusedAlive(val rttMs: Long) : TcpProbeResult
        data object Unreachable : TcpProbeResult
    }

    suspend fun scanSubnet(
        subnetPrefix: String,
        gatewayIp: String,
        localIp: String,
        interfaceName: String? = null,
        onProgress: (Float, String) -> Unit,
        onResultsUpdated: (List<DiscoveredDevice>) -> Unit
    ): List<DiscoveredDevice> = withContext(Dispatchers.IO) {
        val cleanPrefix = normalizeSubnetPrefix(subnetPrefix) ?: return@withContext emptyList()
        val lanNetwork = findLanNetwork()
        val netInterface = resolveNetworkInterface(interfaceName, localIp)
        val localBindAddress = runCatching {
            if (localIp.count { it == '.' } == 3) InetAddress.getByName(localIp) else null
        }.getOrNull()

        onProgress(0.05f, "Đang gửi gói tin ONVIF WS-Discovery trên $cleanPrefix.0/24...")
        val onvifHits = discoverOnvifMulticast(lanNetwork, netInterface, cleanPrefix)

        val discoveredMap = java.util.concurrent.ConcurrentHashMap<String, DiscoveredDevice>()
        val completedCount = AtomicInteger(0)
        val totalHosts = 254
        // 12 hosts x 5 ports = max 60 sockets concurrent, fitting cleanly inside Dispatchers.IO (64 threads)
        val semaphore = Semaphore(12)

        val livenessPorts = listOf(
            80 to 850,
            554 to 800,
            443 to 750,
            8000 to 750,
            37777 to 750
        )
        val fullScanPorts = listOf(
            80 to "HTTP",
            443 to "HTTPS",
            554 to "RTSP",
            8000 to "Hikvision SDK",
            37777 to "Dahua/KB SDK",
            34567 to "XMeye SDK",
            8899 to "ONVIF",
            8080 to "Web Alt",
            22 to "SSH",
            23 to "Telnet",
            5000 to "NAS/UPnP"
        )

        coroutineScope {
            val jobs = (1..totalHosts).map { host ->
                async {
                    semaphore.withPermit {
                        if (!isActive) return@withPermit
                        val ip = "$cleanPrefix.$host"
                        val onvif = onvifHits[ip]
                        val isGateway = ip == gatewayIp
                        val isPhone = ip == localIp

                        val openPortMap = mutableMapOf<Int, PortInfo>()
                        var isAlive = onvif != null || isGateway || isPhone
                        var bestRtt = Long.MAX_VALUE

                        // Stage 1: Probe primary HTTP/CCTV ports in parallel per host
                        val stage1Results = livenessPorts.map { (port, timeout) ->
                            async {
                                port to probeTcpLiveness(
                                    ip = ip,
                                    port = port,
                                    timeoutMs = timeout,
                                    lanNetwork = lanNetwork,
                                    localBindAddress = localBindAddress
                                )
                            }
                        }.awaitAll()

                        for ((port, result) in stage1Results) {
                            when (result) {
                                is TcpProbeResult.Open -> {
                                    isAlive = true
                                    val label = fullScanPorts.firstOrNull { it.first == port }?.second ?: "TCP"
                                    openPortMap[port] = PortInfo(port, label, true)
                                    if (result.rttMs < bestRtt) bestRtt = result.rttMs
                                }
                                is TcpProbeResult.RefusedAlive -> {
                                    isAlive = true
                                    if (result.rttMs < bestRtt) bestRtt = result.rttMs
                                }
                                TcpProbeResult.Unreachable -> Unit
                            }
                        }

                        // Stage 1b: If TCP SYN dropped (e.g. firewall), check interface-bound reachability & ICMP ping
                        if (!isAlive) {
                            val start = System.nanoTime()
                            val reachable = runCatching {
                                val addr = InetAddress.getByName(ip)
                                if (netInterface != null) {
                                    addr.isReachable(netInterface, 0, 300)
                                } else {
                                    addr.isReachable(300)
                                }
                            }.getOrDefault(false)

                            if (reachable) {
                                isAlive = true
                                bestRtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
                            } else if (icmpPingOnce(ip, netInterface?.name ?: interfaceName)) {
                                isAlive = true
                                bestRtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
                            }
                        }

                        // Stage 2: Enrich confirmed alive hosts with all CCTV/Network service ports & HTTP banner/title
                        if (isAlive) {
                            val remainingPorts = fullScanPorts.filter { (port, _) -> port !in openPortMap }
                            val stage2Results = remainingPorts.map { (port, name) ->
                                async {
                                    val rtt = probeTcpPort(
                                        ip = ip,
                                        port = port,
                                        timeoutMs = 500,
                                        lanNetwork = lanNetwork,
                                        localBindAddress = localBindAddress
                                    )
                                    if (rtt >= 0) PortInfo(port, name, true) to rtt else null
                                }
                            }.awaitAll().filterNotNull()

                            for ((portInfo, rtt) in stage2Results) {
                                openPortMap[portInfo.port] = portInfo
                                if (rtt < bestRtt) bestRtt = rtt
                            }

                            val openPorts = openPortMap.values.sortedBy { it.port }

                            val httpInfo = when {
                                openPorts.any { it.port == 80 } -> fetchHttpFingerprint(ip, 80, lanNetwork, localBindAddress)
                                openPorts.any { it.port == 8080 } -> fetchHttpFingerprint(ip, 8080, lanNetwork, localBindAddress)
                                else -> null
                            }

                            val hostname = runCatching {
                                val addr = InetAddress.getByName(ip)
                                val hostName = addr.canonicalHostName
                                if (hostName != ip) hostName else null
                            }.getOrNull()

                            val combinedHints = listOfNotNull(
                                onvif?.vendorHint,
                                httpInfo?.serverOrTitle,
                                httpInfo?.bodySnippet,
                                hostname
                            ).joinToString(" ")
                            val vendor = detectVendorFromText(combinedHints) ?: onvif?.vendorHint
                            val category = classifyDevice(openPorts.map { it.port }, isGateway, onvif != null, combinedHints)

                            val device = DiscoveredDevice(
                                ip = ip,
                                hostname = hostname,
                                vendorHint = vendor,
                                category = category,
                                openPorts = openPorts,
                                rttMs = if (bestRtt == Long.MAX_VALUE) 1L else bestRtt.coerceAtLeast(1L),
                                onvifUrl = onvif?.xAddrs,
                                httpTitle = httpInfo?.serverOrTitle,
                                isGateway = isGateway,
                                isThisPhone = isPhone
                            )
                            discoveredMap[ip] = device
                            onResultsUpdated(sortDevices(discoveredMap.values.toList()))
                        }

                        val done = completedCount.incrementAndGet()
                        if (done % 8 == 0 || done == totalHosts) {
                            val progress = 0.08f + (done.toFloat() / totalHosts) * 0.90f
                            onProgress(progress, "Đang quét $cleanPrefix.1–254 ($done/$totalHosts) • ${discoveredMap.size} thiết bị")
                        }
                    }
                }
            }
            jobs.awaitAll()
        }

        // Stage 3: Read kernel ARP/neighbor MAC table to both attach MAC OUIs and catch silent Layer-2 hosts
        val neighborMacs = readLanNeighborMacs(cleanPrefix, netInterface?.name ?: interfaceName)

        // Attach MAC addresses & enrich brand/category for Stage 1+2 discovered devices
        for ((ip, existing) in discoveredMap.entries) {
            val mac = existing.macAddress ?: neighborMacs[ip]?.takeIf { it.isNotBlank() }
            if (mac != null) {
                val resolvedVendor = existing.vendorHint
                    ?: DeviceBrandRegistry.lookupBrandByMac(mac)?.displayName
                val enrichedCategory = if (existing.category == DeviceCategory.UNKNOWN || existing.category == DeviceCategory.NETWORK_DEVICE) {
                    val brandKey = DeviceBrandRegistry.resolveBrand(resolvedVendor, mac)
                    if (brandKey in setOf(
                            DeviceBrandKey.HIKVISION,
                            DeviceBrandKey.DAHUA,
                            DeviceBrandKey.KBVISION,
                            DeviceBrandKey.IMOU,
                            DeviceBrandKey.EZVIZ,
                            DeviceBrandKey.UNIVIEW,
                            DeviceBrandKey.XMEYE,
                            DeviceBrandKey.YOOSEE
                        )
                    ) DeviceCategory.CAMERA else existing.category
                } else existing.category
                discoveredMap[ip] = existing.copy(
                    macAddress = mac,
                    vendorHint = resolvedVendor,
                    category = enrichedCategory
                )
            }
        }

        for ((ip, rawMac) in neighborMacs) {
            if (!isActive) break
            val mac = rawMac.takeIf { it.isNotBlank() }
            if (!discoveredMap.containsKey(ip) && ip != "$cleanPrefix.0" && ip != "$cleanPrefix.255") {
                val isGateway = ip == gatewayIp
                val isPhone = ip == localIp
                val onvif = onvifHits[ip]
                val openPortMap = mutableMapOf<Int, PortInfo>()
                var bestRtt = Long.MAX_VALUE

                coroutineScope {
                    val portResults = fullScanPorts.map { (port, name) ->
                        async {
                            val rtt = probeTcpPort(
                                ip = ip,
                                port = port,
                                timeoutMs = 500,
                                lanNetwork = lanNetwork,
                                localBindAddress = localBindAddress
                            )
                            if (rtt >= 0) PortInfo(port, name, true) to rtt else null
                        }
                    }.awaitAll().filterNotNull()

                    for ((portInfo, rtt) in portResults) {
                        openPortMap[portInfo.port] = portInfo
                        if (rtt < bestRtt) bestRtt = rtt
                    }
                }

                val openPorts = openPortMap.values.sortedBy { it.port }
                val httpInfo = when {
                    openPorts.any { it.port == 80 } -> fetchHttpFingerprint(ip, 80, lanNetwork, localBindAddress)
                    openPorts.any { it.port == 8080 } -> fetchHttpFingerprint(ip, 8080, lanNetwork, localBindAddress)
                    else -> null
                }
                val combinedHints = listOfNotNull(onvif?.vendorHint, httpInfo?.serverOrTitle, httpInfo?.bodySnippet).joinToString(" ")
                val resolvedVendor = detectVendorFromText(combinedHints, mac) ?: onvif?.vendorHint
                val resolvedCategory = classifyDevice(
                    ports = openPorts.map { it.port },
                    isGateway = isGateway,
                    hasOnvif = onvif != null,
                    hintText = "$combinedHints ${resolvedVendor.orEmpty()}"
                )
                discoveredMap[ip] = DiscoveredDevice(
                    ip = ip,
                    hostname = null,
                    vendorHint = resolvedVendor,
                    category = resolvedCategory,
                    openPorts = openPorts,
                    rttMs = if (bestRtt == Long.MAX_VALUE) 2L else bestRtt.coerceAtLeast(1L),
                    onvifUrl = onvif?.xAddrs,
                    httpTitle = httpInfo?.serverOrTitle,
                    macAddress = mac,
                    isGateway = isGateway,
                    isThisPhone = isPhone
                )
            }
        }

        val finalList = sortDevices(discoveredMap.values.toList())
        onResultsUpdated(finalList)
        finalList
    }

    suspend fun deepPortScan(ip: String): List<PortInfo> = withContext(Dispatchers.IO) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) return@withContext emptyList()
        val lanNetwork = findLanNetwork()
        val localIp = getActiveNetworkInfo().localIp
        val localBindAddress = runCatching {
            if (localIp.count { it == '.' } == 3) InetAddress.getByName(localIp) else null
        }.getOrNull()
        val targetPorts = listOf(
            21 to "FTP",
            22 to "SSH",
            23 to "Telnet",
            53 to "DNS",
            80 to "HTTP Web",
            81 to "HTTP Alt",
            443 to "HTTPS",
            554 to "RTSP Stream",
            1935 to "RTMP",
            3389 to "RDP",
            5000 to "Synology/UPnP",
            5001 to "Synology SSL",
            7000 to "Hik/Media",
            8000 to "Hikvision SDK",
            8001 to "NVR SDK",
            8080 to "Web Proxy/UI",
            8081 to "Web Alt",
            8443 to "HTTPS Alt",
            8554 to "RTSP Alt",
            8899 to "ONVIF Service",
            9000 to "SDK/NVR",
            34567 to "XMeye/NetSurveillance",
            37777 to "Dahua/KBVision TCP",
            37778 to "Dahua UDP/Alt",
            55555 to "Camera Debug"
        )
        coroutineScope {
            val semaphore = Semaphore(12)
            targetPorts.map { (port, label) ->
                async {
                    semaphore.withPermit {
                        if (!isActive) return@withPermit null
                        val rtt = probeTcpPort(
                            ip = cleanIp,
                            port = port,
                            timeoutMs = 650,
                            lanNetwork = lanNetwork,
                            localBindAddress = localBindAddress
                        )
                        if (rtt >= 0) PortInfo(port, label, isOpen = true) else null
                    }
                }
            }.awaitAll().filterNotNull().sortedBy { it.port }
        }
    }

    private fun resolveNetworkInterface(interfaceName: String?, localIp: String): NetworkInterface? {
        return runCatching {
            if (!interfaceName.isNullOrBlank() && interfaceName != "--") {
                NetworkInterface.getByName(interfaceName)?.let { return@runCatching it }
            }
            if (localIp.count { it == '.' } == 3) {
                NetworkInterface.getByInetAddress(InetAddress.getByName(localIp))
            } else {
                null
            }
        }.getOrNull()
    }

    private fun bindLanSocket(
        socket: Socket,
        lanNetwork: Network?,
        localBindAddress: InetAddress?
    ) {
        if (lanNetwork != null) {
            val bound = runCatching {
                lanNetwork.bindSocket(socket)
                true
            }.getOrDefault(false)
            if (bound) return
        }
        if (localBindAddress != null) {
            runCatching { socket.bind(InetSocketAddress(localBindAddress, 0)) }
        }
    }

    private fun readLanNeighborMacs(subnetPrefix: String, interfaceName: String?): Map<String, String> {
        val found = linkedMapOf<String, String>()
        val validStates = setOf("REACHABLE", "STALE", "DELAY", "PROBE", "PERMANENT")
        val macRegex = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")
        runCatching {
            val cmd = if (!interfaceName.isNullOrBlank() && interfaceName != "--") {
                listOf("/system/bin/ip", "-4", "neigh", "show", "dev", interfaceName)
            } else {
                listOf("/system/bin/ip", "-4", "neigh", "show")
            }
            val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val output = proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitFor(1000, TimeUnit.MILLISECONDS)
            output.lineSequence().forEach { line ->
                val tokens = line.trim().split(Regex("\\s+"))
                val ip = tokens.firstOrNull() ?: return@forEach
                if (ip.startsWith("$subnetPrefix.") && tokens.any { it in validStates }) {
                    val mac = macRegex.find(line)?.value?.uppercase() ?: ""
                    if (mac.isNotBlank() && mac != "00:00:00:00:00:00") {
                        found[ip] = mac
                    } else if (ip !in found) {
                        found[ip] = ""
                    }
                }
            }
        }
        runCatching {
            java.io.File("/proc/net/arp").takeIf { it.canRead() }?.readLines()?.drop(1)?.forEach { line ->
                val cols = line.trim().split(Regex("\\s+"))
                if (cols.size >= 4) {
                    val ip = cols[0]
                    val flags = cols[2]
                    val mac = cols[3].uppercase()
                    if (ip.startsWith("$subnetPrefix.") && flags != "0x0" && mac != "00:00:00:00:00:00") {
                        if (found[ip].isNullOrBlank()) {
                            found[ip] = mac
                        }
                    }
                }
            }
        }
        return found.mapValues { (_, v) -> v }.filterValues { it.isNotBlank() || it.isEmpty() }
    }

    private fun icmpPingOnce(ip: String, interfaceName: String? = null): Boolean {
        if (!interfaceName.isNullOrBlank() && interfaceName != "--") {
            val ifaceOk = runCatching {
                val proc = ProcessBuilder("/system/bin/ping", "-I", interfaceName, "-c", "1", "-W", "1", ip)
                    .redirectErrorStream(true)
                    .start()
                val exited = proc.waitFor(1200, TimeUnit.MILLISECONDS)
                if (!exited) {
                    proc.destroyForcibly()
                    false
                } else {
                    proc.exitValue() == 0
                }
            }.getOrDefault(false)
            if (ifaceOk) return true
        }
        return runCatching {
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip)
                .redirectErrorStream(true)
                .start()
            val exited = proc.waitFor(1200, TimeUnit.MILLISECONDS)
            if (!exited) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        }.getOrDefault(false)
    }

    private fun probeTcpLiveness(
        ip: String,
        port: Int,
        timeoutMs: Int,
        lanNetwork: Network?,
        localBindAddress: InetAddress? = null
    ): TcpProbeResult {
        val start = System.nanoTime()
        return try {
            Socket().use { socket ->
                bindLanSocket(socket, lanNetwork, localBindAddress)
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
            }
            val rtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
            TcpProbeResult.Open(rtt)
        } catch (e: ConnectException) {
            val msg = e.message.orEmpty().uppercase()
            if (msg.contains("ECONNREFUSED") || msg.contains("CONNECTION REFUSED")) {
                val rtt = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
                TcpProbeResult.RefusedAlive(rtt)
            } else {
                TcpProbeResult.Unreachable
            }
        } catch (_: Exception) {
            TcpProbeResult.Unreachable
        }
    }

    private fun probeTcpPort(
        ip: String,
        port: Int,
        timeoutMs: Int,
        lanNetwork: Network?,
        localBindAddress: InetAddress? = null
    ): Long {
        return try {
            val start = System.nanoTime()
            Socket().use { socket ->
                bindLanSocket(socket, lanNetwork, localBindAddress)
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
            }
            ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(1L)
        } catch (_: Exception) {
            -1L
        }
    }

    private data class HttpFingerprint(val serverOrTitle: String?, val bodySnippet: String)

    private fun fetchHttpFingerprint(
        ip: String,
        port: Int,
        lanNetwork: Network?,
        localBindAddress: InetAddress? = null
    ): HttpFingerprint? {
        return try {
            Socket().use { socket ->
                bindLanSocket(socket, lanNetwork, localBindAddress)
                socket.connect(InetSocketAddress(ip, port), 500)
                socket.soTimeout = 600
                val out = socket.getOutputStream()
                out.write("GET / HTTP/1.0\r\nHost: $ip\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val buf = CharArray(2500)
                val readLen = reader.read(buf, 0, buf.size)
                if (readLen <= 0) return null
                val raw = String(buf, 0, readLen)
                val serverHeader = Regex("(?im)^Server:\\s*(.+)$").find(raw)?.groupValues?.getOrNull(1)?.trim()
                val authRealm = Regex("(?im)^WWW-Authenticate:.*realm=\"([^\"]+)\"").find(raw)?.groupValues?.getOrNull(1)?.trim()
                val title = Regex("(?is)<title>\\s*([^<]+?)\\s*</title>").find(raw)?.groupValues?.getOrNull(1)?.trim()
                val summary = serverHeader ?: title ?: authRealm
                HttpFingerprint(serverOrTitle = summary, bodySnippet = raw.take(1600))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun classifyDevice(
        ports: List<Int>,
        isGateway: Boolean,
        hasOnvif: Boolean,
        hintText: String
    ): DeviceCategory {
        val lower = hintText.lowercase()
        if (isGateway) return DeviceCategory.ROUTER
        if (37777 in ports || 34567 in ports || "nvr" in lower || "dvr" in lower) {
            return if (554 in ports && ("ipc" in lower || "camera" in lower)) DeviceCategory.CAMERA
            else DeviceCategory.NVR_DVR
        }
        if (554 in ports || 8000 in ports || 8899 in ports || hasOnvif ||
            "hikvision" in lower || "dahua" in lower || "kbvision" in lower ||
            "imou" in lower || "ezviz" in lower || "web service" in lower ||
            "netsurveillance" in lower || "ipc" in lower
        ) {
            return DeviceCategory.CAMERA
        }
        if (5000 in ports || 22 in ports || 23 in ports || 443 in ports || 80 in ports || 8080 in ports) {
            return DeviceCategory.NETWORK_DEVICE
        }
        return DeviceCategory.UNKNOWN
    }

    private fun detectVendorFromText(text: String, macAddress: String? = null): String? {
        DeviceBrandRegistry.resolveBrand(textHint = text, macAddress = macAddress)?.let {
            return it.displayName
        }
        val lower = text.lowercase()
        return if ("nginx" in lower || "lighttpd" in lower) "Web Admin Embedded" else null
    }

    private fun sortDevices(list: List<DiscoveredDevice>): List<DiscoveredDevice> {
        return list.sortedWith(
            compareByDescending<DiscoveredDevice> { it.isGateway }
                .thenByDescending { it.category == DeviceCategory.NVR_DVR || it.category == DeviceCategory.CAMERA }
                .thenBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 999 }
        )
    }

    private fun deriveDefaultGateway(ip: String): String {
        return if (ip.count { it == '.' } == 3) "${ip.substringBeforeLast('.')}.1" else "192.168.1.1"
    }

    private fun prefixToMask(prefixLength: Int): String {
        val mask = if (prefixLength <= 0) 0 else (-1 shl (32 - prefixLength))
        return "${(mask ushr 24) and 0xFF}.${(mask ushr 16) and 0xFF}.${(mask ushr 8) and 0xFF}.${mask and 0xFF}"
    }

    companion object {
        fun normalizeSubnetPrefix(raw: String): String? {
            val cleaned = raw.trim()
                .substringBefore('/')
                .trimEnd('.')
            val parts = cleaned.split('.')
            if (parts.size !in 3..4) return null
            val octets = parts.take(3).map { it.toIntOrNull() ?: return null }
            if (octets.any { it !in 0..255 }) return null
            if (parts.size == 4) {
                val fourth = parts[3].toIntOrNull() ?: return null
                if (fourth !in 0..255) return null
            }
            return octets.joinToString(".")
        }

        fun frequencyToChannel(freqMhz: Int): Int {
            return when {
                freqMhz == 2484 -> 14
                freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
                freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
                freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
                else -> 0
            }
        }
    }
}
