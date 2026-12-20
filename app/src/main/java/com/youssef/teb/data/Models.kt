package com.youssef.teb.data

data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val channelAvatar: String?,
    val views: Long,
    val uploaded: String?,
    val uploadedAt: Long,
    val duration: Long,
    val thumbnail: String?
)

data class StreamOption(
    val label: String,
    val videoUrl: String?,
    val audioUrl: String?,
    val muxedUrl: String?,
    val height: Int,
    val userAgent: String? = null
)

data class VideoDetail(
    val item: VideoItem,
    val description: String,
    val options: List<StreamOption>,
    val related: List<VideoItem>
)

data class Page(val items: List<VideoItem>, val next: Any?)
