package com.youssef.teb

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.youssef.teb.data.FeedCache
import com.youssef.teb.data.YouTubeRepository
import com.youssef.teb.data.NewPipeDownloader
import com.youssef.teb.player.PlayerHolder
import org.schabi.newpipe.extractor.NewPipe

class App : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        NewPipe.init(NewPipeDownloader())
        FeedCache.init(this)
        YouTubeRepository.appContext = this
        PlayerHolder.init(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory()) }
            .build()
}
