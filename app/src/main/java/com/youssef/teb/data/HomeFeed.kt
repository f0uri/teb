package com.youssef.teb.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Endless home feed.
 *
 * Sources are walked round-robin: each one keeps its own continuation token, so a single
 * slow or blocked source never stops the list. When every source is exhausted a new topical
 * search is added, so scrolling never hits a wall. Every videoId is handed out once.
 */
object HomeFeed {

    data class Batch(val items: List<VideoItem>, val report: String?)

    private const val PAGE = 12
    private const val MAX_ROUNDS = 8

    private abstract class Source(val label: String) {
        var dead: Boolean = false
        abstract suspend fun next(): List<VideoItem>
    }

    private class KioskSource(private val id: String) : Source("kiosk " + id) {
        private var token: Any? = null
        private var started = false

        override suspend fun next(): List<VideoItem> {
            val page = YouTubeRepository.kioskPage(id, if (started) token else null)
            started = true
            token = page.next
            if (page.next == null) dead = true
            return page.items
        }
    }

    private class SearchSource(private val query: String, private val newest: Boolean) : Source("search " + query) {
        private var token: String? = null
        private var started = false

        override suspend fun next(): List<VideoItem> {
            val page = YouTubeRepository.searchPage(query, newest, if (started) token else null)
            started = true
            token = page.next as? String
            if (token == null) dead = true
            return page.items
        }
    }

    private val queries = listOf(
        "أخبار اليوم", "تقنية", "رياضة", "علوم", "ترفيه", "وثائقيات",
        "طبخ", "سيارات", "سفر", "تعليم", "صحة", "اقتصاد"
    )

    private val seen = HashSet<String>()
    private val sources = ArrayList<Source>()
    private var cursor = 0
    private var queryCursor = 0
    private var category: String = YouTubeRepository.CATEGORY_ALL

    fun reset(newCategory: String) {
        category = newCategory
        seen.clear()
        sources.clear()
        cursor = 0
        queryCursor = ((System.currentTimeMillis() / 3_600_000L) % queries.size).toInt()

        val kiosks = if (newCategory == YouTubeRepository.CATEGORY_ALL) {
            listOf(
                YouTubeRepository.CATEGORY_LIVE,
                YouTubeRepository.CATEGORY_GAMING,
                YouTubeRepository.CATEGORY_PODCASTS
            )
        } else {
            listOf(newCategory)
        }
        for (id in kiosks) sources.add(KioskSource(id))
        sources.add(SearchSource(nextQuery(), true))
    }

    private fun nextQuery(): String {
        val query = queries[queryCursor % queries.size]
        queryCursor++
        return query
    }

    private fun accept(item: VideoItem): Boolean {
        if (item.id.isBlank()) return false
        if (item.thumbnail.isNullOrBlank()) return false
        if (item.title.isBlank()) return false
        return seen.add(item.id)
    }

    /** The next batch for the list, pulled from whichever sources still have pages. */
    suspend fun more(count: Int = PAGE): Batch = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) reset(category)

        val out = ArrayList<VideoItem>()
        val notes = ArrayList<String>()
        var rounds = 0

        while (out.size < count && rounds < MAX_ROUNDS) {
            rounds++

            val live = sources.filter { !it.dead }
            if (live.isEmpty()) {
                // Everything ran dry: keep the list alive with a fresh topic.
                sources.removeAll { it.dead }
                sources.add(SearchSource(nextQuery(), true))
                continue
            }

            val source = live[cursor % live.size]
            cursor++

            val page = runCatching { source.next() }.getOrElse { error ->
                source.dead = true
                notes.add(source.label + " → " + describe(error))
                emptyList()
            }

            if (page.isEmpty()) {
                source.dead = true
                continue
            }
            out.addAll(page.filter(::accept))
        }

        Batch(out, notes.joinToString("\n").ifBlank { null })
    }

    private fun describe(error: Throwable): String {
        val name = error::class.java.simpleName
        val message = error.message?.take(80).orEmpty()
        return if (message.isBlank()) name else name + ": " + message
    }
}
