package com.example.data.local

import androidx.room.*
import com.example.data.model.DeletedSyncItem

@Dao
interface DeletedSyncItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DeletedSyncItem)

    @Query("SELECT * FROM deleted_sync_items")
    suspend fun getAll(): List<DeletedSyncItem>

    @Query("DELETE FROM deleted_sync_items")
    suspend fun deleteAll()
    
    @Query("DELETE FROM deleted_sync_items WHERE syncId = :syncId")
    suspend fun deleteBySyncId(syncId: String)
}
