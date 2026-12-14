package tv.own.owntv.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import tv.own.owntv.core.metadata.TrailerKeys
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.ownTvTween
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.util.Locale
import java.util.concurrent.TimeUnit

private data class HardwareTrailerStream(
    val videoUrl: String,
    val audioUrl: String?,
    val isHls: Boolean,
    val userAgent: String,
    val label: String,
    val useChunkedRange: Boolean = true,
)

private val trailerDirectHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

/**
 * Splits unbounded `googlevideo.com` adaptive requests into 5 MB HTTP Range chunks (matching
 * SmartTube/NewPipe anti-throttling) while passing HLS manifests and direct requests straight through.
 */
@OptIn(UnstableApi::class)
private class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long = 5_000_000L,
) : DataSource {
    private var rootSpec: DataSpec? = null
    private var chunkedActive = false
    private var nextOffset = 0L
    private var totalRemaining = C.LENGTH_UNSET.toLong()
    private var chunkRemaining = 0L

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val host = dataSpec.uri.host.orEmpty().lowercase(Locale.ROOT)
        val path = dataSpec.uri.path.orEmpty().lowercase(Locale.ROOT)
        val shouldChunk = host.contains("googlevideo.com") &&
            !path.contains(".m3u8") &&
            !path.contains("/playlist") &&
            (dataSpec.length == C.LENGTH_UNSET.toLong() || dataSpec.length > chunkSize)
        if (!shouldChunk) {
            chunkedActive = false
            rootSpec = null
            return upstream.open(dataSpec)
        }
        chunkedActive = true
        rootSpec = dataSpec
        nextOffset = dataSpec.position
        totalRemaining = dataSpec.length
        return openNextChunk()
    }

    private fun openNextChunk(): Long {
        val base = rootSpec ?: return C.LENGTH_UNSET.toLong()
        val reqLen = if (totalRemaining == C.LENGTH_UNSET.toLong()) chunkSize else minOf(chunkSize, totalRemaining)
        if (reqLen <= 0L) return C.RESULT_END_OF_INPUT.toLong()
        val sub = base.buildUpon()
            .setPosition(nextOffset)
            .setLength(reqLen)
            .build()
        val opened = upstream.open(sub)
        chunkRemaining = if (opened == C.LENGTH_UNSET.toLong()) reqLen else opened
        return if (totalRemaining != C.LENGTH_UNSET.toLong()) totalRemaining else C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!chunkedActive) return upstream.read(buffer, offset, length)
        if (length == 0) return 0
        val n = upstream.read(buffer, offset, length)
        if (n != C.RESULT_END_OF_INPUT) {
            nextOffset += n
            if (chunkRemaining > 0L) chunkRemaining = (chunkRemaining - n).coerceAtLeast(0L)
            if (totalRemaining != C.LENGTH_UNSET.toLong()) totalRemaining = (totalRemaining - n).coerceAtLeast(0L)
            return n
        }
        if (chunkRemaining > 0L) return C.RESULT_END_OF_INPUT
        if (totalRemaining == 0L) return C.RESULT_END_OF_INPUT
        runCatching { upstream.close() }
        val reopened = openNextChunk()
        if (reopened == C.RESULT_END_OF_INPUT.toLong()) return C.RESULT_END_OF_INPUT
        val n2 = upstream.read(buffer, offset, length)
        if (n2 != C.RESULT_END_OF_INPUT) {
            nextOffset += n2
            if (chunkRemaining > 0L) chunkRemaining = (chunkRemaining - n2).coerceAtLeast(0L)
            if (totalRemaining != C.LENGTH_UNSET.toLong()) totalRemaining = (totalRemaining - n2).coerceAtLeast(0L)
        }
        return n2
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        chunkedActive = false
        rootSpec = null
        upstream.close()
    }
}

/**
 * Resolves an ordered fallback chain of hardware-playable YouTube streams:
 * 1. `ANDROID_VR` (Oculus Quest 3) 720p H.264/AAC adaptive — does NOT require PO Token (never 403s at 45s!).
 * 2. `ANDROID_VR` unchunked direct retry / progressive MP4 fallback (if a CDN node dislikes Range chunks).
 * 3. `IOS` HLS manifest ONLY (`hlsManifestUrl`) — skips `IOS` adaptive formats which YouTube blocks with HTTP 403 without PO Token.
 */
