package com.samur005.youtubex.web

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.samur005.youtubex.core.innertube.web.YouTubeHosts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WebPlayerState(
    val videoId: String? = null,
    val active: Boolean = false,
    val pageLoading: Boolean = false,
    val blockedNavigation: String? = null,
    /** Цвет фона страницы YouTube: светлый или тёмный (по теме приложения). */
    val dark: Boolean = false
)

/**
 * Веб-плеер: обычная страница просмотра YouTube (m.youtube.com/watch) в WebView, которая использует
 * cookies входа из WebView-сессии приложения. Один экземпляр WebView живёт, пока открыто видео,
 * поэтому сворачивание в мини-плеер и поворот не перезагружают страницу.
 * JS-мостов нет: код страницы не получает доступа к cookies через приложение.
 */
class WebPlayerController(private val appContext: Context, private val shortsMode: Boolean = false) {
    private val _state = MutableStateFlow(WebPlayerState())
    val state: StateFlow<WebPlayerState> = _state.asStateFlow()

    var webView: WebView? = null
        private set

    /** Пользователь перешёл на другое видео внутри страницы YouTube: id и признак Shorts. */
    var onVideoNavigated: ((videoId: String, isShorts: Boolean) -> Unit)? = null
    /** Заголовок страницы после загрузки (для названия текущего видео). */
    var onPageTitle: ((videoId: String, title: String) -> Unit)? = null
    private var darkTheme = false

    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    val isFullscreen: Boolean get() = fullscreenView != null

    companion object {
        fun watchUrl(videoId: String): String = "https://m.youtube.com/watch?v=" + Uri.encode(videoId)
        fun shortsUrl(videoId: String): String = "https://m.youtube.com/shorts/" + Uri.encode(videoId)
        private val ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebView(): WebView {
        webView?.let { return it }
        val wv = WebView(themedContext())
        wv.setBackgroundColor(if (darkTheme) Color.BLACK else Color.WHITE)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val url = request.url?.toString()
                if (YouTubeHosts.isAllowedTopLevelNavigation(url)) return false
                // Внешние ссылки открываем в браузере пользователя, внутри WebView не грузим.
                _state.value = _state.value.copy(blockedNavigation = url)
                if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
                    runCatching {
                        appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                _state.value = _state.value.copy(pageLoading = true)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (shortsMode || !_state.value.active) return
                val parsed = com.samur005.youtubex.core.innertube.web.ShortsRouting.parseLink(url) ?: return
                if (parsed.videoId == _state.value.videoId) return
                _state.value = _state.value.copy(videoId = parsed.videoId)
                onVideoNavigated?.invoke(parsed.videoId, parsed.isShortsUrl)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (pendingClearHistory) {
                    pendingClearHistory = false
                    view?.clearHistory()
                }
                _state.value = _state.value.copy(pageLoading = false)
                val vid = _state.value.videoId
                val title = view?.title
                if (!shortsMode && vid != null && !title.isNullOrBlank()) onPageTitle?.invoke(vid, title)
                WebSessionManager.flushCookies()
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                val activity = currentActivity
                if (activity == null) { callback.onCustomViewHidden(); return }
                hideFullscreen()
                fullscreenView = view
                fullscreenCallback = callback
                (activity.window.decorView as? ViewGroup)?.addView(
                    view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
            }

            override fun onHideCustomView() {
                hideFullscreen()
            }
        }
        webView = wv
        return wv
    }

    var currentActivity: Activity? = null

    /**
     * Тема страницы: WebView сообщает сайту prefers-color-scheme по ночному режиму своего контекста.
     * Тема приложения задаётся в Compose, а не в конфигурации Activity, поэтому WebView создаётся
     * в контексте с нужным uiMode. Смена темы применяется при следующем открытии плеера.
     */
    fun setDarkTheme(dark: Boolean) {
        darkTheme = dark
        _state.value = _state.value.copy(dark = dark)
    }

    private fun themedContext(): Context {
        val cfg = android.content.res.Configuration(appContext.resources.configuration)
        val night = if (darkTheme) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO
        cfg.uiMode = (cfg.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return appContext.createConfigurationContext(cfg)
    }

    fun hideFullscreen(): Boolean {
        val v = fullscreenView ?: return false
        (v.parent as? ViewGroup)?.removeView(v)
        fullscreenView = null
        runCatching { fullscreenCallback?.onCustomViewHidden() }
        fullscreenCallback = null
        return true
    }

    /** Прикрепляет WebView к контейнеру на странице видео. */
    fun attach(container: FrameLayout) {
        val wv = ensureWebView()
        if (wv.parent !== container) {
            (wv.parent as? ViewGroup)?.removeView(wv)
            container.addView(wv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
    }

    fun open(videoId: String) {
        if (!ID_REGEX.matches(videoId)) return
        val wv = ensureWebView()
        if (_state.value.active && _state.value.videoId == videoId) return
        _state.value = WebPlayerState(videoId = videoId, active = true, pageLoading = true)
        wv.loadUrl(if (shortsMode) shortsUrl(videoId) else watchUrl(videoId))
    }

    /** Загружает другой Short в том же WebView, заменяя запись в истории (кнопка «Назад» выходит сразу). */
    fun openReplacing(videoId: String) {
        if (!ID_REGEX.matches(videoId)) return
        val wv = ensureWebView()
        _state.value = WebPlayerState(videoId = videoId, active = true, pageLoading = true)
        val url = if (shortsMode) shortsUrl(videoId) else watchUrl(videoId)
        wv.loadUrl(url)
        pendingClearHistory = true
    }

    @Volatile private var pendingClearHistory = false

    fun reload() {
        webView?.reload()
    }

    /** Пауза при сворачивании приложения: фоновое воспроизведение в веб-плеере не поддерживается. */
    fun onAppBackgrounded() {
        webView?.onPause()
    }

    fun onAppForegrounded() {
        webView?.onResume()
    }

    fun pauseVideo() {
        runCatching { webView?.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){v.pause();}})()", null) }
    }

    fun goBackInPage(): Boolean {
        val wv = webView ?: return false
        return if (wv.canGoBack()) { wv.goBack(); true } else false
    }

    fun close() {
        hideFullscreen()
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.loadUrl("about:blank")
            wv.destroy()
        }
        webView = null
        _state.value = WebPlayerState()
        WebSessionManager.flushCookies()
    }

    /** Выход из аккаунта: закрыть плеер и очистить данные страниц. */
    fun onSignedOut() {
        close()
    }
}

fun findActivity(context: android.content.Context): Activity? {
    var c: Context? = context
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Ссылка на веб-плеер для Activity (ставить на паузу при сворачивании). */
object WebPlayerRegistry {
    @Volatile
    var current: WebPlayerController? = null
}
