package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    DOWNLOADED,
    UNAVAILABLE_SIDE_LOADED
}

data class InAppUpdateState(
    val status: UpdateStatus = UpdateStatus.IDLE,
    val availableVersionCode: Int? = null,
    val downloadProgress: Float = 0f,
    val statusMessage: String = "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
)

class PlayUpdateController(private val context: Context) {

    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(context)

    private val _state = MutableStateFlow(InAppUpdateState())
    val state: StateFlow<InAppUpdateState> = _state.asStateFlow()

    private var cachedAppUpdateInfo: AppUpdateInfo? = null
    private var launcher: ActivityResultLauncher<IntentSenderRequest>? = null

    private val installStateListener = InstallStateUpdatedListener { installState ->
        when (installState.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                val total = installState.totalBytesToDownload().coerceAtLeast(1L)
                val downloaded = installState.bytesDownloaded()
                val pct = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                _state.value = _state.value.copy(
                    status = UpdateStatus.DOWNLOADING,
                    downloadProgress = pct,
                    statusMessage = "Đang tải bản cập nhật (${(pct * 100).toInt()}%)..."
                )
            }
            InstallStatus.DOWNLOADED -> {
                _state.value = _state.value.copy(
                    status = UpdateStatus.DOWNLOADED,
                    downloadProgress = 1f,
                    statusMessage = "Đã tải xong bản cập nhật! Nhấn Khởi động lại để cài đặt."
                )
            }
            InstallStatus.CANCELED, InstallStatus.FAILED -> {
                _state.value = _state.value.copy(
                    status = UpdateStatus.IDLE,
                    statusMessage = "Đã hủy hoặc chưa thể tải cập nhật từ Google Play."
                )
            }
            InstallStatus.INSTALLED -> {
                _state.value = _state.value.copy(
                    status = UpdateStatus.UP_TO_DATE,
                    statusMessage = "Ứng dụng đã được cập nhật phiên bản mới nhất."
                )
            }
            else -> Unit
        }
    }

    fun attachLauncher(resultLauncher: ActivityResultLauncher<IntentSenderRequest>) {
        launcher = resultLauncher
        appUpdateManager.registerListener(installStateListener)
    }

    fun detach() {
        runCatching { appUpdateManager.unregisterListener(installStateListener) }
        launcher = null
    }

    fun checkForUpdates(autoTriggerFlexible: Boolean = true) {
        _state.value = _state.value.copy(
            status = UpdateStatus.CHECKING,
            statusMessage = "Đang kiểm tra bản cập nhật trên Google Play..."
        )

        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                cachedAppUpdateInfo = info
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> {
                        _state.value = _state.value.copy(
                            status = UpdateStatus.DOWNLOADED,
                            downloadProgress = 1f,
                            statusMessage = "Bản cập nhật đã sẵn sàng. Nhấn Khởi động lại để hoàn tất."
                        )
                    }
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        _state.value = _state.value.copy(
                            status = UpdateStatus.DOWNLOADING,
                            statusMessage = "Đang tiếp tục cập nhật từ Google Play..."
                        )
                        startUpdateFlow(info, AppUpdateType.IMMEDIATE)
                    }
                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> {
                        _state.value = _state.value.copy(
                            status = UpdateStatus.AVAILABLE,
                            availableVersionCode = info.availableVersionCode(),
                            statusMessage = "Có phiên bản mới (Build ${info.availableVersionCode()}) trên Google Play!"
                        )
                        if (autoTriggerFlexible && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                            startUpdateFlow(info, AppUpdateType.FLEXIBLE)
                        } else if (autoTriggerFlexible && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                            startUpdateFlow(info, AppUpdateType.IMMEDIATE)
                        }
                    }
                    else -> {
                        _state.value = _state.value.copy(
                            status = UpdateStatus.UP_TO_DATE,
                            statusMessage = "Bạn đang dùng phiên bản mới nhất v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})."
                        )
                    }
                }
            }
            .addOnFailureListener {
                _state.value = _state.value.copy(
                    status = UpdateStatus.UNAVAILABLE_SIDE_LOADED,
                    statusMessage = "v${BuildConfig.VERSION_NAME} • Tự động cập nhật sẽ kích hoạt khi cài từ Google Play."
                )
            }
    }

    fun startAvailableUpdate() {
        val info = cachedAppUpdateInfo ?: return
        val type = when {
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> return
        }
        startUpdateFlow(info, type)
    }

    private fun startUpdateFlow(info: AppUpdateInfo, updateType: Int) {
        val activeLauncher = launcher ?: return
        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                activeLauncher,
                AppUpdateOptions.newBuilder(updateType).build()
            )
        }
    }

    fun completeDownloadedUpdate() {
        appUpdateManager.completeUpdate()
    }

    fun onActivityResultCancelled() {
        _state.value = _state.value.copy(
            status = UpdateStatus.AVAILABLE,
            statusMessage = "Bản cập nhật đang chờ trên Google Play."
        )
    }

    companion object {
        fun openPlayStoreListing(context: Context) {
            val packageId = context.packageName
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageId"))
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageId")
            )
            runCatching {
                context.startActivity(marketIntent)
            }.recoverCatching {
                context.startActivity(webIntent)
            }.onFailure {
                Toast.makeText(context, "Không tìm thấy Google Play Store trên thiết bị", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
