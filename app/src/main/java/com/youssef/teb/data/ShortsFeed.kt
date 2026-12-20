package com.youssef.teb.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shorts feed for one app session.
 *
 * YouTube serves the reel sequence from a server-side position: asking the same session
 * for the first page again returns the same reels. So a session keeps its own visitorData,
 * walks continuations, remembers every videoId it already handed out, and rotates the
 * starting point every time the tab is opened.
 */
object ShortsFeed {

    private const val BATCH = 12
    private const val MAX_PAGES = 4

    private val seen = HashSet<String>()
    private val tokens = ArrayDeque<String>()
    private var visitorReady = false
    private var usingSearch = false

    /** What the last fetch returned, for the empty state on screen. */
    @Volatile
    var report: String? = null
        private set

    /** A fresh batch for this visit to the Shorts tab, plus the continuation to continue from. */
    suspend fun batch(): Pair<List<VideoItem>, String?> = withContext(Dispatchers.IO) {
        if (!visitorReady) {
            runCatching { InnerTube.freshVisitor() }
            visitorReady = true
        }

        val collected = ArrayList<VideoItem>()
        var pages = 0
        var failure: String? = null
        while (collected.size < BATCH && pages < MAX_PAGES) {
            val token = if (tokens.isEmpty()) null else tokens.removeFirst()
            val page = runCatching {
                if (usingSearch) InnerTube.shortsSearch(token) else InnerTube.reels(token)
            }.getOrNull()

            if (page == null || (page.items.isEmpty() && !usingSearch)) {
                // The reel sequence endpoint is refusing anonymous calls; switch to the
                // Shorts search filter and retry this page once.
                failure = InnerTube.lastError ?: "reel_watch_sequence رجع خاوي"
                if (!usingSearch) {
                    usingSearch = true
                    tokens.clear()
                    val retry = runCatching { InnerTube.shortsSearch(null) }.getOrNull()
                    if (retry == null || retry.items.isEmpty()) {
                        failure = (failure + " / shorts search: " + (InnerTube.lastError ?: "خاوي"))
                        break
                    }
                    retry.token?.takeIf { it.isNotBlank() }?.let { tokens.addLast(it) }
                    collected.addAll(retry.items.filter { it.id.isNotBlank() && seen.add(it.id) })
                    pages++
                    continue
                }
                break
            }
            pages++

            page.token?.takeIf { it.isNotBlank() }?.let { tokens.addLast(it) }

            val fresh = page.items.filter { item ->
                item.id.isNotBlank() && seen.add(item.id)
            }
            collected.addAll(fresh)

            if (page.items.isEmpty()) break
        }

        // Every visit must show different reels. When the server hands back only ids we have
        // already shown, start over instead of repeating the list the screen already has.
        if (collected.isEmpty()) {
            seen.clear()
            val again = runCatching {
                if (usingSearch) InnerTube.shortsSearch(null) else InnerTube.reels(null)
            }.getOrNull()
            val items = again?.items.orEmpty().filter { it.id.isNotBlank() }
            items.forEach { seen.add(it.id) }
            again?.token?.takeIf { it.isNotBlank() }?.let { tokens.addLast(it) }
            collected.addAll(items)
            if (items.isEmpty()) failure = failure ?: (InnerTube.lastError ?: "لا توجد شورتس جديدة")
        }

        report = if (collected.isEmpty()) failure else null

        // Rotate the starting point so a second visit does not open on the same reel.
        collected.shuffle()
        Pair(collected, tokens.firstOrNull())
    }

    /** Forget this session's history: next batch starts from a brand new visitor. */
    fun reset() {
        seen.clear()
        tokens.clear()
        visitorReady = false
    }
}
