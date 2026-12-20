package com.youssef.teb.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.youssef.teb.player.PlayerHolder
import com.youssef.teb.ui.AppViewModel
import com.youssef.teb.ui.components.Avatar
import com.youssef.teb.ui.components.Divider
import com.youssef.teb.ui.components.LoadingBox
import com.youssef.teb.ui.components.Pressable
import com.youssef.teb.ui.components.SectionHeader
import com.youssef.teb.ui.components.VideoRow
import com.youssef.teb.ui.arabicDigits
import com.youssef.teb.ui.formatClock
import com.youssef.teb.ui.metaLine
import com.youssef.teb.ui.formatViews
import com.youssef.teb.ui.theme.LocalYt
import kotlinx.coroutines.delay

@Composable
fun WatchScreen(vm: AppViewModel, videoId: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val p = LocalYt.current
    val state = vm.watch

    LaunchedEffect(videoId) {
        if (vm.watch?.detail?.item?.id != videoId) vm.openVideo(videoId)
    }
    LaunchedEffect(Unit) {
        while (true) {
            PlayerHolder.tick()
            delay(400)
        }
    }

    val detail = state?.detail

    Box(modifier = Modifier.fillMaxSize().background(p.bg)) {
        if (detail == null) {
            if (state?.loading == true) {
                LoadingBox()
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = state?.error ?: "تعذر تشغيل الفيديو",
                        color = p.dim,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pressable(onClick = { vm.openVideo(videoId) }, scale = 0.95f) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(p.chip)
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text("إعادة المحاولة", color = p.text, fontSize = 13.sp)
                            }
                        }
                        val report = state?.diagnostics
                        if (!report.isNullOrBlank()) {
                            CopyReportButton(report = report)
                        }
                    }
                    val report = state?.diagnostics
                    if (!report.isNullOrBlank()) {
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = report,
                            color = p.dim.copy(alpha = 0.75f),
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    PlayerBlock(videoId = videoId, onBack = onBack)
                }
                // Anything that stopped playback is shown here, with the raw per-client
                // report and a one-tap copy so it can be sent back verbatim.
                val problem = PlayerHolder.error ?: state?.error
                val report = state?.diagnostics
                if (problem != null) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(text = problem, color = p.text, fontSize = 13.sp, lineHeight = 19.sp)
                            if (!report.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = report,
                                    color = p.dim.copy(alpha = 0.8f),
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp
                                )
                                Spacer(Modifier.height(10.dp))
                                Row {
                                    CopyReportButton(report = report)
                                    Spacer(Modifier.width(10.dp))
                                    Pressable(onClick = { vm.openVideo(videoId) }, scale = 0.95f) {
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
                        }
                    }
                }
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = detail.item.title,
                            color = p.text,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            style = androidx.compose.ui.text.TextStyle(
                        textDirection = androidx.compose.ui.text.style.TextDirection.Content
                    )
                        )
                        Spacer(Modifier.height(6.dp))
                        val meta = metaLine(detail.item)
                        Text(text = meta, color = p.dim, fontSize = 12.sp)
                    }
                }
                item {
                    ActionRow(onQuality = { })
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(url = detail.item.channelAvatar, size = 40)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(detail.item.channel, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("قناة على YouTube", color = p.dim, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(p.text)
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) {
                            Text("اشتراك", color = p.bg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                item { Divider() }
                item {
                    SectionHeader(
                        text = "التعليقات",
                        trailing = if (detail.comments.isEmpty()) {
                            "٠"
                        } else {
                            arabicDigits(detail.comments.size.toString())
                        }
                    )
                }
                if (detail.comments.isEmpty()) {
                    item {
                        Text(
                            text = detail.commentsError?.let { "تعذر تحميل التعليقات: " + it }
                                ?: "لا توجد تعليقات على هذا الفيديو",
                            color = p.dim,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    items(detail.comments) { comment ->
                        CommentRow(comment)
                    }
                }
                item { Divider() }
                item { SectionHeader("التالي") }
                items(detail.related, key = { it.id }) { item ->
                    VideoRow(item) { onOpen(item.id) }
                }
            }
        }
    }
}

@Composable
private fun PlayerBlock(videoId: String, onBack: () -> Unit) {
    val p = LocalYt.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
    ) {
        if (com.youssef.teb.player.WebPlayerMode.enabled) {
            // The real youtube.com player: the session lives in the app's cookie store, and
            // assets/adblock.js removes the ads. The native player stays available in settings.
            com.youssef.teb.player.YouTubeWebView(
                videoId = videoId,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = PlayerHolder.player()
                    }
                },
                update = { view -> view.player = PlayerHolder.player() },
                onRelease = { view -> view.player = null },
                modifier = Modifier.fillMaxSize()
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Pressable(onClick = onBack, scale = 0.9f) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Pressable(
            onClick = { PlayerHolder.toggle() },
            scale = 0.9f,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (PlayerHolder.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            val total = PlayerHolder.durationMs
            val position = PlayerHolder.positionMs
            val fraction = if (total > 0) (position.toFloat() / total).coerceIn(0f, 1f) else 0f
            Slider(
                value = fraction,
                onValueChange = { value ->
                    if (total > 0) PlayerHolder.seekTo((value * total).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = p.red,
                    activeTrackColor = p.red,
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth().height(24.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${formatClock(position)} / ${formatClock(total)}",
                    color = Color.White,
                    fontSize = 11.sp
                )
                Text(
                    text = "1x",
                    color = Color.White,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ActionRow(onQuality: () -> Unit) {
    val p = LocalYt.current
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.chip)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = p.text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("إعجاب", color = p.text, fontSize = 13.sp)
                Spacer(Modifier.width(14.dp))
                Icon(Icons.Filled.ThumbDown, contentDescription = null, tint = p.text, modifier = Modifier.size(18.dp))
            }
        }
        item { Pill("مشاركة", Icons.Filled.Share) }
        item { Pill("تنزيل", Icons.Filled.Download) }
        item { Pill("حفظ", Icons.Filled.PlaylistAdd) }
        item { Pill("قص", Icons.Filled.ContentCut) }
    }
}

@Composable
private fun Pill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val p = LocalYt.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.chip)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = p.text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = p.text, fontSize = 13.sp)
    }
}

@Composable
private fun CopyReportButton(report: String) {
    val p = LocalYt.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }
    Pressable(
        onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("TEB", report))
            copied = true
        },
        scale = 0.95f
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(p.chip)
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(if (copied) "تم النسخ" else "نسخ التقرير", color = p.text, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CommentRow(comment: com.youssef.teb.data.CommentItem) {
    val p = LocalYt.current
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.chip),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = comment.author.take(1).ifBlank { "؟" },
                    color = p.dim,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = comment.author.ifBlank { "مستخدم" },
                color = p.dim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            val age = comment.age
            if (!age.isNullOrBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(text = arabicDigits(age), color = p.dim, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(text = comment.text, color = p.text, fontSize = 13.sp, lineHeight = 19.sp)
        if (comment.likes > 0) {
            Spacer(Modifier.height(6.dp))
            Text(text = formatViews(comment.likes), color = p.dim, fontSize = 11.sp)
        }
    }
}
