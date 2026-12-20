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

    private val service get() = ServiceList.YouTube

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

    data class Feed(
        val items: List<VideoItem>,
        val report: String,
        val unavailable: Set<String> = emptySet()
    )

    private fun describe(error: Throwable): String {
        val name = error::class.java.simpleName
        val message = error.message?.take(90).orEmpty()
        return if (message.isBlank()) name else "$name: $message"
    }

    /** Topical queries for the fallback feed, rotated so the home page is not identical. */
    private fun topicalQueries(): List<String> {
        val all = listOf("أخبار اليوم", "تقنية", "رياضة", "علوم", "ترفيه", "وثائقيات")
        val start = ((System.currentTimeMillis() / 3_600_000L) % all.size).toInt()
        return all.drop(start) + all.take(start)
    }

    /**
     * Home feed. Every source is isolated: one dead kiosk must not empty the page.
     * Kiosks first, then a topical search sorted by upload date as the base fallback.
     */
    suspend fun kioskPage(id: String, token: Any?): Page = withContext(Dispatchers.IO) {
        val extractor = service.kioskList.getExtractorById(id, null)
        val page = if (token == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else {
            extractor.getPage(token as org.schabi.newpipe.extractor.Page)
        }
        Page(page.items.filterIsInstance<StreamInfoItem>().map(::toItem), page.nextPage)
    }

    suspend fun searchPage(query: String, newest: Boolean, token: Any?): Page = withContext(Dispatchers.IO) {
        InnerTube.search(query, newest, token as? String)
    }

    /** Next slice of the endless home feed. */
    suspend fun moreHome(count: Int = 12): HomeFeed.Batch = HomeFeed.more(count)

    fun resetHomeFeed(category: String) = HomeFeed.reset(category)

    suspend fun home(category: String): Feed = withContext(Dispatchers.IO) {
        val notes = ArrayList<String>()
        val seen = HashSet<String>()
        val out = ArrayList<VideoItem>()
        val unavailable = HashSet<String>()

        fun addAll(items: List<VideoItem>) {
            for (item in items) {
                // A row without a thumbnail or a title renders as a broken card, so skip it.
                if (item.id.isBlank()) continue
                if (item.thumbnail.isNullOrBlank()) continue
                if (item.title.isBlank()) continue
                if (seen.add(item.id)) out.add(item)
            }
        }

        val kioskIds = if (category == CATEGORY_ALL) {
            listOf(CATEGORY_LIVE, CATEGORY_GAMING, CATEGORY_PODCASTS)
        } else {
            listOf(category)
        }

        val pages = coroutineScope {
            kioskIds.map { id ->
                async {
                    runCatching { kiosk(id).items }.fold(
                        onSuccess = { items -> Pair(id, items) },
                        onFailure = { error ->
                            notes.add("kiosk " + id + " → " + describe(error))
                            if (error::class.java.simpleName.contains("UnsupportedContentInCountry")) {
                                unavailable.add(id)
                            }
                            Pair(id, emptyList<VideoItem>())
                        }
                    )
                }
            }.awaitAll()
        }

        // Interleave the kiosks so the page mixes live, gaming and podcasts.
        var index = 0
        while (out.size < 40 && pages.any { index < it.second.size }) {
            for ((_, items) in pages) {
                if (index < items.size) addAll(listOf(items[index]))
            }
            index++
        }

        if (out.size < 12) {
            for (query in topicalQueries()) {
                if (out.size >= 20) break
                runCatching { search(query, newest = true).items }.fold(
                    onSuccess = { addAll(it) },
                    onFailure = { notes.add("search " + query + " → " + describe(it)) }
                )
            }
        }

        if (out.isEmpty()) {
            // HomeFeed owns the continuation state; prime it and take its first batch.
            HomeFeed.reset(category)
            val batch = runCatching { HomeFeed.more(12) }.getOrNull()
            if (batch != null && batch.items.isNotEmpty()) {
                batch.report?.let { notes.add(it) }
                return@withContext Feed(batch.items, notes.joinToString("\n"), unavailable)
            }
        }

        Feed(out, notes.joinToString("\n"), unavailable)
    }

    suspend fun search(query: String, newest: Boolean): Page = withContext(Dispatchers.IO) {
        val viaInnerTube = runCatching { InnerTube.search(query, newest) }.getOrNull()
        if (viaInnerTube != null && viaInnerTube.items.isNotEmpty()) return@withContext viaInnerTube

        val extractor = service.getSearchExtractor(query, listOf("videos"), "")
        extractor.fetchPage()
        val first = extractor.initialPage
        val items = first.items.filterIsInstance<StreamInfoItem>().map(::toItem)
        Page(if (newest) items.sortedByDescending { it.uploadedAt } else items, first.nextPage)
    }

    suspend fun shorts(token: String? = null): Pair<List<VideoItem>, String?> = withContext(Dispatchers.IO) {
        val page = runCatching { InnerTube.reels(token) }.getOrNull()
            ?: return@withContext Pair(emptyList(), null)
        Pair(page.items, page.token)
    }

    /** A rotating Shorts batch for this app session (fresh visitor, no repeats). */
    suspend fun shortsBatch(): Pair<List<VideoItem>, String?> = ShortsFeed.batch()

    suspend fun video(videoId: String): VideoDetail = withContext(Dispatchers.IO) {
        // NewPipe gives us the rich metadata (description, related videos). It can fail on
        // its own when YouTube gates the network, so nothing here is required for playback.
        val info = runCatching {
            StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=$videoId")
        }.getOrNull()

        val resolved = runCatching { PlayerResolver.resolve(videoId) }
        val options = resolved.getOrNull()?.options?.takeIf { it.isNotEmpty() }
            ?: info?.let { buildOptions(it) }
            ?: emptyList()

        if (options.isEmpty()) {
            val failure = resolved.exceptionOrNull()
            throw when (failure) {
                is PlayerResolver.BlockedException -> PlaybackBlockedException(failure.report)
                is PlayerResolver.UnavailableException -> PlaybackUnavailableException(failure.report)
                else -> PlaybackUnavailableException()
            }
        }

        val direct = resolved.getOrNull()
        val item = VideoItem(
            id = videoId,
            title = info?.name.orEmpty().ifBlank { direct?.title.orEmpty() },
            channel = info?.uploaderName.orEmpty().ifBlank { direct?.channel.orEmpty() },
            channelAvatar = runCatching { info?.let { bestImage(it.uploaderAvatars) } }.getOrNull(),
            views = info?.viewCount ?: 0L,
            uploaded = info?.textualUploadDate,
            uploadedAt = runCatching { info?.uploadDate?.instant?.toEpochMilli() ?: 0L }.getOrDefault(0L),
            duration = (info?.duration ?: 0L).takeIf { it > 0L } ?: (direct?.durationSeconds ?: 0L),
            thumbnail = runCatching { info?.let { bestImage(it.thumbnails) } }.getOrNull()
                ?: direct?.thumbnail
        )
        VideoDetail(
            item = item,
            description = runCatching { info?.description?.content.orEmpty() }.getOrDefault(""),
            options = options,
            related = info?.relatedItems
                ?.filterIsInstance<StreamInfoItem>()
                ?.map(::toItem)
                .orEmpty()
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
