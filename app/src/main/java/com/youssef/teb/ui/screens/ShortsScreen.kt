package com.youssef.teb.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.youssef.teb.player.PlayerHolder
import com.youssef.teb.ui.AppViewModel
import com.youssef.teb.ui.components.LoadingBox
import com.youssef.teb.ui.components.Pressable
import com.youssef.teb.ui.theme.LocalYt

@Composable
fun ShortsScreen(vm: AppViewModel) {
    val p = LocalYt.current
    val state = vm.shorts

    LaunchedEffect(Unit) {
        vm.loadShorts()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (state.items.isEmpty()) {
            if (state.loading) {
                LoadingBox()
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("لا توجد فيديوهات قصيرة الآن", color = p.dim, fontSize = 13.sp)
                    val report = state.report
                    if (!report.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = report,
                            color = p.dim.copy(alpha = 0.7f),
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 28.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Pressable(onClick = { vm.loadShorts() }, scale = 0.95f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF272727))
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text("إعادة المحاولة", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { state.items.size })

            // One player serves every page, so the surface itself follows the finger:
            // without this the pages move but the video stays put until the next one loads.
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = PlayerHolder.player()
                    }
                },
                update = { view -> view.player = PlayerHolder.player() },
                onRelease = { view -> view.player = null },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = -pagerState.currentPageOffsetFraction * size.height
                    }
            )

            LaunchedEffect(pagerState.currentPage) {
                val item = state.items.getOrNull(pagerState.currentPage)
                if (item != null && PlayerHolder.current?.id != item.id) {
                    vm.playShort(item)
                }
                if (pagerState.currentPage >= state.items.size - 2) {
                    vm.loadMoreShorts()
                }
            }

            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = state.items[page]
                val current = PlayerHolder.current
                val title = if (current?.id == item.id) current.title else ""
                val channel = if (current?.id == item.id) current.channel else ""
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    if (channel.isNotBlank()) {
                        Text(channel, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    }
                }
            }

            Pressable(
                onClick = { PlayerHolder.toggle() },
                scale = 0.9f,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (PlayerHolder.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
