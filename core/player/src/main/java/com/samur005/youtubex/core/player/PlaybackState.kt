package com.samur005.youtubex.core.player

import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.model.VideoStreamOption

data class NowPlayingState(
    val videoId: String = "",
    val title: String = "",
    val channelName: String = "",
    val thumbnailUrl: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isAudioOnly: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val selectedQualityLabel: String = "Авто",
    val isLocalOffline: Boolean = false,
    val videoDetails: VideoDetails? = null,
    val selectedStream: VideoStreamOption? = null,
    val errorMessage: String? = null
) {
    val hasActiveMedia: Boolean
        get() = videoId.isNotBlank() || title.isNotBlank()
}
