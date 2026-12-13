package tv.own.owntv.ui.components

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Text
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay
import tv.own.owntv.core.metadata.TrailerKeys
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageAccent
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.ownTvTween
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.util.Locale

/**
 * 100% embedded Android TV trailer player powered by YouTube's official IFrame WebView
 * (`android-youtube-player`) with YouTube's own web controls hidden (`controls=0`) and
 * OwnTV's native D-pad HUD Dock overlaid on top:
 * - Focusable seek bar with accumulated -10s / +10s scrubbing, Play/Pause, Restart, and Exit.
 * - Automatically falls back through comma-separated backup keys from [TrailerKeys.split].
 * - Never leaves OwnTV and carries zero native extractor binaries.
 */
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val accent = stageAccent.accent
    val onAccent = stageAccent.onAccent
    val lifecycleOwner = LocalLifecycleOwner.current
    val playPauseFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }
    val hiddenCatchFocus = remember { FocusRequester() }

    val candidateIds = remember(videoKey) {
        TrailerKeys.split(videoKey)
            .map { it.replace(Regex("""[^A-Za-z0-9_-]"""), "") }
            .filter { it.isNotBlank() }
            .distinct()
    }
    var candidateIdx by remember(videoKey) { mutableIntStateOf(0) }
    var retryTick by remember(videoKey) { mutableIntStateOf(0) }
    val activeId = candidateIds.getOrNull(candidateIdx).orEmpty()

    var ytPlayerRef by remember { mutableStateOf<YouTubePlayer?>(null) }
    var ytViewRef by remember { mutableStateOf<YouTubePlayerView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var errorMessage by remember(videoKey, retryTick) { mutableStateOf<String?>(null) }
    var hudVisible by remember { mutableStateOf(true) }
    var hudTick by remember { mutableIntStateOf(0) }
    var osdBadge by remember { mutableStateOf<Pair<OwnTVIcon, String>?>(null) }
    var osdTick by remember { mutableIntStateOf(0) }
    var exited by remember { mutableStateOf(false) }

    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            runCatching { ytPlayerRef?.pause() }
            onExit()
        }
    }

    LaunchedEffect(activeId) {
        if (activeId.isBlank()) exitOnce()
    }

    // Load a new candidate key if we switched to a fallback trailer key after an embed error
    LaunchedEffect(activeId, ytPlayerRef) {
        val player = ytPlayerRef ?: return@LaunchedEffect
        if (activeId.isNotBlank() && errorMessage == null) {
            isBuffering = true
            positionMs = 0L
            durationMs = 0L
            player.loadVideo(activeId, 0f)
        }
    }

    // Release the WebView cleanly when the dialog leaves composition
    DisposableEffect(Unit) {
        onDispose {
            ytViewRef?.let { v ->
                runCatching { lifecycleOwner.lifecycle.removeObserver(v) }
                runCatching { v.release() }
            }
            ytViewRef = null
            ytPlayerRef = null
        }
    }

    // Auto-hide HUD after 4.5s while playing
    LaunchedEffect(hudVisible, hudTick, isPlaying, isBuffering, errorMessage) {
        if (hudVisible && isPlaying && !isBuffering && errorMessage == null) {
            delay(4_500L)
            hudVisible = false
        }
    }

    // Keep D-pad focus locked inside our HUD or hidden catcher (never inside the WebView!)
    LaunchedEffect(hudVisible, errorMessage, retryTick) {
        if (errorMessage != null) return@LaunchedEffect
        delay(80L)
        if (hudVisible) {
            runCatching { playPauseFocus.requestFocus() }
        } else {
            runCatching { hiddenCatchFocus.requestFocus() }
        }
    }

    LaunchedEffect(osdTick) {
        if (osdTick > 0) {
            delay(1_500L)
            osdBadge = null
        }
    }

    fun togglePlay() {
        val p = ytPlayerRef ?: return
        val nextPlay = !isPlaying
        if (nextPlay) p.play() else p.pause()
        isPlaying = nextPlay
        osdBadge = (if (nextPlay) OwnTVIcon.PLAY else OwnTVIcon.PAUSE) to (if (nextPlay) "Reproduciendo" else "En pausa")
        osdTick++
        hudVisible = true
        hudTick++
    }

    fun seekToMs(targetMs: Long) {
        val p = ytPlayerRef ?: return
        val maxPos = if (durationMs > 1_000L) durationMs - 1_000L else Long.MAX_VALUE
        val clamped = targetMs.coerceIn(0L, maxPos)
        p.seekTo(clamped / 1_000f)
        positionMs = clamped
        hudVisible = true
        hudTick++
    }

    fun seekBySec(deltaSec: Int) {
        if (ytPlayerRef == null) return
        seekToMs(positionMs + deltaSec * 1_000L)
        osdBadge = (if (deltaSec < 0) OwnTVIcon.SEEK_BACK else OwnTVIcon.SEEK_FORWARD) to
            (if (deltaSec < 0) "${deltaSec}s" else "+${deltaSec}s")
        osdTick++
    }

    fun restart() {
        val p = ytPlayerRef ?: return
        seekToMs(0L)
        p.play()
        isPlaying = true
        osdBadge = OwnTVIcon.SKIP_PREVIOUS to "Inicio"
        osdTick++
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
            if (errorMessage != null) {
                exitOnce()
            } else if (hudVisible && isPlaying) {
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
                    if (e.type != KeyEventType.KeyDown || errorMessage != null) return@onPreviewKeyEvent false
                    when {
                        e.key == Key.MediaPlayPause || e.key == Key.Spacebar -> { togglePlay(); true }
                        e.key == Key.MediaRewind -> { seekBySec(-10); true }
                        e.key == Key.MediaFastForward -> { seekBySec(10); true }
                        !hudVisible && e.key == Key.DirectionLeft -> { seekBySec(-10); true }
                        !hudVisible && e.key == Key.DirectionRight -> { seekBySec(10); true }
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
            if (activeId.isNotBlank() && errorMessage == null) {
                androidx.compose.runtime.key(retryTick) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val playerView = YouTubePlayerView(ctx).apply {
                                enableAutomaticInitialization = false
                                keepScreenOn = true
                                isFocusable = false
                                isFocusableInTouchMode = false
                                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }
                            lifecycleOwner.lifecycle.addObserver(playerView)
                            val options = IFramePlayerOptions.Builder(ctx)
                                .controls(0)
                                .rel(0)
                                .ivLoadPolicy(3)
                                .ccLoadPolicy(0)
                                .fullscreen(0)
                                .build()
                            val listener = object : AbstractYouTubePlayerListener() {
                                override fun onReady(youTubePlayer: YouTubePlayer) {
                                    ytPlayerRef = youTubePlayer
                                    tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "IFRAME_READY id=$activeId")
                                    if (activeId.isNotBlank()) {
                                        youTubePlayer.loadVideo(activeId, 0f)
                                    }
                                }

                                override fun onStateChange(
                                    youTubePlayer: YouTubePlayer,
                                    state: PlayerConstants.PlayerState,
                                ) {
                                    when (state) {
                                        PlayerConstants.PlayerState.PLAYING -> {
                                            isPlaying = true
                                            isBuffering = false
                                        }
                                        PlayerConstants.PlayerState.PAUSED -> {
                                            isPlaying = false
                                            isBuffering = false
                                        }
                                        PlayerConstants.PlayerState.BUFFERING -> {
                                            isBuffering = true
                                        }
                                        PlayerConstants.PlayerState.ENDED -> {
                                            exitOnce()
                                        }
                                        else -> Unit
                                    }
                                }

                                override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                                    positionMs = (second * 1_000f).toLong().coerceAtLeast(0L)
                                }

                                override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                    val ms = (duration * 1_000f).toLong()
                                    if (ms > 0L) durationMs = ms
                                }

                                override fun onError(
                                    youTubePlayer: YouTubePlayer,
                                    error: PlayerConstants.PlayerError,
                                ) {
                                    tv.own.owntv.features.diagnostics.UserActionTracker.record(
                                        "TRL",
                                        "IFRAME_ERR id=$activeId code=${error.name}",
                                    )
                                    if (candidateIdx + 1 < candidateIds.size) {
                                        candidateIdx++
                                    } else {
                                        isBuffering = false
                                        errorMessage = "No se pudo reproducir el tráiler (${error.name})."
                                    }
                                }
                            }
                            playerView.initialize(listener, options)
                            ytViewRef = playerView
                            playerView
                        },
                    )
                }
            }

            // Hidden focus target while HUD is auto-hidden so D-pad events never fall into the WebView
            if (!hudVisible && errorMessage == null) {
                Box(
                    Modifier
                        .size(2.dp)
                        .focusRequester(hiddenCatchFocus)
                        .focusable(),
                )
            }

            // Loading indicator while WebView IFrame buffers
            if (isBuffering && errorMessage == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.mpx),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.mpx))
                            .background(Color(0xCC0D1119))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.mpx))
                            .padding(horizontal = 28.mpx, vertical = 20.mpx),
                    ) {
                        OwnTVSpinner(size = 40.mpx)
                        Text(
                            text = "Cargando tráiler…",
                            style = stageText(18, 600),
                            color = Color.White,
                        )
                    }
                }
            }

            // Transient OSD badge (Play / Pause / -10s / +10s)
            osdBadge?.let { (icon, text) ->
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(16.mpx))
                        .background(Color(0xCC0D1119))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.mpx))
                        .padding(horizontal = 22.mpx, vertical = 14.mpx),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.mpx),
                    ) {
                        OwnTVIcon(icon, tint = accent, modifier = Modifier.size(24.mpx))
                        Text(text, style = stageText(19, 700), color = Color.White)
                    }
                }
            }

            // Error overlay with Retry & Exit
            errorMessage?.let { err ->
                val retryFocus = remember { FocusRequester() }
                LaunchedEffect(err) {
                    delay(80L)
                    runCatching { retryFocus.requestFocus() }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE6080B10)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.mpx),
                        modifier = Modifier
                            .widthIn(max = 720.mpx)
                            .clip(RoundedCornerShape(22.mpx))
                            .background(Color(0xF2121722))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.mpx))
                            .padding(32.mpx),
                    ) {
                        OwnTVIcon(OwnTVIcon.PLAY_CIRCLE, tint = accent, modifier = Modifier.size(48.mpx))
                        Text(
                            text = title?.takeIf { it.isNotBlank() } ?: "Tráiler",
                            style = stageText(26, 800),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = err,
                            style = stageText(18, 500),
                            color = Color.White.copy(alpha = 0.78f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(14.mpx)) {
                            StageButton(
                                text = "Reintentar",
                                icon = OwnTVIcon.REFRESH,
                                tinted = true,
                                onClick = {
                                    candidateIdx = 0
                                    errorMessage = null
                                    isBuffering = true
                                    retryTick++
                                },
                                modifier = Modifier.focusRequester(retryFocus),
                            )
                            StageButton(
                                text = "Salir",
                                icon = OwnTVIcon.CLOSE,
                                onClick = exitOnce,
                            )
                        }
                    }
                }
            }

            // OwnTV HUD Overlay (Top title bar + Bottom Dock with SeekBar & Transport buttons)
            AnimatedVisibility(
                visible = hudVisible && errorMessage == null,
                enter = fadeIn(ownTvTween(150)),
                exit = fadeOut(ownTvTween(180)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    // Top header bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.82f),
                                    0.7f to Color.Black.copy(alpha = 0.36f),
                                    1f to Color.Transparent,
                                ),
                            )
                            .padding(horizontal = 36.mpx, vertical = 22.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.mpx),
                    ) {
                        Text(
                            text = "TRÁILER",
                            style = stageText(13, 800),
                            color = onAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.mpx))
                                .background(accent)
                                .padding(horizontal = 10.mpx, vertical = 4.mpx),
                        )
                        Text(
                            text = title?.takeIf { it.isNotBlank() } ?: "Tráiler oficial",
                            style = stageText(26, 800),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Bottom Dock (SeekBar + Transport Controls)
                    val focusAccent = remember(accent, onAccent) {
                        StageAccent(
                            accent = accent,
                            onAccent = onAccent,
                            focus = accent,
                            ring = accent,
                            glow = accent.copy(alpha = 0.45f),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.35f to Color.Black.copy(alpha = 0.65f),
                                    1f to Color.Black.copy(alpha = 0.92f),
                                ),
                            )
                            .padding(horizontal = 36.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TrailerSeekBar(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            accent = accent,
                            seekFocus = seekBarFocus,
                            downFocus = playPauseFocus,
                            onCommitSeek = { target -> seekToMs(target) },
                            onKeepAwake = { hudTick++ },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusGroup(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TrailerCircleButton(
                                icon = OwnTVIcon.SKIP_PREVIOUS,
                                size = 48,
                                focusAccent = focusAccent,
                                modifier = Modifier.focusProperties { up = seekBarFocus },
                                onClick = { restart() },
                            )
                            TrailerCircleButton(
                                icon = OwnTVIcon.SEEK_BACK,
                                size = 48,
                                focusAccent = focusAccent,
                                modifier = Modifier.focusProperties { up = seekBarFocus },
                                onClick = { seekBySec(-10) },
                            )
                            TrailerCircleButton(
                                icon = if (isPlaying) OwnTVIcon.PAUSE else OwnTVIcon.PLAY,
                                size = 58,
                                primary = true,
                                focusAccent = focusAccent,
                                modifier = Modifier
                                    .focusRequester(playPauseFocus)
                                    .focusProperties { up = seekBarFocus },
                                onClick = { togglePlay() },
                            )
                            TrailerCircleButton(
                                icon = OwnTVIcon.SEEK_FORWARD,
                                size = 48,
                                focusAccent = focusAccent,
                                modifier = Modifier.focusProperties { up = seekBarFocus },
                                onClick = { seekBySec(10) },
                            )
                            Spacer(Modifier.weight(1f))
                            TrailerToolPill(
                                icon = OwnTVIcon.CLOSE,
                                label = "Salir",
                                active = false,
                                accent = accent,
                                focusAccent = focusAccent,
                                onClick = exitOnce,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrailerSeekBar(
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    seekFocus: FocusRequester,
    downFocus: FocusRequester,
    onCommitSeek: (Long) -> Unit,
    onKeepAwake: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var scrubTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(scrubTick) {
        val pending = scrubMs
        if (scrubTick > 0 && pending != null) {
            delay(480L)
            onCommitSeek(pending)
            scrubMs = null
        }
    }

    val shownMs = scrubMs ?: positionMs
    val fraction = if (durationMs > 0L) (shownMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = formatTrailerMs(shownMs),
            style = stageText(16, 700),
            color = if (focused) accent else Color.White.copy(alpha = 0.88f),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
                .focusRequester(seekFocus)
                .focusProperties { down = downFocus }
                .focusable(interactionSource = interaction)
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft -> {
                            val base = scrubMs ?: positionMs
                            scrubMs = (base - 10_000L).coerceAtLeast(0L)
                            scrubTick++
                            onKeepAwake()
                            true
                        }
                        Key.DirectionRight -> {
                            val base = scrubMs ?: positionMs
                            val maxPos = if (durationMs > 1_000L) durationMs - 1_000L else base + 10_000L
                            scrubMs = (base + 10_000L).coerceAtMost(maxPos)
                            scrubTick++
                            onKeepAwake()
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            scrubMs?.let {
                                onCommitSeek(it)
                                scrubMs = null
                            }
                            true
                        }
                        else -> false
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (focused) 10.dp else 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = if (focused) 0.28f else 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (focused) Color.White else accent),
                )
            }
        }
        if (durationMs > 0L) {
            Text(
                text = formatTrailerMs(durationMs),
                style = stageText(16, 700),
                color = Color.White.copy(alpha = 0.78f),
            )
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
    val shape = RoundedCornerShape(12.dp)
    StageSurface(
        onClick = onClick,
        radius = 12.dp,
        modifier = Modifier.height(44.dp).widthIn(min = 44.dp),
        focusStyle = StageFocus.FX,
        idle = Modifier
            .background(
                if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
                shape,
            )
            .border(
                width = 1.dp,
                color = if (active) accent.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.16f),
                shape = shape,
            ),
        accent = focusAccent,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Row(
            modifier = Modifier.padding(horizontal = if (focused) 14.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OwnTVIcon(icon, tint = if (active && !focused) accent else Color.White, modifier = Modifier.size(20.dp))
            AnimatedVisibility(
                visible = focused,
                enter = expandHorizontally(ownTvTween(140)) + fadeIn(ownTvTween(140)),
                exit = shrinkHorizontally(ownTvTween(140)) + fadeOut(ownTvTween(140)),
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = stageText(15.5f, 700),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun formatTrailerMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.ROOT, "%d:%02d", m, s)
}
