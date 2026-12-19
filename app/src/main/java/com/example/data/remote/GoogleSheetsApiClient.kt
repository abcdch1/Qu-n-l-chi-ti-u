package com.example.data.remote

import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Một dòng giao dịch đọc từ Google Sheet, kèm ID/tên ví như trên Sheet (app sẽ khớp lại với ví trên máy). */
data class RemoteTransaction(
  val transaction: TransactionEntity,
  val walletId: Long,
  val walletName: String
)

/**
 * Gọi Apps Script Web App. [secretKey] là khoá bí mật gửi kèm mọi yêu cầu: script chỉ chấp nhận
 * yêu cầu có đúng khoá, nên người khác biết URL cũng không đọc/ghi được Sheet.
 */
class GoogleSheetsApiClient(private val secretKey: () -> String = { "" }) {

  /** URL GET kèm action và khoá. */
  private fun getUrl(scriptUrl: String, action: String): String {
    val key = URLEncoder.encode(secretKey(), "UTF-8")
    val sep = if (scriptUrl.contains("?")) "&" else "?"
    return "$scriptUrl${sep}action=$action&key=$key"
  }

  /** Thân POST dạng JSON, tự thêm khoá. */
  private fun jsonBody(payload: JSONObject) =
    payload.put("key", secretKey()).toString().toRequestBody(jsonMediaType)

