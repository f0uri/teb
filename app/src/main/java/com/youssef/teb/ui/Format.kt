package com.youssef.teb.ui

import com.youssef.teb.data.VideoItem
import java.util.Locale

/** 0-9 -> ٠-٩ so a number never splits an Arabic sentence into mixed-direction runs. */
fun arabicDigits(value: String): String {
    val builder = StringBuilder(value.length)
    for (character in value) {
        builder.append(
            when (character) {
                '0' -> '٠'
                '1' -> '١'
                '2' -> '٢'
                '3' -> '٣'
                '4' -> '٤'
                '5' -> '٥'
                '6' -> '٦'
                '7' -> '٧'
                '8' -> '٨'
                '9' -> '٩'
                '.' -> '٫'
                else -> character
            }
        )
    }
    return builder.toString()
}

fun formatViews(views: Long): String {
    if (views <= 0) return ""
    return when {
        views < 1_000 -> arabicDigits(views.toString()) + " مشاهدة"
        views < 1_000_000 -> arabicDigits(String.format(Locale.US, "%.1f", views / 1_000.0)) + " ألف مشاهدة"
        else -> arabicDigits(String.format(Locale.US, "%.1f", views / 1_000_000.0)) + " مليون مشاهدة"
    }
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    val raw = if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
    return arabicDigits(raw)
}

fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val raw = if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
    return arabicDigits(raw)
}

/** Age in Arabic, computed from the timestamp so no English unit can leak in. */
fun formatAgo(uploadedAt: Long, fallback: String?): String {
    if (uploadedAt <= 0L) return fallback.orEmpty()
    val minutes = ((System.currentTimeMillis() - uploadedAt) / 60_000L).coerceAtLeast(0)
    return when {
        minutes < 60 -> "قبل " + arabicDigits(minutes.toString()) + " دقيقة"
        minutes < 24 * 60 -> "قبل " + arabicDigits((minutes / 60).toString()) + " ساعة"
        minutes < 30L * 24 * 60 -> "قبل " + arabicDigits((minutes / (24 * 60)).toString()) + " يوم"
        minutes < 365L * 24 * 60 -> "قبل " + arabicDigits((minutes / (30L * 24 * 60)).toString()) + " شهر"
        else -> "قبل " + arabicDigits((minutes / (365L * 24 * 60)).toString()) + " سنة"
    }
}

fun metaLine(item: VideoItem): String {
    val parts = ArrayList<String>(3)
    if (item.channel.isNotBlank()) parts.add(item.channel)
    val views = formatViews(item.views)
    if (views.isNotEmpty()) parts.add(views)
    val ago = formatAgo(item.uploadedAt, item.uploaded)
    if (ago.isNotBlank()) parts.add(ago)
    return parts.joinToString(" · ")
}
