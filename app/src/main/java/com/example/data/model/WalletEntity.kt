package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Chu kỳ tính ngân sách của một ví. */
enum class BudgetPeriod {
  /** Theo tháng dương lịch (1 -> cuối tháng). */
  MONTHLY,

  /** Theo tuần, thứ Hai -> Chủ nhật. */
  WEEKLY,

  /** Một đợt cố định do người dùng chọn (vd chuyến du lịch 20/12 -> 05/01). */
  CUSTOM
}

/**
 * Ví = một nguồn tiền (Tiền mặt, Tài khoản ngân hàng, Ví MoMo...).
 * Số dư = [initialBalance] + tổng thu - tổng chi của ví (kể cả chuyển tiền).
 */
@Entity(tableName = "wallets")
data class WalletEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0,
  val name: String,
  /** Chỉ số màu trong WalletColors (UI). */
  val colorIndex: Int = 0,
  val initialBalance: Double = 0.0,
  /** Tên enum [BudgetPeriod], lưu dạng chuỗi. */
  val budgetPeriod: String = BudgetPeriod.MONTHLY.name,
  /** Chỉ dùng khi [budgetPeriod] = CUSTOM: đầu ngày bắt đầu (epoch ms, giờ máy). */
  val customStart: Long? = null,
  /** Chỉ dùng khi [budgetPeriod] = CUSTOM: cuối ngày kết thúc (epoch ms, giờ máy). */
  val customEnd: Long? = null,
  val sortOrder: Int = 0
) {
  val period: BudgetPeriod
    get() = runCatching { BudgetPeriod.valueOf(budgetPeriod) }.getOrDefault(BudgetPeriod.MONTHLY)

  companion object {
    /** Ví mặc định, luôn tồn tại; dữ liệu cũ (trước khi có nhiều ví) thuộc ví này. */
    const val DEFAULT_WALLET_ID = 1L
    const val DEFAULT_WALLET_NAME = "Ví chính"
  }
}
