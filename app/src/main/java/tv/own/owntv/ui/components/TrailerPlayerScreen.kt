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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.util.Locale

/**
 * Modern true-fullscreen trailer player for Android TV (rendered inside OwnTVPopup above the top nav bar):
 * - Overrides WebChromeClient.getDefaultVideoPoster() so Android's gray/black play circle never appears.
 * - Uses official YouTube IFrame API with matching origin so autoplay works reliably on Android TV WebView.
 * - Hides YouTube controls, pause overlays and end-screen suggestions, auto-closing before related videos appear.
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
            delay(1_000L)
            osdBadge = null
        }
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
                        1 -> { isLoading = false; isPlaying = true; osdBadge = OwnTVIcon.PLAY to "Reproduciendo"; osdTick++ }
                        2 -> { isPlaying = false; hudVisible = true; hudTick++ }
                        3 -> { isLoading = true }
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
                        Key.DirectionUp, Key.DirectionDown -> {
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
                            userAgentString = "Mozilla/5.0 (Linux; Android 14; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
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

            // Hide YouTube's native translucent center play triangle when paused
            if (!isPlaying && !isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x9E06080E)),
                )
            }

            if (hudVisible || osdBadge != null || !isPlaying) {
                val progress = if (durationSec > 0f) (currentSec / durationSec).coerceIn(0f, 1f) else 0f
                val barIcon = osdBadge?.first ?: if (isPlaying) OwnTVIcon.PLAY else OwnTVIcon.PAUSE
                val barState = osdBadge?.second ?: if (isPlaying) "Play" else "Pausa"
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 22.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE60A0C12))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "TRÁILER",
                                style = stageText(14, 800),
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                            Text(
                                text = title.orEmpty(),
                                style = stageText(26, 800),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "OK ${if (isPlaying) "pausar" else "reanudar"}  ·  ◀ ▶ ±10s  ·  Back salir",
                                style = stageText(16, 600),
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }

                        // Unified VOD-style timeline with compact transport badge right beside it
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accent.copy(alpha = 0.24f))
                                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                OwnTVIcon(barIcon, accent, Modifier.size(18.dp))
                                Text(
                                    text = barState,
                                    style = stageText(16, 800),
                                    color = Color.White,
                                )
                            }
                            Text(
                                text = formatTrailerSec(currentSec),
                                style = stageText(18, 700),
                                color = Color.White.copy(alpha = 0.88f),
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.22f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(accent),
                                )
                            }
                            if (durationSec > 0f) {
                                Text(
                                    text = formatTrailerSec(durationSec),
                                    style = stageText(18, 700),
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
  function onYouTubeIframeAPIReady() {
    player = new YT.Player('player', {
      host: 'https://www.youtube.com',
      videoId: '$videoId',
      playerVars: {
        autoplay: 1,
        controls: 0,
        disablekb: 1,
        enablejsapi: 1,
        fs: 0,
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
            e.target.unMute();
            e.target.setVolume(100);
            e.target.playVideo();
          } catch(_) {}
          if (window.OwnTvTrailer) window.OwnTvTrailer.onReady();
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
</script>
</body>
</html>
""".trimIndent()
