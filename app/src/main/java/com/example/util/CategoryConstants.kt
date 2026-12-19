package com.example.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.model.TransactionEntity
import com.example.ui.theme.CatEducation
import com.example.ui.theme.CatEntertainment
import com.example.ui.theme.CatFood
import com.example.ui.theme.CatHealthcare
import com.example.ui.theme.CatHousing
import com.example.ui.theme.CatIncome
import com.example.ui.theme.CatInvestment
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatPersonal
import com.example.ui.theme.CatShopping
import com.example.ui.theme.CatTransport
import com.example.ui.theme.CatUtilities

data class CategoryInfo(
  val name: String,
  val icon: ImageVector,
  val color: Color,
  val isIncome: Boolean = false
)

object CategoryConstants {
  val EXPENSE_CATEGORIES = listOf(
    CategoryInfo("Food & Dining", Icons.Default.Restaurant, CatFood),
    CategoryInfo("Housing & Rent", Icons.Default.Home, CatHousing),
    CategoryInfo("Shopping", Icons.Default.ShoppingBag, CatShopping),
    CategoryInfo("Transportation", Icons.Default.DirectionsCar, CatTransport),
    CategoryInfo("Utilities", Icons.Default.Bolt, CatUtilities),
    CategoryInfo("Entertainment", Icons.Default.Movie, CatEntertainment),
    CategoryInfo("Healthcare", Icons.Default.LocalHospital, CatHealthcare),
    CategoryInfo("Personal Care", Icons.Default.Person, CatPersonal),
    CategoryInfo("Education", Icons.Default.School, CatEducation),
    CategoryInfo("Other", Icons.Default.MoreHoriz, CatOther)
  )

  val INCOME_CATEGORIES = listOf(
    CategoryInfo("Salary & Wages", Icons.Default.Work, CatIncome, true),
    CategoryInfo("Freelance", Icons.Default.AttachMoney, CatIncome, true),
    CategoryInfo("Investments", Icons.Default.TrendingUp, CatInvestment, true),
    CategoryInfo("Other Income", Icons.Default.AccountBalance, CatOther, true)
  )

  val ALL_CATEGORIES = EXPENSE_CATEGORIES + INCOME_CATEGORIES

  /** Ngân sách tổng cho cả tháng (khoá lưu trong DB, không dịch). */
  const val OVERALL = "Overall"

  /**
   * Khoá danh mục/phương thức được lưu bằng tiếng Anh trong DB và Google Sheet để dữ liệu cũ
   * vẫn tương thích. Chỉ khi HIỂN THỊ mới dịch sang tiếng Việt qua [displayName].
   */
  val PAYMENT_METHODS = listOf(
    "Cash",
    "Bank Transfer",
    "Mobile Pay",
    "Debit Card",
    "Credit Card"
  )

  private val VI_NAMES = mapOf(
    OVERALL to "Tổng chi tiêu",
    "Food & Dining" to "Ăn uống",
    "Housing & Rent" to "Nhà ở & Thuê nhà",
    "Shopping" to "Mua sắm",
    "Transportation" to "Đi lại",
    "Utilities" to "Điện, nước, Internet",
    "Entertainment" to "Giải trí",
    "Healthcare" to "Sức khoẻ",
    "Personal Care" to "Chăm sóc cá nhân",
    "Education" to "Giáo dục",
    "Other" to "Khác",
    "Salary & Wages" to "Lương",
    "Freelance" to "Làm thêm",
    "Investments" to "Đầu tư",
    "Other Income" to "Thu nhập khác",
    "General" to "Chung",
    TransactionEntity.CATEGORY_TRANSFER_OUT to "Chuyển tiền đi",
    TransactionEntity.CATEGORY_TRANSFER_IN to "Nhận chuyển tiền",
    // Phương thức thanh toán
    "Credit Card" to "Thẻ tín dụng",
    "Debit Card" to "Thẻ ghi nợ",
    "Cash" to "Tiền mặt",
    "Bank Transfer" to "Chuyển khoản",
    "Mobile Pay" to "Ví điện tử",
    "Online" to "Trực tuyến",
    "Card" to "Thẻ"
  )

  /** Tên tiếng Việt để hiển thị cho một khoá danh mục hoặc phương thức thanh toán. */
  fun displayName(key: String): String =
    VI_NAMES.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value ?: key

  fun isOverall(category: String): Boolean = category.equals(OVERALL, ignoreCase = true)

  /** Danh mục nội bộ của chuyển tiền giữa ví: không hiện trong bộ chọn danh mục. */
  val TRANSFER_CATEGORIES = listOf(
    CategoryInfo(TransactionEntity.CATEGORY_TRANSFER_OUT, Icons.Default.SwapHoriz, CatOther),
    CategoryInfo(TransactionEntity.CATEGORY_TRANSFER_IN, Icons.Default.SwapHoriz, CatOther, true)
  )

  fun getCategoryInfo(name: String): CategoryInfo {
    return (ALL_CATEGORIES + TRANSFER_CATEGORIES).find { it.name.equals(name, ignoreCase = true) }
      ?: CategoryInfo(name, Icons.Default.MoreHoriz, CatOther)
  }
}
