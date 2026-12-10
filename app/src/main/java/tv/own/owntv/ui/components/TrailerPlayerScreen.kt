package tv.own.owntv.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import org.json.JSONArray
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.util.Locale

private data class TrailerCaptionTrack(val code: String, val label: String)

/**
 * Fullscreen trailer player for Android TV:
 * - Matching youtube.com origin + modern Chrome TV UA + keepScreenOn + stall-recovery watchdog (fixes ~43s freeze).
 * - Prioritizes Spanish audio/subtitles (`hl=es-419`, `cc_lang_pref=es-419`) and exposes YouTube captions via ▲ Up.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val accent = stageAccent.accent
    val focusRequester = remember { FocusRequester() }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    var currentSec by remember { mutableFloatStateOf(0f) }
    var durationSec by remember { mutableFloatStateOf(0f) }
    var hudVisible by remember { mutableStateOf(true) }
    var hudTick by remember { mutableIntStateOf(0) }
    var osdBadge by remember { mutableStateOf<Pair<OwnTVIcon, String>?>(null) }
    var osdTick by remember { mutableIntStateOf(0) }
    var captionTracks by remember { mutableStateOf<List<TrailerCaptionTrack>>(emptyList()) }
    var activeCaptionIdx by remember { mutableIntStateOf(-1) } // -1 = Off
    var stallRecoveries by remember { mutableIntStateOf(0) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var exited by remember { mutableStateOf(false) }
    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            onExit()
        }
    }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(hudVisible, hudTick, isPlaying) {
        if (hudVisible && isPlaying) {
            delay(3_500L)
            hudVisible = false
        }
    }

    LaunchedEffect(osdTick) {
        if (osdTick > 0) {
            delay(1_400L)
            osdBadge = null
        }
    }

    // Stall watchdog: if YouTube WebView freezes mid-trailer (e.g. ~43s chunk throttle), nudge playback cleanly.
    LaunchedEffect(isPlaying, currentSec, isLoading) {
        if (!isPlaying || stallRecoveries >= 3) return@LaunchedEffect
        val frozenAt = currentSec
        delay(4_500L)
        if (isPlaying && kotlin.math.abs(currentSec - frozenAt) < 0.25f && (durationSec <= 0f || currentSec < durationSec - 2f)) {
            stallRecoveries++
            webViewRef?.evaluateJavascript("ytRecover();", null)
        }
    }

    fun cycleCaptions() {
        val list = captionTracks
        if (list.isEmpty()) {
            webViewRef?.evaluateJavascript("ytRefreshCaptions();", null)
            osdBadge = OwnTVIcon.SUBTITLE to "Sin subtítulos disponibles"
            osdTick++
            hudVisible = true
            hudTick++
            return
        }
        val nextIdx = if (activeCaptionIdx + 1 >= list.size) -1 else activeCaptionIdx + 1
        activeCaptionIdx = nextIdx
        if (nextIdx < 0) {
            webViewRef?.evaluateJavascript("ytSetCaption('');", null)
            osdBadge = OwnTVIcon.SUBTITLE to "Subtítulos: Desactivados"
        } else {
            val track = list[nextIdx]
            val escaped = track.code.replace("'", "")
            webViewRef?.evaluateJavascript("ytSetCaption('$escaped');", null)
            osdBadge = OwnTVIcon.SUBTITLE to "Subtítulos: ${track.label}"
        }
        osdTick++
        hudVisible = true
        hudTick++
    }

    val bridge = remember(onExit) {
        object {
            @JavascriptInterface
            fun onReady() {
                mainHandler.post { isLoading = false }
            }

            @JavascriptInterface
            fun onState(state: Int) {
                mainHandler.post {
                    when (state) {
                        1 -> {
                            isLoading = false
                            isPlaying = true
                            stallRecoveries = 0
                            osdBadge = OwnTVIcon.PLAY to "Reproduciendo"
                            osdTick++
                        }
                        2 -> {
                            isPlaying = false
                            hudVisible = true
                            hudTick++
                        }
                        3 -> {
                            isLoading = true
                        }
                        0 -> exitOnce()
                    }
                }
            }

            @JavascriptInterface
            fun onProgress(cur: Float, dur: Float) {
                mainHandler.post {
                    currentSec = cur.coerceAtLeast(0f)
                    if (dur > 0f) {
                        durationSec = dur
                        if (cur >= dur - 1.2f && dur > 8f) exitOnce()
                    }
                }
            }

            @JavascriptInterface
            fun onCaptions(json: String) {
                val parsed = runCatching {
                    val arr = JSONArray(json)
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val code = obj.optString("code").trim()
                            val label = obj.optString("name").trim().ifBlank { code.uppercase(Locale.ROOT) }
                            if (code.isNotBlank()) add(TrailerCaptionTrack(code, label))
                        }
                    }.distinctBy { it.code }
                }.getOrDefault(emptyList())
                mainHandler.post {
                    captionTracks = parsed
                }
            }
        }
    }

    val safeId = remember(videoKey) { videoKey.replace(Regex("""[^A-Za-z0-9_-]"""), "") }
    val html = remember(safeId) { buildCleanTrailerHtml(safeId) }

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
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (e.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_CAPTIONS) {
                        cycleCaptions()
                        return@onPreviewKeyEvent true
                    }
                    when (e.key) {
                        Key.Back, Key.Escape -> {
                            exitOnce()
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> {
                            val nextPlay = !isPlaying
                            isPlaying = nextPlay
                            webViewRef?.evaluateJavascript(if (nextPlay) "ytPlay();" else "ytPause();", null)
                            osdBadge = (if (nextPlay) OwnTVIcon.PLAY else OwnTVIcon.PAUSE) to (if (nextPlay) "Reproduciendo" else "En pausa")
                            osdTick++
                            hudVisible = true
                            hudTick++
                            true
                        }
                        Key.DirectionLeft, Key.MediaRewind -> {
                            webViewRef?.evaluateJavascript("ytSeekBy(-10);", null)
                            osdBadge = OwnTVIcon.REWIND to "-10s"
                            osdTick++
                            hudVisible = true
                            hudTick++
                            true
                        }
                        Key.DirectionRight, Key.MediaFastForward -> {
                            webViewRef?.evaluateJavascript("ytSeekBy(10);", null)
                            osdBadge = OwnTVIcon.FORWARD to "+10s"
                            osdTick++
                            hudVisible = true
                            hudTick++
                            true
                        }
                        Key.DirectionUp, Key.Menu -> {
                            cycleCaptions()
                            true
                        }
                        Key.DirectionDown -> {
                            hudVisible = !hudVisible
                            hudTick++
                            true
                        }
                        else -> false
                    }
                },
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        keepScreenOn = true
                        runCatching {
                            val cm = android.webkit.CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                        }
                        isFocusable = false
                        isFocusableInTouchMode = false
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
                        addJavascriptInterface(bridge, "OwnTvTrailer")
                        webChromeClient = object : WebChromeClient() {
                            private val emptyPoster = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                            override fun getDefaultVideoPoster(): Bitmap = emptyPoster
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val host = request?.url?.host?.lowercase(Locale.ROOT).orEmpty()
                                return !(host.contains("youtube.com") || host.contains("youtube-nocookie.com") || host.contains("googlevideo.com") || host.contains("ytimg.com"))
                            }
                        }
                        loadDataWithBaseURL("https://tv.own.owntv", html, "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                },
            )

            if (isLoading) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    OwnTVSpinner(sizeDp = 48)
                }
            }

            if (!isPlaying && !isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFA06080E)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.mpx),
                    ) {
                        Text(
                            text = title.orEmpty(),
                            style = stageText(34, 800),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 96.mpx),
                        )
                        Text(
                            text = "En pausa  ·  Presioná OK para reanudar",
                            style = stageText(19, 600),
                            color = accent,
                        )
                    }
                }
            }

            if (hudVisible || osdBadge != null || !isPlaying) {
                val progress = if (durationSec > 0f) (currentSec / durationSec).coerceIn(0f, 1f) else 0f
                val barIcon = osdBadge?.first ?: if (isPlaying) OwnTVIcon.PLAY else OwnTVIcon.PAUSE
                val barState = osdBadge?.second ?: if (isPlaying) "Play" else "Pausa"
                val subPillLabel = if (activeCaptionIdx in captionTracks.indices) {
                    "Sub: ${captionTracks[activeCaptionIdx].label}"
                } else if (captionTracks.isNotEmpty()) {
                    "▲ Subtítulos"
                } else null
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.35f to Color(0xBB090C14),
                                1f to Color(0xF007090F),
                            ),
                        )
                        .padding(start = 48.mpx, end = 48.mpx, top = 56.mpx, bottom = 30.mpx),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.mpx)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.mpx),
                        ) {
                            Text(
                                text = "TRÁILER",
                                style = stageText(13, 800),
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.mpx))
                                    .background(accent.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.mpx, vertical = 3.mpx),
                            )
                            Text(
                                text = title.orEmpty(),
                                style = stageText(22, 800),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (subPillLabel != null) {
                                Text(
                                    text = subPillLabel,
                                    style = stageText(14, 700),
                                    color = if (activeCaptionIdx >= 0) accent else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.mpx))
                                        .background(if (activeCaptionIdx >= 0) accent.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f))
                                        .padding(horizontal = 12.mpx, vertical = 4.mpx),
                                )
                            }
                            Text(
                                text = "OK ${if (isPlaying) "pausar" else "reanudar"}  ·  ◀ ▶ ±10s  ·  ▲ Subs  ·  Back salir",
                                style = stageText(15, 600),
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.mpx),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.mpx),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.mpx))
                                    .background(accent.copy(alpha = 0.24f))
                                    .border(1.mpx, accent.copy(alpha = 0.55f), RoundedCornerShape(999.mpx))
                                    .padding(horizontal = 12.mpx, vertical = 5.mpx),
                            ) {
                                OwnTVIcon(barIcon, accent, Modifier.size(17.mpx))
                                Text(
                                    text = barState,
                                    style = stageText(15, 800),
                                    color = Color.White,
                                )
                            }
                            Text(
                                text = formatTrailerSec(currentSec),
                                style = stageText(17, 700),
                                color = Color.White.copy(alpha = 0.88f),
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(7.mpx)
                                    .clip(RoundedCornerShape(999.mpx))
                                    .background(Color.White.copy(alpha = 0.22f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.mpx))
                                        .background(accent),
                                )
                            }
                            if (durationSec > 0f) {
                                Text(
                                    text = formatTrailerSec(durationSec),
                                    style = stageText(17, 700),
                                    color = Color.White.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTrailerSec(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return String.format(Locale.ROOT, "%d:%02d", m, s)
}

private fun buildCleanTrailerHtml(videoId: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="referrer" content="strict-origin-when-cross-origin">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<style>
  html, body {
    margin: 0; padding: 0; width: 100%; height: 100%;
    background: #000; overflow: hidden;
  }
  #wrap {
    position: fixed; inset: -74px -6px;
    width: calc(100% + 12px); height: calc(100% + 148px);
    pointer-events: none;
  }
  #player, iframe {
    width: 100%; height: 100%; border: 0; background: #000;
  }
</style>
</head>
<body>
<div id="wrap"><div id="player"></div></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
  var player = null;
  function ytRefreshCaptions() {
    try {
      if (!player) return;
      if (player.loadModule) player.loadModule('captions');
      var tracks = (player.getOption && player.getOption('captions', 'tracklist')) || [];
      var out = [];
      for (var i = 0; i < tracks.length; i++) {
        var t = tracks[i];
        var code = t.languageCode || '';
        var name = t.displayName || t.languageName || code;
        if (code) out.push({ code: code, name: name });
      }
      if (window.OwnTvTrailer && window.OwnTvTrailer.onCaptions) {
        window.OwnTvTrailer.onCaptions(JSON.stringify(out));
      }
    } catch(_) {}
  }
  function ytSetCaption(langCode) {
    try {
      if (!player) return;
      if (!langCode) {
        if (player.unloadModule) player.unloadModule('captions');
        if (player.setOption) player.setOption('captions', 'track', {});
      } else {
        if (player.loadModule) player.loadModule('captions');
        if (player.setOption) player.setOption('captions', 'track', { languageCode: langCode });
      }
    } catch(_) {}
  }
  function onYouTubeIframeAPIReady() {
    try {
      var wrap = document.getElementById('wrap');
      if (wrap && window.MutationObserver) {
        new MutationObserver(function(muts) {
          muts.forEach(function(m) {
            m.addedNodes.forEach(function(n) {
              if (n.tagName === 'IFRAME') n.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
            });
          });
        }).observe(wrap, { childList: true, subtree: true });
      }
    } catch(_) {}
    player = new YT.Player('player', {
      host: 'https://www.youtube.com',
      videoId: '$videoId',
      playerVars: {
        autoplay: 1,
        controls: 0,
        disablekb: 1,
        enablejsapi: 1,
        fs: 0,
        hl: 'es-419',
        cc_lang_pref: 'es-419',
        cc_load_policy: 0,
        iv_load_policy: 3,
        modestbranding: 1,
        origin: 'https://tv.own.owntv',
        widget_referrer: 'https://tv.own.owntv',
        playsinline: 1,
        rel: 0,
        showinfo: 0
      },
      events: {
        onReady: function(e) {
          try {
            var ifr = e.target.getIframe && e.target.getIframe();
            if (ifr) ifr.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
            e.target.unMute();
            e.target.setVolume(100);
            e.target.playVideo();
          } catch(_) {}
          if (window.OwnTvTrailer) window.OwnTvTrailer.onReady();
          setTimeout(ytRefreshCaptions, 1200);
          setInterval(function() {
            try {
              if (!player || !player.getCurrentTime) return;
              var cur = player.getCurrentTime() || 0;
              var dur = player.getDuration() || 0;
              if (window.OwnTvTrailer) window.OwnTvTrailer.onProgress(cur, dur);
            } catch(_) {}
          }, 500);
        },
        onStateChange: function(e) {
          if (e.data === 1) setTimeout(ytRefreshCaptions, 600);
          if (window.OwnTvTrailer) window.OwnTvTrailer.onState(e.data);
        },
        onError: function(e) {
          if (window.OwnTvTrailer) window.OwnTvTrailer.onReady();
        }
      }
    });
  }
  function ytPlay() { try { if (player) { player.unMute(); player.playVideo(); } } catch(_) {} }
  function ytPause() { try { if (player) player.pauseVideo(); } catch(_) {} }
  function ytSeekBy(delta) {
    try {
      if (!player || !player.getCurrentTime) return;
      var cur = player.getCurrentTime() || 0;
      var dur = player.getDuration() || 0;
      var next = Math.max(0, Math.min(dur > 2 ? dur - 2 : cur + delta, cur + delta));
      player.seekTo(next, true);
    } catch(_) {}
  }
  function ytRecover() {
    try {
      if (!player || !player.getCurrentTime) return;
      var cur = player.getCurrentTime() || 0;
      player.seekTo(cur + 0.6, true);
      player.playVideo();
    } catch(_) {}
  }
</script>
</body>
</html>
""".trimIndent()
