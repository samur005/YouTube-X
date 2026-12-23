package com.samur005.youtubex.core.innertube.vanced

import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class VideoVotes(
    val likes: Long,
    val dislikes: Long
)

/** Return YouTube Dislike API через общий OkHttpClient (с учётом прокси). */
@Singleton
class ReturnYouTubeDislikeClient @Inject constructor(
    private val httpClient: YouTubeHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getVotes(videoId: String): VideoVotes? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val url = "https://returnyoutubedislikeapi.com/votes".toHttpUrl().newBuilder()
            .addQueryParameter("videoId", videoId)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "YouTube-X")
            .get()
            .build()
        runCatching {
            httpClient.client().newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val obj = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                val likes = obj["likes"]?.jsonPrimitive?.longOrNull ?: 0L
                val dislikes = obj["dislikes"]?.jsonPrimitive?.longOrNull ?: return@use null
                VideoVotes(likes = likes, dislikes = dislikes)
            }
        }.getOrNull()
    }
}

fun formatCompactCount(value: Long): String {
    fun fmt(v: Double, suffix: String): String {
        val rounded = if (v >= 100) v.toLong().toString() else {
            val s = String.format(java.util.Locale.US, "%.1f", v)
            s.removeSuffix(".0").replace('.', ',')
        }
        return "$rounded $suffix"
    }
    return when {
        value >= 1_000_000_000L -> fmt(value / 1_000_000_000.0, "млрд")
        value >= 1_000_000L -> fmt(value / 1_000_000.0, "млн")
        value >= 1_000L -> fmt(value / 1_000.0, "тыс.")
        else -> value.toString()
    }
}
