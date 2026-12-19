package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BudgetEntity
import com.example.ui.theme.AlertWarningAmber
import com.example.ui.theme.ExpenseRed
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditBudgetDialog(
  initialBudget: BudgetEntity? = null,
  onDismiss: () -> Unit,
  onSave: (category: String, limit: Double, thresholdPercent: Int) -> Unit,
  onDelete: ((BudgetEntity) -> Unit)? = null,
  walletName: String? = null
) {
  var selectedCategory by remember {
    mutableStateOf(initialBudget?.category ?: "Food & Dining")
  }
  var limitText by remember {
    // Chỉ giữ chữ số; mặc định 5.000.000 ₫ mỗi chu kỳ
    mutableStateOf(initialBudget?.monthlyLimit?.roundToLong()?.toString() ?: "5000000")
  }
  var thresholdSlider by remember {
    mutableFloatStateOf(initialBudget?.alertThresholdPercent?.toFloat() ?: 80f)
  }

  // Chỉ danh mục chi thật; danh mục chuyển tiền giữa ví không tính vào ngân sách
  val transferCategories = CategoryConstants.TRANSFER_CATEGORIES.map { it.name }
  val availableCategories = listOf(CategoryConstants.OVERALL) +
    CategoryConstants.EXPENSE_CATEGORIES.map { it.name }.filter { it !in transferCategories }
  val limitNumber = CurrencyUtils.parseAmount(limitText) ?: 0.0

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(
          text = if (initialBudget == null) "Đặt ngân sách" else "Sửa ngân sách: ${CategoryConstants.displayName(initialBudget.category)}",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold
        )
        if (walletName != null) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "Ví: $walletName",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 4.dp)
      ) {
        // Chọn danh mục (chỉ khi tạo ngân sách mới)
        if (initialBudget == null) {
          Text(
            text = "Danh mục",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(6.dp))

          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            availableCategories.forEach { cat ->
              val isSelected = selectedCategory == cat
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                  )
                  .clickable { selectedCategory = cat }
                  .padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Text(
                  text = CategoryConstants.displayName(cat),
                  fontSize = 11.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
        }

        // Hạn mức mỗi chu kỳ (tháng/tuần/đợt theo ví)
        Text(
          text = "Hạn mức mỗi chu kỳ (${CurrencyUtils.SYMBOL})",
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))

        OutlinedTextField(
          value = limitText,
          onValueChange = { input ->
            limitText = input.filter { it.isDigit() }.trimStart('0').take(13)
          },
          trailingIcon = { Text(CurrencyUtils.SYMBOL, fontWeight = FontWeight.Bold) },
          placeholder = { Text("5000000") },
          supportingText = {
            Text(
              if (limitNumber > 0) CurrencyUtils.formatCurrency(limitNumber)
              else "Hạn mức phải lớn hơn 0"
            )
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("budget_limit_input")
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Ngưỡng cảnh báo
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "Ngưỡng cảnh báo tự động",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(
            text = "${thresholdSlider.toInt()}%",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = AlertWarningAmber
          )
        }

        Slider(
          value = thresholdSlider,
          onValueChange = { thresholdSlider = it },
          valueRange = 50f..95f,
          steps = 8,
          colors = SliderDefaults.colors(
            thumbColor = AlertWarningAmber,
            activeTrackColor = AlertWarningAmber
          ),
          modifier = Modifier.fillMaxWidth()
        )

        Text(
          text = "Bạn sẽ nhận cảnh báo khi chi tiêu vượt ${thresholdSlider.toInt()}% hạn mức.",
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (limitNumber > 0) {
            onSave(selectedCategory, limitNumber, thresholdSlider.toInt())
          }
        },
        enabled = limitNumber > 0,
        modifier = Modifier.testTag("save_budget_button")
      ) {
        Text("Lưu ngân sách")
      }
    },
    dismissButton = {
      Row {
        if (initialBudget != null && onDelete != null) {
          TextButton(
            onClick = { onDelete(initialBudget) },
            colors = ButtonDefaults.textButtonColors(contentColor = ExpenseRed)
          ) {
            Text("Xoá")
          }
          Spacer(modifier = Modifier.width(8.dp))
        }
        TextButton(onClick = onDismiss) {
          Text("Huỷ")
        }
      }
    }
  )
}
