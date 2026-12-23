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
import com.samur005.youtubex.core.innertube.network.LoadErrorDescriber
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import com.samur005.youtubex.core.innertube.newpipe.StreamExtractorService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Список видео вместе с честным описанием ошибки, если список пуст. */
data class VideoListResult(
    val videos: List<VideoItem>,
    val error: String? = null
)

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

    fun isSignedIn(): Boolean = authCookieStore.isSignedIn()

    fun storedCookieHeader(): String? = authCookieStore.getCookieHeader()

    fun signOut() {
        authCookieStore.clear()
    }

    fun updateProxy(config: ProxyConfig) {
        httpClient.updateProxy(config)
    }

    private inline fun <T> attempt(errors: MutableList<Throwable>, block: () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            errors.add(e)
            null
        }

    /**
     * Главная. Без входа в аккаунт YouTube отдаёт на FEwhat_to_watch только подсказку
     * «Попробуйте найти что-нибудь» без видео, поэтому дальше пробуем «В тренде»
     * (NewPipe kiosk) и затем поиск популярных тем.
     */
    suspend fun getHomeFeed(chipContinuation: String? = null): HomeFeedResult {
        val errors = mutableListOf<Throwable>()
        var chips: List<FeedChip> = emptyList()

        val fromBrowse = attempt(errors) {
            val root = innerTubeClient.browse("FEwhat_to_watch", continuation = chipContinuation)
            if (chipContinuation == null) chips = InnerTubeParsers.parseChips(root)
            InnerTubeParsers.parseVideos(root)
        }.orEmpty()
        if (chips.isEmpty()) chips = defaultChips()
        if (fromBrowse.isNotEmpty()) return HomeFeedResult(chips = chips, videos = fromBrowse)

        val trending = attempt(errors) { streamExtractor.getTrendingFallback() }.orEmpty()
        if (trending.isNotEmpty()) return HomeFeedResult(chips = chips, videos = trending)

        val popular = mutableListOf<VideoItem>()
        val seen = HashSet<String>()
        for (q in listOf("популярные видео", "музыка 2026", "новости сегодня")) {
            val part = attempt(errors) { searchInternal(q, errors) }.orEmpty()
            part.forEach { if (seen.add(it.id)) popular.add(it) }
            if (popular.size >= 20) break
        }
        if (popular.isNotEmpty()) return HomeFeedResult(chips = chips, videos = popular)

        return HomeFeedResult(
            chips = chips,
            videos = emptyList(),
            error = LoadErrorDescriber.describe(errors, "Главная лента пуста")
        )
    }

    /** Категория (чип) без continuation — ищем по названию категории, затем через NewPipe. */
    suspend fun getCategoryFeed(chipTitle: String): VideoListResult = searchWithStatus(chipTitle)

    suspend fun getShortsFeed(): VideoListResult {
        val errors = mutableListOf<Throwable>()
        // FEshorts у WEB-клиента сейчас отвечает HTTP 400, поэтому сразу ищем Shorts.
        val fromSearch = attempt(errors) {
            InnerTubeParsers.parseVideos(innerTubeClient.search("#shorts"))
        }.orEmpty()
        val shorts = fromSearch.filter { it.isShort }.ifEmpty { fromSearch }
        if (shorts.isNotEmpty()) return VideoListResult(shorts)

        val fallback = attempt(errors) { streamExtractor.searchFallback("#shorts") }.orEmpty()
        if (fallback.isNotEmpty()) return VideoListResult(fallback)

        return VideoListResult(emptyList(), LoadErrorDescriber.describe(errors, "Shorts не найдены"))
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

    private suspend fun searchInternal(query: String, errors: MutableList<Throwable>): List<VideoItem> {
        val innerTubeVideos = attempt(errors) {
            InnerTubeParsers.parseVideos(innerTubeClient.search(query))
        }.orEmpty()
        if (innerTubeVideos.isNotEmpty()) return innerTubeVideos
        return attempt(errors) { streamExtractor.searchFallback(query) }.orEmpty()
    }

    suspend fun searchWithStatus(query: String): VideoListResult {
        val errors = mutableListOf<Throwable>()
        val videos = searchInternal(query, errors)
        if (videos.isNotEmpty()) return VideoListResult(videos)
        return VideoListResult(emptyList(), LoadErrorDescriber.describe(errors, "По запросу ничего не найдено"))
    }

    suspend fun search(query: String): List<VideoItem> = searchWithStatus(query).videos

    suspend fun getSearchSuggestions(query: String): List<String> =
        runCatching { innerTubeClient.getSearchSuggestions(query) }.getOrDefault(emptyList())

    suspend fun getVideoDetails(videoId: String): VideoDetails =
        streamExtractor.getVideoDetails(videoId)
    /** Комментарии (необязательные данные, грузятся после старта воспроизведения). */
    suspend fun getComments(videoId: String) = streamExtractor.getComments(videoId)

    fun describeError(t: Throwable): String = LoadErrorDescriber.describe(listOf(t))

    /** Прерывает зависшие HTTP-запросы извлечения (для общего таймаута загрузки видео). */
    fun cancelExtractionCalls() = streamExtractor.cancelActiveCalls()

    /** Только режим прокси для диагностики, без адреса и учётных данных. */
    fun proxyModeName(): String = httpClient.getProxyConfig().mode.name

    private fun defaultChips(): List<FeedChip> = listOf(
        FeedChip("Все"),
        FeedChip("Музыка"),
        FeedChip("Игры"),
        FeedChip("Новости"),
        FeedChip("Прямые трансляции"),
        FeedChip("Подкасты")
    )
}
