package com.samur005.youtubex.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.samur005.youtubex.core.database.dao.DownloadDao
import com.samur005.youtubex.core.database.dao.SearchHistoryDao
import com.samur005.youtubex.core.database.dao.WatchHistoryDao
import com.samur005.youtubex.core.database.entity.DownloadEntity
import com.samur005.youtubex.core.database.entity.SearchHistoryEntity
import com.samur005.youtubex.core.database.entity.WatchHistoryEntity

@Database(
    entities = [
        DownloadEntity::class,
        WatchHistoryEntity::class,
        SearchHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class YouTubeXDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun searchHistoryDao(): SearchHistoryDao
}
