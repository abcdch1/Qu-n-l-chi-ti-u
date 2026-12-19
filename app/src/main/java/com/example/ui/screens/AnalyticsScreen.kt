package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TransactionType
import com.example.ui.FinanceUiState
import com.example.ui.components.WalletSelector
import com.example.ui.theme.AlertWarningAmber
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils
import com.example.util.DateUtils
import java.util.Locale

@Composable
fun AnalyticsScreen(
  uiState: FinanceUiState,
  modifier: Modifier = Modifier,
  onSelectWallet: (Long?) -> Unit = {}
) {
  val walletLabel = uiState.selectedWallet?.name ?: "Tất cả ví"
  val totalIncome = uiState.currentMonthIncome
  val totalExpense = uiState.currentMonthExpenses
  val savingsRate = if (totalIncome > 0) ((totalIncome - totalExpense) / totalIncome) * 100.0 else 0.0

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    item {
      Spacer(modifier = Modifier.height(4.dp))
      Column {
        Text(
          text = "Phân tích tài chính",
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "$walletLabel • Xu hướng chi tiêu & tiết kiệm (${uiState.selectedMonthName})",
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (uiState.wallets.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          WalletSelector(
            wallets = uiState.wallets,
            selectedWalletId = uiState.selectedWalletId,
            onSelect = onSelectWallet
          )
        }
      }
    }

    // Savings Rate & Health Card
    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .testTag("savings_rate_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(CircleShape)
                  .background(IncomeGreen.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.Savings,
                  contentDescription = null,
                  tint = IncomeGreen,
                  modifier = Modifier.size(20.dp)
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Tỷ lệ tiết kiệm tháng",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
              )
            }

            Text(
              text = String.format(Locale("vi", "VN"), "%.1f%%", savingsRate.coerceAtLeast(0.0)),
              fontSize = 20.sp,
              fontWeight = FontWeight.Bold,
              color = if (savingsRate >= 20.0) IncomeGreen else if (savingsRate >= 0) AlertWarningAmber else ExpenseRed
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Visual Cash Flow Ratio
          val totalFlow = (totalIncome + totalExpense).coerceAtLeast(1.0)
          val incomeRatio = (totalIncome / totalFlow).toFloat().coerceIn(0f, 1f)

          LinearProgressIndicator(
            progress = { incomeRatio },
            modifier = Modifier
              .fillMaxWidth()
              .height(10.dp)
              .clip(RoundedCornerShape(5.dp)),
            color = IncomeGreen,
            trackColor = ExpenseRed.copy(alpha = 0.8f),
            strokeCap = StrokeCap.Round
          )

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = "Thu nhập: " + CurrencyUtils.formatCurrency(totalIncome),
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = IncomeGreen
            )
            Text(
              text = "Đã chi: " + CurrencyUtils.formatCurrency(totalExpense),
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = ExpenseRed
            )
          }
        }
      }
    }

    // Category Spending Distribution Bars
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = "Xếp hạng danh mục",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Spacer(modifier = Modifier.height(14.dp))

          val sortedCategories = uiState.categorySpendMap.entries.sortedByDescending { it.value }
          if (sortedCategories.isEmpty()) {
            Text(
              text = "Chưa có dữ liệu chi tiêu theo danh mục trong tháng này.",
              fontSize = 13.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              sortedCategories.forEach { (catName, amount) ->
                val catInfo = CategoryConstants.getCategoryInfo(catName)
                val percent = if (totalExpense > 0) (amount / totalExpense) * 100.0 else 0.0

                Column {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Box(
                        modifier = Modifier
                          .size(24.dp)
                          .clip(CircleShape)
                          .background(catInfo.color.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                      ) {
                        Icon(
                          imageVector = catInfo.icon,
                          contentDescription = null,
                          tint = catInfo.color,
                          modifier = Modifier.size(14.dp)
                        )
                      }
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = CategoryConstants.displayName(catName),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                      )
                    }

                    Text(
                      text = "${CurrencyUtils.formatCurrency(amount)} (${percent.toInt()}%)",
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurface
                    )
                  }

                  Spacer(modifier = Modifier.height(6.dp))

                  LinearProgressIndicator(
                    progress = { (percent / 100f).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(6.dp)
                      .clip(RoundedCornerShape(3.dp)),
                    color = catInfo.color,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                  )
                }
              }
            }
          }
        }
      }
    }

    // Payment Method Breakdown
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text(
            text = "Tỷ trọng phương thức thanh toán",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Spacer(modifier = Modifier.height(12.dp))

          // Lấy mọi khoản chi thật của tháng đang xem (không theo ô tìm kiếm/bộ lọc của tab Giao dịch,
          // để khớp với tổng "Đã chi"); bỏ qua chuyển tiền giữa các ví.
          val (monthStart, monthEnd) = DateUtils.getMonthRange(uiState.selectedMonthOffset)
          val methodExpenses = uiState.allTransactions
            .filter {
              !it.isTransfer && it.type == TransactionType.EXPENSE && it.timestamp in monthStart..monthEnd
            }
            .groupBy { it.paymentMethod }
            .mapValues { entry -> entry.value.sumOf { it.amount } }

          if (methodExpenses.isEmpty()) {
            Text(
              text = "Chưa có dữ liệu giao dịch.",
              fontSize = 13.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              methodExpenses.forEach { (method, amount) ->
                val pct = if (totalExpense > 0) (amount / totalExpense) * 100.0 else 0.0
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(text = CategoryConstants.displayName(method), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                  Text(
                    text = "${CurrencyUtils.formatCurrency(amount)} (${pct.toInt()}%)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }
        }
      }
    }

    // Automated Budget Intelligence & Tips
    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Lightbulb,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Gợi ý ngân sách tự động",
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          val topSpend = uiState.categorySpendMap.maxByOrNull { it.value }
          if (topSpend != null) {
            Text(
              text = "• Khoản chi lớn nhất: danh mục '${CategoryConstants.displayName(topSpend.key)}' chiếm ${CurrencyUtils.formatCurrency(topSpend.value)}. Kiểm soát tốt danh mục này sẽ giúp bạn tiết kiệm nhiều nhất.",
              fontSize = 12.sp,
              lineHeight = 17.sp,
              color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
          }

          // Số ngày dùng để chia phụ thuộc tháng đang xem: tháng này = số ngày đã qua,
          // tháng trước = đủ số ngày của tháng đó, tháng tương lai = chưa có dữ liệu.
          val monthOffset = uiState.selectedMonthOffset
          val daysInSelectedMonth = java.util.Calendar.getInstance().apply {
            timeInMillis = DateUtils.getMonthRange(monthOffset).first
          }.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
          val elapsedDays = when {
            monthOffset == 0 -> DateUtils.getCurrentDayOfMonth()
            monthOffset < 0 -> daysInSelectedMonth
            else -> 0
          }
          val dailyAverage = if (elapsedDays > 0) totalExpense / elapsedDays else 0.0
          val averageText = when {
            monthOffset == 0 ->
              "• Mức chi trung bình: bạn đang chi khoảng ${CurrencyUtils.formatCurrency(dailyAverage)}/ngày. Tháng này còn ${DateUtils.getDaysRemainingInCurrentMonth()} ngày (tính cả hôm nay)."
            monthOffset < 0 ->
              "• Mức chi trung bình tháng đó: khoảng ${CurrencyUtils.formatCurrency(dailyAverage)}/ngày trong $daysInSelectedMonth ngày."
            else -> "• Tháng này chưa bắt đầu, chưa có số liệu chi trung bình."
          }
          Text(
            text = averageText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurface
          )
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(88.dp))
    }
  }
}
