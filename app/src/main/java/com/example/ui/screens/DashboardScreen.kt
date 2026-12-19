package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.remote.GoogleSheetSyncState
import com.example.ui.FinanceUiState
import com.example.ui.WalletSummary
import com.example.ui.components.BudgetAlertBanner
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.WalletSelector
import com.example.ui.components.walletColor
import com.example.ui.theme.Emerald40
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.util.BudgetPeriodUtils
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils
import com.example.util.DateUtils

@Composable
fun DashboardScreen(
  uiState: FinanceUiState,
  syncState: GoogleSheetSyncState? = null,
  onOpenSheetSync: () -> Unit = {},
  onAddTransactionClicked: () -> Unit,
  onViewAllTransactionsClicked: () -> Unit,
  onViewBudgetsClicked: () -> Unit,
  onTransactionClicked: (TransactionEntity) -> Unit,
  modifier: Modifier = Modifier,
  onSelectWallet: (Long?) -> Unit = {},
  onAddWallet: () -> Unit = {},
  onEditWallet: (WalletEntity) -> Unit = {},
  onTransferClicked: () -> Unit = {}
) {
  val selectedWalletId = uiState.selectedWalletId
  val showWalletTag = selectedWalletId == null && uiState.wallets.size > 1

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    item {
      Spacer(modifier = Modifier.height(4.dp))
      // App Header with Month and Google Sheets Cloud Sync Pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            text = "Tài chính cá nhân",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = uiState.selectedMonthName,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        // Google Sheet Cloud Sync status pill
        Surface(
          onClick = onOpenSheetSync,
          shape = RoundedCornerShape(20.dp),
          color = if (syncState?.isConnected == true) Color(0xFFE6F4EA) else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(
            1.dp,
            if (syncState?.isConnected == true) Color(0xFF0F9D58) else MaterialTheme.colorScheme.outlineVariant
          ),
          modifier = Modifier.testTag("btn_dashboard_sheet_sync")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Default.TableChart,
              contentDescription = "Đồng bộ Google Sheet",
              tint = if (syncState?.isConnected == true) Color(0xFF0B8043) else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (syncState?.isSyncing == true) "Đang đồng bộ..."
                     else if (syncState?.isConnected == true) "Đã kết nối"
                     else if (syncState?.isGoogleMode == true) "Chưa kết nối"
                     else "Trên máy",
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (syncState?.isConnected == true) Color(0xFF0B8043) else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (syncState?.isConnected == true) {
              Spacer(modifier = Modifier.width(5.dp))
              Box(
                modifier = Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF0F9D58))
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      WalletSelector(
        wallets = uiState.wallets,
        selectedWalletId = selectedWalletId,
        onSelect = onSelectWallet
      )
    }

    // Wallet balances section
    item {
      WalletBalanceSection(
        wallets = uiState.wallets,
        selectedWalletId = selectedWalletId,
        totalBalance = uiState.totalBalance,
        onEditWallet = onEditWallet,
        onAddWallet = onAddWallet,
        onTransferClicked = onTransferClicked
      )
    }

    // Automated Budget Alerts Banner (if any warning or exceeded)
    item {
      BudgetAlertBanner(
        alerts = uiState.activeAlerts,
        onViewBudgetsClicked = onViewBudgetsClicked
      )
    }

    // Hero Financial Summary Card
    item {
      Card(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(20.dp))
          .testTag("hero_financial_card"),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.linearGradient(
                colors = listOf(EmeraldDark, Emerald40)
              )
            )
            .padding(20.dp)
        ) {
          Column {
            Text(
              text = "Thu – chi (${uiState.selectedMonthName})",
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
              color = Color.White.copy(alpha = 0.8f)
            )

            Spacer(modifier = Modifier.height(4.dp))

            val isPositive = uiState.netSavings >= 0
            Text(
              text = (if (isPositive) "+" else "") + CurrencyUtils.formatCurrency(uiState.netSavings),
              fontSize = 28.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Income & Expense Sub-Pills
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              // Income Box
              Box(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color.White.copy(alpha = 0.15f))
                  .padding(12.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = Icons.Default.ArrowDownward,
                      contentDescription = "Thu nhập",
                      tint = Color.White,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(
                      text = "Thu nhập",
                      fontSize = 11.sp,
                      color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                      text = CurrencyUtils.formatCurrency(uiState.currentMonthIncome),
                      fontSize = 13.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color.White
                    )
                  }
                }
              }

              // Expenses Box
              Box(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color.White.copy(alpha = 0.15f))
                  .padding(12.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = Icons.Default.ArrowUpward,
                      contentDescription = "Chi tiêu",
                      tint = Color.White,
                      modifier = Modifier.size(16.dp)
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(
                      text = "Chi tiêu",
                      fontSize = 11.sp,
                      color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                      text = CurrencyUtils.formatCurrency(uiState.currentMonthExpenses),
                      fontSize = 13.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color.White
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // Quick Actions
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = onAddTransactionClicked,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("quick_add_expense_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary
          )
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Thêm giao dịch", fontWeight = FontWeight.Bold)
        }

        Button(
          onClick = onViewBudgetsClicked,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("quick_budget_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
          )
        ) {
          Text("Ngân sách & Cảnh báo", fontWeight = FontWeight.SemiBold)
        }
      }
    }

    // Google Sheets Cloud API Real-Time Sync Banner Card
    item {
      Card(
        onClick = onOpenSheetSync,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("card_google_sheet_sync_status"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
          containerColor = if (syncState?.isConnected == true) Color(0xFFF1F8F4) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        border = BorderStroke(
          1.dp,
          if (syncState?.isConnected == true) Color(0xFF0F9D58).copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(if (syncState?.isConnected == true) Color(0xFFE6F4EA) else MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.TableChart,
              contentDescription = null,
              tint = if (syncState?.isConnected == true) Color(0xFF0F9D58) else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp)
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = "Lưu trữ & Đồng bộ",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
              )
              if (syncState?.isRealtimeSyncEnabled == true) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = Color(0xFFE6F4EA)
                ) {
                  Text(
                    text = "TRỰC TIẾP",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F9D58),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                  )
                }
              }
            }

            Text(
              text = when {
                syncState?.isGoogleMode != true ->
                  "Đang chỉ lưu trên máy • Chạm để bật sao lưu Google Drive"
                syncState?.isConnected == true ->
                  "Tự động đồng bộ lên Google Sheet • ${syncState?.lastSyncStatus.orEmpty()}"
                syncState?.scriptUrl.isNullOrBlank() ->
                  "Chưa hoàn tất cài đặt • Chạm để xem hướng dẫn"
                else ->
                  "Lỗi đồng bộ • ${syncState?.lastSyncStatus.orEmpty()}"
              },
              fontSize = 12.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    // Category Expense Breakdown (Donut Chart)
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Cơ cấu chi tiêu",
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface
            )

            Text(
              text = "${uiState.categorySpendMap.size} danh mục",
              fontSize = 12.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          CategoryDonutChart(
            categorySpendMap = uiState.categorySpendMap,
            totalExpense = uiState.currentMonthExpenses
          )
        }
      }
    }

    // Recent Transactions Section
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "Giao dịch gần đây",
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface
        )

        TextButton(onClick = onViewAllTransactionsClicked) {
          Text("Xem tất cả (${uiState.filteredTransactions.size})")
          Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }

    val recentTransactions = uiState.filteredTransactions.take(5)
    if (recentTransactions.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(
              imageVector = Icons.Default.ReceiptLong,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "Chưa có giao dịch nào",
              fontSize = 14.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      items(recentTransactions, key = { it.id }) { tx ->
        TransactionRowItem(
          transaction = tx,
          onClick = { onTransactionClicked(tx) },
          walletName = if (showWalletTag) uiState.walletName(tx.walletId) else null
        )
      }
    }

    item {
      Spacer(modifier = Modifier.height(80.dp)) // padding for bottom nav
    }
  }
}

