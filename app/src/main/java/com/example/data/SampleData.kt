package com.example.data

import com.example.data.model.BudgetEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.util.CategoryConstants
import java.util.Calendar

/**
 * Dữ liệu mẫu (VNĐ) cho lần chạy đầu. Kịch bản: "Ăn uống" ~88% (cảnh báo), "Mua sắm" ~108% (vượt).
 * Khoá danh mục/phương thức giữ tiếng Anh (xem CategoryConstants), chỉ hiển thị mới dịch.
 */
object SampleData {
  fun getInitialBudgets(): List<BudgetEntity> = listOf(
    BudgetEntity(category = CategoryConstants.OVERALL, monthlyLimit = 15_000_000.0, alertThresholdPercent = 80),
    BudgetEntity(category = "Food & Dining", monthlyLimit = 4_000_000.0, alertThresholdPercent = 80),
    BudgetEntity(category = "Shopping", monthlyLimit = 2_000_000.0, alertThresholdPercent = 85),
    BudgetEntity(category = "Transportation", monthlyLimit = 1_200_000.0, alertThresholdPercent = 75),
    BudgetEntity(category = "Entertainment", monthlyLimit = 800_000.0, alertThresholdPercent = 80),
    BudgetEntity(category = "Utilities", monthlyLimit = 1_500_000.0, alertThresholdPercent = 90),
    BudgetEntity(category = "Housing & Rent", monthlyLimit = 5_000_000.0, alertThresholdPercent = 100)
  )

  fun getInitialTransactions(): List<TransactionEntity> {
    val today = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

    // Lùi tối đa về ngày 1 của tháng hiện tại để mọi giao dịch mẫu đều nằm trong tháng này.
    fun daysAgo(days: Int, hour: Int = 12, minute: Int = 0): Long {
      val c = Calendar.getInstance()
      c.add(Calendar.DAY_OF_MONTH, -minOf(days, today - 1))
      c.set(Calendar.HOUR_OF_DAY, hour)
      c.set(Calendar.MINUTE, minute)
      c.set(Calendar.SECOND, 0)
      c.set(Calendar.MILLISECOND, 0)
      return c.timeInMillis
    }

    fun tx(
      title: String, amount: Double, type: TransactionType, category: String,
      method: String, time: Long, note: String = ""
    ) = TransactionEntity(
      title = title, amount = amount, type = type, category = category,
      paymentMethod = method, timestamp = time, note = note
    )

    val IN = TransactionType.INCOME
    val OUT = TransactionType.EXPENSE

    return listOf(
      // Thu nhập
      tx("Lương tháng", 20_000_000.0, IN, "Salary & Wages", "Bank Transfer", daysAgo(12, 9, 30), "Công ty chuyển khoản"),
      tx("Thiết kế logo", 3_000_000.0, IN, "Freelance", "Bank Transfer", daysAgo(5, 15, 0), "Dự án làm thêm"),

      // Nhà ở
      tx("Tiền thuê nhà", 5_000_000.0, OUT, "Housing & Rent", "Bank Transfer", daysAgo(12, 10, 0), "Tiền nhà tháng này"),

      // Ăn uống: 3.520.000 / 4.000.000 = 88% -> cảnh báo
      tx("Đi chợ cuối tuần", 950_000.0, OUT, "Food & Dining", "Cash", daysAgo(10, 17, 30), "Rau, thịt, đồ khô"),
      tx("Ăn tối cùng đồng nghiệp", 850_000.0, OUT, "Food & Dining", "Mobile Pay", daysAgo(7, 20, 15)),
      tx("Siêu thị", 1_200_000.0, OUT, "Food & Dining", "Debit Card", daysAgo(3, 14, 20), "Đồ dùng gia đình"),
      tx("Cà phê sáng", 120_000.0, OUT, "Food & Dining", "Cash", daysAgo(1, 8, 45)),
      tx("Đặt đồ ăn", 400_000.0, OUT, "Food & Dining", "Mobile Pay", daysAgo(0, 19, 10), "Giao tận nhà"),

      // Mua sắm: 2.160.000 / 2.000.000 = 108% -> vượt
      tx("Áo khoác & giày", 1_450_000.0, OUT, "Shopping", "Credit Card", daysAgo(8, 16, 0)),
      tx("Phụ kiện điện thoại", 710_000.0, OUT, "Shopping", "Mobile Pay", daysAgo(2, 13, 30), "Sạc nhanh & ốp lưng"),

      // Đi lại
      tx("Đổ xăng", 150_000.0, OUT, "Transportation", "Cash", daysAgo(11, 8, 15)),
      tx("Grab đi làm", 85_000.0, OUT, "Transportation", "Mobile Pay", daysAgo(4, 18, 0)),

      // Điện nước, Internet
      tx("Tiền điện", 650_000.0, OUT, "Utilities", "Bank Transfer", daysAgo(9, 11, 0)),
      tx("Internet cáp quang", 220_000.0, OUT, "Utilities", "Bank Transfer", daysAgo(6, 12, 0)),

      // Giải trí
      tx("Vé xem phim", 180_000.0, OUT, "Entertainment", "Mobile Pay", daysAgo(4, 21, 0), "Phim cuối tuần"),
      tx("Gói nghe nhạc", 59_000.0, OUT, "Entertainment", "Credit Card", daysAgo(9, 6, 0))
    )
  }
}
