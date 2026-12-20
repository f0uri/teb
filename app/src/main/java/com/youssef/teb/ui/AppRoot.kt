package com.youssef.teb.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.youssef.teb.player.PlayerHolder
import com.youssef.teb.ui.components.MiniPlayer
import com.youssef.teb.ui.components.YtBottomBar
import com.youssef.teb.ui.screens.HomeScreen
import com.youssef.teb.ui.screens.SearchScreen
import com.youssef.teb.ui.screens.ShortsScreen
import com.youssef.teb.ui.screens.SubsScreen
import com.youssef.teb.ui.screens.WatchScreen
import com.youssef.teb.ui.screens.YouScreen
import com.youssef.teb.ui.theme.LocalYt
import com.youssef.teb.ui.theme.TebTheme
import kotlinx.coroutines.delay

sealed interface Route {
    data object Tabs : Route
    data object Search : Route
    data class Watch(val id: String) : Route
}

@Composable
fun AppRoot(vm: AppViewModel) {
    val context = LocalContext.current
    val settings = remember { Settings(context) }

    TebTheme(dark = settings.dark) {
        val p = LocalYt.current
        var tab by remember { mutableStateOf("home") }
        var route by remember { mutableStateOf<Route>(Route.Tabs) }

        LaunchedEffect(Unit) { vm.loadHome() }

        LaunchedEffect(PlayerHolder.playing) {
            while (true) {
                PlayerHolder.tick()
                delay(500)
            }
        }

        BackHandler(enabled = route != Route.Tabs) {
            if (route is Route.Watch) PlayerHolder.pause()
            route = Route.Tabs
        }

        Box(modifier = Modifier.fillMaxSize().background(p.bg)) {
            when (val current = route) {
                is Route.Tabs -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        when (tab) {
                            "shorts" -> ShortsScreen(vm)
                            "subs" -> SubsScreen()
                            "you" -> YouScreen(settings)
                            else -> HomeScreen(
                                vm = vm,
                                onOpen = { route = Route.Watch(it) },
                                onSearch = { route = Route.Search }
                            )
                        }
                    }
                    val nowPlaying = PlayerHolder.current
                    if (nowPlaying != null) {
                        MiniPlayer(onOpen = { route = Route.Watch(nowPlaying.id) })
                        Spacer(Modifier.height(6.dp))
                    }
                    YtBottomBar(tab = tab, onTab = { tab = it })
                }

                is Route.Search -> SearchScreen(
                    vm = vm,
                    onBack = { route = Route.Tabs },
                    onOpen = { route = Route.Watch(it) }
                )

                is Route.Watch -> WatchScreen(
                    vm = vm,
                    videoId = current.id,
                    onBack = { route = Route.Tabs },
                    onOpen = { route = Route.Watch(it) }
                )
            }
        }
    }
}
