package com.samur005.youtubex.core.innertube.web

/** Откуда открыли видео. */
enum class OpenSource { HOME, FEED, SHORTS_TAB, SUBSCRIPTIONS, SEARCH, HISTORY, RELATED, SHARED_LINK, OTHER }

/** Какой экран открыть. */
enum class ViewerKind { WATCH_PAGE, SHORTS_VIEWER }

/** Какой плеер использовать внутри выбранного экрана. */
enum class PlayerMode { NATIVE, WEB }

object ShortsRouting {
    private val SHORTS_URL = Regex("^https?://(?:[a-z0-9-]+\\.)*youtube\\.com/shorts/([A-Za-z0-9_-]{11})(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    private val WATCH_URL = Regex("[?&]v=([A-Za-z0-9_-]{11})")
    private val SHORT_ID = Regex("^[A-Za-z0-9_-]{11}$")

    data class ParsedLink(val videoId: String, val isShortsUrl: Boolean)

    /** Разбирает ссылку YouTube. /shorts/ID — надёжный признак Shorts. */
    fun parseLink(url: String?): ParsedLink? {
        if (url.isNullOrBlank()) return null
        SHORTS_URL.find(url.trim())?.let { return ParsedLink(it.groupValues[1], true) }
        WATCH_URL.find(url)?.let { return ParsedLink(it.groupValues[1], false) }
        Regex("youtu\\.be/([A-Za-z0-9_-]{11})").find(url)?.let { return ParsedLink(it.groupValues[1], false) }
        return null
    }

    /**
     * Shorts определяется по надёжным данным: карточка помечена как Short (reelItemRenderer /
     * shortsLockupViewModel, флаг short-form у экстрактора, URL /shorts/), видео открыто из вкладки
     * Shorts, либо данные видео сообщают short-form. Хэштег #shorts в названии — лишь слабая подсказка
     * и сам по себе Shorts не делает.
     */
    fun isShort(
        source: OpenSource,
        itemIsShort: Boolean,
        linkIsShortsUrl: Boolean = false,
        detailsShortForm: Boolean? = null
    ): Boolean {
        if (itemIsShort || linkIsShortsUrl) return true
        if (source == OpenSource.SHORTS_TAB) return true
        if (detailsShortForm == true) return true
        return false
    }

    fun viewerFor(isShort: Boolean): ViewerKind = if (isShort) ViewerKind.SHORTS_VIEWER else ViewerKind.WATCH_PAGE

    /** Веб-режим нужен, когда нативное извлечение уже получило LOGIN_REQUIRED (запомнено) или только что. */
    fun playerMode(nativeBotCheckActive: Boolean): PlayerMode = if (nativeBotCheckActive) PlayerMode.WEB else PlayerMode.NATIVE

    fun isValidId(id: String?) = id != null && SHORT_ID.matches(id)

    /** Список Shorts для листалки: начиная с выбранного, без дублей, только корректные id. */
    fun buildShortsQueue(tappedId: String, feed: List<String>): List<String> {
        val ids = feed.filter { isValidId(it) }.distinct()
        val idx = ids.indexOf(tappedId)
        return when {
            idx >= 0 -> ids.subList(idx, ids.size) + ids.subList(0, idx)
            isValidId(tappedId) -> listOf(tappedId) + ids
            else -> ids
        }
    }

    /** Подгружать следующую порцию, когда до конца осталось не больше [threshold] элементов. */
    fun shouldLoadMore(currentIndex: Int, size: Int, threshold: Int = 3): Boolean =
        size > 0 && currentIndex >= size - 1 - threshold

    /** Назад из листалки Shorts: всегда сразу выходит, не перебирая пролистанные Shorts. */
    fun backLeavesViewer(): Boolean = true
}
