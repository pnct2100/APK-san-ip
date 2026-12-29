package com.example.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.GitHubUpdateStatus
import com.example.data.InAppUpdateState
import com.example.data.SiteRecordsRepository
import com.example.data.UpdateStatus
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraToolsScreen
import com.example.ui.screens.ChecklistScreen
import com.example.ui.screens.DashboardLanScreen
import com.example.ui.screens.NetworkMonitorScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.WifiAnalyzerScreen
import com.example.ui.components.copyToClipboard
import com.example.ui.screens.authStateFlow
import com.example.ui.screens.signOutFromGoogle
import com.example.ui.theme.TechNetTheme
import kotlinx.coroutines.launch
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable
object LanRoute

@Serializable
object WifiRoute

@Serializable
object MonitorRoute

@Serializable
object ToolsRoute

@Serializable
object ChecklistRoute

@Serializable
object QrScannerRoute

private data class TopNavItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topNavItems = listOf(
    TopNavItem(LanRoute, "Quét LAN", Icons.Rounded.Radar, Icons.Outlined.Radar, "nav_lan"),
    TopNavItem(WifiRoute, "WiFi", Icons.Rounded.Wifi, Icons.Outlined.Wifi, "nav_wifi"),
    TopNavItem(MonitorRoute, "Giám sát", Icons.Rounded.NetworkCheck, Icons.Outlined.NetworkCheck, "nav_monitor"),
    TopNavItem(ToolsRoute, "Camera", Icons.Rounded.Videocam, Icons.Outlined.Videocam, "nav_tools"),
    TopNavItem(ChecklistRoute, "Bàn giao", Icons.Rounded.Checklist, Icons.Outlined.Checklist, "nav_checklist")
)

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun TechNetApp(
    viewModel: TechNetViewModel,
    updateState: InAppUpdateState = InAppUpdateState(),
    onCheckForUpdates: () -> Unit = {},
    onStartAvailableUpdate: () -> Unit = {},
    onCompleteDownloadedUpdate: () -> Unit = {}
) {
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isFirebaseConfigured = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }

    TechNetTheme(darkTheme = isDarkTheme) {
        if (!isFirebaseConfigured) {
            AuthenticatedTechNetShell(
                userId = null,
                userEmail = null,
                viewModel = viewModel,
                isDarkTheme = isDarkTheme,
                updateState = updateState,
                onCheckForUpdates = onCheckForUpdates,
                onStartAvailableUpdate = onStartAvailableUpdate,
                onCompleteDownloadedUpdate = onCompleteDownloadedUpdate
            )
        } else {
            val currentUser by remember { Firebase.auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            val user = currentUser
            if (user == null) {
                AuthScreen(onAuthSuccess = {})
            } else {
                key(user.uid) {
                    AuthenticatedTechNetShell(
                        userId = user.uid,
                        userEmail = user.email,
                        viewModel = viewModel,
                        isDarkTheme = isDarkTheme,
                        updateState = updateState,
                        onCheckForUpdates = onCheckForUpdates,
                        onStartAvailableUpdate = onStartAvailableUpdate,
                        onCompleteDownloadedUpdate = onCompleteDownloadedUpdate
                    )
                }
            }
        }
    }
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun AuthenticatedTechNetShell(
    userId: String?,
    userEmail: String?,
    viewModel: TechNetViewModel,
    isDarkTheme: Boolean,
    updateState: InAppUpdateState,
    onCheckForUpdates: () -> Unit,
    onStartAvailableUpdate: () -> Unit,
    onCompleteDownloadedUpdate: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val siteRecordsViewModel: SiteRecordsViewModel? = if (userId != null) {
        viewModel(
            key = "site_records_$userId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    SiteRecordsViewModel(
                        repository = SiteRecordsRepository(db),
                        currentUserId = userId
                    )
                }
            }
        )
    } else {
        null
    }

    val networkInfo by viewModel.networkInfo.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val deviceFilter by viewModel.deviceFilter.collectAsStateWithLifecycle()
    val isScanningLan by viewModel.isScanningLan.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val scanStatus by viewModel.scanStatus.collectAsStateWithLifecycle()
    val customSubnetPrefix by viewModel.customSubnetPrefix.collectAsStateWithLifecycle()
    val deepScanResults by viewModel.deepScanResults.collectAsStateWithLifecycle()
    val isDeepScanningIp by viewModel.isDeepScanningIp.collectAsStateWithLifecycle()

    val wifiAps by viewModel.wifiAps.collectAsStateWithLifecycle()
    val isScanningWifi by viewModel.isScanningWifi.collectAsStateWithLifecycle()
    val channelCongestion24 by viewModel.channelCongestion24.collectAsStateWithLifecycle()
    val recommended24Channel by viewModel.recommended24Channel.collectAsStateWithLifecycle()

    val pingState by viewModel.pingState.collectAsStateWithLifecycle()
    val portScanTarget by viewModel.portScanTarget.collectAsStateWithLifecycle()
    val portScanResults by viewModel.portScanResults.collectAsStateWithLifecycle()
    val isPortScanning by viewModel.isPortScanning.collectAsStateWithLifecycle()
    val dnsDomainInput by viewModel.dnsDomainInput.collectAsStateWithLifecycle()
    val dnsResult by viewModel.dnsResult.collectAsStateWithLifecycle()
    val isResolvingDns by viewModel.isResolvingDns.collectAsStateWithLifecycle()

    val cctvConfig by viewModel.cctvConfig.collectAsStateWithLifecycle()
    val rtspProbeResult by viewModel.rtspProbeResult.collectAsStateWithLifecycle()
    val isProbingRtsp by viewModel.isProbingRtsp.collectAsStateWithLifecycle()
    val storageCalc by viewModel.storageCalc.collectAsStateWithLifecycle()

    val lastQrResult by viewModel.lastQrResult.collectAsStateWithLifecycle()
    val checklistItems by viewModel.checklistItems.collectAsStateWithLifecycle()
    val handoverNote by viewModel.handoverNote.collectAsStateWithLifecycle()
    val githubRepo by viewModel.githubRepo.collectAsStateWithLifecycle()
    val githubToken by viewModel.githubToken.collectAsStateWithLifecycle()
    val githubUpdateState by viewModel.githubUpdateState.collectAsStateWithLifecycle()

    val speedTestState by viewModel.speedTestState.collectAsStateWithLifecycle()
    val tracerouteTarget by viewModel.tracerouteTarget.collectAsStateWithLifecycle()
    val tracerouteHops by viewModel.tracerouteHops.collectAsStateWithLifecycle()
    val isTracingRoute by viewModel.isTracingRoute.collectAsStateWithLifecycle()
    val wolMacInput by viewModel.wolMacInput.collectAsStateWithLifecycle()
    val wolBroadcastInput by viewModel.wolBroadcastInput.collectAsStateWithLifecycle()
    val wolResult by viewModel.wolResult.collectAsStateWithLifecycle()
    val quickConfigState by viewModel.quickConfigState.collectAsStateWithLifecycle()
    val requestedCameraTab by viewModel.requestedCameraTab.collectAsStateWithLifecycle()

    val siteRecordsState: SiteRecordsUiState = if (siteRecordsViewModel != null) {
        siteRecordsViewModel.recordsState.collectAsStateWithLifecycle().value
    } else {
        SiteRecordsUiState.Success(emptyList())
    }
    val isSavingRecord: Boolean = if (siteRecordsViewModel != null) {
        siteRecordsViewModel.isSaving.collectAsStateWithLifecycle().value
    } else {
        false
    }
    val recordActionMessage: String? = if (siteRecordsViewModel != null) {
        siteRecordsViewModel.actionMessage.collectAsStateWithLifecycle().value
    } else {
        null
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isQrRoute = currentDest?.hasRoute(QrScannerRoute::class) == true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(updateState.status) {
        if (updateState.status == UpdateStatus.DOWNLOADED) {
            val res = snackbarHostState.showSnackbar(
                message = "Bản cập nhật mới đã tải xong từ Google Play.",
                actionLabel = "Cài đặt lại",
                duration = SnackbarDuration.Indefinite
            )
            if (res == SnackbarResult.ActionPerformed) {
                onCompleteDownloadedUpdate()
            }
        }
    }

    LaunchedEffect(recordActionMessage) {
        val msg = recordActionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg)
        siteRecordsViewModel?.clearMessage()
    }

    LaunchedEffect(wolResult) {
        val res = wolResult ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = res.message)
    }

    var autoLaunchedApkPath by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(githubUpdateState.status, githubUpdateState.latestTag, githubUpdateState.downloadedApkPath) {
        when (githubUpdateState.status) {
            GitHubUpdateStatus.AVAILABLE -> {
                val tag = githubUpdateState.latestTag ?: "mới"
                val res = snackbarHostState.showSnackbar(
                    message = "Có bản cập nhật LTP TechNet $tag trên GitHub.",
                    actionLabel = "Cập nhật",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    viewModel.downloadAndInstallGitHubUpdate()
                    navigateTopLevel(ChecklistRoute)
                }
            }

            GitHubUpdateStatus.READY_TO_INSTALL -> {
                val apkPath = githubUpdateState.downloadedApkPath
                if (githubUpdateState.signatureMismatch) {
                    snackbarHostState.showSnackbar(
                        message = "Bản mới lệch chữ ký số — xem hướng dẫn trong mục Bàn giao.",
                        duration = SnackbarDuration.Long
                    )
                    navigateTopLevel(ChecklistRoute)
                } else {
                    if (!apkPath.isNullOrBlank() && autoLaunchedApkPath != apkPath) {
                        autoLaunchedApkPath = apkPath
                        viewModel.installDownloadedGitHubApk()
                    }
                    val res = snackbarHostState.showSnackbar(
                        message = "Đã tải xong bản ${githubUpdateState.latestTag ?: "mới"}.",
                        actionLabel = "Cài đặt",
                        duration = SnackbarDuration.Long
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        viewModel.installDownloadedGitHubApk()
                    }
                }
            }

            else -> Unit
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail && !isQrRoute) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topNavItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isQrRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        topNavItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = LanRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                    ) {
                        composable<LanRoute> {
                            DashboardLanScreen(
                                networkInfo = networkInfo,
                                discoveredDevices = discoveredDevices,
                                deviceFilter = deviceFilter,
                                isScanning = isScanningLan,
                                scanProgress = scanProgress,
                                scanStatus = scanStatus,
                                customSubnetPrefix = customSubnetPrefix,
                                deepScanResults = deepScanResults,
                                isDeepScanningIp = isDeepScanningIp,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = viewModel::toggleTheme,
                                onRefreshNetwork = viewModel::refreshNetworkAndWan,
                                onSubnetPrefixChange = viewModel::updateSubnetPrefix,
                                onStartScan = viewModel::startLanScan,
                                onStopScan = viewModel::stopLanScan,
                                onFilterChange = viewModel::setDeviceFilter,
                                onOpenQrScanner = { navController.navigate(QrScannerRoute) },
                                onPingIp = { ip ->
                                    viewModel.startPingToHost(ip)
                                    navigateTopLevel(MonitorRoute)
                                },
                                onOpenRtspForDevice = { device ->
                                    viewModel.prefillCameraFromDevice(device)
                                    navigateTopLevel(ToolsRoute)
                                },
                                onDeepPortScan = viewModel::runDeepPortScanForDevice,
                                onCopyDevicesReport = {
                                    copyToClipboard(context, "Danh sách LAN", viewModel.buildLanDevicesReportText())
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã sao chép danh sách ${discoveredDevices.size} thiết bị LAN")
                                    }
                                },
                                onSendWol = { mac ->
                                    viewModel.sendWolForDevice(mac)
                                },
                                onOpenQuickConfigForDevice = { device ->
                                    viewModel.prefillQuickConfigFromDevice(device)
                                    navigateTopLevel(ToolsRoute)
                                }
                            )
                        }

                        composable<WifiRoute> {
                            WifiAnalyzerScreen(
                                networkInfo = networkInfo,
                                wifiAps = wifiAps,
                                isScanningWifi = isScanningWifi,
                                channelCongestion24 = channelCongestion24,
                                recommended24Channel = recommended24Channel,
                                onLoadCachedWifi = viewModel::loadCachedWifiResults,
                                onStartWifiScan = viewModel::startWifiScan,
                                onRefreshNetwork = viewModel::refreshNetworkAndWan
                            )
                        }

                        composable<MonitorRoute> {
                            NetworkMonitorScreen(
                                networkInfo = networkInfo,
                                discoveredDevices = discoveredDevices,
                                pingState = pingState,
                                portScanTarget = portScanTarget,
                                portScanResults = portScanResults,
                                isPortScanning = isPortScanning,
                                dnsDomainInput = dnsDomainInput,
                                dnsResult = dnsResult,
                                isResolvingDns = isResolvingDns,
                                speedTestState = speedTestState,
                                tracerouteTarget = tracerouteTarget,
                                tracerouteHops = tracerouteHops,
                                isTracingRoute = isTracingRoute,
                                wolMacInput = wolMacInput,
                                wolBroadcastInput = wolBroadcastInput,
                                wolResult = wolResult,
                                onPingTargetChange = viewModel::updatePingTarget,
                                onTogglePing = viewModel::togglePingMonitor,
                                onPortScanTargetChange = viewModel::updatePortScanTarget,
                                onRunPortScan = viewModel::runPortScan,
                                onDnsDomainChange = viewModel::updateDnsDomain,
                                onRunDnsLookup = viewModel::runDnsLookup,
                                onToggleSpeedTest = viewModel::toggleSpeedTest,
                                onTracerouteTargetChange = viewModel::updateTracerouteTarget,
                                onToggleTraceroute = viewModel::toggleTraceroute,
                                onWolMacChange = viewModel::updateWolMac,
                                onWolBroadcastChange = viewModel::updateWolBroadcast,
                                onSendWol = viewModel::sendWol
                            )
                        }

                        composable<ToolsRoute> {
                            CameraToolsScreen(
                                cctvConfig = cctvConfig,
                                rtspProbeResult = rtspProbeResult,
                                isProbingRtsp = isProbingRtsp,
                                storageCalc = storageCalc,
                                onSelectBrand = viewModel::selectCameraBrand,
                                onUpdateRtspFields = viewModel::updateRtspFields,
                                onProbeRtsp = viewModel::probeRtspConnection,
                                onUpdateStorageCalc = viewModel::updateStorageCalc,
                                onOpenQrScanner = { navController.navigate(QrScannerRoute) },
                                onPingIp = { ip ->
                                    viewModel.startPingToHost(ip)
                                    navigateTopLevel(MonitorRoute)
                                },
                                defaultSubnetIp = networkInfo.gatewayIp.takeIf { it != "--" }
                                    ?: "${networkInfo.subnetPrefix}.1",
                                networkInfo = networkInfo,
                                discoveredDevices = discoveredDevices,
                                quickConfigState = quickConfigState,
                                requestedTab = requestedCameraTab,
                                onTabHandled = viewModel::clearRequestedCameraTab,
                                onUpdateQuickConfig = viewModel::updateQuickConfig,
                                onSelectQuickConfigDevice = viewModel::prefillQuickConfigFromDevice,
                                onFetchQuickConfigInfo = viewModel::fetchQuickConfigInfo,
                                onSyncQuickConfigTime = viewModel::syncQuickConfigTime,
                                onApplyQuickConfigNetwork = viewModel::applyQuickConfigNetwork,
                                onFillQuickConfigNetwork = viewModel::fillQuickConfigFromCurrentNetwork,
                                onSuggestQuickConfigFreeIp = viewModel::suggestFreeIpForQuickConfig,
                                onRebootQuickConfigDevice = viewModel::rebootQuickConfigDevice
                            )
                        }

                        composable<ChecklistRoute> {
                            ChecklistScreen(
                                items = checklistItems,
                                handoverNote = handoverNote,
                                updateState = updateState,
                                githubRepo = githubRepo,
                                githubToken = githubToken,
                                githubUpdateState = githubUpdateState,
                                isCloudSyncConfigured = userId != null,
                                userEmail = userEmail,
                                siteRecordsState = siteRecordsState,
                                isSavingRecord = isSavingRecord,
                                networkInfo = networkInfo,
                                discoveredDevices = discoveredDevices,
                                onToggleItem = viewModel::toggleChecklistItem,
                                onNoteChange = viewModel::updateHandoverNote,
                                onResetChecklist = viewModel::resetChecklist,
                                buildShareReport = viewModel::buildHandoverReportText,
                                onSaveSiteRecord = { customerName, phone, address, ssid, gw, wan, devices, note, onSaved ->
                                    siteRecordsViewModel?.saveSiteRecord(
                                        customerName = customerName,
                                        customerPhone = phone,
                                        address = address,
                                        wifiSsid = ssid,
                                        gatewayIp = gw,
                                        wanIp = wan,
                                        deviceSummary = devices,
                                        handoverNote = note,
                                        completedChecklistCount = checklistItems.count { it.isDone },
                                        totalChecklistCount = checklistItems.size,
                                        onSuccess = onSaved
                                    )
                                },
                                onDeleteSiteRecord = { id -> siteRecordsViewModel?.deleteRecord(id) },
                                onSignOut = {
                                    signOutFromGoogle(credentialManager, scope)
                                },
                                onGithubRepoChange = viewModel::updateGithubRepo,
                                onGithubTokenChange = viewModel::updateGithubToken,
                                onCheckGithubUpdate = { repo, token -> viewModel.checkGitHubUpdate(repo, token) },
                                onDownloadGithubUpdate = viewModel::downloadAndInstallGitHubUpdate,
                                onCancelGithubDownload = viewModel::cancelGitHubDownload,
                                onInstallGithubApk = { viewModel.installDownloadedGitHubApk() },
                                onCheckForUpdates = onCheckForUpdates,
                                onStartAvailableUpdate = onStartAvailableUpdate,
                                onCompleteDownloadedUpdate = onCompleteDownloadedUpdate
                            )
                        }

                        composable<QrScannerRoute> {
                            QrScannerScreen(
                                lastQrResult = lastQrResult,
                                onQrDetected = viewModel::onQrCodeDetected,
                                onClearResult = viewModel::clearQrResult,
                                onUseIpInRtsp = { ip ->
                                    viewModel.updateRtspFields(ip = ip)
                                    navController.popBackStack()
                                    navigateTopLevel(ToolsRoute)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
