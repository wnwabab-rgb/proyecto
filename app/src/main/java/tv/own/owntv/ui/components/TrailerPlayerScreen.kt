package tv.own.owntv.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

/**
 * Clean native YouTube Embed trailer player:
 * - Uses YouTube's own embed player and controls directly (no custom extractor script or duplicate HUD).
 * - Focuses the WebView for native remote navigation (Play/Pause, Seek, Subtitles, Settings) and exits on Back.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val safeId = remember(videoKey) { videoKey.replace(Regex("""[^A-Za-z0-9_-]"""), "") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var exited by remember { mutableStateOf(false) }
    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            onExit()
        }
    }

    val html = remember(safeId) { buildNativeYouTubeEmbedHtml(safeId) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = exitOnce,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler { exitOnce() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        keepScreenOn = true
                        isFocusable = true
                        isFocusableInTouchMode = true
                        runCatching {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                        }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            cacheMode = WebSettings.LOAD_DEFAULT
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            userAgentString = "Mozilla/5.0 (Linux; Android 14; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                        }
                        webChromeClient = object : WebChromeClient() {
                            private val emptyPoster = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                            override fun getDefaultVideoPoster(): Bitmap = emptyPoster
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                view?.requestFocus()
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val host = request?.url?.host?.lowercase(Locale.ROOT).orEmpty()
                                return !(host.contains("youtube.com") || host.contains("youtube-nocookie.com") || host.contains("googlevideo.com") || host.contains("ytimg.com"))
                            }
                        }
                        loadDataWithBaseURL("https://tv.own.owntv", html, "text/html", "UTF-8", null)
                        requestFocus()
                        webViewRef = this
                    }
                },
            )

            if (isLoading) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    OwnTVSpinner(sizeDp = 48)
                }
            }
        }
    }
}

private fun buildNativeYouTubeEmbedHtml(videoId: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="referrer" content="strict-origin-when-cross-origin">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<style>
  html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
  iframe { position: fixed; inset: 0; width: 100%; height: 100%; border: 0; background: #000; }
</style>
</head>
<body>
<iframe
  src="https://www.youtube.com/embed/$videoId?autoplay=1&controls=1&fs=0&rel=0&modestbranding=1&playsinline=1&hl=es-419&cc_lang_pref=es-419&origin=https%3A%2F%2Ftv.own.owntv"
  allow="autoplay; encrypted-media; picture-in-picture"
  referrerpolicy="strict-origin-when-cross-origin"
  allowfullscreen="false">
</iframe>
</body>
</html>
""".trimIndent()
