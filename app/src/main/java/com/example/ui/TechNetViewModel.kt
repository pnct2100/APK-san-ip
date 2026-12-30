package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FieldPreferencesRepository
import com.example.data.GitHubUpdateChecker
import com.example.data.GitHubUpdateState
import com.example.data.GitHubUpdateStatus
import com.example.data.HikActivationState
import com.example.data.HikActivationStatus
import com.example.data.HikSadpDevice
import com.example.data.HikvisionActivationEngine
import com.example.data.LanScannerEngine
import com.example.data.NetworkMonitorEngine
import com.example.data.OnvifQuickConfigEngine
import com.example.data.QrPayloadParser
import com.example.data.QuickConfigState
import com.example.data.SpeedTestEngine
import com.example.data.SpeedTestState
import com.example.data.SubnetCalculator
import com.example.data.TracerouteEngine
import com.example.data.TracerouteHop
import com.example.data.WakeOnLan
import com.example.data.WebSecurityChecker
import com.example.data.WebSecurityResult
import com.example.data.WifiAnalyzerEngine
import com.example.data.WolResult
import com.example.model.ActiveNetworkInfo
import com.example.model.CameraBrand
import com.example.model.ChannelCongestion
import com.example.model.ChecklistItemState
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.model.DnsLookupResult
import com.example.model.ParsedQrResult
import com.example.model.PingSample
import com.example.model.PingSessionState
import com.example.model.PortInfo
import com.example.model.RtspProbeResult
import com.example.model.VideoCodec
import com.example.model.VideoResolution
import com.example.model.WifiApInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs

enum class DeviceFilter(val labelVi: String) {
    ALL("Tất cả"),
    CCTV("Camera / Đầu ghi"),
    NETWORK("Router / Mạng")
}

data class CctvConfigState(
    val brand: CameraBrand = CameraBrand.HIKVISION,
    val ip: String = "192.168.1.64",
    val port: String = "554",
    val username: String = "admin",
    val password: String = "",
    val channel: Int = 1,
    val isSubStream: Boolean = false
) {
    val rtspUrl: String
        get() = brand.buildRtspUrl(
            ip = ip,
            port = port.toIntOrNull() ?: brand.defaultRtspPort,
            user = username,
            pass = password,
            channel = channel,
            isSubStream = isSubStream
        )
}

data class StorageCalcState(
    val cameraCount: Int = 4,
    val resolution: VideoResolution = VideoResolution.FHD_1080P,
    val codec: VideoCodec = VideoCodec.H265,
    val fps: Int = 20,
    val recordingDays: Int = 15,
    val hoursPerDay: Int = 24,
    val poeWattsPerCamera: Int = 8
) {
    val perCamMbps: Double
        get() = resolution.baseMbpsH264 * codec.multiplier * (fps / 25.0).coerceAtLeast(0.3)

    val totalBandwidthMbps: Double
        get() = perCamMbps * cameraCount

    val totalGigabytes: Double
        get() = (totalBandwidthMbps * 3600.0 * hoursPerDay * recordingDays) / (8.0 * 1024.0)

    val totalTerabytes: Double
        get() = totalGigabytes / 1024.0

    val recommendedHddTb: Int
        get() = listOf(1, 2, 3, 4, 6, 8, 10, 12, 16, 20).firstOrNull { it >= totalTerabytes * 1.1 }
            ?: ((totalTerabytes * 1.15).toInt() + 1)

    val totalPowerWatts: Int
        get() = cameraCount * poeWattsPerCamera

    val recommendedPsuWatts: Int
        get() = ((totalPowerWatts * 1.3).toInt()).coerceAtLeast(30)
}

class TechNetViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val prefsRepo = FieldPreferencesRepository(application)
    private val lanEngine = LanScannerEngine(application)
    private val wifiEngine = WifiAnalyzerEngine(application)
    private val monitorEngine = NetworkMonitorEngine { lanEngine.findLanNetwork() }
    private val quickConfigEngine = OnvifQuickConfigEngine { lanEngine.findLanNetwork() }
    private val speedTestEngine = SpeedTestEngine()
    private val tracerouteEngine = TracerouteEngine()
    private val githubChecker = GitHubUpdateChecker()
    private val webSecurityChecker = WebSecurityChecker()
    private val hikActivationEngine = HikvisionActivationEngine(application) { lanEngine.findLanNetwork() }

    val isDarkTheme: StateFlow<Boolean> = prefsRepo.isDarkTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val checklistItems: StateFlow<List<ChecklistItemState>> = prefsRepo.checklistItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FieldPreferencesRepository.defaultChecklist())

    val handoverNote: StateFlow<String> = prefsRepo.handoverNote
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val githubRepo: StateFlow<String> = prefsRepo.githubRepo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val githubToken: StateFlow<String> = prefsRepo.githubToken
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val autoDownloadUpdate: StateFlow<Boolean> = prefsRepo.autoDownloadUpdate
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _githubUpdateState = MutableStateFlow(GitHubUpdateState())
    val githubUpdateState: StateFlow<GitHubUpdateState> = _githubUpdateState.asStateFlow()

    private val _networkInfo = MutableStateFlow(lanEngine.getActiveNetworkInfo())
    val networkInfo: StateFlow<ActiveNetworkInfo> = _networkInfo.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _deviceFilter = MutableStateFlow(DeviceFilter.ALL)
    val deviceFilter: StateFlow<DeviceFilter> = _deviceFilter.asStateFlow()

    private val _isScanningLan = MutableStateFlow(false)
    val isScanningLan: StateFlow<Boolean> = _isScanningLan.asStateFlow()

    private val _scanProgress = MutableStateFlow(0f)
    val scanProgress: StateFlow<Float> = _scanProgress.asStateFlow()

    private val _scanStatus = MutableStateFlow("Sẵn sàng quét mạng nội bộ & thiết bị ONVIF")
    val scanStatus: StateFlow<String> = _scanStatus.asStateFlow()

    private val _customSubnetPrefix = MutableStateFlow("")
    val customSubnetPrefix: StateFlow<String> = _customSubnetPrefix.asStateFlow()

    private val _deepScanResults = MutableStateFlow<Map<String, List<PortInfo>>>(emptyMap())
    val deepScanResults: StateFlow<Map<String, List<PortInfo>>> = _deepScanResults.asStateFlow()

    private val _isDeepScanningIp = MutableStateFlow<String?>(null)
    val isDeepScanningIp: StateFlow<String?> = _isDeepScanningIp.asStateFlow()

    // WiFi Analyzer
    private val _wifiAps = MutableStateFlow<List<WifiApInfo>>(emptyList())
    val wifiAps: StateFlow<List<WifiApInfo>> = _wifiAps.asStateFlow()

    private val _isScanningWifi = MutableStateFlow(false)
    val isScanningWifi: StateFlow<Boolean> = _isScanningWifi.asStateFlow()

    private val _channelCongestion24 = MutableStateFlow<List<ChannelCongestion>>(emptyList())
    val channelCongestion24: StateFlow<List<ChannelCongestion>> = _channelCongestion24.asStateFlow()

    private val _recommended24Channel = MutableStateFlow(1)
    val recommended24Channel: StateFlow<Int> = _recommended24Channel.asStateFlow()

    // Network Monitor / Ping
    private val _pingState = MutableStateFlow(PingSessionState())
    val pingState: StateFlow<PingSessionState> = _pingState.asStateFlow()

    private val _portScanTarget = MutableStateFlow("192.168.1.1")
    val portScanTarget: StateFlow<String> = _portScanTarget.asStateFlow()

    private val _portScanResults = MutableStateFlow<List<PortInfo>>(emptyList())
    val portScanResults: StateFlow<List<PortInfo>> = _portScanResults.asStateFlow()

    private val _isPortScanning = MutableStateFlow(false)
    val isPortScanning: StateFlow<Boolean> = _isPortScanning.asStateFlow()

    private val _dnsDomainInput = MutableStateFlow("google.com")
    val dnsDomainInput: StateFlow<String> = _dnsDomainInput.asStateFlow()

    private val _dnsResult = MutableStateFlow<DnsLookupResult?>(null)
    val dnsResult: StateFlow<DnsLookupResult?> = _dnsResult.asStateFlow()

    private val _isResolvingDns = MutableStateFlow(false)
    val isResolvingDns: StateFlow<Boolean> = _isResolvingDns.asStateFlow()

    // SSL/TLS & HTTP Header Inspector
    private val _webSecurityTarget = MutableStateFlow("google.com")
    val webSecurityTarget: StateFlow<String> = _webSecurityTarget.asStateFlow()

    private val _webSecurityResult = MutableStateFlow<WebSecurityResult?>(null)
    val webSecurityResult: StateFlow<WebSecurityResult?> = _webSecurityResult.asStateFlow()

    private val _isCheckingWebSecurity = MutableStateFlow(false)
    val isCheckingWebSecurity: StateFlow<Boolean> = _isCheckingWebSecurity.asStateFlow()

    // CCTV Config & Calculators
    private val _cctvConfig = MutableStateFlow(CctvConfigState())
    val cctvConfig: StateFlow<CctvConfigState> = _cctvConfig.asStateFlow()

    private val _rtspProbeResult = MutableStateFlow<RtspProbeResult?>(null)
    val rtspProbeResult: StateFlow<RtspProbeResult?> = _rtspProbeResult.asStateFlow()

    private val _isProbingRtsp = MutableStateFlow(false)
    val isProbingRtsp: StateFlow<Boolean> = _isProbingRtsp.asStateFlow()

    private val _storageCalc = MutableStateFlow(StorageCalcState())
    val storageCalc: StateFlow<StorageCalcState> = _storageCalc.asStateFlow()

    // QR Scanner
    private val _lastQrResult = MutableStateFlow<ParsedQrResult?>(null)
    val lastQrResult: StateFlow<ParsedQrResult?> = _lastQrResult.asStateFlow()

    // Speed Test, Traceroute & Wake-on-LAN
    private val _speedTestState = MutableStateFlow(SpeedTestState())
    val speedTestState: StateFlow<SpeedTestState> = _speedTestState.asStateFlow()

    private val _tracerouteTarget = MutableStateFlow("8.8.8.8")
    val tracerouteTarget: StateFlow<String> = _tracerouteTarget.asStateFlow()

    private val _tracerouteHops = MutableStateFlow<List<TracerouteHop>>(emptyList())
    val tracerouteHops: StateFlow<List<TracerouteHop>> = _tracerouteHops.asStateFlow()

    private val _isTracingRoute = MutableStateFlow(false)
    val isTracingRoute: StateFlow<Boolean> = _isTracingRoute.asStateFlow()

    private val _wolMacInput = MutableStateFlow("")
    val wolMacInput: StateFlow<String> = _wolMacInput.asStateFlow()

    private val _wolBroadcastInput = MutableStateFlow("192.168.1.255")
    val wolBroadcastInput: StateFlow<String> = _wolBroadcastInput.asStateFlow()

    private val _wolResult = MutableStateFlow<WolResult?>(null)
    val wolResult: StateFlow<WolResult?> = _wolResult.asStateFlow()

    // Quick Camera / NVR ONVIF Configuration
    private val _quickConfigState = MutableStateFlow(QuickConfigState())
    val quickConfigState: StateFlow<QuickConfigState> = _quickConfigState.asStateFlow()

    // Hikvision Default Camera / NVR Activation
    private val _hikActivationState = MutableStateFlow(HikActivationState())
    val hikActivationState: StateFlow<HikActivationState> = _hikActivationState.asStateFlow()

    private val _requestedCameraTab = MutableStateFlow<Int?>(null)
    val requestedCameraTab: StateFlow<Int?> = _requestedCameraTab.asStateFlow()

    private val _requestedMonitorTab = MutableStateFlow<Int?>(null)
    val requestedMonitorTab: StateFlow<Int?> = _requestedMonitorTab.asStateFlow()

    private var lanScanJob: Job? = null
    private var wifiScanJob: Job? = null
    private var pingJob: Job? = null
    private var speedTestJob: Job? = null
    private var tracerouteJob: Job? = null
    private var githubDownloadJob: Job? = null
    private var cachedWanIp: String? = null
    private var hasUserEditedSubnet: Boolean = false
    private var hasUserEditedWolBroadcast: Boolean = false

    init {
        startLiveNetworkTelemetry()
        refreshWanIp()
        viewModelScope.launch {
            prefsRepo.lastPingHost.collect { savedHost ->
                if (_pingState.value.samples.isEmpty() && !_pingState.value.isRunning) {
                    _pingState.update { it.copy(targetHost = savedHost) }
                }
            }
        }
        viewModelScope.launch {
            val savedRepo = runCatching { prefsRepo.githubRepo.first() }.getOrDefault("")
            val savedToken = runCatching { prefsRepo.githubToken.first() }.getOrDefault("")
            val autoDownload = runCatching { prefsRepo.autoDownloadUpdate.first() }.getOrDefault(true)
            if (savedRepo.isNotBlank()) {
                val res = githubChecker.checkLatestRelease(savedRepo, savedToken)
                if (res.status == GitHubUpdateStatus.AVAILABLE || res.status == GitHubUpdateStatus.UP_TO_DATE) {
                    _githubUpdateState.value = res
                    if (autoDownload &&
                        res.status == GitHubUpdateStatus.AVAILABLE &&
                        res.isDirectApkAsset &&
                        !res.downloadUrl.isNullOrBlank()
                    ) {
                        downloadAndInstallGitHubUpdate()
                    }
                }
            }
        }
    }

    private fun startLiveNetworkTelemetry() {
        viewModelScope.launch {
            while (isActive) {
                val info = lanEngine.getActiveNetworkInfo(cachedWanIp)
                _networkInfo.value = info
                if (!hasUserEditedSubnet && info.localIp != "--" && info.localIp.count { it == '.' } == 3) {
                    _customSubnetPrefix.value = info.subnetPrefix
                }
                if (!hasUserEditedWolBroadcast && info.localIp != "--" && info.localIp.count { it == '.' } == 3) {
                    _wolBroadcastInput.value = "${info.subnetPrefix}.255"
                }
                delay(1800L)
            }
        }
    }

    fun refreshNetworkAndWan() {
        val info = lanEngine.getActiveNetworkInfo(cachedWanIp)
        _networkInfo.value = info
        if (!hasUserEditedSubnet && info.localIp != "--" && info.localIp.count { it == '.' } == 3) {
            _customSubnetPrefix.value = info.subnetPrefix
        }
        if (!hasUserEditedWolBroadcast && info.localIp != "--" && info.localIp.count { it == '.' } == 3) {
            _wolBroadcastInput.value = "${info.subnetPrefix}.255"
        }
        refreshWanIp()
    }

    private fun refreshWanIp() {
        viewModelScope.launch {
            val wan = lanEngine.fetchPublicWanIp()
            if (wan != null) {
                cachedWanIp = wan
                _networkInfo.update { it.copy(wanIp = wan) }
            }
        }
    }

    fun toggleTheme() {
        viewModelScope.launch {
            prefsRepo.setDarkTheme(!isDarkTheme.value)
        }
    }

    fun updateSubnetPrefix(prefix: String) {
        hasUserEditedSubnet = prefix.isNotBlank()
        _customSubnetPrefix.value = prefix
    }

    fun setDeviceFilter(filter: DeviceFilter) {
        _deviceFilter.value = filter
    }

    fun startLanScan() {
        if (_isScanningLan.value) return
        val info = lanEngine.getActiveNetworkInfo(cachedWanIp)
        _networkInfo.value = info

        val rawPrefix = _customSubnetPrefix.value.trim().ifBlank { info.subnetPrefix }
        val normalizedPrefix = LanScannerEngine.normalizeSubnetPrefix(rawPrefix)
        if (normalizedPrefix == null) {
            _scanProgress.value = 0f
            _scanStatus.value = "Dải IP không hợp lệ (hãy nhập 3 nhóm số đầu, ví dụ: 192.168.1)"
            return
        }
        _customSubnetPrefix.value = normalizedPrefix

        if (!lanEngine.hasLocalNetworkPermission()) {
            _scanProgress.value = 0f
            _scanStatus.value = "Cần cấp quyền Mạng cục bộ (Thiết bị lân cận) để quét thiết bị trên LAN."
            return
        }

        val hasLanPath = lanEngine.findLanNetwork() != null || info.localIp != "--"
        if (!hasLanPath) {
            _scanProgress.value = 0f
            _scanStatus.value = "Chưa kết nối WiFi/LAN nội bộ (hiện đang dùng 4G/5G hoặc mất mạng). Hãy kết nối WiFi tại nhà khách rồi quét lại."
            return
        }

        lanScanJob = viewModelScope.launch {
            _isScanningLan.value = true
            _scanProgress.value = 0.02f
            _scanStatus.value = "Đang khởi tạo quét dải $normalizedPrefix.1–254..."
            _discoveredDevices.value = emptyList()

            try {
                val results = lanEngine.scanSubnet(
                    subnetPrefix = normalizedPrefix,
                    gatewayIp = info.gatewayIp,
                    localIp = info.localIp,
                    interfaceName = info.interfaceName,
                    onProgress = { progress, status ->
                        _scanProgress.value = progress
                        _scanStatus.value = status
                    },
                    onResultsUpdated = { liveList ->
                        _discoveredDevices.value = liveList
                    }
                )
                _discoveredDevices.value = results
                _scanProgress.value = 1f
                val externalCount = results.count { !it.isThisPhone && !it.isGateway }
                val gatewayHasOpenPorts = results.firstOrNull { it.isGateway }?.openPorts?.isNotEmpty() == true
                _scanStatus.value = when {
                    results.isEmpty() ->
                        "Hoàn tất: Không thấy thiết bị phản hồi ở dải $normalizedPrefix.0/24 (hãy kiểm tra lại đúng dải IP WiFi)."
                    externalCount == 0 && !gatewayHasOpenPorts ->
                        "Hoàn tất (${results.size}): Kết nối LAN bị chặn (hãy kiểm tra quyền Thiết bị lân cận / tắt VPN hoặc AP Isolation trên Router)."
                    else ->
                        "Hoàn tất: Tìm thấy ${results.size} thiết bị trên mạng $normalizedPrefix.0/24"
                }
            } finally {
                _isScanningLan.value = false
            }
        }
    }

    fun stopLanScan() {
        lanScanJob?.cancel()
        _isScanningLan.value = false
        _scanStatus.value = "Đã dừng quét (${_discoveredDevices.value.size} thiết bị tìm thấy)"
    }

    fun runDeepPortScanForDevice(ip: String) {
        viewModelScope.launch {
            _isDeepScanningIp.value = ip
            val ports = lanEngine.deepPortScan(ip)
            _deepScanResults.update { it + (ip to ports) }
            _isDeepScanningIp.value = null
        }
    }

    // WiFi Analyzer
    fun startWifiScan() {
        wifiScanJob?.cancel()
        wifiScanJob = viewModelScope.launch {
            _isScanningWifi.value = true
            wifiEngine.triggerScanAndObserve().collect { aps ->
                _wifiAps.value = aps
                val congestion = wifiEngine.analyze24GhzCongestion(aps)
                _channelCongestion24.value = congestion
                _recommended24Channel.value = wifiEngine.recommendBest24GhzChannel(congestion)
                if (aps.isNotEmpty()) {
                    delay(1200)
                    _isScanningWifi.value = false
                }
            }
        }
        viewModelScope.launch {
            delay(4500)
            _isScanningWifi.value = false
        }
    }

    fun loadCachedWifiResults() {
        val aps = wifiEngine.getCachedScanResults()
        _wifiAps.value = aps
        val congestion = wifiEngine.analyze24GhzCongestion(aps)
        _channelCongestion24.value = congestion
        _recommended24Channel.value = wifiEngine.recommendBest24GhzChannel(congestion)
    }

    // Ping Monitor
    fun updatePingTarget(host: String) {
        val wasRunning = _pingState.value.isRunning
        if (wasRunning) stopPingMonitor()
        _pingState.value = PingSessionState(targetHost = host)
        viewModelScope.launch {
            prefsRepo.setLastPingHost(host.trim())
        }
    }

    fun togglePingMonitor() {
        if (_pingState.value.isRunning) {
            stopPingMonitor()
        } else {
            startPingMonitor()
        }
    }

    fun startPingToHost(host: String) {
        stopPingMonitor()
        _pingState.value = PingSessionState(targetHost = host)
        viewModelScope.launch { prefsRepo.setLastPingHost(host.trim()) }
        startPingMonitor()
    }

    private fun startPingMonitor() {
        val target = _pingState.value.targetHost.trim()
        if (target.isBlank()) return
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            _pingState.update { it.copy(isRunning = true) }
            var seq = _pingState.value.sentCount
            while (isActive) {
                seq++
                val sample = monitorEngine.pingOnce(target, seq)
                _pingState.update { current ->
                    val updatedSamples = (current.samples + sample).takeLast(40)
                    val okRtts = updatedSamples.mapNotNull { it.rttMs }
                    val sent = current.sentCount + 1
                    val recv = current.receivedCount + if (sample.success) 1 else 0
                    val jitter = if (okRtts.size >= 2) {
                        okRtts.zipWithNext { a, b -> abs(a - b) }.average().toLong()
                    } else 0L
                    current.copy(
                        samples = updatedSamples,
                        sentCount = sent,
                        receivedCount = recv,
                        minMs = okRtts.minOrNull(),
                        avgMs = if (okRtts.isNotEmpty()) okRtts.average().toLong() else null,
                        maxMs = okRtts.maxOrNull(),
                        jitterMs = jitter
                    )
                }
                delay(1000L)
            }
        }
    }

    fun stopPingMonitor() {
        pingJob?.cancel()
        _pingState.update { it.copy(isRunning = false) }
    }

    // Port Scanner tab
    fun updatePortScanTarget(ip: String) {
        _portScanTarget.value = ip
    }

    fun runPortScan() {
        val ip = _portScanTarget.value.trim()
        if (ip.isBlank() || _isPortScanning.value) return
        viewModelScope.launch {
            _isPortScanning.value = true
            _portScanResults.value = lanEngine.deepPortScan(ip)
            _isPortScanning.value = false
        }
    }

    // DNS Lookup
    fun updateDnsDomain(domain: String) {
        _dnsDomainInput.value = domain
    }

    fun runDnsLookup() {
        val domain = _dnsDomainInput.value.trim()
        if (domain.isBlank() || _isResolvingDns.value) return
        viewModelScope.launch {
            _isResolvingDns.value = true
            _dnsResult.value = monitorEngine.resolveDns(domain)
            _isResolvingDns.value = false
        }
    }

    fun updateWebSecurityTarget(target: String) {
        _webSecurityTarget.value = target
    }

    fun runWebSecurityCheck() {
        val target = _webSecurityTarget.value.trim()
        if (target.isBlank() || _isCheckingWebSecurity.value) return
        viewModelScope.launch {
            _isCheckingWebSecurity.value = true
            _webSecurityResult.value = webSecurityChecker.inspect(target)
            _isCheckingWebSecurity.value = false
        }
    }

    // CCTV RTSP Configurator
    fun selectCameraBrand(brand: CameraBrand) {
        _cctvConfig.update {
            it.copy(
                brand = brand,
                port = brand.defaultRtspPort.toString(),
                username = brand.defaultUser
            )
        }
        _rtspProbeResult.value = null
    }

    fun updateRtspFields(
        ip: String = _cctvConfig.value.ip,
        port: String = _cctvConfig.value.port,
        username: String = _cctvConfig.value.username,
        password: String = _cctvConfig.value.password,
        channel: Int = _cctvConfig.value.channel,
        isSubStream: Boolean = _cctvConfig.value.isSubStream
    ) {
        _cctvConfig.value = _cctvConfig.value.copy(
            ip = ip,
            port = port,
            username = username,
            password = password,
            channel = channel.coerceIn(1, 64),
            isSubStream = isSubStream
        )
    }

    fun prefillCameraFromDevice(device: DiscoveredDevice) {
        val guessedBrand = when {
            device.vendorHint?.contains("Hikvision", true) == true || device.openPorts.any { it.port == 8000 } -> CameraBrand.HIKVISION
            device.vendorHint?.contains("Dahua", true) == true || device.openPorts.any { it.port == 37777 } -> CameraBrand.DAHUA
            device.openPorts.any { it.port == 34567 } -> CameraBrand.XMEYE
            device.vendorHint?.contains("Uniview", true) == true -> CameraBrand.UNV
            else -> CameraBrand.ONVIF
        }
        _cctvConfig.update {
            it.copy(
                brand = guessedBrand,
                ip = device.ip,
                port = guessedBrand.defaultRtspPort.toString()
            )
        }
        _rtspProbeResult.value = null
    }

    fun probeRtspConnection() {
        val cfg = _cctvConfig.value
        val portNum = cfg.port.toIntOrNull() ?: 554
        viewModelScope.launch {
            _isProbingRtsp.value = true
            _rtspProbeResult.value = monitorEngine.probeRtsp(cfg.ip, portNum, cfg.rtspUrl)
            _isProbingRtsp.value = false
        }
    }

    // Storage & PoE Calculator
    fun updateStorageCalc(transform: (StorageCalcState) -> StorageCalcState) {
        _storageCalc.update(transform)
    }

    // QR Scanner
    fun onQrCodeDetected(raw: String) {
        val parsed = QrPayloadParser.parse(raw)
        _lastQrResult.value = parsed
    }

    fun clearQrResult() {
        _lastQrResult.value = null
    }

    // Checklist
    fun toggleChecklistItem(id: String) {
        viewModelScope.launch { prefsRepo.toggleChecklistItem(id) }
    }

    fun updateHandoverNote(note: String) {
        viewModelScope.launch { prefsRepo.setHandoverNote(note) }
    }

    fun resetChecklist() {
        viewModelScope.launch { prefsRepo.resetChecklist() }
    }

    fun updateGithubRepo(repo: String) {
        viewModelScope.launch {
            prefsRepo.setGithubRepo(repo.trim())
        }
    }

    fun updateGithubToken(token: String) {
        viewModelScope.launch {
            prefsRepo.setGithubToken(token.trim())
        }
    }

    fun setAutoDownloadUpdate(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoDownloadUpdate(enabled)
        }
    }

    fun checkGitHubUpdate(overrideRepo: String? = null, overrideToken: String? = null) {
        val target = (overrideRepo ?: githubRepo.value).trim()
        val token = (overrideToken ?: githubToken.value).trim()
        val normalized = GitHubUpdateChecker.normalizeRepoSlug(target)
        if (normalized != null && normalized != githubRepo.value) {
            viewModelScope.launch { prefsRepo.setGithubRepo(normalized) }
        }
        viewModelScope.launch {
            val autoDownload = runCatching { prefsRepo.autoDownloadUpdate.first() }.getOrDefault(true)
            _githubUpdateState.value = GitHubUpdateState(
                status = GitHubUpdateStatus.CHECKING,
                message = "Đang kiểm tra bản phát hành mới trên GitHub..."
            )
            val res = githubChecker.checkLatestRelease(target, token)
            _githubUpdateState.value = res
            if (autoDownload &&
                res.status == GitHubUpdateStatus.AVAILABLE &&
                res.isDirectApkAsset &&
                !res.downloadUrl.isNullOrBlank()
            ) {
                downloadAndInstallGitHubUpdate()
            }
        }
    }

    fun downloadAndInstallGitHubUpdate() {
        val current = _githubUpdateState.value
        val token = githubToken.value.trim()
        val url = if (token.isNotBlank() && !current.apiAssetUrl.isNullOrBlank()) {
            current.apiAssetUrl
        } else {
            current.downloadUrl
        } ?: return
        if (current.status == GitHubUpdateStatus.DOWNLOADING) return
        if (!current.isDirectApkAsset) {
            GitHubUpdateChecker.openDownloadUrl(getApplication(), current.releasePageUrl ?: url)
            return
        }

        githubDownloadJob?.cancel()
        githubDownloadJob = viewModelScope.launch {
            _githubUpdateState.update {
                it.copy(
                    status = GitHubUpdateStatus.DOWNLOADING,
                    downloadProgress = 0f,
                    downloadedBytes = 0L,
                    message = "Đang kết nối GitHub để tải bản ${current.latestTag ?: "mới"}..."
                )
            }
            val result = githubChecker.downloadApk(
                context = getApplication(),
                url = url,
                tag = current.latestTag,
                authToken = token
            ) { downloaded, total, progress ->
                val dlMb = String.format(Locale.US, "%.1f", downloaded / (1024.0 * 1024.0))
                val msg = if (total > 0L) {
                    val totalMb = String.format(Locale.US, "%.1f", total / (1024.0 * 1024.0))
                    val pct = (progress * 100f).toInt().coerceIn(0, 100)
                    "Đang tải ${current.latestTag ?: "APK"}: $pct% ($dlMb / $totalMb MB)"
                } else {
                    "Đang tải ${current.latestTag ?: "APK"}: $dlMb MB..."
                }
                _githubUpdateState.update {
                    it.copy(
                        status = GitHubUpdateStatus.DOWNLOADING,
                        downloadProgress = progress,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        message = msg
                    )
                }
            }

            result.onSuccess { apkFile ->
                val appContext = getApplication<Application>()
                val installedCert = GitHubUpdateChecker.getInstalledCertSha256(appContext)
                val apkCert = GitHubUpdateChecker.getApkCertSha256(appContext, apkFile)
                val mismatch = installedCert != null && apkCert != null && installedCert != apkCert
                val msg = if (mismatch) {
                    "Lệch chữ ký số giữa bản trên máy (${GitHubUpdateChecker.shortFingerprint(installedCert)}) và bản GitHub (${GitHubUpdateChecker.shortFingerprint(apkCert)}). Không thể cài đè trực tiếp — cần gỡ bản cũ 1 lần."
                } else {
                    "Đã tải xong ${current.latestTag ?: "bản mới"}. Bấm Cài đặt ngay để cập nhật."
                }
                _githubUpdateState.update {
                    it.copy(
                        status = GitHubUpdateStatus.READY_TO_INSTALL,
                        downloadProgress = 1f,
                        downloadedApkPath = apkFile.absolutePath,
                        signatureMismatch = mismatch,
                        installedCertSha256 = installedCert,
                        apkCertSha256 = apkCert,
                        message = msg
                    )
                }
            }.onFailure { err ->
                _githubUpdateState.update {
                    it.copy(
                        status = GitHubUpdateStatus.ERROR,
                        downloadProgress = 0f,
                        message = "Lỗi tải APK: ${err.localizedMessage ?: "Kiểm tra mạng hoặc tải qua trình duyệt."}"
                    )
                }
            }
        }
    }

    fun cancelGitHubDownload() {
        githubDownloadJob?.cancel()
        githubDownloadJob = null
        _githubUpdateState.update {
            if (it.status == GitHubUpdateStatus.DOWNLOADING) {
                it.copy(
                    status = if (!it.downloadUrl.isNullOrBlank()) GitHubUpdateStatus.AVAILABLE else GitHubUpdateStatus.IDLE,
                    downloadProgress = 0f,
                    downloadedBytes = 0L,
                    message = "Đã hủy tải bản cập nhật."
                )
            } else {
                it
            }
        }
    }

    fun installDownloadedGitHubApk(): Boolean {
        val path = _githubUpdateState.value.downloadedApkPath ?: return false
        return GitHubUpdateChecker.installApk(getApplication(), File(path))
    }

    fun buildHandoverReportText(): String {
        val net = _networkInfo.value
        val items = checklistItems.value
        val doneCount = items.count { it.isDone }
        val cameras = _discoveredDevices.value.filter {
            it.category == DeviceCategory.CAMERA || it.category == DeviceCategory.NVR_DVR
        }
        val sb = StringBuilder()
        sb.appendLine("=== LONG THIÊN PHÁT — UY TÍN TẠO NIỀM TIN ===")
        sb.appendLine("BIÊN BẢN KIỂM TRA & BÀN GIAO KỸ THUẬT (LTP TechNet)")
        sb.appendLine("WiFi / Mạng: ${net.ssid}")
        sb.appendLine("Gateway: ${net.gatewayIp} | WAN IP: ${net.wanIp ?: "Không có"}")
        sb.appendLine("Cường độ WiFi: ${net.rssiDbm} dBm (Kênh ${net.channel})")
        if (cameras.isNotEmpty()) {
            sb.appendLine("\nThiết bị Camera / Đầu ghi phát hiện (${cameras.size}):")
            cameras.forEach { dev ->
                sb.appendLine("• ${dev.ip} - ${dev.vendorHint ?: dev.category.labelVi} (Ports: ${dev.openPorts.joinToString { it.port.toString() }})")
            }
        }
        sb.appendLine("\nTiến độ nghiệm thu: $doneCount/${items.size} hạng mục")
        items.forEach { item ->
            sb.appendLine("${if (item.isDone) "[x]" else "[ ]"} ${item.title}")
        }
        if (handoverNote.value.isNotBlank()) {
            sb.appendLine("\nGhi chú kỹ thuật / Thông số bàn giao:")
            sb.appendLine(handoverNote.value)
        }
        return sb.toString()
    }

    // Speed Test
    fun toggleSpeedTest() {
        if (_speedTestState.value.isRunning) {
            speedTestJob?.cancel()
            _speedTestState.update {
                it.copy(isRunning = false, statusMessage = "Đã dừng kiểm tra tốc độ.")
            }
            return
        }
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            val result = speedTestEngine.runDownloadTest { progressState ->
                _speedTestState.value = progressState
            }
            _speedTestState.value = result
        }
    }

    // Traceroute
    fun updateTracerouteTarget(host: String) {
        _tracerouteTarget.value = host
    }

    fun toggleTraceroute() {
        if (_isTracingRoute.value) {
            tracerouteJob?.cancel()
            _isTracingRoute.value = false
            return
        }
        val target = _tracerouteTarget.value.trim()
        if (target.isBlank()) return
        tracerouteJob?.cancel()
        tracerouteJob = viewModelScope.launch {
            _isTracingRoute.value = true
            _tracerouteHops.value = emptyList()
            try {
                tracerouteEngine.runTraceroute(target) { hop ->
                    _tracerouteHops.update { it + hop }
                }
            } finally {
                _isTracingRoute.value = false
            }
        }
    }

    // Wake-on-LAN
    fun updateWolMac(mac: String) {
        _wolMacInput.value = mac
    }

    fun updateWolBroadcast(ip: String) {
        hasUserEditedWolBroadcast = ip.isNotBlank()
        _wolBroadcastInput.value = ip
    }

    fun sendWol() {
        val info = _networkInfo.value
        val bcast = _wolBroadcastInput.value.trim().ifBlank { "${info.subnetPrefix}.255" }
        viewModelScope.launch {
            _wolResult.value = WakeOnLan.send(
                rawMac = _wolMacInput.value,
                broadcastIp = bcast,
                lanNetwork = lanEngine.findLanNetwork(),
                localIp = info.localIp
            )
        }
    }

    fun sendWolForDevice(mac: String) {
        _wolMacInput.value = mac
        val info = _networkInfo.value
        val bcast = "${info.subnetPrefix}.255"
        _wolBroadcastInput.value = bcast
        viewModelScope.launch {
            _wolResult.value = WakeOnLan.send(
                rawMac = mac,
                broadcastIp = bcast,
                lanNetwork = lanEngine.findLanNetwork(),
                localIp = info.localIp
            )
        }
    }

    fun buildLanDevicesReportText(): String {
        val net = _networkInfo.value
        val devices = _discoveredDevices.value
        return buildString {
            appendLine("=== DANH SÁCH THIẾT BỊ LAN (${net.subnetPrefix}.0/24) ===")
            appendLine("WiFi: ${net.ssid} | GW: ${net.gatewayIp} | WAN: ${net.wanIp ?: "Chưa có"}")
            devices.forEach { d ->
                val ports = if (d.openPorts.isNotEmpty()) d.openPorts.joinToString(",") { it.port.toString() } else "--"
                val mac = d.macAddress?.takeIf { it.isNotBlank() }?.let { " | MAC: $it" } ?: ""
                appendLine("• ${d.ip} [${d.vendorHint ?: d.category.labelVi}]$mac | Ports: $ports | ${d.rttMs}ms")
            }
        }
    }

    fun requestCameraTab(index: Int) {
        _requestedCameraTab.value = index
    }

    fun clearRequestedCameraTab() {
        _requestedCameraTab.value = null
    }

    fun requestMonitorTab(index: Int) {
        _requestedMonitorTab.value = index
    }

    fun clearRequestedMonitorTab() {
        _requestedMonitorTab.value = null
    }

    fun updateQuickConfig(transform: (QuickConfigState) -> QuickConfigState) {
        _quickConfigState.update(transform)
    }

    fun prefillQuickConfigFromDevice(device: DiscoveredDevice) {
        val net = _networkInfo.value
        val onvifUrl = device.onvifUrl.orEmpty()
        val detectedPort = runCatching {
            if (onvifUrl.isNotBlank()) java.net.URI(onvifUrl).port.takeIf { it > 0 } else null
        }.getOrNull() ?: device.openPorts.firstOrNull {
            it.port == 80 || it.port == 8080 || it.port == 8899 || it.port == 2020
        }?.port ?: 80

        _quickConfigState.update { cur ->
            cur.copy(
                ip = device.ip,
                port = detectedPort.toString(),
                onvifUrlOverride = onvifUrl,
                staticIp = device.ip,
                gatewayIp = net.gatewayIp.takeIf { it != "--" } ?: cur.gatewayIp,
                dnsIp = net.dnsServers.firstOrNull() ?: cur.dnsIp,
                interfaceToken = "",
                snapshot = null,
                lastResult = null
            )
        }
        _requestedCameraTab.value = 4
    }

    fun fillQuickConfigFromCurrentNetwork() {
        val net = _networkInfo.value
        _quickConfigState.update { cur ->
            cur.copy(
                subnetMask = "255.255.255.0",
                gatewayIp = net.gatewayIp.takeIf { it != "--" } ?: cur.gatewayIp,
                dnsIp = net.dnsServers.firstOrNull() ?: "8.8.8.8"
            )
        }
    }

    fun suggestFreeIpForQuickConfig() {
        val net = _networkInfo.value
        val occupied = _discoveredDevices.value.map { it.ip }.toMutableSet().apply {
            if (net.gatewayIp != "--") add(net.gatewayIp)
            if (net.localIp != "--") add(net.localIp)
        }
        val freeIp = OnvifQuickConfigEngine.suggestFreeIp(net.subnetPrefix, occupied)
        _quickConfigState.update { it.copy(staticIp = freeIp, useDhcp = false) }
    }

    fun fetchQuickConfigInfo() {
        val cfg = _quickConfigState.value
        if (cfg.isBusy) return
        val portNum = cfg.port.toIntOrNull() ?: 80
        viewModelScope.launch {
            _quickConfigState.update { it.copy(isBusy = true, lastResult = null) }
            val result = quickConfigEngine.fetchDeviceSnapshot(
                ip = cfg.ip,
                port = portNum,
                overrideUrl = cfg.onvifUrlOverride,
                username = cfg.username,
                password = cfg.password
            )
            _quickConfigState.update { cur ->
                val snap = result.snapshot
                val maskFromPrefix = snap?.prefixLength?.takeIf { it in 0..32 }?.let { prefix ->
                    val maskLong = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
                    SubnetCalculator.longToIpv4(maskLong)
                }
                cur.copy(
                    isBusy = false,
                    snapshot = snap ?: cur.snapshot,
                    lastResult = result,
                    interfaceToken = snap?.interfaceToken ?: cur.interfaceToken,
                    staticIp = snap?.currentIp ?: cur.staticIp,
                    subnetMask = maskFromPrefix ?: cur.subnetMask,
                    useDhcp = snap?.dhcpEnabled ?: cur.useDhcp
                )
            }
        }
    }

    fun syncQuickConfigTime() {
        val cfg = _quickConfigState.value
        if (cfg.isBusy) return
        val portNum = cfg.port.toIntOrNull() ?: 80
        viewModelScope.launch {
            _quickConfigState.update { it.copy(isBusy = true, lastResult = null) }
            val result = quickConfigEngine.syncSystemTime(
                ip = cfg.ip,
                port = portNum,
                overrideUrl = cfg.onvifUrlOverride,
                username = cfg.username,
                password = cfg.password,
                useNtp = cfg.useNtp,
                ntpServer = cfg.ntpServer
            )
            _quickConfigState.update { it.copy(isBusy = false, lastResult = result) }
        }
    }

    fun applyQuickConfigNetwork() {
        val cfg = _quickConfigState.value
        if (cfg.isBusy) return
        val portNum = cfg.port.toIntOrNull() ?: 80
        viewModelScope.launch {
            _quickConfigState.update { it.copy(isBusy = true, lastResult = null) }
            val result = quickConfigEngine.applyNetworkConfig(
                ip = cfg.ip,
                port = portNum,
                overrideUrl = cfg.onvifUrlOverride,
                username = cfg.username,
                password = cfg.password,
                interfaceToken = cfg.interfaceToken,
                useDhcp = cfg.useDhcp,
                staticIp = cfg.staticIp,
                subnetMask = cfg.subnetMask,
                gatewayIp = cfg.gatewayIp,
                dnsIp = cfg.dnsIp
            )
            _quickConfigState.update { cur ->
                val newTargetIp = if (result.success && !cfg.useDhcp && SubnetCalculator.parseIpv4ToLong(cfg.staticIp.trim()) != null) {
                    cfg.staticIp.trim()
                } else {
                    cur.ip
                }
                cur.copy(isBusy = false, lastResult = result, ip = newTargetIp)
            }
        }
    }

    fun rebootQuickConfigDevice() {
        val cfg = _quickConfigState.value
        if (cfg.isBusy) return
        val portNum = cfg.port.toIntOrNull() ?: 80
        viewModelScope.launch {
            _quickConfigState.update { it.copy(isBusy = true, lastResult = null) }
            val result = quickConfigEngine.rebootDevice(
                ip = cfg.ip,
                port = portNum,
                overrideUrl = cfg.onvifUrlOverride,
                username = cfg.username,
                password = cfg.password
            )
            _quickConfigState.update { it.copy(isBusy = false, lastResult = result) }
        }
    }

    // Hikvision Default Camera / NVR Activation Actions
    fun updateHikActivation(transform: (HikActivationState) -> HikActivationState) {
        _hikActivationState.update(transform)
    }

    fun scanHikSadpDevices() {
        if (_hikActivationState.value.isScanningSadp) return
        viewModelScope.launch {
            _hikActivationState.update {
                it.copy(
                    isScanningSadp = true,
                    sadpMessage = "Đang gửi gói dò SADP UDP 37020 trong mạng LAN..."
                )
            }
            val found = hikActivationEngine.discoverSadpDevices()
            val msg = if (found.isEmpty()) {
                "Không thấy thiết bị Hikvision phản hồi SADP. Hãy đảm bảo điện thoại nối cùng WiFi/Switch với Camera/NVR hoặc nhập IP mặc định 192.168.1.64."
            } else {
                val inactiveCount = found.count { !it.isActivated }
                "Tìm thấy ${found.size} thiết bị Hikvision ($inactiveCount chưa kích hoạt). Chạm để chọn."
            }
            _hikActivationState.update {
                it.copy(
                    isScanningSadp = false,
                    sadpDevices = found,
                    sadpMessage = msg
                )
            }
        }
    }

    fun selectHikSadpDevice(device: HikSadpDevice) {
        _hikActivationState.update {
            it.copy(
                ip = device.ip,
                port = device.port.toString(),
                checkedStatus = if (device.isActivated) HikActivationStatus.ACTIVE else HikActivationStatus.INACTIVE,
                lastResult = null
            )
        }
    }

    fun checkHikActivationStatus() {
        val st = _hikActivationState.value
        if (st.isBusy) return
        val portNum = st.port.toIntOrNull() ?: 80
        viewModelScope.launch {
            _hikActivationState.update { it.copy(isBusy = true, lastResult = null) }
            val result = hikActivationEngine.checkActivationStatus(st.ip, portNum)
            _hikActivationState.update {
                it.copy(
                    isBusy = false,
                    checkedStatus = result.status,
                    lastResult = result
                )
            }
        }
    }

    fun generateStrongHikPassword() {
        val generated = HikvisionActivationEngine.generateStrongPassword()
        _hikActivationState.update {
            it.copy(newPassword = generated, confirmPassword = generated)
        }
    }

    fun activateHikDevice() {
        val st = _hikActivationState.value
        if (st.isBusy) return
        val portNum = st.port.toIntOrNull() ?: 80
        viewModelScope.launch {
            _hikActivationState.update { it.copy(isBusy = true, lastResult = null) }
            val result = hikActivationEngine.activateDevice(st.ip, portNum, st.newPassword)
            _hikActivationState.update {
                it.copy(
                    isBusy = false,
                    checkedStatus = result.status.takeIf { s -> s != HikActivationStatus.UNKNOWN } ?: it.checkedStatus,
                    lastResult = result
                )
            }
        }
    }

    fun openQuickConfigFromHikActivation() {
        val st = _hikActivationState.value
        val net = _networkInfo.value
        _quickConfigState.update { cur ->
            cur.copy(
                ip = st.ip.trim(),
                port = st.port.trim().ifBlank { "80" },
                username = "admin",
                password = st.newPassword,
                staticIp = st.ip.trim(),
                gatewayIp = net.gatewayIp.takeIf { it != "--" } ?: cur.gatewayIp,
                dnsIp = net.dnsServers.firstOrNull() ?: cur.dnsIp,
                lastResult = null
            )
        }
        _requestedCameraTab.value = 4
    }

    override fun onCleared() {
        super.onCleared()
        lanScanJob?.cancel()
        wifiScanJob?.cancel()
        pingJob?.cancel()
        speedTestJob?.cancel()
        tracerouteJob?.cancel()
        githubDownloadJob?.cancel()
    }
}
