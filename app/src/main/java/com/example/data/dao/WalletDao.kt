package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.WalletEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WalletDao {
  @Query("SELECT * FROM wallets ORDER BY sortOrder ASC, id ASC")
  fun getAllWallets(): Flow<List<WalletEntity>>

  @Query("SELECT * FROM wallets ORDER BY sortOrder ASC, id ASC")
  suspend fun getAllWalletsSnapshot(): List<WalletEntity>

  @Query("SELECT * FROM wallets WHERE id = :id")
  suspend fun getWalletById(id: Long): WalletEntity?

  @Query("SELECT COUNT(*) FROM wallets")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertWallet(wallet: WalletEntity): Long

  @Update
  suspend fun updateWallet(wallet: WalletEntity)

  @Query("DELETE FROM wallets WHERE id = :id")
  suspend fun deleteWalletById(id: Long)

  @Query("DELETE FROM wallets")
  suspend fun clearAll()
}
