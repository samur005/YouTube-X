package com.samur005.youtubex.core.innertube.web

import java.net.URI

/**
 * Точное сопоставление хостов. Хост подходит, только если он равен домену или является его
 * поддоменом (".домен"). Проверка через contains() недопустима: "youtube.com.evil.example" её проходит.
 */
object YouTubeHosts {
    /** Домены, на которые можно отправлять cookies входа пользователя. */
    private val COOKIE_DOMAINS = listOf(
        "youtube.com"
    )

    /** Домены, разрешённые для переходов верхнего уровня в WebView плеера и входа. */
    private val NAVIGATION_DOMAINS = listOf(
        "youtube.com",
        "youtube-nocookie.com",
        "youtu.be",
        "google.com",
        "accounts.google.com",
        "accounts.youtube.com"
    )

    private fun normalize(host: String?): String? =
        host?.trim()?.lowercase()?.trimEnd('.')?.takeIf { it.isNotEmpty() }

    fun hostMatches(host: String?, domain: String): Boolean {
        val h = normalize(host) ?: return false
        val d = domain.lowercase()
        return h == d || h.endsWith(".$d")
    }

    /** Можно ли приложить cookies аккаунта к запросу на этот URL. */
    fun maySendLoginCookies(url: String?): Boolean {
        val uri = parse(url) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        return COOKIE_DOMAINS.any { hostMatches(uri.host, it) }
    }

    /** Разрешён ли переход верхнего уровня на этот URL (только HTTPS и YouTube/Google). */
    fun isAllowedTopLevelNavigation(url: String?): Boolean {
        if (url == null) return false
        if (url == "about:blank") return true
        val uri = parse(url) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = normalize(uri.host) ?: return false
        // google.com и его поддомены (accounts.google.com и т.п.), а также страновые домены google.<cc>
        if (NAVIGATION_DOMAINS.any { hostMatches(host, it) }) return true
        return Regex("^([a-z0-9-]+\\.)*google\\.[a-z]{2,3}(\\.[a-z]{2})?$").matches(host)
    }

    private fun parse(url: String?): URI? = try {
        if (url.isNullOrBlank()) null else URI(url)
    } catch (e: Exception) {
        null
    }
}
