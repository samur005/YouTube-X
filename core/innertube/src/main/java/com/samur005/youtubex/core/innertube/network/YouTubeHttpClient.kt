package com.samur005.youtubex.core.innertube.network

import com.samur005.youtubex.core.innertube.auth.AuthCookieStore
import com.samur005.youtubex.core.innertube.auth.SapisidHashGenerator
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeHttpClient @Inject constructor(
    private val authCookieStore: AuthCookieStore
) {
    @Volatile
    private var currentProxy: ProxyConfig = ProxyConfig()

    @Volatile
    private var cachedClient: OkHttpClient = buildClient(ProxyConfig())

    fun updateProxy(config: ProxyConfig) {
        if (config != currentProxy) {
            currentProxy = config
            cachedClient = buildClient(config)
        }
    }

    fun getProxyConfig(): ProxyConfig = currentProxy

    /**
     * Клиент для коротких запросов метаданных (извлечение потоков и т.п.) с жёстким лимитом
     * на весь вызов, включая DNS, соединение и чтение тела. Общий клиент [client] так ограничивать
     * нельзя: через него идут воспроизведение и скачивание больших файлов.
     */
    @Volatile
    private var cachedBoundedClient: OkHttpClient = buildBounded(cachedClient)

    private fun buildBounded(base: OkHttpClient): OkHttpClient = base.newBuilder()
        .connectTimeout(BOUNDED_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(BOUNDED_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .callTimeout(BOUNDED_CALL_TIMEOUT_SEC, TimeUnit.SECONDS)
        .build()

    fun boundedClient(): OkHttpClient {
        val base = cachedClient
        val bounded = cachedBoundedClient
        // Пересобираем, если сменился прокси (базовый клиент заменён).
        if (bounded.connectionPool !== base.connectionPool) {
            val nb = buildBounded(base)
            cachedBoundedClient = nb
            return nb
        }
        return bounded
    }

    fun client(): OkHttpClient = cachedClient

    fun buildAuthorizedHeaders(requestBuilder: Request.Builder, includeOrigin: Boolean = true) {
        requestBuilder.header("User-Agent", DESKTOP_USER_AGENT)
        requestBuilder.header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
        val cookie = authCookieStore.getCookieHeader()
        val sapisid = authCookieStore.getSapisid()
        if (!cookie.isNullOrBlank()) {
            requestBuilder.header("Cookie", cookie)
        }
        if (!sapisid.isNullOrBlank()) {
            requestBuilder.header("Authorization", SapisidHashGenerator.generate(sapisid))
            if (includeOrigin) {
                requestBuilder.header("Origin", SapisidHashGenerator.YOUTUBE_ORIGIN)
                requestBuilder.header("Referer", "${SapisidHashGenerator.YOUTUBE_ORIGIN}/")
            }
        }
    }

    private fun buildClient(config: ProxyConfig): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (config.isEnabled) {
            val type = when (config.mode) {
                ProxyMode.HTTP -> Proxy.Type.HTTP
                ProxyMode.SOCKS5 -> Proxy.Type.SOCKS
                ProxyMode.NONE -> Proxy.Type.DIRECT
            }
            if (type != Proxy.Type.DIRECT) {
                builder.proxy(Proxy(type, InetSocketAddress.createUnresolved(config.host, config.port)))
            }
        }

        return builder.build()
    }

    companion object {
        const val BOUNDED_CONNECT_TIMEOUT_SEC = 12L
        const val BOUNDED_READ_TIMEOUT_SEC = 15L
        const val BOUNDED_CALL_TIMEOUT_SEC = 20L
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
