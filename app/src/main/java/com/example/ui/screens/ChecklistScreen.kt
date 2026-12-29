package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GitHubUpdateChecker
import com.example.data.GitHubUpdateState
import com.example.data.GitHubUpdateStatus
import com.example.data.InAppUpdateState
import com.example.data.PlayUpdateController
import com.example.data.UpdateStatus
import com.example.model.ActiveNetworkInfo
import com.example.model.ChecklistItemState
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.model.SiteRecord
import com.example.ui.SiteRecordsUiState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ChecklistScreen(
    items: List<ChecklistItemState>,
    handoverNote: String,
    updateState: InAppUpdateState = InAppUpdateState(),
    githubRepo: String = "",
    githubToken: String = "",
    githubUpdateState: GitHubUpdateState = GitHubUpdateState(),
    isCloudSyncConfigured: Boolean = true,
    userEmail: String? = null,
    siteRecordsState: SiteRecordsUiState = SiteRecordsUiState.Loading,
    isSavingRecord: Boolean = false,
    networkInfo: ActiveNetworkInfo = ActiveNetworkInfo(),
    discoveredDevices: List<DiscoveredDevice> = emptyList(),
    onToggleItem: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onResetChecklist: () -> Unit,
    buildShareReport: () -> String,
    onSaveSiteRecord: (
        customerName: String,
        customerPhone: String?,
        address: String?,
        wifiSsid: String?,
        gatewayIp: String?,
        wanIp: String?,
        deviceSummary: String?,
        handoverNote: String?,
        onSaved: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, onSaved -> onSaved() },
    onDeleteSiteRecord: (String) -> Unit = {},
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
    val doneCount = items.count { it.isDone }
    val progress = if (items.isEmpty()) 0f else doneCount.toFloat() / items.size.toFloat()

    var repoInput by remember { mutableStateOf(githubRepo) }
    var tokenInput by remember { mutableStateOf(githubToken) }
    var showToken by remember { mutableStateOf(false) }
    LaunchedEffect(githubRepo) {
        if (repoInput.isBlank() && githubRepo.isNotBlank()) {
            repoInput = githubRepo
        }
    }
    LaunchedEffect(githubToken) {
        if (tokenInput.isBlank() && githubToken.isNotBlank()) {
            tokenInput = githubToken
        }
    }

    var showSaveDialog by remember { mutableStateOf(false) }
    var recordPendingDelete by remember { mutableStateOf<SiteRecord?>(null) }

    val deviceSummaryPreview = remember(discoveredDevices) {
        if (discoveredDevices.isEmpty()) {
            null
        } else {
            val cctvCount = discoveredDevices.count {
                it.category == DeviceCategory.CAMERA || it.category == DeviceCategory.NVR_DVR
            }
            val highlights = discoveredDevices.take(5).joinToString("; ") { dev ->
                "${dev.ip} (${dev.vendorHint ?: dev.category.labelVi})"
            }
            val extra = if (discoveredDevices.size > 5) " +${discoveredDevices.size - 5} thiết bị" else ""
            "Tổng ${discoveredDevices.size} thiết bị (CCTV: $cctvCount): $highlights$extra".take(480)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Account & Cloud Sync Status Bar
        if (isCloudSyncConfigured) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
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
                                contentDescription = "Đã kết nối Cloud",
                                tint = EmeraldOk,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Đồng bộ Firebase Cloud",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldOk
                                )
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

        item {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .testTag("ltp_brand_banner_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ltp_logo_full),
                        contentDescription = "Logo Long Thiên Phát — Uy tín tạo niềm tin",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(126.dp)
                            .height(104.dp)
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "LTP TechNet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Nghiệm thu & Bàn giao",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFF0284C7)
                        )
                        Text(
                            text = "Biên bản kiểm tra Camera, Đầu ghi, Báo cháy & Mạng nội bộ chuẩn Long Thiên Phát.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tiến độ hoàn thành",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "$doneCount / ${items.size} mục",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (doneCount == items.size) EmeraldOk else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        items(items, key = { it.id }) { item ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (item.isDone) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleItem(item.id) }
                    .testTag("checklist_item_${item.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked = item.isDone,
                        onCheckedChange = { onToggleItem(item.id) }
                    )
                    Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = handoverNote,
                onValueChange = onNoteChange,
                label = { Text("Ghi chú bàn giao (User/Pass WiFi, Serial đầu ghi, Ghi chú...)") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("handover_note_input")
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isCloudSyncConfigured) {
                    Button(
                        onClick = { showSaveDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_save_site_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Lưu hồ sơ công trình lên Cloud")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onResetChecklist,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("reset_checklist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Đặt lại")
                    }

                    FilledTonalButton(
                        onClick = {
                            val report = buildShareReport()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Biên bản bàn giao kỹ thuật LTP TechNet")
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Gửi biên bản nghiệm thu"))
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("share_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Chia sẻ biên bản")
                    }
                }
            }
        }

        // Saved Cloud Site Records Section
        if (isCloudSyncConfigured) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Hồ sơ công trình đã lưu (Cloud)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Lịch sử lắp đặt, thông số mạng và ghi chú bàn giao của bạn",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (siteRecordsState) {
                SiteRecordsUiState.Loading -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Đang đồng bộ hồ sơ từ Cloud...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                is SiteRecordsUiState.Error -> {
                    item {
                        Surface(
                            color = CoralError.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = siteRecordsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = CoralError,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                is SiteRecordsUiState.Success -> {
                    if (siteRecordsState.records.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            ) {
                                Text(
                                    text = "Chưa có hồ sơ nào được lưu trên Cloud. Hãy nhấn \"Lưu hồ sơ công trình lên Cloud\" sau khi hoàn tất khảo sát và nghiệm thu.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(siteRecordsState.records, key = { it.id }) { record ->
                            SiteRecordCard(
                                record = record,
                                onShare = {
                                    val text = buildSiteRecordShareText(record)
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Hồ sơ công trình: ${record.customerName}")
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Chia sẻ hồ sơ công trình"))
                                },
                                onRequestDelete = { recordPendingDelete = record }
                            )
                        }
                    }
                }
            }
        }

        // Free GitHub Releases Update Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.NewReleases,
                                contentDescription = null,
                                tint = EmeraldOk,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Cập nhật trực tiếp từ GitHub (Nội bộ)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        val browserUrl = githubUpdateState.releasePageUrl ?: githubUpdateState.downloadUrl
                        if (!browserUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = { GitHubUpdateChecker.openDownloadUrl(context, browserUrl) },
                                modifier = Modifier.testTag("open_github_browser_button")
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
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = {
                            repoInput = it
                            onGithubRepoChange(it)
                        },
                        label = { Text("Kho GitHub (vd: user/TechNet hoặc link GitHub)") },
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
                                Text(
                                    text = "Khác chữ ký số — cách chuyển sang bản GitHub:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarn
                                )
                                Text(
                                    text = "1. Bấm 'Tải từ trình duyệt' để lưu file APK vào thư mục Tải xuống (vì gỡ app sẽ xóa file tải tạm trong app).\n2. Gỡ cài đặt app LTP TechNet cũ trên máy rồi mở file APK vừa tải.\n3. Để các bản sau cài đè tự động, hãy thêm secret DEBUG_KEYSTORE_BASE64 vào GitHub Actions.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    Text(
                        text = "Tự kiểm tra khi mở app • Khi tải xong, Android sẽ hiện hộp thoại xác nhận cài đè.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Google Play In-App Updates Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Cập nhật ứng dụng (Google Play)",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        text = updateState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (updateState.status == UpdateStatus.DOWNLOADING) {
                        LinearProgressIndicator(
                            progress = { updateState.downloadProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when (updateState.status) {
                            UpdateStatus.DOWNLOADED -> {
                                Button(
                                    onClick = onCompleteDownloadedUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("complete_update_button")
                                ) {
                                    Text("Khởi động lại & Cài")
                                }
                            }
                            UpdateStatus.AVAILABLE -> {
                                Button(
                                    onClick = onStartAvailableUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("start_update_button")
                                ) {
                                    Text("Tải cập nhật")
                                }
                            }
                            else -> {
                                FilledTonalButton(
                                    onClick = onCheckForUpdates,
                                    enabled = updateState.status != UpdateStatus.CHECKING,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("check_play_update_button")
                                ) {
                                    Text(
                                        if (updateState.status == UpdateStatus.CHECKING) "Đang kiểm tra..."
                                        else "Kiểm tra cập nhật"
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { PlayUpdateController.openPlayStoreListing(context) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_play_store_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Google Play")
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SaveSiteRecordDialog(
            networkInfo = networkInfo,
            deviceSummaryPreview = deviceSummaryPreview,
            doneCount = doneCount,
            totalCount = items.size,
            handoverNote = handoverNote,
            isSaving = isSavingRecord,
            onDismiss = { if (!isSavingRecord) showSaveDialog = false },
            onConfirmSave = { customerName, phone, address ->
                val cleanSsid = networkInfo.ssid.takeIf {
                    networkInfo.isConnected && it.isNotBlank() && it != "Chưa kết nối"
                }
                val cleanGateway = networkInfo.gatewayIp.takeIf { it.isNotBlank() && it != "--" }
                val cleanWan = networkInfo.wanIp?.takeIf { it.isNotBlank() }
                onSaveSiteRecord(
                    customerName,
                    phone.ifBlank { null },
                    address.ifBlank { null },
                    cleanSsid,
                    cleanGateway,
                    cleanWan,
                    deviceSummaryPreview,
                    handoverNote.ifBlank { null }
                ) {
                    showSaveDialog = false
                }
            }
        )
    }

    recordPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { recordPendingDelete = null },
            title = { Text("Xóa hồ sơ công trình?") },
            text = {
                Text("Bạn có chắc muốn xóa hồ sơ \"${target.customerName}\" khỏi đám mây không? Thao tác này không thể hoàn tác.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSiteRecord(target.id)
                        recordPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError),
                    modifier = Modifier.testTag("confirm_delete_site_button")
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { recordPendingDelete = null }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun SiteRecordCard(
    record: SiteRecord,
    onShare: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val dateLabel = remember(record.updatedAt, record.createdAt) {
        val ts = record.updatedAt ?: record.createdAt
        if (ts != null) {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(ts.toDate())
        } else {
            "Vừa lưu"
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .testTag("site_record_card_${record.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.customerName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = EmeraldOk.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${record.completedChecklistCount}/${record.totalChecklistCount} mục",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldOk,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("share_site_record_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Chia sẻ hồ sơ",
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier.testTag("delete_site_record_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Xóa hồ sơ",
                        tint = CoralError,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!record.customerPhone.isNullOrBlank() || !record.address.isNullOrBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                record.customerPhone?.let { phone ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(text = phone, style = MaterialTheme.typography.bodySmall)
                    }
                }
                record.address?.let { addr ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(text = addr, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (!record.wifiSsid.isNullOrBlank() || !record.gatewayIp.isNullOrBlank() || !record.wanIp.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Router,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    val netParts = buildList {
                        record.wifiSsid?.let { add("WiFi: $it") }
                        record.gatewayIp?.let { add("GW: $it") }
                        record.wanIp?.let { add("WAN: $it") }
                    }
                    Text(
                        text = netParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            record.deviceSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            record.handoverNote?.let { note ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ghi chú: $note",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SaveSiteRecordDialog(
    networkInfo: ActiveNetworkInfo,
    deviceSummaryPreview: String?,
    doneCount: Int,
    totalCount: Int,
    handoverNote: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmSave: (customerName: String, phone: String, address: String) -> Unit
) {
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lưu hồ sơ công trình lên Cloud") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        customerName = it.take(80)
                        nameError = null
                    },
                    label = { Text("Tên khách hàng / Công trình *") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("site_customer_name_input")
                )

                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it.take(30) },
                    label = { Text("Số điện thoại (tùy chọn)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("site_customer_phone_input")
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(200) },
                    label = { Text("Địa chỉ công trình (tùy chọn)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("site_address_input")
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            text = "Thông số tự động đính kèm:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "• Tiến độ nghiệm thu: $doneCount / $totalCount mục",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (networkInfo.isConnected) {
                            Text(
                                text = "• Mạng: ${networkInfo.ssid} (GW ${networkInfo.gatewayIp}${networkInfo.wanIp?.let { ", WAN $it" } ?: ""})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        deviceSummaryPreview?.let { summary ->
                            Text(
                                text = "• $summary",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (handoverNote.isNotBlank()) {
                            Text(
                                text = "• Ghi chú: ${handoverNote.take(80)}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = customerName.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Vui lòng nhập tên khách hàng hoặc công trình"
                    } else {
                        onConfirmSave(trimmed, customerPhone.trim(), address.trim())
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_save_site_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Đang lưu...")
                } else {
                    Text("Lưu lên Cloud")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("Hủy")
            }
        }
    )
}

private fun buildSiteRecordShareText(record: SiteRecord): String = buildString {
    appendLine("HỒ SƠ CÔNG TRÌNH TECHNET")
    appendLine("Khách hàng: ${record.customerName}")
    record.customerPhone?.let { appendLine("SĐT: $it") }
    record.address?.let { appendLine("Địa chỉ: $it") }
    record.wifiSsid?.let { appendLine("WiFi: $it") }
    record.gatewayIp?.let { appendLine("Gateway: $it") }
    record.wanIp?.let { appendLine("WAN IP: $it") }
    appendLine("Nghiệm thu: ${record.completedChecklistCount}/${record.totalChecklistCount} mục")
    record.deviceSummary?.let { appendLine("Thiết bị: $it") }
    record.handoverNote?.let { appendLine("Ghi chú: $it") }
}
