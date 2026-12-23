package com.samur005.youtubex.core.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.samur005.youtubex.core.database.dao.WatchHistoryDao
import com.samur005.youtubex.core.database.entity.WatchHistoryEntity
import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.model.VideoStreamOption
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import com.samur005.youtubex.core.innertube.newpipe.StreamExtractorService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    val exoPlayer: ExoPlayer,
    private val httpClient: YouTubeHttpClient,
    private val watchHistoryDao: WatchHistoryDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    @Volatile
    var backgroundPlaybackEnabled: Boolean = true

    /** Первый кадр текущего видео уже отрисован. */
    @Volatile
    var hasStartedRendering: Boolean = false
        private set

    /** HTTP-код ответа сервера потоков из последней ошибки плеера, если он известен. */
    @Volatile
    var lastPlaybackHttpCode: Int? = null
        private set

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onRenderedFirstFrame() {
                hasStartedRendering = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                lastPlaybackHttpCode = httpCodeOf(error)
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: "Ошибка воспроизведения"
                    )
                }
            }
        })

        scope.launch {
            while (isActive) {
                if (_state.value.hasActiveMedia) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.coerceAtLeast(0L)
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(500L)
            }
        }
    }

    private fun httpCodeOf(error: PlaybackException): Int? {
        var c: Throwable? = error
        var depth = 0
        while (c != null && depth < 10) {
            if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) return c.responseCode
            c = c.cause
            depth++
        }
        return null
    }

    /** Добавляет комментарии, загруженные отдельно после начала воспроизведения. */
    fun attachComments(videoId: String, comments: List<com.samur005.youtubex.core.innertube.model.CommentItem>) {
        _state.update {
            val d = it.videoDetails
            if (it.videoId == videoId && d != null) it.copy(videoDetails = d.copy(comments = comments)) else it
        }
    }

    /** Показывает название и канал из карточки сразу при открытии, пока грузятся данные видео. */
    fun showPreview(videoId: String, title: String, channelName: String, thumbnailUrl: String) {
        hasStartedRendering = false
        lastPlaybackHttpCode = null
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _state.value = NowPlayingState(
            videoId = videoId,
            title = title,
            channelName = channelName,
            thumbnailUrl = thumbnailUrl,
            isBuffering = true,
            playbackSpeed = exoPlayer.playbackParameters.speed
        )
    }

    /** Ошибка загрузки/воспроизведения: показывается на странице видео, заголовок из карточки сохраняется. */
    fun setLoadError(videoId: String, message: String) {
        _state.update {
            if (it.videoId == videoId || it.videoId.isBlank()) {
                it.copy(isBuffering = false, isPlaying = false, errorMessage = message)
            } else it
        }
    }

    fun clearLoadError() {
        _state.update { if (it.errorMessage != null) it.copy(errorMessage = null) else it }
    }

    fun stopPlaybackKeepInfo() {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
    }

    @OptIn(UnstableApi::class)
    fun playVideo(
        details: VideoDetails,
        preferredMaxHeight: Int = 720,
        audioOnly: Boolean = false,
        resumePositionMs: Long = 0L
    ) {
        ensureServiceStarted()
        val chosenVideo: VideoStreamOption? = if (audioOnly) {
            null
        } else {
            val allStreams = (details.videoOnlyStreams + details.muxedStreams)
                .filter { it.mimeType.contains("mp4", ignoreCase = true) || !it.isVideoOnly }
            // preferredMaxHeight <= 0 означает «Авто» — выбираем максимальное доступное качество
            val maxHeight = if (preferredMaxHeight <= 0) Int.MAX_VALUE else preferredMaxHeight
            allStreams.filter { it.height in 1..maxHeight }.maxByOrNull { it.height }
                ?: details.muxedStreams.firstOrNull()
                ?: details.videoOnlyStreams.firstOrNull()
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(details.title)
            .setArtist(details.channelName)
            .setArtworkUri(Uri.parse(details.thumbnailUrl))
            .build()

        val dataSourceFactory = buildDataSourceFactory()

        val audioStream = details.bestAudioForMp4() ?: details.bestAudio()

        if (audioOnly && audioStream != null) {
            val mediaItem = MediaItem.Builder()
                .setUri(audioStream.url)
                .setMediaId(details.id)
                .setMediaMetadata(metadata)
                .build()
            val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            exoPlayer.setMediaSource(source)
        } else if (chosenVideo != null && chosenVideo.isVideoOnly && audioStream != null) {
            val videoItem = MediaItem.Builder()
                .setUri(chosenVideo.url)
                .setMediaId(details.id)
                .setMediaMetadata(metadata)
                .build()
            val audioItem = MediaItem.Builder()
                .setUri(audioStream.url)
                .build()
            val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(videoItem)
            val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(audioItem)
            exoPlayer.setMediaSource(MergingMediaSource(videoSource, audioSource))
        } else if (chosenVideo != null) {
            val mediaItem = MediaItem.Builder()
                .setUri(chosenVideo.url)
                .setMediaId(details.id)
                .setMediaMetadata(metadata)
                .build()
            val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            exoPlayer.setMediaSource(source)
        } else if (audioStream != null) {
            val mediaItem = MediaItem.Builder()
                .setUri(audioStream.url)
                .setMediaId(details.id)
                .setMediaMetadata(metadata)
                .build()
            val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            exoPlayer.setMediaSource(source)
        } else {
            _state.update { it.copy(errorMessage = "Нет доступных потоков для этого видео") }
            return
        }

        if (resumePositionMs > 0L) {
            exoPlayer.seekTo(resumePositionMs)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        _state.value = NowPlayingState(
            videoId = details.id,
            title = details.title,
            channelName = details.channelName,
            thumbnailUrl = details.thumbnailUrl,
            isPlaying = true,
            isBuffering = true,
            isAudioOnly = audioOnly,
            playbackSpeed = exoPlayer.playbackParameters.speed,
            selectedQualityLabel = if (audioOnly) "Только аудио" else (chosenVideo?.label ?: "Авто"),
            isLocalOffline = false,
            videoDetails = details,
            selectedStream = chosenVideo,
            errorMessage = null
        )

        scope.launch(Dispatchers.IO) {
            watchHistoryDao.upsert(
                WatchHistoryEntity(
                    videoId = details.id,
                    title = details.title,
                    author = details.channelName,
                    thumbnailUrl = details.thumbnailUrl,
                    durationText = StreamExtractorService.formatDuration(details.durationSeconds),
                    positionMs = resumePositionMs,
                    durationMs = details.durationSeconds * 1000L,
                    watchedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun playLocalFile(
        videoId: String,
        title: String,
        author: String,
        thumbnailUrl: String,
        filePath: String,
        isAudioOnly: Boolean
    ) {
        ensureServiceStarted()
        val file = File(filePath)
        if (!file.exists()) {
            _state.update { it.copy(errorMessage = "Файл не найден: $filePath") }
            return
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(author)
            .setArtworkUri(Uri.parse(thumbnailUrl))
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setMediaId(videoId)
            .setMediaMetadata(metadata)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        _state.value = NowPlayingState(
            videoId = videoId,
            title = title,
            channelName = author,
            thumbnailUrl = thumbnailUrl,
            isPlaying = true,
            isBuffering = false,
            isAudioOnly = isAudioOnly,
            playbackSpeed = exoPlayer.playbackParameters.speed,
            selectedQualityLabel = if (isAudioOnly) "Оффлайн аудио" else "Оффлайн видео",
            isLocalOffline = true,
            videoDetails = null,
            selectedStream = null,
            errorMessage = null
        )
    }

    fun selectQuality(stream: VideoStreamOption) {
        val details = _state.value.videoDetails ?: return
        val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        playVideo(
            details = details,
            preferredMaxHeight = stream.height,
            audioOnly = false,
            resumePositionMs = currentPos
        )
    }

    fun toggleAudioOnly() {
        val details = _state.value.videoDetails ?: return
        val nextAudioOnly = !_state.value.isAudioOnly
        val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        playVideo(
            details = details,
            preferredMaxHeight = _state.value.selectedStream?.height ?: 720,
            audioOnly = nextAudioOnly,
            resumePositionMs = currentPos
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(speed)
        _state.update { it.copy(playbackSpeed = speed) }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val duration = exoPlayer.duration
        var target = exoPlayer.currentPosition + deltaMs
        if (duration > 0) target = target.coerceAtMost(duration)
        exoPlayer.seekTo(target.coerceAtLeast(0L))
    }

    fun currentPositionMs(): Long = exoPlayer.currentPosition.coerceAtLeast(0L)

    /** Временно меняет скорость (удержание 2x), не трогая отображаемую выбранную скорость. */
    fun setTemporarySpeed(speed: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(speed)
    }

    fun onAppBackgrounded() {
        if (!backgroundPlaybackEnabled && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
        saveCurrentWatchPosition()
    }

    fun stopAndClear() {
        saveCurrentWatchPosition()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _state.value = NowPlayingState()
    }

    private fun saveCurrentWatchPosition() {
        val s = _state.value
        if (s.videoId.isBlank() || s.isLocalOffline) return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        scope.launch(Dispatchers.IO) {
            val existing = watchHistoryDao.getByVideoId(s.videoId)
            if (existing != null) {
                watchHistoryDao.upsert(
                    existing.copy(
                        positionMs = pos,
                        durationMs = if (dur > 0) dur else existing.durationMs,
                        watchedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildDataSourceFactory(): DefaultDataSource.Factory {
        val okHttpFactory = OkHttpDataSource.Factory { request ->
            httpClient.client().newCall(request)
        }.setUserAgent(YouTubeHttpClient.DESKTOP_USER_AGENT)
        return DefaultDataSource.Factory(context, okHttpFactory)
    }

    private fun ensureServiceStarted() {
        runCatching {
            val intent = Intent(context, PlaybackService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
