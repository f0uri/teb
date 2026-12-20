package com.youssef.teb.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Small on-disk cache so the home list opens with content instead of a spinner.
 * Plain JSON on purpose: no Room, no KSP, nothing new in the build.
 */
object FeedCache {

    private const val HEAD_TTL_MS = 25 * 60 * 1000L
    private const val MAX_ITEMS = 40

    @Volatile
    private var file: File? = null

    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, "feed-head.json")
    }

    fun save(items: List<VideoItem>) {
        val target = file ?: return
        if (items.isEmpty()) return
        runCatching {
            val array = JSONArray()
            for (item in items.take(MAX_ITEMS)) {
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("channel", item.channel)
                        .put("avatar", item.channelAvatar)
                        .put("views", item.views)
                        .put("uploaded", item.uploaded)
                        .put("uploadedAt", item.uploadedAt)
                        .put("duration", item.duration)
                        .put("thumb", item.thumbnail)
                )
            }
            val root = JSONObject()
                .put("savedAt", System.currentTimeMillis())
                .put("items", array)
            target.writeText(root.toString())
        }
    }

    fun load(): List<VideoItem> {
        val target = file ?: return emptyList()
        if (!target.exists()) return emptyList()
        return runCatching {
            val root = JSONObject(target.readText())
            val savedAt = root.optLong("savedAt", 0L)
            if (System.currentTimeMillis() - savedAt > HEAD_TTL_MS) return emptyList()
            val array = root.optJSONArray("items") ?: return emptyList()
            val out = ArrayList<VideoItem>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                out.add(
                    VideoItem(
                        id = id,
                        title = item.optString("title"),
                        channel = item.optString("channel"),
                        channelAvatar = item.optString("avatar").ifBlank { null },
                        views = item.optLong("views", 0L),
                        uploaded = item.optString("uploaded").ifBlank { null },
                        uploadedAt = item.optLong("uploadedAt", 0L),
                        duration = item.optLong("duration", 0L),
                        thumbnail = item.optString("thumb").ifBlank { null }
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
