package com.samur005.youtubex.update

import org.json.JSONArray
import org.json.JSONObject

/** Релиз GitHub, подходящий для обновления. */
data class ReleaseInfo(
    val tagName: String,
    val version: AppVersion,
    val title: String,
    val notes: String,
    val assetName: String,
    val assetUrl: String,
    val assetSize: Long,
    /** SHA-256 из поля digest API (без префикса "sha256:"), если GitHub его отдал. */
    val sha256: String?
)

sealed class ReleaseParseResult {
    data class Ok(val release: ReleaseInfo) : ReleaseParseResult()
    /** Релизов нет (HTTP 404 у /releases/latest) или нет подходящего APK. */
    data class NoRelease(val reason: String) : ReleaseParseResult()
    data class Invalid(val reason: String) : ReleaseParseResult()
}

object ReleaseParser {
    val ASSET_REGEX = Regex("^YouTube-X-v(.+)\\.apk$")

    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key, null)

    private fun JSONObject.bool(key: String): Boolean? =
        if (!has(key) || isNull(key)) null else optBoolean(key)

    /** Разбирает ответ GET /repos/{owner}/{repo}/releases/latest. */
    fun parseLatest(body: String): ReleaseParseResult {
        val obj = try {
            JSONObject(body)
        } catch (e: Exception) {
            null
        } ?: return ReleaseParseResult.Invalid("ответ GitHub не является JSON-объектом")
        return parseRelease(obj)
    }

    /** Разбирает ответ GET /repos/{owner}/{repo}/releases и берёт первый подходящий стабильный релиз. */
    fun parseList(body: String): ReleaseParseResult {
        val arr = try {
            JSONArray(body)
        } catch (e: Exception) {
            null
        } ?: return ReleaseParseResult.Invalid("ответ GitHub не является JSON-массивом")
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.bool("draft") == true || obj.bool("prerelease") == true) continue
            val r = parseRelease(obj)
            if (r is ReleaseParseResult.Ok) return r
        }
        return ReleaseParseResult.NoRelease("нет стабильных релизов с APK YouTube-X-v*.apk")
    }

    fun parseRelease(obj: JSONObject): ReleaseParseResult {
        if (obj.bool("draft") == true) return ReleaseParseResult.NoRelease("последний релиз — черновик")
        if (obj.bool("prerelease") == true) return ReleaseParseResult.NoRelease("последний релиз — предварительный")
        val tag = obj.str("tag_name") ?: return ReleaseParseResult.Invalid("нет tag_name")
        val assets = obj["assets"] as? JSONArray ?: return ReleaseParseResult.NoRelease("у релиза нет файлов")
        var chosen: JSONObject? = null
        for (i in 0 until assets.length()) {
            val ao = assets.optJSONObject(i) ?: continue
            val name = ao.str("name") ?: continue
            if (!ASSET_REGEX.matches(name)) continue
            if (ao.str("state")?.let { it != "uploaded" } == true) continue
            chosen = ao
            // Предпочитаем файл, версия которого совпадает с тегом.
            val v = ASSET_REGEX.find(name)?.groupValues?.get(1)
            if (AppVersion.parse(v) != null && AppVersion.parse(v) == AppVersion.parse(tag)) break
        }
        val asset = chosen ?: return ReleaseParseResult.NoRelease("в релизе $tag нет APK YouTube-X-v*.apk")
        val assetName = asset.str("name")!!
        val url = asset.str("browser_download_url") ?: return ReleaseParseResult.Invalid("у файла нет ссылки")
        val tagVersion = AppVersion.parse(tag)
        val assetVersion = AppVersion.parse(ASSET_REGEX.find(assetName)?.groupValues?.get(1))
        val version = tagVersion ?: assetVersion
            ?: return ReleaseParseResult.Invalid("не удалось определить версию релиза $tag")
        val digest = asset.str("digest")?.trim()?.lowercase()
        val sha = digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
            ?.takeIf { it.matches(Regex("^[0-9a-f]{64}$")) }
        return ReleaseParseResult.Ok(
            ReleaseInfo(
                tagName = tag,
                version = version,
                title = obj.str("name")?.takeIf { it.isNotBlank() } ?: tag,
                notes = obj.str("body").orEmpty(),
                assetName = assetName,
                assetUrl = url,
                assetSize = asset.optLong("size", -1L),
                sha256 = sha
            )
        )
    }
}
