package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.BudgetDao
import com.example.data.dao.TransactionDao
import com.example.data.dao.WalletDao
import com.example.data.model.BudgetEntity
import com.example.data.model.Transaction
import com.example.data.model.WalletEntity

@Database(
  entities = [Transaction::class, BudgetEntity::class, WalletEntity::class],
  version = 4,
  exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun transactionDao(): TransactionDao
  abstract fun budgetDao(): BudgetDao
  abstract fun walletDao(): WalletDao

  companion object {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    /**
     * v2 -> v3: thêm cột title, paymentMethod, note, isExpense thay vì ghép chung vào description
     * và suy loại giao dịch từ dấu số tiền. Giữ nguyên toàn bộ dữ liệu cũ.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN title TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'General'")
        db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN isExpense INTEGER NOT NULL DEFAULT 1")
        db.execSQL("UPDATE transactions SET isExpense = CASE WHEN amount < 0 THEN 1 ELSE 0 END")
        db.execSQL(
          """
          UPDATE transactions SET
            title = CASE WHEN instr(description, ' - ') > 0
                         THEN trim(substr(description, 1, instr(description, ' - ') - 1))
                         ELSE description END,
            note  = CASE WHEN instr(description, ' - ') > 0
                         THEN trim(substr(description, instr(description, ' - ') + 3))
                         ELSE '' END
          """.trimIndent()
        )
      }
    }

    /**
     * v3 -> v4: thêm nhiều ví. Tạo bảng wallets với "Ví chính" (id = 1); mọi giao dịch và ngân sách
     * đang có được gán vào ví này. Thêm transferId cho chuyển tiền giữa các ví.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          "CREATE TABLE IF NOT EXISTS wallets (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "name TEXT NOT NULL, " +
            "colorIndex INTEGER NOT NULL, " +
            "initialBalance REAL NOT NULL, " +
            "budgetPeriod TEXT NOT NULL, " +
            "customStart INTEGER, " +
            "customEnd INTEGER, " +
            "sortOrder INTEGER NOT NULL)"
        )
        db.execSQL(
          "INSERT INTO wallets (id, name, colorIndex, initialBalance, budgetPeriod, customStart, customEnd, sortOrder) " +
            "VALUES (${WalletEntity.DEFAULT_WALLET_ID}, '${WalletEntity.DEFAULT_WALLET_NAME}', 0, 0, 'MONTHLY', NULL, NULL, 0)"
        )
        db.execSQL("ALTER TABLE transactions ADD COLUMN walletId INTEGER NOT NULL DEFAULT ${WalletEntity.DEFAULT_WALLET_ID}")
        db.execSQL("ALTER TABLE transactions ADD COLUMN transferId INTEGER")
        db.execSQL("ALTER TABLE budgets ADD COLUMN walletId INTEGER NOT NULL DEFAULT ${WalletEntity.DEFAULT_WALLET_ID}")
      }
    }

    fun getDatabase(context: Context): AppDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "finance_tracker_db"
        )
          .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
          // Chỉ chấp nhận xoá dữ liệu khi nâng cấp từ v1 (không có migration). Từ v2 trở đi phải migrate.
          .fallbackToDestructiveMigrationFrom(1)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
