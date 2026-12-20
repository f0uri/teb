package com.youssef.teb.player

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The real youtube.com player, hosted in a WebView.
 *
 * This exists because the native path keeps meeting YouTube's delivery gates: the SABR
 * endpoint answers only a matching client identity, and googlevideo refuses some direct
 * urls on the device. The web player is the same player the site ships, so it works the
 * way the site works; the only thing added on top is ad removal (assets/adblock.js).
 *
 * Playback needs no account. Sign-in inside a WebView is a different matter: Google refuses
 * it there ("this browser or app may not be secure"), so the web player is shipped as an
 * anonymous playback path. A real account would need a TV device-code flow or imported
 * cookies, which this build does not do. Nothing about a Google account is handled here and
 * no credential ever leaves the device.
 */
object WebPlayerMode {
    /** True when the watch screen should host the web player instead of the native one. */
    @Volatile
    var enabled: Boolean = true

    /** Last console message from the page, for the diagnostics line. */
    @Volatile
    var lastConsole: String? = null
}

/**
 * The honest WebView UA with only the "; wv" marker removed.
 *
 * Independent projects converge on this: keep the engine and version the WebView really
 * reports and drop only the marker that announces "this is an embedded browser".
 * Impersonating plain Chrome breaks the attestation in the other direction.
 */
private fun honestUserAgent(webView: WebView): String {
    val base = runCatching { WebSettings.getDefaultUserAgent(webView.context) }
        .getOrDefault("")
        .ifBlank { MOBILE_UA }
    return base.replace(Regex(";\\s*wv\\b"), "")
}

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/122.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebView(videoId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    val webView = remember(videoId) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.loadsImagesAutomatically = true
            settings.userAgentString = honestUserAgent(this)
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            setBackgroundColor(android.graphics.Color.BLACK)

            val cookies = CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setAcceptThirdPartyCookies(this, true)

            val script = runCatching {
                context.assets.open("adblock.js").bufferedReader().use { it.readText() }
            }.getOrDefault("")

            val inject = {
                if (script.isNotEmpty()) evaluateJavascript(script, null)
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    // A CSP violation or a JS exception here is the difference between
                    // "YouTube refused" and "our page is broken".
                    WebPlayerMode.lastConsole = message.message().take(300)
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    inject()
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    inject()
                    cookies.flush()
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    // youtube.com navigates client-side; re-inject on every history change.
                    inject()
                }
            }
            loadUrl("https://m.youtube.com/watch?v=$videoId")
        }
    }

    // The page swaps the player element on client-side navigation, and a fresh video starts
    // a fresh ad pod, so keep the script alive for the first seconds of every page.
    DisposableEffect(webView, videoId) {
        val handler = Handler(Looper.getMainLooper())
        val script = runCatching {
            context.assets.open("adblock.js").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        var ticks = 0
        val runnable = object : Runnable {
            override fun run() {
                if (script.isNotEmpty()) webView.evaluateJavascript(script, null)
                ticks++
                if (ticks < 30) handler.postDelayed(this, 1000)
            }
        }
        handler.post(runnable)
        onDispose {
            handler.removeCallbacks(runnable)
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }

    AndroidView(factory = { webView }, modifier = modifier.fillMaxSize())
}
