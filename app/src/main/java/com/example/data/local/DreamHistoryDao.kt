package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DreamHistoryDao {
    @Query("SELECT * FROM saved_dreams ORDER BY timestamp DESC")
    fun getAllDreams(): Flow<List<DreamHistoryEntity>>

    @Query("SELECT * FROM saved_dreams ORDER BY timestamp DESC")
    suspend fun getAllDreamsOnce(): List<DreamHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDream(dream: DreamHistoryEntity): Long

    @Query(
        "UPDATE saved_dreams SET cloudStoryId = :cloudStoryId, userId = :userId, syncStatus = :syncStatus WHERE id = :id"
    )
    suspend fun markDreamSynced(
        id: Long,
        cloudStoryId: String,
        userId: String,
        syncStatus: String,
    )

    @Query("SELECT * FROM saved_dreams WHERE cloudStoryId = :cloudStoryId LIMIT 1")
    suspend fun findByCloudStoryId(cloudStoryId: String): DreamHistoryEntity?

    @Query("DELETE FROM saved_dreams WHERE id = :id")
    suspend fun deleteDreamById(id: Long)

    @Query("DELETE FROM saved_dreams WHERE cloudStoryId = :cloudStoryId")
    suspend fun deleteDreamByCloudId(cloudStoryId: String)

    @Query("DELETE FROM saved_dreams")
    suspend fun deleteAllDreams()
}
