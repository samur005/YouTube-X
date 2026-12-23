package com.samur005.youtubex.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val MUXING = "MUXING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val videoId: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String,
    val durationText: String,
    val qualityLabel: String,
    val isAudioOnly: Boolean,
    val mimeType: String,
    val status: String,
    val progress: Int,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val filePath: String?,
    val mediaStoreUri: String?,
    val errorMessage: String?,
    val createdAt: Long
)
