package com.example

import com.example.data.model.BudgetPeriod
import com.example.data.model.WalletEntity
import com.example.util.BudgetPeriodUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BudgetPeriodUtilsTest {

  private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0, s: Int = 0, ms: Int = 0): Long =
    Calendar.getInstance().apply {
      clear()
      set(y, m - 1, d, h, min, s)
      set(Calendar.MILLISECOND, ms)
    }.timeInMillis

  @Test
  fun weekRangeIsMondayToSunday() {
    // 19/12/2026 là thứ Bảy
    val (start, end) = BudgetPeriodUtils.weekRange(at(2026, 12, 19))
    assertEquals(at(2026, 12, 14, 0), start)
    assertEquals(at(2026, 12, 20, 23, 59, 59, 999), end)
  }

  @Test
  fun weekRangeOnSundayStaysInSameWeek() {
    val (start, _) = BudgetPeriodUtils.weekRange(at(2026, 12, 20))
    assertEquals(at(2026, 12, 14, 0), start)
  }

  @Test
  fun customPeriodCountsDaysInclusive() {
    val wallet = WalletEntity(
      name = "Du lịch",
      budgetPeriod = BudgetPeriod.CUSTOM.name,
      customStart = at(2026, 12, 18, 0),
      customEnd = at(2026, 12, 24, 23, 59, 59, 999)
    )
    // Đang ở ngày thứ 2 của đợt 7 ngày -> đã qua 2 ngày, còn 6 ngày (tính cả hôm nay)
    val during = BudgetPeriodUtils.currentPeriod(wallet, at(2026, 12, 19))
    assertEquals(7, during.totalDays)
    assertEquals(2, during.elapsedDays)
    assertEquals(6, during.remainingDays)

    val before = BudgetPeriodUtils.currentPeriod(wallet, at(2026, 12, 10))
    assertTrue(before.isNotStarted)
    assertEquals(7, before.remainingDays)

    val after = BudgetPeriodUtils.currentPeriod(wallet, at(2026, 12, 30))
    assertTrue(after.isFinished)
    assertEquals(7, after.elapsedDays)
  }
}
