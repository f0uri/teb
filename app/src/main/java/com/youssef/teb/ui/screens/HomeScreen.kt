package com.youssef.teb.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.youssef.teb.data.YouTubeRepository
import com.youssef.teb.ui.AppViewModel
import com.youssef.teb.ui.components.ChipRow
import com.youssef.teb.ui.components.ErrorBox
import com.youssef.teb.ui.components.LoadingBox
import com.youssef.teb.ui.components.VideoCard
import com.youssef.teb.ui.components.YtTopBar
import com.youssef.teb.ui.theme.LocalYt

val HOME_CHIPS = listOf(
    YouTubeRepository.CATEGORY_ALL to "الكل",
    YouTubeRepository.CATEGORY_LIVE to "مباشر",
    YouTubeRepository.CATEGORY_GAMING to "ألعاب",
    YouTubeRepository.CATEGORY_PODCASTS to "بودكاست",
    YouTubeRepository.CATEGORY_MUSIC to "موسيقى",
    YouTubeRepository.CATEGORY_MOVIES to "أفلام"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel, onOpen: (String) -> Unit, onSearch: () -> Unit) {
    val p = LocalYt.current
    val state = vm.home
    Column(modifier = Modifier.fillMaxSize().background(p.bg)) {
        YtTopBar(onSearch = onSearch)
        // A category YouTube refuses in this country is hidden instead of leaving a dead chip.
        val chips = HOME_CHIPS.filter { it.first !in state.unavailable }
        ChipRow(
            items = chips,
            selected = state.category,
            onSelect = { vm.loadHome(it) }
        )
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { vm.loadHome() },
            modifier = Modifier.weight(1f)
        ) {
            when {
                state.items.isEmpty() && state.loading -> LoadingBox()
                state.items.isEmpty() -> ErrorBox(
                    message = "تعذر تحميل الفيديوهات",
                    detail = state.report
                ) { vm.loadHome() }
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.items, key = { it.id }) { item ->
                        VideoCard(item) { onOpen(item.id) }
                    }
                }
            }
        }
    }
}
