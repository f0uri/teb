package com.youssef.teb.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.youssef.teb.data.FeedCache
import com.youssef.teb.data.PlaybackBlockedException
import com.youssef.teb.data.PlaybackUnavailableException
import com.youssef.teb.data.ShortsFeed
import com.youssef.teb.data.StreamOption
import com.youssef.teb.data.VideoDetail
import com.youssef.teb.data.VideoItem
import com.youssef.teb.data.YouTubeRepository
import com.youssef.teb.player.PlayerHolder
import kotlinx.coroutines.launch

data class HomeState(
    val loading: Boolean = false,
    val items: List<VideoItem> = emptyList(),
    val error: Boolean = false,
    val category: String = YouTubeRepository.CATEGORY_ALL,
    val report: String? = null,
    val unavailable: Set<String> = emptySet(),
    val loadingMore: Boolean = false
)

data class SearchState(
    val query: String = "",
    val submitted: Boolean = false,
    val loading: Boolean = false,
    val items: List<VideoItem> = emptyList(),
    val error: Boolean = false,
    val newest: Boolean = false
)

data class WatchState(
    val loading: Boolean = true,
    val detail: VideoDetail? = null,
    val error: String? = null,
    val diagnostics: String? = null
)

data class ShortsState(
    val loading: Boolean = false,
    val items: List<VideoItem> = emptyList(),
    val token: String? = null,
    val report: String? = null
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    var home by mutableStateOf(HomeState())
        private set
    var search by mutableStateOf(SearchState())
        private set
    var watch by mutableStateOf<WatchState?>(null)
        private set
    var shorts by mutableStateOf(ShortsState())
        private set

    fun loadMoreHome() {
        val current = home
        if (current.loadingMore || current.loading) return
        home = current.copy(loadingMore = true)
        viewModelScope.launch {
            val batch = runCatching { YouTubeRepository.moreHome(12) }.getOrNull()
            val items = batch?.items.orEmpty()
            home = home.copy(
                loadingMore = false,
                items = home.items + items,
                report = batch?.report ?: home.report
            )
        }
    }

    fun loadHome(category: String = home.category) {
        // Open on the cached head immediately, then refresh in the background.
        val cached = if (home.items.isEmpty()) FeedCache.load() else emptyList()
        home = home.copy(
            loading = true,
            error = false,
            category = category,
            items = if (cached.isNotEmpty()) cached else home.items
        )
        YouTubeRepository.resetHomeFeed(category)
        viewModelScope.launch {
            val result = runCatching { YouTubeRepository.home(category) }
            home = result.fold(
                onSuccess = {
                    if (it.items.isNotEmpty()) FeedCache.save(it.items)
                    HomeState(
                        loading = false,
                        items = it.items,
                        error = it.items.isEmpty(),
                        category = category,
                        report = it.report.ifBlank { null },
                        unavailable = it.unavailable
                    )
                },
                onFailure = { HomeState(loading = false, items = emptyList(), error = true, category = category) }
            )
        }
    }

    fun setQuery(value: String) {
        search = search.copy(query = value)
    }

    fun runSearch(newest: Boolean = search.newest) {
        val query = search.query.trim()
        if (query.isEmpty()) return
        search = search.copy(loading = true, submitted = true, error = false, newest = newest)
        viewModelScope.launch {
            val result = runCatching { YouTubeRepository.search(query, newest) }
            search = result.fold(
                onSuccess = { search.copy(loading = false, items = it.items, error = it.items.isEmpty()) },
                onFailure = { search.copy(loading = false, items = emptyList(), error = true) }
            )
        }
    }

    fun openVideo(videoId: String) {
        watch = WatchState(loading = true)
        // The web player is the real youtube.com player: it needs nothing from the native
        // resolver, so the screen opens immediately instead of waiting on a chain of player
        // requests. Metadata fills in behind it.
        if (com.youssef.teb.player.WebPlayerMode.enabled) {
            watch = WatchState(
                loading = false,
                detail = VideoDetail(
                    item = VideoItem(
                        id = videoId,
                        title = "",
                        channel = "",
                        channelAvatar = null,
                        views = 0,
                        uploaded = null,
                        uploadedAt = 0,
                        duration = 0,
                        thumbnail = null
                    ),
                    description = "",
                    options = emptyList(),
                    related = emptyList()
                )
            )
            viewModelScope.launch {
                val detail = runCatching { YouTubeRepository.video(videoId) }.getOrNull()
                    ?: return@launch
                val current = watch
                if (current?.detail?.item?.id != videoId) return@launch
                watch = current.copy(detail = detail.copy(options = emptyList()))
            }
            return
        }
        viewModelScope.launch {
            val result = runCatching { YouTubeRepository.video(videoId) }
            result.onSuccess { detail ->
                watch = WatchState(loading = false, detail = detail)
                if (detail.options.isEmpty()) {
                    watch = WatchState(
                        loading = false,
                        detail = detail,
                        error = "لم يرجع أي مصدر تشغيل لهذا الفيديو.",
                        diagnostics = "options=0"
                    )
                } else {
                    // Say on screen which delivery path was taken, so a screenshot from the
                    // phone tells us whether a failure is upstream of SABR or inside it.
                    val sabr = detail.options.firstOrNull()?.sabr
                    if (sabr != null) {
                        watch = watch?.copy(
                            diagnostics = "SABR: client=" + sabr.clientName + "(" + sabr.clientId + ")" +
                                " video=" + sabr.video.itag + " audio=" + (sabr.audio?.itag ?: "-") +
                                " formats=" + sabr.formats.size
                        )
                    }
                    if (!com.youssef.teb.player.WebPlayerMode.enabled) {
                        PlayerHolder.play(getApplication<Application>(), detail.item, detail.options)
                    }
                }
            }.onFailure { failure ->
                watch = WatchState(
                    loading = false,
                    detail = null,
                    error = (failure as? PlaybackBlockedException)?.message
                        ?: (failure as? PlaybackUnavailableException)?.message
                        ?: "تعذر تشغيل الفيديو. تحقق من الاتصال ثم أعد المحاولة.",
                    diagnostics = (failure as? PlaybackBlockedException)?.report
                        ?: (failure as? PlaybackUnavailableException)?.report
                        ?: failure.message
                )
            }
        }
    }

    fun selectQuality(option: StreamOption) {
        val detail = watch?.detail ?: return
        PlayerHolder.play(getApplication(), detail.item, option)
    }

    private var shortsLoadedAt = 0L

    fun loadShorts() {
        if (shorts.loading) return
        val now = System.currentTimeMillis()
        // Re-entering the tab after a moment gives a fresh, rotated batch; a quick return
        // from a video keeps the current one so the position is not lost.
        if (shorts.items.isNotEmpty() && now - shortsLoadedAt < 60_000L) return
        shortsLoadedAt = now
        shorts = shorts.copy(loading = true)
        viewModelScope.launch {
            val result = runCatching { YouTubeRepository.shortsBatch() }.getOrNull()
            shorts = ShortsState(
                loading = false,
                items = result?.first ?: emptyList(),
                token = result?.second,
                report = ShortsFeed.report
            )
        }
    }

    fun loadMoreShorts() {
        val token = shorts.token ?: return
        if (shorts.loading) return
        shorts = shorts.copy(loading = true)
        viewModelScope.launch {
            val result = runCatching { YouTubeRepository.shorts(token) }.getOrNull()
            val known = shorts.items.mapTo(HashSet()) { it.id }
            val extra = (result?.first ?: emptyList()).filter { it.id.isNotBlank() && known.add(it.id) }
            shorts = shorts.copy(
                loading = false,
                items = shorts.items + extra,
                token = result?.second
            )
        }
    }

    fun playShort(item: VideoItem) {
        viewModelScope.launch {
            val detail = runCatching { YouTubeRepository.video(item.id) }.getOrNull() ?: return@launch
            val best = detail.options.firstOrNull() ?: return@launch
            PlayerHolder.play(getApplication<Application>(), detail.item, best)
        }
    }
}
