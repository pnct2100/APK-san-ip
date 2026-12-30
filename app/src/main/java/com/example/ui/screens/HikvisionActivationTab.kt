package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.HikActivationState
import com.example.data.HikActivationStatus
import com.example.data.HikSadpDevice
import com.example.data.HikvisionActivationEngine
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun HikvisionActivationTab(
    state: HikActivationState,
    onUpdateState: ((HikActivationState) -> HikActivationState) -> Unit,
    onScanSadp: () -> Unit,
    onSelectSadpDevice: (HikSadpDevice) -> Unit,
    onCheckStatus: () -> Unit,
    onGenerateStrongPassword: () -> Unit,
    onActivateDevice: () -> Unit,
    onOpenQuickConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var confirmActivate by remember { mutableStateOf(false) }

    val pwValidation = remember(state.newPassword) {
        HikvisionActivationEngine.validateHikPassword(state.newPassword)
    }
    val passwordsMatch = state.newPassword.isNotEmpty() && state.newPassword == state.confirmPassword

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hik_activation_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Result banner
        state.lastResult?.let { res ->
            item {
                val accent = if (res.success) EmeraldOk else CoralError
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .testTag("hik_activation_result_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (res.success) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = res.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = accent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (res.success && res.status == HikActivationStatus.ACTIVE) {
                            OutlinedButton(
                                onClick = onOpenQuickConfig,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("hik_go_quick_config_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsEthernet,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Chuyển sang Cấu hình nhanh IP tĩnh & Giờ")
                            }
                        }
                    }
                }
            }
        }

        // 1. SADP Discovery Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dò Hikvision mặc định (SADP UDP 37020)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tìm camera / NVR Hikvision, HiLook mới lắp hoặc vừa reset chưa kích hoạt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onScanSadp,
                        enabled = !state.isScanningSadp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("hik_scan_sadp_button")
                    ) {
                        if (state.isScanningSadp) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isScanningSadp) "Đang quét SADP..." else "Quét thiết bị Hikvision (SADP)")
                    }

                    state.sadpMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    state.sadpDevices.forEach { dev ->
                        val badgeColor = if (dev.isActivated) EmeraldOk else AmberWarn
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectSadpDevice(dev) }
                                .testTag("hik_sadp_item_${dev.ip}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${dev.ip}:${dev.port}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Surface(
                                        color = badgeColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = if (dev.isActivated) "Đã kích hoạt" else "Chưa kích hoạt",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = dev.deviceDescription,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "SN: ${dev.serialNumber} • MAC: ${dev.mac} • FW: ${dev.softwareVersion}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Target Device & Status Check Card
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Địa chỉ thiết bị cần kích hoạt",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        val statusColor = when (state.checkedStatus) {
                            HikActivationStatus.INACTIVE -> AmberWarn
                            HikActivationStatus.ACTIVE -> EmeraldOk
                            HikActivationStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            color = statusColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("hik_status_chip")
                        ) {
                            Text(
                                text = state.checkedStatus.labelVi,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.ip,
                            onValueChange = { v ->
                                onUpdateState {
                                    it.copy(ip = v, checkedStatus = HikActivationStatus.UNKNOWN, lastResult = null)
                                }
                            },
                            label = { Text("IP thiết bị") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("hik_target_ip_input")
                        )
                        OutlinedTextField(
                            value = state.port,
                            onValueChange = { v ->
                                onUpdateState {
                                    it.copy(
                                        port = v.filter { ch -> ch.isDigit() },
                                        checkedStatus = HikActivationStatus.UNKNOWN,
                                        lastResult = null
                                    )
                                }
                            },
                            label = { Text("Port HTTP") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("hik_target_port_input")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Mặc định 192.168.1.64" to "192.168.1.64",
                            "192.168.0.64" to "192.168.0.64",
                            "192.168.1.100" to "192.168.1.100"
                        ).forEach { (label, ipVal) ->
                            AssistChip(
                                onClick = {
                                    onUpdateState {
                                        it.copy(ip = ipVal, port = "80", checkedStatus = HikActivationStatus.UNKNOWN)
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onCheckStatus,
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("hik_check_status_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Kiểm tra trạng thái kích hoạt (ISAPI)")
                    }
                }
            }
        }

        // 3. Initial Admin Password & Activate Action Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, EmeraldOk.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = EmeraldOk,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Đặt mật khẩu admin & Kích hoạt",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Mã hóa RSA-1024 + AES-128 chuẩn Hikvision ISAPI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.newPassword,
                        onValueChange = { pw -> onUpdateState { it.copy(newPassword = pw) } },
                        label = { Text("Mật khẩu admin mới (8–16 ký tự)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Ẩn mật khẩu" else "Hiện mật khẩu",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hik_new_password_input")
                    )

                    OutlinedTextField(
                        value = state.confirmPassword,
                        onValueChange = { pw -> onUpdateState { it.copy(confirmPassword = pw) } },
                        label = { Text("Nhập lại mật khẩu admin") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = state.confirmPassword.isNotEmpty() && !passwordsMatch,
                        supportingText = if (state.confirmPassword.isNotEmpty() && !passwordsMatch) {
                            { Text("Mật khẩu nhập lại chưa khớp") }
                        } else null,
                        textStyle = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hik_confirm_password_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onGenerateStrongPassword()
                                showPassword = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hik_generate_password_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Tạo mật khẩu mạnh")
                        }
                        if (state.newPassword.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, "Mật khẩu Hikvision", state.newPassword)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hik_copy_password_button")
                            ) {
                                Text("Sao chép")
                            }
                        }
                    }

                    // Live password policy indicator
                    val ruleColor = when {
                        state.newPassword.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                        pwValidation.isStrong -> EmeraldOk
                        pwValidation.isValid -> AmberWarn
                        else -> CoralError
                    }
                    Surface(
                        color = ruleColor.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                state.newPassword.isEmpty() ->
                                    "Quy chuẩn Hikvision: 8–16 ký tự, không chứa 'admin', gồm ít nhất 2 nhóm (HOA / thường / số / ký tự đặc biệt)."
                                pwValidation.isStrong ->
                                    "Mật khẩu RẤT MẠNH (${pwValidation.charClassesCount}/4 nhóm ký tự) — sẵn sàng kích hoạt."
                                pwValidation.isValid ->
                                    "Mật khẩu HỢP LỆ (${pwValidation.charClassesCount}/4 nhóm ký tự). Nên thêm ký tự đặc biệt để an toàn hơn."
                                else ->
                                    "Chưa đạt: ${pwValidation.issuesVi.joinToString(" • ")}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ruleColor,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Button(
                        onClick = { confirmActivate = true },
                        enabled = !state.isBusy && pwValidation.isValid && passwordsMatch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("hik_activate_button")
                    ) {
                        if (state.isBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isBusy) "Đang kích hoạt..." else "Kích hoạt camera / NVR ngay")
                    }

                    Text(
                        text = "Lưu ý: Điện thoại cần kết nối cùng dải mạng LAN với thiết bị (ví dụ cùng lớp 192.168.1.x nếu thiết bị đang ở IP mặc định 192.168.1.64).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (confirmActivate) {
        AlertDialog(
            onDismissRequest = { confirmActivate = false },
            title = { Text("Kích hoạt thiết bị Hikvision?") },
            text = {
                Text(
                    "Thiết bị ${state.ip}:${state.port} sẽ được kích hoạt với tài khoản 'admin' và mật khẩu mới vừa đặt. " +
                        "Hãy lưu lại mật khẩu trước khi tiếp tục."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmActivate = false
                        onActivateDevice()
                    },
                    modifier = Modifier.testTag("hik_confirm_activate_dialog_button")
                ) {
                    Text("Kích hoạt")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmActivate = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}
