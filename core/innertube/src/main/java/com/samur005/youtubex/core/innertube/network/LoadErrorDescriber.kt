package com.samur005.youtubex.core.innertube.network

import kotlinx.serialization.SerializationException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Понятное пользователю описание ошибки загрузки с короткой технической деталью. */
object LoadErrorDescriber {

    class HttpStatusException(val code: Int, val endpoint: String) :
        IOException("HTTP ${code} ($endpoint)")

    fun describe(errors: List<Throwable>, emptyMessage: String = "YouTube вернул пустой список"): String {
        if (errors.isEmpty()) return "$emptyMessage. Техническая деталь: данные получены, но список пуст."
        val http = errors.filterIsInstance<HttpStatusException>().firstOrNull()
        if (http != null) {
            val hint = when (http.code) {
                429 -> "слишком много запросов"
                403 -> "доступ запрещён"
                400 -> "запрос отклонён"
                in 500..599 -> "ошибка на стороне YouTube"
                else -> "неожиданный ответ"
            }
            return "YouTube отклонил запрос: HTTP ${http.code} ($hint). Техническая деталь: ${http.endpoint}"
        }
        val recaptcha = errors.filterIsInstance<ReCaptchaException>().firstOrNull()
        if (recaptcha != null) {
            return "YouTube требует проверку (captcha / HTTP 429). Техническая деталь: ${recaptcha.javaClass.simpleName}"
        }
        val net = errors.firstOrNull { it is IOException && it !is HttpStatusException }
        if (net != null) {
            val what = when (net) {
                is UnknownHostException -> "нет соединения или не удаётся найти сервер (DNS)"
                is SocketTimeoutException, is InterruptedIOException -> "превышено время ожидания"
                is ConnectException, is NoRouteToHostException -> "не удалось подключиться"
                is SSLException -> "ошибка защищённого соединения (TLS)"
                else -> "ошибка сети"
            }
            return "Нет связи с YouTube: $what. Проверьте интернет или прокси в настройках. Техническая деталь: ${short(net)}"
        }
        val content = errors.filterIsInstance<ContentNotAvailableException>().firstOrNull()
        if (content != null) {
            return "YouTube не отдал данные: ${content.message ?: "контент недоступен"}. Техническая деталь: ${content.javaClass.simpleName}"
        }
        val parse = errors.firstOrNull { it is ParsingException || it is SerializationException || it is ExtractionException }
        if (parse != null) {
            return "Не удалось разобрать ответ YouTube. Техническая деталь: ${short(parse)}"
        }
        return "$emptyMessage. Техническая деталь: ${short(errors.first())}"
    }

    private fun short(t: Throwable): String {
        val msg = t.message?.replace('\n', ' ')?.take(140).orEmpty()
        return if (msg.isBlank()) t.javaClass.simpleName else "${t.javaClass.simpleName}: $msg"
    }
}
