package com.youssef.teb.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * poToken provider: a hidden WebView runs YouTube's BotGuard interpreter and mints a
 * proof-of-origin token per video. The integrity token lives ~12h inside the page, so
 * the expensive part happens once per app session.
 */
object PoToken {

    private const val BASE_URL = "https://www.youtube.com/"

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var ready = false

    private val waiting = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val main = Handler(Looper.getMainLooper())
    private var counter = 0

    @Volatile
    var lastError: String? = null
        private set

    class Bridge {
        @JavascriptInterface
        fun done(id: String, token: String) {
            waiting.remove(id)?.complete(token)
        }

        @JavascriptInterface
        fun fail(id: String, message: String) {
            lastError = message
            waiting.remove(id)?.complete(null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensure(context: Context) {
        if (webView != null) return
        val view = WebView(context.applicationContext)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.userAgentString =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        view.addJavascriptInterface(Bridge(), "TebPo")
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                ready = true
            }
        }
        view.loadUrl(BASE_URL)
        webView = view
    }

    /** Mints a token bound to this videoId, or null when BotGuard could not run. */
    suspend fun mint(context: Context, videoId: String): String? = withContext(Dispatchers.IO) {
        val deferred = CompletableDeferred<String?>()
        val id = "t" + (++counter)

        val posted = CompletableDeferred<Boolean>()
        main.post {
            try {
                ensure(context)
                posted.complete(true)
            } catch (error: Throwable) {
                lastError = error.message
                posted.complete(false)
            }
        }
        if (!posted.await()) return@withContext null

        var waited = 0
        while (!ready && waited < 8000) {
            delay(200)
            waited += 200
        }

        waiting[id] = deferred
        main.post {
            val view = webView
            if (view == null) {
                waiting.remove(id)?.complete(null)
                return@post
            }
            view.evaluateJavascript(
                "window.__tebMint('" + videoId + "').then(function(t){TebPo.done('" + id + "', t)}).catch(function(e){TebPo.fail('" + id + "', '' + e)});",
                null
            )
        }

        withTimeoutOrNull(25_000L) { deferred.await() }
    }
}
