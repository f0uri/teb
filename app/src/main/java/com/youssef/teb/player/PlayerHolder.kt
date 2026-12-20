package com.youssef.teb.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.youssef.teb.data.NewPipeDownloader
import com.youssef.teb.data.SabrDataSource
import com.youssef.teb.data.SabrSession
import com.youssef.teb.data.StreamOption
import com.youssef.teb.data.VideoItem
import com.youssef.teb.data.YouTubeHttp

object PlayerHolder {

    private var exo: ExoPlayer? = null

    var current by mutableStateOf<VideoItem?>(null)
        private set
    var option by mutableStateOf<StreamOption?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var speed by mutableStateOf(1f)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var options: List<StreamOption> = emptyList()
    private var index: Int = 0
    private var sabr: SabrSession? = null

    fun init(context: Context) {
        if (exo != null) return
        val player = ExoPlayer.Builder(context.applicationContext).build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlayerError(e: PlaybackException) {
                // A stream URL can be refused (403) or expire; move to the next quality
                // instead of leaving a black player on screen.
                val next = index + 1
                if (next < options.size) {
                    index = next
                    applySource(context.applicationContext, options[next])
                } else {
                    error = describe(e) + context()
                    playing = false
                }
            }
        })
        exo = player
    }

    fun player(): ExoPlayer? = exo

    fun tick() {
        val p = exo ?: return
        positionMs = p.currentPosition.coerceAtLeast(0L)
        durationMs = p.duration.coerceAtLeast(0L)
    }

    fun play(context: Context, item: VideoItem, opt: StreamOption) {
        play(context, item, listOf(opt))
    }

    /** Plays the first option, then walks the rest if a stream is refused. */
    fun play(context: Context, item: VideoItem, list: List<StreamOption>) {
        init(context)
        val p = exo ?: return
        current = item
        error = null
        options = list.filter { it.videoUrl != null || it.muxedUrl != null || it.sabr != null }
        if (options.isEmpty()) {
            error = "لا توجد روابط تشغيل صالحة لهذا الفيديو."
            return
        }
        index = 0
        applySource(context.applicationContext, options[0])
    }

    private fun applySource(context: Context, opt: StreamOption) {
        val p = exo ?: return
        option = opt

        // SABR: YouTube published no plain url, so both tracks come from the streaming
        // endpoint through one session that demultiplexes by itag.
        opt.sabr?.let { plan ->
            sabr?.stop()
            val session = SabrSession(plan)
            sabr = session
            val videoSource = ProgressiveMediaSource.Factory(
                DataSource.Factory { SabrDataSource(session, audio = false) }
            ).createMediaSource(MediaItem.fromUri("sabr://video"))
            val source = if (plan.audio != null) {
                val audioSource = ProgressiveMediaSource.Factory(
                    DataSource.Factory { SabrDataSource(session, audio = true) }
                ).createMediaSource(MediaItem.fromUri("sabr://audio"))
                MergingMediaSource(videoSource, audioSource)
            } else {
                videoSource
            }
            p.stop()
            p.setMediaSource(source)
            p.prepare()
            p.playWhenReady = true
            p.setPlaybackSpeed(speed)
            return
        }
        sabr?.stop()
        sabr = null

        // googlevideo checks the client identity and the referer, so send the same user
        // agent that produced the URL plus a youtube referer.
        val userAgent = opt.userAgent ?: NewPipeDownloader.USER_AGENT
        val http = OkHttpDataSource.Factory(YouTubeHttp.client)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to "https://www.youtube.com/",
                    "Origin" to "https://www.youtube.com",
                    "Accept-Language" to "ar,en;q=0.8"
                )
            )
        val dataSource = DefaultDataSource.Factory(context, http)
        val factory = ProgressiveMediaSource.Factory(dataSource)

        val source = when {
            opt.videoUrl != null && opt.audioUrl != null -> MergingMediaSource(
                factory.createMediaSource(MediaItem.fromUri(opt.videoUrl)),
                factory.createMediaSource(MediaItem.fromUri(opt.audioUrl))
            )
            opt.muxedUrl != null -> factory.createMediaSource(MediaItem.fromUri(opt.muxedUrl))
            opt.videoUrl != null -> factory.createMediaSource(MediaItem.fromUri(opt.videoUrl))
            else -> {
                error = "لا توجد روابط تشغيل صالحة لهذا الفيديو."
                return
            }
        }

        p.stop()
        p.setMediaSource(source)
        p.prepare()
        p.playWhenReady = true
        p.setPlaybackSpeed(speed)
    }

    private fun describe(error: PlaybackException): String {
        val code = error.errorCodeName
        val cause = error.cause?.message?.take(160).orEmpty()
        return "تعذر التشغيل (" + code + ")" + if (cause.isBlank()) "" else ": " + cause
    }

    /** Which source was playing when it failed, so a screenshot names the failing path. */
    private fun context(): String {
        val opt = option ?: return ""
        if (opt.sabr != null) return " · SABR clientId=" + opt.sabr.clientId
        val url = opt.videoUrl ?: opt.muxedUrl ?: return " · " + opt.label
        val host = runCatching { android.net.Uri.parse(url).host }.getOrNull().orEmpty()
        val flags = buildString {
            if (url.contains("pot=")) append(" pot")
            if (Regex("[?&]n=").containsMatchIn(url)) append(" n")
            if (url.contains("expire=")) append(" expire")
        }
        return " · " + opt.label + " · " + host + flags
    }

    fun toggle() {
        val p = exo ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun pause() {
        exo?.pause()
    }

    fun seekTo(ms: Long) {
        exo?.seekTo(ms)
    }

    fun changeSpeed(value: Float) {
        speed = value
        exo?.setPlaybackSpeed(value)
    }

    fun stop() {
        sabr?.stop()
        sabr = null
        val p = exo ?: return
        p.stop()
        p.clearMediaItems()
        current = null
        option = null
        playing = false
        positionMs = 0L
        durationMs = 0L
    }
}
