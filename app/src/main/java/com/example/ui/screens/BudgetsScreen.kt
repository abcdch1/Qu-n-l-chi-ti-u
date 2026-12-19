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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AlertSeverity
import com.example.data.model.BudgetAlert
import com.example.data.model.BudgetEntity
import com.example.data.model.WalletEntity
import com.example.ui.FinanceUiState
import com.example.ui.WalletBudgetGroup
import com.example.ui.components.WalletSelector
import com.example.ui.components.walletColor
import com.example.ui.theme.AlertDangerBg
import com.example.ui.theme.AlertDangerRed
import com.example.ui.theme.AlertSafeBg
import com.example.ui.theme.AlertSafeGreen
import com.example.ui.theme.AlertWarningAmber
import com.example.ui.theme.AlertWarningBg
import com.example.util.BudgetPeriodUtils
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils

@Composable
fun BudgetsScreen(
  uiState: FinanceUiState,
  onAddBudgetClicked: (walletId: Long) -> Unit,
  onEditBudgetClicked: (BudgetEntity) -> Unit,
  onResetDemoData: () -> Unit,
  modifier: Modifier = Modifier,
  onSelectWallet: (Long?) -> Unit = {}
) {
  val activeAlertsCount = uiState.activeAlerts.size
  val hasCritical = uiState.activeAlerts.any { it.severity == AlertSeverity.EXCEEDED }
  val exceededCount = uiState.activeAlerts.count { it.severity == AlertSeverity.EXCEEDED }
  var showResetConfirm by remember { mutableStateOf(false) }
  val defaultAddWalletId: Long = uiState.selectedWalletId
    ?: uiState.budgetGroups.firstOrNull()?.wallet?.id
    ?: WalletEntity.DEFAULT_WALLET_ID

  if (showResetConfirm) {
    AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      icon = {
        Icon(Icons.Default.Warning, contentDescription = null, tint = AlertDangerRed)
      },
      title = { Text("Nạp dữ liệu mẫu?") },
      text = {
        Text(
          "Thao tác này sẽ XOÁ toàn bộ dữ liệu hiện tại (giao dịch và ngân sách) " +
            "và thay bằng dữ liệu mẫu. Không thể hoàn tác."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showResetConfirm = false
            onResetDemoData()
          },
          modifier = Modifier.testTag("btn_confirm_reset_demo")
        ) {
          Text("Xoá & nạp mẫu", color = AlertDangerRed, fontWeight = FontWeight.SemiBold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirm = false }) {
          Text("Huỷ")
        }
      }
    )
  }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      item(key = "budgets_header") {
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Ngân sách & Cảnh báo",
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "Mỗi ví có hạn mức và chu kỳ riêng",
              fontSize = 13.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          Button(
            onClick = { showResetConfirm = true },
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant,
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            shape = RoundedCornerShape(10.dp)
          ) {
            Text("Dữ liệu mẫu", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
        }
        if (uiState.wallets.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          WalletSelector(
            wallets = uiState.wallets,
            selectedWalletId = uiState.selectedWalletId,
            onSelect = onSelectWallet
          )
        }
      }

      // Trạng thái chung của mọi ngân sách đang hiển thị
      item(key = "budget_engine_status") {
        val statusBg = when {
          hasCritical -> AlertDangerBg
          activeAlertsCount > 0 -> AlertWarningBg
          else -> AlertSafeBg
        }
        val statusColor = when {
          hasCritical -> AlertDangerRed
          activeAlertsCount > 0 -> AlertWarningAmber
          else -> AlertSafeGreen
        }
        val statusIcon = when {
          hasCritical -> Icons.Default.Warning
          activeAlertsCount > 0 -> Icons.Default.NotificationsActive
          else -> Icons.Default.CheckCircle
        }
        val statusTitle = when {
          hasCritical -> "$exceededCount ngân sách đã vượt hạn mức!"
          activeAlertsCount > 0 -> "$activeAlertsCount ngân sách sắp chạm ngưỡng cảnh báo"
          else -> "Tất cả ngân sách đều trong mức an toàn"
        }
        val statusSubtitle = when {
          hasCritical -> "Nên xem lại ngay. Chi tiêu đã vượt hạn mức đã đặt."
          activeAlertsCount > 0 -> "Đã chạm ngưỡng cảnh báo. Xem dự báo chi tiêu cuối chu kỳ bên dưới."
          else -> "Tốc độ chi tiêu hiện tại phù hợp với mục tiêu của chu kỳ này."
        }

        Card(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .testTag("budget_engine_status_card"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = statusBg),
          border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.3f))
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(statusColor.copy(alpha = 0.15f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(26.dp)
              )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = statusTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = statusColor
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = statusSubtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                lineHeight = 16.sp
              )
            }
          }
        }
      }

      if (uiState.budgetGroups.isEmpty()) {
        item(key = "no_wallet_groups") {
          EmptyBudgetCard(
            text = "Chưa có ví nào để đặt ngân sách",
            buttonText = "Đặt ngân sách",
            onClick = { onAddBudgetClicked(defaultAddWalletId) }
          )
        }
      }

      // Mỗi ví một nhóm ngân sách, tính theo chu kỳ hiện tại của ví đó
      uiState.budgetGroups.forEach { group ->
        val walletId = group.wallet.id

        item(key = "group_header_$walletId") {
          WalletBudgetGroupHeader(group = group)
        }

        val overallAlert = group.overallAlert
        val overallBudget = group.overallBudget
        if (overallAlert != null) {
          item(key = "group_overall_$walletId") {
            OverallBudgetCard(
              alert = overallAlert,
              onEdit = { overallBudget?.let { onEditBudgetClicked(it) } }
            )
          }
        }

        if (group.categoryAlerts.isNotEmpty()) {
          item(key = "group_cat_header_$walletId") {
            Text(
              text = "Ngân sách theo danh mục (${group.categoryAlerts.size})",
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface
            )
          }
          items(group.categoryAlerts, key = { "group_cat_${walletId}_${it.category}" }) { alert ->
            val budgetEntity = group.budgets.find { it.category.equals(alert.category, ignoreCase = true) }
            CategoryBudgetCard(
              alert = alert,
              onEdit = { budgetEntity?.let { onEditBudgetClicked(it) } }
            )
          }
        }

        // Ngân sách đã tắt cảnh báo (không có trong danh sách cảnh báo) vẫn cho phép sửa
        val inactiveBudgets = group.budgets.filter { !it.isAlertEnabled || it.monthlyLimit <= 0 }
        if (inactiveBudgets.isNotEmpty()) {
          items(inactiveBudgets, key = { "group_inactive_${walletId}_${it.id}" }) { budget ->
            val spent = if (CategoryConstants.isOverall(budget.category)) {
              group.categorySpend.values.sum()
            } else {
              group.categorySpend.entries
                .filter { it.key.equals(budget.category, ignoreCase = true) }
                .sumOf { it.value }
            }
            InactiveBudgetRow(
              budget = budget,
              spent = spent,
              onEdit = { onEditBudgetClicked(budget) }
            )
          }
        }

        if (group.budgets.isEmpty()) {
          item(key = "group_empty_$walletId") {
            Text(
              text = "Chưa đặt ngân sách cho ví này",
              fontSize = 13.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 4.dp)
            )
          }
        }

        item(key = "group_add_$walletId") {
          OutlinedButton(
            onClick = { onAddBudgetClicked(walletId) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("btn_add_budget_wallet_$walletId")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Thêm ngân sách cho ví này")
          }
        }
      }

      item(key = "budgets_bottom_spacer") {
        Spacer(modifier = Modifier.height(88.dp))
      }
    }

    // Add Budget Floating Action Button
    FloatingActionButton(
      onClick = { onAddBudgetClicked(defaultAddWalletId) },
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 20.dp, bottom = 80.dp)
        .testTag("fab_add_budget"),
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = Color.White,
      shape = RoundedCornerShape(16.dp)
    ) {
      Icon(Icons.Default.Add, contentDescription = "Thêm ngân sách")
    }
  }
}

