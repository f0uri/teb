package com.youssef.teb.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.youssef.teb.data.VideoItem
import com.youssef.teb.player.PlayerHolder
import com.youssef.teb.ui.formatDuration
import com.youssef.teb.ui.metaLine
import com.youssef.teb.ui.theme.LocalYt

@Composable
fun YtLogo(modifier: Modifier = Modifier) {
    val p = LocalYt.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(width = 30.dp, height = 21.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(p.red),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "YouTube",
            color = p.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.6).sp
        )
    }
}

@Composable
fun YtTopBar(onSearch: () -> Unit) {
    val p = LocalYt.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = "بحث", tint = p.text, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(20.dp))
            Icon(Icons.Filled.Notifications, contentDescription = null, tint = p.text, modifier = Modifier.size(23.dp))
            Spacer(Modifier.width(20.dp))
            Icon(Icons.Filled.Cast, contentDescription = null, tint = p.text, modifier = Modifier.size(23.dp))
        }
        Pressable(onClick = onSearch, scale = 0.97f) {
            YtLogo()
        }
    }
}

@Composable
fun ChipRow(
    items: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onFilters: (() -> Unit)? = null
) {
    val p = LocalYt.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.first }) { entry ->
                val isSelected = entry.first == selected
                Pressable(onClick = { onSelect(entry.first) }, scale = 0.96f) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) p.chipSel else p.chip)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = entry.second,
                            color = if (isSelected) p.chipSelText else p.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
        if (onFilters != null) {
            Spacer(Modifier.width(8.dp))
            Pressable(onClick = onFilters, scale = 0.96f) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.chip)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = p.text, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("الفلاتر", color = p.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun DurationBadge(text: String) {
    if (text.isBlank()) return
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xCC000000))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(text = text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun VideoCard(item: VideoItem, onClick: () -> Unit) {
    val p = LocalYt.current
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Pressable(onClick = onClick, scale = 0.985f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.chip)
            ) {
                if (item.thumbnail != null) {
                    AsyncImage(
                        model = item.thumbnail,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    DurationBadge(formatDuration(item.duration))
                }
            }
        }
        Row(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            Avatar(url = item.channelAvatar, size = 36)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = p.text,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.ui.text.TextStyle(
                        textDirection = androidx.compose.ui.text.style.TextDirection.Content
                    )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = metaLine(item),
                    color = p.dim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.MoreVert, contentDescription = null, tint = p.text, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun Avatar(url: String?, size: Int) {
    val p = LocalYt.current
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(p.chip),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Filled.Person, contentDescription = null, tint = p.dim, modifier = Modifier.size((size / 2).dp))
        }
    }
}

@Composable
fun VideoRow(item: VideoItem, onClick: () -> Unit) {
    val p = LocalYt.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Pressable(onClick = onClick, scale = 0.97f) {
            Box(
                modifier = Modifier
                    .width(148.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.chip)
            ) {
                if (item.thumbnail != null) {
                    AsyncImage(model = item.thumbnail, contentDescription = null, modifier = Modifier.fillMaxSize())
                }
                Box(modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)) {
                    DurationBadge(formatDuration(item.duration))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = p.text,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = item.channel,
                color = p.dim,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = listOf(
                com.youssef.teb.ui.formatViews(item.views),
                item.uploaded.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    color = p.dim,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Filled.MoreVert, contentDescription = null, tint = p.text, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun YtBottomBar(tab: String, onTab: (String) -> Unit) {
    val p = LocalYt.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(p.bg)
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        BottomItem("home", "الرئيسية", Icons.Filled.Home, tab, onTab)
        BottomItem("shorts", "Shorts", Icons.Filled.SmartDisplay, tab, onTab)
        BottomItem("subs", "الاشتراكات", Icons.Filled.Subscriptions, tab, onTab)
        BottomItem("you", "أنت", Icons.Filled.Person, tab, onTab)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BottomItem(
    id: String,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tab: String,
    onTab: (String) -> Unit
) {
    val p = LocalYt.current
    val selected = tab == id
    Pressable(onClick = { onTab(id) }, scale = 0.95f, modifier = Modifier.weight(1f)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) p.text else p.dim,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                color = if (selected) p.text else p.dim,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val p = LocalYt.current
    val item = PlayerHolder.current ?: return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pressable(onClick = onOpen, scale = 0.97f) {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(p.chip)
                ) {
                    if (item.thumbnail != null) {
                        AsyncImage(model = item.thumbnail, contentDescription = null, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = p.text,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.channel,
                    color = p.dim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Pressable(onClick = { PlayerHolder.toggle() }, scale = 0.9f) {
                Icon(
                    imageVector = if (PlayerHolder.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = p.text,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Pressable(onClick = { PlayerHolder.stop() }, scale = 0.9f) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = p.text, modifier = Modifier.size(20.dp))
            }
        }
        val total = PlayerHolder.durationMs
        val fraction = if (total > 0) (PlayerHolder.positionMs.toFloat() / total).coerceIn(0f, 1f) else 0f
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(p.red)
            )
        }
    }
}

@Composable
fun SectionHeader(text: String, trailing: String? = null) {
    val p = LocalYt.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (!trailing.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(text = trailing, color = p.dim, fontSize = 12.sp)
        }
    }
}

@Composable
fun Divider() {
    val p = LocalYt.current
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(p.divider))
}

@Composable
fun LoadingBox() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
fun ErrorBox(message: String, detail: String? = null, onRetry: () -> Unit) {
    val p = LocalYt.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            color = p.dim,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 28.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = detail,
                color = p.dim.copy(alpha = 0.7f),
                fontSize = 10.sp,
                lineHeight = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 28.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Pressable(onClick = onRetry, scale = 0.95f) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.chip)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text("إعادة المحاولة", color = p.text, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun NavBack(onBack: () -> Unit) {
    val p = LocalYt.current
    Pressable(onClick = onBack, scale = 0.9f) {
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = null,
            tint = p.text,
            modifier = Modifier.size(22.dp)
        )
    }
}
