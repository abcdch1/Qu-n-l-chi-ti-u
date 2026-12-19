package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BudgetPeriod
import com.example.data.model.WalletEntity
import com.example.ui.WalletSummary
import com.example.util.CurrencyUtils
import com.example.util.DateUtils
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToLong

private data class PeriodOption(val period: BudgetPeriod, val label: String)

private val PeriodOptions = listOf(
  PeriodOption(BudgetPeriod.MONTHLY, "Theo tháng"),
  PeriodOption(BudgetPeriod.WEEKLY, "Theo tuần (Thứ Hai – Chủ nhật)"),
  PeriodOption(BudgetPeriod.CUSTOM, "Theo đợt (tự chọn ngày)")
)

/**
 * Hộp thoại thêm/sửa ví. [initial] = null nghĩa là thêm ví mới.
 * [onSave] nhận WalletEntity (giữ nguyên id khi sửa, id = 0 khi thêm mới).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletEditDialog(
  initial: WalletEntity?,
  canDelete: Boolean,
  onDismiss: () -> Unit,
  onSave: (WalletEntity) -> Unit,
  onDelete: (WalletEntity) -> Unit
) {
  var name by remember { mutableStateOf(initial?.name.orEmpty()) }
  var balanceText by remember {
    mutableStateOf(
      initial?.initialBalance?.let { b -> if (b == 0.0) "" else kotlin.math.abs(b).roundToLong().toString() }.orEmpty()
    )
  }
  var colorIndex by remember { mutableStateOf(initial?.colorIndex ?: 0) }
  var period by remember { mutableStateOf(initial?.period ?: BudgetPeriod.MONTHLY) }
  var customRange by remember {
    val s = initial?.customStart
    val e = initial?.customEnd
    mutableStateOf(if (s != null && e != null && e >= s) Pair(s, e) else null)
  }
  var showPicker by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  val parsedBalance = CurrencyUtils.parseAmount(balanceText) ?: 0.0
  val currentRange = customRange
  val canSave = name.isNotBlank() && (period != BudgetPeriod.CUSTOM || currentRange != null)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Thêm ví" else "Sửa ví") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(50) },
          label = { Text("Tên ví") },
          placeholder = { Text("VD: Tiền mặt, Vietcombank, MoMo") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_wallet_name")
        )

        OutlinedTextField(
          value = balanceText,
          onValueChange = { input -> balanceText = input.filter { it.isDigit() }.take(15) },
          label = { Text("Số dư ban đầu") },
          placeholder = { Text("0") },
          singleLine = true,
          trailingIcon = { Text(CurrencyUtils.SYMBOL, fontWeight = FontWeight.SemiBold) },
          supportingText = { Text(CurrencyUtils.formatCurrency(parsedBalance)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_wallet_initial_balance")
        )

        Text("Màu", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          WalletColors.forEachIndexed { index, color ->
            val selected = index == colorIndex
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                  width = if (selected) 2.dp else 0.dp,
                  color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                  shape = CircleShape
                )
                .clickable { colorIndex = index },
              contentAlignment = Alignment.Center
            ) {
              if (selected) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "Đã chọn",
                  tint = Color.White,
                  modifier = Modifier.size(16.dp)
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text("Chu kỳ ngân sách", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
          "Ngân sách của ví được tính lại theo chu kỳ này.",
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column {
          PeriodOptions.forEach { option ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clickable {
                  period = option.period
                  if (option.period == BudgetPeriod.CUSTOM && customRange == null) showPicker = true
                },
              verticalAlignment = Alignment.CenterVertically
            ) {
              RadioButton(
                selected = period == option.period,
                onClick = {
                  period = option.period
                  if (option.period == BudgetPeriod.CUSTOM && customRange == null) showPicker = true
                }
              )
              Text(option.label, fontSize = 14.sp)
            }
          }
        }

        if (period == BudgetPeriod.CUSTOM) {
          OutlinedButton(
            onClick = { showPicker = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Default.DateRange, contentDescription = null)
            Text(
              text = currentRange?.let { "${DateUtils.formatDate(it.first)} → ${DateUtils.formatDate(it.second)}" }
                ?: "Chọn ngày bắt đầu và kết thúc",
              modifier = Modifier.padding(start = 8.dp)
            )
          }
        }

        if (canDelete && initial != null) {
          TextButton(
            onClick = { showDeleteConfirm = true },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("btn_delete_wallet")
          ) {
            Text("Xoá ví", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val range = customRange
          val isCustom = period == BudgetPeriod.CUSTOM
          val base = initial ?: WalletEntity(name = "")
          onSave(
            base.copy(
              name = name.trim(),
              colorIndex = colorIndex,
              initialBalance = parsedBalance,
              budgetPeriod = period.name,
              customStart = if (isCustom) range?.first else null,
              customEnd = if (isCustom) range?.second else null
            )
          )
        },
        enabled = canSave,
        modifier = Modifier.testTag("btn_save_wallet")
      ) { Text("Lưu") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
  )

  if (showPicker) {
    val existing = customRange
    val pickerState = rememberDateRangePickerState(
      initialSelectedStartDateMillis = existing?.let { localToUtcDay(it.first) },
      initialSelectedEndDateMillis = existing?.let { localToUtcDay(it.second) }
    )
    DatePickerDialog(
      onDismissRequest = { showPicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            val s = pickerState.selectedStartDateMillis
            val e = pickerState.selectedEndDateMillis ?: s
            if (s != null && e != null) {
              customRange = Pair(utcDayToLocalBoundary(s, endOfDay = false), utcDayToLocalBoundary(e, endOfDay = true))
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
        title = { Text("Chọn đợt ngân sách", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
        modifier = Modifier.height(480.dp)
      )
    }
  }

  if (showDeleteConfirm && initial != null) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      title = { Text("Xoá ví") },
      text = {
        Text(
          "Xoá ví \"${initial.name}\"? Toàn bộ giao dịch và ngân sách của ví này sẽ bị xoá. " +
            "Các lệnh chuyển tiền liên quan cũng bị xoá ở cả hai ví. Không thể hoàn tác."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showDeleteConfirm = false
            onDelete(initial)
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
          ),
          modifier = Modifier.testTag("btn_confirm_delete_wallet")
        ) { Text("Xoá") }
      },
      dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Huỷ") } }
    )
  }
}

/** Hộp thoại chuyển tiền giữa hai ví. */
@Composable
fun TransferDialog(
  wallets: List<WalletSummary>,
  defaultFromWalletId: Long?,
  onDismiss: () -> Unit,
  onTransfer: (fromWalletId: Long, toWalletId: Long, amount: Double, note: String) -> Unit
) {
  val initialFrom = wallets.firstOrNull { it.wallet.id == defaultFromWalletId }?.wallet?.id
    ?: wallets.firstOrNull()?.wallet?.id
  val initialTo = wallets.firstOrNull { it.wallet.id != initialFrom }?.wallet?.id

  var fromId by remember { mutableStateOf(initialFrom) }
  var toId by remember { mutableStateOf(initialTo) }
  var amountText by remember { mutableStateOf("") }
  var note by remember { mutableStateOf("") }

  val from = fromId
  val to = toId
  val fromSummary = wallets.firstOrNull { it.wallet.id == from }
  val amount = CurrencyUtils.parseAmount(amountText) ?: 0.0
  val sameWallet = from != null && from == to
  val canTransfer = from != null && to != null && !sameWallet && amount > 0
  val overBalance = fromSummary != null && amount > 0 && amount > fromSummary.balance

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chuyển tiền giữa các ví") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        WalletPickerField(
          label = "Từ ví",
          wallets = wallets,
          selectedId = from,
          onSelect = { fromId = it },
          modifier = Modifier.testTag("picker_transfer_from")
        )
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          IconButton(
            onClick = {
              val oldFrom = fromId
              fromId = toId
              toId = oldFrom
            },
            modifier = Modifier.testTag("btn_swap_transfer_wallets")
          ) {
            Icon(Icons.Default.SwapVert, contentDescription = "Đảo chiều chuyển")
          }
        }
        WalletPickerField(
          label = "Sang ví",
          wallets = wallets,
          selectedId = to,
          onSelect = { toId = it },
          modifier = Modifier.testTag("picker_transfer_to")
        )
        if (sameWallet) {
          Text(
            "Ví nguồn và ví đích phải khác nhau",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.error
          )
        }

        OutlinedTextField(
          value = amountText,
          onValueChange = { input -> amountText = input.filter { it.isDigit() }.take(15) },
          label = { Text("Số tiền") },
          placeholder = { Text("0") },
          singleLine = true,
          trailingIcon = { Text(CurrencyUtils.SYMBOL, fontWeight = FontWeight.SemiBold) },
          supportingText = { Text(CurrencyUtils.formatCurrency(amount)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_transfer_amount")
        )
        if (overBalance) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Warning,
              contentDescription = null,
              tint = Color(0xFFF57C00),
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              "Số tiền lớn hơn số dư ví nguồn",
              fontSize = 12.sp,
              color = Color(0xFFF57C00)
            )
          }
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it.take(200) },
          label = { Text("Ghi chú (không bắt buộc)") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("input_transfer_note")
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val f = fromId
          val t = toId
          if (f != null && t != null && f != t && amount > 0) {
            onTransfer(f, t, amount, note.trim())
          }
        },
        enabled = canTransfer,
        modifier = Modifier.testTag("btn_confirm_transfer")
      ) { Text("Chuyển") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
  )
}

