package com.youssef.teb.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.youssef.teb.data.NewPipeDownloader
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

    fun init(context: Context) {
        if (exo != null) return
        val player = ExoPlayer.Builder(context.applicationContext).build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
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
        init(context)
        val p = exo ?: return
        current = item
        option = opt

        val http = OkHttpDataSource.Factory(YouTubeHttp.client)
            .setUserAgent(NewPipeDownloader.USER_AGENT)
        val dataSource = DefaultDataSource.Factory(context.applicationContext, http)
        val factory = ProgressiveMediaSource.Factory(dataSource)

        val source = if (opt.videoUrl != null && opt.audioUrl != null) {
            MergingMediaSource(
                factory.createMediaSource(MediaItem.fromUri(opt.videoUrl)),
                factory.createMediaSource(MediaItem.fromUri(opt.audioUrl))
            )
        } else {
            val muxed = opt.muxedUrl ?: return
            factory.createMediaSource(MediaItem.fromUri(muxed))
        }

        p.stop()
        p.setMediaSource(source)
        p.prepare()
        p.playWhenReady = true
        p.setPlaybackSpeed(speed)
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
