package com.samur005.youtubex.core.innertube.api

import com.samur005.youtubex.core.innertube.network.LoadErrorDescriber
import com.samur005.youtubex.core.innertube.network.YouTubeHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InnerTubeClient @Inject constructor(
    private val httpClient: YouTubeHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun browse(browseId: String, continuation: String? = null): JsonElement =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("context", buildWebContext())
                if (continuation != null) {
                    put("continuation", continuation)
                } else {
                    put("browseId", browseId)
                }
            }
            postInnerTube("browse", payload)
        }

    suspend fun search(query: String): JsonElement = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebContext())
            put("query", query)
        }
        postInnerTube("search", payload)
    }

    suspend fun guide(): JsonElement = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildWebContext())
        }
        postInnerTube("guide", payload)
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&hl=ru&q=$encoded"
        val reqBuilder = Request.Builder().url(url).get()
        httpClient.buildAuthorizedHeaders(reqBuilder, includeOrigin = false)
        httpClient.client().newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val start = raw.indexOf('[')
            val end = raw.lastIndexOf(']')
            if (start < 0 || end <= start) return@withContext emptyList()
            val jsonStr = raw.substring(start, end + 1)
            val arr = runCatching { json.parseToJsonElement(jsonStr).jsonArray }.getOrNull()
                ?: return@withContext emptyList()
            val items = arr.getOrNull(1) as? JsonArray ?: return@withContext emptyList()
            items.mapNotNull { entry ->
                (entry as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull
            }
        }
    }

    private fun buildWebContext(): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", "WEB")
            put("clientVersion", "2.20250115.01.00")
            put("hl", "ru")
            put("gl", "RU")
            put("platform", "DESKTOP")
        }
    }

    private fun postInnerTube(endpoint: String, body: JsonObject): JsonElement {
        val url = "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", "2.20250115.01.00")
        httpClient.buildAuthorizedHeaders(reqBuilder, includeOrigin = true)

        httpClient.client().newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw LoadErrorDescriber.HttpStatusException(resp.code, "InnerTube $endpoint")
            }
            if (raw.isBlank()) {
                error("InnerTube $endpoint: пустой ответ (HTTP ${resp.code})")
            }
            return json.parseToJsonElement(raw)
        }
    }
}
