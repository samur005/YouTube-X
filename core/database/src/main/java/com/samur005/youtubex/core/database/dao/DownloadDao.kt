package com.samur005.youtubex.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.samur005.youtubex.core.database.entity.DownloadEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, progress = :progress, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long,
        errorMessage: String? = null
    )

    @Query("UPDATE downloads SET status = :status, progress = 100, filePath = :filePath, mediaStoreUri = :mediaStoreUri, errorMessage = NULL WHERE id = :id")
    suspend fun markCompleted(
        id: String,
        status: String,
        filePath: String,
        mediaStoreUri: String?
    )

    @Query("UPDATE downloads SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, errorMessage: String? = null)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}
