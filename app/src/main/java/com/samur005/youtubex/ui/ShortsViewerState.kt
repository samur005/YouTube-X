package com.samur005.youtubex.ui

import com.samur005.youtubex.core.innertube.model.VideoItem

/** Состояние полноэкранной листалки Shorts. */
data class ShortsViewerState(
    /** Порядок Shorts, первый — тот, который открыли. */
    val queue: List<String>,
    val items: Map<String, VideoItem>,
    /** true — используется страница YouTube Shorts в WebView (после LOGIN_REQUIRED). */
    val webMode: Boolean,
    val signedIn: Boolean,
    /** Нативное извлечение получило LOGIN_REQUIRED, а пользователь не вошёл. */
    val nativeFailedBotCheck: Boolean = false
)
