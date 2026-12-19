package com.example

import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.util.BalanceUtils
import com.example.util.MonthEndScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BalanceUtilsTest {

  private val cash = WalletEntity(id = 1, name = "Tiền mặt", initialBalance = 1_000_000.0)
  private val bank = WalletEntity(id = 2, name = "Ngân hàng", initialBalance = 10_000_000.0)
  private val wallets = listOf(cash, bank)

  private fun tx(wallet: Long, amount: Double, type: TransactionType, ts: Long, transferId: Long? = null) =
    TransactionEntity(title = "x", amount = amount, type = type, category = "Other", paymentMethod = "Cash",
      timestamp = ts, walletId = wallet, transferId = transferId)

  // Tháng trước: [0, 999]; tháng này: [1000, 1999]
  private val data = listOf(
    tx(1, 200_000.0, TransactionType.EXPENSE, 500),          // chi tháng trước
    tx(2, 15_000_000.0, TransactionType.INCOME, 1_100),      // lương tháng này
    tx(2, 3_000_000.0, TransactionType.EXPENSE, 1_200, 7),   // chuyển ngân hàng -> tiền mặt
    tx(1, 3_000_000.0, TransactionType.INCOME, 1_200, 7),
    tx(1, 500_000.0, TransactionType.EXPENSE, 1_300)
  )

  @Test
  fun closingOfLastMonthIsOpeningOfThisMonth() {
    val last = BalanceUtils.periodBalance(wallets, data, 0, 999, 1)
    val now = BalanceUtils.periodBalance(wallets, data, 1000, 1999, 1)
    assertEquals(800_000.0, last.closing, 0.0)
    assertEquals(last.closing, now.opening, 0.0)
    // Ví tiền mặt: nhận chuyển 3tr tính là thu của ví
    assertEquals(3_000_000.0, now.income, 0.0)
    assertEquals(3_300_000.0, now.closing, 0.0)
  }

  @Test
  fun allWalletsIgnoreTransfers() {
    val all = BalanceUtils.periodBalance(wallets, data, 1000, 1999, null)
    assertEquals(10_800_000.0, all.opening, 0.0)
    assertEquals(15_000_000.0, all.income, 0.0)
    assertEquals(500_000.0, all.expense, 0.0)
    // Bằng tổng kết dư từng ví
    val sum = BalanceUtils.periodBalancesByWallet(wallets, data, 1000, 1999).sumOf { it.closing }
    assertEquals(sum, all.closing, 0.0)
  }

  private fun at(year: Int, month: Int, day: Int, hour: Int): Long =
    Calendar.getInstance().apply { clear(); set(year, month - 1, day, hour, 0) }.timeInMillis

  @Test
  fun monthEndTriggerIsLastDayAt20h() {
    assertEquals(at(2026, 12, 31, 20), MonthEndScheduler.nextTrigger(at(2026, 12, 19, 9)))
    // Đã qua 20:00 ngày cuối tháng -> cuối tháng sau
    assertEquals(at(2027, 1, 31, 20), MonthEndScheduler.nextTrigger(at(2026, 12, 31, 21)))
    // Tháng 2 năm không nhuận
    assertEquals(at(2027, 2, 28, 20), MonthEndScheduler.nextTrigger(at(2027, 2, 1, 0)))
    assertTrue(MonthEndScheduler.isLastDayOfMonth(at(2026, 12, 31, 20)))
    assertFalse(MonthEndScheduler.isLastDayOfMonth(at(2026, 12, 30, 20)))
  }
}
