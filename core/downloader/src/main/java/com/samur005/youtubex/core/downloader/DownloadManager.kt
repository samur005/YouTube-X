package com.samur005.youtubex.core.downloader

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.samur005.youtubex.core.database.dao.DownloadDao
import com.samur005.youtubex.core.database.entity.DownloadEntity
import com.samur005.youtubex.core.database.entity.DownloadStatus
import com.samur005.youtubex.core.innertube.model.AudioStreamOption
import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.model.VideoStreamOption
import com.samur005.youtubex.core.innertube.newpipe.StreamExtractorService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao
) {
    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    suspend fun enqueueVideoDownload(
        details: VideoDetails,
        stream: VideoStreamOption,
        exportToMediaStore: Boolean
    ): String {
        val downloadId = UUID.randomUUID().toString()
        val audioUrl = if (stream.isVideoOnly) details.bestAudioForMp4()?.url else null

        val entity = DownloadEntity(
            id = downloadId,
            videoId = details.id,
            title = details.title,
            author = details.channelName,
            thumbnailUrl = details.thumbnailUrl,
            durationText = StreamExtractorService.formatDuration(details.durationSeconds),
            qualityLabel = stream.label,
            isAudioOnly = false,
            mimeType = "video/mp4",
            status = DownloadStatus.QUEUED,
            progress = 0,
            totalBytes = 0L,
            downloadedBytes = 0L,
            filePath = null,
            mediaStoreUri = null,
            errorMessage = null,
            createdAt = System.currentTimeMillis()
        )
        downloadDao.upsert(entity)

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_DOWNLOAD_ID to downloadId,
                    DownloadWorker.KEY_TITLE to details.title,
                    DownloadWorker.KEY_PRIMARY_URL to stream.url,
                    DownloadWorker.KEY_AUDIO_URL to audioUrl,
                    DownloadWorker.KEY_IS_AUDIO_ONLY to false,
                    DownloadWorker.KEY_FILE_EXT to "mp4",
                    DownloadWorker.KEY_MIME_TYPE to "video/mp4",
                    DownloadWorker.KEY_EXPORT_MEDIASTORE to exportToMediaStore
                )
            )
            .addTag(downloadId)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork("dl_$downloadId", ExistingWorkPolicy.REPLACE, request)

        return downloadId
    }

    suspend fun enqueueAudioDownload(
        details: VideoDetails,
        audio: AudioStreamOption,
        exportToMediaStore: Boolean
    ): String {
        val downloadId = UUID.randomUUID().toString()
        val ext = audio.formatSuffix.ifBlank { "m4a" }
        val entity = DownloadEntity(
            id = downloadId,
            videoId = details.id,
            title = details.title,
            author = details.channelName,
            thumbnailUrl = details.thumbnailUrl,
            durationText = StreamExtractorService.formatDuration(details.durationSeconds),
            qualityLabel = audio.label,
            isAudioOnly = true,
            mimeType = audio.mimeType,
            status = DownloadStatus.QUEUED,
            progress = 0,
            totalBytes = 0L,
            downloadedBytes = 0L,
            filePath = null,
            mediaStoreUri = null,
            errorMessage = null,
            createdAt = System.currentTimeMillis()
        )
        downloadDao.upsert(entity)

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_DOWNLOAD_ID to downloadId,
                    DownloadWorker.KEY_TITLE to details.title,
                    DownloadWorker.KEY_PRIMARY_URL to audio.url,
                    DownloadWorker.KEY_IS_AUDIO_ONLY to true,
                    DownloadWorker.KEY_FILE_EXT to ext,
                    DownloadWorker.KEY_MIME_TYPE to audio.mimeType,
                    DownloadWorker.KEY_EXPORT_MEDIASTORE to exportToMediaStore
                )
            )
            .addTag(downloadId)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork("dl_$downloadId", ExistingWorkPolicy.REPLACE, request)

        return downloadId
    }

    suspend fun cancelDownload(downloadId: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag(downloadId)
        downloadDao.updateStatus(downloadId, DownloadStatus.CANCELLED)
    }

    suspend fun deleteDownload(entity: DownloadEntity) {
        WorkManager.getInstance(context).cancelAllWorkByTag(entity.id)
        entity.filePath?.let { path ->
            runCatching { File(path).delete() }
        }
        downloadDao.deleteById(entity.id)
    }
}
