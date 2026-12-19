package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.model.AlertSeverity
import com.example.data.model.BudgetAlert
import com.example.data.model.BudgetEntity
import com.example.data.model.TransactionEntity
import com.example.data.model.TransactionType
import com.example.data.remote.GoogleSheetSyncManager
import com.example.data.remote.GoogleSheetSyncState
import com.example.data.remote.GoogleSheetsApiClient
import com.example.data.remote.StorageMode
import com.example.data.repository.FinanceRepository
import com.example.util.CategoryConstants
import com.example.util.CurrencyUtils
import com.example.util.DateUtils
import com.example.util.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class FinanceUiState(
  val allTransactions: List<TransactionEntity> = emptyList(),
  val filteredTransactions: List<TransactionEntity> = emptyList(),
  val budgets: List<BudgetEntity> = emptyList(),
  val currentMonthExpenses: Double = 0.0,
  val currentMonthIncome: Double = 0.0,
  val netSavings: Double = 0.0,
  val overallBudget: BudgetEntity? = null,
  val overallAlert: BudgetAlert? = null,
  val categoryAlerts: List<BudgetAlert> = emptyList(),
  val activeAlerts: List<BudgetAlert> = emptyList(),
  val categorySpendMap: Map<String, Double> = emptyMap(),
  val selectedMonthOffset: Int = 0,
  val selectedMonthName: String = "",
  val searchQuery: String = "",
  val filterType: TransactionType? = null,
  val filterCategory: String? = null,
  val isLoading: Boolean = true
)

private data class FilterParams(
  val query: String,
  val typeFilter: TransactionType?,
  val catFilter: String?,
  val monthOffset: Int
)

class FinanceViewModel(application: Application) : AndroidViewModel(application) {
  private val repository: FinanceRepository
  private val sheetSyncManager: GoogleSheetSyncManager = GoogleSheetSyncManager(application)
  private val googleSheetsClient: GoogleSheetsApiClient = GoogleSheetsApiClient()

  val sheetSyncState: StateFlow<GoogleSheetSyncState> = sheetSyncManager.syncState

  private val _searchQuery = MutableStateFlow("")
  private val _filterType = MutableStateFlow<TransactionType?>(null)
  private val _filterCategory = MutableStateFlow<String?>(null)
  private val _selectedMonthOffset = MutableStateFlow(0) // 0 = current month

  init {
    val db = AppDatabase.getDatabase(application)
    repository = FinanceRepository(db.transactionDao(), db.budgetDao())
    NotificationHelper.createNotificationChannel(application)

    // Chỉ nạp dữ liệu mẫu ở lần chạy đầu tiên. Trước đây kiểm tra "DB rỗng" nên người dùng xoá hết
    // dữ liệu thì lần mở app sau dữ liệu mẫu lại tự xuất hiện.
    val prefs = application.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
    if (!prefs.getBoolean(KEY_DEMO_SEEDED, false)) {
      viewModelScope.launch {
        repository.seedInitialDataIfEmpty()
        prefs.edit().putBoolean(KEY_DEMO_SEEDED, true).apply()
      }
    }
  }

  private val _filterParams = combine(
    _searchQuery,
    _filterType,
    _filterCategory,
    _selectedMonthOffset
  ) { query, typeFilter, catFilter, monthOffset ->
    FilterParams(query, typeFilter, catFilter, monthOffset)
  }

