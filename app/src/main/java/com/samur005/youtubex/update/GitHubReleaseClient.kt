package com.samur005.youtubex.update

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed class CheckOutcome {
    data class Release(val info: ReleaseInfo) : CheckOutcome()
    data class NoRelease(val message: String) : CheckOutcome()
    data class Failed(val kind: FailureKind, val message: String) : CheckOutcome()
}

enum class FailureKind { UNREACHABLE, FORBIDDEN, RATE_LIMIT, HTTP, INVALID_RESPONSE }

/**
 * Обращения к GitHub через HTTP-клиент приложения (учитывает настройки прокси).
 * У каждого запроса есть общий лимит времени, поэтому недоступный GitHub не может ничего задержать надолго.
 */
class GitHubReleaseClient(
    /** HTTP-клиент приложения (с учётом прокси). */
    private val clientProvider: () -> OkHttpClient,
    private val apiBase: String = DEFAULT_API_BASE,
    private val repo: String = DEFAULT_REPO,
    /** Разрешать http только для локального тестового сервера. В приложении всегда false. */
    private val allowInsecureForTests: Boolean = false
) {
    companion object {
        const val DEFAULT_API_BASE = "https://api.github.com"
        const val DEFAULT_REPO = "samur005/YouTube-X"
        private const val UA = "YouTube-X-Updater"
    }

    private fun api(): OkHttpClient = clientProvider().newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun downloader(): OkHttpClient = clientProvider().newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    private fun httpsOk(url: String) = url.startsWith("https://", true) || allowInsecureForTests

    fun checkLatest(): CheckOutcome {
        val latestUrl = "$apiBase/repos/$repo/releases/latest"
        return try {
            val (code, body, headers) = get(latestUrl)
            when (code) {
                200 -> when (val r = ReleaseParser.parseLatest(body)) {
                    is ReleaseParseResult.Ok -> CheckOutcome.Release(r.release)
                    is ReleaseParseResult.Invalid -> CheckOutcome.Failed(FailureKind.INVALID_RESPONSE, "Не удалось разобрать ответ GitHub")
                    is ReleaseParseResult.NoRelease -> fromList()
                }
                404 -> fromList()
                403, 429 -> forbidden(code, headers)
                else -> CheckOutcome.Failed(FailureKind.HTTP, "GitHub ответил HTTP $code")
            }
        } catch (e: IOException) {
            unreachable(e)
        } catch (t: Throwable) {
            CheckOutcome.Failed(FailureKind.INVALID_RESPONSE, "Ошибка проверки: ${t.javaClass.simpleName}")
        }
    }

    /** /releases/latest отдаёт 404, если стабильных релизов нет; смотрим список, чтобы отличить «нет релизов» от ошибки. */
    private fun fromList(): CheckOutcome {
        val (code, body, headers) = get("$apiBase/repos/$repo/releases?per_page=20")
        return when (code) {
            200 -> when (val r = ReleaseParser.parseList(body)) {
                is ReleaseParseResult.Ok -> CheckOutcome.Release(r.release)
                is ReleaseParseResult.NoRelease -> CheckOutcome.NoRelease("Подходящих релизов пока нет")
                is ReleaseParseResult.Invalid -> CheckOutcome.Failed(FailureKind.INVALID_RESPONSE, "Не удалось разобрать ответ GitHub")
            }
            404 -> CheckOutcome.NoRelease("Репозиторий или релизы не найдены (HTTP 404)")
            403, 429 -> forbidden(code, headers)
            else -> CheckOutcome.Failed(FailureKind.HTTP, "GitHub ответил HTTP $code")
        }
    }

    private fun forbidden(code: Int, headers: Map<String, String>): CheckOutcome {
        val remaining = headers["x-ratelimit-remaining"]
        return if (code == 429 || remaining == "0") {
            CheckOutcome.Failed(FailureKind.RATE_LIMIT, "GitHub временно ограничил число запросов (HTTP $code). Попробуйте позже.")
        } else {
            CheckOutcome.Failed(FailureKind.FORBIDDEN, "GitHub отказал в доступе (HTTP $code)")
        }
    }

    private fun unreachable(e: IOException): CheckOutcome {
        val what = when (e) {
            is UnknownHostException -> "не удаётся найти сервер GitHub (DNS)"
            is SocketTimeoutException, is InterruptedIOException -> "превышено время ожидания"
            is ConnectException, is NoRouteToHostException -> "не удалось подключиться"
            is SSLException -> "ошибка защищённого соединения"
            else -> e.javaClass.simpleName
        }
        return CheckOutcome.Failed(
            FailureKind.UNREACHABLE,
            "GitHub недоступен: $what. Без VPN GitHub часто недоступен — включите VPN или прокси."
        )
    }

    private fun get(url: String): Triple<Int, String, Map<String, String>> {
        if (!httpsOk(url)) throw IOException("non-https url")
        val req = Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", UA)
            .build()
        api().newCall(req).execute().use { resp ->
            val h = resp.headers.names().associateWith { resp.header(it)?.lowercase() ?: "" }
                .mapKeys { it.key.lowercase() }
            return Triple(resp.code, resp.body?.string().orEmpty(), h)
        }
    }

    class DownloadException(message: String, val permanent: Boolean = false) : IOException(message)

    /**
     * Скачивает APK в [part] с докачкой (Range), если часть уже есть. Возвращает список URL
     * (исходный и после перенаправлений) для проверки HTTPS. При ошибке частичный файл сохраняется
     * для следующей попытки, кроме случая, когда сервер отдал не то.
     */
    fun download(url: String, part: File, expectedSize: Long, onProgress: (downloaded: Long, total: Long) -> Unit): List<String> {
        if (!httpsOk(url)) throw DownloadException("Ссылка на файл не HTTPS", permanent = true)
        var existing = if (part.exists()) part.length() else 0L
        if (expectedSize > 0 && existing >= expectedSize) {
            if (existing == expectedSize) return listOf(url)
            part.delete(); existing = 0L
        }
        val rb = Request.Builder().url(url).header("User-Agent", UA).header("Accept", "application/octet-stream")
        if (existing > 0) rb.header("Range", "bytes=$existing-")
        downloader().newCall(rb.build()).execute().use { resp ->
            val chain = mutableListOf<String>()
            var prior = resp.priorResponse
            val priors = mutableListOf<String>()
            while (prior != null) { priors.add(0, prior.request.url.toString()); prior = prior.priorResponse }
            chain.addAll(priors)
            chain.add(resp.request.url.toString())
            if (!allowInsecureForTests && chain.any { !it.startsWith("https://", true) }) {
                part.delete()
                throw DownloadException("Перенаправление на не-HTTPS адрес", permanent = true)
            }
            when (resp.code) {
                200 -> { existing = 0L }
                206 -> { /* продолжаем */ }
                416 -> { part.delete(); throw DownloadException("Сервер отклонил докачку, повторите") }
                403, 404 -> throw DownloadException("Файл обновления недоступен (HTTP ${resp.code})", permanent = resp.code == 404)
                else -> throw DownloadException("Сервер ответил HTTP ${resp.code}")
            }
            val body = resp.body ?: throw DownloadException("Пустой ответ сервера")
            val total = if (expectedSize > 0) expectedSize else body.contentLength().let { if (it > 0) it + existing else -1L }
            part.parentFile?.mkdirs()
            FileOutputStream(part, existing > 0 && resp.code == 206).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var done = existing
                    onProgress(done, total)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            if (expectedSize > 0 && part.length() != expectedSize) {
                if (part.length() > expectedSize) part.delete()
                throw DownloadException("Загрузка прервана (${part.length()} из $expectedSize байт)")
            }
            return chain
        }
    }
}
