package tv.own.owntv.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import org.json.JSONArray
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageAccent
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.util.Locale

private data class TrailerCaptionTrack(val code: String, val label: String)

/**
 * Unified-design fullscreen trailer player matching OwnTV's Movies/Series HUD:
 * - Floating rounded Dock card with focusable CircleButtons (⏮ Restart, ⏪ -10s, ▶/⏸ Play/Pause, ⏩ +10s)
 *   + Subtítulos toggle + "YouTube" external fallback button.
 * - Multi-stage stall recovery (loadVideoById fresh token -> full WebView reload at timestamp)
 *   to recover from YouTube WebView's ~43s chunk throttling.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val accent = stageAccent.accent
    val onAccent = stageAccent.onAccent
    val playPauseFocus = remember { FocusRequester() }
    val hiddenCatchFocus = remember { FocusRequester() }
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
    var activeCaptionIdx by remember { mutableIntStateOf(-1) }
    var stallRecoveries by remember { mutableIntStateOf(0) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var exited by remember { mutableStateOf(false) }
    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            onExit()
        }
    }

    val safeId = remember(videoKey) { videoKey.replace(Regex("""[^A-Za-z0-9_-]"""), "") }

    LaunchedEffect(hudVisible) {
        delay(60)
        if (hudVisible) {
            runCatching { playPauseFocus.requestFocus() }
        } else {
            runCatching { hiddenCatchFocus.requestFocus() }
        }
    }

    LaunchedEffect(hudVisible, hudTick, isPlaying) {
        if (hudVisible && isPlaying) {
            delay(4_500L)
            hudVisible = false
        }
    }

    LaunchedEffect(osdTick) {
        if (osdTick > 0) {
            delay(1_500L)
            osdBadge = null
        }
    }

    LaunchedEffect(isPlaying, currentSec.toInt(), isLoading) {
        if (!isPlaying || stallRecoveries >= 3) return@LaunchedEffect
        val frozenAt = currentSec
        delay(3_500L)
        if (isPlaying && kotlin.math.abs(currentSec - frozenAt) < 0.25f && (durationSec <= 0f || currentSec < durationSec - 2f)) {
            stallRecoveries++
            val resumeAt = (frozenAt.toInt() + 1).coerceAtLeast(0)
            if (stallRecoveries == 1) {
                webViewRef?.evaluateJavascript("ytReloadAt($resumeAt);", null)
            } else {
                val freshHtml = buildCleanTrailerHtml(safeId, startSec = resumeAt)
                webViewRef?.loadDataWithBaseURL("https://tv.own.owntv", freshHtml, "text/html", "UTF-8", null)
            }
        }
    }

    fun togglePlay() {
        val nextPlay = !isPlaying
        isPlaying = nextPlay
        webViewRef?.evaluateJavascript(if (nextPlay) "ytPlay();" else "ytPause();", null)
        osdBadge = (if (nextPlay) OwnTVIcon.PLAY else OwnTVIcon.PAUSE) to (if (nextPlay) "Reproduciendo" else "En pausa")
        osdTick++
        hudVisible = true
        hudTick++
    }

    fun seekBy(deltaSec: Int) {
        webViewRef?.evaluateJavascript("ytSeekBy($deltaSec);", null)
        osdBadge = (if (deltaSec < 0) OwnTVIcon.SEEK_BACK else OwnTVIcon.SEEK_FORWARD) to (if (deltaSec < 0) "${deltaSec}s" else "+${deltaSec}s")
        osdTick++
        hudVisible = true
        hudTick++
    }

    fun restart() {
        webViewRef?.evaluateJavascript("ytSeekTo(0);", null)
        osdBadge = OwnTVIcon.SKIP_PREVIOUS to "Inicio"
        osdTick++
        hudVisible = true
        hudTick++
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

    fun openExternalYouTube() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$safeId")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        exitOnce()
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
                mainHandler.post { captionTracks = parsed }
            }
        }
    }

    val html = remember(safeId) { buildCleanTrailerHtml(safeId, startSec = 0) }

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
        BackHandler {
            if (hudVisible && isPlaying) {
                hudVisible = false
            } else {
                exitOnce()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (e.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_CAPTIONS) {
                        cycleCaptions()
                        return@onPreviewKeyEvent true
                    }
                    when {
                        e.key == Key.MediaPlayPause || e.key == Key.Spacebar -> { togglePlay(); true }
                        e.key == Key.MediaRewind -> { seekBy(-10); true }
                        e.key == Key.MediaFastForward -> { seekBy(10); true }
                        !hudVisible && (e.key == Key.DirectionLeft) -> { seekBy(-10); true }
                        !hudVisible && (e.key == Key.DirectionRight) -> { seekBy(10); true }
                        !hudVisible && (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter) -> {
                            togglePlay()
                            true
                        }
                        !hudVisible && (e.key == Key.DirectionUp || e.key == Key.DirectionDown || e.key == Key.Menu) -> {
                            hudVisible = true
                            hudTick++
                            true
                        }
                        hudVisible -> {
                            hudTick++
                            false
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
                            val cm = CookieManager.getInstance()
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

            if (!hudVisible) {
                Box(Modifier.size(1.dp).focusRequester(hiddenCatchFocus).focusable())
            }

            if (isLoading) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    OwnTVSpinner(sizeDp = 48)
                }
            }

            if (!isPlaying && !isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xD806080E)),
                )
            }

            if (hudVisible || !isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xDE070A12),
                                0.65f to Color(0x70070A12),
                                1f to Color.Transparent,
                            ),
                        )
                        .padding(horizontal = 36.mpx, vertical = 26.mpx),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.mpx),
                    ) {
                        Text(
                            text = "TRÁILER",
                            style = stageText(14, 800),
                            color = accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.mpx))
                                .background(accent.copy(alpha = 0.22f))
                                .border(1.mpx, accent.copy(alpha = 0.50f), RoundedCornerShape(8.mpx))
                                .padding(horizontal = 12.mpx, vertical = 4.mpx),
                        )
                        Text(
                            text = title.orEmpty(),
                            style = stageText(28, 800),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        osdBadge?.let { (ic, msg) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.mpx),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.mpx))
                                    .background(accent.copy(alpha = 0.24f))
                                    .border(1.mpx, accent.copy(alpha = 0.55f), RoundedCornerShape(999.mpx))
                                    .padding(horizontal = 14.mpx, vertical = 6.mpx),
                            ) {
                                OwnTVIcon(ic, accent, Modifier.size(17.mpx))
                                Text(msg, style = stageText(15, 700), color = Color.White)
                            }
                        }
                    }
                }
            }

            if (hudVisible || !isPlaying) {
                val progress = if (durationSec > 0f) (currentSec / durationSec).coerceIn(0f, 1f) else 0f
                val remaining = (durationSec - currentSec).coerceAtLeast(0f)
                val hudFocusAccent = StageAccent(accent, onAccent, Color.White)
                val subLabel = if (activeCaptionIdx in captionTracks.indices) {
                    "Subs: ${captionTracks[activeCaptionIdx].label}"
                } else {
                    "Subtítulos"
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 22.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE80C101A))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = formatTrailerSec(currentSec),
                                style = stageText(16, 700),
                                color = Color.White.copy(alpha = 0.90f),
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.20f)),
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
                                    text = "-${formatTrailerSec(remaining)}",
                                    style = stageText(16, 700),
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().focusGroup(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TrailerCircleButton(
                                icon = OwnTVIcon.SKIP_PREVIOUS,
                                size = 44,
                                focusAccent = hudFocusAccent,
                                onClick = ::restart,
                            )
                            TrailerCircleButton(
                                icon = OwnTVIcon.SEEK_BACK,
                                size = 44,
                                focusAccent = hudFocusAccent,
                                onClick = { seekBy(-10) },
                            )
                            TrailerCircleButton(
                                icon = if (isPlaying) OwnTVIcon.PAUSE else OwnTVIcon.PLAY,
                                size = 50,
                                primary = true,
                                focusAccent = hudFocusAccent,
                                modifier = Modifier.focusRequester(playPauseFocus),
                                onClick = ::togglePlay,
                            )
                            TrailerCircleButton(
                                icon = OwnTVIcon.SEEK_FORWARD,
                                size = 44,
                                focusAccent = hudFocusAccent,
                                onClick = { seekBy(10) },
                            )

                            Spacer(Modifier.width(8.dp))

                            TrailerToolPill(
                                icon = OwnTVIcon.SUBTITLE,
                                label = subLabel,
                                active = activeCaptionIdx >= 0,
                                accent = accent,
                                focusAccent = hudFocusAccent,
                                onClick = ::cycleCaptions,
                            )

                            Spacer(Modifier.weight(1f))

                            TrailerToolPill(
                                icon = OwnTVIcon.EXTERNAL,
                                label = "YouTube",
                                active = false,
                                accent = accent,
                                focusAccent = hudFocusAccent,
                                onClick = ::openExternalYouTube,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrailerCircleButton(
    icon: OwnTVIcon,
    size: Int,
    focusAccent: StageAccent,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    StageSurface(
        onClick = onClick,
        radius = (size / 2f).dp,
        modifier = modifier.size(size.dp),
        focusStyle = StageFocus.FILLED,
        idle = Modifier.background(if (primary) Color.White.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.12f), CircleShape),
        accent = focusAccent,
        contentAlignment = Alignment.Center,
    ) { focused ->
        OwnTVIcon(
            icon,
            tint = when {
                focused -> focusAccent.onAccent
                primary -> Color(0xFF0A0B0F)
                else -> Color.White
            },
            filled = true,
            modifier = Modifier.size((size * 0.44f).dp),
        )
    }
}

@Composable
private fun TrailerToolPill(
    icon: OwnTVIcon,
    label: String,
    active: Boolean,
    accent: Color,
    focusAccent: StageAccent,
    onClick: () -> Unit,
) {
    StageSurface(
        onClick = onClick,
        radius = 14.dp,
        modifier = Modifier.height(44.dp),
        focusStyle = StageFocus.FX,
        idle = Modifier.background(if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp)),
        accent = focusAccent,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OwnTVIcon(icon, tint = if (active && !focused) accent else Color.White, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = stageText(16, 700),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatTrailerSec(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return String.format(Locale.ROOT, "%d:%02d", m, s)
}

private fun buildCleanTrailerHtml(videoId: String, startSec: Int = 0): String = """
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
        start: $startSec,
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
  function ytSeekTo(sec) { try { if (player) { player.seekTo(Math.max(0, sec), true); player.playVideo(); } } catch(_) {} }
  function ytSeekBy(delta) {
    try {
      if (!player || !player.getCurrentTime) return;
      var cur = player.getCurrentTime() || 0;
      var dur = player.getDuration() || 0;
      var next = Math.max(0, Math.min(dur > 2 ? dur - 2 : cur + delta, cur + delta));
      player.seekTo(next, true);
    } catch(_) {}
  }
  function ytReloadAt(sec) {
    try {
      if (player && player.loadVideoById) {
        player.loadVideoById({ videoId: '$videoId', startSeconds: Math.max(0, sec) });
      }
    } catch(_) {}
  }
</script>
</body>
</html>
""".trimIndent()
