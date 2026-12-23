package com.samur005.youtubex.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.samur005.youtubex.core.database.dao.SearchHistoryDao
import com.samur005.youtubex.core.database.dao.WatchHistoryDao
import com.samur005.youtubex.core.database.entity.DownloadEntity
import com.samur005.youtubex.core.database.entity.SearchHistoryEntity
import com.samur005.youtubex.core.database.entity.WatchHistoryEntity
import com.samur005.youtubex.core.downloader.DownloadManager
import com.samur005.youtubex.core.innertube.model.AccountState
import com.samur005.youtubex.core.innertube.model.AudioStreamOption
import com.samur005.youtubex.core.innertube.model.ChannelItem
import com.samur005.youtubex.core.innertube.model.FeedChip
import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.model.VideoItem
import com.samur005.youtubex.core.innertube.model.VideoStreamOption
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.repository.YouTubeRepository
import com.samur005.youtubex.core.innertube.vanced.ReturnYouTubeDislikeClient
import com.samur005.youtubex.core.innertube.vanced.SponsorBlockClient
import com.samur005.youtubex.core.innertube.vanced.SponsorCategory
import com.samur005.youtubex.core.innertube.vanced.SponsorSegment
import com.samur005.youtubex.core.player.NowPlayingState
import com.samur005.youtubex.core.player.PlayerController
import com.samur005.youtubex.core.ui.theme.ColorStyle
import com.samur005.youtubex.core.ui.theme.ThemeMode
import com.samur005.youtubex.data.AppIconManager
import com.samur005.youtubex.data.AppIconStyle
import com.samur005.youtubex.data.AppSettings
import com.samur005.youtubex.data.AppSettingsStore
import com.samur005.youtubex.data.NetworkTypeDetector
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import com.samur005.youtubex.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SponsorSkipNotice(
    val segment: SponsorSegment,
    val id: Long = System.currentTimeMillis()
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val chips: List<FeedChip> = emptyList(),
    val selectedChipIndex: Int = 0,
    val videos: List<VideoItem> = emptyList(),
    val error: String? = null
)

data class SubscriptionsUiState(
    val isLoading: Boolean = false,
    val channels: List<ChannelItem> = emptyList(),
    val videos: List<VideoItem> = emptyList()
)

