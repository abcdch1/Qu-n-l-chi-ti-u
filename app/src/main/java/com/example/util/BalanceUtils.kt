package com.example.util

import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity

/**
 * Tính số dư (kết dư) của ví theo thời điểm. Không lưu gì: số dư cuối kỳ luôn được tính lại từ
 * số dư ban đầu của ví và toàn bộ giao dịch, nên sửa giao dịch tháng cũ thì các tháng sau tự đúng.
 *
 *   Số dư cuối kỳ = Số dư đầu kỳ + Thu − Chi, và số dư cuối tháng này chính là số dư đầu tháng sau.
 */
object BalanceUtils {

  /** Kết dư của một ví (hoặc tất cả ví) trong một kỳ. */
  data class PeriodBalance(
    val walletId: Long?,
    val walletName: String,
    val opening: Double,
    val income: Double,
    val expense: Double
  ) {
    val closing: Double get() = opening + income - expense
  }

  fun signedAmount(tx: TransactionEntity): Double =
    if (tx.type == TransactionType.INCOME) tx.amount else -tx.amount

  /**
   * Số dư ngay trước thời điểm [beforeMillis] (không tính giao dịch tại đúng thời điểm đó).
   * [walletId] = null: cộng tất cả ví; khi đó tiền chuyển giữa các ví tự bù trừ về 0.
   */
  fun balanceBefore(
    wallets: List<WalletEntity>,
    transactions: List<TransactionEntity>,
    beforeMillis: Long,
    walletId: Long? = null
  ): Double {
    val scope = if (walletId == null) wallets else wallets.filter { it.id == walletId }
    val ids = scope.map { it.id }.toSet()
    return scope.sumOf { it.initialBalance } +
      transactions
        .filter { it.walletId in ids && it.timestamp < beforeMillis }
        .sumOf { signedAmount(it) }
  }

  /**
   * Kết dư trong khoảng [startMillis]..[endMillis] của một ví, hoặc tất cả ví khi [walletId] = null.
   * Với một ví, tiền chuyển vào/ra được tính vào thu/chi của ví đó để số dư khớp.
   * Với tất cả ví, bỏ qua chuyển tiền (chỉ là tiền đi từ ví này sang ví kia).
   */
  fun periodBalance(
    wallets: List<WalletEntity>,
    transactions: List<TransactionEntity>,
    startMillis: Long,
    endMillis: Long,
    walletId: Long? = null
  ): PeriodBalance {
    val ids = (if (walletId == null) wallets else wallets.filter { it.id == walletId }).map { it.id }.toSet()
    val inRange = transactions.filter {
      it.walletId in ids && it.timestamp in startMillis..endMillis && (walletId != null || !it.isTransfer)
    }
    return PeriodBalance(
      walletId = walletId,
      walletName = if (walletId == null) "Tất cả ví"
        else wallets.firstOrNull { it.id == walletId }?.name ?: WalletEntity.DEFAULT_WALLET_NAME,
      opening = balanceBefore(wallets, transactions, startMillis, walletId),
      income = inRange.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
      expense = inRange.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    )
  }

  /** Kết dư từng ví trong kỳ, theo thứ tự ví. */
  fun periodBalancesByWallet(
    wallets: List<WalletEntity>,
    transactions: List<TransactionEntity>,
    startMillis: Long,
    endMillis: Long
  ): List<PeriodBalance> =
    wallets.map { periodBalance(wallets, transactions, startMillis, endMillis, it.id) }
}
