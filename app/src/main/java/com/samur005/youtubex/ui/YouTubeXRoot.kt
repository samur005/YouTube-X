package com.samur005.youtubex.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.samur005.youtubex.ui.components.DownloadQualitySheet
import com.samur005.youtubex.ui.components.MiniPlayerBar
import com.samur005.youtubex.ui.screens.HomeScreen
import com.samur005.youtubex.ui.screens.LoginWebViewScreen
import com.samur005.youtubex.ui.screens.SearchScreen
import com.samur005.youtubex.ui.screens.SettingsScreen
import com.samur005.youtubex.ui.screens.ShortsScreen
import com.samur005.youtubex.ui.screens.SubscriptionsScreen
import com.samur005.youtubex.ui.screens.WatchScreen
import com.samur005.youtubex.ui.screens.YouScreen

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Главная", Icons.Default.Home),
    SHORTS("Shorts", Icons.Default.VideoLibrary),
    SUBSCRIPTIONS("Подписки", Icons.Default.Subscriptions),
    YOU("Вы", Icons.Default.AccountCircle)
}

private enum class OverlayScreen {
    NONE,
    SEARCH,
    SETTINGS,
    LOGIN
}

@Composable
fun YouTubeXRoot(viewModel: MainViewModel) {
    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var overlay by remember { mutableStateOf(OverlayScreen.NONE) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val shorts by viewModel.shortsVideos.collectAsStateWithLifecycle()
    val shortsLoading by viewModel.shortsLoading.collectAsStateWithLifecycle()
    val shortsError by viewModel.shortsError.collectAsStateWithLifecycle()
    val subsState by viewModel.subsState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isPlayerExpanded by viewModel.isPlayerExpanded.collectAsStateWithLifecycle()
    val shortsViewer by viewModel.shortsViewer.collectAsStateWithLifecycle()
    val isLoadingVideo by viewModel.isLoadingVideo.collectAsStateWithLifecycle()
    val videoLoadError by viewModel.videoLoadError.collectAsStateWithLifecycle()
    val webPlayerVideoId by viewModel.webPlayerVideoId.collectAsStateWithLifecycle()
    val updateManager = viewModel.updateManager
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    val updatePrefs by updateManager.prefs.collectAsStateWithLifecycle()
    var updateDialogHidden by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val updateContext = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    // Не прерывать воспроизведение видео установкой обновления.
    androidx.compose.runtime.LaunchedEffect(nowPlaying.isPlaying, nowPlaying.isBuffering, nowPlaying.videoDetails) {
        val active = nowPlaying.isPlaying || (nowPlaying.isBuffering && nowPlaying.videoDetails != null)
        updateManager.playbackActive = active
        if (!active) updateManager.onPlaybackBecameIdle()
    }
    // Показ нового найденного обновления
    androidx.compose.runtime.LaunchedEffect(updateState) {
        if (updateState is com.samur005.youtubex.update.UpdateState.Available) updateDialogHidden = false
    }
    // Возврат из системного экрана разрешения на установку
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME &&
                updateManager.state.value is com.samur005.youtubex.update.UpdateState.NeedsInstallPermission &&
                updateManager.canInstallPackages()
            ) {
                updateManager.retryInstall()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    if (!updateDialogHidden) {
        com.samur005.youtubex.ui.screens.UpdateDialog(
            state = updateState,
            currentVersion = com.samur005.youtubex.BuildConfig.VERSION_NAME,
            onUpdate = { release, ignoreWifi -> updateManager.startUpdate(release, ignoreWifi) },
            onLater = { release -> updateManager.later(release) },
            onSkip = { release -> updateManager.skip(release) },
            onDismiss = {
                if (updateState is com.samur005.youtubex.update.UpdateState.Available) {
                    (updateState as com.samur005.youtubex.update.UpdateState.Available).release.let { updateManager.later(it) }
                } else updateManager.dismiss()
            },
            onOpenInstallPermission = {
                runCatching { updateContext.startActivity(updateManager.installPermissionIntent()) }
            },
            onRetryInstall = { updateManager.retryInstall() }
        )
    }
    val downloadSheetDetails by viewModel.downloadSheetDetails.collectAsStateWithLifecycle()
    val sponsorSegments by viewModel.sponsorSegments.collectAsStateWithLifecycle()
    val sponsorSkipNotice by viewModel.sponsorSkipNotice.collectAsStateWithLifecycle()
    val dislikeCount by viewModel.dislikeCount.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeStatusMessage()
        }
    }

    LaunchedEffect(settings.hideShorts) {
        if (settings.hideShorts && currentTab == MainTab.SHORTS) currentTab = MainTab.HOME
    }

    val visibleHomeState = remember(homeState, settings.hideShorts) {
        if (settings.hideShorts) {
            homeState.copy(
                videos = homeState.videos.filterNot { it.isShort }
            )
        } else homeState
    }

    BackHandler(enabled = shortsViewer != null || isPlayerExpanded || overlay != OverlayScreen.NONE) {
        when {
            shortsViewer != null && viewModel.shortsWebPlayer.isFullscreen -> viewModel.shortsWebPlayer.hideFullscreen()
            shortsViewer != null -> viewModel.closeShortsViewer()
            overlay == OverlayScreen.LOGIN -> overlay = OverlayScreen.NONE
            isPlayerExpanded && webPlayerVideoId != null && viewModel.webPlayer.isFullscreen -> viewModel.webPlayer.hideFullscreen()
            isPlayerExpanded && webPlayerVideoId != null && viewModel.webPlayer.goBackInPage() -> Unit
            isPlayerExpanded -> viewModel.collapsePlayer()
            overlay != OverlayScreen.NONE -> overlay = OverlayScreen.NONE
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (currentTab != MainTab.SHORTS) {
                    YouTubeXTopBar(
                        onSearchClick = { overlay = OverlayScreen.SEARCH },
                        onSettingsClick = { overlay = OverlayScreen.SETTINGS }
                    )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    if (nowPlaying.hasActiveMedia && !isPlayerExpanded) {
                        MiniPlayerBar(
                            state = nowPlaying,
                            onExpand = { viewModel.expandPlayer() },
                            onTogglePlayPause = {
                                if (webPlayerVideoId != null) viewModel.webPlayer.pauseVideo()
                                else viewModel.playerController.togglePlayPause()
                            },
                            onClose = { viewModel.closePlayer() }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        MainTab.entries.filter { !(settings.hideShorts && it == MainTab.SHORTS) }.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    MainTab.HOME -> HomeScreen(
                        state = visibleHomeState,
                        onChipSelected = { viewModel.loadHomeFeed(it) },
                        onVideoClick = { viewModel.openVideo(it.id, preview = com.samur005.youtubex.ui.VideoPreview(it.title, it.channelName, it.thumbnailUrl), source = com.samur005.youtubex.core.innertube.web.OpenSource.FEED, itemIsShort = it.isShort) },
                        onDownloadClick = { viewModel.openDownloadSheetForVideoId(it.id) },
                        onRetry = { viewModel.loadHomeFeed(visibleHomeState.selectedChipIndex) }
                    )
                    MainTab.SHORTS -> ShortsScreen(
                        shorts = shorts,
                        isLoading = shortsLoading,
                        error = shortsError,
                        onPlayShort = { viewModel.openVideo(it.id, preview = com.samur005.youtubex.ui.VideoPreview(it.title, it.channelName, it.thumbnailUrl), source = com.samur005.youtubex.core.innertube.web.OpenSource.SHORTS_TAB, itemIsShort = it.isShort) },
                        onDownloadShort = { viewModel.openDownloadSheetForVideoId(it.id) },
                        onRefresh = { viewModel.loadShorts() }
                    )
                    MainTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                        accountState = accountState,
                        state = subsState,
                        onSignInClick = { overlay = OverlayScreen.LOGIN },
                        onVideoClick = { viewModel.openVideo(it.id, preview = com.samur005.youtubex.ui.VideoPreview(it.title, it.channelName, it.thumbnailUrl), source = com.samur005.youtubex.core.innertube.web.OpenSource.FEED, itemIsShort = it.isShort) },
                        onDownloadClick = { viewModel.openDownloadSheetForVideoId(it.id) },
                        onRefresh = { viewModel.loadSubscriptions() }
                    )
                    MainTab.YOU -> YouScreen(
                        accountState = accountState,
                        watchHistory = watchHistory,
                        downloads = downloads,
                        onSignInClick = { overlay = OverlayScreen.LOGIN },
                        onSignOutClick = { viewModel.signOut() },
                        onOpenSettings = { overlay = OverlayScreen.SETTINGS },
                        onHistoryVideoClick = { viewModel.openVideo(it, source = com.samur005.youtubex.core.innertube.web.OpenSource.HISTORY) },
                        onClearHistory = { viewModel.clearWatchHistory() },
                        onPlayDownload = { viewModel.playOfflineDownload(it) },
                        onCancelDownload = { viewModel.cancelDownload(it) },
                        onDeleteDownload = { viewModel.deleteDownload(it) }
                    )
                }
            }
        }

        // Fullscreen overlays: Search, Settings, WebView Login
        when (overlay) {
            OverlayScreen.SEARCH -> SearchScreen(
                state = searchState,
                history = searchHistory,
                onBack = { overlay = OverlayScreen.NONE },
                onQueryChange = { viewModel.onSearchQueryChanged(it) },
                onSubmit = { viewModel.submitSearch(it) },
                onDeleteHistory = { viewModel.deleteSearchHistory(it) },
                onVideoClick = {
                    overlay = OverlayScreen.NONE
                    viewModel.openVideo(it.id, preview = com.samur005.youtubex.ui.VideoPreview(it.title, it.channelName, it.thumbnailUrl), source = com.samur005.youtubex.core.innertube.web.OpenSource.FEED, itemIsShort = it.isShort)
                },
                onDownloadClick = { viewModel.openDownloadSheetForVideoId(it.id) }
            )
            OverlayScreen.SETTINGS -> SettingsScreen(
                settings = settings,
                onBack = { overlay = OverlayScreen.NONE },
                onThemeModeChange = { viewModel.setThemeMode(it) },
                onColorStyleChange = { viewModel.setColorStyle(it) },
                onAppIconChange = { viewModel.setAppIcon(it) },
                onBackgroundPlaybackChange = { viewModel.setBackgroundPlayback(it) },
                onDefaultQualityChange = { viewModel.setDefaultQuality(it) },
                onSaveToMediaStoreChange = { viewModel.setSaveToMediaStore(it) },
                onSaveProxy = { viewModel.saveProxyConfig(it) },
                onWifiQualityChange = { viewModel.setWifiQuality(it) },
                onMobileQualityChange = { viewModel.setMobileQuality(it) },
                onSponsorBlockEnabledChange = { viewModel.setSponsorBlockEnabled(it) },
                onSponsorCategoryChange = { c, e -> viewModel.setSponsorCategoryEnabled(c, e) },
                onReturnDislikeChange = { viewModel.setReturnDislikeEnabled(it) },
                onPlayerGesturesChange = { viewModel.setPlayerGesturesEnabled(it) },
                onHideShortsChange = { viewModel.setHideShorts(it) },
                updateSection = {
                    com.samur005.youtubex.ui.screens.AutoUpdateSection(
                        prefs = updatePrefs,
                        state = updateState,
                        currentVersion = com.samur005.youtubex.BuildConfig.VERSION_NAME,
                        isDebugBuild = updateManager.isDebugBuild,
                        onAutoCheckChange = { enabled ->
                            updateManager.setAutoCheckAsync(enabled)
                        },
                        onWifiOnlyChange = { enabled ->
                            updateManager.setWifiOnlyAsync(enabled)
                        },
                        onCheckNow = { updateManager.checkNowAsync() },
                        onShowUpdate = { updateDialogHidden = false }
                    )
                }
            )
            OverlayScreen.LOGIN -> LoginWebViewScreen(
                onBack = { overlay = OverlayScreen.NONE },
                onLoginSuccess = { cookies ->
                    viewModel.onWebViewCookiesCaptured(cookies)
                    overlay = OverlayScreen.NONE
                }
            )
            OverlayScreen.NONE -> Unit
        }

        // Expanded Full Watch Screen
        if (isPlayerExpanded) {
            WatchScreen(
                exoPlayer = viewModel.playerController.exoPlayer,
                state = nowPlaying,
                isLoadingVideo = isLoadingVideo,
                onCollapse = { viewModel.collapsePlayer() },
                onToggleAudioOnly = { viewModel.playerController.toggleAudioOnly() },
                onSelectQuality = { viewModel.playerController.selectQuality(it) },
                onSelectSpeed = { viewModel.playerController.setPlaybackSpeed(it) },
                onOpenDownloadSheet = { viewModel.openDownloadSheet(it) },
                onRelatedVideoClick = { viewModel.openVideo(it.id, preview = com.samur005.youtubex.ui.VideoPreview(it.title, it.channelName, it.thumbnailUrl), source = com.samur005.youtubex.core.innertube.web.OpenSource.RELATED, itemIsShort = it.isShort) },
                gesturesEnabled = settings.playerGesturesEnabled,
                onSeekBy = { viewModel.playerController.seekBy(it) },
                onTemporarySpeed = { speed ->
                    viewModel.playerController.setTemporarySpeed(speed ?: nowPlaying.playbackSpeed)
                },
                currentSpeed = nowPlaying.playbackSpeed,
                sponsorSegments = if (settings.sponsorBlockEnabled) sponsorSegments else emptyList(),
                sponsorSkipNotice = sponsorSkipNotice,
                onUndoSponsorSkip = { viewModel.undoSponsorSkip() },
                showDislikes = settings.returnDislikeEnabled,
                dislikeCount = dislikeCount,
                loadError = videoLoadError,
                onRetryLoad = { viewModel.retryOpenVideo() },
                webPlayer = if (webPlayerVideoId != null) viewModel.webPlayer else null,
                onRetryNative = { viewModel.retryNativePlayer() },
                onSignInForVideo = {
                    viewModel.onSignInRequestedFromVideo()
                    overlay = OverlayScreen.LOGIN
                }
            )
        }

        shortsViewer?.let { sv ->
            com.samur005.youtubex.ui.screens.ShortsViewerScreen(
                viewModel = viewModel,
                state = sv,
                onSignIn = { overlay = OverlayScreen.LOGIN }
            )
        }

        // Download Quality Bottom Sheet
        downloadSheetDetails?.let { details ->
            DownloadQualitySheet(
                details = details,
                onDismiss = { viewModel.dismissDownloadSheet() },
                onDownloadVideo = { viewModel.startVideoDownload(details, it) },
                onDownloadAudio = { viewModel.startAudioDownload(details, it) }
            )
        }
    }
}

@Composable
private fun YouTubeXTopBar(
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 30.dp, height = 22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "YouTube X",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Поиск",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(onClick = onSettingsClick) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Настройки",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
    }
}