/** Tiêu đề nhóm: màu + tên ví, chu kỳ hiện tại và trạng thái chu kỳ. */
@Composable
private fun WalletBudgetGroupHeader(
  group: WalletBudgetGroup,
  modifier: Modifier = Modifier
) {
  val period = group.period
  val statusText = when {
    period.isNotStarted -> "Chưa bắt đầu"
    period.isFinished -> "Đã kết thúc"
    else -> "Còn ${period.remainingDays} ngày"
  }
  val statusColor = when {
    period.isNotStarted -> MaterialTheme.colorScheme.onSurfaceVariant
    period.isFinished -> AlertDangerRed
    else -> MaterialTheme.colorScheme.primary
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 8.dp)
      .testTag("budget_group_header_${group.wallet.id}")
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(12.dp)
          .clip(CircleShape)
          .background(walletColor(group.wallet.colorIndex))
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = group.wallet.name,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f)
      )
      Text(
        text = statusText,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = statusColor
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      Text(
        text = BudgetPeriodUtils.periodLabelOf(group.wallet.period) + " • " + period.label,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun EmptyBudgetCard(
  text: String,
  buttonText: String,
  onClick: () -> Unit
) {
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
      Text(
        text = text,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(10.dp))
      Button(onClick = onClick, shape = RoundedCornerShape(10.dp)) {
        Text(buttonText)
      }
    }
  }
}

/** Ngân sách đã tắt cảnh báo: chỉ hiện số đã chi / hạn mức và nút sửa. */
@Composable
private fun InactiveBudgetRow(
  budget: BudgetEntity,
  spent: Double,
  onEdit: () -> Unit
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.NotificationsOff,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp)
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = CategoryConstants.displayName(budget.category) + " (đã tắt cảnh báo)",
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "Đã chi ${CurrencyUtils.formatCurrency(spent)} / ${CurrencyUtils.formatCurrency(budget.monthlyLimit)}",
          fontSize = 11.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Default.Edit,
          contentDescription = "Sửa ngân sách",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(15.dp)
        )
      }
    }
  }
}

