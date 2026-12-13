package tv.own.owntv.ui.components

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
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
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

/**
 * Clean, lag-free fullscreen YouTube IFrame WebView trailer player (`android-youtube-player`):
 * - Renders the full YouTube embed natively with ZERO Compose HUD redraws, ZERO top title bar,
 *   and ZERO OSD bubbles during playback (keeping Amlogic GPU/CPU completely free for smooth video).
 * - Direct remote keys: OK = play/pause, Left = -10s, Right = +10s, Back = immediate exit.
 * - Automatically steps through backup keys from [TrailerKeys.split] if an embed is blocked.
 */
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val accent = stageAccent.accent
    val lifecycleOwner = LocalLifecycleOwner.current
    val keyCatchFocus = remember { FocusRequester() }

    val candidateIds = remember(videoKey) {
        TrailerKeys.split(videoKey)
            .map { it.replace(Regex("""[^A-Za-z0-9_-]"""), "") }
            .filter { it.isNotBlank() }
            .distinct()
    }
    var candidateIdx by remember(videoKey) { mutableIntStateOf(0) }
    var retryTick by remember(videoKey) { mutableIntStateOf(0) }
    val activeId = candidateIds.getOrNull(candidateIdx).orEmpty()

    // Non-Compose mutable holders so per-second progress callbacks NEVER trigger Compose recomposition!
    val playerHolder = remember { arrayOfNulls<YouTubePlayer>(1) }
    val viewHolder = remember { arrayOfNulls<YouTubePlayerView>(1) }
    val playbackState = remember {
        object {
            var isPlaying: Boolean = false
            var currentSec: Float = 0f
            var durationSec: Float = 0f
        }
    }
    var isBuffering by remember(videoKey, retryTick) { mutableStateOf(true) }
    var errorMessage by remember(videoKey, retryTick) { mutableStateOf<String?>(null) }
    var exited by remember { mutableStateOf(false) }

    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            runCatching { playerHolder[0]?.pause() }
            onExit()
        }
    }

    LaunchedEffect(activeId) {
        if (activeId.isBlank()) exitOnce()
    }

    LaunchedEffect(activeId, candidateIdx) {
        val p = playerHolder[0] ?: return@LaunchedEffect
        if (activeId.isNotBlank() && errorMessage == null && candidateIdx > 0) {
            isBuffering = true
            playbackState.currentSec = 0f
            playbackState.durationSec = 0f
            p.loadVideo(activeId, 0f)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewHolder[0]?.let { v ->
                runCatching { lifecycleOwner.lifecycle.removeObserver(v) }
                runCatching { v.release() }
            }
            viewHolder[0] = null
            playerHolder[0] = null
        }
    }

    LaunchedEffect(errorMessage, retryTick) {
        if (errorMessage == null) {
            delay(60L)
            runCatching { keyCatchFocus.requestFocus() }
        }
    }

    fun togglePlay() {
        val p = playerHolder[0] ?: return
        val next = !playbackState.isPlaying
        if (next) p.play() else p.pause()
        playbackState.isPlaying = next
    }

    fun seekBySec(deltaSec: Float) {
        val p = playerHolder[0] ?: return
        val maxSec = if (playbackState.durationSec > 1f) playbackState.durationSec - 1f else Float.MAX_VALUE
        val target = (playbackState.currentSec + deltaSec).coerceIn(0f, maxSec)
        playbackState.currentSec = target
        p.seekTo(target)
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
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || errorMessage != null) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> {
                            togglePlay()
                            true
                        }
                        Key.DirectionLeft, Key.MediaRewind -> {
                            seekBySec(-10f)
                            true
                        }
                        Key.DirectionRight, Key.MediaFastForward -> {
                            seekBySec(10f)
                            true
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
                                .controls(1)
                                .rel(0)
                                .ivLoadPolicy(3)
                                .ccLoadPolicy(0)
                                .fullscreen(0)
                                .build()
                            val listener = object : AbstractYouTubePlayerListener() {
                                override fun onReady(youTubePlayer: YouTubePlayer) {
                                    playerHolder[0] = youTubePlayer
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
                                            playbackState.isPlaying = true
                                            isBuffering = false
                                        }
                                        PlayerConstants.PlayerState.PAUSED -> {
                                            playbackState.isPlaying = false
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
                                    playbackState.currentSec = second.coerceAtLeast(0f)
                                }

                                override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                    if (duration > 0f) playbackState.durationSec = duration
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
                            viewHolder[0] = playerView
                            playerView
                        },
                    )
                }
            }

            // Invisible key catcher keeps focus out of WebView so remote keys always respond cleanly
            if (errorMessage == null) {
                Box(
                    Modifier
                        .size(2.dp)
                        .focusRequester(keyCatchFocus)
                        .focusable(),
                )
            }

            // Brief initial spinner until video begins playing
            if (isBuffering && errorMessage == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    OwnTVSpinner(sizeDp = 44)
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
        }
    }
}
