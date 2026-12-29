package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class GitHubUpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    NEEDS_REPO,
    ERROR
}

data class GitHubUpdateState(
    val status: GitHubUpdateStatus = GitHubUpdateStatus.IDLE,
    val latestTag: String? = null,
    val downloadUrl: String? = null,
    val apiAssetUrl: String? = null,
    val releasePageUrl: String? = null,
    val releaseNotes: String? = null,
    val isDirectApkAsset: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val signatureMismatch: Boolean = false,
    val installedCertSha256: String? = null,
    val apkCertSha256: String? = null,
    val message: String = "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
)

class GitHubUpdateChecker {

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun checkLatestRelease(
        rawRepo: String,
        authToken: String = ""
    ): GitHubUpdateState = withContext(Dispatchers.IO) {
        val repoSlug = normalizeRepoSlug(rawRepo)
            ?: return@withContext GitHubUpdateState(
                status = GitHubUpdateStatus.NEEDS_REPO,
                message = "Nhập tên kho GitHub (ví dụ: username/TechNet) để kiểm tra bản mới miễn phí."
            )
        val cleanToken = authToken.trim()

        runCatching {
            val reqBuilder = Request.Builder()
                .url("https://api.github.com/repos/$repoSlug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "LTP-TechNet-Android/${BuildConfig.VERSION_NAME}")
            if (cleanToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $cleanToken")
            }

            apiClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    return@withContext GitHubUpdateState(
                        status = GitHubUpdateStatus.ERROR,
                        message = "GitHub Token không hợp lệ hoặc đã hết hạn (HTTP 401)."
                    )
                }
                if (resp.code == 403) {
                    return@withContext GitHubUpdateState(
                        status = GitHubUpdateStatus.ERROR,
                        message = "GitHub từ chối truy cập (HTTP 403). Kiểm tra quyền Token (Contents: Read-only) hoặc thử lại sau."
                    )
                }
                if (resp.code == 404) {
                    val hint = if (cleanToken.isBlank()) {
                        "Không tìm thấy Release hoặc kho $repoSlug đang ở chế độ Riêng tư (Private). Hãy chuyển kho sang Public hoặc nhập GitHub Token (quyền Contents: Read-only)."
                    } else {
                        "Không tìm thấy bản Release trên $repoSlug. Hãy kiểm tra tên kho, quyền Token (Contents: Read-only) và đảm bảo GitHub Actions đã xuất bản Release."
                    }
                    return@withContext GitHubUpdateState(
                        status = GitHubUpdateStatus.ERROR,
                        message = hint
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext GitHubUpdateState(
                        status = GitHubUpdateStatus.ERROR,
                        message = "Không kiểm tra được GitHub (HTTP ${resp.code})."
                    )
                }

                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                val releasePageUrl = json.optString("html_url").trim().ifBlank { null }
                val notes = json.optString("body").trim().ifBlank { null }

                var apkBrowserUrl: String? = null
                var apkApiUrl: String? = null
                var apkSize = 0L
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkBrowserUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            apkApiUrl = asset.optString("url").takeIf { it.isNotBlank() }
                            apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                            break
                        }
                    }
                }

                val targetUrl = apkBrowserUrl ?: releasePageUrl
                val isNewer = isRemoteVersionNewer(
                    remoteTag = tagName,
                    currentVersionName = BuildConfig.VERSION_NAME
                )

