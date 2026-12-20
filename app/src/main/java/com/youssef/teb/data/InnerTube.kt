package com.youssef.teb.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Minimal InnerTube client for the two things NewPipe Extractor does not cover:
 * the Shorts reel sequence, and search sorted by upload date.
 */
object InnerTube {

    private const val BASE = "https://www.youtube.com/youtubei/v1/"
    private const val CLIENT_VERSION = "2.20261217.11.00"
    private val JSON = "application/json".toMediaType()

    data class ReelPage(val items: List<VideoItem>, val token: String?)

    /**
     * YouTube keys anonymous feeds on visitorData. Reusing one id makes the Shorts feed
     * hand back the same reels, so a session starts by asking for a fresh id.
     */
    @Volatile
    private var visitor: String? = null

    /** Last HTTP status / failure seen by [post], for the on-screen diagnostics. */
    @Volatile
    var lastStatus: Int = 0
        private set

    @Volatile
    var lastError: String? = null
        private set

    fun visitorId(): String? = visitor

    fun freshVisitor(): String? {
        val body = JSONObject().put("context", context(withVisitor = false))
        val request = okhttp3.Request.Builder()
            .url(BASE + "visitor_id?prettyPrint=false")
            .post(body.toString().toRequestBody(JSON))
            .header("User-Agent", NewPipeDownloader.USER_AGENT)
            .header("Accept-Language", "ar,en;q=0.8")
            .build()
        val id = try {
            YouTubeHttp.client.newCall(request).execute().use { response ->
                val text = response.body?.string()
                if (text.isNullOrBlank()) null
                else JSONObject(text).optJSONObject("responseContext")?.optString("visitorData")
            }
        } catch (error: Exception) {
            null
        }?.takeIf { it.isNotBlank() }
        if (id != null) visitor = id
        return id
    }