private suspend fun resolveHardwareTrailerCandidates(videoId: String): List<HardwareTrailerStream> = withContext(Dispatchers.IO) {
    data class ClientSpec(
        val name: String,
        val version: String,
        val ua: String,
        val hlsOnly: Boolean,
        val extra: Map<String, Any>,
    )
    val clients = listOf(
        ClientSpec(
            name = "ANDROID_VR",
            version = "1.60.19",
            ua = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            hlsOnly = false,
            extra = mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "osName" to "Android", "osVersion" to "12L", "androidSdkVersion" to 32),
        ),
        ClientSpec(
            name = "ANDROID_VR_ALT",
            version = "1.56.21",
            ua = "com.google.android.apps.youtube.vr.oculus/1.56.21 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            hlsOnly = false,
            extra = mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 2", "osName" to "Android", "osVersion" to "12L", "androidSdkVersion" to 32),
        ),
        ClientSpec(
            name = "IOS",
            version = "20.10.4",
            ua = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            hlsOnly = true, // NEVER take IOS adaptive MP4 — YouTube rejects it with HTTP 403 without PO Token!
            extra = mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82"),
        ),
    )

    val out = ArrayList<HardwareTrailerStream>(4)
    for (c in clients) {
        val realClientName = if (c.name.startsWith("ANDROID_VR")) "ANDROID_VR" else c.name
        val foundForClient = runCatching {
            val clientObj = JSONObject().apply {
                put("clientName", realClientName)
                put("clientVersion", c.version)
                put("hl", "es-419")
                put("gl", "AR")
                for ((k, v) in c.extra) put(k, v)
            }
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("context", JSONObject().apply { put("client", clientObj) })
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .header("User-Agent", c.ua)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            trailerDirectHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList<HardwareTrailerStream>()
                val root = JSONObject(resp.body?.string().orEmpty())
                if (!root.optJSONObject("playabilityStatus")?.optString("status").equals("OK", true)) return@use emptyList()
                val sd = root.optJSONObject("streamingData") ?: return@use emptyList()
                val list = ArrayList<HardwareTrailerStream>(3)

                val hls = sd.optString("hlsManifestUrl").trim().takeIf { it.startsWith("http") }
                if (c.hlsOnly) {
                    if (hls != null) list += HardwareTrailerStream(hls, null, true, c.ua, "${c.name}_HLS", useChunkedRange = false)
                    return@use list
                }

                // 1) Adaptive H.264 MP4 (<=720p) + Original M4A audio
                val adaptive = sd.optJSONArray("adaptiveFormats")
                var bestVidUrl: String? = null
                var bestVidH = 0
                var bestVidBr = 0
                var bestAudUrl: String? = null
                var bestAudRank = Int.MAX_VALUE
                var bestAudBr = 0
                if (adaptive != null) {
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val u = f.optString("url").trim()
                        if (!u.startsWith("http")) continue
                        val mime = f.optString("mimeType").lowercase(Locale.ROOT)
                        val br = f.optInt("bitrate", 0)
                        if (mime.startsWith("video/mp4") && ("avc1" in mime || "h264" in mime)) {
                            val h = f.optInt("height", 0)
                            if (h in 1..720 && (h > bestVidH || (h == bestVidH && br > bestVidBr))) {
                                bestVidH = h; bestVidBr = br; bestVidUrl = u
                            }
                        } else if (mime.startsWith("audio/mp4")) {
                            val tr = f.optJSONObject("audioTrack")
                            val dn = tr?.optString("displayName").orEmpty().lowercase(Locale.ROOT)
                            val isOrig = "original" in dn || (tr?.optBoolean("audioIsDefault", false) == true && "auto" !in dn)
                            val isDub = "auto" in dn || "dub" in dn || "doblaje" in dn
                            val rank = when {
                                isOrig -> 0
                                tr == null -> 1
                                !isDub -> 2
                                else -> 3
                            }
                            if (rank < bestAudRank || (rank == bestAudRank && br > bestAudBr)) {
                                bestAudRank = rank; bestAudBr = br; bestAudUrl = u
                            }
                        }
                    }
                }
                if (bestVidUrl != null && bestAudUrl != null) {
                    list += HardwareTrailerStream(bestVidUrl, bestAudUrl, false, c.ua, "${c.name}_${bestVidH}p", useChunkedRange = true)
                    list += HardwareTrailerStream(bestVidUrl, bestAudUrl, false, c.ua, "${c.name}_${bestVidH}p_DIRECT", useChunkedRange = false)
                }

                // 2) Progressive muxed MP4 fallback (single URL with video+audio)
                val formats = sd.optJSONArray("formats")
                var bestProgUrl: String? = null
                var bestProgH = 0
                if (formats != null) {
                    for (i in 0 until formats.length()) {
                        val f = formats.optJSONObject(i) ?: continue
                        val u = f.optString("url").trim()
                        if (!u.startsWith("http")) continue
                        val mime = f.optString("mimeType").lowercase(Locale.ROOT)
                        if (mime.startsWith("video/mp4")) {
                            val h = f.optInt("height", 0)
                            if (h in 1..720 && h > bestProgH) {
                                bestProgH = h; bestProgUrl = u
                            }
                        }
                    }
                }
                if (bestProgUrl != null) {
                    list += HardwareTrailerStream(bestProgUrl, null, false, c.ua, "${c.name}_MUX_${bestProgH}p", useChunkedRange = false)
                }
                if (hls != null) {
                    list += HardwareTrailerStream(hls, null, true, c.ua, "${c.name}_HLS", useChunkedRange = false)
                }
                list
            }
        }.getOrDefault(emptyList())

        if (foundForClient.isNotEmpty()) {
            out.addAll(foundForClient)
            // If primary ANDROID_VR already produced adaptive + direct/mux streams, also grab IOS_HLS only if needed later
            if (c.name == "ANDROID_VR" && out.isNotEmpty()) break
        }
    }
    out.distinctBy { "${it.videoUrl}|${it.audioUrl}|${it.useChunkedRange}" }
}