                if (isNewer && targetUrl != null) {
                    GitHubUpdateState(
                        status = GitHubUpdateStatus.AVAILABLE,
                        latestTag = tagName,
                        downloadUrl = targetUrl,
                        apiAssetUrl = apkApiUrl,
                        releasePageUrl = releasePageUrl,
                        releaseNotes = notes,
                        isDirectApkAsset = apkBrowserUrl != null || apkApiUrl != null,
                        totalBytes = apkSize,
                        message = "Có phiên bản mới $tagName trên GitHub (hiện tại v${BuildConfig.VERSION_NAME})."
                    )
                } else {
                    GitHubUpdateState(
                        status = GitHubUpdateStatus.UP_TO_DATE,
                        latestTag = tagName.ifBlank { BuildConfig.VERSION_NAME },
                        downloadUrl = targetUrl,
                        apiAssetUrl = apkApiUrl,
                        releasePageUrl = releasePageUrl,
                        isDirectApkAsset = apkBrowserUrl != null || apkApiUrl != null,
                        message = "Bạn đang dùng bản mới nhất v${BuildConfig.VERSION_NAME} (GitHub: ${tagName.ifBlank { "v${BuildConfig.VERSION_NAME}" }})."
                    )
                }
            }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            GitHubUpdateState(
                status = GitHubUpdateStatus.ERROR,
                message = "Lỗi kết nối GitHub: ${err.localizedMessage ?: "Kiểm tra lại mạng"}"
            )
        }
    }

    /**
     * Downloads an APK asset strictly from GitHub HTTPS hosts into cacheDir/updates/
     * for internal sideloading via Android's system package installer confirmation dialog.
     */
    suspend fun downloadApk(
        context: Context,
        url: String,
        tag: String?,
        authToken: String = "",
        onProgress: (downloadedBytes: Long, totalBytes: Long, progress: Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isAllowedApkDownloadUrl(url)) {
            return@withContext Result.failure(
                IllegalArgumentException("Liên kết tải APK không thuộc máy chủ GitHub HTTPS hợp lệ.")
            )
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean previous cached updates to avoid filling device storage
        updatesDir.listFiles()?.forEach { oldFile ->
            runCatching { oldFile.delete() }
        }

        val safeTag = sanitizeVersionTag(tag)
        val partFile = File(updatesDir, "LTP-TechNet-$safeTag.apk.part")
        val finalFile = File(updatesDir, "LTP-TechNet-$safeTag.apk")
        val cleanToken = authToken.trim()

        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "LTP-TechNet-Android/${BuildConfig.VERSION_NAME}")
            if (cleanToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $cleanToken")
            }

            downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Tải APK thất bại (HTTP ${resp.code}).")
                    )
                }
                val finalUrl = resp.request.url.toString()
                if (!isAllowedApkDownloadUrl(finalUrl)) {
                    return@withContext Result.failure(
                        SecurityException("Đường dẫn chuyển hướng không hợp lệ.")
                    )
                }
                val body = resp.body ?: return@withContext Result.failure(
                    IllegalStateException("Máy chủ GitHub không trả về dữ liệu file APK.")
                )
                val totalBytes = body.contentLength().coerceAtLeast(0L)
                var downloaded = 0L
                var lastEmitMs = 0L
                val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastEmitMs >= 100L) {
                                lastEmitMs = nowMs
                                val progress = if (totalBytes > 0L) {
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                onProgress(downloaded, totalBytes, progress)
                            }
                        }
                        output.flush()
                    }
                }

                if (!isActive) {
                    runCatching { partFile.delete() }
                    throw CancellationException("Người dùng đã hủy tải bản cập nhật.")
                }

                if (downloaded < 1024L || !hasValidApkHeader(partFile)) {
                    runCatching { partFile.delete() }
                    return@withContext Result.failure(
                        IllegalStateException("File tải về không phải APK hợp lệ. Vui lòng thử lại hoặc mở trình duyệt.")
                    )
                }

                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    runCatching { partFile.delete() }
                }
                onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded, 1f)
                Result.success(finalFile)
            }
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            Result.failure(t)
        }
    }

    companion object {
        fun normalizeRepoSlug(raw: String): String? {
            val trimmed = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
            val parts = trimmed.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            val owner = parts[0]
            val repo = parts[1]
            val validPattern = Regex("^[A-Za-z0-9_.-]+$")
            return if (validPattern.matches(owner) && validPattern.matches(repo)) "$owner/$repo" else null
        }

        fun isRemoteVersionNewer(remoteTag: String, currentVersionName: String): Boolean {
            val remoteParts = parseVersionNumbers(remoteTag)
            val currentParts = parseVersionNumbers(currentVersionName)
            if (remoteParts.isEmpty() || currentParts.isEmpty()) {
                val cleanRemote = remoteTag.trim().removePrefix("v").removePrefix("V")
                val cleanCurrent = currentVersionName.trim().removePrefix("v").removePrefix("V")
                return cleanRemote.isNotBlank() && cleanRemote != cleanCurrent
            }
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        fun isAllowedApkDownloadUrl(url: String): Boolean {
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            return host == "github.com" ||
                host == "api.github.com" ||
                host.endsWith(".githubusercontent.com")
        }

        fun sanitizeVersionTag(rawTag: String?): String {
            val clean = rawTag.orEmpty().trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
            return clean.ifBlank { "latest" }
        }

        fun isApkHeaderBytes(header: ByteArray): Boolean {
            return header.size >= 4 &&
                header[0] == 0x50.toByte() && // P
                header[1] == 0x4B.toByte() && // K
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }

        private fun hasValidApkHeader(file: File): Boolean = runCatching {
            val header = ByteArray(4)
            file.inputStream().use { input ->
                if (input.read(header) < 4) return@runCatching false
            }
            isApkHeaderBytes(header)
        }.getOrDefault(false)

        private fun parseVersionNumbers(raw: String): List<Int> {
            val clean = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
            return clean.split('.').mapNotNull { it.trim().toIntOrNull() }
        }

        fun canInstallUnknownApps(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
        }

        fun openInstallPermissionSettings(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    Toast.makeText(
                        context,
                        "Hãy vào Cài đặt → Ứng dụng → LTP TechNet → Cài đặt ứng dụng không xác định.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        fun installApk(context: Context, apkFile: File): Boolean {
            if (!apkFile.exists()) {
                Toast.makeText(context, "Không tìm thấy file APK đã tải. Hãy tải lại.", Toast.LENGTH_SHORT).show()
                return false
            }
            if (!canInstallUnknownApps(context)) {
                Toast.makeText(
                    context,
                    "Bật quyền 'Cài đặt từ nguồn này' cho LTP TechNet rồi bấm Cài đặt ngay.",
                    Toast.LENGTH_LONG
                ).show()
                openInstallPermissionSettings(context)
                return false
            }
            return runCatching {
                val apkUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                true
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Không mở được trình cài đặt Android: ${err.localizedMessage ?: "Lỗi"}",
                    Toast.LENGTH_LONG
                ).show()
            }.getOrDefault(false)
        }

        @Suppress("DEPRECATION")
        fun getInstalledCertSha256(context: Context): String? = runCatching {
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching null
            sha256Hex(certBytes)
        }.getOrNull()

        @Suppress("DEPRECATION")
        fun getApkCertSha256(context: Context, apkFile: File): String? = runCatching {
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            } ?: return@runCatching null
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching null
            sha256Hex(certBytes)
        }.getOrNull()

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString(":") { "%02X".format(it) }
        }

        fun shortFingerprint(sha256: String?): String {
            if (sha256.isNullOrBlank()) return "Không rõ"
            return sha256.split(':').take(4).joinToString(":")
        }

        fun openDownloadUrl(context: Context, url: String) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.onFailure {
                Toast.makeText(context, "Không mở được trình duyệt để tải APK", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
