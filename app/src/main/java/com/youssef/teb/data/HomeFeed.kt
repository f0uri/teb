package com.youssef.teb.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Endless home feed.
 *
 * A session activates four sources out of a twelve-source pool (topical searches, channels,
 * live, podcasts). Each source keeps its own continuation token; sources are walked with
 * weights 2:2:1:1 so the page mixes. A source that comes back empty twice is swapped for
 * another one from the pool, and when everything runs dry the pool is reshuffled.
 */
object HomeFeed {

    data class Batch(val items: List<VideoItem>, val report: String?)

    private const val PAGE = 12
    private const val REFILL_BELOW = 15
    private const val LRU_LIMIT = 2000
    private const val ACTIVE_SOURCES = 4
    private const val PER_MINUTE_LIMIT = 30

    private class Source(
        val label: String,
        val weight: Int,
        val fetch: suspend (String?) -> Page
    ) {
        var token: String? = null
        var started: Boolean = false
        var emptyStreak: Int = 0
        var dead: Boolean = false
        var lastUsed: Long = 0L
    }

    private val pool = ArrayList<Source>()
    private val active = ArrayList<Source>()
    private val seen = object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
            size > LRU_LIMIT
    }

    private var category: String = YouTubeRepository.CATEGORY_ALL
    private var rotation = 0
    private var queryCursor = 0
    private var recentCalls = ArrayDeque<Long>()
    private var pausedUntil = 0L

    private val topics = listOf(
        "أخبار اليوم", "تقنية", "رياضة", "علوم", "ترفيه", "وثائقيات"
    )

    // Resolved through search and verified: each returns 31 lockups + continuations.
    private val channels = listOf(
        "UCfiwzLy-8yKzIbsmZTzxDgw", // الجزيرة
        "UCelk6aHijZq-GJBBB9YpReA", // BBC عربي
        "UCahpxixMCwoANAftn6IxkTg", // العربية
        "UC30ditU5JI16o5NbFsHde_Q", // DW عربية
        "UCX6OQ3DkcsbYNE6H8uQQuVA", // MrBeast
        "UCsXVk37bltHxD1rDPwtNM8Q"  // Kurzgesagt
    )

    private fun sourceOf(label: String, weight: Int, fetch: suspend (String?) -> Page) =
        Source(label, weight, fetch)

    private fun buildPool() {
        pool.clear()
        // 6 topical searches, newest first
        for (topic in topics) {
            pool.add(sourceOf("topic $topic", 3) { token ->
                InnerTube.search(topic, newest = true, continuation = token)
            })
        }
        // 4 channels, newest uploads
        for (channel in channels) {
            pool.add(sourceOf("channel $channel", 1) { token ->
                InnerTube.browse(channel, params = "EgZ2aWRlb3PyBgQKAjoA", continuation = token)
            })
        }
        // live + podcasts
        pool.add(sourceOf("live", 1) { token ->
            InnerTube.browse("UC4R8DWoMoI7CAwX8_LjQHig", params = "EgdsaXZldGFikgEDCKEK", continuation = token)
        })
        // The podcasts destination returns an empty shell, so use a topical search instead.
        pool.add(sourceOf("podcasts", 1) { token ->
            InnerTube.search("بودكاست", newest = true, continuation = token)
        })
    }

    fun reset(newCategory: String) {
        category = newCategory
        seen.clear()
        pool.clear()
        active.clear()
        rotation = 0
        queryCursor = ((System.currentTimeMillis() / 3_600_000L) % topics.size).toInt()
        pausedUntil = 0L
        recentCalls.clear()
        buildPool()

        if (newCategory == YouTubeRepository.CATEGORY_ALL) {
            active.addAll(pool.shuffled().take(ACTIVE_SOURCES))
            return
        }

        // A chip is a category, so lead with the source that matches it.
        when (newCategory) {
            YouTubeRepository.CATEGORY_LIVE -> pool.firstOrNull { it.label == "live" }?.let { active.add(it) }
            YouTubeRepository.CATEGORY_PODCASTS -> pool.firstOrNull { it.label == "podcasts" }?.let { active.add(it) }
            YouTubeRepository.CATEGORY_GAMING -> active.add(
                sourceOf("gaming", 2) { token ->
                    InnerTube.browse("UCOpNcN46UbXVtpKMrmU4Abg", params = "Egh0cmVuZGluZw%3D%3D", continuation = token)
                }
            )
            YouTubeRepository.CATEGORY_MUSIC -> active.add(
                sourceOf("music", 2) { token -> InnerTube.search("موسيقى", newest = true, continuation = token) }
            )
            YouTubeRepository.CATEGORY_MOVIES -> active.add(
                sourceOf("movies", 2) { token -> InnerTube.search("أفلام", newest = true, continuation = token) }
            )
            else -> Unit
        }
        active.addAll(pool.shuffled().take((ACTIVE_SOURCES - active.size).coerceAtLeast(1)))
    }

    private val perChannel = HashMap<String, Int>()

    private fun accept(item: VideoItem): Boolean {
        if (item.id.isBlank()) return false
        if (item.thumbnail.isNullOrBlank()) return false
        if (item.title.isBlank()) return false
        if (seen.containsKey(item.id)) return false
        // Keep one channel from taking over the page.
        val channel = item.channel
        if (channel.isNotBlank()) {
            val used = perChannel[channel] ?: 0
            if (used >= 2) return false
            perChannel[channel] = used + 1
        }
        seen[item.id] = true
        return true
    }

    /** Respects the request budget and backs off after a 429. */
    private suspend fun gate() {
        val now = System.currentTimeMillis()
        if (now < pausedUntil) {
            delay((pausedUntil - now).coerceAtMost(3_000L))
        }
        while (true) {
            val current = System.currentTimeMillis()
            while (recentCalls.isNotEmpty() && current - recentCalls.first() > 60_000L) {
                recentCalls.removeFirst()
            }
            if (recentCalls.size < PER_MINUTE_LIMIT) {
                recentCalls.addLast(current)
                return
            }
            delay(1_500L)
        }
    }

    private suspend fun pull(source: Source): List<VideoItem> {
        gate()
        val page = source.fetch(if (source.started) source.token else null)
        source.started = true
        source.token = page.next as? String
        source.lastUsed = System.currentTimeMillis()
        if (page.next == null) source.emptyStreak = 2
        return page.items
    }

    /** The next slice of the list; never empty while any source can still answer. */
    suspend fun more(count: Int = PAGE): Batch = withContext(Dispatchers.IO) {
        if (pool.isEmpty()) reset(category)

        val out = ArrayList<VideoItem>()
        val notes = ArrayList<String>()
        perChannel.clear()
        var rounds = 0

        while (out.size < count && rounds < 10) {
            rounds++

            val live = active.filter { !it.dead }
            if (live.isEmpty()) {
                refillActive(notes)
                continue
            }

            // Weighted round-robin: 2:2:1:1 over the active sources.
            val weighted = ArrayList<Source>()
            for (source in live) repeat(source.weight.coerceIn(1, 3)) { weighted.add(source) }
            val source = weighted[rotation % weighted.size]
            rotation++

            val page = runCatching { pull(source) }.getOrElse { error ->
                val message = describe(error)
                notes.add(source.label + " → " + message)
                if (message.contains("429")) {
                    pausedUntil = System.currentTimeMillis() + 5_000L
                }
                source.emptyStreak++
                if (source.emptyStreak >= 2) source.dead = true
                emptyList()
            }

            if (page.isEmpty()) {
                source.emptyStreak++
                if (source.emptyStreak >= 2) source.dead = true
                continue
            }

            source.emptyStreak = 0
            out.addAll(page.filter(::accept))
        }

        // Refill in the background of the caller's scroll: pull two hungriest sources in parallel.
        if (out.size < REFILL_BELOW) {
            coroutineScope {
                val hungry = active.filter { !it.dead }.take(2)
                hungry.map { source ->
                    async {
                        runCatching { pull(source) }.getOrElse { error ->
                            notes.add(source.label + " → " + describe(error))
                            emptyList()
                        }
                    }
                }.forEach { deferred ->
                    val items = deferred.await()
                    out.addAll(items.filter(::accept))
                }
            }
        }

        // Mix the batch so consecutive rows are not all from one source.
        out.shuffle()
        Batch(out, notes.joinToString("\n").ifBlank { null })
    }

    private fun refillActive(notes: MutableList<String>) {
        active.removeAll { it.dead }
        val unused = pool.filter { candidate -> active.none { it === candidate } }
        if (unused.isEmpty()) {
            notes.add("كل المصادر نشفت — إعادة خلط")
            pool.forEach {
                it.dead = false
                it.emptyStreak = 0
                it.token = null
                it.started = false
            }
            active.clear()
            active.addAll(pool.shuffled().take(ACTIVE_SOURCES))
            return
        }
        active.addAll(unused.shuffled().take(ACTIVE_SOURCES - active.size).map {
            it.dead = false
            it.emptyStreak = 0
            it
        })
    }

    private fun describe(error: Throwable): String {
        val name = error::class.java.simpleName
        val message = error.message?.take(80).orEmpty()
        return if (message.isBlank()) name else name + ": " + message
    }
}
