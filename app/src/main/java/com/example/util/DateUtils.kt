package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Tiện ích ngày tháng theo định dạng Việt Nam.
 * SimpleDateFormat không an toàn đa luồng nên mỗi lần gọi tạo một formatter mới.
 */
object DateUtils {
  private val VI_LOCALE: Locale = Locale("vi", "VN")

  private fun fmt(pattern: String) = SimpleDateFormat(pattern, VI_LOCALE)

  /** 19/12/2026 */
  fun formatDate(timestamp: Long): String = fmt("dd/MM/yyyy").format(Date(timestamp))

  /** 19/12/2026 • 14:30 */
  fun formatDateTime(timestamp: Long): String = fmt("dd/MM/yyyy • HH:mm").format(Date(timestamp))

  /** Tháng 12/2026 */
  fun formatMonthYear(timestamp: Long): String = "Tháng " + fmt("M/yyyy").format(Date(timestamp))

  /** 19/12 */
  fun formatShortDate(timestamp: Long): String = fmt("dd/MM").format(Date(timestamp))

  fun formatFullDate(timestamp: Long): String = formatDateTime(timestamp)

  fun isCurrentMonth(timestamp: Long): Boolean {
    val now = Calendar.getInstance()
    val check = Calendar.getInstance().apply { timeInMillis = timestamp }
    return now.get(Calendar.YEAR) == check.get(Calendar.YEAR) &&
      now.get(Calendar.MONTH) == check.get(Calendar.MONTH)
  }

  /** Khoảng [đầu tháng, cuối tháng] của tháng lệch [monthOffset] so với tháng hiện tại. */
  fun getMonthRange(monthOffset: Int = 0): Pair<Long, Long> {
    val cal = Calendar.getInstance()
    // Đặt về ngày 1 trước khi cộng tháng để tránh lỗi 31/01 + 1 tháng.
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.add(Calendar.MONTH, monthOffset)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val start = cal.timeInMillis

    cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
    cal.set(Calendar.HOUR_OF_DAY, 23)
    cal.set(Calendar.MINUTE, 59)
    cal.set(Calendar.SECOND, 59)
    cal.set(Calendar.MILLISECOND, 999)
    val end = cal.timeInMillis
    return Pair(start, end)
  }

  fun getCurrentMonthRange(): Pair<Long, Long> = getMonthRange(0)

  /** Số ngày còn lại trong tháng, TÍNH CẢ hôm nay (ngày cuối tháng -> 1). */
  fun getDaysRemainingInCurrentMonth(): Int {
    val cal = Calendar.getInstance()
    val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val currentDay = cal.get(Calendar.DAY_OF_MONTH)
    return (totalDays - currentDay + 1).coerceAtLeast(1)
  }

  fun getTotalDaysInCurrentMonth(): Int {
    return Calendar.getInstance().getActualMaximum(Calendar.DAY_OF_MONTH)
  }

  fun getCurrentDayOfMonth(): Int {
    return Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
  }
}
