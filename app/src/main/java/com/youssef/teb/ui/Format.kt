package com.youssef.teb.ui

import com.youssef.teb.data.VideoItem
import java.util.Locale

fun formatViews(views: Long): String {
    if (views <= 0) return ""
    return when {
        views < 1_000 -> "$views مشاهدة"
        views < 1_000_000 -> String.format(Locale.US, "%.1f", views / 1_000.0) + " ألف مشاهدة"
        else -> String.format(Locale.US, "%.1f", views / 1_000_000.0) + " مليون مشاهدة"
    }
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun metaLine(item: VideoItem): String {
    val parts = ArrayList<String>(3)
    if (item.channel.isNotBlank()) parts.add(item.channel)
    val views = formatViews(item.views)
    if (views.isNotEmpty()) parts.add(views)
    val uploaded = item.uploaded
    if (!uploaded.isNullOrBlank()) parts.add(uploaded)
    return parts.joinToString(" · ")
}
