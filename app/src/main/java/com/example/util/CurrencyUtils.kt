package com.example.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Định dạng tiền Việt Nam Đồng (VNĐ). VNĐ không có phần lẻ nên luôn làm tròn đến đơn vị đồng.
 * NumberFormat không an toàn đa luồng, vì vậy tạo mới cho mỗi lần gọi (UI và luồng đồng bộ dùng chung).
 */
object CurrencyUtils {
  private val VI_LOCALE: Locale = Locale("vi", "VN")
  const val SYMBOL = "₫"

  private fun groupFormat(): NumberFormat = NumberFormat.getNumberInstance(VI_LOCALE).apply {
    maximumFractionDigits = 0
    minimumFractionDigits = 0
    isGroupingUsed = true
  }

  /** Ví dụ: 1250000.0 -> "1.250.000 ₫" */
  fun formatCurrency(amount: Double): String {
    val rounded = amount.roundToLong()
    val sign = if (rounded < 0) "-" else ""
    return "$sign${groupFormat().format(abs(rounded))} $SYMBOL"
  }

  /** Dạng rút gọn cho thẻ/biểu đồ: "1,5 tỷ", "12,3 tr", "850.000 ₫". */
  fun formatCompact(amount: Double): String {
    val a = abs(amount)
    val sign = if (amount < 0) "-" else ""
    return when {
      a >= 1_000_000_000 -> sign + String.format(VI_LOCALE, "%.1f tỷ", a / 1_000_000_000)
      a >= 10_000_000 -> sign + String.format(VI_LOCALE, "%.1f tr", a / 1_000_000)
      else -> formatCurrency(amount)
    }
  }

  /** Định dạng số không kèm ký hiệu, dùng trong ô nhập liệu: 1500000 -> "1.500.000" */
  fun formatPlain(amount: Double): String = groupFormat().format(abs(amount.roundToLong()))

  /**
   * Đọc số tiền người dùng nhập. Chấp nhận "50000", "50.000", "50,000", "50 000".
   * Trả về null nếu không có chữ số nào.
   */
  fun parseAmount(text: String): Double? {
    val digits = text.filter { it.isDigit() }
    if (digits.isEmpty()) return null
    return digits.take(15).toDoubleOrNull()
  }

  fun formatPercentage(percent: Double): String {
    return String.format(VI_LOCALE, "%.0f%%", percent)
  }
}
