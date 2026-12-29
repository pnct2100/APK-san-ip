package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.GitHubUpdateChecker
import com.example.data.GitHubUpdateState
import com.example.data.GitHubUpdateStatus
import com.example.data.InAppUpdateState
import com.example.data.PlayUpdateController
import com.example.data.UpdateStatus
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    updateState: InAppUpdateState = InAppUpdateState(),
    githubRepo: String = "",
    githubToken: String = "",
    githubUpdateState: GitHubUpdateState = GitHubUpdateState(),
    autoDownloadUpdate: Boolean = true,
    isCloudSyncConfigured: Boolean = false,
    userEmail: String? = null,
    onToggleTheme: () -> Unit,
    onToggleAutoDownloadUpdate: (Boolean) -> Unit = {},
    onSignOut: () -> Unit = {},
    onGithubRepoChange: (String) -> Unit = {},
    onGithubTokenChange: (String) -> Unit = {},
    onCheckGithubUpdate: (String, String) -> Unit = { _, _ -> },
    onDownloadGithubUpdate: () -> Unit = {},
    onCancelGithubDownload: () -> Unit = {},
    onInstallGithubApk: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onStartAvailableUpdate: () -> Unit = {},
    onCompleteDownloadedUpdate: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val installedCertShort = remember(context) {
        GitHubUpdateChecker.shortFingerprint(GitHubUpdateChecker.getInstalledCertSha256(context))
    }
    var repoInput by remember { mutableStateOf(githubRepo) }
    var tokenInput by remember { mutableStateOf(githubToken) }
    var showToken by remember { mutableStateOf(false) }

    LaunchedEffect(githubRepo) {
        if (repoInput.isBlank() && githubRepo.isNotBlank()) repoInput = githubRepo
    }
    LaunchedEffect(githubToken) {
        if (tokenInput.isBlank() && githubToken.isNotBlank()) tokenInput = githubToken
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. LTP Brand Identity Card
        item {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .testTag("ltp_brand_banner_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ltp_logo_full),
                        contentDescription = "Logo Long Thiên Phát — Uy tín tạo niềm tin",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(120.dp)
                            .height(98.dp)
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "LTP TechNet",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = Color(0xFFE0F2FE),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "Phiên bản v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color(0xFF0284C7),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "Công cụ quét mạng LAN, đo tốc độ, WiFi & cấu hình nhanh Camera/Đầu ghi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        }

        // 2. Direct GitHub APK Updater Card (Primary Update Test Flow)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = when (githubUpdateState.status) {
                            GitHubUpdateStatus.AVAILABLE, GitHubUpdateStatus.READY_TO_INSTALL -> EmeraldOk.copy(alpha = 0.65f)
                            GitHubUpdateStatus.ERROR -> CoralError.copy(alpha = 0.6f)
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        },
                        shape = RoundedCornerShape(18.dp)
                    )
                    .testTag("github_update_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NewReleases,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Cập nhật trực tiếp từ GitHub",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        val browserUrl = githubUpdateState.releasePageUrl ?: githubUpdateState.downloadUrl
                        if (!browserUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = { GitHubUpdateChecker.openDownloadUrl(context, browserUrl) },
                                modifier = Modifier.testTag("open_github_release_browser_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Mở trang tải trên trình duyệt",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = githubUpdateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (githubUpdateState.status) {
                            GitHubUpdateStatus.AVAILABLE,
                            GitHubUpdateStatus.READY_TO_INSTALL -> EmeraldOk
                            GitHubUpdateStatus.ERROR -> CoralError
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )

                    if (githubUpdateState.status == GitHubUpdateStatus.DOWNLOADING) {
                        if (githubUpdateState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { githubUpdateState.downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    val notes = githubUpdateState.releaseNotes
                    if (!notes.isNullOrBlank() &&
                        (githubUpdateState.status == GitHubUpdateStatus.AVAILABLE ||
                            githubUpdateState.status == GitHubUpdateStatus.READY_TO_INSTALL)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("installed_cert_fingerprint_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Chữ ký bản đang cài (SHA-256):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = installedCertShort,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tự động tải APK khi có bản mới",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Mở app tự kiểm tra, tải nền & gọi trình cài đặt",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoDownloadUpdate,
                            onCheckedChange = onToggleAutoDownloadUpdate,
                            modifier = Modifier.testTag("auto_download_update_switch")
                        )
                    }

                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = {
                            repoInput = it
                            onGithubRepoChange(it)
                        },
                        label = { Text("Kho GitHub (vd: pnct2100/APK-san-ip)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = {
                            tokenInput = it
                            onGithubTokenChange(it)
                        },
                        label = { Text("GitHub Token (chỉ cần nếu kho Private)") },
                        placeholder = { Text("github_pat_...") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showToken) "Ẩn Token" else "Hiện Token",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_token_input")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (githubUpdateState.status == GitHubUpdateStatus.DOWNLOADING) {
                            OutlinedButton(
                                onClick = onCancelGithubDownload,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_github_download_button")
                            ) {
                                Text("Hủy tải bản cập nhật")
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { onCheckGithubUpdate(repoInput, tokenInput) },
                                enabled = githubUpdateState.status != GitHubUpdateStatus.CHECKING,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("check_github_update_button")
                            ) {
                                Text(
                                    if (githubUpdateState.status == GitHubUpdateStatus.CHECKING) "Đang kiểm tra..."
                                    else "Kiểm tra mới"
                                )
                            }

                            when (githubUpdateState.status) {
                                GitHubUpdateStatus.AVAILABLE -> if (!githubUpdateState.downloadUrl.isNullOrBlank()) {
                                    Button(
                                        onClick = onDownloadGithubUpdate,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("download_github_apk_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Cập nhật ${githubUpdateState.latestTag ?: ""}")
                                    }
                                }

                                GitHubUpdateStatus.READY_TO_INSTALL -> {
                                    if (githubUpdateState.signatureMismatch) {
                                        val releaseUrl = githubUpdateState.releasePageUrl ?: githubUpdateState.downloadUrl
                                        if (!releaseUrl.isNullOrBlank()) {
                                            Button(
                                                onClick = { GitHubUpdateChecker.openDownloadUrl(context, releaseUrl) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("open_release_signature_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Tải từ trình duyệt")
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = onInstallGithubApk,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("install_github_apk_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SystemUpdate,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Cài đặt ngay")
                                        }
                                    }
                                }

                                else -> Unit
                            }
                        }
                    }

                    if (githubUpdateState.signatureMismatch) {
                        Surface(
                            color = AmberWarn.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AmberWarn.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .testTag("github_signature_mismatch_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val installedShort = GitHubUpdateChecker.shortFingerprint(githubUpdateState.installedCertSha256)
                                val apkShort = GitHubUpdateChecker.shortFingerprint(githubUpdateState.apkCertSha256)
                                Text(
                                    text = "Khác chữ ký số ($installedShort ≠ $apkShort):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarn
                                )
                                Text(
                                    text = "1. Bấm 'Tải từ trình duyệt' để lưu APK vào thư mục Tải xuống.\n2. Gỡ app LTP TechNet cũ đúng 1 lần rồi mở APK vừa tải.\n3. Khi chữ ký trên Release khớp với dòng 'Chữ ký bản đang cài' ở trên, các bản sau sẽ tự cài đè.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Appearance & Play Store Update Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Giao diện tối (Dark Mode)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Tương phản cao theo phong cách FastNet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = { onToggleTheme() },
                            modifier = Modifier.testTag("settings_dark_mode_switch")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                when (updateState.status) {
                                    UpdateStatus.AVAILABLE -> onStartAvailableUpdate()
                                    UpdateStatus.DOWNLOADED -> onCompleteDownloadedUpdate()
                                    else -> onCheckForUpdates()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("check_play_update_button")
                        ) {
                            Text(
                                when (updateState.status) {
                                    UpdateStatus.AVAILABLE -> "Cập nhật Google Play"
                                    UpdateStatus.DOWNLOADED -> "Khởi động lại để cài"
                                    else -> "Kiểm tra Google Play"
                                }
                            )
                        }
                        OutlinedButton(
                            onClick = { PlayUpdateController.openPlayStoreListing(context) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_play_store_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Mở Google Play",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Optional Firebase Account Card
        if (isCloudSyncConfigured) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Đã đăng nhập Google",
                                tint = EmeraldOk,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Tài khoản đã liên kết", style = MaterialTheme.typography.labelLarge, color = EmeraldOk)
                                Text(
                                    text = userEmail?.ifBlank { "Tài khoản Google" } ?: "Tài khoản Google",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Đăng xuất")
                        }
                    }
                }
            }
        }
    }
}
