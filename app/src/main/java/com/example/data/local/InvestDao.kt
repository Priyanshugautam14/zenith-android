package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.InvHolding
import com.example.data.model.InvSip
import com.example.data.model.InvTxn
import kotlinx.coroutines.flow.Flow

/** Investments: holdings, their purchases and sales, and monthly SIPs. */
@Dao
interface InvestDao {
    @Query("SELECT * FROM inv_holdings ORDER BY name COLLATE NOCASE")
    fun holdings(): Flow<List<InvHolding>>
    @Query("SELECT * FROM inv_holdings")
    suspend fun holdingsOnce(): List<InvHolding>
    @Query("SELECT * FROM inv_holdings WHERE syncId = :syncId LIMIT 1")
    suspend fun holdingBySyncId(syncId: String): InvHolding?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHolding(h: InvHolding)
    @Query("DELETE FROM inv_holdings WHERE id = :id")
    suspend fun deleteHoldingById(id: Int)
    @Query("DELETE FROM inv_holdings")
    suspend fun clearHoldings()

    @Query("SELECT * FROM inv_txns ORDER BY date DESC, id DESC")
    fun txns(): Flow<List<InvTxn>>
    @Query("SELECT * FROM inv_txns")
    suspend fun txnsOnce(): List<InvTxn>
    @Query("SELECT * FROM inv_txns WHERE syncId = :syncId LIMIT 1")
    suspend fun txnBySyncId(syncId: String): InvTxn?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTxn(t: InvTxn)
    @Query("DELETE FROM inv_txns WHERE id = :id")
    suspend fun deleteTxnById(id: Int)
    @Query("DELETE FROM inv_txns")
    suspend fun clearTxns()

    @Query("SELECT * FROM inv_sips ORDER BY day, id")
    fun sips(): Flow<List<InvSip>>
    @Query("SELECT * FROM inv_sips")
    suspend fun sipsOnce(): List<InvSip>
    @Query("SELECT * FROM inv_sips WHERE syncId = :syncId LIMIT 1")
    suspend fun sipBySyncId(syncId: String): InvSip?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSip(s: InvSip)
    @Query("DELETE FROM inv_sips WHERE id = :id")
    suspend fun deleteSipById(id: Int)
    @Query("DELETE FROM inv_sips")
    suspend fun clearSips()
}
