package com.samur005.youtubex.core.innertube.newpipe

import com.samur005.youtubex.core.innertube.auth.AuthCookieStore
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import okhttp3.Call
import java.io.IOException
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeXDownloader @Inject constructor(
    private val httpClient: YouTubeHttpClient,
    private val authCookieStore: AuthCookieStore
) : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBody = when {
            dataToSend != null -> dataToSend.toRequestBody(null)
            method.equals("POST", ignoreCase = true) || method.equals("PUT", ignoreCase = true) ->
                ByteArray(0).toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            else -> null
        }

        val okBuilder = okhttp3.Request.Builder()
            .method(method, requestBody)
            .url(url)
            .header("User-Agent", YouTubeHttpClient.DESKTOP_USER_AGENT)

        for ((headerName, values) in headers) {
            if (values.size > 1) {
                okBuilder.removeHeader(headerName)
                values.forEach { okBuilder.addHeader(headerName, it) }
            } else if (values.size == 1) {
                okBuilder.header(headerName, values[0])
            }
        }

        if (url.contains("youtube.com", ignoreCase = true)) {
            val cookie = authCookieStore.getCookieHeader()
            if (!cookie.isNullOrBlank()) {
                okBuilder.header("Cookie", cookie)
            }
        }

        val call = httpClient.boundedClient().newCall(okBuilder.build())
        activeCalls.add(call)
        return try {
            call.execute().use { response ->
                if (response.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", url)
                }
                val bodyString = response.body?.string() ?: ""
                val latestUrl = response.request.url.toString()
                Response(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    bodyString,
                    latestUrl
                )
            }
        } finally {
            activeCalls.remove(call)
        }
    }

    /**
     * Прерывает все выполняющиеся сейчас запросы извлечения. Нужно для общего таймаута:
     * NewPipeExtractor делает блокирующие вызовы и не реагирует на отмену корутины,
     * а отмена OkHttp-вызова немедленно разблокирует поток с IOException.
     */
    fun cancelActiveCalls() {
        activeCalls.toList().forEach { runCatching { it.cancel() } }
    }

    private val activeCalls: MutableSet<Call> = Collections.synchronizedSet(HashSet())
}
