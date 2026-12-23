package com.samur005.youtubex.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String,
    val durationText: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long
)