@Composable
fun TransactionRowItem(
  transaction: TransactionEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  /** Khác null -> hiện tên ví dạng nhãn nhỏ (khi đang xem "Tất cả ví"). */
  walletName: String? = null
) {
  val catInfo = CategoryConstants.getCategoryInfo(transaction.category)
  val isExpense = transaction.type == TransactionType.EXPENSE
  val isTransfer = transaction.isTransfer

  Card(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable { onClick() }
      .testTag("transaction_item_${transaction.id}"),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(CircleShape)
          .background(
            if (isTransfer) MaterialTheme.colorScheme.surfaceVariant else catInfo.color.copy(alpha = 0.15f)
          ),
        contentAlignment = Alignment.Center
      ) {
        if (isTransfer) {
          Icon(
            imageVector = Icons.Default.SwapHoriz,
            contentDescription = "Chuyển tiền",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
          )
        } else {
          Icon(
            imageVector = catInfo.icon,
            contentDescription = CategoryConstants.displayName(catInfo.name),
            tint = catInfo.color,
            modifier = Modifier.size(22.dp)
          )
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = transaction.title,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (walletName != null) {
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = MaterialTheme.colorScheme.secondaryContainer
            ) {
              Text(
                text = walletName,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text(
            text = "${CategoryConstants.displayName(transaction.category)} • ${DateUtils.formatShortDate(transaction.timestamp)}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        val amountPrefix = when {
          isTransfer -> "⇄ "
          isExpense -> "-"
          else -> "+"
        }
        val amountColor = when {
          isTransfer -> MaterialTheme.colorScheme.onSurfaceVariant
          isExpense -> ExpenseRed
          else -> IncomeGreen
        }

        Text(
          text = amountPrefix + CurrencyUtils.formatCurrency(transaction.amount),
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          color = amountColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = CategoryConstants.displayName(transaction.paymentMethod),
          fontSize = 10.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

/** Khu vực số dư: tổng số dư + danh sách thẻ ví cuộn ngang + thẻ "Thêm ví". */
@Composable
private fun WalletBalanceSection(
  wallets: List<WalletSummary>,
  selectedWalletId: Long?,
  totalBalance: Double,
  onEditWallet: (WalletEntity) -> Unit,
  onAddWallet: () -> Unit,
  onTransferClicked: () -> Unit
) {
  Column(modifier = Modifier.fillMaxWidth().testTag("wallet_balance_section")) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (selectedWalletId == null) "Tổng số dư" else "Số dư ví",
          fontSize = 13.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
          text = CurrencyUtils.formatCurrency(totalBalance),
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          color = if (totalBalance < 0) ExpenseRed else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag("text_total_balance")
        )
      }
      if (wallets.size >= 2) {
        TextButton(
          onClick = onTransferClicked,
          modifier = Modifier.testTag("btn_transfer_between_wallets")
        ) {
          Icon(
            imageVector = Icons.Default.SwapHoriz,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Chuyển tiền")
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      items(wallets, key = { it.wallet.id }) { summary ->
        WalletCard(
          summary = summary,
          highlighted = selectedWalletId != null && summary.wallet.id == selectedWalletId,
          onClick = { onEditWallet(summary.wallet) }
        )
      }
      item(key = "add_wallet") {
        OutlinedCard(
          onClick = onAddWallet,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .width(120.dp)
            .height(118.dp)
            .testTag("btn_add_wallet")
        ) {
          Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Thêm ví",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary
            )
          }
        }
      }
    }
  }
}

@Composable
private fun WalletCard(
  summary: WalletSummary,
  highlighted: Boolean,
  onClick: () -> Unit
) {
  val wallet = summary.wallet
  val color = walletColor(wallet.colorIndex)
  Card(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = if (highlighted) BorderStroke(2.dp, color) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .width(190.dp)
      .height(118.dp)
      .testTag("wallet_card_${wallet.id}")
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.AccountBalanceWallet,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp)
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = wallet.name,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = CurrencyUtils.formatCurrency(summary.balance),
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        color = if (summary.balance < 0) ExpenseRed else MaterialTheme.colorScheme.onSurface
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = BudgetPeriodUtils.periodLabelOf(wallet.period) + " • " + summary.period.label,
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = "Đã chi: " + CurrencyUtils.formatCurrency(summary.periodExpense),
        fontSize = 11.sp,
        maxLines = 1,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}
