package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.AlertSeverity
import com.example.data.model.BudgetAlert
import com.example.data.model.BudgetEntity
import com.example.data.model.BudgetPeriod
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.model.WalletEntity
import com.example.data.remote.GoogleSheetSyncManager
import com.example.data.remote.GoogleSheetSyncState
import com.example.data.remote.GoogleSheetsApiClient
import com.example.data.remote.StorageMode
import com.example.data.repository.FinanceRepository
import com.example.util.BudgetPeriodUtils
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils
import com.example.util.DateUtils
import com.example.util.ExcelExporter
import com.example.util.NotificationHelper
import com.example.util.BalanceUtils
import com.example.util.MonthEndScheduler
import com.example.util.PeriodInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.withContext
import java.io.IOException

/** Một ví kèm số dư và chu kỳ ngân sách hiện tại. */
data class WalletSummary(
  val wallet: WalletEntity,
  /** Số dư hiện tại = số dư ban đầu + tổng thu - tổng chi (mọi thời điểm, kể cả chuyển tiền). */
  val balance: Double,
  val period: PeriodInfo,
  /** Tổng chi thật (không tính chuyển tiền) trong chu kỳ hiện tại. */
  val periodExpense: Double
)

/** Ngân sách của một ví trong chu kỳ hiện tại của ví đó. */
data class WalletBudgetGroup(
  val wallet: WalletEntity,
  val period: PeriodInfo,
  val budgets: List<BudgetEntity>,
  val overallBudget: BudgetEntity?,
  val overallAlert: BudgetAlert?,
  val categoryAlerts: List<BudgetAlert>,
  /** Chi theo danh mục trong chu kỳ hiện tại của ví. */
  val categorySpend: Map<String, Double>
)

data class FinanceUiState(
  // --- Ví ---
  val wallets: List<WalletSummary> = emptyList(),
  /** null = "Tất cả ví". */
  val selectedWalletId: Long? = null,
  /** Tổng số dư của ví đang chọn (hoặc mọi ví). */
  val totalBalance: Double = 0.0,
  /** Ngân sách nhóm theo ví (chỉ ví đang chọn, hoặc mọi ví). */
  val budgetGroups: List<WalletBudgetGroup> = emptyList(),

  // --- Giao dịch theo tháng đang xem (đã lọc theo ví) ---
  val allTransactions: List<TransactionEntity> = emptyList(),
  val filteredTransactions: List<TransactionEntity> = emptyList(),
  /** Số giao dịch khớp tìm kiếm + danh mục của tháng đang xem, chưa lọc theo thu/chi. */
  val allTypesCount: Int = 0,
  val currentMonthExpenses: Double = 0.0,
  val currentMonthIncome: Double = 0.0,
  val netSavings: Double = 0.0,
  /** Chi theo danh mục trong tháng đang xem (không tính chuyển tiền). */
  val categorySpendMap: Map<String, Double> = emptyMap(),

  // --- Ngân sách (giữ để tương thích: lấy từ nhóm đầu tiên / gộp mọi nhóm) ---
  val budgets: List<BudgetEntity> = emptyList(),
  val overallBudget: BudgetEntity? = null,
  val overallAlert: BudgetAlert? = null,
  val categoryAlerts: List<BudgetAlert> = emptyList(),
  /** Cảnh báo đang bật (WARNING/EXCEEDED) của mọi ví đang hiển thị. */
  val activeAlerts: List<BudgetAlert> = emptyList(),

  // --- Bộ lọc ---
  val selectedMonthOffset: Int = 0,
  val selectedMonthName: String = "",
  val searchQuery: String = "",
  val filterType: TransactionType? = null,
  val filterCategory: String? = null,
  val isLoading: Boolean = true
) {
  val selectedWallet: WalletEntity? get() = wallets.firstOrNull { it.wallet.id == selectedWalletId }?.wallet

  fun walletName(walletId: Long): String =
    wallets.firstOrNull { it.wallet.id == walletId }?.wallet?.name ?: WalletEntity.DEFAULT_WALLET_NAME
}

private data class FilterParams(
  val query: String,
  val typeFilter: TransactionType?,
  val catFilter: String?,
  val monthOffset: Int,
  val walletId: Long?
)

class FinanceViewModel(application: Application) : AndroidViewModel(application) {
  private val repository: FinanceRepository
  private val sheetSyncManager: GoogleSheetSyncManager = GoogleSheetSyncManager(application)
  private val googleSheetsClient: GoogleSheetsApiClient =
    GoogleSheetsApiClient { sheetSyncManager.syncState.value.secretKey }

  /** Chỉ cho một lượt gửi lại chạy tại một thời điểm. */
  private val retryMutex = Mutex()

