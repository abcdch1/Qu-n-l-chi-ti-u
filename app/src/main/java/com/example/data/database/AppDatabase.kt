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
import com.example.data.model.BudgetEntity
import com.example.data.model.Transaction

@Database(
  entities = [Transaction::class, BudgetEntity::class],
  version = 3,
  exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun transactionDao(): TransactionDao
  abstract fun budgetDao(): BudgetDao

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

    fun getDatabase(context: Context): AppDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "finance_tracker_db"
        )
          .addMigrations(MIGRATION_2_3)
          // Chỉ chấp nhận xoá dữ liệu khi nâng cấp từ v1 (không có migration). Từ v2 trở đi phải migrate.
          .fallbackToDestructiveMigrationFrom(1)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
