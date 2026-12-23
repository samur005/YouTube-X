package com.samur005.youtubex.core.innertube.vanced

import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

enum class SponsorCategory(
    val apiName: String,
    val label: String,
    val shortLabel: String,
    val enabledByDefault: Boolean,
    val colorArgb: Long
) {
    SPONSOR("sponsor", "Спонсорские вставки", "Спонсор", true, 0xFF00D400),
    SELFPROMO("selfpromo", "Самореклама", "Самореклама", true, 0xFFFFFF00),
    INTERACTION("interaction", "Напоминания о подписке/лайке", "Напоминание", true, 0xFFCC00FF),
    INTRO("intro", "Интро", "Интро", false, 0xFF00FFFF),
    OUTRO("outro", "Аутро", "Аутро", false, 0xFF0202ED),
    PREVIEW("preview", "Превью/нарезки", "Превью", false, 0xFF008FD6),
    MUSIC_OFFTOPIC("music_offtopic", "Немузыкальные фрагменты в клипах", "Не музыка", false, 0xFFFF9900);

    companion object {
        val defaultEnabled: Set<SponsorCategory> = entries.filter { it.enabledByDefault }.toSet()

        fun fromApi(name: String?): SponsorCategory? = entries.firstOrNull { it.apiName == name }
    }
}

data class SponsorSegment(
    val uuid: String,
    val category: SponsorCategory,
    val startMs: Long,
    val endMs: Long
)

/**
 * Клиент открытого API SponsorBlock. Запросы идут через общий OkHttpClient приложения,
 * поэтому настройки прокси применяются автоматически.
 * Для приватности используется hash-prefix API: серверу отправляются только первые
 * 4 символа SHA-256 от videoID.
 */
@Singleton
class SponsorBlockClient @Inject constructor(
    private val httpClient: YouTubeHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getSegments(videoId: String, categories: Set<SponsorCategory>): List<SponsorSegment> =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank() || categories.isEmpty()) return@withContext emptyList()
            val hashPrefix = sha256Hex(videoId).take(4)
            val categoriesJson = categories.joinToString(prefix = "[", postfix = "]") { "\"${it.apiName}\"" }
            val url = "$BASE_URL/api/skipSegments/$hashPrefix".toHttpUrl().newBuilder()
                .addQueryParameter("categories", categoriesJson)
                .addQueryParameter("actionTypes", "[\"skip\"]")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "YouTube-X")
                .get()
                .build()
            runCatching {
                httpClient.client().newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList<SponsorSegment>()
                    val body = response.body?.string().orEmpty()
                    parse(body, videoId)
                }
            }.getOrDefault(emptyList())
        }

    private fun parse(body: String, videoId: String): List<SponsorSegment> {
        if (body.isBlank()) return emptyList()
        val root = json.parseToJsonElement(body)
        val arr = root as? JsonArray ?: return emptyList()
        val result = mutableListOf<SponsorSegment>()
        arr.forEach { entry ->
            val obj = entry as? JsonObject ?: return@forEach
            if (obj["videoID"]?.jsonPrimitive?.contentOrNull != videoId) return@forEach
            val segments = obj["segments"] as? JsonArray ?: return@forEach
            segments.forEach { segEl ->
                val seg = segEl as? JsonObject ?: return@forEach
                val actionType = seg["actionType"]?.jsonPrimitive?.contentOrNull
                if (actionType != null && actionType != "skip") return@forEach
                val category = SponsorCategory.fromApi(seg["category"]?.jsonPrimitive?.contentOrNull)
                    ?: return@forEach
                val times = seg["segment"]?.jsonArray ?: return@forEach
                if (times.size < 2) return@forEach
                val start = times[0].jsonPrimitive.doubleOrNull ?: return@forEach
                val end = times[1].jsonPrimitive.doubleOrNull ?: return@forEach
                if (end <= start) return@forEach
                val uuid = seg["UUID"]?.jsonPrimitive?.contentOrNull ?: "$start-$end-${category.apiName}"
                result.add(
                    SponsorSegment(
                        uuid = uuid,
                        category = category,
                        startMs = (start * 1000).toLong(),
                        endMs = (end * 1000).toLong()
                    )
                )
            }
        }
        return result.sortedBy { it.startMs }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val BASE_URL = "https://sponsor.ajay.app"
    }
}
