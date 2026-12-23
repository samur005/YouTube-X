package com.samur005.youtubex.web

import android.content.Context
import android.webkit.CookieManager
import androidx.webkit.ProxyConfig as WebkitProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.network.ProxyMode

/** Сессия WebView: cookies входа, их сохранение между запусками, выход и прокси. */
object WebSessionManager {
    private const val PREFS = "youtubex_web_session"
    private const val KEY_BOT_CHECK_AT = "bot_check_at"

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    /**
     * Если WebView потерял cookies входа, а приложение хранит их после входа, возвращает их в WebView.
     * Ничего не делает, если в WebView уже есть SAPISID.
     */
    fun restoreCookiesIfMissing(storedCookieHeader: String?) {
        if (storedCookieHeader.isNullOrBlank()) return
        runCatching {
            val cm = CookieManager.getInstance()
            val current = cm.getCookie("https://www.youtube.com").orEmpty()
            if (current.contains("SAPISID")) return
            cm.setAcceptCookie(true)
            storedCookieHeader.split(';').map { it.trim() }.filter { it.contains('=') }.forEach { pair ->
                cm.setCookie("https://www.youtube.com", "$pair; Domain=.youtube.com; Path=/; Secure")
            }
            cm.flush()
        }
    }

    /** Выход: удаляет cookies WebView (вход и сессию YouTube) и сохранённую отметку о проверке. */
    fun clearWebViewSession(context: Context, onDone: () -> Unit = {}) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies {
                cm.flush()
                onDone()
            }
            android.webkit.WebStorage.getInstance().deleteAllData()
        }.onFailure { onDone() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_BOT_CHECK_AT).apply()
    }

    fun rememberedBotCheckAt(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_BOT_CHECK_AT, 0L)

    fun setRememberedBotCheckAt(context: Context, at: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_BOT_CHECK_AT, at).apply()
    }

    /** Применяет настройки прокси приложения к WebView. Возвращает текст состояния для отчёта/настроек. */
    fun applyProxy(config: ProxyConfig): String {
        return try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                return "WebView этого устройства не поддерживает настройку прокси"
            }
            val controller = ProxyController.getInstance()
            if (!config.isEnabled) {
                controller.clearProxyOverride({ it.run() }, {})
                return "Прокси для WebView выключен"
            }
            val rule = when (config.mode) {
                ProxyMode.HTTP -> "http://" + config.host + ":" + config.port
                ProxyMode.SOCKS5 -> "socks5://" + config.host + ":" + config.port
                ProxyMode.NONE -> return "Прокси для WebView выключен"
            }
            val pc = WebkitProxyConfig.Builder().addProxyRule(rule).build()
            controller.setProxyOverride(pc, { it.run() }, {})
            "Прокси применён к WebView"
        } catch (t: Throwable) {
            "Не удалось применить прокси к WebView: " + t.javaClass.simpleName
        }
    }
}
