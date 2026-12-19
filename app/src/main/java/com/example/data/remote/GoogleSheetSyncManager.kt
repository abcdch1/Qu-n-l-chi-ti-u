package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Nơi lưu dữ liệu người dùng chọn. */
enum class StorageMode {
  /** Chỉ lưu trong Room DB trên máy, không gửi gì ra ngoài. */
  LOCAL,

  /** Lưu trên máy + tự động đồng bộ lên Google Sheet (nằm trong Google Drive của người dùng). */
  GOOGLE_SHEET
}

data class GoogleSheetSyncState(
  val storageMode: StorageMode = StorageMode.LOCAL,
  /** false cho đến khi người dùng chọn chế độ lưu ở lần mở app đầu tiên. */
  val hasChosenStorageMode: Boolean = false,
  val scriptUrl: String = "",
  val isSyncing: Boolean = false,
  val lastSyncTimestamp: Long = 0L,
  val lastSyncStatus: String = "Chưa cấu hình",
  /** Lần gọi gần nhất tới Apps Script thành công. */
  val lastCallSucceeded: Boolean = false
) {
  val isGoogleMode: Boolean get() = storageMode == StorageMode.GOOGLE_SHEET

  /** Đồng bộ tự động chạy khi đang ở chế độ Google và đã có URL. */
  val isRealtimeSyncEnabled: Boolean get() = isGoogleMode && scriptUrl.isNotBlank()

  /** Đã kết nối = chế độ Google, có URL, và lần gọi gần nhất không lỗi. */
  val isConnected: Boolean get() = isRealtimeSyncEnabled && lastCallSucceeded
}

class GoogleSheetSyncManager(context: Context) {

  private val prefs: SharedPreferences =
    context.getSharedPreferences("google_sheets_sync_prefs", Context.MODE_PRIVATE)

  private val _syncState = MutableStateFlow(loadInitialState())
  val syncState: StateFlow<GoogleSheetSyncState> = _syncState.asStateFlow()

  private fun loadInitialState(): GoogleSheetSyncState {
    // Không có URL mặc định: trước đây app gửi giao dịch tới một Apps Script dùng chung (dữ liệu
    // của người dùng lọt sang Sheet của người khác). Người dùng phải tự dán URL của mình.
    val savedUrl = prefs.getString(KEY_SCRIPT_URL, null).orEmpty().trim()
    val url = if (savedUrl == LEGACY_DEMO_URL) "" else savedUrl
    if (savedUrl == LEGACY_DEMO_URL) prefs.edit().remove(KEY_SCRIPT_URL).apply()

    val savedMode = prefs.getString(KEY_STORAGE_MODE, null)
    val mode = when {
      savedMode != null -> runCatching { StorageMode.valueOf(savedMode) }.getOrDefault(StorageMode.LOCAL)
      // Bản cũ: người dùng đã có URL riêng và bật đồng bộ -> coi như đã chọn Google.
      url.isNotBlank() && prefs.getBoolean(KEY_LEGACY_AUTO_SYNC, false) -> StorageMode.GOOGLE_SHEET
      else -> StorageMode.LOCAL
    }
    val hasChosen = savedMode != null || url.isNotBlank()

    return GoogleSheetSyncState(
      storageMode = mode,
      hasChosenStorageMode = hasChosen,
      scriptUrl = url,
      isSyncing = false,
      lastSyncTimestamp = prefs.getLong(KEY_LAST_SYNC, 0L),
      lastSyncStatus = prefs.getString(KEY_LAST_STATUS, null)
        ?: if (url.isNotBlank()) "Đã lưu URL Apps Script" else "Chưa cấu hình",
      lastCallSucceeded = url.isNotBlank() && prefs.getBoolean(KEY_LAST_OK, false)
    )
  }

  fun setStorageMode(mode: StorageMode) {
    prefs.edit().putString(KEY_STORAGE_MODE, mode.name).apply()
    _syncState.value = _syncState.value.copy(storageMode = mode, hasChosenStorageMode = true)
  }

  fun updateScriptUrl(url: String) {
    val cleanUrl = url.trim()
    if (cleanUrl == _syncState.value.scriptUrl) return
    prefs.edit()
      .putString(KEY_SCRIPT_URL, cleanUrl)
      .putBoolean(KEY_LAST_OK, false)
      .apply()

    _syncState.value = _syncState.value.copy(
      scriptUrl = cleanUrl,
      lastCallSucceeded = false,
      lastSyncStatus = if (cleanUrl.isNotBlank()) "Đã lưu URL, hãy bấm Kiểm tra kết nối" else "Chưa cấu hình"
    )
  }

  fun setSyncing(isSyncing: Boolean) {
    _syncState.value = _syncState.value.copy(isSyncing = isSyncing)
  }

  fun recordSyncSuccess(message: String) {
    val now = System.currentTimeMillis()
    prefs.edit()
      .putLong(KEY_LAST_SYNC, now)
      .putString(KEY_LAST_STATUS, message)
      .putBoolean(KEY_LAST_OK, true)
      .apply()

    _syncState.value = _syncState.value.copy(
      isSyncing = false,
      lastSyncTimestamp = now,
      lastSyncStatus = message,
      lastCallSucceeded = true
    )
  }

  fun recordSyncFailure(errorMsg: String) {
    prefs.edit()
      .putString(KEY_LAST_STATUS, errorMsg)
      .putBoolean(KEY_LAST_OK, false)
      .apply()
    _syncState.value = _syncState.value.copy(
      isSyncing = false,
      lastSyncStatus = errorMsg,
      lastCallSucceeded = false
    )
  }

  companion object {
    private const val KEY_SCRIPT_URL = "key_google_sheet_script_url"
    private const val KEY_STORAGE_MODE = "key_storage_mode"
    /** Công tắc "đồng bộ tự động" của bản cũ, chỉ còn đọc để chuyển đổi sang StorageMode. */
    private const val KEY_LEGACY_AUTO_SYNC = "key_google_sheet_auto_sync"
    private const val KEY_LAST_SYNC = "key_google_sheet_last_sync_timestamp"
    private const val KEY_LAST_STATUS = "key_google_sheet_last_status"
    private const val KEY_LAST_OK = "key_google_sheet_last_call_ok"

    /** URL demo từng được hardcode trong app; nếu còn lưu trong máy thì xoá đi. */
    private const val LEGACY_DEMO_URL =
      "https://script.google.com/macros/s/AKfycbwfI_vg3pq-Lj5sa8QAFgBALBLE-sDR4zbgJGLX2OIJ97fseHq452l9OeE9PAIYIjZduw/exec"
  }
}
