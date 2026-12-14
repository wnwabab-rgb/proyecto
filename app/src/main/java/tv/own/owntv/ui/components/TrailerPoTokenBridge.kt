package tv.own.owntv.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal data class HarvestedPoToken(
    val visitorData: String,
    val playerRequestPoToken: String,
    val streamingDataPoToken: String,
    val userAgent: String,
    val harvestedAtMs: Long,
    val directVideoUrl: String? = null,
    val directAudioUrl: String? = null,
) {
    fun isFresh(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        nowMs - harvestedAtMs < 4L * 60L * 60L * 1_000L
}

/**
 * Reflection/Proxy adapter for NewPipeExtractor's `PoTokenProvider` + `YoutubeStreamExtractor.setPoTokenProvider`.
 *
 * Using `Proxy.newProxyInstance` keeps compatibility across NewPipeExtractor versions regardless of
 * whether optional client methods (`getAndroidClientPoToken`, `getIosClientPoToken`, `getWebEmbedClientPoToken`)
 * exist on the `PoTokenProvider` interface. R8 preserves `org.schabi.newpipe.extractor.**`.
 */
internal object NewPipePoTokenBridge {
    @Volatile private var installed = false
    @Volatile private var cachedToken: HarvestedPoToken? = null
    @Volatile private var activeForRequests: Boolean = false

    fun currentFreshToken(): HarvestedPoToken? = cachedToken?.takeIf { it.isFresh() }

    fun activeUserAgent(defaultUa: String): String =
        if (activeForRequests) currentFreshToken()?.userAgent?.takeIf { it.isNotBlank() } ?: defaultUa else defaultUa

    fun setActive(enabled: Boolean) {
        activeForRequests = enabled
    }

    fun updateToken(token: HarvestedPoToken) {
        cachedToken = token
        ensureInstalled()
        activeForRequests = true
    }

    fun clearToken() {
        cachedToken = null
        activeForRequests = false
    }

    fun ensureInstalled(): Boolean {
        if (installed) return true
        synchronized(this) {
            if (installed) return true
            val ok = runCatching {
                val providerClass = Class.forName("org.schabi.newpipe.extractor.services.youtube.PoTokenProvider")
                val resultClass = Class.forName("org.schabi.newpipe.extractor.services.youtube.PoTokenResult")
                val extractorClass = Class.forName("org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor")
                val resultCtor = resultClass.getConstructor(
                    String::class.java,
                    String::class.java,
                    String::class.java,
                )
                val setter = extractorClass.getMethod("setPoTokenProvider", providerClass)
                val proxy = Proxy.newProxyInstance(
                    providerClass.classLoader,
                    arrayOf(providerClass),
                ) { self, method, args ->
                    when (method.name) {
                        "getWebClientPoToken", "getWebEmbedClientPoToken" -> {
                            val tok = if (activeForRequests) currentFreshToken() else null
                            if (tok == null) {
                                null
                            } else {
                                runCatching {
                                    resultCtor.newInstance(
                                        tok.visitorData,
                                        tok.playerRequestPoToken,
                                        tok.streamingDataPoToken,
                                    )
                                }.getOrNull()
                            }
                        }
                        "toString" -> "OwnTVPoTokenProvider"
                        "hashCode" -> System.identityHashCode(self)
                        "equals" -> self === args?.firstOrNull()
                        else -> null
                    }
                }
                setter.invoke(null, proxy)
                true
            }.getOrElse { err ->
                tv.own.owntv.features.diagnostics.UserActionTracker.record(
                    "TRL",
                    "POT_BIND_ERR ${err.javaClass.simpleName}:${err.message.orEmpty().take(60)}",
                )
                false
            }
            if (ok) {
                installed = true
                tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "POT_BIND_OK")
            }
            return ok
        }
    }
}

/**
 * Kept by ProGuard/R8 (`-keepclassmembers`). Receives BotGuard `visitorData` and `poToken`
 * observed from YouTube's embed page inside the short-lived hidden WebView.
 */
internal class PoTokenJsBridge(
    private val onPlayerPoToken: (visitorData: String?, poToken: String?) -> Unit,
    private val onVisitorDataFound: (visitorData: String) -> Unit,
) {
    @JavascriptInterface
    fun onPlayerRequest(visitorData: String?, poToken: String?) {
        onPlayerPoToken(visitorData?.trim()?.takeIf { it.isNotEmpty() }, poToken?.trim()?.takeIf { it.isNotEmpty() })
    }

    @JavascriptInterface
    fun onVisitorData(visitorData: String?) {
        val clean = visitorData?.trim().orEmpty()
        if (clean.length >= 10) onVisitorDataFound(clean)
    }
}