/**
 * Smooth, hardware-accelerated Android TV trailer player (100% self-contained, zero external server):
 * 1. Uses `ANDROID_VR` 720p H.264/AAC FIRST (no PO Token -> no 45s HTTP 403 cutoff!), stepping
 *    through multiple hardware candidates automatically before ever touching IFrame WebView.
 * 2. Attaches `PlayerView` surface BEFORE `prepare()`, disables 60Hz->24Hz frame-rate switching,
 *    and pre-buffers while paused until ~3.5s is ready so playback starts completely smooth.
 */
@OptIn(UnstableApi::class)
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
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

    var hwCandidates by remember(activeId, retryTick) { mutableStateOf<List<HardwareTrailerStream>>(emptyList()) }
    var hwIdx by remember(activeId, retryTick) { mutableIntStateOf(0) }
    var resumePositionMs by remember(activeId, retryTick) { mutableLongStateOf(0L) }
    val hwStream = hwCandidates.getOrNull(hwIdx)

    var useIframeFallback by remember(activeId, retryTick) { mutableStateOf(false) }
    var isBuffering by remember(activeId, retryTick) { mutableStateOf(true) }
    var errorMessage by remember(videoKey, retryTick) { mutableStateOf<String?>(null) }

    // Hardware ExoPlayer state
    var exoRef by remember { mutableStateOf<ExoPlayer?>(null) }
    var exoPrepared by remember(activeId, retryTick, hwIdx) { mutableStateOf(false) }
    var exoPrebufferDone by remember(activeId, retryTick, hwIdx) { mutableStateOf(false) }
    var exoSurfaceBound by remember(activeId, retryTick, hwIdx) { mutableStateOf(false) }
    var showMinimalBar by remember { mutableStateOf(false) }
    var barTick by remember { mutableIntStateOf(0) }
    var barPosMs by remember { mutableLongStateOf(0L) }
    var barDurMs by remember { mutableLongStateOf(0L) }
    var exoPaused by remember { mutableStateOf(false) }

    // IFrame fallback holders (non-Compose state -> zero per-second recomposition!)
    val iframePlayerHolder = remember { arrayOfNulls<YouTubePlayer>(1) }
    val iframeViewHolder = remember { arrayOfNulls<YouTubePlayerView>(1) }
    val iframeState = remember {
        object {
            var isPlaying: Boolean = false
            var currentSec: Float = 0f
            var durationSec: Float = 0f
        }
    }
    var exited by remember { mutableStateOf(false) }

    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            runCatching { exoRef?.pause() }
            runCatching { iframePlayerHolder[0]?.pause() }
            onExit()
        }
    }

    LaunchedEffect(activeId) {
        if (activeId.isBlank()) exitOnce()
    }

    // 1. Resolve ordered hardware candidates (`ANDROID_VR` first, never `IOS` adaptive!)
    LaunchedEffect(activeId, retryTick) {
        if (activeId.isBlank()) return@LaunchedEffect
        hwCandidates = emptyList()
        hwIdx = 0
        resumePositionMs = 0L
        useIframeFallback = false
        isBuffering = true
        errorMessage = null
        val list = resolveHardwareTrailerCandidates(activeId)
        if (list.isNotEmpty()) {
            tv.own.owntv.features.diagnostics.UserActionTracker.record(
                "TRL",
                "HW_OK id=$activeId mode=${list.first().label} alts=${list.size}",
            )
            hwCandidates = list
        } else {
            tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "HW_MISS_IFRAME id=$activeId")
            useIframeFallback = true
        }
    }

    // 2. Build ExoPlayer PAUSED (playWhenReady = false) — prepare() waits until PlayerView surface is bound!
    DisposableEffect(hwStream) {
        val stream = hwStream
        if (stream == null) {
            onDispose { }
        } else {
            val okFactory = OkHttpDataSource.Factory(trailerDirectHttp).setUserAgent(stream.userAgent)
            val dataFactory = if (stream.useChunkedRange) {
                DataSource.Factory { ChunkedRangeDataSource(okFactory.createDataSource()) }
            } else {
                okFactory
            }
            val msFactory = DefaultMediaSourceFactory(dataFactory)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(15_000, 45_000, 2_500, 3_500)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val exo = ExoPlayer.Builder(context)
                .setMediaSourceFactory(msFactory)
                .setLoadControl(loadControl)
                .build().apply {
                    setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setMaxVideoSize(1280, 720)
                        .setMaxVideoBitrate(3_500_000)
                        .build()
                }
            val vidItem = MediaItem.Builder()
                .setUri(stream.videoUrl)
                .apply { if (stream.isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .build()
            val vidSrc = msFactory.createMediaSource(vidItem)
            val finalSrc = if (stream.audioUrl != null) {
                MergingMediaSource(vidSrc, msFactory.createMediaSource(MediaItem.fromUri(stream.audioUrl)))
            } else vidSrc

            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> isBuffering = true
                        Player.STATE_READY -> {
                            val d = exo.duration
                            if (d > 0L && d != C.TIME_UNSET) barDurMs = d
                            if (exoPrebufferDone) isBuffering = false
                        }
                        Player.STATE_ENDED -> exitOnce()
                        else -> Unit
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    if (exoPrebufferDone) {
                        exoPaused = !playing && exo.playbackState == Player.STATE_READY
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                    val posNow = exo.currentPosition.coerceAtLeast(0L)
                    if (posNow > 2_000L) resumePositionMs = posNow
                    if (hwIdx + 1 < hwCandidates.size) {
                        val nextLabel = hwCandidates[hwIdx + 1].label
                        tv.own.owntv.features.diagnostics.UserActionTracker.record(
                            "TRL",
                            "HW_RETRY id=$activeId mode=${stream.label} code=${error.errorCodeName} http=${httpCode ?: -1} -> $nextLabel",
                        )
                        isBuffering = true
                        hwIdx++
                    } else {
                        tv.own.owntv.features.diagnostics.UserActionTracker.record(
                            "TRL",
                            "HW_EXO_ERR id=$activeId mode=${stream.label} code=${error.errorCodeName} http=${httpCode ?: -1} -> iframe",
                        )
                        hwCandidates = emptyList()
                        useIframeFallback = true
                        isBuffering = true
                    }
                }
            })
            exo.setMediaSource(finalSrc)
            if (resumePositionMs > 1_000L) {
                exo.seekTo(resumePositionMs)
            }
            exo.playWhenReady = false
            exoRef = exo
            onDispose {
                exoRef = null
                runCatching { exo.release() }
            }
        }
    }

    // 3. Prepare ONLY once PlayerView has bound the Surface, then hold paused until ~3.5s is buffered!
    LaunchedEffect(exoRef, exoSurfaceBound) {
        val exo = exoRef ?: return@LaunchedEffect
        if (!exoSurfaceBound || exoPrepared) return@LaunchedEffect
        exoPrepared = true
        exo.prepare()
        val startWall = android.os.SystemClock.elapsedRealtime()
        var readyAtWall = 0L
        while (!exited && exoRef === exo && !exoPrebufferDone) {
            val st = exo.playbackState
            val now = android.os.SystemClock.elapsedRealtime()
            if (st == Player.STATE_READY) {
                if (readyAtWall == 0L) readyAtWall = now
                val pos = exo.currentPosition.coerceAtLeast(0L)
                val bufferedAhead = (exo.bufferedPosition - pos).coerceAtLeast(0L)
                val dur = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
                val cushionReady = bufferedAhead >= 3_500L || exo.bufferedPosition >= dur - 600L || (now - readyAtWall) >= 2_400L
                if (cushionReady) {
                    exoPrebufferDone = true
                    isBuffering = false
                    exo.playWhenReady = true
                    break
                }
            }
            if (now - startWall > 9_000L) {
                exoPrebufferDone = true
                isBuffering = false
                exo.playWhenReady = true
                break
            }
            delay(80L)
        }
    }

    // Release IFrame WebView cleanly when leaving composition
    DisposableEffect(Unit) {
        onDispose {
            iframeViewHolder[0]?.let { v ->
                runCatching { lifecycleOwner.lifecycle.removeObserver(v) }
                runCatching { v.release() }
            }
            iframeViewHolder[0] = null
            iframePlayerHolder[0] = null
        }
    }

    // Keep minimal seek bar updated ONLY while visible (zero recomposition during normal playback!)
    LaunchedEffect(showMinimalBar, barTick, exoPaused) {
        if (!showMinimalBar) return@LaunchedEffect
        val deadline = if (exoPaused) Long.MAX_VALUE else android.os.SystemClock.elapsedRealtime() + 2_600L
        while (showMinimalBar && (exoPaused || android.os.SystemClock.elapsedRealtime() < deadline)) {
            exoRef?.let { p ->
                val pos = p.currentPosition
                val dur = p.duration
                if (pos >= 0L) barPosMs = pos
                if (dur > 0L && dur != C.TIME_UNSET) barDurMs = dur
            }
            delay(250L)
        }
        if (!exoPaused) showMinimalBar = false
    }

    LaunchedEffect(errorMessage, retryTick, useIframeFallback) {
        if (errorMessage == null) {
            delay(60L)
            runCatching { keyCatchFocus.requestFocus() }
        }
    }

    fun togglePlay() {
        val exo = exoRef
        if (exo != null) {
            exoPrebufferDone = true
            val next = !exo.isPlaying
            exo.playWhenReady = next
            exoPaused = !next
            barPosMs = exo.currentPosition.coerceAtLeast(0L)
            val d = exo.duration
            if (d > 0L && d != C.TIME_UNSET) barDurMs = d
            showMinimalBar = true
            barTick++
            return
        }
        val yt = iframePlayerHolder[0] ?: return
        val next = !iframeState.isPlaying
        if (next) yt.play() else yt.pause()
        iframeState.isPlaying = next
    }

    fun seekBySec(deltaSec: Int) {
        val exo = exoRef
        if (exo != null) {
            exoPrebufferDone = true
            val dur = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            val raw = exo.currentPosition + deltaSec * 1_000L
            val target = if (dur != null) raw.coerceIn(0L, (dur - 1_000L).coerceAtLeast(0L)) else raw.coerceAtLeast(0L)
            exo.setSeekParameters(if (deltaSec >= 0) SeekParameters.NEXT_SYNC else SeekParameters.PREVIOUS_SYNC)
            exo.seekTo(target)
            exo.setSeekParameters(SeekParameters.EXACT)
            barPosMs = target
            if (dur != null) barDurMs = dur
            showMinimalBar = true
            barTick++
            return
        }
        val yt = iframePlayerHolder[0] ?: return
        val maxSec = if (iframeState.durationSec > 1f) iframeState.durationSec - 1f else Float.MAX_VALUE
        val target = (iframeState.currentSec + deltaSec.toFloat()).coerceIn(0f, maxSec)
        iframeState.currentSec = target
        yt.seekTo(target)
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
                            seekBySec(-10)
                            true
                        }
                        Key.DirectionRight, Key.MediaFastForward -> {
                            seekBySec(10)
                            true
                        }
                        else -> false
                    }
                },
        ) {
            val activeExo = exoRef
            if (activeExo != null && !useIframeFallback && errorMessage == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            keepScreenOn = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(AndroidColor.BLACK)
                            isFocusable = false
                            isFocusableInTouchMode = false
                            player = activeExo
                            post { exoSurfaceBound = true }
                        }
                    },
                    update = { view ->
                        if (view.player !== activeExo) {
                            view.player = activeExo
                            view.post { exoSurfaceBound = true }
                        }
                    },
                )
            } else if (useIframeFallback && activeId.isNotBlank() && errorMessage == null) {
                androidx.compose.runtime.key(activeId, retryTick) {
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
                                    iframePlayerHolder[0] = youTubePlayer
                                    tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "IFRAME_READY id=$activeId")
                                    val startSec = (resumePositionMs / 1_000f).coerceAtLeast(0f)
                                    youTubePlayer.loadVideo(activeId, startSec)
                                }

                                override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                                    when (state) {
                                        PlayerConstants.PlayerState.PLAYING -> {
                                            iframeState.isPlaying = true
                                            isBuffering = false
                                        }
                                        PlayerConstants.PlayerState.PAUSED -> {
                                            iframeState.isPlaying = false
                                            isBuffering = false
                                        }
                                        PlayerConstants.PlayerState.BUFFERING -> isBuffering = true
                                        PlayerConstants.PlayerState.ENDED -> exitOnce()
                                        else -> Unit
                                    }
                                }

                                override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                                    iframeState.currentSec = second.coerceAtLeast(0f)
                                }

                                override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                    if (duration > 0f) iframeState.durationSec = duration
                                }

                                override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                                    tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "IFRAME_ERR id=$activeId code=${error.name}")
                                    if (candidateIdx + 1 < candidateIds.size) {
                                        candidateIdx++
                                    } else {
                                        isBuffering = false
                                        errorMessage = "No se pudo reproducir el tráiler (${error.name})."
                                    }
                                }
                            }
                            playerView.initialize(listener, options)
                            iframeViewHolder[0] = playerView
                            playerView
                        },
                    )
                }
            }

            if (errorMessage == null) {
                Box(
                    Modifier
                        .size(2.dp)
                        .focusRequester(keyCatchFocus)
                        .focusable(),
                )
            }

            AnimatedVisibility(
                visible = showMinimalBar && !useIframeFallback && errorMessage == null && barDurMs > 0L,
                enter = fadeIn(ownTvTween(120)),
                exit = fadeOut(ownTvTween(180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val frac = (barPosMs.toFloat() / barDurMs.toFloat()).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.78f),
                            ),
                        )
                        .padding(horizontal = 40.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OwnTVIcon(
                        if (exoPaused) OwnTVIcon.PAUSE else OwnTVIcon.PLAY,
                        tint = accent,
                        filled = true,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = formatTrailerTimeMs(barPosMs),
                        style = stageText(16, 700),
                        color = Color.White,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.22f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent),
                        )
                    }
                    Text(
                        text = formatTrailerTimeMs(barDurMs),
                        style = stageText(16, 700),
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }

            if (isBuffering && errorMessage == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    OwnTVSpinner(sizeDp = 44)
                }
            }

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

private fun formatTrailerTimeMs(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.ROOT, "%d:%02d", m, s)
}
