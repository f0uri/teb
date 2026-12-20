package com.youssef.teb.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

object YouTubeRepository {

    const val CATEGORY_ALL = "all"
    const val CATEGORY_MUSIC = "trending_music"
    const val CATEGORY_GAMING = "trending_gaming"
    const val CATEGORY_MOVIES = "trending_movies_and_shows"
    const val CATEGORY_LIVE = "live"
    const val CATEGORY_PODCASTS = "trending_podcasts_episodes"

    private val service get() = ServiceList.YouTube.service

    private fun bestImage(images: List<Image>): String? =
        images.maxByOrNull { it.height }?.url

    private fun idOf(url: String): String {
        val v = Uri.parse(url).getQueryParameter("v")
        return v ?: url.substringAfterLast('/')
    }

    private fun toItem(item: StreamInfoItem): VideoItem {
        val stamp = runCatching { item.uploadDate?.instant?.toEpochMilli() ?: 0L }.getOrDefault(0L)
        return VideoItem(
            id = idOf(item.url),
            title = item.name.orEmpty(),
            channel = item.uploaderName.orEmpty(),
            channelAvatar = runCatching { bestImage(item.uploaderAvatars) }.getOrNull(),
            views = item.viewCount,
            uploaded = item.textualUploadDate,
            uploadedAt = stamp,
            duration = item.duration,
            thumbnail = runCatching { bestImage(item.thumbnails) }.getOrNull()
        )
    }

    suspend fun kiosk(category: String): Page = withContext(Dispatchers.IO) {
        val extractor = service.kioskList.getExtractorById(category, null)
        extractor.fetchPage()
        val page = extractor.initialPage
        Page(page.items.filterIsInstance<StreamInfoItem>().map(::toItem), page.nextPage)
    }

    suspend fun home(category: String): List<VideoItem> {
        if (category != CATEGORY_ALL) {
            return runCatching { kiosk(category).items }.getOrDefault(emptyList())
        }
        val ids = listOf(CATEGORY_MUSIC, CATEGORY_GAMING, CATEGORY_MOVIES, CATEGORY_LIVE)
        val lists = coroutineScope {
            ids.map { id ->
                async { runCatching { kiosk(id).items }.getOrDefault(emptyList()) }
            }.awaitAll()
        }
        val seen = HashSet<String>()
        val out = ArrayList<VideoItem>()
        var index = 0
        while (out.size < 40 && lists.any { index < it.size }) {
            for (list in lists) {
                if (index < list.size) {
                    val item = list[index]
                    if (seen.add(item.id)) out.add(item)
                }
            }
            index++
        }
        return out
    }

    suspend fun search(query: String, newest: Boolean): Page = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor(query, listOf("videos"), "")
        extractor.fetchPage()
        val first = extractor.initialPage
        var items = first.items.filterIsInstance<StreamInfoItem>().map(::toItem)
        var next = first.nextPage
        if (newest && next != null) {
            val second = runCatching { extractor.getPage(next) }.getOrNull()
            if (second != null) {
                items = items + second.items.filterIsInstance<StreamInfoItem>().map(::toItem)
                next = second.nextPage
            }
            items = items.sortedByDescending { it.uploadedAt }
        }
        Page(items, next)
    }

    suspend fun shorts(): List<VideoItem> = withContext(Dispatchers.IO) {
        val extractor = service.getSearchExtractor("shorts", listOf("videos"), "")
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .map(::toItem)
            .filter { it.duration in 5..61 }
    }

    suspend fun video(videoId: String): VideoDetail = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=$videoId")
        val item = VideoItem(
            id = videoId,
            title = info.name.orEmpty(),
            channel = info.uploaderName.orEmpty(),
            channelAvatar = runCatching { bestImage(info.uploaderAvatars) }.getOrNull(),
            views = info.viewCount,
            uploaded = info.textualUploadDate,
            uploadedAt = runCatching { info.uploadDate?.instant?.toEpochMilli() ?: 0L }.getOrDefault(0L),
            duration = info.duration,
            thumbnail = runCatching { bestImage(info.thumbnails) }.getOrNull()
        )
        VideoDetail(
            item = item,
            description = runCatching { info.description?.content.orEmpty() }.getOrDefault(""),
            options = buildOptions(info),
            related = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map(::toItem)
        )
    }

    private fun heightOf(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        val digits = resolution.takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: 0
    }

    private fun buildOptions(info: StreamInfo): List<StreamOption> {
        val out = ArrayList<StreamOption>()
        val seen = HashSet<Int>()
        val audio = info.audioStreams.maxByOrNull { it.averageBitrate }
        for (stream in info.videoOnlyStreams) {
            val height = heightOf(stream.resolution)
            if (height <= 0 || height > 1080 || !seen.add(height)) continue
            val audioUrl = audio?.content ?: continue
            out.add(StreamOption("${height}p", stream.content, audioUrl, null, height))
        }
        for (stream in info.videoStreams) {
            val height = heightOf(stream.resolution)
            if (height <= 0 || !seen.add(height)) continue
            out.add(StreamOption("${height}p", null, null, stream.content, height))
        }
        return out.sortedByDescending { it.height }
    }
}