  /** Có mạng trở lại thì tự gửi các thay đổi còn nợ lên Sheet. */
  private val networkCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      retryPendingSync()
    }
  }
  private val prefs = application.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)

  val sheetSyncState: StateFlow<GoogleSheetSyncState> = sheetSyncManager.syncState

  private val _searchQuery = MutableStateFlow("")
  private val _filterType = MutableStateFlow<TransactionType?>(null)
  private val _filterCategory = MutableStateFlow<String?>(null)
  private val _selectedMonthOffset = MutableStateFlow(0) // 0 = current month
  private val _selectedWalletId = MutableStateFlow(
    prefs.getLong(KEY_SELECTED_WALLET, NO_WALLET).takeIf { it != NO_WALLET }
  )

  init {
    val db = AppDatabase.getDatabase(application)
    repository = FinanceRepository(db.transactionDao(), db.budgetDao(), db.walletDao())
    NotificationHelper.createNotificationChannel(application)
    // Lệnh kết dư tự động vào tối ngày cuối tháng.
    MonthEndScheduler.schedule(application)

    // Gửi lại thay đổi chưa đồng bộ: ngay khi mở app, và mỗi khi có mạng trở lại.
    runCatching {
      (application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
        .registerDefaultNetworkCallback(networkCallback)
    }
    retryPendingSync()

    viewModelScope.launch {
      repository.ensureDefaultWallet()
      // Chỉ nạp dữ liệu mẫu ở lần chạy đầu tiên (không nạp lại sau khi người dùng xoá hết dữ liệu).
      if (!prefs.getBoolean(KEY_DEMO_SEEDED, false)) {
        repository.seedInitialDataIfEmpty()
        prefs.edit().putBoolean(KEY_DEMO_SEEDED, true).apply()
      }
    }
  }

  private val _filterParams = combine(
    _searchQuery,
    _filterType,
    _filterCategory,
    _selectedMonthOffset,
    _selectedWalletId
  ) { query, typeFilter, catFilter, monthOffset, walletId ->
    FilterParams(query, typeFilter, catFilter, monthOffset, walletId)
  }

  val uiState: StateFlow<FinanceUiState> = combine(
    repository.allTransactions,
    repository.allBudgets,
    repository.allWallets,
    _filterParams
  ) { transactions, budgets, wallets, params ->
    buildUiState(transactions, budgets, wallets, params)
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = FinanceUiState()
  )

  private fun buildUiState(
    transactions: List<TransactionEntity>,
    budgets: List<BudgetEntity>,
    wallets: List<WalletEntity>,
    params: FilterParams
  ): FinanceUiState {
    val now = System.currentTimeMillis()
    // Ví đang chọn không còn tồn tại (đã xoá) -> coi như "Tất cả ví"
    val selectedId = params.walletId?.takeIf { id -> wallets.any { it.id == id } }

    // --- Ví ---
    val summaries = wallets.map { wallet ->
      val walletTx = transactions.filter { it.walletId == wallet.id }
      val balance = wallet.initialBalance + walletTx.sumOf { if (it.type == TransactionType.INCOME) it.amount else -it.amount }
      val period = BudgetPeriodUtils.currentPeriod(wallet, now)
      val periodExpense = walletTx
        .filter { !it.isTransfer && it.type == TransactionType.EXPENSE && it.timestamp in period.start..period.end }
        .sumOf { it.amount }
      WalletSummary(wallet, balance, period, periodExpense)
    }
    val visibleSummaries = if (selectedId == null) summaries else summaries.filter { it.wallet.id == selectedId }

    // --- Ngân sách theo ví, theo chu kỳ của ví ---
    val budgetGroups = visibleSummaries.map { summary ->
      buildBudgetGroup(summary, budgets.filter { it.walletId == summary.wallet.id }, transactions)
    }
    val allGroupAlerts = budgetGroups.flatMap { listOfNotNull(it.overallAlert) + it.categoryAlerts }

    // --- Giao dịch của tháng đang xem ---
    val (startOfMonth, endOfMonth) = DateUtils.getMonthRange(params.monthOffset)
    val walletTransactions = if (selectedId == null) transactions else transactions.filter { it.walletId == selectedId }
    val monthTransactions = walletTransactions.filter { it.timestamp in startOfMonth..endOfMonth }
    val realMonth = monthTransactions.filter { !it.isTransfer }
    val monthExpenses = realMonth.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val monthIncome = realMonth.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val categorySpend = realMonth
      .filter { it.type == TransactionType.EXPENSE }
      .groupBy { it.category }
      .mapValues { entry -> entry.value.sumOf { it.amount } }

    val query = params.query
    // Lọc theo từ khoá + danh mục trước, rồi mới lọc theo loại thu/chi:
    // nút "Tất cả (N)" đếm số giao dịch sẽ hiện khi bỏ lọc loại, không phụ thuộc nút đang chọn.
    val matchingAllTypes = monthTransactions.filter { tx ->
      val matchesQuery = query.isBlank() ||
        tx.title.contains(query, ignoreCase = true) ||
        tx.category.contains(query, ignoreCase = true) ||
        CategoryConstants.displayName(tx.category).contains(query, ignoreCase = true) ||
        tx.note.contains(query, ignoreCase = true)
      val matchesCategory = params.catFilter == null || tx.category.equals(params.catFilter, ignoreCase = true)
      matchesQuery && matchesCategory
    }
    val filtered = matchingAllTypes.filter { params.typeFilter == null || it.type == params.typeFilter }

    val firstGroup = budgetGroups.firstOrNull()
    return FinanceUiState(
      wallets = summaries,
      selectedWalletId = selectedId,
      totalBalance = visibleSummaries.sumOf { it.balance },
      budgetGroups = budgetGroups,
      allTransactions = walletTransactions,
      filteredTransactions = filtered,
      allTypesCount = matchingAllTypes.size,
      currentMonthExpenses = monthExpenses,
      currentMonthIncome = monthIncome,
      netSavings = monthIncome - monthExpenses,
      categorySpendMap = categorySpend,
      budgets = budgetGroups.flatMap { it.budgets },
      overallBudget = firstGroup?.overallBudget,
      overallAlert = firstGroup?.overallAlert,
      categoryAlerts = if (budgetGroups.size == 1) firstGroup?.categoryAlerts.orEmpty() else budgetGroups.flatMap { it.categoryAlerts },
      activeAlerts = allGroupAlerts.filter { it.severity != AlertSeverity.SAFE },
      selectedMonthOffset = params.monthOffset,
      selectedMonthName = DateUtils.formatMonthYear(startOfMonth),
      searchQuery = query,
      filterType = params.typeFilter,
      filterCategory = params.catFilter,
      isLoading = false
    )
  }

  private fun buildBudgetGroup(
    summary: WalletSummary,
    walletBudgets: List<BudgetEntity>,
    transactions: List<TransactionEntity>
  ): WalletBudgetGroup {
    val wallet = summary.wallet
    val period = summary.period
    val periodExpenses = transactions.filter {
      it.walletId == wallet.id && !it.isTransfer &&
        it.type == TransactionType.EXPENSE && it.timestamp in period.start..period.end
    }
    val categorySpend = periodExpenses.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
    val total = periodExpenses.sumOf { it.amount }

    val alerts = walletBudgets.mapNotNull { budget ->
      if (!budget.isAlertEnabled || budget.monthlyLimit <= 0) return@mapNotNull null
      val spent = if (CategoryConstants.isOverall(budget.category)) total
      else categorySpend.entries.filter { it.key.equals(budget.category, ignoreCase = true) }.sumOf { it.value }
      buildAlert(budget, spent, period, wallet)
    }
    return WalletBudgetGroup(
      wallet = wallet,
      period = period,
      budgets = walletBudgets,
      overallBudget = walletBudgets.find { CategoryConstants.isOverall(it.category) },
      overallAlert = alerts.find { CategoryConstants.isOverall(it.category) },
      categoryAlerts = alerts.filter { !CategoryConstants.isOverall(it.category) },
      categorySpend = categorySpend
    )
  }

  private fun buildAlert(budget: BudgetEntity, spent: Double, period: PeriodInfo, wallet: WalletEntity): BudgetAlert {
    val limit = budget.monthlyLimit
    val percentage = (spent / limit) * 100.0
    val threshold = budget.alertThresholdPercent
    val severity = when {
      percentage >= 100.0 -> AlertSeverity.EXCEEDED
      percentage >= threshold -> AlertSeverity.WARNING
      else -> AlertSeverity.SAFE
    }
    val remaining = (limit - spent).coerceAtLeast(0.0)
    val projectedEnd = if (period.elapsedDays > 0) spent / period.elapsedDays * period.totalDays else spent
    val dailyCap = if (period.remainingDays > 0) remaining / period.remainingDays else 0.0

    val message = when (severity) {
      AlertSeverity.EXCEEDED ->
        "Vượt ngân sách ${CurrencyUtils.formatCurrency(spent - limit)} (${percentage.toInt()}%)"
      AlertSeverity.WARNING ->
        if (period.remainingDays > 0) {
          "Đã dùng ${percentage.toInt()}% ngân sách (ngưỡng ${threshold}%). Nên chi tối đa ${CurrencyUtils.formatCurrency(dailyCap)}/ngày"
        } else {
          "Đã dùng ${percentage.toInt()}% ngân sách (ngưỡng ${threshold}%)"
        }
      AlertSeverity.SAFE ->
        "Đã dùng ${percentage.toInt()}%. Còn lại: ${CurrencyUtils.formatCurrency(remaining)}"
    }

    return BudgetAlert(
      category = budget.category,
      monthlyLimit = limit,
      spentAmount = spent,
      percentageUsed = percentage,
      alertThresholdPercent = threshold,
      severity = severity,
      message = message,
      remainingBudget = remaining,
      projectedMonthEndSpend = projectedEnd,
      recommendedDailyCap = dailyCap,
      daysRemainingInMonth = period.remainingDays,
      walletId = wallet.id,
      walletName = wallet.name
    )
  }

  // ---------------------------------------------------------------------------
  // Ví
  // ---------------------------------------------------------------------------

  /** Chọn ví để xem; null = "Tất cả ví". Lựa chọn được nhớ khi mở lại app. */
  fun selectWallet(walletId: Long?) {
    _selectedWalletId.value = walletId
    prefs.edit().putLong(KEY_SELECTED_WALLET, walletId ?: NO_WALLET).apply()
  }

  /** Thêm ví mới (id = 0) hoặc cập nhật ví đã có. */
  fun saveWallet(wallet: WalletEntity, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
    viewModelScope.launch {
      val name = wallet.name.trim()
      if (name.isEmpty()) {
        onResult(false, "Vui lòng nhập tên ví")
        return@launch
      }
      if (wallet.period == BudgetPeriod.CUSTOM &&
        (wallet.customStart == null || wallet.customEnd == null || wallet.customEnd < wallet.customStart)
      ) {
        onResult(false, "Vui lòng chọn ngày bắt đầu và kết thúc của đợt")
        return@launch
      }
      val existing = repository.getWalletsSnapshot()
      if (existing.any { it.id != wallet.id && it.name.trim().equals(name, ignoreCase = true) }) {
        onResult(false, "Đã có ví tên \"$name\"")
        return@launch
      }
      if (wallet.id == 0L) {
        repository.insertWallet(
          wallet.copy(name = name, sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: 0) + 1)
        )
        onResult(true, "Đã thêm ví \"$name\"")
      } else {
        repository.updateWallet(wallet.copy(name = name))
        onResult(true, "Đã cập nhật ví \"$name\"")
      }
    }
  }

  /** Xoá ví cùng giao dịch & ngân sách của ví. Không cho xoá ví cuối cùng. */
  fun deleteWallet(walletId: Long, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
    viewModelScope.launch {
      val wallets = repository.getWalletsSnapshot()
      if (wallets.size <= 1) {
        onResult(false, "Phải còn ít nhất một ví")
        return@launch
      }
      val name = wallets.firstOrNull { it.id == walletId }?.name.orEmpty()
      repository.deleteWalletCascade(walletId)
      if (_selectedWalletId.value == walletId) selectWallet(null)
      onResult(true, "Đã xoá ví \"$name\" và các giao dịch của ví")
    }
  }

  /** Chuyển tiền giữa hai ví; nếu đang đồng bộ Google Sheet thì gửi cả hai vế. */
  fun transfer(
    fromWalletId: Long,
    toWalletId: Long,
    amount: Double,
    note: String,
    timestamp: Long = System.currentTimeMillis(),
    onResult: (Boolean, String) -> Unit = { _, _ -> }
  ) {
    viewModelScope.launch {
      if (fromWalletId == toWalletId) {
        onResult(false, "Ví nguồn và ví đích phải khác nhau")
        return@launch
      }
      if (amount <= 0) {
        onResult(false, "Số tiền phải lớn hơn 0")
        return@launch
      }
      val from = repository.getWallet(fromWalletId)
      val to = repository.getWallet(toWalletId)
      if (from == null || to == null) {
        onResult(false, "Không tìm thấy ví")
        return@launch
      }
      val legs = repository.transfer(from, to, amount, note.trim(), timestamp)
      val localMsg = "Đã chuyển ${CurrencyUtils.formatCurrency(amount)} từ ${from.name} sang ${to.name}"
      val syncConfig = sheetSyncManager.syncState.value
      if (!syncConfig.isRealtimeSyncEnabled) {
        onResult(true, localMsg)
        return@launch
      }
      var error: String? = null
      for (leg in legs) {
        val walletName = if (leg.walletId == from.id) from.name else to.name
        googleSheetsClient.storeTransactionRealtime(syncConfig.scriptUrl, leg, walletName)
          .onSuccess { sheetSyncManager.clearPendingUpsert(leg.id) }
          .onFailure {
            error = it.message ?: "lỗi mạng"
            sheetSyncManager.markPendingUpsert(leg.id)
          }
      }
      if (error == null) {
        sheetSyncManager.recordSyncSuccess("Đã đồng bộ chuyển tiền lên Google Sheet")
        onResult(true, localMsg)
        retryPendingSync()
      } else {
        val msg = "$localMsg. Chưa gửi được lên Google Sheet ($error), app sẽ tự gửi lại khi có mạng."
        sheetSyncManager.recordSyncFailure(msg)
        // Vẫn báo thành công: tiền ĐÃ chuyển trên máy, tránh người dùng bấm chuyển lại gây trùng.
        onResult(true, msg)
      }
    }
  }

  private suspend fun walletNameOf(walletId: Long): String =
    repository.getWallet(walletId)?.name ?: WalletEntity.DEFAULT_WALLET_NAME

  // ---------------------------------------------------------------------------
  // Giao dịch
  // ---------------------------------------------------------------------------

  fun addTransaction(
    transaction: TransactionEntity,
    context: Context? = null,
    onResult: ((Boolean, String) -> Unit)? = null
  ) {
    viewModelScope.launch {
      // Trạng thái ngân sách TRƯỚC khi lưu, đọc từ DB (không dùng uiState vì có thể chưa cập nhật).
      val before = budgetSeveritySnapshot(transaction.walletId)
      val generatedId = repository.insertTransaction(transaction)
      val savedTransaction = transaction.copy(id = generatedId)
      if (context != null) notifyIfBudgetWorsened(context, before, transaction)

      syncUpsert(savedTransaction, localMsg = "Đã lưu trên máy", onResult = onResult)
    }
  }

  fun updateTransaction(
    transaction: TransactionEntity,
    context: Context? = null,
    onResult: ((Boolean, String) -> Unit)? = null
  ) {
    viewModelScope.launch {
      if (transaction.isTransfer) {
        onResult?.invoke(false, "Giao dịch chuyển tiền không sửa được, hãy xoá rồi chuyển lại")
        return@launch
      }
      val before = budgetSeveritySnapshot(transaction.walletId)
      repository.updateTransaction(transaction)
      if (context != null) notifyIfBudgetWorsened(context, before, transaction)

      syncUpsert(transaction, localMsg = "Đã cập nhật trên máy", onResult = onResult)
    }
  }

  fun deleteTransaction(
    transaction: TransactionEntity,
    onResult: ((Boolean, String) -> Unit)? = null
  ) {
    viewModelScope.launch {
      // Chuyển tiền: xoá cả hai vế
      val legs = if (transaction.isTransfer) {
        repository.getAllTransactionsSnapshot().filter { it.transferId == transaction.transferId }
      } else {
        listOf(transaction)
      }
      repository.deleteTransaction(transaction)
      val localMsg = if (transaction.isTransfer) "Đã xoá cả hai vế chuyển tiền" else "Đã xoá trên máy"

      val syncConfig = sheetSyncManager.syncState.value
      if (!syncConfig.isRealtimeSyncEnabled) {
        onResult?.invoke(true, localMsg)
        return@launch
      }
      var error: String? = null
      for (leg in legs) {
        googleSheetsClient.deleteTransactionRealtime(syncConfig.scriptUrl, leg.id)
          .onSuccess {
            sheetSyncManager.clearPendingDelete(leg.id)
            sheetSyncManager.clearPendingUpsert(leg.id)
          }
          .onFailure {
            error = it.message ?: "lỗi mạng"
            sheetSyncManager.markPendingDelete(leg.id)
          }
      }
      if (error == null) {
        sheetSyncManager.recordSyncSuccess("Đã xoá trên Google Sheet")
        onResult?.invoke(true, "$localMsg và Google Sheet")
        retryPendingSync()
      } else {
        val errStr = "$localMsg. Chưa xoá được trên Google Sheet ($error), app sẽ tự gửi lại khi có mạng."
        sheetSyncManager.recordSyncFailure(errStr)
        onResult?.invoke(false, errStr)
      }
    }
  }

  private suspend fun syncUpsert(
    transaction: TransactionEntity,
    localMsg: String,
    onResult: ((Boolean, String) -> Unit)?
  ) {
    val syncConfig = sheetSyncManager.syncState.value
    if (syncConfig.isRealtimeSyncEnabled) {
      val result = googleSheetsClient.storeTransactionRealtime(
        syncConfig.scriptUrl, transaction, walletNameOf(transaction.walletId)
      )
      result.onSuccess { msg ->
        sheetSyncManager.clearPendingUpsert(transaction.id)
        sheetSyncManager.recordSyncSuccess(msg)
        onResult?.invoke(true, msg)
        // Mạng đã ổn: gửi luôn các thay đổi còn nợ trước đó.
        retryPendingSync()
      }.onFailure { err ->
        // Giao dịch VẪN được lưu trên máy; đưa vào hàng đợi để tự gửi lại sau.
        sheetSyncManager.markPendingUpsert(transaction.id)
        val errStr = "$localMsg. Chưa gửi được lên Google Sheet (${err.message ?: "lỗi mạng"}), " +
          "app sẽ tự gửi lại khi có mạng."
        sheetSyncManager.recordSyncFailure(errStr)
        onResult?.invoke(false, errStr)
      }
    } else {
      onResult?.invoke(true, localMsg)
    }
  }

  // ---------------------------------------------------------------------------
  // Cảnh báo ngân sách (theo chu kỳ của từng ví)
  // ---------------------------------------------------------------------------

  private data class BudgetUsage(val budget: BudgetEntity, val spent: Double) {
    val percentage: Double get() = if (budget.monthlyLimit > 0) spent / budget.monthlyLimit * 100.0 else 0.0
    val severity: AlertSeverity
      get() = when {
        budget.monthlyLimit <= 0 -> AlertSeverity.SAFE
        percentage >= 100.0 -> AlertSeverity.EXCEEDED
        percentage >= budget.alertThresholdPercent -> AlertSeverity.WARNING
        else -> AlertSeverity.SAFE
      }
  }

  /**
   * Mức sử dụng mọi ngân sách (kể cả "Tổng") của ví [walletId] trong chu kỳ hiện tại của ví, đọc từ DB.
   * [excludeId]: bỏ qua giao dịch này (dùng khi đang sửa, để không cộng trùng số tiền cũ).
   */
  private suspend fun budgetUsages(walletId: Long, excludeId: Long? = null): Pair<PeriodInfo?, List<BudgetUsage>> {
    val wallet = repository.getWallet(walletId) ?: return Pair(null, emptyList())
    val period = BudgetPeriodUtils.currentPeriod(wallet)
    val expenses = repository.getAllTransactionsSnapshot().filter {
      it.walletId == walletId && !it.isTransfer && it.type == TransactionType.EXPENSE &&
        it.timestamp in period.start..period.end && it.id != excludeId
    }
    val usages = repository.getBudgetsSnapshot()
      .filter { it.walletId == walletId && it.isAlertEnabled && it.monthlyLimit > 0 }
      .map { budget ->
        val spent = if (CategoryConstants.isOverall(budget.category)) {
          expenses.sumOf { it.amount }
        } else {
          expenses.filter { it.category.equals(budget.category, ignoreCase = true) }.sumOf { it.amount }
        }
        BudgetUsage(budget, spent)
      }
    return Pair(period, usages)
  }

  private suspend fun budgetSeveritySnapshot(walletId: Long): Map<Long, AlertSeverity> =
    budgetUsages(walletId).second.associate { it.budget.id to it.severity }

  /**
   * Chỉ gửi thông báo khi một ngân sách CHUYỂN sang mức tệ hơn (an toàn -> cảnh báo -> vượt), tránh spam.
   * Chỉ áp dụng khi giao dịch nằm trong chu kỳ hiện tại của ví.
   */
  private suspend fun notifyIfBudgetWorsened(
    context: Context,
    before: Map<Long, AlertSeverity>,
    transaction: TransactionEntity
  ) {
    if (transaction.isTransfer) return
    val (period, usages) = budgetUsages(transaction.walletId)
    if (period == null || transaction.timestamp !in period.start..period.end) return
    val walletName = walletNameOf(transaction.walletId)
    val multipleWallets = repository.getWalletsSnapshot().size > 1
    usages.forEach { usage ->
      val old = before[usage.budget.id] ?: AlertSeverity.SAFE
      val new = usage.severity
      if (new.ordinal > old.ordinal && new != AlertSeverity.SAFE) {
        val label = CategoryConstants.displayName(usage.budget.category)
        NotificationHelper.sendBudgetAlertNotification(
          context = context,
          category = if (multipleWallets) "$label ($walletName)" else label,
          percentage = usage.percentage.toInt(),
          spent = usage.spent,
          limit = usage.budget.monthlyLimit,
          isExceeded = new == AlertSeverity.EXCEEDED
        )
      }
    }
  }

  /**
   * Xem trước cảnh báo khi đang nhập khoản chi, theo chu kỳ hiện tại của ví [walletId].
   * Bỏ qua giao dịch đang sửa [editingTransactionId] để không cộng trùng.
   */
  fun calculateSimulatedAlert(
    category: String,
    amount: Double,
    editingTransactionId: Long? = null,
    walletId: Long = WalletEntity.DEFAULT_WALLET_ID
  ): BudgetAlert? {
    if (amount <= 0.0) return null
    val state = uiState.value
    val summary = state.wallets.firstOrNull { it.wallet.id == walletId } ?: return null
    val budget = lastBudgets.find {
      it.walletId == walletId && it.isAlertEnabled && it.category.equals(category, ignoreCase = true)
    } ?: return null
    val limit = budget.monthlyLimit
    if (limit <= 0) return null

    val period = summary.period
    val currentSpent = lastTransactions.filter {
      it.walletId == walletId && !it.isTransfer && it.type == TransactionType.EXPENSE &&
        it.timestamp in period.start..period.end && it.id != editingTransactionId &&
        it.category.equals(category, ignoreCase = true)
    }.sumOf { it.amount }
    val newSpent = currentSpent + amount

    val percentage = (newSpent / limit) * 100.0
    val threshold = budget.alertThresholdPercent
    if (percentage < threshold) return null

    val severity = if (percentage >= 100.0) AlertSeverity.EXCEEDED else AlertSeverity.WARNING
    val remaining = (limit - newSpent).coerceAtLeast(0.0)
    val days = period.remainingDays

    val message = if (severity == AlertSeverity.EXCEEDED) {
      "⚠️ Khoản chi này sẽ vượt ngân sách ${CurrencyUtils.formatCurrency(newSpent - limit)} (${percentage.toInt()}%)"
    } else {
      "⚠️ Sẽ dùng ${percentage.toInt()}% ngân sách (ngưỡng cảnh báo ${threshold}%)"
    }

    return BudgetAlert(
      category = category,
      monthlyLimit = limit,
      spentAmount = newSpent,
      percentageUsed = percentage,
      alertThresholdPercent = threshold,
      severity = severity,
      message = message,
      remainingBudget = remaining,
      projectedMonthEndSpend = 0.0,
      recommendedDailyCap = if (days > 0) remaining / days else 0.0,
      daysRemainingInMonth = days,
      walletId = walletId,
      walletName = summary.wallet.name
    )
  }

  // Bản sao mới nhất của toàn bộ giao dịch/ngân sách (mọi ví) cho các tính toán đồng bộ trên UI.
  private var lastTransactions: List<TransactionEntity> = emptyList()
  private var lastBudgets: List<BudgetEntity> = emptyList()

  init {
    viewModelScope.launch { repository.allTransactions.collect { lastTransactions = it } }
    viewModelScope.launch { repository.allBudgets.collect { lastBudgets = it } }
  }

  // ---------------------------------------------------------------------------
  // Ngân sách
  // ---------------------------------------------------------------------------

  fun addOrUpdateBudget(
    category: String,
    monthlyLimit: Double,
    thresholdPercent: Int,
    walletId: Long = _selectedWalletId.value ?: WalletEntity.DEFAULT_WALLET_ID
  ) {
    viewModelScope.launch {
      // Đọc từ DB thay vì uiState (uiState có thể chưa có dữ liệu nếu không có màn hình nào đang theo dõi).
      val existing = repository.getBudgetsSnapshot()
        .find { it.walletId == walletId && it.category.equals(category, ignoreCase = true) }
      val safeThreshold = thresholdPercent.coerceIn(1, 100)
      if (existing != null) {
        repository.updateBudget(
          existing.copy(monthlyLimit = monthlyLimit, alertThresholdPercent = safeThreshold)
        )
      } else {
        repository.insertBudget(
          BudgetEntity(
            category = category,
            monthlyLimit = monthlyLimit,
            alertThresholdPercent = safeThreshold,
            isAlertEnabled = true,
            walletId = walletId
          )
        )
      }
    }
  }

  fun deleteBudget(budget: BudgetEntity) {
    viewModelScope.launch {
      repository.deleteBudget(budget)
    }
  }

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setFilterType(type: TransactionType?) {
    _filterType.value = type
  }

  fun setFilterCategory(category: String?) {
    _filterCategory.value = category
  }

  fun setMonthOffset(offset: Int) {
    _selectedMonthOffset.value = offset
  }

  fun resetToDemoData() {
    viewModelScope.launch {
      repository.resetToDemoData()
      selectWallet(null)
    }
  }

  fun clearAllData() {
    viewModelScope.launch {
      repository.clearAllData()
      selectWallet(null)
    }
  }

  // ---------------------------------------------------------------------------
  // Xuất Excel
  // ---------------------------------------------------------------------------

  /**
   * Ghi báo cáo THU/CHI trong [startMillis]..[endMillis] ra file .xlsx tại [uri].
   * [walletId] = null: mọi ví (bỏ qua chuyển tiền nội bộ, nội dung ghi kèm tên ví).
   * [walletId] cụ thể: chỉ ví đó (có tính chuyển tiền vào/ra ví để khớp số dư).
   */
  fun exportExcel(
    uri: Uri,
    startMillis: Long,
    endMillis: Long,
    walletId: Long? = null,
    onResult: (Boolean, String) -> Unit
  ) {
    viewModelScope.launch {
      try {
        val wallets = repository.getWalletsSnapshot()
        val names = wallets.associate { it.id to it.name }
        val all = repository.getAllTransactionsSnapshot()
        val selected = if (walletId == null) all.filter { !it.isTransfer } else all.filter { it.walletId == walletId }
        val count = selected.count { it.timestamp in startMillis..endMillis }
        val walletLabel = if (walletId == null) {
          if (wallets.size > 1) "Tất cả ví" else null
        } else {
          "Ví: ${names[walletId] ?: WalletEntity.DEFAULT_WALLET_NAME}"
        }
        val bytes = withContext(Dispatchers.Default) {
          ExcelExporter.buildThuChiWorkbook(
            transactions = selected,
            startMillis = startMillis,
            endMillis = endMillis,
            walletLabel = walletLabel,
            walletNameOf = if (walletId == null && wallets.size > 1) {
              { tx: TransactionEntity -> names[tx.walletId] ?: WalletEntity.DEFAULT_WALLET_NAME }
            } else {
              null
            },
            // Kết dư: số dư trước ngày bắt đầu; Excel tự tính số dư cuối kỳ = đầu kỳ + thu − chi.
            openingBalance = BalanceUtils.balanceBefore(wallets, all, startMillis, walletId)
          )
        }
        withContext(Dispatchers.IO) {
          val resolver = getApplication<Application>().contentResolver
          resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw IOException("Không mở được file để ghi")
        }
        onResult(true, "Đã xuất $count giao dịch ra Excel")
      } catch (e: Exception) {
        onResult(false, "Xuất Excel thất bại: ${e.message ?: "lỗi không rõ"}")
      }
    }
  }

  // ---------------------------------------------------------------------------
  // Google Sheet
  // ---------------------------------------------------------------------------

  fun updateGoogleSheetUrl(url: String) {
    sheetSyncManager.updateScriptUrl(url)
  }

  /** Nhập khoá bí mật của Sheet (khi dùng lại Sheet cũ trên điện thoại mới). */
  fun updateGoogleSheetKey(key: String) {
    sheetSyncManager.updateSecretKey(key)
  }

  /**
   * Gửi lại các thay đổi chưa đồng bộ được (mất mạng, lỗi máy chủ...).
   * Chạy khi mở app, khi có mạng trở lại, sau mỗi lần đồng bộ thành công, hoặc khi bấm "Gửi lại".
   */
  fun retryPendingSync(onResult: ((Boolean, String) -> Unit)? = null) {
    viewModelScope.launch {
      val config = sheetSyncManager.syncState.value
      if (!config.isRealtimeSyncEnabled) {
        onResult?.invoke(false, "Chưa bật đồng bộ Google Sheet")
        return@launch
      }
      if (retryMutex.isLocked) return@launch
      retryMutex.withLock {
        val deletes = sheetSyncManager.pendingDeletes()
        val upserts = sheetSyncManager.pendingUpserts()
        if (deletes.isEmpty() && upserts.isEmpty()) {
          onResult?.invoke(true, "Không còn thay đổi nào chờ gửi")
          return@withLock
        }
        var sent = 0
        var error: String? = null
        for (id in deletes) {
          googleSheetsClient.deleteTransactionRealtime(config.scriptUrl, id)
            .onSuccess { sheetSyncManager.clearPendingDelete(id); sent++ }
            .onFailure { error = it.message ?: "lỗi mạng" }
          if (error != null) break
        }
        if (error == null && upserts.isNotEmpty()) {
          val byId = repository.getAllTransactionsSnapshot().associateBy { it.id }
          val names = repository.getWalletsSnapshot().associate { it.id to it.name }
          for (id in upserts) {
            val tx = byId[id]
            if (tx == null) {
              // Đã bị xoá trên máy sau đó: không cần gửi nữa.
              sheetSyncManager.clearPendingUpsert(id)
              continue
            }
            googleSheetsClient.storeTransactionRealtime(
              config.scriptUrl, tx, names[tx.walletId] ?: WalletEntity.DEFAULT_WALLET_NAME
            )
              .onSuccess { sheetSyncManager.clearPendingUpsert(id); sent++ }
              .onFailure { error = it.message ?: "lỗi mạng" }
            if (error != null) break
          }
        }
        val left = sheetSyncManager.syncState.value.pendingCount
        if (error == null) {
          val msg = "Đã gửi lại $sent thay đổi lên Google Sheet"
          sheetSyncManager.recordSyncSuccess(msg)
          onResult?.invoke(true, msg)
        } else {
          val msg = "Còn $left thay đổi chưa gửi được: $error"
          sheetSyncManager.recordSyncFailure(msg)
          onResult?.invoke(false, msg)
        }
      }
    }
  }

  override fun onCleared() {
    runCatching {
      (getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
        .unregisterNetworkCallback(networkCallback)
    }
    super.onCleared()
  }

  /** Chọn nơi lưu: chỉ trên máy, hoặc trên máy + Google Sheet (tự động đồng bộ khi đã có URL). */
  fun setStorageMode(mode: StorageMode) {
    sheetSyncManager.setStorageMode(mode)
  }

  fun testGoogleSheetConnection(url: String, onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch {
      sheetSyncManager.setSyncing(true)
      val result = googleSheetsClient.testConnection(url)
      result.onSuccess { msg ->
        sheetSyncManager.recordSyncSuccess(msg)
        onResult(true, msg)
        retryPendingSync()
      }.onFailure { err ->
        val errorMsg = err.message ?: "Kết nối thất bại"
        sheetSyncManager.recordSyncFailure(errorMsg)
        onResult(false, errorMsg)
      }
    }
  }

  fun syncAllToGoogleSheet(onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
    viewModelScope.launch {
      val syncConfig = sheetSyncManager.syncState.value
      if (syncConfig.scriptUrl.isBlank()) {
        onComplete(false, "Vui lòng nhập URL Web App của Google Apps Script trước.")
        return@launch
      }

      sheetSyncManager.setSyncing(true)
      val snapshot = repository.getAllTransactionsSnapshot()
      val names = repository.getWalletsSnapshot().associate { it.id to it.name }
      val result = googleSheetsClient.syncAllTransactions(syncConfig.scriptUrl, snapshot) { id ->
        names[id] ?: WalletEntity.DEFAULT_WALLET_NAME
      }
      result.onSuccess { msg ->
        // Sheet giờ giống hệt máy, không còn gì phải gửi lại.
        sheetSyncManager.clearAllPending()
        sheetSyncManager.recordSyncSuccess(msg)
        onComplete(true, msg)
      }.onFailure { err ->
        val errMsg = err.message ?: "Không đồng bộ được giao dịch"
        sheetSyncManager.recordSyncFailure(errMsg)
        onComplete(false, errMsg)
      }
    }
  }

  /**
   * Tải giao dịch từ Sheet về. Dòng trùng ID sẽ GHI ĐÈ bản trên máy (Sheet là nguồn chuẩn khi tải về);
   * dòng mới được thêm. Ví được khớp theo ID (nếu cùng tên) rồi theo tên; chưa có thì tạo ví mới.
   */
  fun pullFromGoogleSheet(onComplete: (Boolean, String, Int) -> Unit = { _, _, _ -> }) {
    viewModelScope.launch {
      val syncConfig = sheetSyncManager.syncState.value
      if (syncConfig.scriptUrl.isBlank()) {
        onComplete(false, "Vui lòng nhập URL Web App của Google Apps Script trước.", 0)
        return@launch
      }

      sheetSyncManager.setSyncing(true)
      val result = googleSheetsClient.fetchRemoteTransactions(syncConfig.scriptUrl)
      result.onSuccess { remoteList ->
        val resolved = remoteList.map { remote ->
          remote.transaction.copy(walletId = resolveWalletId(remote.walletId, remote.walletName))
        }
        if (resolved.isNotEmpty()) {
          repository.insertTransactions(resolved)
        }
        val msg = "Đã tải ${resolved.size} giao dịch từ Google Sheet"
        sheetSyncManager.recordSyncSuccess(msg)
        onComplete(true, msg, resolved.size)
      }.onFailure { err ->
        val errMsg = err.message ?: "Không tải được dữ liệu từ Google Sheet"
        sheetSyncManager.recordSyncFailure(errMsg)
        onComplete(false, errMsg, 0)
      }
    }
  }

  private suspend fun resolveWalletId(remoteId: Long, remoteName: String): Long {
    val name = remoteName.trim()
    if (remoteId > 0) {
      val local = repository.getWallet(remoteId)
      if (local != null && (name.isEmpty() || local.name.equals(name, ignoreCase = true))) return local.id
    }
    if (name.isEmpty()) return WalletEntity.DEFAULT_WALLET_ID
    return repository.findOrCreateWalletByName(name).id
  }

  fun sendTestTransactionToSheet(onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch {
      val syncConfig = sheetSyncManager.syncState.value
      if (syncConfig.scriptUrl.isBlank()) {
        onResult(false, "Chưa nhập URL Apps Script")
        return@launch
      }

      sheetSyncManager.setSyncing(true)
      // ID âm cố định: luôn ghi đè cùng một dòng thử trên Sheet và bị bỏ qua khi "Tải về từ Sheet".
      val testTx = TransactionEntity(
        id = TEST_TRANSACTION_ID,
        title = "Giao dịch thử đồng bộ",
        amount = 10_000.0,
        type = TransactionType.EXPENSE,
        category = "Other",
        paymentMethod = "Online",
        timestamp = System.currentTimeMillis(),
        note = "Dòng kiểm tra từ ứng dụng, có thể xoá"
      )

      val result = googleSheetsClient.storeTransactionRealtime(syncConfig.scriptUrl, testTx, "(dòng thử)")
      result.onSuccess { msg ->
        sheetSyncManager.recordSyncSuccess(msg)
        onResult(true, "Đã gửi dòng thử lên Google Sheet!")
      }.onFailure { err ->
        val errMsg = err.message ?: "Không gửi được giao dịch thử"
        sheetSyncManager.recordSyncFailure(errMsg)
        onResult(false, errMsg)
      }
    }
  }

  companion object {
    private const val APP_PREFS = "finance_app_prefs"
    private const val KEY_DEMO_SEEDED = "key_demo_data_seeded"
    private const val KEY_SELECTED_WALLET = "key_selected_wallet_id"
    private const val NO_WALLET = -1L
    const val TEST_TRANSACTION_ID = -1L
  }
}
