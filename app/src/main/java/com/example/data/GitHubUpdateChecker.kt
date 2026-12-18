package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class GitHubUpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    NEEDS_REPO,
    ERROR
}

data class GitHubUpdateState(
    val status: GitHubUpdateStatus = GitHubUpdateStatus.IDLE,
    val latestTag: String? = null,
    val downloadUrl: String? = null,
    val releaseNotes: String? = null,
    val message: String = "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
)

class GitHubUpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(rawRepo: String): GitHubUpdateState = withContext(Dispatchers.IO) {
        val repoSlug = normalizeRepoSlug(rawRepo)
            ?: return@withContext GitHubUpdateState(
                status = GitHubUpdateStatus.NEEDS_REPO,
                message = "Nhập tên kho GitHub (ví dụ: username/TechNet) để kiểm tra bản mới miễn phí."
            )

        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repoSlug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TechNet-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext GitHubUpdateState(
                        status = GitHubUpdateStatus.ERROR,
                        message = "Chưa có bản Release nào trên $repoSlug. Hãy chạy Actions trên GitHub trước."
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
                val releasePageUrl = json.optString("html_url").trim()
                val notes = json.optString("body").trim().ifBlank { null }

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }

                val targetUrl = apkUrl ?: releasePageUrl.takeIf { it.isNotBlank() }
                val isNewer = isRemoteVersionNewer(
                    remoteTag = tagName,
                    currentVersionName = BuildConfig.VERSION_NAME
                )

                if (isNewer && targetUrl != null) {
                    GitHubUpdateState(
                        status = GitHubUpdateStatus.AVAILABLE,
                        latestTag = tagName,
                        downloadUrl = targetUrl,
                        releaseNotes = notes,
                        message = "Có phiên bản mới $tagName trên GitHub (bản hiện tại v${BuildConfig.VERSION_NAME})!"
                    )
                } else {
                    GitHubUpdateState(
                        status = GitHubUpdateStatus.UP_TO_DATE,
                        latestTag = tagName.ifBlank { BuildConfig.VERSION_NAME },
                        downloadUrl = targetUrl,
                        message = "Bạn đang dùng bản mới nhất v${BuildConfig.VERSION_NAME} (GitHub: ${tagName.ifBlank { "v${BuildConfig.VERSION_NAME}" }})."
                    )
                }
            }
        }.getOrElse { err ->
            GitHubUpdateState(
                status = GitHubUpdateStatus.ERROR,
                message = "Lỗi kết nối GitHub: ${err.localizedMessage ?: "Kiểm tra lại mạng"}"
            )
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

        private fun parseVersionNumbers(raw: String): List<Int> {
            val clean = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
            return clean.split('.').mapNotNull { it.trim().toIntOrNull() }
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
