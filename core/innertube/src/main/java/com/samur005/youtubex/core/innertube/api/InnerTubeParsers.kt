package com.samur005.youtubex.core.innertube.api

import com.samur005.youtubex.core.innertube.model.ChannelItem
import com.samur005.youtubex.core.innertube.model.FeedChip
import com.samur005.youtubex.core.innertube.model.VideoItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object InnerTubeParsers {

    fun parseChips(root: JsonElement): List<FeedChip> {
        val result = mutableListOf<FeedChip>()
        val seen = HashSet<String>()
        walkObjects(root) { obj ->
            val chip = obj["chipCloudChipRenderer"]?.jsonObject ?: return@walkObjects
            val title = extractText(chip["text"]) ?: return@walkObjects
            if (title.isNotBlank() && seen.add(title)) {
                val params = chip["navigationEndpoint"]?.jsonObject
                    ?.get("continuationCommand")?.jsonObject
                    ?.get("token")?.jsonPrimitive?.contentOrNull
                result.add(FeedChip(title = title, browseParams = params))
            }
        }
        return result
    }

    fun parseVideos(root: JsonElement, onlyShorts: Boolean = false): List<VideoItem> {
        val result = mutableListOf<VideoItem>()
        val seen = HashSet<String>()

        walkObjects(root) { obj ->
            val renderer = obj["videoRenderer"]?.jsonObject
                ?: obj["gridVideoRenderer"]?.jsonObject
                ?: obj["compactVideoRenderer"]?.jsonObject
                ?: obj["playlistVideoRenderer"]?.jsonObject

            if (renderer != null && !onlyShorts) {
                parseVideoRenderer(renderer)?.let { item ->
                    if (seen.add(item.id)) result.add(item)
                }
            }

            val reel = obj["reelItemRenderer"]?.jsonObject
                ?: obj["shortsLockupViewModel"]?.jsonObject
            if (reel != null) {
                parseShortsRenderer(reel)?.let { item ->
                    if (seen.add(item.id)) result.add(item)
                }
            }
        }
        return result
    }

    fun parseChannels(root: JsonElement): List<ChannelItem> {
        val result = mutableListOf<ChannelItem>()
        val seen = HashSet<String>()
        walkObjects(root) { obj ->
            val entry = obj["guideEntryRenderer"]?.jsonObject
                ?: obj["channelRenderer"]?.jsonObject
                ?: return@walkObjects
            val browseId = entry["navigationEndpoint"]?.jsonObject
                ?.get("browseEndpoint")?.jsonObject
                ?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: entry["channelId"]?.jsonPrimitive?.contentOrNull
                ?: return@walkObjects
            if (!browseId.startsWith("UC")) return@walkObjects
            val title = extractText(entry["formattedTitle"])
                ?: extractText(entry["title"])
                ?: return@walkObjects
            val avatar = extractLastThumbnail(entry["thumbnail"])
            if (title.isNotBlank() && seen.add(browseId)) {
                result.add(ChannelItem(id = browseId, name = title, avatarUrl = avatar))
            }
        }
        return result
    }

    private fun parseVideoRenderer(r: JsonObject): VideoItem? {
        val id = r["videoId"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = extractText(r["title"]) ?: return null
        val channel = extractText(r["ownerText"])
            ?: extractText(r["longBylineText"])
            ?: extractText(r["shortBylineText"])
            ?: ""
        val thumb = extractLastThumbnail(r["thumbnail"])
            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        val duration = extractText(r["lengthText"]) ?: ""
        val views = extractText(r["shortViewCountText"])
            ?: extractText(r["viewCountText"])
            ?: ""
        val published = extractText(r["publishedTimeText"]) ?: ""
        val avatar = extractLastThumbnail(
            r["channelThumbnailSupportedRenderers"]?.jsonObject
                ?.get("channelThumbnailWithLinkRenderer")?.jsonObject
                ?.get("thumbnail")
        )
        val isLive = duration.isBlank() && (
            views.contains("смотрят", ignoreCase = true) ||
                views.contains("watching", ignoreCase = true)
            )
        return VideoItem(
            id = id,
            title = title,
            channelName = channel,
            channelAvatarUrl = avatar,
            thumbnailUrl = normalizeUrl(thumb),
            durationText = duration,
            viewCountText = views,
            publishedText = published,
            isLive = isLive,
            isShort = false
        )
    }

    private fun parseShortsRenderer(r: JsonObject): VideoItem? {
        val id = r["videoId"]?.jsonPrimitive?.contentOrNull
            ?: r["onTap"]?.jsonObject
                ?.get("innertubeCommand")?.jsonObject
                ?.get("reelWatchEndpoint")?.jsonObject
                ?.get("videoId")?.jsonPrimitive?.contentOrNull
            ?: return null
        val title = extractText(r["headline"])
            ?: r["overlayMetadata"]?.jsonObject
                ?.get("primaryText")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
            ?: "Shorts"
        val views = extractText(r["viewCountText"])
            ?: r["overlayMetadata"]?.jsonObject
                ?.get("secondaryText")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
            ?: ""
        val thumb = extractLastThumbnail(r["thumbnail"])
            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        return VideoItem(
            id = id,
            title = title,
            channelName = "Shorts",
            thumbnailUrl = normalizeUrl(thumb),
            viewCountText = views,
            isShort = true
        )
    }

    fun extractText(element: JsonElement?): String? {
        if (element == null) return null
        val obj = element as? JsonObject ?: return null
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        val joined = runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
            .joinToString("")
        return joined.takeIf { it.isNotBlank() }
    }

    private fun extractLastThumbnail(element: JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        val thumbs = obj["thumbnails"] as? JsonArray ?: return null
        return thumbs.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull?.let(::normalizeUrl)
    }

    private fun normalizeUrl(url: String): String =
        if (url.startsWith("//")) "https:$url" else url

    private fun walkObjects(element: JsonElement, visitor: (JsonObject) -> Unit) {
        when (element) {
            is JsonObject -> {
                visitor(element)
                for (value in element.values) {
                    walkObjects(value, visitor)
                }
            }
            is JsonArray -> {
                for (item in element) {
                    walkObjects(item, visitor)
                }
            }
            else -> Unit
        }
    }
}
