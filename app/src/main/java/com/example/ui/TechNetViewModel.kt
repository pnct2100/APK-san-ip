package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FieldPreferencesRepository
import com.example.data.GitHubUpdateChecker
import com.example.data.GitHubUpdateState
import com.example.data.GitHubUpdateStatus
import com.example.data.LanScannerEngine
import com.example.data.NetworkMonitorEngine
import com.example.data.QrPayloadParser
import com.example.data.WifiAnalyzerEngine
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    private val githubChecker = GitHubUpdateChecker()

    val isDarkTheme: StateFlow<Boolean> = prefsRepo.isDarkTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val checklistItems: StateFlow<List<ChecklistItemState>> = prefsRepo.checklistItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FieldPreferencesRepository.defaultChecklist())

    val handoverNote: StateFlow<String> = prefsRepo.handoverNote
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val githubRepo: StateFlow<String> = prefsRepo.githubRepo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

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

    private var lanScanJob: Job? = null
    private var wifiScanJob: Job? = null
    private var pingJob: Job? = null
    private var cachedWanIp: String? = null
    private var hasUserEditedSubnet: Boolean = false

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
    }

    private fun startLiveNetworkTelemetry() {
        viewModelScope.launch {
            while (isActive) {
                val info = lanEngine.getActiveNetworkInfo(cachedWanIp)
                _networkInfo.value = info
                if (!hasUserEditedSubnet && info.localIp != "--" && info.localIp.count { it == '.' } == 3) {
                    _customSubnetPrefix.value = info.subnetPrefix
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

    fun checkGitHubUpdate(overrideRepo: String? = null) {
        val target = (overrideRepo ?: githubRepo.value).trim()
        val normalized = GitHubUpdateChecker.normalizeRepoSlug(target)
        if (normalized != null && normalized != githubRepo.value) {
            viewModelScope.launch { prefsRepo.setGithubRepo(normalized) }
        }
        viewModelScope.launch {
            _githubUpdateState.value = GitHubUpdateState(
                status = GitHubUpdateStatus.CHECKING,
                message = "Đang kiểm tra bản phát hành mới trên GitHub..."
            )
            _githubUpdateState.value = githubChecker.checkLatestRelease(target)
        }
    }

    fun buildHandoverReportText(): String {
        val net = _networkInfo.value
        val items = checklistItems.value
        val doneCount = items.count { it.isDone }
        val cameras = _discoveredDevices.value.filter {
            it.category == DeviceCategory.CAMERA || it.category == DeviceCategory.NVR_DVR
        }
        val sb = StringBuilder()
        sb.appendLine("=== BIÊN BẢN KIỂM TRA & BÀN GIAO KỸ THUẬT ===")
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

    override fun onCleared() {
        super.onCleared()
        lanScanJob?.cancel()
        wifiScanJob?.cancel()
        pingJob?.cancel()
    }
}
