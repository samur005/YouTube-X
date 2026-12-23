package com.samur005.youtubex.core.innertube.web

import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

/** Почему не удалось открыть видео нативным плеером. */
enum class VideoFailureKind {
    /** YouTube требует вход / проверку «подтвердите, что вы не бот» (LOGIN_REQUIRED). */
    SIGN_IN_CONFIRM_NOT_BOT,
    OTHER
}

/** Что делать после неудачи нативного извлечения. */
enum class FallbackAction {
    /** Показать обычную ошибку с «Повторить». */
    SHOW_ERROR,
    /** Открыть видео в веб-плеере YouTube с сессией пользователя. */
    OPEN_WEB_PLAYER,
    /** Предложить войти в аккаунт. */
    ASK_SIGN_IN
}

object PlaybackFallbackPolicy {
    const val REMEMBER_MS: Long = 30L * 60 * 1000

    fun classify(t: Throwable?): VideoFailureKind {
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 12) {
            if (cur is SignInConfirmNotBotException) return VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT
            val m = cur.message ?: ""
            if (cur.javaClass.simpleName == "SignInConfirmNotBotException") return VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT
            if (m.contains("LOGIN_REQUIRED") && m.contains("bot", ignoreCase = true)) {
                return VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT
            }
            cur = if (cur.cause === cur) null else cur.cause
            depth++
        }
        return VideoFailureKind.OTHER
    }

    fun decide(kind: VideoFailureKind, signedIn: Boolean): FallbackAction = when {
        kind != VideoFailureKind.SIGN_IN_CONFIRM_NOT_BOT -> FallbackAction.SHOW_ERROR
        signedIn -> FallbackAction.OPEN_WEB_PLAYER
        else -> FallbackAction.ASK_SIGN_IN
    }

    /** Пропускать ли нативное извлечение и сразу открывать веб-плеер. */
    fun skipNativeExtraction(
        signedIn: Boolean,
        rememberedAtMs: Long,
        nowMs: Long,
        forceNative: Boolean
    ): Boolean {
        if (!signedIn || forceNative || rememberedAtMs <= 0L) return false
        val age = nowMs - rememberedAtMs
        return age in 0 until REMEMBER_MS
    }

    /** После входа повторить то же видео, если вход был запрошен из-за этого видео. */
    fun shouldRetryAfterSignIn(pendingVideoId: String?, signedInNow: Boolean): Boolean =
        signedInNow && !pendingVideoId.isNullOrBlank()
}