private val EMPTY_204_RESPONSE: () -> WebResourceResponse = {
    WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0)),
    )
}

private const val POT_JS_SPY = """
(function() {
  try {
    function sendVd() {
      try {
        var vd = (window.ytcfg && window.ytcfg.get) ? window.ytcfg.get('VISITOR_DATA') : null;
        if (!vd && window.ytcfg && window.ytcfg.data_) vd = window.ytcfg.data_.VISITOR_DATA;
        if (vd && window.OwnTvPot) window.OwnTvPot.onVisitorData(String(vd));
      } catch (e) {}
    }
    sendVd();
    if (!window.__ownTvPotHooked) {
      window.__ownTvPotHooked = true;
      var origFetch = window.fetch;
      if (origFetch) {
        window.fetch = function(input, init) {
          try {
            var u = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
            if (u.indexOf('/youtubei/v1/player') !== -1 && init && typeof init.body === 'string') {
              var j = JSON.parse(init.body);
              var vd = j && j.context && j.context.client ? j.context.client.visitorData : '';
              var pt = j && j.serviceIntegrityDimensions ? j.serviceIntegrityDimensions.poToken : '';
              if (window.OwnTvPot && (vd || pt)) window.OwnTvPot.onPlayerRequest(vd || '', pt || '');
            }
          } catch (e) {}
          return origFetch.apply(this, arguments);
        };
      }
      var origOpen = XMLHttpRequest.prototype.open;
      var origSend = XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.open = function(m, u) {
        this.__ownUrl = u ? String(u) : '';
        return origOpen.apply(this, arguments);
      };
      XMLHttpRequest.prototype.send = function(body) {
        try {
          if (this.__ownUrl && this.__ownUrl.indexOf('/youtubei/v1/player') !== -1 && typeof body === 'string') {
            var j = JSON.parse(body);
            var vd = j && j.context && j.context.client ? j.context.client.visitorData : '';
            var pt = j && j.serviceIntegrityDimensions ? j.serviceIntegrityDimensions.poToken : '';
            if (window.OwnTvPot && (vd || pt)) window.OwnTvPot.onPlayerRequest(vd || '', pt || '');
          }
        } catch (e) {}
        return origSend.apply(this, arguments);
      };
    }
    setTimeout(function() {
      sendVd();
      try {
        var btn = document.querySelector('.ytp-large-play-button');
        if (btn) btn.click();
      } catch (e) {}
    }, 450);
  } catch (e) {}
})();
"""

private fun cleanDirectVideoPlaybackUrl(raw: Uri): String {
    val builder = raw.buildUpon().clearQuery()
    val stripKeys = setOf("range", "rn", "rbuf", "alr", "cpn", "cver")
    for (name in raw.queryParameterNames) {
        if (name.lowercase(Locale.ROOT) in stripKeys) continue
        for (v in raw.getQueryParameters(name)) {
            builder.appendQueryParameter(name, v)
        }
    }
    return builder.build().toString()
}

