package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.api.ApiClient
import com.example.data.api.originFromReferer

/**
 * Clean, unobstructed responsive 16:9 cinema WebView for iframe embeds.
 * - Zero floating overlay views or edge drag rails blocking native iframe controls
 *   (Play/Pause, Seek bar, Audio track selector, Fullscreen).
 * - referrerpolicy="no-referrer", allowfullscreen, no restrictive sandbox.
 * - Silent popup/ad blocking and background .m3u8/.mp4 sniffing to enable downloads.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbedCinemaPlayer(
    url: String,
    referer: String?,
    noReferrer: Boolean = true,
    onSniffedStream: (streamUrl: String, isMp4: Boolean, referer: String?) -> Unit,
    onCustomViewChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val blockedHostTokens = remember {
        listOf(
            "doubleclick", "googlesyndication", "adservice", "popads", "popcash",
            "propellerads", "exoclick", "juicyads", "adsterra", "bet365", "1xbet",
            "onclickalgo", "monetag", "adnxs", "outbrain", "taboola", "revenuecpm"
        )
    }

    val webViewHolder = remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { customViewCallback?.onCustomViewHidden() }
            webViewHolder.value?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewHolder.value = null
        }
    }

    Box(modifier = modifier.background(androidx.compose.ui.graphics.Color.Black)) {
        if (customView != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(Color.BLACK)
                    }
                },
                update = { container ->
                    container.removeAllViews()
                    (customView?.parent as? ViewGroup)?.removeView(customView)
                    customView?.let {
                        container.addView(
                            it,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(Color.BLACK)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString = ApiClient.BROWSER_USER_AGENT
                            allowFileAccess = false
                            allowContentAccess = false
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                customView = view
                                customViewCallback = callback
                                onCustomViewChanged(true)
                            }

                            override fun onHideCustomView() {
                                customView = null
                                customViewCallback?.onCustomViewHidden()
                                customViewCallback = null
                                onCustomViewChanged(false)
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString().orEmpty()
                                val lower = target.lowercase()
                                if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
                                    return true // block intent://, market://, tel:// popups
                                }
                                if (blockedHostTokens.any { lower.contains(it) }) {
                                    return true
                                }
                                val targetHost = Uri.parse(target).host.orEmpty().lowercase()
                                val initialHost = Uri.parse(url).host.orEmpty().lowercase()
                                val isAllowedSameOrigin = targetHost == initialHost ||
                                    targetHost.contains("zephyrix") ||
                                    targetHost.contains("watchanimeworld") ||
                                    targetHost.contains("animesalt") ||
                                    targetHost.contains("abyss") ||
                                    targetHost.contains("stream") ||
                                    targetHost.contains("embed") ||
                                    targetHost.contains("player") ||
                                    targetHost.contains("cdn")
                                return !isAllowedSameOrigin && request?.isForMainFrame == true
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString().orEmpty()
                                val lower = reqUrl.lowercase()
                                if (blockedHostTokens.any { lower.contains(it) }) {
                                    return WebResourceResponse("text/plain", "utf-8", "".byteInputStream())
                                }
                                val isHls = lower.contains(".m3u8")
                                val isMp4 = lower.contains(".mp4")
                                if (reqUrl.startsWith("https://", true) && (isHls || isMp4)) {
                                    val ref = request?.requestHeaders?.get("Referer") ?: referer ?: url
                                    mainHandler.post {
                                        onSniffedStream(reqUrl, isMp4 && !isHls, ref)
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }
                        val loadKey = "$url|$noReferrer"
                        tag = loadKey
                        loadEmbedSource(this, url, referer, noReferrer)
                        webViewHolder.value = this
                    }
                },
                update = { wv ->
                    val loadKey = "$url|$noReferrer"
                    if (wv.tag != loadKey) {
                        wv.tag = loadKey
                        loadEmbedSource(wv, url, referer, noReferrer)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun loadEmbedSource(webView: WebView, url: String, referer: String?, noReferrer: Boolean) {
    if (noReferrer) {
        val escapedUrl = url
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val html = """
            <!doctype html>
            <html>
              <head>
                <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
                <meta name="referrer" content="no-referrer"/>
                <style>
                  html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                  iframe { border:0; position:fixed; inset:0; width:100%; height:100%; background:#000; }
                </style>
              </head>
              <body>
                <iframe src="$escapedUrl" referrerpolicy="no-referrer" allowfullscreen allow="autoplay; fullscreen; encrypted-media; picture-in-picture"></iframe>
              </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    } else {
        val headers = buildMap {
            if (!referer.isNullOrBlank()) {
                put("Referer", referer)
                originFromReferer(referer)?.let { put("Origin", it) }
            }
        }
        webView.loadUrl(url, headers)
    }
}