@Composable
fun OverallBudgetCard(
  alert: BudgetAlert,
  onEdit: () -> Unit,
  modifier: Modifier = Modifier
) {
  val progress = if (alert.monthlyLimit > 0) {
    (alert.spentAmount / alert.monthlyLimit).toFloat().coerceIn(0f, 1f)
  } else 0f
  val progressColor = when (alert.severity) {
    AlertSeverity.EXCEEDED -> AlertDangerRed
    AlertSeverity.WARNING -> AlertWarningAmber
    AlertSeverity.SAFE -> AlertSafeGreen
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .testTag("overall_budget_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            text = CategoryConstants.displayName(CategoryConstants.OVERALL) + " chu kỳ này",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "Cảnh báo khi đạt ${alert.alertThresholdPercent}% (ngưỡng cảnh báo)",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "Sửa ngân sách",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
      ) {
        Text(
          text = CurrencyUtils.formatCurrency(alert.spentAmount),
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          color = progressColor
        )
        Text(
          text = "trên " + CurrencyUtils.formatCurrency(alert.monthlyLimit),
          fontSize = 14.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(10.dp)
          .clip(RoundedCornerShape(5.dp)),
        color = progressColor,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round
      )

      Spacer(modifier = Modifier.height(12.dp))

      // Stats row: Projection and Daily Cap
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
          .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column {
          Text(
            text = "Dự báo cuối chu kỳ",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(
            text = CurrencyUtils.formatCurrency(alert.projectedMonthEndSpend),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          )
        }

        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = "Mức chi an toàn/ngày (còn ${alert.daysRemainingInMonth} ngày)",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(
            text = CurrencyUtils.formatCurrency(alert.recommendedDailyCap) + "/ngày",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (alert.recommendedDailyCap > 0) AlertSafeGreen else AlertDangerRed
          )
        }
      }
    }
  }
}

@Composable
fun CategoryBudgetCard(
  alert: BudgetAlert,
  onEdit: () -> Unit,
  modifier: Modifier = Modifier
) {
  val catInfo = CategoryConstants.getCategoryInfo(alert.category)
  val progress = if (alert.monthlyLimit > 0) {
    (alert.spentAmount / alert.monthlyLimit).toFloat().coerceIn(0f, 1f)
  } else 0f
  val isExceeded = alert.severity == AlertSeverity.EXCEEDED
  val isWarning = alert.severity == AlertSeverity.WARNING

  val badgeColor = when (alert.severity) {
    AlertSeverity.EXCEEDED -> AlertDangerRed
    AlertSeverity.WARNING -> AlertWarningAmber
    AlertSeverity.SAFE -> AlertSafeGreen
  }

  val badgeBg = when (alert.severity) {
    AlertSeverity.EXCEEDED -> AlertDangerBg
    AlertSeverity.WARNING -> AlertWarningBg
    AlertSeverity.SAFE -> AlertSafeBg
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .testTag("budget_card_${alert.category}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(catInfo.color.copy(alpha = 0.15f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = catInfo.icon,
            contentDescription = CategoryConstants.displayName(catInfo.name),
            tint = catInfo.color,
            modifier = Modifier.size(20.dp)
          )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = CategoryConstants.displayName(alert.category),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "Cảnh báo ở mức ${alert.alertThresholdPercent}%",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        // Percentage Badge
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(badgeBg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
          Text(
            text = "${alert.percentageUsed.toInt()}%",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = badgeColor
          )
        }

        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = "Sửa",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Progress bar
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(4.dp)),
        color = badgeColor,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round
      )

      Spacer(modifier = Modifier.height(8.dp))

      // Amounts Spent vs Limit
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "Đã chi: " + CurrencyUtils.formatCurrency(alert.spentAmount),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "Hạn mức: " + CurrencyUtils.formatCurrency(alert.monthlyLimit),
          fontSize = 12.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      // Automated alert pill if threshold breached
      if (isExceeded || isWarning) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(badgeBg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = if (isExceeded) Icons.Default.Warning else Icons.Default.NotificationsActive,
            contentDescription = null,
            tint = badgeColor,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = alert.message,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = badgeColor
          )
        }
      }

      // Run-rate projection helper
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "Dự báo cuối chu kỳ: ${CurrencyUtils.formatCompact(alert.projectedMonthEndSpend)}",
          fontSize = 10.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!isExceeded) {
          Text(
            text = "Còn ${CurrencyUtils.formatCurrency(alert.recommendedDailyCap)}/ngày",
            fontSize = 10.sp,
            color = AlertSafeGreen,
            fontWeight = FontWeight.Medium
          )
        }
      }
    }
  }
}
