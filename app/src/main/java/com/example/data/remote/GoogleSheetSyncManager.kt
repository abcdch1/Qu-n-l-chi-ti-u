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
  val lastCallSucceeded: Boolean = false,
  /** Khoá bí mật gửi kèm mọi yêu cầu; Sheet chỉ chấp nhận đúng khoá đã ghi nhớ lần đầu. */
  val secretKey: String = "",
  /** Số thay đổi (thêm/sửa/xoá) chưa gửi được lên Sheet, sẽ tự gửi lại. */
  val pendingCount: Int = 0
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
      lastCallSucceeded = url.isNotBlank() && prefs.getBoolean(KEY_LAST_OK, false),
      secretKey = loadOrCreateKey(),
      pendingCount = pendingUpserts().size + pendingDeletes().size
    )
  }

  private fun loadOrCreateKey(): String {
    prefs.getString(KEY_SECRET, null)?.takeIf { it.isNotBlank() }?.let { return it }
    val key = generateKey()
    prefs.edit().putString(KEY_SECRET, key).apply()
    return key
  }

  /** Đổi khoá (vd nhập khoá của Sheet đã dùng trên điện thoại cũ). */
  fun updateSecretKey(key: String) {
    val clean = key.trim()
    if (clean.isBlank() || clean == _syncState.value.secretKey) return
    prefs.edit().putString(KEY_SECRET, clean).putBoolean(KEY_LAST_OK, false).apply()
    _syncState.value = _syncState.value.copy(
      secretKey = clean,
      lastCallSucceeded = false,
      lastSyncStatus = "Đã đổi khoá, hãy bấm Kiểm tra kết nối"
    )
  }

  // ---------------------------------------------------------------------------
  // Hàng đợi gửi lại: lưu ID giao dịch chưa đồng bộ được (mất mạng, lỗi máy chủ...).

  fun pendingUpserts(): Set<Long> = readIds(KEY_PENDING_UPSERTS)
  fun pendingDeletes(): Set<Long> = readIds(KEY_PENDING_DELETES)

  @Synchronized
  fun markPendingUpsert(id: Long) {
    if (id <= 0) return
    writeIds(KEY_PENDING_UPSERTS, pendingUpserts() + id)
  }

  @Synchronized
  fun markPendingDelete(id: Long) {
    if (id <= 0) return
    // Đã xoá thì không cần gửi bản thêm/sửa nữa.
    writeIds(KEY_PENDING_UPSERTS, pendingUpserts() - id)
    writeIds(KEY_PENDING_DELETES, pendingDeletes() + id)
  }

  @Synchronized
  fun clearPendingUpsert(id: Long) = writeIds(KEY_PENDING_UPSERTS, pendingUpserts() - id)

  @Synchronized
  fun clearPendingDelete(id: Long) = writeIds(KEY_PENDING_DELETES, pendingDeletes() - id)

  /** Sau "Đẩy toàn bộ lên Sheet": Sheet đã giống hệt máy nên bỏ hết hàng đợi. */
  @Synchronized
  fun clearAllPending() {
    writeIds(KEY_PENDING_UPSERTS, emptySet())
    writeIds(KEY_PENDING_DELETES, emptySet())
  }

  private fun readIds(key: String): Set<Long> =
    prefs.getStringSet(key, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

  private fun writeIds(key: String, ids: Set<Long>) {
    prefs.edit().putStringSet(key, ids.map { it.toString() }.toSet()).apply()
    _syncState.value = _syncState.value.copy(
      pendingCount = (if (key == KEY_PENDING_UPSERTS) ids.size else pendingUpserts().size) +
        (if (key == KEY_PENDING_DELETES) ids.size else pendingDeletes().size)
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
    private const val KEY_SECRET = "key_google_sheet_secret"
    private const val KEY_PENDING_UPSERTS = "key_pending_upserts"
    private const val KEY_PENDING_DELETES = "key_pending_deletes"

    private const val KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** Khoá 20 ký tự dễ đọc/chép (bỏ các ký tự dễ nhầm O/0, I/1), dạng XXXX-XXXX-XXXX-XXXX-XXXX. */
    fun generateKey(): String {
      val random = java.security.SecureRandom()
      return (1..20).map { KEY_ALPHABET[random.nextInt(KEY_ALPHABET.length)] }
        .chunked(4).joinToString("-") { it.joinToString("") }
    }

    /** URL demo từng được hardcode trong app; nếu còn lưu trong máy thì xoá đi. */
    private const val LEGACY_DEMO_URL =
      "https://script.google.com/macros/s/AKfycbwfI_vg3pq-Lj5sa8QAFgBALBLE-sDR4zbgJGLX2OIJ97fseHq452l9OeE9PAIYIjZduw/exec"
  }
}
