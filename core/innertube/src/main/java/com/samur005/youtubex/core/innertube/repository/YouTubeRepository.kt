package com.samur005.youtubex.core.innertube.repository

import com.samur005.youtubex.core.innertube.api.InnerTubeClient
import com.samur005.youtubex.core.innertube.api.InnerTubeParsers
import com.samur005.youtubex.core.innertube.auth.AuthCookieStore
import com.samur005.youtubex.core.innertube.model.AccountState
import com.samur005.youtubex.core.innertube.model.FeedChip
import com.samur005.youtubex.core.innertube.model.HomeFeedResult
import com.samur005.youtubex.core.innertube.model.SubscriptionsResult
import com.samur005.youtubex.core.innertube.model.VideoDetails
import com.samur005.youtubex.core.innertube.model.VideoItem
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import com.samur005.youtubex.core.innertube.newpipe.StreamExtractorService
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeRepository @Inject constructor(
    private val innerTubeClient: InnerTubeClient,
    private val streamExtractor: StreamExtractorService,
    private val authCookieStore: AuthCookieStore,
    private val httpClient: YouTubeHttpClient
) {
    val accountState: StateFlow<AccountState> = authCookieStore.accountState

    fun saveLoginCookies(rawCookie: String, accountName: String? = null) {
        authCookieStore.saveCookies(rawCookie, accountName)
    }

    fun signOut() {
        authCookieStore.clear()
    }

    fun updateProxy(config: ProxyConfig) {
        httpClient.updateProxy(config)
    }

    suspend fun getHomeFeed(chipContinuation: String? = null): HomeFeedResult {
        val innerTubeResult = runCatching {
            val root = innerTubeClient.browse("FEwhat_to_watch", continuation = chipContinuation)
            val chips = if (chipContinuation == null) InnerTubeParsers.parseChips(root) else emptyList()
            val videos = InnerTubeParsers.parseVideos(root)
            HomeFeedResult(chips = chips, videos = videos)
        }.getOrNull()

        if (innerTubeResult != null && innerTubeResult.videos.isNotEmpty()) {
            return innerTubeResult
        }

        val fallbackVideos = runCatching { streamExtractor.getTrendingFallback() }
            .getOrElse { emptyList() }
        return HomeFeedResult(
            chips = defaultChips(),
            videos = fallbackVideos
        )
    }

    suspend fun getShortsFeed(): List<VideoItem> {
        val fromBrowse = runCatching {
            val root = innerTubeClient.browse("FEshorts")
            InnerTubeParsers.parseVideos(root, onlyShorts = true)
        }.getOrDefault(emptyList())
        if (fromBrowse.isNotEmpty()) return fromBrowse

        return runCatching {
            val root = innerTubeClient.search("#shorts")
            InnerTubeParsers.parseVideos(root)
        }.getOrElse {
            runCatching { streamExtractor.searchFallback("#shorts") }.getOrDefault(emptyList())
        }
    }

    suspend fun getSubscriptionsFeed(): SubscriptionsResult {
        if (!authCookieStore.isSignedIn()) {
            return SubscriptionsResult(emptyList(), emptyList())
        }
        val channels = runCatching {
            val guideRoot = innerTubeClient.guide()
            InnerTubeParsers.parseChannels(guideRoot)
        }.getOrDefault(emptyList())

        val videos = runCatching {
            val subsRoot = innerTubeClient.browse("FEsubscriptions")
            InnerTubeParsers.parseVideos(subsRoot)
        }.getOrDefault(emptyList())

        return SubscriptionsResult(channels = channels, videos = videos)
    }

    suspend fun getAccountHistory(): List<VideoItem> {
        if (!authCookieStore.isSignedIn()) return emptyList()
        return runCatching {
            val root = innerTubeClient.browse("FEhistory")
            InnerTubeParsers.parseVideos(root)
        }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): List<VideoItem> {
        val innerTubeVideos = runCatching {
            val root = innerTubeClient.search(query)
            InnerTubeParsers.parseVideos(root)
        }.getOrDefault(emptyList())

        if (innerTubeVideos.isNotEmpty()) return innerTubeVideos
        return runCatching { streamExtractor.searchFallback(query) }.getOrDefault(emptyList())
    }

    suspend fun getSearchSuggestions(query: String): List<String> =
        runCatching { innerTubeClient.getSearchSuggestions(query) }.getOrDefault(emptyList())

    suspend fun getVideoDetails(videoId: String): VideoDetails =
        streamExtractor.getVideoDetails(videoId)

    private fun defaultChips(): List<FeedChip> = listOf(
        FeedChip("Все"),
        FeedChip("Музыка"),
        FeedChip("Игры"),
        FeedChip("Новости"),
        FeedChip("Прямые трансляции"),
        FeedChip("Подкасты")
    )
}
