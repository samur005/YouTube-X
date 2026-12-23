package com.samur005.youtubex.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.samur005.youtubex.core.innertube.vanced.SponsorSegment
import com.samur005.youtubex.core.innertube.vanced.formatCompactCount
import com.samur005.youtubex.ui.SponsorSkipNotice
import com.samur005.youtubex.ui.player.GesturePlayerView
import kotlinx.coroutines.delay
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.model.VideoItem
import com.samur005.youtubex.core.innertube.model.VideoStreamOption
import com.samur005.youtubex.core.player.NowPlayingState
import com.samur005.youtubex.core.ui.components.ChannelAvatar
import com.samur005.youtubex.core.ui.components.CompactVideoRow

@Composable
fun WatchScreen(
    exoPlayer: ExoPlayer,
    state: NowPlayingState,
    isLoadingVideo: Boolean,
    onCollapse: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onSelectQuality: (VideoStreamOption) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onOpenDownloadSheet: (VideoDetails) -> Unit,
    onRelatedVideoClick: (VideoItem) -> Unit,
    gesturesEnabled: Boolean = true,
    onSeekBy: (Long) -> Unit = {},
    onTemporarySpeed: (Float?) -> Unit = {},
    currentSpeed: Float = 1.0f,
    sponsorSegments: List<SponsorSegment> = emptyList(),
    sponsorSkipNotice: SponsorSkipNotice? = null,
    onUndoSponsorSkip: () -> Unit = {},
    showDislikes: Boolean = true,
    dislikeCount: Long? = null,
    loadError: com.samur005.youtubex.ui.VideoLoadError? = null,
    onRetryLoad: () -> Unit = {},
    webPlayer: com.samur005.youtubex.web.WebPlayerController? = null,
    onRetryNative: () -> Unit = {},
    onSignInForVideo: () -> Unit = {},
    onWebPlayerNotice: (String) -> Unit = {}
) {
    var isFullscreen by remember { mutableStateOf(false) }
    var showDescription by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }

    val details = state.videoDetails
    val context = LocalContext.current

    // ---- Жесты плеера ----
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var brightnessIndicator by remember { mutableStateOf<Float?>(null) }
    var volumeIndicator by remember { mutableStateOf<Float?>(null) }
    var speedBoostActive by remember { mutableStateOf(false) }
    var seekHint by remember { mutableStateOf<Boolean?>(null) }
    var seekHintTick by remember { mutableStateOf(0) }
    var brightnessValue by remember { mutableFloatStateOf(-1f) }
    var volumeValue by remember { mutableFloatStateOf(0f) }
    val speedBeforeBoost = remember { mutableFloatStateOf(1.0f) }
    val currentSpeedRef = androidx.compose.runtime.rememberUpdatedState(currentSpeed)
    val onTemporarySpeedRef = androidx.compose.runtime.rememberUpdatedState(onTemporarySpeed)
    val onSeekByRef = androidx.compose.runtime.rememberUpdatedState(onSeekBy)

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val activity = remember { context.findActivity() }

    fun applyBrightness(v: Float) {
        val window = activity?.window ?: return
        val lp = window.attributes
        lp.screenBrightness = v.coerceIn(0.01f, 1f)
        window.attributes = lp
    }

    val gestureListener = remember {
        object : GesturePlayerView.Listener {
            override fun onVerticalDragStart(leftSide: Boolean) {
                if (leftSide) {
                    val current = activity?.window?.attributes?.screenBrightness ?: -1f
                    brightnessValue = if (current < 0f) {
                        runCatching {
                            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                        }.getOrDefault(0.5f)
                    } else current
                    brightnessIndicator = brightnessValue
                } else {
                    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    volumeValue = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                    volumeIndicator = volumeValue
                }
            }

            override fun onVerticalDrag(deltaFraction: Float, leftSide: Boolean) {
                // полный свайп по высоте плеера ~= 150% диапазона
                val delta = deltaFraction * 1.5f
                if (leftSide) {
                    brightnessValue = (brightnessValue + delta).coerceIn(0.01f, 1f)
                    applyBrightness(brightnessValue)
                    brightnessIndicator = brightnessValue
                } else {
                    volumeValue = (volumeValue + delta).coerceIn(0f, 1f)
                    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (volumeValue * max).toInt().coerceIn(0, max),
                        0
                    )
                    volumeIndicator = volumeValue
                }
            }

            override fun onVerticalDragEnd() {
                brightnessIndicator = null
                volumeIndicator = null
            }

            override fun onLongPressStart() {
                speedBeforeBoost.floatValue = currentSpeedRef.value
                onTemporarySpeedRef.value(2.0f)
                speedBoostActive = true
            }

            override fun onLongPressEnd() {
                if (speedBoostActive) {
                    onTemporarySpeedRef.value(speedBeforeBoost.floatValue)
                    speedBoostActive = false
                }
            }

            override fun onDoubleTapSeek(forward: Boolean) {
                onSeekByRef.value(if (forward) 10_000L else -10_000L)
                seekHint = forward
                seekHintTick++
            }
        }
    }

    LaunchedEffect(seekHintTick) {
        if (seekHintTick > 0) {
            delay(700)
            seekHint = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (speedBoostActive) onTemporarySpeed(speedBeforeBoost.floatValue)
            // вернуть системную яркость
            activity?.window?.let { w ->
                val lp = w.attributes
                if (lp.screenBrightness >= 0f) {
                    lp.screenBrightness = -1f
                    w.attributes = lp
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .let { if (!isFullscreen) it.statusBarsPadding() else it }
    ) {
        // Video Player Surface
        if (webPlayer != null && !isFullscreen) {
            WebPlayerTopBar(onCollapse = onCollapse, onRetryNative = onRetryNative)
        }
        Box(
            modifier = if (isFullscreen || webPlayer != null) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            }
        ) {
            if (webPlayer != null) {
                WebPlayerSurface(controller = webPlayer)
            } else if (state.isAudioOnly) {
                AsyncImage(
                    model = state.thumbnailUrl,
                    contentDescription = state.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Режим «Только аудио» (фоновая музыка)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        GesturePlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            keepScreenOn = true
                            playerViewRef = this
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                        view.gesturesEnabled = gesturesEnabled
                        view.listener = gestureListener
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (webPlayer == null && loadError == null && (isLoadingVideo || state.isBuffering)) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Ошибка показывается один раз — в карточке под видео (VideoLoadErrorDetails).

            // Маркеры сегментов SponsorBlock на полосе прогресса
            if (sponsorSegments.isNotEmpty() && !state.isAudioOnly) {
                SponsorSegmentMarkers(
                    playerView = playerViewRef,
                    segments = sponsorSegments,
                    durationMs = state.durationMs,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Индикаторы жестов
            brightnessIndicator?.let { v ->
                GestureIndicatorPill(
                    icon = Icons.Default.Brightness6,
                    fraction = v,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp)
                )
            }
            volumeIndicator?.let { v ->
                GestureIndicatorPill(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    fraction = v,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)
                )
            }
            if (speedBoostActive) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("2x", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            seekHint?.let { forward ->
                Row(
                    modifier = Modifier
                        .align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 32.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        if (forward) Icons.Default.FastForward else Icons.Default.FastRewind,
                        contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)
                    )
                    Text(if (forward) "+10 с" else "-10 с", color = Color.White, fontSize = 13.sp)
                }
            }

            // SponsorBlock: уведомление о пропуске
            sponsorSkipNotice?.let { notice ->
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(notice.segment.category.colorArgb.toInt()))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Пропущена вставка: ${notice.segment.category.shortLabel}",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    TextButton(onClick = onUndoSponsorSkip) {
                        Text("Вернуть", color = Color(0xFF3EA6FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            if (webPlayer == null) IconButton(
                onClick = onCollapse,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Свернуть в мини-плеер",
                    tint = Color.White
                )
            }

            if (webPlayer == null) IconButton(
                onClick = { isFullscreen = !isFullscreen },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = "Полноэкранный режим",
                    tint = Color.White
                )
            }
        }

        if (isFullscreen || webPlayer != null) return@Column

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = state.title.ifBlank { if (isLoadingVideo) "Загрузка..." else "Видео" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val meta = listOfNotNull(
                        details?.viewCountText?.takeIf { it.isNotBlank() },
                        details?.uploadDateText?.takeIf { it.isNotBlank() },
                        state.selectedQualityLabel
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { showDescription = !showDescription }
                        )
                    }
                    if (webPlayer != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        WebPlayerNotice(onRetryNative = onRetryNative)
                    }
                    if (loadError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        VideoLoadErrorDetails(error = loadError, onRetry = onRetryLoad, onSignIn = onSignInForVideo)
                    } else state.errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Channel Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChannelAvatar(
                        url = details?.channelAvatarUrl,
                        name = state.channelName,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.channelName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!details?.subscriberCountText.isNullOrBlank()) {
                            Text(
                                text = details!!.subscriberCountText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Like / Dislike (Return YouTube Dislike)
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WatchActionPill(
                        icon = Icons.Default.ThumbUp,
                        label = details?.likeCountText?.takeIf { it.isNotBlank() } ?: "Нравится",
                        onClick = {}
                    )
                    WatchActionPill(
                        icon = Icons.Default.ThumbDown,
                        label = if (showDislikes && dislikeCount != null) formatCompactCount(dislikeCount) else "Не нравится",
                        onClick = {}
                    )
                }
            }

            // Action Pills (Audio-only, Quality, Speed, Download)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (details != null) {
                        item {
                            WatchActionPill(
                                icon = Icons.Default.Download,
                                label = "Скачать",
                                highlighted = true,
                                onClick = { onOpenDownloadSheet(details) }
                            )
                        }
                        item {
                            WatchActionPill(
                                icon = Icons.Default.Audiotrack,
                                label = if (state.isAudioOnly) "Видео" else "Только аудио",
                                highlighted = state.isAudioOnly,
                                onClick = onToggleAudioOnly
                            )
                        }
                        item {
                            WatchActionPill(
                                icon = Icons.Default.HighQuality,
                                label = state.selectedQualityLabel,
                                onClick = { showQualityDialog = true }
                            )
                        }
                    }
                    item {
                        WatchActionPill(
                            icon = Icons.Default.Speed,
                            label = "${state.playbackSpeed}x",
                            onClick = { showSpeedDialog = true }
                        )
                    }
                }
            }

            // Collapsible Description
            if (details != null && details.description.isNotBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { showDescription = !showDescription }
                            .padding(12.dp)
                    ) {
                        Text(
                            text = if (showDescription) "Описание (свернуть)" else "Описание (развернуть)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = details.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (showDescription) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Comments
            if (details != null && details.comments.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Комментарии (${details.comments.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                items(details.comments.take(10), key = { it.id }) { comment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChannelAvatar(url = comment.authorAvatarUrl, name = comment.author, size = 28.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${comment.author} • ${comment.publishedText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = comment.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                item {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }

            // Related Videos
            if (details != null && details.relatedVideos.isNotEmpty()) {
                item {
                    Text(
                        text = "Рекомендации",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                items(details.relatedVideos, key = { it.id }) { rel ->
                    CompactVideoRow(
                        title = rel.title,
                        channelName = rel.channelName,
                        thumbnailUrl = rel.thumbnailUrl,
                        durationText = rel.durationText,
                        metadataText = rel.metadataText,
                        onClick = { onRelatedVideoClick(rel) }
                    )
                }
            }
        }
    }

    // Quality Picker Dialog
    if (showQualityDialog && details != null) {
        val streams = (details.muxedStreams + details.videoOnlyStreams.filter {
            it.mimeType.contains("mp4", ignoreCase = true)
        }).distinctBy { "${it.resolution}_${it.fps}" }.sortedByDescending { it.height }

        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Качество видео") },
            text = {
                Column {
                    streams.forEach { s ->
                        TextButton(
                            onClick = {
                                showQualityDialog = false
                                onSelectQuality(s)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(s.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) { Text("Закрыть") }
            }
        )
    }

    // Speed Picker Dialog
    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Скорость воспроизведения") },
            text = {
                Column {
                    speeds.forEach { sp ->
                        TextButton(
                            onClick = {
                                showSpeedDialog = false
                                onSelectSpeed(sp)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${sp}x")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Закрыть") }
            }
        )
    }
}

@Composable
private fun WatchActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (highlighted) MaterialTheme.colorScheme.inverseSurface
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) MaterialTheme.colorScheme.inverseOnSurface
            else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = if (highlighted) MaterialTheme.colorScheme.inverseOnSurface
            else MaterialTheme.colorScheme.onBackground
        )
    }
}
fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
private fun GestureIndicatorPill(
    icon: ImageVector,
    fraction: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(90.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.3f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp * fraction.coerceIn(0f, 1f))
                    .background(Color.White)
            )
        }
        Text(
            text = "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%",
            color = Color.White,
            fontSize = 11.sp
        )
    }
}

/**
 * Рисует цветные маркеры сегментов SponsorBlock поверх полосы прогресса Media3
 * (exo_progress), когда контролы плеера видимы.
 */
@Composable
private fun SponsorSegmentMarkers(
    playerView: PlayerView?,
    segments: List<SponsorSegment>,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    if (playerView == null || durationMs <= 0L) return
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(playerView) {
        while (true) {
            delay(200)
            tick++
        }
    }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION") tick
        val bar = playerView.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_progress) ?: return@Canvas
        if (!bar.isShown || bar.width == 0) return@Canvas
        val barLoc = IntArray(2)
        val parentLoc = IntArray(2)
        bar.getLocationInWindow(barLoc)
        playerView.getLocationInWindow(parentLoc)
        val left = (barLoc[0] - parentLoc[0] + bar.paddingLeft).toFloat()
        val right = (barLoc[0] - parentLoc[0] + bar.width - bar.paddingRight).toFloat()
        val trackWidth = right - left
        if (trackWidth <= 0f) return@Canvas
        val centerY = (barLoc[1] - parentLoc[1] + bar.height / 2f)
        val halfH = 1.5.dp.toPx()
        segments.forEach { seg ->
            val s = (seg.startMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val e = (seg.endMs.toFloat() / durationMs).coerceIn(0f, 1f)
            if (e <= s) return@forEach
            val x1 = left + trackWidth * s
            val w = (trackWidth * (e - s)).coerceAtLeast(2.dp.toPx())
            drawRect(
                color = Color(seg.category.colorArgb.toInt()),
                topLeft = androidx.compose.ui.geometry.Offset(x1, centerY - halfH),
                size = androidx.compose.ui.geometry.Size(w.coerceAtMost(right - x1), halfH * 2)
            )
        }
    }
}


/** Панель ошибки поверх видео: причина и «Повторить». */
@Composable
private fun VideoLoadErrorPanel(
    error: com.samur005.youtubex.ui.VideoLoadError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Не удалось загрузить видео",
            color = Color.White,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = error.message,
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        androidx.compose.material3.Button(onClick = onRetry) {
            Text("Повторить")
        }
    }
}

/** Подробности ошибки под заголовком: причина, «Повторить» и «Скопировать диагностику». */
@Composable
private fun VideoLoadErrorDetails(
    error: com.samur005.youtubex.ui.VideoLoadError,
    onRetry: () -> Unit,
    onSignIn: () -> Unit = {}
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp)
    ) {
        Text(
            text = error.message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (error.needsSignIn) {
            SignInRequiredActions(onSignIn = onSignIn, onRetry = onRetry)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!error.needsSignIn) TextButton(onClick = onRetry) { Text("Повторить") }
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("YouTube X диагностика", error.diagnostics))
                copied = true
            }) { Text(if (copied) "Скопировано" else "Скопировать диагностику") }
        }
    }
}


/** Тонкая панель над страницей YouTube в веб-режиме. */
@Composable
private fun WebPlayerTopBar(onCollapse: () -> Unit, onRetryNative: () -> Unit) {
    var showLimits by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Свернуть",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Веб-плеер YouTube · ограничения",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable { showLimits = !showLimits }.padding(vertical = 8.dp)
            )
            TextButton(onClick = onRetryNative) { Text("Обычный плеер", maxLines = 1) }
        }
        if (showLimits) {
            Text(
                text = "YouTube потребовал вход или проверку для обычного плеера, поэтому открыта страница YouTube с вашим входом. " +
                    "Недоступны: фоновое воспроизведение, скачивание, SponsorBlock, выбор качества и скорости в приложении, жесты. " +
                    "Качество и скорость можно менять в плеере YouTube. Рекламу YouTube страница может показывать.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
        }
    }
}
