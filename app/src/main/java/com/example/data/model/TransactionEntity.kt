package com.example.data.model

import kotlin.math.abs

enum class TransactionType {
  EXPENSE,
  INCOME
}

/**
 * Mô hình giao dịch dùng cho UI và đồng bộ. [amount] luôn là số dương; loại nằm ở [type].
 */
data class TransactionEntity(
  val id: Long = 0,
  val title: String,
  val amount: Double,
  val type: TransactionType,
  val category: String,
  val paymentMethod: String,
  val timestamp: Long = System.currentTimeMillis(),
  val note: String = ""
) {
  fun toTransaction(): Transaction {
    val isExpense = type == TransactionType.EXPENSE
    return Transaction(
      id = id,
      amount = if (isExpense) -abs(amount) else abs(amount),
      category = category,
      date = timestamp,
      description = if (note.isNotBlank()) "$title - $note" else title,
      title = title,
      paymentMethod = paymentMethod,
      note = note,
      isExpense = isExpense
    )
  }
}

fun Transaction.toTransactionEntity(): TransactionEntity {
  // Bản ghi cũ (trước DB v3) chưa có title: tách lại từ description như trước đây.
  val resolvedTitle: String
  val resolvedNote: String
  if (title.isNotBlank()) {
    resolvedTitle = title
    resolvedNote = note
  } else if (description.contains(" - ")) {
    resolvedTitle = description.substringBefore(" - ").trim()
    resolvedNote = description.substringAfter(" - ").trim()
  } else {
    resolvedTitle = description.ifBlank { category }
    resolvedNote = note
  }

  return TransactionEntity(
    id = id,
    title = resolvedTitle,
    amount = abs(amount),
    type = if (isExpense) TransactionType.EXPENSE else TransactionType.INCOME,
    category = category,
    paymentMethod = paymentMethod,
    timestamp = date,
    note = resolvedNote
  )
}