data class SearchUiState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val results: List<VideoItem> = emptyList(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: YouTubeRepository,
    val playerController: PlayerController,
    private val downloadManager: DownloadManager,
    private val watchHistoryDao: WatchHistoryDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val settingsStore: AppSettingsStore,
    private val appIconManager: AppIconManager,
    private val sponsorBlockClient: SponsorBlockClient,
    private val returnDislikeClient: ReturnYouTubeDislikeClient,
    private val networkTypeDetector: NetworkTypeDetector,
    val updateManager: com.samur005.youtubex.update.UpdateManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val accountState: StateFlow<AccountState> = repository.accountState
    val nowPlaying: StateFlow<NowPlayingState> = playerController.state

    val downloads: StateFlow<List<DownloadEntity>> = downloadManager.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = watchHistoryDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = searchHistoryDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _shortsVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    val shortsVideos: StateFlow<List<VideoItem>> = _shortsVideos.asStateFlow()

    private val _shortsLoading = MutableStateFlow(false)
    val shortsLoading: StateFlow<Boolean> = _shortsLoading.asStateFlow()

    private val _shortsError = MutableStateFlow<String?>(null)
    val shortsError: StateFlow<String?> = _shortsError.asStateFlow()

    private val _subsState = MutableStateFlow(SubscriptionsUiState())
    val subsState: StateFlow<SubscriptionsUiState> = _subsState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _isPlayerExpanded = MutableStateFlow(false)
    val isPlayerExpanded: StateFlow<Boolean> = _isPlayerExpanded.asStateFlow()

    private val _isLoadingVideo = MutableStateFlow(false)
    val isLoadingVideo: StateFlow<Boolean> = _isLoadingVideo.asStateFlow()

    private val _downloadSheetDetails = MutableStateFlow<VideoDetails?>(null)
    val downloadSheetDetails: StateFlow<VideoDetails?> = _downloadSheetDetails.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var suggestionJob: Job? = null

    // ---- Vanced: SponsorBlock ----
    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()

    private val _sponsorSkipNotice = MutableStateFlow<SponsorSkipNotice?>(null)
    val sponsorSkipNotice: StateFlow<SponsorSkipNotice?> = _sponsorSkipNotice.asStateFlow()

    private val skippedSegmentIds = mutableSetOf<String>()
    private var sponsorVideoId: String = ""
    private var sponsorJob: Job? = null

    // ---- Vanced: Return YouTube Dislike ----
    private val _dislikeCount = MutableStateFlow<Long?>(null)
    val dislikeCount: StateFlow<Long?> = _dislikeCount.asStateFlow()
    private var dislikeJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collect { s ->
                playerController.backgroundPlaybackEnabled = s.backgroundPlayback
                repository.updateProxy(s.proxyConfig)
                com.samur005.youtubex.web.WebSessionManager.applyProxy(s.proxyConfig)
            }
        }
        com.samur005.youtubex.web.WebSessionManager.restoreCookiesIfMissing(repository.storedCookieHeader())
        loadHomeFeed()
        loadShorts()
        loadSubscriptions()
        startSponsorBlockLoop()
        viewModelScope.launch {
            nowPlaying.collect { np ->
                if (np.videoId.isNotBlank() && np.videoId != sponsorVideoId) {
                    onVideoChangedForVanced(np.videoId)
                } else if (np.videoId.isBlank() && sponsorVideoId.isNotBlank()) {
                    sponsorVideoId = ""
                    _sponsorSegments.value = emptyList()
                    _sponsorSkipNotice.value = null
                    _dislikeCount.value = null
                }
            }
        }
    }

    private fun onVideoChangedForVanced(videoId: String) {
        sponsorVideoId = videoId
        skippedSegmentIds.clear()
        _sponsorSegments.value = emptyList()
        _sponsorSkipNotice.value = null
        _dislikeCount.value = null
        reloadSponsorSegments()
        dislikeJob?.cancel()
        dislikeJob = viewModelScope.launch {
            val votes = returnDislikeClient.getVotes(videoId)
            if (sponsorVideoId == videoId) _dislikeCount.value = votes?.dislikes
        }
    }

    private fun reloadSponsorSegments() {
        val videoId = sponsorVideoId
        sponsorJob?.cancel()
        val s = settings.value
        if (videoId.isBlank() || !s.sponsorBlockEnabled || s.sponsorCategories.isEmpty()) {
            _sponsorSegments.value = emptyList()
            return
        }
        sponsorJob = viewModelScope.launch {
            val segments = sponsorBlockClient.getSegments(videoId, s.sponsorCategories)
            if (sponsorVideoId == videoId) {
                _sponsorSegments.value = segments.filter { it.category in settings.value.sponsorCategories }
            }
        }
    }

    private fun startSponsorBlockLoop() {
        viewModelScope.launch {
            while (true) {
                delay(250)
                val s = settings.value
                if (!s.sponsorBlockEnabled) continue
                val segments = _sponsorSegments.value
                if (segments.isEmpty() || !playerController.exoPlayer.isPlaying) continue
                if (playerController.state.value.videoId != sponsorVideoId) continue
                val pos = playerController.currentPositionMs()
                val active = segments.firstOrNull { seg ->
                    seg.uuid !in skippedSegmentIds &&
                        seg.category in s.sponsorCategories &&
                        pos >= seg.startMs - 50 &&
                        pos < seg.endMs - 300
                } ?: continue
                skippedSegmentIds.add(active.uuid)
                playerController.seekTo(active.endMs)
                _sponsorSkipNotice.value = SponsorSkipNotice(active)
                val noticeId = _sponsorSkipNotice.value?.id
                launch {
                    delay(5_000)
                    if (_sponsorSkipNotice.value?.id == noticeId) _sponsorSkipNotice.value = null
                }
            }
        }
    }

    fun undoSponsorSkip() {
        val notice = _sponsorSkipNotice.value ?: return
        playerController.seekTo(notice.segment.startMs)
        // не пропускать этот сегмент повторно, пока пользователь его смотрит
        _sponsorSkipNotice.value = null
    }

    fun dismissSponsorSkipNotice() {
        _sponsorSkipNotice.value = null
    }

    fun loadHomeFeed(chipIndex: Int = 0) {
        viewModelScope.launch {
            val chips = _homeState.value.chips
            val continuation = chips.getOrNull(chipIndex)?.browseParams
            _homeState.update { it.copy(isLoading = true, selectedChipIndex = chipIndex, error = null) }
            runCatching {
                if (chipIndex > 0 && continuation == null && chips.getOrNull(chipIndex) != null) {
                    val chipTitle = chips[chipIndex].title
                    val searched = repository.getCategoryFeed(chipTitle)
                    _homeState.update {
                        it.copy(
                            isLoading = false,
                            videos = searched.videos,
                            error = if (searched.videos.isEmpty()) searched.error else null
                        )
                    }
                } else {
                    val res = repository.getHomeFeed(continuation)
                    _homeState.update { current ->
                        current.copy(
                            isLoading = false,
                            chips = if (res.chips.isNotEmpty()) res.chips else current.chips,
                            videos = res.videos,
                            error = if (res.videos.isEmpty()) {
                                res.error ?: "Главная лента пуста. Техническая деталь: причина не определена."
                            } else null
                        )
                    }
                }
            }.onFailure { err ->
                _homeState.update {
                    it.copy(
                        isLoading = false,
                        error = repository.describeError(err)
                    )
                }
            }
        }
    }

    fun loadShorts() {
        viewModelScope.launch {
            _shortsLoading.value = true
            runCatching { repository.getShortsFeed() }
                .onSuccess {
                    _shortsVideos.value = it.videos
                    _shortsError.value = if (it.videos.isEmpty()) it.error else null
                }
                .onFailure { _shortsError.value = repository.describeError(it) }
            _shortsLoading.value = false
        }
    }

    fun loadSubscriptions() {
        viewModelScope.launch {
            _subsState.update { it.copy(isLoading = true) }
            runCatching { repository.getSubscriptionsFeed() }
                .onSuccess { res ->
                    _subsState.value = SubscriptionsUiState(
                        isLoading = false,
                        channels = res.channels,
                        videos = res.videos
                    )
                }
                .onFailure {
                    _subsState.update { it.copy(isLoading = false) }
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchState.update { it.copy(query = query) }
        suggestionJob?.cancel()
        if (query.isBlank()) {
            _searchState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(250)
            val suggestions = repository.getSearchSuggestions(query)
            _searchState.update { it.copy(suggestions = suggestions) }
        }
    }

    fun submitSearch(query: String = _searchState.value.query) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        _searchState.update { it.copy(query = trimmed, isSearching = true, hasSearched = true, suggestions = emptyList()) }
        viewModelScope.launch {
            searchHistoryDao.upsert(SearchHistoryEntity(trimmed, System.currentTimeMillis()))
            val result = runCatching { repository.searchWithStatus(trimmed) }
                .getOrElse { com.samur005.youtubex.core.innertube.repository.VideoListResult(emptyList(), repository.describeError(it)) }
            _searchState.update {
                it.copy(
                    results = result.videos,
                    isSearching = false,
                    error = if (result.videos.isEmpty()) result.error else null
                )
            }
        }
    }

    fun deleteSearchHistory(query: String) {
        viewModelScope.launch { searchHistoryDao.delete(query) }
    }

    // ---- Загрузка страницы видео: стадия, ошибка, диагностика ----
    private val _videoLoadError = MutableStateFlow<VideoLoadError?>(null)
    val videoLoadError: StateFlow<VideoLoadError?> = _videoLoadError.asStateFlow()

    private val _videoLoadStage = MutableStateFlow("")
    val videoLoadStage: StateFlow<String> = _videoLoadStage.asStateFlow()

    private var openJob: Job? = null
    private var watchdogJob: Job? = null
    private var commentsJob: Job? = null
    private var currentOpen: OpenRequest? = null

    val webPlayer = com.samur005.youtubex.web.WebPlayerController(appContext).also { com.samur005.youtubex.web.WebPlayerRegistry.current = it }
    val webPlayerState = webPlayer.state

    /** true — видео открыто в веб-плеере YouTube (нативное извлечение получило LOGIN_REQUIRED). */
    private val _webPlayerVideoId = MutableStateFlow<String?>(null)
    val webPlayerVideoId: StateFlow<String?> = _webPlayerVideoId.asStateFlow()

    /** Видео, которое нужно повторить после входа в аккаунт. */
    private var pendingAfterSignIn: OpenRequest? = null
    private var forceNativeForVideo: String? = null

    private data class OpenRequest(
        val videoId: String,
        val audioOnly: Boolean,
        val preview: VideoPreview?,
        val source: com.samur005.youtubex.core.innertube.web.OpenSource = com.samur005.youtubex.core.innertube.web.OpenSource.OTHER,
        val itemIsShort: Boolean = false
    )

    /**
     * Открывает видео. [preview] — данные карточки (название, канал, превью), которые показываются
     * сразу. Загрузка ограничена по времени: либо видео начинает играть, либо на странице
     * появляется понятная ошибка с кнопкой «Повторить». Бесконечного «Загрузка...» быть не должно.
     */
    // ---- Shorts ----
    private val _shortsViewer = MutableStateFlow<ShortsViewerState?>(null)
    val shortsViewer: StateFlow<ShortsViewerState?> = _shortsViewer.asStateFlow()

    private fun knownShort(videoId: String): Boolean = shortsVideos.value.any { it.id == videoId }

    /** Открывает Shorts в листалке, начиная с выбранного. */
    fun openShort(videoId: String, preview: VideoPreview? = null, source: com.samur005.youtubex.core.innertube.web.OpenSource = com.samur005.youtubex.core.innertube.web.OpenSource.OTHER, feed: List<VideoItem>? = null) {
        openJob?.cancel()
        watchdogJob?.cancel()
        commentsJob?.cancel()
        stopWebPlayer()
        playerController.stopPlaybackKeepInfo()
        _videoLoadError.value = null
        _isLoadingVideo.value = false
        currentOpen = OpenRequest(videoId, false, preview, source, true)
        val pool = feed ?: (shortsVideos.value + homeVideosForShorts())
        val queue = com.samur005.youtubex.core.innertube.web.ShortsRouting.buildShortsQueue(videoId, pool.filter { it.isShort || it.id == videoId || source == com.samur005.youtubex.core.innertube.web.OpenSource.SHORTS_TAB }.map { it.id })
        val meta = pool.associateBy { it.id }.toMutableMap()
        if (preview != null && !meta.containsKey(videoId)) {
            meta[videoId] = VideoItem(id = videoId, title = preview.title, channelName = preview.channelName, thumbnailUrl = preview.thumbnailUrl, isShort = true)
        }
        val remembered = com.samur005.youtubex.web.WebSessionManager.rememberedBotCheckAt(appContext)
        val webNow = repository.isSignedIn() && com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy.skipNativeExtraction(
            true, remembered, System.currentTimeMillis(), forceNative = false
        )
        _shortsViewer.value = ShortsViewerState(
            queue = queue.ifEmpty { listOf(videoId) },
            items = meta,
            webMode = webNow,
            signedIn = repository.isSignedIn()
        )
        _isPlayerExpanded.value = false
    }

    private fun homeVideosForShorts(): List<VideoItem> = runCatching { homeState.value.videos }.getOrDefault(emptyList())

    fun closeShortsViewer() {
        _shortsViewer.value = null
        shortsWebPlayer.close()
    }

    /** Переключение режима листалки на веб (после LOGIN_REQUIRED). */
    fun shortsUseWebMode() {
        _shortsViewer.update { it?.copy(webMode = true, nativeFailedBotCheck = false) }
    }

    fun shortsRetryNative() {
        com.samur005.youtubex.web.WebSessionManager.setRememberedBotCheckAt(appContext, 0L)
        _shortsViewer.update { it?.copy(webMode = false, nativeFailedBotCheck = false) }
    }

    fun shortsMarkBotCheck(signedIn: Boolean) {
        com.samur005.youtubex.web.WebSessionManager.setRememberedBotCheckAt(appContext, System.currentTimeMillis())
        if (signedIn) _shortsViewer.update { it?.copy(webMode = true) }
        else _shortsViewer.update { it?.copy(nativeFailedBotCheck = true) }
    }

    fun updateShortMeta(videoId: String, title: String?, channel: String?) {
        _shortsViewer.update { st ->
            if (st == null) null else {
                val old = st.items[videoId]
                val item = (old ?: VideoItem(id = videoId, title = "", channelName = "", thumbnailUrl = "", isShort = true)).copy(
                    title = title?.takeIf { it.isNotBlank() } ?: old?.title.orEmpty(),
                    channelName = channel?.takeIf { it.isNotBlank() && it != "Shorts" } ?: old?.channelName.orEmpty()
                )
                st.copy(items = st.items + (videoId to item))
            }
        }
    }

    fun appendShorts(more: List<VideoItem>) {
        _shortsViewer.update { st ->
            if (st == null) null else {
                val add = more.filter { it.isShort }.map { it.id }.filter { it !in st.queue }
                st.copy(queue = st.queue + add, items = st.items + more.associateBy { it.id })
            }
        }
    }

    suspend fun loadShortDetails(videoId: String): VideoDetails = loadDetailsBounded(videoId)

    fun shortsBotCheckKind(t: Throwable) = com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy.classify(t)

    fun isSignedInNow() = repository.isSignedIn()

    suspend fun loadMoreShortsFeed(): List<VideoItem> = runCatching { repository.getShortsFeed().videos }.getOrDefault(emptyList())

    val shortsWebPlayer = com.samur005.youtubex.web.WebPlayerController(appContext, shortsMode = true)

    /** Тема приложения для страниц YouTube в WebView (prefers-color-scheme). */
    fun setWebTheme(dark: Boolean) {
        webPlayer.setDarkTheme(dark)
        shortsWebPlayer.setDarkTheme(dark)
    }

    init {
        webPlayer.onVideoNavigated = { id, isShorts -> onWebPageNavigated(id, isShorts) }
        webPlayer.onPageTitle = { id, title -> onWebPageTitle(id, title) }
    }

    /** Внутри страницы YouTube открыли другое видео: текущее видео приложения следует за ним. */
    private fun onWebPageNavigated(videoId: String, isShorts: Boolean) {
        if (_webPlayerVideoId.value == null) return
        if (isShorts) {
            // Shorts, открытый со страницы просмотра, показываем в листалке Shorts.
            stopWebPlayer()
            openShort(videoId, null, com.samur005.youtubex.core.innertube.web.OpenSource.RELATED)
            return
        }
        openJob?.cancel()
        watchdogJob?.cancel()
        commentsJob?.cancel()
        currentOpen = OpenRequest(videoId, false, null)
        _webPlayerVideoId.value = videoId
        viewModelScope.launch {
            val saved = runCatching { watchHistoryDao.getByVideoId(videoId) }.getOrNull()
            if (_webPlayerVideoId.value != videoId) return@launch
            playerController.showPreview(videoId, saved?.title.orEmpty(), saved?.author.orEmpty(),
                saved?.thumbnailUrl ?: ("https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg"))
            recordWebHistory(videoId, saved?.title.orEmpty(), saved?.author.orEmpty())
        }
    }

    private fun onWebPageTitle(videoId: String, rawTitle: String) {
        if (_webPlayerVideoId.value != videoId) return
        val title = rawTitle.removeSuffix(" - YouTube").trim()
        if (title.isBlank() || title == "YouTube") return
        val np = nowPlaying.value
        if (np.videoId == videoId && np.title == title) return
        val channel = if (np.videoId == videoId) np.channelName else ""
        playerController.showPreview(videoId, title, channel, "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg")
        viewModelScope.launch { recordWebHistory(videoId, title, channel) }
    }

    private suspend fun recordWebHistory(videoId: String, title: String, channel: String) {
        if (title.isBlank()) return
        val old = runCatching { watchHistoryDao.getByVideoId(videoId) }.getOrNull()
        runCatching {
            watchHistoryDao.upsert(
                WatchHistoryEntity(
                    videoId = videoId,
                    title = title,
                    author = channel.ifBlank { old?.author.orEmpty() },
                    thumbnailUrl = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg",
                    durationText = old?.durationText.orEmpty(),
                    positionMs = old?.positionMs ?: 0L,
                    durationMs = old?.durationMs ?: 0L,
                    watchedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun openVideo(
        videoId: String,
        audioOnly: Boolean = false,
        preview: VideoPreview? = null,
        source: com.samur005.youtubex.core.innertube.web.OpenSource = com.samur005.youtubex.core.innertube.web.OpenSource.OTHER,
        itemIsShort: Boolean = false
    ) {
        val routing = com.samur005.youtubex.core.innertube.web.ShortsRouting
        if (!audioOnly && routing.isShort(source, itemIsShort || knownShort(videoId))) {
            openShort(videoId, preview, source)
            return
        }
        if (_shortsViewer.value != null) closeShortsViewer()

        openJob?.cancel()
        watchdogJob?.cancel()
        commentsJob?.cancel()
        currentOpen = OpenRequest(videoId, audioOnly, preview, source, itemIsShort)
        _isPlayerExpanded.value = true
        _isLoadingVideo.value = true
        _videoLoadError.value = null
        _videoLoadStage.value = "details"
        playerController.clearLoadError()

        val signedIn = repository.isSignedIn()
        val forceNative = forceNativeForVideo == videoId
        forceNativeForVideo = null
        if (com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy.skipNativeExtraction(
                signedIn,
                com.samur005.youtubex.web.WebSessionManager.rememberedBotCheckAt(appContext),
                System.currentTimeMillis(),
                forceNative
            )
        ) {
            openJob = viewModelScope.launch {
                val saved = runCatching { watchHistoryDao.getByVideoId(videoId) }.getOrNull()
                val pv = preview ?: saved?.let { VideoPreview(it.title, it.author, it.thumbnailUrl) }
                playerController.showPreview(videoId, pv?.title.orEmpty(), pv?.channelName.orEmpty(), pv?.thumbnailUrl.orEmpty())
                startWebPlayer(videoId)
            }
            return
        }
        stopWebPlayer()

        openJob = viewModelScope.launch {
            val saved = runCatching { watchHistoryDao.getByVideoId(videoId) }.getOrNull()
            val pv = preview ?: saved?.let { VideoPreview(it.title, it.author, it.thumbnailUrl) }
            playerController.showPreview(videoId, pv?.title.orEmpty(), pv?.channelName.orEmpty(), pv?.thumbnailUrl.orEmpty())

            val details: VideoDetails = try {
                loadDetailsBounded(videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!handleBotCheck(videoId, t)) failVideoLoad(videoId, "details", t, null)
                return@launch
            }
            if (currentOpen?.videoId != videoId) return@launch
            if (!audioOnly && details.isShortForm) {
                _isLoadingVideo.value = false
                playerController.stopPlaybackKeepInfo()
                openShort(videoId, preview ?: VideoPreview(details.title, details.channelName, details.thumbnailUrl), source)
                return@launch
            }

            _videoLoadStage.value = "player"
            try {
                playerController.playVideo(
                    details = details,
                    preferredMaxHeight = preferredQualityForActiveNetwork(),
                    audioOnly = audioOnly,
                    resumePositionMs = saved?.positionMs ?: 0L
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                failVideoLoad(videoId, "player", t, null)
                return@launch
            }
            _isLoadingVideo.value = false
            startPlaybackWatchdog(videoId)
            loadCommentsLater(videoId)
        }
    }

    /** Повторить загрузку текущего видео после ошибки. */
    fun retryOpenVideo() {
        val req = currentOpen ?: return
        openVideo(req.videoId, req.audioOnly, req.preview)
    }

    /** «Попробовать обычный плеер»: забывает отметку о LOGIN_REQUIRED и пробует нативное извлечение. */
    fun retryNativePlayer() {
        val req = currentOpen ?: return
        com.samur005.youtubex.web.WebSessionManager.setRememberedBotCheckAt(appContext, 0L)
        forceNativeForVideo = req.videoId
        openVideo(req.videoId, req.audioOnly, req.preview)
    }

    private fun handleBotCheck(videoId: String, t: Throwable): Boolean {
        val policy = com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy
        val kind = policy.classify(t)
        val action = policy.decide(kind, repository.isSignedIn())
        if (action == com.samur005.youtubex.core.innertube.web.FallbackAction.SHOW_ERROR) return false
        com.samur005.youtubex.web.WebSessionManager.setRememberedBotCheckAt(appContext, System.currentTimeMillis())
        if (action == com.samur005.youtubex.core.innertube.web.FallbackAction.OPEN_WEB_PLAYER) {
            startWebPlayer(videoId)
            return true
        }
        // Не вошёл: понятное объяснение и кнопка входа; исходный текст — только в диагностике.
        pendingAfterSignIn = currentOpen
        failVideoLoad(
            videoId, "details", t, null,
            overrideMessage = "YouTube просит войти в аккаунт при просмотре с этого IP-адреса. Войдите в свой аккаунт, и видео откроется снова.",
            needsSignIn = true
        )
        return true
    }

    private fun startWebPlayer(videoId: String) {
        if (currentOpen?.videoId != videoId) return
        playerController.stopPlaybackKeepInfo()
        playerController.clearLoadError()
        _videoLoadError.value = null
        _isLoadingVideo.value = false
        _videoLoadStage.value = "web"
        com.samur005.youtubex.web.WebSessionManager.restoreCookiesIfMissing(repository.storedCookieHeader())
        _webPlayerVideoId.value = videoId
        webPlayer.open(videoId)
    }

    private fun stopWebPlayer() {
        if (_webPlayerVideoId.value != null) {
            _webPlayerVideoId.value = null
            webPlayer.close()
        }
    }

    /** Кнопка «Войти в аккаунт» на странице видео. */
    fun onSignInRequestedFromVideo() {
        if (pendingAfterSignIn == null) pendingAfterSignIn = currentOpen
    }

    fun storedCookiesForWebView(): String? = repository.storedCookieHeader()


    private suspend fun loadDetailsBounded(videoId: String): VideoDetails {
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
        val timer = viewModelScope.launch {
            delay(VideoLoadLimits.DETAILS_TIMEOUT_MS)
            timedOut.set(true)
            // NewPipeExtractor блокирует поток и не видит отмену корутины — рвём его HTTP-вызовы.
            repository.cancelExtractionCalls()
        }
        try {
            return repository.getVideoDetails(videoId)
        } catch (t: Throwable) {
            if (timedOut.get()) throw VideoLoadTimeoutException(VideoLoadLimits.DETAILS_TIMEOUT_MS, t)
            throw t
        } finally {
            timer.cancel()
        }
    }

    private fun startPlaybackWatchdog(videoId: String) {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            val started = System.currentTimeMillis()
            while (System.currentTimeMillis() - started < VideoLoadLimits.PLAYBACK_START_TIMEOUT_MS) {
                delay(500L)
                val np = playerController.state.value
                if (np.videoId != videoId) return@launch
                if (np.errorMessage != null && _videoLoadError.value == null) {
                    // Ошибка плеера (сеть, формат, HTTP-код потока)
                    val code = playerController.lastPlaybackHttpCode
                    failVideoLoad(videoId, "playback", null, np.errorMessage, code)
                    return@launch
                }
                if (playerController.hasStartedRendering || (np.isPlaying && !np.isBuffering)) {
                    _videoLoadStage.value = "playing"
                    return@launch
                }
            }
            val np = playerController.state.value
            if (np.videoId == videoId && _videoLoadError.value == null) {
                failVideoLoad(
                    videoId, "playback",
                    VideoLoadTimeoutException(VideoLoadLimits.PLAYBACK_START_TIMEOUT_MS, null), null
                )
            }
        }
    }

    private fun loadCommentsLater(videoId: String) {
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            val comments = withTimeoutOrNull(VideoLoadLimits.COMMENTS_TIMEOUT_MS) {
                runCatching { repository.getComments(videoId) }.getOrDefault(emptyList())
            }.orEmpty()
            if (comments.isNotEmpty()) playerController.attachComments(videoId, comments)
        }
    }

    private fun failVideoLoad(
        videoId: String,
        stage: String,
        error: Throwable?,
        playerMessage: String?,
        httpCode: Int? = null,
        overrideMessage: String? = null,
        needsSignIn: Boolean = false
    ) {
        if (currentOpen?.videoId != videoId) return
        _isLoadingVideo.value = false
        _videoLoadStage.value = "error:$stage"
        val root = error?.let { rootCause(it) }
        val code = httpCode ?: root?.let { httpCodeOf(it) }
        val reason = when {
            error is VideoLoadTimeoutException && stage == "details" ->
                "YouTube не ответил за ${error.timeoutMs / 1000} с при получении данных видео. Проверьте интернет, VPN или прокси."
            error is VideoLoadTimeoutException ->
                "Видео не начало воспроизводиться за ${error.timeoutMs / 1000} с. Возможно, поток заблокирован или соединение слишком медленное."
            playerMessage != null ->
                "Ошибка воспроизведения" + (code?.let { " (HTTP $it)" } ?: "") + ": $playerMessage"
            error != null -> repository.describeError(root ?: error)
            else -> "Неизвестная ошибка"
        }
        val stageName = when (stage) {
            "details" -> "получение данных видео"
            "player" -> "запуск плеера"
            else -> "начало воспроизведения"
        }
        val diag = buildString {
            appendLine("YouTube X ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            appendLine("Видео: $videoId")
            appendLine("Этап: $stageName")
            appendLine("Исключение: ${error?.javaClass?.name ?: "-"}")
            if (root != null && root !== error) appendLine("Причина: ${root.javaClass.name}")
            appendLine("HTTP-код: ${code ?: "-"}")
            appendLine("Прокси: ${repository.proxyModeName()}")
            append("Время: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", java.util.Locale.US).format(java.util.Date())}")
        }
        val err = VideoLoadError(videoId = videoId, stage = stage, message = overrideMessage ?: reason, diagnostics = diag, needsSignIn = needsSignIn)
        _videoLoadError.value = err
        playerController.stopPlaybackKeepInfo()
        playerController.setLoadError(videoId, reason)
    }

    private fun rootCause(t: Throwable): Throwable {
        var cur = t
        var depth = 0
        while (cur.cause != null && cur.cause !== cur && depth < 10) {
            cur = cur.cause!!
            depth++
        }
        return cur
    }

    private fun httpCodeOf(t: Throwable): Int? {
        if (t is com.samur005.youtubex.core.innertube.network.LoadErrorDescriber.HttpStatusException) return t.code
        val m = Regex("(?:HTTP|response code|Response code)[ :=]*(\\d{3})").find(t.message ?: "")
        return m?.groupValues?.get(1)?.toIntOrNull()
    }

    /** Качество по умолчанию отдельно для Wi-Fi и мобильной сети (0 = Авто). */
    fun preferredQualityForActiveNetwork(): Int {
        val s = settings.value
        return if (networkTypeDetector.isWifiConnection()) s.wifiQualityHeight else s.mobileQualityHeight
    }

    fun openDownloadSheetForVideoId(videoId: String) {
        val currentDetails = nowPlaying.value.videoDetails
        if (currentDetails != null && currentDetails.id == videoId) {
            _downloadSheetDetails.value = currentDetails
            return
        }
        viewModelScope.launch {
            _statusMessage.value = "Загрузка форматов для скачивания..."
            runCatching { repository.getVideoDetails(videoId) }
                .onSuccess { details ->
                    _statusMessage.value = null
                    _downloadSheetDetails.value = details
                }
                .onFailure {
                    _statusMessage.value = "Не удалось получить потоки для скачивания"
                }
        }
    }

    fun openDownloadSheet(details: VideoDetails) {
        _downloadSheetDetails.value = details
    }

    fun dismissDownloadSheet() {
        _downloadSheetDetails.value = null
    }

    fun startVideoDownload(details: VideoDetails, stream: VideoStreamOption) {
        _downloadSheetDetails.value = null
        viewModelScope.launch {
            downloadManager.enqueueVideoDownload(
                details = details,
                stream = stream,
                exportToMediaStore = settings.value.saveToMediaStore
            )
            _statusMessage.value = "Загрузка видео (${stream.label}) добавлена в очередь"
        }
    }

    fun startAudioDownload(details: VideoDetails, audio: AudioStreamOption) {
        _downloadSheetDetails.value = null
        viewModelScope.launch {
            downloadManager.enqueueAudioDownload(
                details = details,
                audio = audio,
                exportToMediaStore = settings.value.saveToMediaStore
            )
            _statusMessage.value = "Загрузка музыки (${audio.label}) добавлена в очередь"
        }
    }

    fun playOfflineDownload(entity: DownloadEntity) {
        val path = entity.filePath ?: return
        stopWebPlayer()
        openJob?.cancel()
        watchdogJob?.cancel()
        commentsJob?.cancel()
        currentOpen = null
        _videoLoadError.value = null
        _isLoadingVideo.value = false
        _isPlayerExpanded.value = true
        playerController.playLocalFile(
            videoId = entity.videoId,
            title = entity.title,
            author = entity.author,
            thumbnailUrl = entity.thumbnailUrl,
            filePath = path,
            isAudioOnly = entity.isAudioOnly
        )
    }

    fun cancelDownload(id: String) {
        viewModelScope.launch { downloadManager.cancelDownload(id) }
    }

    fun deleteDownload(entity: DownloadEntity) {
        viewModelScope.launch { downloadManager.deleteDownload(entity) }
    }

    fun expandPlayer() {
        _isPlayerExpanded.value = true
    }

    fun collapsePlayer() {
        _isPlayerExpanded.value = false
    }

    fun closePlayer() {
        if (_shortsViewer.value != null) closeShortsViewer()
        stopWebPlayer()
        pendingAfterSignIn = null
        openJob?.cancel()
        watchdogJob?.cancel()
        commentsJob?.cancel()
        currentOpen = null
        _videoLoadError.value = null
        _isLoadingVideo.value = false
        _isPlayerExpanded.value = false
        playerController.stopAndClear()
    }

    fun onWebViewCookiesCaptured(rawCookies: String) {
        repository.saveLoginCookies(rawCookies, "Аккаунт YouTube")
        com.samur005.youtubex.web.WebSessionManager.flushCookies()
        val pending = pendingAfterSignIn
        pendingAfterSignIn = null
        if (com.samur005.youtubex.core.innertube.web.PlaybackFallbackPolicy.shouldRetryAfterSignIn(pending?.videoId, repository.isSignedIn()) && pending != null) {
            openVideo(pending.videoId, pending.audioOnly, pending.preview)
        }
        _statusMessage.value = "Вход в аккаунт выполнен!"
        loadHomeFeed()
        loadSubscriptions()
    }

    fun signOut() {
        stopWebPlayer()
        pendingAfterSignIn = null
        com.samur005.youtubex.web.WebSessionManager.setRememberedBotCheckAt(appContext, 0L)
        com.samur005.youtubex.web.WebSessionManager.clearWebViewSession(appContext)
        repository.signOut()
        _subsState.value = SubscriptionsUiState()
        _statusMessage.value = "Вы вышли из аккаунта"
        loadHomeFeed()
    }

    fun clearWatchHistory() {
        viewModelScope.launch { watchHistoryDao.clearAll() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setColorStyle(style: ColorStyle) {
        viewModelScope.launch { settingsStore.setColorStyle(style) }
    }

    fun setAppIcon(style: AppIconStyle) {
        viewModelScope.launch {
            settingsStore.setAppIcon(style)
            appIconManager.applyIcon(style)
            _statusMessage.value = "Иконка изменена на: ${style.label}"
        }
    }

    fun setBackgroundPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBackgroundPlayback(enabled) }
    }

    fun setDefaultQuality(height: Int) {
        viewModelScope.launch { settingsStore.setDefaultQuality(height) }
    }

    fun setSaveToMediaStore(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSaveToMediaStore(enabled) }
    }

    fun saveProxyConfig(config: ProxyConfig) {
        viewModelScope.launch {
            settingsStore.setProxyConfig(config)
            repository.updateProxy(config)
            val webStatus = com.samur005.youtubex.web.WebSessionManager.applyProxy(config)
            _statusMessage.value = "Настройки прокси сохранены. $webStatus"
        }
    }

    fun setWifiQuality(height: Int) {
        viewModelScope.launch { settingsStore.setWifiQuality(height) }
    }

    fun setMobileQuality(height: Int) {
        viewModelScope.launch { settingsStore.setMobileQuality(height) }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setSponsorBlockEnabled(enabled)
            settings.first { it.sponsorBlockEnabled == enabled }
            reloadSponsorSegments()
        }
    }

    fun setSponsorCategoryEnabled(category: SponsorCategory, enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setSponsorCategoryEnabled(category, enabled)
            settings.first { (category in it.sponsorCategories) == enabled }
            reloadSponsorSegments()
        }
    }

    fun setReturnDislikeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setReturnDislikeEnabled(enabled) }
    }

    fun setPlayerGesturesEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPlayerGesturesEnabled(enabled) }
    }

    fun setHideShorts(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHideShorts(enabled) }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }
}

/** Лимиты ожидания загрузки видео. */
internal object VideoLoadLimits {
    const val DETAILS_TIMEOUT_MS = 45_000L
    const val PLAYBACK_START_TIMEOUT_MS = 30_000L
    const val COMMENTS_TIMEOUT_MS = 20_000L
}
