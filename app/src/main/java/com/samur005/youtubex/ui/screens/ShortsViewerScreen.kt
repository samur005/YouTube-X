package com.samur005.youtubex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy
import com.samur005.youtubex.core.innertube.web.ShortsRouting
import com.samur005.youtubex.core.innertube.web.VideoFailureKind
import com.samur005.youtubex.ui.MainViewModel
import com.samur005.youtubex.ui.ShortsViewerState
import kotlinx.coroutines.launch

private fun realChannel(name: String?): String = name?.takeIf { it.isNotBlank() && it != "Shorts" }.orEmpty()

/** Полноэкранная листалка Shorts: один Short на экран, свайп вверх — следующий, вниз — предыдущий. */
@Composable
fun ShortsViewerScreen(
    viewModel: MainViewModel,
    state: ShortsViewerState,
    onSignIn: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when {
            state.nativeFailedBotCheck -> Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "YouTube просит войти в аккаунт при просмотре с этого IP-адреса. Войдите в свой аккаунт, и Shorts откроются снова.",
                    color = Color.White
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onSignIn) { Text("Войти в аккаунт") }
            }
            state.webMode -> WebShortsPager(viewModel, state)
            else -> NativeShortsPager(viewModel, state)
        }
        IconButton(
            onClick = { viewModel.closeShortsViewer() },
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(4.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
        }
    }
}

@Composable
private fun WebShortsPager(viewModel: MainViewModel, state: ShortsViewerState) {
    val controller = viewModel.shortsWebPlayer
    var index by remember { mutableStateOf(0) }
    val currentId = state.queue.getOrElse(index) { state.queue.first() }
    LaunchedEffect(Unit) {
        com.samur005.youtubex.web.WebSessionManager.restoreCookiesIfMissing(viewModel.storedCookiesForWebView())
    }
    LaunchedEffect(currentId) {
        if (index == 0) controller.open(currentId) else controller.openReplacing(currentId)
    }
    DisposableEffect(Unit) { onDispose { controller.close() } }

    Box(modifier = Modifier.fillMaxSize()) {
    // WebView на весь экран. Наши контейнеры не перехватывают вертикальные жесты,
    // поэтому свайпы получает сама страница YouTube.
    WebPlayerSurface(controller = controller, modifier = Modifier.fillMaxSize())

    // Запасной способ листать, если свайп внутри страницы не сработает: наши кнопки
    // открывают следующий/предыдущий Short в том же WebView.
    Column(
        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (index > 0) {
            IconButton(onClick = { index-- }, modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Предыдущий Short", tint = Color.White)
            }
        }
        if (index < state.queue.size - 1) {
            IconButton(onClick = { index++ }, modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Следующий Short", tint = Color.White)
            }
        }
    }
    LaunchedEffect(index, state.queue.size) {
        if (ShortsRouting.shouldLoadMore(index, state.queue.size)) {
            viewModel.appendShorts(viewModel.loadMoreShortsFeed())
        }
    }
    Text(
        "Shorts в веб-режиме: если свайп на странице не работает, листайте кнопками справа.",
        color = Color.White.copy(alpha = 0.8f),
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
    )
}
    }

@Composable
private fun NativeShortsPager(viewModel: MainViewModel, state: ShortsViewerState) {
    val pagerState = rememberPagerState(initialPage = 0) { state.queue.size }
    val player = viewModel.playerController.exoPlayer
    var paused by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf<VideoDetails?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState, state.queue) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val id = state.queue.getOrNull(page) ?: return@collect
            paused = false
            loading = true
            error = null
            details = null
            player.stop()
            player.clearMediaItems()
            try {
                val d = viewModel.loadShortDetails(id)
                if (pagerState.settledPage != page) return@collect
                details = d
                viewModel.updateShortMeta(id, d.title, d.channelName)
                viewModel.playerController.playVideo(details = d, preferredMaxHeight = 1920, audioOnly = false)
                player.repeatMode = Player.REPEAT_MODE_ONE
                loading = false
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (viewModel.shortsBotCheckKind(t) == VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT) {
                    viewModel.shortsMarkBotCheck(viewModel.isSignedInNow())
                } else {
                    error = "Не удалось загрузить Short"
                    loading = false
                }
            }
            if (ShortsRouting.shouldLoadMore(page, state.queue.size)) {
                viewModel.appendShorts(viewModel.loadMoreShortsFeed())
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player.repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
        val id = state.queue[page]
        val item = state.items[id]
        val isCurrent = pagerState.settledPage == page
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable {
                    if (isCurrent) {
                        if (player.isPlaying) player.pause() else player.play()
                        paused = !player.isPlaying
                    }
                }
        ) {
            if (isCurrent) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize()
                )
                if (loading) CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                if (paused) Icon(Icons.Default.PlayArrow, contentDescription = "Пауза", tint = Color.White, modifier = Modifier.align(Alignment.Center).size(64.dp))
                error?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center)) }
            }
            val title = if (isCurrent && details != null) details!!.title else item?.title.orEmpty()
            val channel = realChannel(if (isCurrent && details != null) details!!.channelName else item?.channelName)
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 80.dp, bottom = 28.dp)) {
                if (channel.isNotBlank()) Text("@$channel", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                if (title.isNotBlank()) Text(title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.ThumbUp, contentDescription = "Нравится", tint = Color.White)
                Text(if (isCurrent) details?.likeCountText.orEmpty() else "", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(14.dp))
                Icon(Icons.Default.ThumbDown, contentDescription = "Не нравится", tint = Color.White)
            }
        }
    }
    // scope reserved for future programmatic paging
    scope.let { }
}
