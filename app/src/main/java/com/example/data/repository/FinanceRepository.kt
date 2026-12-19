package com.example.data.repository

import com.example.data.SampleData
import com.example.data.dao.BudgetDao
import com.example.data.dao.TransactionDao
import com.example.data.dao.WalletDao
import com.example.data.model.BudgetEntity
import com.example.data.model.Transaction
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.model.toTransactionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class FinanceRepository(
  private val transactionDao: TransactionDao,
  private val budgetDao: BudgetDao,
  private val walletDao: WalletDao
) {
  // Raw Transaction entity flow
  val rawTransactions: Flow<List<Transaction>> = transactionDao.getAllTransactions()

  // Domain model flow for UI
  val allTransactions: Flow<List<TransactionEntity>> = transactionDao.getAllTransactions().map { list ->
    list.map { it.toTransactionEntity() }
  }

  val allBudgets: Flow<List<BudgetEntity>> = budgetDao.getAllBudgets()

  val allWallets: Flow<List<WalletEntity>> = walletDao.getAllWallets()

  // ---------------------------------------------------------------------------
  // Giao dịch
  // ---------------------------------------------------------------------------

  suspend fun insertRawTransaction(transaction: Transaction): Long =
    transactionDao.insertTransaction(transaction)

  suspend fun updateRawTransaction(transaction: Transaction) =
    transactionDao.updateTransaction(transaction)

  suspend fun deleteRawTransaction(transaction: Transaction) =
    transactionDao.deleteTransaction(transaction)

  suspend fun insertTransaction(transaction: TransactionEntity): Long =
    transactionDao.insertTransaction(transaction.toTransaction())

  suspend fun insertTransactions(transactions: List<TransactionEntity>) =
    transactionDao.insertTransactions(transactions.map { it.toTransaction() })

  suspend fun getAllTransactionsSnapshot(): List<TransactionEntity> =
    transactionDao.getAllTransactions().first().map { it.toTransactionEntity() }

  suspend fun updateTransaction(transaction: TransactionEntity) =
    transactionDao.updateTransaction(transaction.toTransaction())

  /** Xoá giao dịch. Nếu là một vế chuyển tiền thì xoá cả hai vế, để số dư hai ví luôn khớp. */
  suspend fun deleteTransaction(transaction: TransactionEntity) {
    val transferId = transaction.transferId
    if (transferId != null) {
      transactionDao.deleteByTransferId(transferId)
    } else {
      transactionDao.deleteTransaction(transaction.toTransaction())
    }
  }

  suspend fun deleteTransactionById(id: Long) =
    transactionDao.deleteTransactionById(id)

  /**
   * Chuyển tiền từ ví [fromWallet] sang ví [toWallet]: tạo 2 giao dịch dùng chung transferId
   * (chi ở ví nguồn, thu ở ví đích). Trả về 2 giao dịch đã lưu (có id) để đồng bộ lên Sheet.
   */
  suspend fun transfer(
    fromWallet: WalletEntity,
    toWallet: WalletEntity,
    amount: Double,
    note: String,
    timestamp: Long
  ): List<TransactionEntity> {
    val transferId = System.currentTimeMillis()
    val out = TransactionEntity(
      title = "Chuyển sang ${toWallet.name}",
      amount = amount,
      type = TransactionType.EXPENSE,
      category = TransactionEntity.CATEGORY_TRANSFER_OUT,
      paymentMethod = "Bank Transfer",
      timestamp = timestamp,
      note = note,
      walletId = fromWallet.id,
      transferId = transferId
    )
    val inbound = out.copy(
      title = "Nhận từ ${fromWallet.name}",
      type = TransactionType.INCOME,
      category = TransactionEntity.CATEGORY_TRANSFER_IN,
      walletId = toWallet.id
    )
    val outId = transactionDao.insertTransaction(out.toTransaction())
    val inId = transactionDao.insertTransaction(inbound.toTransaction())
    return listOf(out.copy(id = outId), inbound.copy(id = inId))
  }

  // ---------------------------------------------------------------------------
  // Ví
  // ---------------------------------------------------------------------------

  suspend fun getWalletsSnapshot(): List<WalletEntity> = walletDao.getAllWalletsSnapshot()

  suspend fun getWallet(id: Long): WalletEntity? = walletDao.getWalletById(id)

  /** Luôn đảm bảo có "Ví chính" (id = 1): cài mới thì Room tạo bảng trống, không chạy migration. */
  suspend fun ensureDefaultWallet() {
    if (walletDao.count() == 0) {
      walletDao.insertWallet(
        WalletEntity(id = WalletEntity.DEFAULT_WALLET_ID, name = WalletEntity.DEFAULT_WALLET_NAME)
      )
    }
  }

  suspend fun insertWallet(wallet: WalletEntity): Long = walletDao.insertWallet(wallet)

  suspend fun updateWallet(wallet: WalletEntity) = walletDao.updateWallet(wallet)

  /**
   * Xoá ví cùng toàn bộ giao dịch và ngân sách của ví. Các lệnh chuyển tiền liên quan bị xoá cả hai vế
   * (kể cả vế nằm ở ví khác) để số dư các ví còn lại không bị lệch.
   */
  suspend fun deleteWalletCascade(walletId: Long) {
    transactionDao.getTransferIdsOfWallet(walletId).forEach { transactionDao.deleteByTransferId(it) }
    transactionDao.deleteByWallet(walletId)
    budgetDao.deleteByWallet(walletId)
    walletDao.deleteWalletById(walletId)
  }

  /** Tìm ví theo tên (không phân biệt hoa thường), không có thì tạo mới. Dùng khi tải dữ liệu từ Sheet. */
  suspend fun findOrCreateWalletByName(name: String): WalletEntity {
    val existing = walletDao.getAllWalletsSnapshot()
    existing.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }?.let { return it }
    val newWallet = WalletEntity(
      name = name.trim(),
      colorIndex = existing.size,
      sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: 0) + 1
    )
    val id = walletDao.insertWallet(newWallet)
    return newWallet.copy(id = id)
  }

  // ---------------------------------------------------------------------------
  // Ngân sách
  // ---------------------------------------------------------------------------

  suspend fun getBudgetsSnapshot(): List<BudgetEntity> = budgetDao.getAllBudgets().first()

  suspend fun insertBudget(budget: BudgetEntity): Long =
    budgetDao.insertBudget(budget)

  suspend fun updateBudget(budget: BudgetEntity) =
    budgetDao.updateBudget(budget)

  suspend fun deleteBudget(budget: BudgetEntity) =
    budgetDao.deleteBudget(budget)

  suspend fun deleteBudgetById(id: Long) =
    budgetDao.deleteBudgetById(id)

  // ---------------------------------------------------------------------------
  // Dữ liệu mẫu
  // ---------------------------------------------------------------------------

  /** Chỉ gọi ở lần chạy ĐẦU TIÊN (ViewModel kiểm tra cờ), để dữ liệu mẫu không tự quay lại sau khi người dùng xoá. */
  suspend fun seedInitialDataIfEmpty() {
    val existingTransactions = transactionDao.getAllTransactions().first()
    if (existingTransactions.isEmpty()) {
      insertSampleData()
    }
  }

  suspend fun resetToDemoData() {
    clearAllData()
    insertSampleData()
  }

  private suspend fun insertSampleData() {
    walletDao.clearAll()
    SampleData.getInitialWallets().forEach { walletDao.insertWallet(it) }
    budgetDao.clearAll()
    budgetDao.insertBudgets(SampleData.getInitialBudgets())
    transactionDao.insertTransactions(SampleData.getInitialTransactions().map { it.toTransaction() })
  }

  /** Xoá toàn bộ dữ liệu, chỉ giữ lại "Ví chính" trống. */
  suspend fun clearAllData() {
    transactionDao.clearAll()
    budgetDao.clearAll()
    walletDao.clearAll()
    ensureDefaultWallet()
  }
}