  val uiState: StateFlow<FinanceUiState> = combine(
    repository.allTransactions,
    repository.allBudgets,
    _filterParams
  ) { transactions: List<TransactionEntity>, budgets: List<BudgetEntity>, params: FilterParams ->

    val query = params.query
    val typeFilter = params.typeFilter
    val catFilter = params.catFilter
    val monthOffset = params.monthOffset

    // Ranh giới tháng đang xem
    val (startOfMonth, endOfMonth) = DateUtils.getMonthRange(monthOffset)
    val monthName = DateUtils.formatMonthYear(startOfMonth)
    val totalDays = Calendar.getInstance().apply { timeInMillis = startOfMonth }
      .getActualMaximum(Calendar.DAY_OF_MONTH)

    // Month transactions
    val monthTransactions = transactions.filter {
      it.timestamp in startOfMonth..endOfMonth
    }

    // Totals for this selected month
    val monthExpenses = monthTransactions
      .filter { it.type == TransactionType.EXPENSE }
      .sumOf { it.amount }

    val monthIncome = monthTransactions
      .filter { it.type == TransactionType.INCOME }
      .sumOf { it.amount }

    val netSavings = monthIncome - monthExpenses

    // Category spend breakdown
    val categorySpend = monthTransactions
      .filter { it.type == TransactionType.EXPENSE }
      .groupBy { it.category }
      .mapValues { entry -> entry.value.sumOf { it.amount } }

    // Automated Budget Alerts calculation
    // Tháng hiện tại: đã qua N ngày, còn lại (tính cả hôm nay). Tháng đã qua: đủ ngày, còn 0.
    // Tháng tương lai: chưa qua ngày nào.
    val currentDay = when {
      monthOffset == 0 -> DateUtils.getCurrentDayOfMonth()
      monthOffset < 0 -> totalDays
      else -> 0
    }
    val daysRemaining = when {
      monthOffset == 0 -> DateUtils.getDaysRemainingInCurrentMonth()
      monthOffset < 0 -> 0
      else -> totalDays
    }

    val alerts = budgets.mapNotNull { budget ->
      if (!budget.isAlertEnabled) return@mapNotNull null

      val isOverall = CategoryConstants.isOverall(budget.category)
      val spent = if (isOverall) monthExpenses else (categorySpend[budget.category] ?: 0.0)
      val limit = budget.monthlyLimit
      if (limit <= 0) return@mapNotNull null

      val percentage = (spent / limit) * 100.0
      val threshold = budget.alertThresholdPercent

      val severity = when {
        percentage >= 100.0 -> AlertSeverity.EXCEEDED
        percentage >= threshold -> AlertSeverity.WARNING
        else -> AlertSeverity.SAFE
      }

      val remaining = (limit - spent).coerceAtLeast(0.0)
      val dailyRunRate = if (currentDay > 0) spent / currentDay else 0.0
      val projectedEnd = if (currentDay > 0) dailyRunRate * totalDays else spent
      val dailyCap = if (daysRemaining > 0) remaining / daysRemaining else 0.0

      val message = when (severity) {
        AlertSeverity.EXCEEDED -> {
          val overBy = spent - limit
          "Vượt ngân sách ${CurrencyUtils.formatCurrency(overBy)} (${percentage.toInt()}%)"
        }
        AlertSeverity.WARNING -> {
          if (daysRemaining > 0) {
            "Đã dùng ${percentage.toInt()}% ngân sách (ngưỡng ${threshold}%). Nên chi tối đa ${CurrencyUtils.formatCurrency(dailyCap)}/ngày"
          } else {
            "Đã dùng ${percentage.toInt()}% ngân sách (ngưỡng ${threshold}%)"
          }
        }
        AlertSeverity.SAFE -> {
          "Đã dùng ${percentage.toInt()}%. Còn lại: ${CurrencyUtils.formatCurrency(remaining)}"
        }
      }

      BudgetAlert(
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
        daysRemainingInMonth = daysRemaining
      )
    }

    val overallBudget = budgets.find { CategoryConstants.isOverall(it.category) }
    val overallAlert = alerts.find { CategoryConstants.isOverall(it.category) }
    val categoryAlerts = alerts.filter { !CategoryConstants.isOverall(it.category) }
    val activeAlerts = alerts.filter { it.severity != AlertSeverity.SAFE }

    // Filtered list for Transactions tab
    val filtered = monthTransactions.filter { tx ->
      val matchesQuery = query.isBlank() ||
        tx.title.contains(query, ignoreCase = true) ||
        tx.category.contains(query, ignoreCase = true) ||
        CategoryConstants.displayName(tx.category).contains(query, ignoreCase = true) ||
        tx.note.contains(query, ignoreCase = true)

      val matchesType = typeFilter == null || tx.type == typeFilter
      val matchesCategory = catFilter == null || tx.category.equals(catFilter, ignoreCase = true)

      matchesQuery && matchesType && matchesCategory
    }

    FinanceUiState(
      allTransactions = transactions,
      filteredTransactions = filtered,
      budgets = budgets,
      currentMonthExpenses = monthExpenses,
      currentMonthIncome = monthIncome,
      netSavings = netSavings,
      overallBudget = overallBudget,
      overallAlert = overallAlert,
      categoryAlerts = categoryAlerts,
      activeAlerts = activeAlerts,
      categorySpendMap = categorySpend,
      selectedMonthOffset = monthOffset,
      selectedMonthName = monthName,
      searchQuery = query,
      filterType = typeFilter,
      filterCategory = catFilter,
      isLoading = false
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = FinanceUiState()
  )

  // ---------------------------------------------------------------------------
  // Giao dịch
  // ---------------------------------------------------------------------------

  fun addTransaction(
    transaction: TransactionEntity,
    context: Context? = null,
    onResult: ((Boolean, String) -> Unit)? = null
  ) {
    viewModelScope.launch {
      // Tính trạng thái ngân sách TRƯỚC khi lưu, từ dữ liệu thật trong DB (không dùng uiState
      // vì uiState là tháng đang xem và có thể đã/chưa cập nhật giao dịch mới).
      val before = budgetSeveritySnapshot(transaction.timestamp, excludeId = null)
      val generatedId = repository.insertTransaction(transaction)
      val savedTransaction = transaction.copy(id = generatedId)
      if (context != null) notifyIfBudgetWorsened(context, before, transaction.timestamp)

      syncUpsert(savedTransaction, localMsg = "Đã lưu trên máy", onResult = onResult)
    }
  }

  fun updateTransaction(
    transaction: TransactionEntity,
    context: Context? = null,
    onResult: ((Boolean, String) -> Unit)? = null
  ) {
    viewModelScope.launch {
      val before = budgetSeveritySnapshot(transaction.timestamp, excludeId = null)
      repository.updateTransaction(transaction)
      if (context != null) notifyIfBudgetWorsened(context, before, transaction.timestamp)

      syncUpsert(transaction, localMsg = "Đã cập nhật trên máy", onResult = onResult)
    }
  }

  fun deleteTransaction(
    transaction: TransactionEntity,
    onResult: ((Boolean, String) -> Unit)? = null
  ) {
    viewModelScope.launch {
      repository.deleteTransaction(transaction)

      val syncConfig = sheetSyncManager.syncState.value
      if (syncConfig.isRealtimeSyncEnabled && syncConfig.scriptUrl.isNotBlank()) {
        val result = googleSheetsClient.deleteTransactionRealtime(syncConfig.scriptUrl, transaction.id)
        result.onSuccess { msg ->
          sheetSyncManager.recordSyncSuccess(msg)
          onResult?.invoke(true, msg)
        }.onFailure { err ->
          val errStr = "Đồng bộ Google Sheet thất bại: ${err.message ?: "lỗi mạng"}"
          sheetSyncManager.recordSyncFailure(errStr)
          onResult?.invoke(false, errStr)
        }
      } else {
        onResult?.invoke(true, "Đã xoá trên máy")
      }
    }
  }

  private suspend fun syncUpsert(
    transaction: TransactionEntity,
    localMsg: String,
    onResult: ((Boolean, String) -> Unit)?
  ) {
    val syncConfig = sheetSyncManager.syncState.value
    if (syncConfig.isRealtimeSyncEnabled && syncConfig.scriptUrl.isNotBlank()) {
      val result = googleSheetsClient.storeTransactionRealtime(syncConfig.scriptUrl, transaction)
      result.onSuccess { msg ->
        sheetSyncManager.recordSyncSuccess(msg)
        onResult?.invoke(true, msg)
      }.onFailure { err ->
        // Giao dịch VẪN được lưu trên máy; chỉ việc đẩy lên Sheet thất bại.
        val errStr = "$localMsg, nhưng đồng bộ Google Sheet thất bại: ${err.message ?: "lỗi mạng"}"
        sheetSyncManager.recordSyncFailure(errStr)
        onResult?.invoke(false, errStr)
      }
    } else {
      onResult?.invoke(true, localMsg)
    }
  }

  // ---------------------------------------------------------------------------
  // Cảnh báo ngân sách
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
   * Mức sử dụng mọi ngân sách (kể cả "Tổng") trong THÁNG CHỨA [timestamp], đọc trực tiếp từ DB.
   * [excludeId]: bỏ qua giao dịch này (dùng khi đang sửa, để không cộng trùng số tiền cũ).
   */
  private suspend fun budgetUsages(timestamp: Long, excludeId: Long?): List<BudgetUsage> {
    val (start, end) = monthRangeOf(timestamp)
    val expenses = repository.getAllTransactionsSnapshot().filter {
      it.type == TransactionType.EXPENSE && it.timestamp in start..end && it.id != excludeId
    }
    return repository.getBudgetsSnapshot()
      .filter { it.isAlertEnabled && it.monthlyLimit > 0 }
      .map { budget ->
        val spent = if (CategoryConstants.isOverall(budget.category)) {
          expenses.sumOf { it.amount }
        } else {
          expenses.filter { it.category.equals(budget.category, ignoreCase = true) }.sumOf { it.amount }
        }
        BudgetUsage(budget, spent)
      }
  }

  private suspend fun budgetSeveritySnapshot(timestamp: Long, excludeId: Long?): Map<Long, AlertSeverity> =
    budgetUsages(timestamp, excludeId).associate { it.budget.id to it.severity }

  /**
   * Chỉ gửi thông báo khi một ngân sách CHUYỂN sang mức tệ hơn (an toàn -> cảnh báo -> vượt),
   * tránh spam mỗi lần thêm khoản chi khi đã vượt ngưỡng. Chỉ áp dụng cho giao dịch thuộc tháng hiện tại.
   */
  private suspend fun notifyIfBudgetWorsened(
    context: Context,
    before: Map<Long, AlertSeverity>,
    timestamp: Long
  ) {
    if (!DateUtils.isCurrentMonth(timestamp)) return
    budgetUsages(timestamp, excludeId = null).forEach { usage ->
      val old = before[usage.budget.id] ?: AlertSeverity.SAFE
      val new = usage.severity
      if (new.ordinal > old.ordinal && new != AlertSeverity.SAFE) {
        NotificationHelper.sendBudgetAlertNotification(
          context = context,
          category = CategoryConstants.displayName(usage.budget.category),
          percentage = usage.percentage.toInt(),
          spent = usage.spent,
          limit = usage.budget.monthlyLimit,
          isExceeded = new == AlertSeverity.EXCEEDED
        )
      }
    }
  }

  private fun monthRangeOf(timestamp: Long): Pair<Long, Long> {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val offset = (target.get(Calendar.YEAR) - now.get(Calendar.YEAR)) * 12 +
      (target.get(Calendar.MONTH) - now.get(Calendar.MONTH))
    return DateUtils.getMonthRange(offset)
  }

  /**
   * Xem trước cảnh báo khi đang nhập khoản chi. Tính theo tháng hiện tại (tháng của giao dịch mới),
   * và bỏ qua giao dịch đang sửa [editingTransactionId] để không cộng trùng.
   */
  fun calculateSimulatedAlert(
    category: String,
    amount: Double,
    editingTransactionId: Long? = null
  ): BudgetAlert? {
    if (amount <= 0.0) return null
    val state = uiState.value
    val budget = state.budgets.find {
      it.category.equals(category, ignoreCase = true) && it.isAlertEnabled
    } ?: return null
    val limit = budget.monthlyLimit
    if (limit <= 0) return null

    val (start, end) = DateUtils.getCurrentMonthRange()
    val currentSpent = state.allTransactions
      .filter {
        it.type == TransactionType.EXPENSE &&
          it.timestamp in start..end &&
          it.id != editingTransactionId &&
          it.category.equals(category, ignoreCase = true)
      }
      .sumOf { it.amount }
    val newSpent = currentSpent + amount

    val percentage = (newSpent / limit) * 100.0
    val threshold = budget.alertThresholdPercent
    if (percentage < threshold) return null

    val severity = if (percentage >= 100.0) AlertSeverity.EXCEEDED else AlertSeverity.WARNING
    val remaining = (limit - newSpent).coerceAtLeast(0.0)
    val days = DateUtils.getDaysRemainingInCurrentMonth()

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
      daysRemainingInMonth = days
    )
  }

