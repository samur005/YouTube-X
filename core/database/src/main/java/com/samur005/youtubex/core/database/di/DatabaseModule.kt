package com.samur005.youtubex.core.database.di

import android.content.Context
import androidx.room.Room
import com.samur005.youtubex.core.database.YouTubeXDatabase
import com.samur005.youtubex.core.database.dao.DownloadDao
import com.samur005.youtubex.core.database.dao.SearchHistoryDao
import com.samur005.youtubex.core.database.dao.WatchHistoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): YouTubeXDatabase {
        return Room.databaseBuilder(
            context,
            YouTubeXDatabase::class.java,
            "youtubex.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideDownloadDao(db: YouTubeXDatabase): DownloadDao = db.downloadDao()

    @Provides
    fun provideWatchHistoryDao(db: YouTubeXDatabase): WatchHistoryDao = db.watchHistoryDao()

    @Provides
    fun provideSearchHistoryDao(db: YouTubeXDatabase): SearchHistoryDao = db.searchHistoryDao()
}