    private fun context(withVisitor: Boolean = true): JSONObject {
        val client = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "ar")
            .put("gl", "MA")
        if (withVisitor) visitor?.let { client.put("visitorData", it) }
        return JSONObject().put("client", client)
    }

    private fun post(path: String, body: JSONObject): JSONObject? {
        return try {
            val builder = okhttp3.Request.Builder()
                .url(BASE + path + "?prettyPrint=false")
                .post(body.toString().toRequestBody(JSON))
                .header("User-Agent", NewPipeDownloader.USER_AGENT)
                .header("Accept-Language", "ar,en;q=0.8")
                .header("Origin", "https://www.youtube.com")
            visitor?.let { builder.header("X-Goog-Visitor-Id", it) }
            YouTubeHttp.client.newCall(builder.build()).execute().use { response ->
                lastStatus = response.code
                if (!response.isSuccessful) {
                    lastError = path + " → HTTP " + response.code
                    return null
                }
                val text = response.body?.string() ?: return null
                val json = JSONObject(text)
                json.optJSONObject("responseContext")
                    ?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { visitor = it }
                json
            }
        } catch (error: Exception) {
            lastError = path + " → " + (error.message ?: error::class.java.simpleName)
            null
        }
    }

    private fun collectVideos(node: Any?, out: MutableList<JSONObject>, depth: Int = 0) {
        if (depth > 16) return
        when (node) {
            is JSONObject -> {
                val video = node.optJSONObject("videoRenderer")
                    ?: node.optJSONObject("gridVideoRenderer")
                    ?: node.optJSONObject("compactVideoRenderer")
                if (video != null) out.add(video)
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectVideos(node.opt(keys.next()), out, depth + 1)
                }
            }
            is JSONArray -> {
                for (index in 0 until node.length()) {
                    collectVideos(node.opt(index), out, depth + 1)
                }
            }
        }
    }

    private fun textOf(obj: JSONObject?, key: String): String {
        val value = obj?.optJSONObject(key) ?: return ""
        value.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        val runs = value.optJSONArray("runs") ?: return ""
        val builder = StringBuilder()
        for (index in 0 until runs.length()) {
            builder.append(runs.optJSONObject(index)?.optString("text").orEmpty())
        }
        return builder.toString()
    }

    private fun parseCount(raw: String): Long {
        if (raw.isBlank()) return 0
        val digits = raw.filter { it.isDigit() || it == '.' || it == ',' }
            .replace(",", "")
        val number = digits.toDoubleOrNull() ?: return 0
        val multiplier = when {
            raw.contains("مليون") || raw.contains("M") -> 1_000_000.0
            raw.contains("ألف") || raw.contains("K") -> 1_000.0
            else -> 1.0
        }
        return (number * multiplier).toLong()
    }

    private fun parseDuration(raw: String): Long {
        if (raw.isBlank()) return 0
        val parts = raw.split(":")
        var seconds = 0L
        for (part in parts) {
            val value = part.trim().toLongOrNull() ?: return 0
            seconds = seconds * 60 + value
        }
        return seconds
    }

    private fun thumbOf(obj: JSONObject?): String? {
        val thumbs = obj?.optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: return null
        if (thumbs.length() == 0) return null
        return thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
    }

    /**
     * Newer responses wrap results in lockupViewModel instead of videoRenderer.
     * Reads both shapes.
     */
    private fun lockupItems(json: JSONObject): List<VideoItem> {
        val lockups = ArrayList<JSONObject>()
        collectByKey(json, "lockupViewModel", lockups)
        val out = ArrayList<VideoItem>(lockups.size)
        for (lockup in lockups) {
            val raw = lockup.optString("contentId")
            val id = if (raw.length == 11 && !raw.startsWith("UC")) raw else ""
            if (id.isBlank()) continue

            val metadata = lockup.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            val title = metadata?.optJSONObject("title")?.optString("content").orEmpty()
            val rows = metadata?.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")
                ?.optJSONArray("metadataRows")
            val texts = ArrayList<String>()
            if (rows != null) {
                for (index in 0 until rows.length()) {
                    val parts = rows.optJSONObject(index)?.optJSONArray("metadataParts") ?: continue
                    for (part in 0 until parts.length()) {
                        parts.optJSONObject(part)?.optJSONObject("text")?.optString("content")
                            ?.takeIf { it.isNotBlank() }
                            ?.let { texts.add(it) }
                    }
                }
            }

            val sources = lockup.optJSONObject("contentImage")?.optJSONObject("thumbnailViewModel")
                ?.optJSONObject("image")?.optJSONArray("sources")
            val thumb = if (sources != null && sources.length() > 0) {
                sources.optJSONObject(sources.length() - 1)?.optString("url")
            } else {
                null
            }

            out.add(
                VideoItem(
                    id = id,
                    title = title,
                    channel = texts.getOrNull(0).orEmpty(),
                    channelAvatar = null,
                    views = parseCount(texts.getOrNull(1).orEmpty()),
                    uploaded = texts.getOrNull(2)?.takeIf { it.isNotBlank() },
                    uploadedAt = 0L,
                    duration = 0,
                    thumbnail = thumb
                )
            )
        }
        return out
    }

    /** Continuation token from the result container that actually holds the list. */
    private fun listContinuation(json: JSONObject): String? {
        val containers = listOf(
            "richGridRenderer", "secondaryResults", "sectionListRenderer",
            "gridRenderer", "itemSectionRenderer", "reelShelfRenderer", "shelfRenderer"
        )
        for (name in containers) {
            val found = ArrayList<JSONObject>()
            collectByKey(json, name, found)
            for (container in found) {
                val tokens = ArrayList<JSONObject>()
                collectByKey(container, "continuationCommand", tokens)
                for (token in tokens) {
                    val value = token.optString("token")
                    if (value.isNotBlank()) return value
                }
                val array = container.optJSONArray("continuations") ?: continue
                for (index in 0 until array.length()) {
                    val next = array.optJSONObject(index)?.optJSONObject("nextContinuationData")
                        ?.optString("continuation")
                    if (!next.isNullOrBlank()) return next
                }
            }
        }
        return null
    }

    /** Related videos for a watch page, from the /next endpoint. */
    fun related(videoId: String): List<VideoItem> {
        val body = JSONObject().put("context", context()).put("videoId", videoId)
        val json = post("next", body) ?: return emptyList()
        val found = ArrayList<JSONObject>()
        collectVideos(json, found)
        if (found.isNotEmpty()) {
            return found.mapNotNull { video ->
                val id = video.optString("videoId")
                if (id.length != 11) return@mapNotNull null
                VideoItem(
                    id = id,
                    title = textOf(video, "title"),
                    channel = textOf(video, "longBylineText").ifBlank { textOf(video, "ownerText") },
                    channelAvatar = null,
                    views = parseCount(textOf(video, "viewCountText")),
                    uploaded = textOf(video, "publishedTimeText").ifBlank { null },
                    uploadedAt = 0L,
                    duration = parseDuration(video.optJSONObject("lengthText")?.optString("simpleText").orEmpty()),
                    thumbnail = thumbOf(video)
                )
            }
        }
        return lockupItems(json)
    }

    /** browse endpoint: kiosk rows, channel uploads, podcasts, live. */
    fun browse(browseId: String, params: String? = null, continuation: String? = null): Page {
        val body = JSONObject().put("context", context())
        if (continuation != null) {
            body.put("continuation", continuation)
        } else {
            body.put("browseId", browseId)
            if (params != null) body.put("params", params)
        }
        val json = post("browse", body) ?: return Page(emptyList(), null)

        val found = ArrayList<JSONObject>()
        collectVideos(json, found)
        val legacy = found.mapNotNull { video ->
            val id = video.optString("videoId")
            if (id.isBlank()) return@mapNotNull null
            VideoItem(
                id = id,
                title = textOf(video, "title"),
                channel = textOf(video, "ownerText"),
                channelAvatar = null,
                views = parseCount(textOf(video, "viewCountText")),
                uploaded = textOf(video, "publishedTimeText").ifBlank { null },
                uploadedAt = 0L,
                duration = parseDuration(video.optJSONObject("lengthText")?.optString("simpleText").orEmpty()),
                thumbnail = thumbOf(video)
            )
        }
        val items = if (legacy.isNotEmpty()) legacy else lockupItems(json)
        return Page(items, listContinuation(json))
    }

    /** Search videos. newest = sort by upload date, otherwise relevance. */
    fun search(query: String, newest: Boolean, continuation: String? = null): Page {
        val body = JSONObject().put("context", context())
        if (continuation != null) {
            body.put("continuation", continuation)
        } else {
            body.put("query", query)
            if (newest) body.put("params", "CAI%3D")
        }
        val json = post("search", body) ?: return Page(emptyList(), null)
        val found = ArrayList<JSONObject>()
        collectVideos(json, found)
        val items = found.mapNotNull { video ->
            val id = video.optString("videoId")
            if (id.isBlank()) return@mapNotNull null
            VideoItem(
                id = id,
                title = textOf(video, "title"),
                channel = textOf(video, "ownerText"),
                channelAvatar = runCatching {
                    video.optJSONObject("channelThumbnailSupportedRenderers")
                        ?.optJSONObject("channelThumbnailWithLinkRenderer")
                        ?.optJSONObject("thumbnail")
                        ?.optJSONArray("thumbnails")
                        ?.optJSONObject(0)
                        ?.optString("url")
                }.getOrNull(),
                views = parseCount(textOf(video, "viewCountText")),
                uploaded = textOf(video, "publishedTimeText").ifBlank { null },
                uploadedAt = 0L,
                duration = parseDuration(video.optJSONObject("lengthText")?.optString("simpleText").orEmpty()),
                thumbnail = thumbOf(video)
            )
        }
        val merged = if (items.isNotEmpty()) items else lockupItems(json)
        return Page(merged, listContinuation(json))
    }

    private fun nextToken(json: JSONObject): String? {
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.opt(key)
            when (value) {
                is JSONObject -> {
                    if (key == "continuationCommand") {
                        val token = value.optString("token")
                        if (token.isNotBlank()) return token
                    }
                    nextToken(value)?.let { return it }
                }
                is JSONArray -> {
                    for (index in 0 until value.length()) {
                        val child = value.optJSONObject(index) ?: continue
                        nextToken(child)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    /** Shorts feed. Pass the previous page token to get the next batch. */
    fun reels(token: String? = null): ReelPage {
        val body = JSONObject().put("context", context())
        if (token != null) body.put("continuation", token)
        val json = post("reel/reel_watch_sequence", body) ?: return ReelPage(emptyList(), null)
        val entries = json.optJSONArray("entries")
        if (entries == null) {
            lastError = "reel_watch_sequence بلا entries (HTTP " + lastStatus + ")"
            return ReelPage(emptyList(), null)
        }
        val items = ArrayList<VideoItem>()
        for (index in 0 until entries.length()) {
            val endpoint = entries.optJSONObject(index)
                ?.optJSONObject("command")
                ?.optJSONObject("reelWatchEndpoint") ?: continue
            val id = endpoint.optString("videoId")
            if (id.isBlank()) continue
            items.add(
                VideoItem(
                    id = id,
                    title = "",
                    channel = "",
                    channelAvatar = null,
                    views = 0,
                    uploaded = null,
                    uploadedAt = 0L,
                    duration = 0,
                    thumbnail = thumbOf(endpoint)
                )
            )
        }
        val next = json.optJSONObject("continuationEndpoint")
            ?.optJSONObject("continuationCommand")
            ?.optString("token")
            ?.takeIf { it.isNotBlank() }
        return ReelPage(items, next)
    }

    private fun collectByKey(node: Any?, key: String, out: MutableList<JSONObject>, depth: Int = 0) {
        if (depth > 20) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { out.add(it) }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    if (name != key) collectByKey(node.opt(name), key, out, depth + 1)
                }
            }
            is JSONArray -> {
                for (index in 0 until node.length()) {
                    collectByKey(node.opt(index), key, out, depth + 1)
                }
            }
        }
    }

    /**
     * Shorts feed through search with the Shorts type filter. The reel watch sequence
     * endpoint now answers 400 for anonymous clients, so this is the working path.
     */
    fun shortsSearch(token: String? = null): ReelPage {
        val body = JSONObject().put("context", context())
        if (token != null) {
            body.put("continuation", token)
        } else {
            body.put("query", "شورتس")
            body.put("params", "EgIQCQ%3D%3D")
        }
        val json = post("search", body) ?: return ReelPage(emptyList(), null)

        val lockups = ArrayList<JSONObject>()
        collectByKey(json, "shortsLockupViewModel", lockups)

        val items = ArrayList<VideoItem>()
        for (lockup in lockups) {
            val type = lockup.optString("contentType")
            if (type.isNotBlank() && !type.contains("VIDEO", true)) continue
            val command = lockup.optJSONObject("onTap")?.optJSONObject("innertubeCommand")
            val reel = command?.optJSONObject("reelWatchEndpoint") ?: command?.optJSONObject("watchEndpoint")
            val id = reel?.optString("videoId").orEmpty()
            if (id.length != 11) continue
            val thumbs = reel?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val thumb = if (thumbs != null && thumbs.length() > 0) {
                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
            } else {
                null
            }
            val overlay = lockup.optJSONObject("overlayMetadata")
            val title = overlay?.optJSONObject("primaryText")?.optString("content").orEmpty()
            items.add(
                VideoItem(
                    id = id,
                    title = title,
                    channel = "",
                    channelAvatar = null,
                    views = 0,
                    uploaded = null,
                    uploadedAt = 0L,
                    duration = 0,
                    thumbnail = thumb ?: ("https://i.ytimg.com/vi/" + id + "/frame0.jpg")
                )
            )
        }
        return ReelPage(items, nextToken(json))
    }

    fun formatCount(value: Long): String = String.format(Locale.US, "%d", value)
}
