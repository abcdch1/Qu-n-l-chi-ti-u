package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.WalletEntity
import com.example.util.DateUtils
import java.util.Calendar
import java.util.TimeZone

private enum class ExportPreset(val label: String) {
  THIS_MONTH("Tháng này"),
  LAST_MONTH("Tháng trước"),
  LAST_3_MONTHS("3 tháng gần đây"),
  THIS_YEAR("Năm nay"),
  CUSTOM("Tuỳ chọn khoảng ngày")
}

/**
 * Hộp thoại chọn khoảng thời gian (và ví) để xuất Excel. [onExport] nhận (từ, đến) theo giờ máy, đã bao
 * trọn cả ngày: từ 00:00:00.000 ngày đầu đến 23:59:59.999 ngày cuối; walletId = null nghĩa là "Tất cả ví".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportExcelDialog(
  wallets: List<WalletEntity> = emptyList(),
  initialWalletId: Long? = null,
  onDismiss: () -> Unit,
  onExport: (startMillis: Long, endMillis: Long, walletId: Long?) -> Unit
) {
  var preset by remember { mutableStateOf(ExportPreset.THIS_MONTH) }
  var selectedWalletId by remember {
    mutableStateOf(initialWalletId?.takeIf { id -> wallets.any { it.id == id } })
  }
  // Chỉ có một ví thì luôn xuất theo ví đó / tất cả (như nhau), không cần chọn
  val exportWalletId: Long? = if (wallets.size > 1) selectedWalletId else null
  var customRange by remember { mutableStateOf<Pair<Long, Long>?>(null) }
  var showPicker by remember { mutableStateOf(false) }

  val range: Pair<Long, Long>? = when (preset) {
    ExportPreset.THIS_MONTH -> DateUtils.getMonthRange(0)
    ExportPreset.LAST_MONTH -> DateUtils.getMonthRange(-1)
    ExportPreset.LAST_3_MONTHS -> Pair(DateUtils.getMonthRange(-2).first, DateUtils.getMonthRange(0).second)
    ExportPreset.THIS_YEAR -> yearRange()
    ExportPreset.CUSTOM -> customRange
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Xuất file Excel") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          "Chọn khoảng thời gian. File gồm 2 phần THU và CHI, mỗi phần có STT, Nội dung, Số tiền, Ghi chú.",
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ExportPreset.entries.forEach { option ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                preset = option
                if (option == ExportPreset.CUSTOM) showPicker = true
              }
              .height(44.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            RadioButton(
              selected = preset == option,
              onClick = {
                preset = option
                if (option == ExportPreset.CUSTOM) showPicker = true
              }
            )
            Text(option.label)
          }
        }
        if (preset == ExportPreset.CUSTOM) {
          OutlinedButton(
            onClick = { showPicker = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Default.DateRange, contentDescription = null)
            Text(
              text = customRange?.let { "${DateUtils.formatDate(it.first)} → ${DateUtils.formatDate(it.second)}" }
                ?: "Chọn ngày bắt đầu và kết thúc",
              modifier = Modifier.padding(start = 8.dp)
            )
          }
        }
        range?.let {
          Text(
            text = "Từ ${DateUtils.formatDate(it.first)} đến ${DateUtils.formatDate(it.second)}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 6.dp)
          )
        }

        if (wallets.size > 1) {
          Text(
            text = "Ví",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 12.dp)
          )
          WalletRadioRow(
            label = "Tất cả ví",
            dotColor = MaterialTheme.colorScheme.primary,
            selected = selectedWalletId == null,
            onClick = { selectedWalletId = null }
          )
          wallets.forEach { wallet ->
            WalletRadioRow(
              label = wallet.name,
              dotColor = walletColor(wallet.colorIndex),
              selected = selectedWalletId == wallet.id,
              onClick = { selectedWalletId = wallet.id }
            )
          }
          Text(
            text = if (selectedWalletId == null) {
              "Tất cả ví: bỏ qua các lần chuyển tiền giữa các ví, nội dung mỗi dòng kèm tên ví."
            } else {
              "Một ví: gồm cả tiền chuyển vào và chuyển ra khỏi ví này."
            },
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { range?.let { onExport(it.first, it.second, exportWalletId) } },
        enabled = range != null,
        modifier = Modifier.testTag("btn_confirm_export_excel")
      ) { Text("Xuất Excel") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
  )

  if (showPicker) {
    val pickerState = rememberDateRangePickerState()
    DatePickerDialog(
      onDismissRequest = { showPicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            val s = pickerState.selectedStartDateMillis
            // Chỉ chọn 1 ngày -> xuất đúng ngày đó
            val e = pickerState.selectedEndDateMillis ?: s
            if (s != null && e != null) {
              customRange = Pair(utcDayToLocalStart(s), utcDayToLocalEnd(e))
            }
            showPicker = false
          },
          enabled = pickerState.selectedStartDateMillis != null
        ) { Text("Chọn") }
      },
      dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Huỷ") } }
    ) {
      DateRangePicker(
        state = pickerState,
        title = { Text("Chọn khoảng ngày", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
        modifier = Modifier.height(480.dp)
      )
    }
  }
}

@Composable
private fun WalletRadioRow(
  label: String,
  dotColor: Color,
  selected: Boolean,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .height(44.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    RadioButton(selected = selected, onClick = onClick)
    Box(
      modifier = Modifier
        .size(10.dp)
        .clip(CircleShape)
        .background(dotColor)
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(label)
  }
}

private fun yearRange(): Pair<Long, Long> {
  val start = Calendar.getInstance().apply {
    set(Calendar.MONTH, Calendar.JANUARY)
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
  }
  val end = (start.clone() as Calendar).apply {
    set(Calendar.MONTH, Calendar.DECEMBER)
    set(Calendar.DAY_OF_MONTH, 31)
    set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
  }
  return Pair(start.timeInMillis, end.timeInMillis)
}

/**
 * DateRangePicker trả về 00:00 UTC của ngày được chọn. Chuyển sang đầu/cuối NGÀY ĐÓ theo giờ máy
 * (Việt Nam UTC+7), nếu không sẽ lệch 7 tiếng và sót giao dịch buổi tối ngày cuối.
 */
private fun utcDayToLocal(utcMillis: Long, endOfDay: Boolean): Long {
  val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
  return Calendar.getInstance().apply {
    clear()
    set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
    if (endOfDay) {
      set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
    }
  }.timeInMillis
}

private fun utcDayToLocalStart(utcMillis: Long) = utcDayToLocal(utcMillis, endOfDay = false)
private fun utcDayToLocalEnd(utcMillis: Long) = utcDayToLocal(utcMillis, endOfDay = true)
