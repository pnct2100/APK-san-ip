package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ChecklistItemState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "technet_prefs")

class FieldPreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LAST_PING_HOST = stringPreferencesKey("last_ping_host")
        val CHECKLIST_JSON = stringPreferencesKey("checklist_json")
        val HANDOVER_NOTE = stringPreferencesKey("handover_note")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val AUTO_DOWNLOAD_UPDATE = booleanPreferencesKey("auto_download_update")
    }

    val isDarkTheme: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DARK_THEME] ?: true
    }

    val lastPingHost: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_PING_HOST] ?: "8.8.8.8"
    }

    val handoverNote: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.HANDOVER_NOTE] ?: ""
    }

    val githubRepo: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.GITHUB_REPO] ?: "pnct2100/APK-san-ip"
    }

    val githubToken: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.GITHUB_TOKEN] ?: ""
    }

    val autoDownloadUpdate: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_DOWNLOAD_UPDATE] ?: true
    }

    val checklistItems: Flow<List<ChecklistItemState>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.CHECKLIST_JSON]
        if (raw.isNullOrBlank()) {
            defaultChecklist()
        } else {
            runCatching { json.decodeFromString<List<ChecklistItemState>>(raw) }
                .getOrElse { defaultChecklist() }
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setLastPingHost(host: String) {
        context.dataStore.edit { it[Keys.LAST_PING_HOST] = host }
    }

    suspend fun setHandoverNote(note: String) {
        context.dataStore.edit { it[Keys.HANDOVER_NOTE] = note }
    }

    suspend fun setGithubRepo(repo: String) {
        context.dataStore.edit { it[Keys.GITHUB_REPO] = repo }
    }

    suspend fun setGithubToken(token: String) {
        context.dataStore.edit { it[Keys.GITHUB_TOKEN] = token }
    }

    suspend fun setAutoDownloadUpdate(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD_UPDATE] = enabled }
    }

    suspend fun toggleChecklistItem(id: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CHECKLIST_JSON]?.let {
                runCatching { json.decodeFromString<List<ChecklistItemState>>(it) }.getOrNull()
            } ?: defaultChecklist()
            val updated = current.map { item ->
                if (item.id == id) item.copy(isDone = !item.isDone) else item
            }
            prefs[Keys.CHECKLIST_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun resetChecklist() {
        context.dataStore.edit { prefs ->
            prefs[Keys.CHECKLIST_JSON] = json.encodeToString(defaultChecklist())
            prefs[Keys.HANDOVER_NOTE] = ""
        }
    }

    companion object {
        fun defaultChecklist(): List<ChecklistItemState> = listOf(
            ChecklistItemState(
                id = "c1",
                category = "Hạ tầng & Nguồn",
                title = "Kiểm tra nguồn 12V / PoE và hộp kỹ thuật",
                detail = "Đảm bảo jack BNC/RJ45 bấm chặt, bọc băng keo chống nước ngoài trời."
            ),
            ChecklistItemState(
                id = "c2",
                category = "Hạ tầng & Nguồn",
                title = "Đo tín hiệu WiFi tại vị trí lắp Camera/Mesh",
                detail = "Đảm bảo mức sóng đạt từ -65 dBm trở lên để hình ảnh không giật lag."
            ),
            ChecklistItemState(
                id = "c3",
                category = "Camera & Đầu ghi",
                title = "Căn chỉnh góc quay & test hồng ngoại ban đêm",
                detail = "Kiểm tra không bị lóa đèn hoặc che khuất tầm nhìn ban đêm."
            ),
            ChecklistItemState(
                id = "c4",
                category = "Camera & Đầu ghi",
                title = "Định dạng ổ cứng & kiểm tra trạng thái ghi hình",
                detail = "Xác nhận đầu ghi nhận đủ dung lượng HDD và bật ghi đè vòng lặp."
            ),
            ChecklistItemState(
                id = "c5",
                category = "Mạng & Bảo mật",
                title = "Đặt IP tĩnh / DHCP Reservation cho Đầu ghi & AP",
                detail = "Tránh xung đột IP hoặc mất kết nối nội bộ sau khi mất điện."
            ),
            ChecklistItemState(
                id = "c6",
                category = "Mạng & Bảo mật",
                title = "Tối ưu kênh WiFi & đổi mật khẩu mặc định",
                detail = "Chọn kênh 1/6/11 (2.4GHz) ít nhiễu nhất và đổi mật khẩu quản trị."
            ),
            ChecklistItemState(
                id = "c7",
                category = "Bàn giao",
                title = "Test xem từ xa qua 4G & bàn giao tài khoản",
                detail = "Hướng dẫn khách hàng xem lại playback và lưu QR/mã xác thực."
            )
        )
    }
}