  /** Apps Script trả HTTP 200 kể cả khi lỗi (vd sai khoá): đọc "status" trong JSON. */
  private fun scriptErrorOrNull(bodyString: String): String? = try {
    val json = JSONObject(bodyString)
    if (json.optString("status") == "error") json.optString("message", "Apps Script báo lỗi") else null
  } catch (e: Exception) {
    null
  }

  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .writeTimeout(20, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  private fun parseHttpError(code: Int, message: String, bodyString: String): String {
    if (code == 403 || code == 401 || isPermissionPage(bodyString)) return PERMISSION_ERROR
    if (code == 404) return "HTTP 404: Không tìm thấy Apps Script. Kiểm tra lại URL (phải kết thúc bằng /exec)."
    return "HTTP $code: ${message.ifBlank { "Lỗi máy chủ" }}"
  }

  private fun isPermissionPage(bodyString: String): Boolean =
    bodyString.contains("需要存取權") ||
      bodyString.contains("Need Permission") ||
      bodyString.contains("Cần quyền truy cập") ||
      bodyString.contains("accounts.google.com") ||
      bodyString.contains("Sign in - Google Accounts")

  /**
   * Apps Script đúng luôn trả JSON. Nếu nhận HTML thì hoặc là trang yêu cầu đăng nhập/thiếu quyền,
   * hoặc URL sai / script chưa Deploy / script lỗi. Trả về thông báo lỗi tương ứng, hoặc null nếu không phải HTML.
   */
  private fun htmlErrorOrNull(bodyString: String): String? {
    val trimmed = bodyString.trimStart()
    val isHtml = trimmed.startsWith("<", ignoreCase = true) && trimmed.contains("<html", ignoreCase = true)
    return when {
      isPermissionPage(bodyString) -> PERMISSION_ERROR
      isHtml -> "Apps Script trả về trang HTML thay vì JSON. Kiểm tra URL (/exec), đã Deploy bản mới nhất và script không lỗi."
      else -> null
    }
  }

  /**
   * Tests the connection to the Google Apps Script Web API endpoint.
   */
  suspend fun testConnection(scriptUrl: String): Result<String> = withContext(Dispatchers.IO) {
    if (scriptUrl.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Chưa nhập URL Apps Script"))
    }

    try {
      val testUrl = getUrl(scriptUrl, "ping")
      val request = Request.Builder()
        .url(testUrl)
        .get()
        .header("Accept", "application/json")
        .build()

      client.newCall(request).execute().use { response ->
        val bodyString = response.body?.string().orEmpty()
        htmlErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }

        if (response.isSuccessful) {
          try {
            val json = JSONObject(bodyString)
            val status = json.optString("status")
            val msg = json.optString("message", "Kết nối thành công")
            val sheetName = json.optString("spreadsheetName", "")
            if (status == "success" || status == "ok") {
              val detail = if (sheetName.isNotBlank()) "$msg ($sheetName)" else msg
              Result.success(detail)
            } else {
              Result.failure(IOException(json.optString("message", "Apps Script báo lỗi không rõ")))
            }
          } catch (e: Exception) {
            if (bodyString.contains("online", ignoreCase = true) || response.code == 200) {
              Result.success("Đã kết nối Google Sheet")
            } else {
              Result.failure(IOException("Phản hồi không hợp lệ: ${bodyString.take(100)}"))
            }
          }
        } else {
          Result.failure(IOException(parseHttpError(response.code, response.message, bodyString)))
        }
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Stores or updates a transaction in real-time in Google Sheets.
   */
  suspend fun storeTransactionRealtime(
    scriptUrl: String,
    transaction: TransactionEntity,
    walletName: String
  ): Result<String> = withContext(Dispatchers.IO) {
    if (scriptUrl.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Chưa cấu hình URL Apps Script"))
    }

    try {
      val txJson = JSONObject().apply {
        put("id", transaction.id)
        put("title", transaction.title)
        put("amount", transaction.amount)
        put("type", transaction.type.name)
        put("category", transaction.category)
        put("paymentMethod", transaction.paymentMethod)
        put("timestamp", transaction.timestamp)
        put("dateFormatted", DateUtils.formatFullDate(transaction.timestamp))
        put("note", transaction.note)
        put("walletId", transaction.walletId)
        put("walletName", walletName)
        put("transferId", transaction.transferId ?: JSONObject.NULL)
      }

      val payload = JSONObject().apply {
        put("action", "STORE_TRANSACTION")
        put("transaction", txJson)
      }

      val body = jsonBody(payload)
      val request = Request.Builder()
        .url(scriptUrl)
        .post(body)
        .header("Content-Type", "application/json")
        .build()

      client.newCall(request).execute().use { response ->
        val bodyString = response.body?.string().orEmpty()
        htmlErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }

        if (response.isSuccessful) {
          try {
            val json = JSONObject(bodyString)
            val status = json.optString("status")
            if (status == "success" || status == "ok") {
              Result.success(json.optString("message", "Đã lưu lên Google Sheet"))
            } else {
              Result.failure(IOException(json.optString("message", "Không lưu được lên Google Sheet")))
            }
          } catch (e: Exception) {
            Result.success("Đã ghi giao dịch lên Google Sheet")
          }
        } else {
          Result.failure(IOException(parseHttpError(response.code, response.message, bodyString)))
        }
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Deletes a transaction from Google Sheets by ID in real-time.
   */
  suspend fun deleteTransactionRealtime(
    scriptUrl: String,
    transactionId: Long
  ): Result<String> = withContext(Dispatchers.IO) {
    if (scriptUrl.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Chưa cấu hình URL Apps Script"))
    }

    try {
      val payload = JSONObject().apply {
        put("action", "DELETE_TRANSACTION")
        put("id", transactionId)
      }

      val body = jsonBody(payload)
      val request = Request.Builder()
        .url(scriptUrl)
        .post(body)
        .header("Content-Type", "application/json")
        .build()

      client.newCall(request).execute().use { response ->
        val bodyString = response.body?.string().orEmpty()
        htmlErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }

        scriptErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }
        if (response.isSuccessful) {
          Result.success("Đã xoá trên Google Sheet")
        } else {
          Result.failure(IOException(parseHttpError(response.code, response.message, bodyString)))
        }
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Pushes all local Room DB transactions to Google Sheet in batch.
   */
  suspend fun syncAllTransactions(
    scriptUrl: String,
    transactions: List<TransactionEntity>,
    walletNameOf: (Long) -> String
  ): Result<String> = withContext(Dispatchers.IO) {
    if (scriptUrl.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Chưa cấu hình URL Apps Script"))
    }

    try {
      val txArray = JSONArray()
      for (tx in transactions) {
        val obj = JSONObject().apply {
          put("id", tx.id)
          put("title", tx.title)
          put("amount", tx.amount)
          put("type", tx.type.name)
          put("category", tx.category)
          put("paymentMethod", tx.paymentMethod)
          put("timestamp", tx.timestamp)
          put("dateFormatted", DateUtils.formatFullDate(tx.timestamp))
          put("note", tx.note)
          put("walletId", tx.walletId)
          put("walletName", walletNameOf(tx.walletId))
          put("transferId", tx.transferId ?: JSONObject.NULL)
        }
        txArray.put(obj)
      }

      val payload = JSONObject().apply {
        put("action", "SYNC_ALL")
        put("transactions", txArray)
      }

      val body = jsonBody(payload)
      val request = Request.Builder()
        .url(scriptUrl)
        .post(body)
        .header("Content-Type", "application/json")
        .build()

      client.newCall(request).execute().use { response ->
        val bodyString = response.body?.string().orEmpty()
        htmlErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }

        scriptErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }
        if (response.isSuccessful) {
          Result.success("Đã đồng bộ ${transactions.size} giao dịch lên Google Sheet")
        } else {
          Result.failure(IOException(parseHttpError(response.code, response.message, bodyString)))
        }
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Fetches remote transactions from Google Sheet.
   */
  suspend fun fetchRemoteTransactions(
    scriptUrl: String
  ): Result<List<RemoteTransaction>> = withContext(Dispatchers.IO) {
    if (scriptUrl.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Chưa cấu hình URL Apps Script"))
    }

    try {
      val url = getUrl(scriptUrl, "fetch")
      val request = Request.Builder()
        .url(url)
        .get()
        .header("Accept", "application/json")
        .build()

      client.newCall(request).execute().use { response ->
        val bodyString = response.body?.string().orEmpty()
        htmlErrorOrNull(bodyString)?.let { return@withContext Result.failure(IOException(it)) }

        if (!response.isSuccessful) {
          return@withContext Result.failure(IOException(parseHttpError(response.code, response.message, bodyString)))
        }

        val json = JSONObject(bodyString)
        if (json.optString("status", "success") != "success") {
          return@withContext Result.failure(IOException(json.optString("message", "Apps Script báo lỗi")))
        }
        val transactionsArray = json.optJSONArray("transactions") ?: JSONArray()
        val list = mutableListOf<RemoteTransaction>()

        for (i in 0 until transactionsArray.length()) {
          val item = transactionsArray.getJSONObject(i)
          val id = item.optLong("id", 0L)
          // ID âm là dòng thử nghiệm ("Gửi giao dịch thử") -> không nhập vào DB.
          if (id < 0) continue
          val title = item.optString("title", "Không tiêu đề")
          val amount = kotlin.math.abs(item.optDouble("amount", 0.0))
          if (amount.isNaN() || amount == 0.0) continue
          val typeStr = item.optString("type", "EXPENSE")
          val type = if (typeStr.equals("INCOME", ignoreCase = true)) TransactionType.INCOME else TransactionType.EXPENSE
          val category = item.optString("category", "General")
          val paymentMethod = item.optString("paymentMethod", "Card")
          val rawTimestamp = item.optLong("timestamp", 0L)
          val timestamp = if (rawTimestamp > 0) rawTimestamp else System.currentTimeMillis()
          val note = item.optString("note", "")
          val walletId = item.optLong("walletId", 0L)
          val walletName = item.optString("walletName", "").let { if (it == "null") "" else it }
          val transferId = item.optLong("transferId", 0L).takeIf { it > 0 }

          list.add(
            RemoteTransaction(
              walletId = walletId,
              walletName = walletName,
              transaction = TransactionEntity(
              id = id,
              title = title,
              amount = amount,
              type = type,
              category = category,
              paymentMethod = paymentMethod,
              timestamp = timestamp,
              note = note,
              transferId = transferId
              )
            )
          )
        }

        Result.success(list)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }
}

private const val PERMISSION_ERROR =
  "Lỗi quyền truy cập (HTTP 403): Apps Script phải đặt 'Who has access' = 'Anyone'. " +
    "Trong Apps Script: Deploy > Manage deployments > Edit > Who has access: Anyone > Deploy."
