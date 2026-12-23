package com.samur005.youtubex.core.downloader

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.samur005.youtubex.core.database.dao.DownloadDao
import com.samur005.youtubex.core.database.entity.DownloadStatus
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val downloadDao: DownloadDao,
    private val httpClient: YouTubeHttpClient
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: "YouTube X"
        val primaryUrl = inputData.getString(KEY_PRIMARY_URL) ?: return@withContext Result.failure()
        val audioUrl = inputData.getString(KEY_AUDIO_URL)
        val isAudioOnly = inputData.getBoolean(KEY_IS_AUDIO_ONLY, false)
        val fileExt = inputData.getString(KEY_FILE_EXT) ?: if (isAudioOnly) "m4a" else "mp4"
        val mimeType = inputData.getString(KEY_MIME_TYPE) ?: if (isAudioOnly) "audio/mp4" else "video/mp4"
        val exportToMediaStore = inputData.getBoolean(KEY_EXPORT_MEDIASTORE, true)

        ensureChannel()
        setForeground(createForegroundInfo(downloadId.hashCode(), title, 0, false))

        val outDir = File(applicationContext.getExternalFilesDir(null), "downloads").apply { mkdirs() }
        val safeName = sanitizeFilename(title).take(60)
        val finalFile = File(outDir, "${safeName}_${downloadId.take(6)}.$fileExt")

        try {
            downloadDao.updateStatus(downloadId, DownloadStatus.DOWNLOADING)

            if (!isAudioOnly && !audioUrl.isNullOrBlank()) {
                val tempVideo = File(outDir, "${downloadId}_video.tmp")
                val tempAudio = File(outDir, "${downloadId}_audio.tmp")
                downloadFile(primaryUrl, tempVideo) { downloaded, total ->
                    val pct = if (total > 0) ((downloaded * 75) / total).toInt().coerceIn(0, 75) else 0
                    reportProgress(downloadId, title, pct, downloaded, total)
                }
                downloadFile(audioUrl, tempAudio) { downloaded, total ->
                    val pct = 75 + if (total > 0) ((downloaded * 20) / total).toInt().coerceIn(0, 20) else 0
                    reportProgress(downloadId, title, pct, downloaded, total)
                }
                downloadDao.updateStatus(downloadId, DownloadStatus.MUXING)
                setForeground(createForegroundInfo(downloadId.hashCode(), "Объединение: $title", 96, true))
                Mp4MediaMuxer.mux(tempVideo, tempAudio, finalFile)
                tempVideo.delete()
                tempAudio.delete()
            } else {
                val tempFile = File(outDir, "${downloadId}_single.tmp")
                downloadFile(primaryUrl, tempFile) { downloaded, total ->
                    val pct = if (total > 0) ((downloaded * 98) / total).toInt().coerceIn(0, 98) else 0
                    reportProgress(downloadId, title, pct, downloaded, total)
                }
                if (finalFile.exists()) finalFile.delete()
                tempFile.renameTo(finalFile)
            }

            val exportedUri = if (exportToMediaStore) {
                MediaStoreExporter.exportToPublicMediaStore(
                    context = applicationContext,
                    sourceFile = finalFile,
                    displayName = "$safeName.$fileExt",
                    mimeType = mimeType,
                    isAudioOnly = isAudioOnly
                )?.toString()
            } else null

            downloadDao.markCompleted(
                id = downloadId,
                status = DownloadStatus.COMPLETED,
                filePath = finalFile.absolutePath,
                mediaStoreUri = exportedUri
            )
            Result.success()
        } catch (ce: CancellationException) {
            downloadDao.updateStatus(downloadId, DownloadStatus.PAUSED)
            throw ce
        } catch (t: Throwable) {
            downloadDao.updateStatus(downloadId, DownloadStatus.FAILED, t.localizedMessage ?: "Ошибка загрузки")
            Result.failure()
        }
    }

    private suspend fun downloadFile(
        url: String,
        target: File,
        onProgress: suspend (Long, Long) -> Unit
    ) {
        val existingBytes = if (target.exists()) target.length() else 0L
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", YouTubeHttpClient.DESKTOP_USER_AGENT)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        httpClient.client().newCall(reqBuilder.build()).execute().use { resp ->
            val isPartial = resp.code == 206
            if (!resp.isSuccessful && !isPartial) {
                error("HTTP ${resp.code}")
            }
            val body = resp.body ?: error("Пустой ответ сервера")
            val contentLength = body.contentLength()
            val total = if (isPartial && contentLength > 0) existingBytes + contentLength else contentLength
            var downloaded = if (isPartial) existingBytes else 0L

            FileOutputStream(target, isPartial).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        if (isStopped) throw CancellationException("Download stopped")
                        val read = input.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 400L) {
                            lastReport = now
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            onProgress(downloaded, total)
        }
    }

    private suspend fun reportProgress(
        downloadId: String,
        title: String,
        percent: Int,
        downloaded: Long,
        total: Long
    ) {
        downloadDao.updateProgress(
            id = downloadId,
            status = DownloadStatus.DOWNLOADING,
            progress = percent,
            downloadedBytes = downloaded,
            totalBytes = total
        )
        setForeground(createForegroundInfo(downloadId.hashCode(), title, percent, false))
    }

    private fun createForegroundInfo(
        notificationId: Int,
        title: String,
        progress: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("YouTube X — Загрузка")
            .setContentText(title)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun ensureChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Загрузки YouTube X",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun sanitizeFilename(name: String): String =
        name.replace(Regex("[^a-zA-Z0-9а-яА-ЯёЁ _-]"), "_").trim().ifBlank { "video" }

    companion object {
        const val CHANNEL_ID = "youtubex_downloads"
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_TITLE = "title"
        const val KEY_PRIMARY_URL = "primary_url"
        const val KEY_AUDIO_URL = "audio_url"
        const val KEY_IS_AUDIO_ONLY = "is_audio_only"
        const val KEY_FILE_EXT = "file_ext"
        const val KEY_MIME_TYPE = "mime_type"
        const val KEY_EXPORT_MEDIASTORE = "export_mediastore"
    }
}
