package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

data class SecurityHeaderItem(
    val name: String,
    val value: String?,
    val isPresent: Boolean
)

data class WebSecurityResult(
    val normalizedUrl: String,
    val httpCode: Int? = null,
    val tlsVersion: String? = null,
    val cipherSuite: String? = null,
    val serverHeader: String? = null,
    val certSubjectCn: String? = null,
    val certIssuerCn: String? = null,
    val certExpiresAt: String? = null,
    val certDaysRemaining: Long? = null,
    val certSha256Short: String? = null,
    val headers: List<SecurityHeaderItem> = emptyList(),
    val error: String? = null
) {
    val securityScore: Int
        get() = headers.count { it.isPresent }

    val maxSecurityScore: Int
        get() = headers.size
}

class WebSecurityChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun inspect(rawTarget: String): WebSecurityResult = withContext(Dispatchers.IO) {
        val url = normalizeHttpsUrl(rawTarget)
            ?: return@withContext WebSecurityResult(
                normalizedUrl = rawTarget.trim(),
                error = "Tên miền hoặc URL không hợp lệ (ví dụ: google.com hoặc camera.tenmien.vn)"
            )

        return@withContext runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LTP-TechNet-Inspector/1.0")
                .build()

            client.newCall(req).execute().use { resp ->
                val handshake = resp.handshake
                val tlsVersion = handshake?.tlsVersion?.javaName
                val cipherSuite = handshake?.cipherSuite?.javaName
                val leafCert = handshake?.peerCertificates?.firstOrNull() as? X509Certificate

                val subjectCn = leafCert?.subjectX500Principal?.name?.let { extractCommonName(it) }
                val issuerCn = leafCert?.issuerX500Principal?.name?.let { extractCommonName(it) }
                val expiresDate = leafCert?.notAfter
                val daysLeft = expiresDate?.let { computeDaysRemaining(it.time, System.currentTimeMillis()) }
                val dateStr = expiresDate?.let {
                    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(it)
                }
                val certThumb = leafCert?.encoded?.let {
                    GitHubUpdateChecker.shortFingerprint(GitHubUpdateChecker.sha256Hex(it))
                }

                val headerItems = inspectSecurityHeaders { name -> resp.header(name) }

                WebSecurityResult(
                    normalizedUrl = resp.request.url.toString(),
                    httpCode = resp.code,
                    tlsVersion = tlsVersion,
                    cipherSuite = cipherSuite,
                    serverHeader = resp.header("Server"),
                    certSubjectCn = subjectCn,
                    certIssuerCn = issuerCn,
                    certExpiresAt = dateStr,
                    certDaysRemaining = daysLeft,
                    certSha256Short = certThumb,
                    headers = headerItems
                )
            }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            val msg = when (err) {
                is SSLPeerUnverifiedException, is SSLHandshakeException ->
                    "Chứng chỉ SSL không hợp lệ, tự ký hoặc đã hết hạn (${err.localizedMessage ?: "SSL error"})."
                else -> "Không kết nối được HTTPS tới $url: ${err.localizedMessage ?: "Timeout / bị chặn"}"
            }
            WebSecurityResult(
                normalizedUrl = url,
                error = msg
            )
        }
    }

    companion object {
        val TRACKED_HEADERS = listOf(
            "Strict-Transport-Security",
            "X-Frame-Options",
            "Content-Security-Policy",
            "X-Content-Type-Options"
        )

        fun normalizeHttpsUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank() || trimmed.contains(' ') || trimmed.contains('\n')) return null
            val withoutScheme = when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
                else -> trimmed
            }
            val hostPart = withoutScheme.substringBefore('/').substringBefore('?').substringBefore(':')
            if (hostPart.isBlank() || !hostPart.contains('.')) return null
            val validHost = Regex("^[a-zA-Z0-9.-]+$").matches(hostPart)
            if (!validHost) return null
            return "https://$withoutScheme"
        }

        fun extractCommonName(dn: String): String {
            val match = Regex("(?:^|,\\s*)CN=([^,]+)", RegexOption.IGNORE_CASE).find(dn)
            val value = match?.groupValues?.getOrNull(1)?.trim()
            return if (!value.isNullOrBlank()) value else dn.take(48)
        }

        fun computeDaysRemaining(expiryMillis: Long, nowMillis: Long): Long {
            val diff = expiryMillis - nowMillis
            return TimeUnit.MILLISECONDS.toDays(diff)
        }

        fun inspectSecurityHeaders(headerLookup: (String) -> String?): List<SecurityHeaderItem> {
            return TRACKED_HEADERS.map { name ->
                val value = headerLookup(name)?.trim()
                SecurityHeaderItem(
                    name = name,
                    value = value?.takeIf { it.isNotBlank() },
                    isPresent = !value.isNullOrBlank()
                )
            }
        }
    }
}
