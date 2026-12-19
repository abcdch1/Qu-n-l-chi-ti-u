package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.GoogleSheetScriptTemplate
import com.example.data.remote.GoogleSheetSyncState
import com.example.data.remote.StorageMode
import com.example.util.DateUtils

private val GoogleSheetsGreen = Color(0xFF0F9D58)
private val GoogleSheetsGreenLight = Color(0xFFE6F4EA)
private val GoogleSheetsGreenDark = Color(0xFF0B8043)

/**
 * Màn hình "Lưu trữ & Đồng bộ": chọn nơi lưu (1. chỉ trên máy / 2. trên máy + Google Drive),
 * và nếu chọn Google thì hướng dẫn kết nối Google Sheet từng bước.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleSheetSyncModal(
  syncState: GoogleSheetSyncState,
  onDismiss: () -> Unit,
  onUpdateUrl: (String) -> Unit,
  onSelectStorageMode: (StorageMode) -> Unit,
  onTestConnection: (String, (Boolean, String) -> Unit) -> Unit,
  onSyncAll: ((Boolean, String) -> Unit) -> Unit,
  onPullFromSheet: ((Boolean, String, Int) -> Unit) -> Unit,
  onSendTestTransaction: ((Boolean, String) -> Unit) -> Unit,
  onUpdateKey: (String) -> Unit = {},
  onRetryPending: ((Boolean, String) -> Unit) -> Unit = {}
) {
  val sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    modifier = Modifier.testTag("google_sheet_sync_sheet")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .padding(bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Tiêu đề
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(GoogleSheetsGreenLight),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Storage, contentDescription = null, tint = GoogleSheetsGreen, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text("Lưu trữ & Đồng bộ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text(
            "Chọn nơi lưu dữ liệu chi tiêu của bạn",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      StorageModeOptions(selected = syncState.storageMode, onSelect = onSelectStorageMode)

      if (syncState.isGoogleMode) {
        GoogleSyncSetup(
          syncState = syncState,
          onUpdateUrl = onUpdateUrl,
          onTestConnection = onTestConnection,
          onSyncAll = onSyncAll,
          onPullFromSheet = onPullFromSheet,
          onSendTestTransaction = onSendTestTransaction,
          onUpdateKey = onUpdateKey,
          onRetryPending = onRetryPending
        )
      } else {
        InfoBox(
          text = "Dữ liệu đang chỉ lưu trên điện thoại này, không gửi đi đâu cả. " +
            "Nếu gỡ app, xoá dữ liệu app hoặc đổi máy thì dữ liệu sẽ mất. " +
            "Muốn sao lưu, hãy chọn mục 2." +
            if (syncState.scriptUrl.isNotBlank()) "\nURL Google Sheet trước đây vẫn được giữ: chọn mục 2 là đồng bộ lại ngay." else ""
        )
      }
    }
  }
}

@Composable
private fun GoogleSyncSetup(
  syncState: GoogleSheetSyncState,
  onUpdateUrl: (String) -> Unit,
  onTestConnection: (String, (Boolean, String) -> Unit) -> Unit,
  onSyncAll: ((Boolean, String) -> Unit) -> Unit,
  onPullFromSheet: ((Boolean, String, Int) -> Unit) -> Unit,
  onSendTestTransaction: ((Boolean, String) -> Unit) -> Unit,
  onUpdateKey: (String) -> Unit,
  onRetryPending: ((Boolean, String) -> Unit) -> Unit
) {
  val context = LocalContext.current
  var inputKey by remember(syncState.secretKey) { mutableStateOf(syncState.secretKey) }
  var isRetrying by remember { mutableStateOf(false) }
  val clipboardManager = LocalClipboardManager.current
  val uriHandler = LocalUriHandler.current

  var inputUrl by remember(syncState.scriptUrl) { mutableStateOf(syncState.scriptUrl) }
  var isTestingConnection by remember { mutableStateOf(false) }
  var isSyncingAll by remember { mutableStateOf(false) }
  var isPullingData by remember { mutableStateOf(false) }
  var isSendingTestRow by remember { mutableStateOf(false) }
  var feedbackMessage by remember { mutableStateOf<String?>(null) }
  var isFeedbackSuccess by remember { mutableStateOf(true) }
  // Chưa kết nối -> mở sẵn hướng dẫn bước 1-3
  var isGuideExpanded by remember { mutableStateOf(!syncState.isConnected) }
  var isCodeVisible by remember { mutableStateOf(false) }
  val hasUrl = inputUrl.isNotBlank()

  fun openLink(url: String) {
    runCatching { uriHandler.openUri(url) }
      .onFailure { Toast.makeText(context, "Không mở được trình duyệt", Toast.LENGTH_SHORT).show() }
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    // Trạng thái
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(
        containerColor = if (syncState.isConnected) GoogleSheetsGreenLight else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
      ),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = if (syncState.isConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
          contentDescription = null,
          tint = if (syncState.isConnected) GoogleSheetsGreenDark else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = when {
              syncState.isConnected -> "Đã kết nối: tự động đồng bộ"
              !hasUrl -> "Chưa kết nối Google Sheet"
              else -> "Chưa kết nối được"
            },
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
            color = if (syncState.isConnected) GoogleSheetsGreenDark else MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = when {
              !hasUrl -> "Làm theo 5 bước bên dưới (chỉ cần làm một lần)"
              syncState.lastSyncTimestamp > 0 && syncState.isConnected ->
                "Đồng bộ lần cuối: ${DateUtils.formatFullDate(syncState.lastSyncTimestamp)}"
              else -> syncState.lastSyncStatus
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        if (syncState.isSyncing) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = GoogleSheetsGreen)
        }
      }
    }

    feedbackMessage?.let { msg ->
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isFeedbackSuccess) GoogleSheetsGreenLight else MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = if (isFeedbackSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = if (isFeedbackSuccess) GoogleSheetsGreenDark else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = if (isFeedbackSuccess) GoogleSheetsGreenDark else MaterialTheme.colorScheme.onErrorContainer
          )
        }
      }
    }

    // ---------------- Bước 1-3 (thu gọn được) ----------------
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "Bước 1–3: Tạo Google Sheet & Apps Script",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f)
      )
      IconButton(onClick = { isGuideExpanded = !isGuideExpanded }) {
        Icon(
          imageVector = if (isGuideExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = if (isGuideExpanded) "Thu gọn hướng dẫn" else "Mở hướng dẫn"
        )
      }
    }

    AnimatedVisibility(visible = isGuideExpanded) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InfoBox(
          text = "Mẹo: bước 1–3 làm trên MÁY TÍNH sẽ dễ hơn nhiều. Bấm \"Gửi mã sang máy tính\" ở bước 2 " +
            "để gửi mã qua Zalo/Email rồi mở trên máy tính."
        )

        StepCard(number = 1, title = "Tạo Google Sheet trong Drive của bạn") {
          StepText("Đăng nhập tài khoản Google, rồi tạo một bảng tính mới (tự lưu vào Google Drive).")
          if (GoogleSheetScriptTemplate.TEMPLATE_SHEET_COPY_URL.isNotBlank()) {
            Button(
              onClick = { openLink(GoogleSheetScriptTemplate.TEMPLATE_SHEET_COPY_URL) },
              colors = ButtonDefaults.buttonColors(containerColor = GoogleSheetsGreenDark),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("btn_copy_template_sheet")
            ) {
              Icon(Icons.Default.FileCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Nhanh: Tạo bản sao Sheet mẫu")
            }
            StepText("Bản sao đã có sẵn Apps Script → bỏ qua bước 2, sang thẳng bước 3.")
          }
          OutlinedButton(
            onClick = { openLink(GoogleSheetScriptTemplate.NEW_SHEET_URL) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("btn_open_new_sheet")
          ) {
            Icon(Icons.Default.AddChart, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Mở Google Sheets (tạo bảng mới)")
          }
        }

        StepCard(number = 2, title = "Dán mã Apps Script") {
          StepText(
            "Trong Google Sheet vừa tạo, chọn menu Tiện ích mở rộng (Extensions) → Apps Script. " +
              "Xoá hết nội dung trong Code.gs, dán mã của app vào rồi bấm 💾 Lưu."
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = {
                clipboardManager.setText(AnnotatedString(GoogleSheetScriptTemplate.APPS_SCRIPT_CODE))
                Toast.makeText(context, "Đã sao chép mã Apps Script", Toast.LENGTH_SHORT).show()
              },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).testTag("btn_copy_script")
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Sao chép mã")
            }
            OutlinedButton(
              onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "Mã Apps Script - Quản lý chi tiêu")
                  putExtra(Intent.EXTRA_TEXT, GoogleSheetScriptTemplate.APPS_SCRIPT_CODE)
                }
                runCatching { context.startActivity(Intent.createChooser(send, "Gửi mã sang máy tính")) }
              },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).testTag("btn_share_script")
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Gửi sang máy tính")
            }
          }
          TextButton(onClick = { isCodeVisible = !isCodeVisible }) {
            Text(if (isCodeVisible) "Ẩn mã" else "Xem mã")
          }
          if (isCodeVisible) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            ) {
              Box(
                modifier = Modifier
                  .verticalScroll(rememberScrollState())
                  .horizontalScroll(rememberScrollState())
                  .padding(10.dp)
              ) {
                SelectionContainer {
                  Text(
                    text = GoogleSheetScriptTemplate.APPS_SCRIPT_CODE,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurface
                  )
                }
              }
            }
          }
        }

        StepCard(number = 3, title = "Deploy thành Web App") {
          StepText(
            "Trong Apps Script, bấm Deploy (góc trên phải) → New deployment → bấm ⚙️ → chọn Web app, đặt:\n" +
              "   • Execute as: Me (chính bạn)\n" +
              "   • Who has access: Anyone (bắt buộc, nếu không app báo lỗi 403)\n" +
              "Bấm Deploy → Authorize access → chọn tài khoản. Nếu Google báo \"Google hasn't verified this app\", " +
              "bấm Advanced → Go to … (unsafe) → Allow (đây là script của chính bạn).\n" +
              "Cuối cùng sao chép URL Web App (kết thúc bằng /exec)."
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFEF7E0),
            border = BorderStroke(1.dp, Color(0xFFF9AB00)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "⚠️ Bị lỗi 403? Vào Deploy → Manage deployments → ✏️ Edit → Who has access: Anyone → Deploy.\n" +
                "Cập nhật script về sau: Manage deployments → ✏️ Edit → Version: New version → Deploy (URL giữ nguyên).\n" +
                "Giữ kín URL: ai có URL đều đọc/ghi được Sheet của bạn.",
              fontSize = 11.sp,
              lineHeight = 16.sp,
              color = Color(0xFF704000),
              modifier = Modifier.padding(10.dp)
            )
          }
        }
      }
    }

    // ---------------- Bước 4: URL ----------------
    StepCard(number = 4, title = "Dán URL Web App vào đây") {
      OutlinedTextField(
        value = inputUrl,
        onValueChange = {
          inputUrl = it
          onUpdateUrl(it)
        },
        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("google_sheet_url_input"),
        supportingText = if (hasUrl && !inputUrl.trim().startsWith("https://script.google.com/")) {
          { Text("URL đúng có dạng https://script.google.com/macros/s/…/exec") }
        } else null,
        shape = RoundedCornerShape(12.dp),
        trailingIcon = {
          IconButton(
            onClick = {
              val clip = clipboardManager.getText()?.text
              if (!clip.isNullOrBlank()) {
                inputUrl = clip.trim()
                onUpdateUrl(inputUrl)
                Toast.makeText(context, "Đã dán URL", Toast.LENGTH_SHORT).show()
              }
            }
          ) {
            Icon(Icons.Default.ContentPaste, contentDescription = "Dán URL", tint = MaterialTheme.colorScheme.primary)
          }
        }
      )
      // Khoá bí mật: Sheet ghi nhớ khoá ở lần kết nối đầu, sau đó chỉ nhận yêu cầu có đúng khoá.
      OutlinedTextField(
        value = inputKey,
        onValueChange = {
          inputKey = it.uppercase()
          if (inputKey.isNotBlank()) onUpdateKey(inputKey)
        },
        label = { Text("Khoá bí mật") },
        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("google_sheet_key_input"),
        supportingText = {
          Text(
            "Sheet ghi nhớ khoá này ở lần kết nối đầu tiên; người khác có URL nhưng không có khoá " +
              "sẽ không đọc/ghi được. Đổi điện thoại: nhập khoá cũ vào đây. Giữ kín như mật khẩu."
          )
        },
        shape = RoundedCornerShape(12.dp),
        trailingIcon = {
          IconButton(
            onClick = {
              clipboardManager.setText(AnnotatedString(inputKey))
              Toast.makeText(context, "Đã chép khoá", Toast.LENGTH_SHORT).show()
            }
          ) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Chép khoá", tint = MaterialTheme.colorScheme.primary)
          }
        }
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = {
            isTestingConnection = true
            feedbackMessage = null
            onTestConnection(inputUrl) { success, resultMsg ->
              isTestingConnection = false
              isFeedbackSuccess = success
              feedbackMessage = if (success) "$resultMsg. Tiếp tục bước 5." else resultMsg
              if (success) isGuideExpanded = false
            }
          },
          enabled = hasUrl && !isTestingConnection,
          modifier = Modifier.weight(1f).testTag("btn_test_sheet_connection"),
          colors = ButtonDefaults.buttonColors(containerColor = GoogleSheetsGreenDark),
          shape = RoundedCornerShape(10.dp)
        ) {
          if (isTestingConnection) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Đang kiểm tra...")
          } else {
            Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Kiểm tra kết nối")
          }
        }
        OutlinedButton(
          onClick = {
            isSendingTestRow = true
            feedbackMessage = null
            onSendTestTransaction { success, msg ->
              isSendingTestRow = false
              isFeedbackSuccess = success
              feedbackMessage = msg
            }
          },
          enabled = hasUrl && !isSendingTestRow,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("btn_send_test_row")
        ) {
          if (isSendingTestRow) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Dòng thử")
          }
        }
      }
    }

    // ---------------- Bước 5: dữ liệu ----------------
    StepCard(number = 5, title = "Đưa dữ liệu hiện có lên Sheet") {
      StepText(
        "Bấm một lần để chép toàn bộ giao dịch đang có lên Sheet. Từ đó trở đi, mỗi lần thêm/sửa/xoá " +
          "giao dịch app sẽ tự động ghi lên Sheet. Nếu mất mạng, app ghi nhớ và tự gửi lại khi có mạng."
      )
      if (syncState.pendingCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth().testTag("pending_sync_row"),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            Icons.Default.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            "Còn ${syncState.pendingCount} thay đổi chưa gửi lên Sheet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
          )
          TextButton(
            onClick = {
              isRetrying = true
              onRetryPending { success, msg ->
                isRetrying = false
                isFeedbackSuccess = success
                feedbackMessage = msg
              }
            },
            enabled = !isRetrying,
            modifier = Modifier.testTag("btn_retry_pending")
          ) {
            Text(if (isRetrying) "Đang gửi..." else "Gửi lại ngay")
          }
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = {
            isSyncingAll = true
            feedbackMessage = null
            onSyncAll { success, msg ->
              isSyncingAll = false
              isFeedbackSuccess = success
              feedbackMessage = msg
            }
          },
          enabled = hasUrl && !isSyncingAll,
          modifier = Modifier.weight(1f).testTag("btn_sync_all_to_sheet"),
          shape = RoundedCornerShape(12.dp)
        ) {
          if (isSyncingAll) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Đẩy lên Sheet")
          }
        }
        OutlinedButton(
          onClick = {
            isPullingData = true
            feedbackMessage = null
            onPullFromSheet { success, msg, _ ->
              isPullingData = false
              isFeedbackSuccess = success
              feedbackMessage = msg
            }
          },
          enabled = hasUrl && !isPullingData,
          modifier = Modifier.weight(1f).testTag("btn_pull_from_sheet"),
          shape = RoundedCornerShape(12.dp)
        ) {
          if (isPullingData) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Tải về máy")
          }
        }
      }
      StepText("\"Tải về máy\" dùng khi đổi điện thoại hoặc cài lại app: lấy dữ liệu từ Sheet về.")
    }
  }
}

@Composable
private fun StepCard(number: Int, title: String, content: @Composable ColumnScope.() -> Unit) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(GoogleSheetsGreen),
          contentAlignment = Alignment.Center
        ) {
          Text(number.toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
      }
      content()
    }
  }
}

@Composable
private fun StepText(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    lineHeight = 18.sp
  )
}

@Composable
private fun InfoBox(text: String) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
      Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(text = text, style = MaterialTheme.typography.bodySmall, lineHeight = 18.sp)
    }
  }
}
