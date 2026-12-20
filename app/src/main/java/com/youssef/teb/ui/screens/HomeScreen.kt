package com.youssef.teb.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                else -> {
                    val listState = rememberLazyListState()
                    LaunchedEffect(listState, state.items.size) {
                        snapshotFlow {
                            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        }.collect { last ->
                            // Prefetch before the end so scrolling never waits.
                            if (last >= state.items.size - 5) vm.loadMoreHome()
                        }
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(state.items, key = { it.id }) { item ->
                            VideoCard(item) { onOpen(item.id) }
                        }
                        if (state.loadingMore) {
                            item { LoadingRow() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingRow() {
    val p = LocalYt.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Text("جارٍ التحميل…", color = p.dim, fontSize = 12.sp)
    }
}
