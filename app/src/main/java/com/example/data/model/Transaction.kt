package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Bảng `transactions` trong Room.
 *
 * @property amount Số tiền có dấu: âm = khoản chi, dương = khoản thu.
 * @property category Khoá danh mục (tiếng Anh, xem CategoryConstants).
 * @property date Thời điểm giao dịch (epoch millis).
 * @property description Trường cũ (phiên bản DB 2) ghép "tiêu đề - ghi chú"; chỉ còn giữ để tương thích.
 * @property title Tiêu đề giao dịch (thêm ở DB phiên bản 3).
 * @property paymentMethod Phương thức thanh toán (thêm ở DB phiên bản 3).
 * @property note Ghi chú (thêm ở DB phiên bản 3).
 * Các cột mới không khai báo @ColumnInfo(defaultValue): giá trị DEFAULT do MIGRATION_2_3 đặt,
 * Room chỉ so khớp default khi entity có khai báo nên không bị lệch schema.
 * @property isExpense Loại giao dịch lưu riêng, không suy ra từ dấu của số tiền (thêm ở DB phiên bản 3).
 */
@Entity(tableName = "transactions")
data class Transaction(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0,
  val amount: Double,
  val category: String,
  val date: Long = System.currentTimeMillis(),
  val description: String = "",
  val title: String = "",
  val paymentMethod: String = "General",
  val note: String = "",
  val isExpense: Boolean = amount < 0,
  /** Ví chứa giao dịch (thêm ở DB v4). */
  val walletId: Long = WalletEntity.DEFAULT_WALLET_ID,
  /** Khác null nếu đây là một vế của lệnh chuyển tiền giữa hai ví; hai vế dùng chung giá trị (DB v4). */
  val transferId: Long? = null
)