  // ---------------------------------------------------------------------------
  // Ngân sách
  // ---------------------------------------------------------------------------

  fun addOrUpdateBudget(category: String, monthlyLimit: Double, thresholdPercent: Int) {
    viewModelScope.launch {
      // Đọc từ DB thay vì uiState (uiState có thể chưa có dữ liệu nếu không có màn hình nào đang theo dõi).
      val existing = repository.getBudgetsSnapshot()
        .find { it.category.equals(category, ignoreCase = true) }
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
            isAlertEnabled = true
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
    }
  }

  fun clearAllData() {
    viewModelScope.launch {
      repository.clearAllData()
    }
  }

  // ---------------------------------------------------------------------------
  // Google Sheet
  // ---------------------------------------------------------------------------

  fun updateGoogleSheetUrl(url: String) {
    sheetSyncManager.updateScriptUrl(url)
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
      val result = googleSheetsClient.syncAllTransactions(syncConfig.scriptUrl, snapshot)
      result.onSuccess { msg ->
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
   * dòng mới được thêm. Giao dịch chỉ có trên máy không bị xoá.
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
        if (remoteList.isNotEmpty()) {
          repository.insertTransactions(remoteList)
        }
        val msg = "Đã tải ${remoteList.size} giao dịch từ Google Sheet"
        sheetSyncManager.recordSyncSuccess(msg)
        onComplete(true, msg, remoteList.size)
      }.onFailure { err ->
        val errMsg = err.message ?: "Không tải được dữ liệu từ Google Sheet"
        sheetSyncManager.recordSyncFailure(errMsg)
        onComplete(false, errMsg, 0)
      }
    }
  }

  fun sendTestTransactionToSheet(onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch {
      val syncConfig = sheetSyncManager.syncState.value
      if (syncConfig.scriptUrl.isBlank()) {
        onResult(false, "Chưa nhập URL Apps Script")
        return@launch
      }

      sheetSyncManager.setSyncing(true)
      // ID âm cố định: luôn ghi đè cùng một dòng thử trên Sheet và bị bỏ qua khi "Tải về từ Sheet",
      // nên không bao giờ đè lên giao dịch thật (trước đây ID ngẫu nhiên có thể trùng ID giao dịch thật).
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

      val result = googleSheetsClient.storeTransactionRealtime(syncConfig.scriptUrl, testTx)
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
    const val TEST_TRANSACTION_ID = -1L
  }
}
