package com.example.util

import com.example.data.model.BudgetPeriod
import com.example.data.model.WalletEntity
import java.util.Calendar
import kotlin.math.ceil

/** Một chu kỳ ngân sách cụ thể của ví. */
data class PeriodInfo(
  val start: Long,
  val end: Long,
  /** Ví dụ: "Tháng 12/2026", "Tuần 14/12 – 20/12", "Đợt 20/12/2026 – 05/01/2027" */
  val label: String,
  /** Tổng số ngày của chu kỳ. */
  val totalDays: Int,
  /** Số ngày đã qua tính cả hôm nay (0 nếu chu kỳ chưa bắt đầu). */
  val elapsedDays: Int,
  /** Số ngày còn lại tính cả hôm nay (0 nếu chu kỳ đã kết thúc). */
  val remainingDays: Int
) {
  val isFinished: Boolean get() = remainingDays == 0
  val isNotStarted: Boolean get() = elapsedDays == 0
}

object BudgetPeriodUtils {
  private const val DAY_MS = 24L * 60 * 60 * 1000

  fun periodLabelOf(period: BudgetPeriod): String = when (period) {
    BudgetPeriod.MONTHLY -> "Theo tháng"
    BudgetPeriod.WEEKLY -> "Theo tuần"
    BudgetPeriod.CUSTOM -> "Theo đợt"
  }

  /** Chu kỳ ngân sách HIỆN TẠI của ví (chu kỳ chứa [now]; với CUSTOM là đúng đợt đã chọn). */
  fun currentPeriod(wallet: WalletEntity, now: Long = System.currentTimeMillis()): PeriodInfo {
    val (start, end, label) = when (wallet.period) {
      BudgetPeriod.MONTHLY -> {
        val (s, e) = DateUtils.getMonthRange(0)
        Triple(s, e, DateUtils.formatMonthYear(s))
      }
      BudgetPeriod.WEEKLY -> {
        val (s, e) = weekRange(now)
        Triple(s, e, "Tuần ${DateUtils.formatShortDate(s)} – ${DateUtils.formatShortDate(e)}")
      }
      BudgetPeriod.CUSTOM -> {
        val s = wallet.customStart
        val e = wallet.customEnd
        if (s == null || e == null || e < s) {
          // Chưa chọn đợt hợp lệ -> tạm dùng tháng hiện tại
          val (ms, me) = DateUtils.getMonthRange(0)
          Triple(ms, me, DateUtils.formatMonthYear(ms) + " (chưa chọn đợt)")
        } else {
          Triple(s, e, "Đợt ${DateUtils.formatDate(s)} – ${DateUtils.formatDate(e)}")
        }
      }
    }
    val totalDays = daysBetween(start, end)
    val elapsed = when {
      now < start -> 0
      now > end -> totalDays
      else -> daysBetween(start, now)
    }
    return PeriodInfo(
      start = start,
      end = end,
      label = label,
      totalDays = totalDays,
      elapsedDays = elapsed,
      remainingDays = (totalDays - elapsed + if (now in start..end) 1 else 0).coerceIn(0, totalDays)
    )
  }

  /** Thứ Hai 00:00 -> Chủ nhật 23:59:59.999 của tuần chứa [now]. */
  fun weekRange(now: Long): Pair<Long, Long> {
    val cal = Calendar.getInstance().apply {
      timeInMillis = now
      firstDayOfWeek = Calendar.MONDAY
      set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val dow = cal.get(Calendar.DAY_OF_WEEK) // CN=1, T2=2 ... T7=7
    val back = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
    cal.add(Calendar.DAY_OF_MONTH, -back)
    val start = cal.timeInMillis
    cal.add(Calendar.DAY_OF_MONTH, 6)
    cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59); cal.set(Calendar.SECOND, 59); cal.set(Calendar.MILLISECOND, 999)
    return Pair(start, cal.timeInMillis)
  }

  /** Số ngày lịch từ ngày của [from] đến ngày của [to], tính cả hai đầu. */
  private fun daysBetween(from: Long, to: Long): Int {
    fun dayStart(t: Long) = Calendar.getInstance().apply {
      timeInMillis = t
      set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    // Lấy giữa trưa để không lệch do giờ mùa hè
    return (ceil((dayStart(to) - dayStart(from)).toDouble() / DAY_MS).toInt() + 1).coerceAtLeast(1)
  }
}
