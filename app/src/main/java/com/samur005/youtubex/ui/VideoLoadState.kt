package com.samur005.youtubex.ui

/** Данные карточки, из которой открыли видео: показываются сразу, пока грузятся потоки. */
data class VideoPreview(
    val title: String,
    val channelName: String,
    val thumbnailUrl: String
)

/** Ошибка загрузки видео, показываемая на странице видео вместе с «Повторить» и диагностикой. */
data class VideoLoadError(
    val videoId: String,
    val stage: String,
    val message: String,
    val diagnostics: String,
    /** Показать кнопку «Войти в аккаунт». */
    val needsSignIn: Boolean = false
)

class VideoLoadTimeoutException(val timeoutMs: Long, cause: Throwable?) :
    java.io.IOException("timeout after ${timeoutMs} ms", cause)
