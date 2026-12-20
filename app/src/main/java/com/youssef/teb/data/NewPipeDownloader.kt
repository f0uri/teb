package com.youssef.teb.data

import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

class NewPipeDownloader : Downloader() {

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response = execute(request, emptyMap())

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request, headers: Map<String, List<String>>): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val data = request.dataToSend()

        val builder = okhttp3.Request.Builder()
            .method(httpMethod, data?.toRequestBody())
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept-Language", "ar,en;q=0.8")

        for ((name, values) in headers) {
            if (values.size > 1) {
                builder.removeHeader(name)
                for (value in values) builder.addHeader(name, value)
            } else if (values.size == 1) {
                builder.header(name, values[0])
            }
        }

        val call = YouTubeHttp.client.newCall(builder.build())
        call.execute().use { response ->
            val body = response.body?.string()
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha challenge requested", url)
            }
            return Response(
                response.code,
                response.message,
                body,
                response.header("Location"),
                response.headers.toMultimap()
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
