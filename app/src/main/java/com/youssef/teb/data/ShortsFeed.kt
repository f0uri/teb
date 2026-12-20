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

    /** A fresh batch for this visit to the Shorts tab, plus the continuation to continue from. */
    suspend fun batch(): Pair<List<VideoItem>, String?> = withContext(Dispatchers.IO) {
        if (!visitorReady) {
            runCatching { InnerTube.freshVisitor() }
            visitorReady = true
        }

        val collected = ArrayList<VideoItem>()
        var pages = 0
        while (collected.size < BATCH && pages < MAX_PAGES) {
            val token = if (tokens.isEmpty()) null else tokens.removeFirst()
            val page = runCatching { InnerTube.reels(token) }.getOrNull() ?: break
            pages++

            page.token?.takeIf { it.isNotBlank() }?.let { tokens.addLast(it) }

            val fresh = page.items.filter { item ->
                item.id.isNotBlank() && seen.add(item.id)
            }
            collected.addAll(fresh)

            if (page.items.isEmpty()) break
        }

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
