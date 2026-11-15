package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.PendingTransaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingTransactionDao {

    @Query("SELECT * FROM pending_transactions WHERE status = 'PENDING' ORDER BY receivedAt DESC")
    fun observePending(): Flow<List<PendingTransaction>>

    /** Returns the new row id, or -1 when a row with the same dedupeKey already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: PendingTransaction): Long

    @Query("SELECT * FROM pending_transactions WHERE id = :id")
    suspend fun getById(id: Int): PendingTransaction?

    @Query("UPDATE pending_transactions SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Int, status: String)

    /** Atomic claim so that two taps (or a tap and a notification action) cannot log the same item twice. */
    @Query("UPDATE pending_transactions SET status = :newStatus WHERE id = :id AND status = 'PENDING'")
    suspend fun claim(id: Int, newStatus: String): Int

    /** Changes the category an item will be logged under (picked from the notification's chips). */
    @Query("UPDATE pending_transactions SET suggestedCategory = :category WHERE id = :id AND status = 'PENDING'")
    suspend fun setCategory(id: Int, category: String): Int

    /** "Erase data → this phone": removes every row, waiting or resolved. */
    @Query("DELETE FROM pending_transactions")
    suspend fun clearAll()

    @Query("DELETE FROM pending_transactions WHERE status != 'PENDING' AND receivedAt < :before")
    suspend fun deleteResolvedBefore(before: Long)
}
