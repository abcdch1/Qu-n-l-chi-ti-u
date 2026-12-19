package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.WalletSummary
import com.example.util.CurrencyUtils

/** Bảng màu cho ví (WalletEntity.colorIndex). */
val WalletColors: List<Color> = listOf(
  Color(0xFF1E88E5), // xanh dương
  Color(0xFF43A047), // xanh lá
  Color(0xFFFB8C00), // cam
  Color(0xFF8E24AA), // tím
  Color(0xFFE53935), // đỏ
  Color(0xFF00897B), // xanh ngọc
  Color(0xFF6D4C41), // nâu
  Color(0xFF546E7A)  // xám xanh
)

fun walletColor(index: Int): Color = WalletColors[Math.floorMod(index, WalletColors.size)]

/**
 * Nút chọn ví dạng "viên thuốc": bấm để mở danh sách "Tất cả ví" + từng ví (kèm số dư).
 * [selectedWalletId] = null nghĩa là "Tất cả ví".
 */
@Composable
fun WalletSelector(
  wallets: List<WalletSummary>,
  selectedWalletId: Long?,
  onSelect: (Long?) -> Unit,
  modifier: Modifier = Modifier
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = wallets.firstOrNull { it.wallet.id == selectedWalletId }
  val label = selected?.wallet?.name ?: "Tất cả ví"
  val dotColor = selected?.let { walletColor(it.wallet.colorIndex) } ?: MaterialTheme.colorScheme.primary

  Box(modifier = modifier) {
    Row(
      modifier = Modifier
        .clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable { expanded = true }
        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        .testTag("wallet_selector"),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.AccountBalanceWallet,
        contentDescription = null,
        tint = dotColor,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(end = 2.dp)
      )
      Icon(Icons.Default.ArrowDropDown, contentDescription = "Chọn ví", modifier = Modifier.size(20.dp))
    }

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = {
          Column {
            Text("Tất cả ví", fontWeight = FontWeight.SemiBold)
            Text(
              CurrencyUtils.formatCurrency(wallets.sumOf { it.balance }),
              fontSize = 12.sp,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        },
        leadingIcon = {
          Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        trailingIcon = { if (selectedWalletId == null) Icon(Icons.Default.Check, contentDescription = null) },
        onClick = {
          expanded = false
          onSelect(null)
        }
      )
      HorizontalDivider()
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
            if (selectedWalletId == summary.wallet.id) Icon(Icons.Default.Check, contentDescription = null)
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
