package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BudgetAlert
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.ui.theme.AlertDangerBg
import com.example.ui.theme.AlertDangerRed
import com.example.ui.theme.AlertWarningAmber
import com.example.ui.theme.AlertWarningBg
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionSheet(
  initialTransaction: TransactionEntity? = null,
  wallets: List<WalletEntity> = emptyList(),
  defaultWalletId: Long = WalletEntity.DEFAULT_WALLET_ID,
  onDismiss: () -> Unit,
  onSave: (TransactionEntity) -> Unit,
  onSimulateAlert: (category: String, amount: Double, walletId: Long) -> BudgetAlert?,
  modifier: Modifier = Modifier
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var type by remember { mutableStateOf(initialTransaction?.type ?: TransactionType.EXPENSE) }
  // Ô nhập chỉ giữ chữ số (VNĐ không có phần lẻ); số định dạng hiển thị bên dưới ô nhập.
  var amountText by remember {
    mutableStateOf(initialTransaction?.amount?.roundToLong()?.toString() ?: "")
  }
  var title by remember { mutableStateOf(initialTransaction?.title ?: "") }
  var selectedCategory by remember {
    mutableStateOf(
      initialTransaction?.category ?: if (type == TransactionType.EXPENSE) "Food & Dining" else "Salary & Wages"
    )
  }
  var selectedPaymentMethod by remember {
    mutableStateOf(initialTransaction?.paymentMethod ?: CategoryConstants.PAYMENT_METHODS.first())
  }
  var note by remember { mutableStateOf(initialTransaction?.note ?: "") }
  var selectedWalletId by remember { mutableStateOf(initialTransaction?.walletId ?: defaultWalletId) }

  // Gợi ý tiêu đề nhanh theo loại giao dịch
  val titleSuggestions = if (type == TransactionType.EXPENSE) {
    listOf("Đi chợ", "Grab/Taxi", "Cà phê", "Nhà hàng", "Xăng xe", "Nhà thuốc", "Mua sắm", "Tiền nhà")
  } else {
    listOf("Lương", "Làm thêm", "Thưởng", "Cổ tức", "Hoàn tiền", "Quà tặng")
  }

  val amountNumber = CurrencyUtils.parseAmount(amountText) ?: 0.0
  val simulatedAlert = if (type == TransactionType.EXPENSE) {
    onSimulateAlert(selectedCategory, amountNumber, selectedWalletId)
  } else null

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = modifier.testTag("add_edit_transaction_sheet")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 32.dp)
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (initialTransaction == null) "Thêm giao dịch" else "Sửa giao dịch",
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface
        )

        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Đóng",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Chọn loại: Khoản chi / Khoản thu
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant)
          .padding(4.dp)
      ) {
        // Expense Tab
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (type == TransactionType.EXPENSE) ExpenseRed else Color.Transparent)
            .clickable {
              type = TransactionType.EXPENSE
              if (selectedCategory in CategoryConstants.INCOME_CATEGORIES.map { it.name }) {
                selectedCategory = "Food & Dining"
              }
            }
            .padding(vertical = 10.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Khoản chi",
            fontWeight = FontWeight.Bold,
            color = if (type == TransactionType.EXPENSE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp
          )
        }

        // Income Tab
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (type == TransactionType.INCOME) IncomeGreen else Color.Transparent)
            .clickable {
              type = TransactionType.INCOME
              if (selectedCategory in CategoryConstants.EXPENSE_CATEGORIES.map { it.name }) {
                selectedCategory = "Salary & Wages"
              }
            }
            .padding(vertical = 10.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Khoản thu",
            fontWeight = FontWeight.Bold,
            color = if (type == TransactionType.INCOME) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Chọn ví (chỉ khi có nhiều hơn một ví)
      if (wallets.size > 1) {
        Text(
          text = "Ví",
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          wallets.forEach { wallet ->
            val isSelected = selectedWalletId == wallet.id
            val color = walletColor(wallet.colorIndex)
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                  if (isSelected) color.copy(alpha = 0.15f)
                  else MaterialTheme.colorScheme.surfaceVariant
                )
                .border(
                  width = if (isSelected) 1.5.dp else 0.dp,
                  color = if (isSelected) color else Color.Transparent,
                  shape = RoundedCornerShape(12.dp)
                )
                .clickable { selectedWalletId = wallet.id }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("wallet_chip_${wallet.id}"),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(color)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = wallet.name,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }

      // Ô nhập số tiền
      Text(
        text = "Số tiền",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(6.dp))

      OutlinedTextField(
        value = amountText,
        onValueChange = { input ->
          // Chỉ nhận chữ số, tối đa 13 chữ số (nghìn tỷ đồng)
          amountText = input.filter { it.isDigit() }.trimStart('0').take(13)
        },
        trailingIcon = {
          Text(
            text = CurrencyUtils.SYMBOL,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = if (type == TransactionType.EXPENSE) ExpenseRed else IncomeGreen
          )
        },
        placeholder = { Text("0", fontSize = 24.sp) },
        supportingText = {
          if (amountNumber > 0) Text(CurrencyUtils.formatCurrency(amountNumber))
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amount_input")
      )

      // Nút cộng nhanh số tiền
      Spacer(modifier = Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        listOf(20_000L, 50_000L, 100_000L, 500_000L).forEach { preset ->
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(8.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant)
              .clickable {
                val current = CurrencyUtils.parseAmount(amountText)?.roundToLong() ?: 0L
                amountText = (current + preset).toString()
              }
              .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "+" + CurrencyUtils.formatPlain(preset.toDouble()),
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface
            )
          }
        }
      }

      // Cảnh báo ngân sách dự kiến nếu lưu khoản chi này
      AnimatedVisibility(visible = simulatedAlert != null) {
        simulatedAlert?.let { alert ->
          Spacer(modifier = Modifier.height(12.dp))
          Card(
            colors = CardDefaults.cardColors(
              containerColor = if (alert.percentageUsed >= 100) AlertDangerBg else AlertWarningBg
            ),
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(
              1.dp,
              if (alert.percentageUsed >= 100) AlertDangerRed else AlertWarningAmber
            ),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = if (alert.percentageUsed >= 100) AlertDangerRed else AlertWarningAmber,
                modifier = Modifier.size(20.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = alert.message,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (alert.percentageUsed >= 100) AlertDangerRed else AlertWarningAmber
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Tiêu đề & gợi ý
      Text(
        text = "Tiêu đề / Nơi chi tiêu",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(6.dp))

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        placeholder = { Text("VD: Đi chợ, Lương tháng") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("title_input")
      )

      Spacer(modifier = Modifier.height(6.dp))

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        titleSuggestions.take(5).forEach { suggestion ->
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(16.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
              .clickable { title = suggestion }
              .padding(horizontal = 10.dp, vertical = 4.dp)
          ) {
            Text(
              text = suggestion,
              fontSize = 11.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Chọn danh mục
      Text(
        text = "Danh mục",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(8.dp))

      val categoriesToShow = if (type == TransactionType.EXPENSE) {
        CategoryConstants.EXPENSE_CATEGORIES
      } else {
        CategoryConstants.INCOME_CATEGORIES
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        categoriesToShow.forEach { cat ->
          val isSelected = selectedCategory.equals(cat.name, ignoreCase = true)
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(
                if (isSelected) cat.color.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant
              )
              .border(
                width = if (isSelected) 1.5.dp else 0.dp,
                color = if (isSelected) cat.color else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
              )
              .clickable { selectedCategory = cat.name }
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(cat.color.copy(alpha = 0.2f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = cat.icon,
                contentDescription = null,
                tint = cat.color,
                modifier = Modifier.size(14.dp)
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = CategoryConstants.displayName(cat.name),
              fontSize = 12.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
              color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Phương thức thanh toán
      Text(
        text = "Phương thức thanh toán",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(8.dp))

      // Hiển thị đủ mọi phương thức (kể cả phương thức cũ của giao dịch đang sửa) để luôn có một lựa chọn được đánh dấu
      val paymentMethods = (CategoryConstants.PAYMENT_METHODS + listOfNotNull(initialTransaction?.paymentMethod))
        .distinctBy { it.lowercase() }
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        paymentMethods.forEach { method ->
          val isSelected = selectedPaymentMethod.equals(method, ignoreCase = true)
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
              )
              .border(
                width = if (isSelected) 1.dp else 0.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
              )
              .clickable { selectedPaymentMethod = method }
              .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = CategoryConstants.displayName(method),
              fontSize = 11.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
              color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Ghi chú (không bắt buộc)
      Text(
        text = "Ghi chú (không bắt buộc)",
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(6.dp))

      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        placeholder = { Text("Thêm ghi chú hoặc chi tiết...") },
        singleLine = false,
        maxLines = 2,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(24.dp))

      // Nút lưu: bắt buộc có tiêu đề và số tiền > 0
      val isFormValid = amountNumber > 0 && title.isNotBlank()
      if (!isFormValid) {
        Text(
          text = when {
            amountNumber <= 0 && title.isBlank() -> "Nhập số tiền và tiêu đề để lưu"
            amountNumber <= 0 -> "Nhập số tiền lớn hơn 0"
            else -> "Nhập tiêu đề giao dịch"
          },
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 8.dp)
        )
      }
      Button(
        onClick = {
          if (isFormValid) {
            val tx = initialTransaction?.copy(
              title = title.trim(),
              amount = amountNumber,
              type = type,
              category = selectedCategory,
              paymentMethod = selectedPaymentMethod,
              note = note.trim(),
              walletId = selectedWalletId
            ) ?: TransactionEntity(
              title = title.trim(),
              amount = amountNumber,
              type = type,
              category = selectedCategory,
              paymentMethod = selectedPaymentMethod,
              note = note.trim(),
              walletId = selectedWalletId
            )
            onSave(tx)
          }
        },
        enabled = isFormValid,
        colors = ButtonDefaults.buttonColors(
          containerColor = if (type == TransactionType.EXPENSE) ExpenseRed else IncomeGreen
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("save_transaction_button")
      ) {
        Text(
          text = if (initialTransaction == null) "Lưu giao dịch" else "Cập nhật giao dịch",
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = Color.White
        )
      }
    }
  }
}