/**
 * Short-lived, zero-video-decode BotGuard PO Token harvester:
 * - Only mounted when NewPipeExtractor hits `UNPLAYABLE` / `403` (e.g. YouTube Kids trailers).
 * - Blocks thumbnails, fonts, and all `googlevideo.com` media downloads (returns 204 after reading `pot=`).
 * - Immediately unmounted and destroyed as soon as `visitorData` + `poToken` are captured (~1.5–3s),
 *   returning RAM to normal before ExoPlayer decodes the video in hardware.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun HiddenPoTokenHarvester(
    videoId: String,
    timeoutMs: Long = 7_500L,
    onResult: (HarvestedPoToken?) -> Unit,
) {
    val startWall = remember(videoId) { SystemClock.elapsedRealtime() }
    val finished = remember(videoId) { AtomicBoolean(false) }
    val webViewHolder = remember(videoId) { arrayOfNulls<WebView>(1) }

    val state = remember(videoId) {
        object {
            @Volatile var visitorData: String? = null
            @Volatile var playerPoToken: String? = null
            @Volatile var streamingPoToken: String? = null
            @Volatile var directVideoUrl: String? = null
            @Volatile var directAudioUrl: String? = null
            @Volatile var effectiveUa: String = ""
        }
    }

    fun emitIfReady(force: Boolean) {
        if (finished.get()) return
        val vd = state.visitorData?.takeIf { it.length >= 10 }
        val pPot = state.playerPoToken?.takeIf { it.length >= 16 }
        val sPot = state.streamingPoToken?.takeIf { it.length >= 16 }
        val anyPot = pPot ?: sPot
        val ready = vd != null && anyPot != null && (sPot != null || force)
        if (!ready && !force) return
        if (!finished.compareAndSet(false, true)) return

        val elapsed = SystemClock.elapsedRealtime() - startWall
        val token = if (vd != null && anyPot != null) {
            HarvestedPoToken(
                visitorData = vd,
                playerRequestPoToken = pPot ?: anyPot,
                streamingDataPoToken = sPot ?: anyPot,
                userAgent = state.effectiveUa,
                harvestedAtMs = SystemClock.elapsedRealtime(),
                directVideoUrl = state.directVideoUrl,
                directAudioUrl = state.directAudioUrl,
            )
        } else null

        tv.own.owntv.features.diagnostics.UserActionTracker.record(
            "TRL",
            "POT_HARVEST id=$videoId ok=${token != null} vd=${vd != null} pPot=${pPot != null} sPot=${sPot != null} direct=${state.directVideoUrl != null && state.directAudioUrl != null} ms=$elapsed",
        )
        android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(token) }
    }

    LaunchedEffect(videoId) {
        delay(timeoutMs)
        emitIfReady(force = true)
    }

    DisposableEffect(videoId) {
        onDispose {
            finished.set(true)
            webViewHolder[0]?.let { wv ->
                runCatching { wv.stopLoading() }
                runCatching { wv.removeJavascriptInterface("OwnTvPot") }
                runCatching { wv.loadUrl("about:blank") }
                runCatching { wv.clearHistory() }
                runCatching { wv.removeAllViews() }
                runCatching { wv.destroy() }
            }
            webViewHolder[0] = null
        }
    }

    AndroidView(
        modifier = Modifier
            .size(320.dp, 180.dp)
            .alpha(0f),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(640, 360)
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    val cleanUa = userAgentString.replace("; wv)", ")")
                    userAgentString = cleanUa
                    state.effectiveUa = cleanUa
                }
                addJavascriptInterface(
                    PoTokenJsBridge(
                        onPlayerPoToken = { vd, pt ->
                            if (vd != null) state.visitorData = vd
                            if (pt != null) state.playerPoToken = pt
                            emitIfReady(force = false)
                        },
                        onVisitorDataFound = { vd ->
                            state.visitorData = vd
                            emitIfReady(force = false)
                        },
                    ),
                    "OwnTvPot",
                )
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                        view?.evaluateJavascript(POT_JS_SPY, null)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(POT_JS_SPY, null)
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val host = request?.url?.host.orEmpty().lowercase(Locale.ROOT)
                        return !(host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com") || host.endsWith("google.com"))
                    }

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
                        val path = uri.path.orEmpty().lowercase(Locale.ROOT)

                        // Block images, fonts, thumbnails so the hidden harvester stays fast & tiny in RAM
                        if (host.endsWith("ytimg.com") || host.endsWith("ggpht.com") ||
                            path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                            path.endsWith(".png") || path.endsWith(".webp") ||
                            path.endsWith(".gif") || path.endsWith(".woff2") ||
                            path.endsWith(".woff") || path.endsWith(".ico")
                        ) {
                            return EMPTY_204_RESPONSE()
                        }

                        // Capture streaming PO Token (&pot=...) and immediately abort media download (0 bytes decoded!)
                        if (host.contains("googlevideo.com") && path.contains("videoplayback")) {
                            val pot = uri.getQueryParameter("pot")?.trim()?.takeIf { it.length >= 16 }
                            if (pot != null) {
                                state.streamingPoToken = pot
                            }
                            val isUmp = uri.getQueryParameter("ump") == "1"
                            if (!isUmp) {
                                val mime = uri.getQueryParameter("mime").orEmpty().lowercase(Locale.ROOT)
                                if (mime.startsWith("video/mp4") && state.directVideoUrl == null) {
                                    state.directVideoUrl = cleanDirectVideoPlaybackUrl(uri)
                                } else if (mime.startsWith("audio/mp4") && state.directAudioUrl == null) {
                                    state.directAudioUrl = cleanDirectVideoPlaybackUrl(uri)
                                }
                            }
                            emitIfReady(force = false)
                            return EMPTY_204_RESPONSE()
                        }

                        return super.shouldInterceptRequest(view, request)
                    }
                }
                webViewHolder[0] = this
                loadUrl(
                    "https://www.youtube.com/embed/$videoId?autoplay=1&mute=1&playsinline=1&controls=0&rel=0",
                    mapOf("Referer" to "https://www.youtube.com/"),
                )
            }
        },
    )
}
