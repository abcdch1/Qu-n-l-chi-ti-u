package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.database.AppDatabase
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Lệnh kết dư tự động: vào tối ngày cuối mỗi tháng (khoảng 20:00–22:00), app tính số dư cuối tháng
 * của từng ví và gửi thông báo tóm tắt. Số dư cuối tháng tự trở thành số dư đầu tháng sau
 * (xem [BalanceUtils]), nên không cần lưu hay khoá gì.
 *
 * Dùng báo thức không chính xác (setWindow) để không cần quyền "báo thức chính xác".
 */
object MonthEndScheduler {
  const val ACTION_MONTH_END = "com.example.action.MONTH_END_CLOSING"

  private const val REQUEST_CODE = 4201
  private const val HOUR = 20
  private const val WINDOW_MS = 2 * 60 * 60 * 1000L
  private const val PREFS = "month_end_closing"
  private const val KEY_LAST_NOTIFIED = "last_notified_month"

  /** Hẹn lần kết dư kế tiếp. Gọi lại nhiều lần không sao (báo thức cũ bị thay). */
  fun schedule(context: Context, now: Long = System.currentTimeMillis()) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.setWindow(AlarmManager.RTC_WAKEUP, nextTrigger(now), WINDOW_MS, pendingIntent(context))
  }

  /** 20:00 ngày cuối tháng này; nếu đã qua thì 20:00 ngày cuối tháng sau. */
  internal fun nextTrigger(now: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    fun atMonthEnd(c: Calendar): Long {
      c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
      c.set(Calendar.HOUR_OF_DAY, HOUR)
      c.set(Calendar.MINUTE, 0)
      c.set(Calendar.SECOND, 0)
      c.set(Calendar.MILLISECOND, 0)
      return c.timeInMillis
    }
    val thisMonth = atMonthEnd(cal.clone() as Calendar)
    if (thisMonth > now) return thisMonth
    val next = (cal.clone() as Calendar).apply {
      set(Calendar.DAY_OF_MONTH, 1)
      add(Calendar.MONTH, 1)
    }
    return atMonthEnd(next)
  }

  /** Đúng là ngày cuối tháng (báo thức có thể đến trễ, hoặc người dùng đổi giờ máy). */
  internal fun isLastDayOfMonth(now: Long): Boolean {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    return cal.get(Calendar.DAY_OF_MONTH) == cal.getActualMaximum(Calendar.DAY_OF_MONTH)
  }

  private fun pendingIntent(context: Context): PendingIntent =
    PendingIntent.getBroadcast(
      context,
      REQUEST_CODE,
      Intent(context, MonthEndReceiver::class.java).setAction(ACTION_MONTH_END),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

  /** Tính kết dư tháng hiện tại và gửi thông báo (mỗi tháng tối đa một lần). */
  internal suspend fun runClosing(context: Context, now: Long = System.currentTimeMillis()) {
    if (!isLastDayOfMonth(now)) return
    val monthKey = DateUtils.formatMonthYear(now)
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (prefs.getString(KEY_LAST_NOTIFIED, null) == monthKey) return

    val db = AppDatabase.getDatabase(context)
    val repository = FinanceRepository(db.transactionDao(), db.budgetDao(), db.walletDao())
    val wallets = repository.getWalletsSnapshot()
    if (wallets.isEmpty()) return
    val transactions = repository.getAllTransactionsSnapshot()
    val (start, end) = DateUtils.getMonthRange(0)

    val perWallet = BalanceUtils.periodBalancesByWallet(wallets, transactions, start, end)
    val total = BalanceUtils.periodBalance(wallets, transactions, start, end, null)

    val lines = perWallet.map {
      "${it.walletName}: ${CurrencyUtils.formatCurrency(it.closing)} " +
        "(thu ${CurrencyUtils.formatCurrency(it.income)}, chi ${CurrencyUtils.formatCurrency(it.expense)})"
    }
    NotificationHelper.sendMonthEndNotification(
      context = context,
      title = "Kết dư $monthKey: ${CurrencyUtils.formatCurrency(total.closing)}",
      summary = "Thu ${CurrencyUtils.formatCurrency(total.income)} • Chi ${CurrencyUtils.formatCurrency(total.expense)}",
      lines = if (wallets.size > 1) lines else emptyList()
    )
    prefs.edit().putString(KEY_LAST_NOTIFIED, monthKey).apply()
  }
}

/** Nhận báo thức kết dư, và hẹn lại sau khi khởi động máy / cập nhật app / đổi giờ. */
class MonthEndReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val appContext = context.applicationContext
    if (intent.action != MonthEndScheduler.ACTION_MONTH_END) {
      MonthEndScheduler.schedule(appContext)
      return
    }
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        MonthEndScheduler.runClosing(appContext)
      } catch (_: Exception) {
        // Không để lỗi kết dư làm crash app; lần sau vẫn hẹn lại bình thường.
      } finally {
        MonthEndScheduler.schedule(appContext)
        pending.finish()
      }
    }
  }
}
