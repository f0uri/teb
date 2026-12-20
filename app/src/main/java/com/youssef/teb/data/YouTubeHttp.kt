package com.youssef.teb.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object YouTubeHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}