/** Ô chọn ví dạng thả xuống: hiện màu, tên và số dư. */
@Composable
private fun WalletPickerField(
  label: String,
  wallets: List<WalletSummary>,
  selectedId: Long?,
  onSelect: (Long) -> Unit,
  modifier: Modifier = Modifier
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = wallets.firstOrNull { it.wallet.id == selectedId }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(modifier = Modifier.height(4.dp))
    Box {
      Surface(
        onClick = { expanded = true },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (selected != null) {
            Box(
              modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(walletColor(selected.wallet.colorIndex))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                selected.wallet.name,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                "Số dư: " + CurrencyUtils.formatCurrency(selected.balance),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            Text(
              "Chọn ví",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f)
            )
          }
          Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
      }
      DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        wallets.forEach { summary ->
          DropdownMenuItem(
            text = {
              Column {
                Text(summary.wallet.name, fontWeight = FontWeight.SemiBold)
                Text(
                  CurrencyUtils.formatCurrency(summary.balance),
                  fontSize = 12.sp,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            },
            leadingIcon = {
              Box(
                modifier = Modifier
                  .size(12.dp)
                  .clip(CircleShape)
                  .background(walletColor(summary.wallet.colorIndex))
              )
            },
            trailingIcon = {
              if (summary.wallet.id == selectedId) Icon(Icons.Default.Check, contentDescription = null)
            },
            onClick = {
              expanded = false
              onSelect(summary.wallet.id)
            }
          )
        }
      }
    }
  }
}

/**
 * DateRangePicker trả về 00:00 UTC của ngày được chọn. Đổi sang đầu/cuối NGÀY ĐÓ theo giờ máy
 * (Việt Nam UTC+7), tránh lệch 7 tiếng.
 */
private fun utcDayToLocalBoundary(utcMillis: Long, endOfDay: Boolean): Long {
  val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
  return Calendar.getInstance().apply {
    clear()
    set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
    if (endOfDay) {
      set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
    }
  }.timeInMillis
}

/** Ngược lại: thời điểm theo giờ máy -> 00:00 UTC của cùng ngày lịch (để chọn sẵn trên DateRangePicker). */
private fun localToUtcDay(localMillis: Long): Long {
  val local = Calendar.getInstance().apply { timeInMillis = localMillis }
  return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    clear()
    set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
  }.timeInMillis
}
