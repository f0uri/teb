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
    val userAgent: String? = null,
    /** Set when YouTube published no plain url and the only delivery path is SABR. */
    val sabr: SabrPlan? = null
)

data class CommentItem(
    val author: String,
    val text: String,
    val likes: Long,
    val age: String?
)

data class VideoDetail(
    val item: VideoItem,
    val description: String,
    val options: List<StreamOption>,
    val related: List<VideoItem>,
    val comments: List<CommentItem> = emptyList(),
    val commentsError: String? = null
)

data class Page(val items: List<VideoItem>, val next: Any?)
