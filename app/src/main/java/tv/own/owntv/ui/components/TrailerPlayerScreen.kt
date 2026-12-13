package tv.own.owntv.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StagePopup
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageAccent
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import tv.own.owntv.ui.theme.ownTvTween
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val DEFAULT_TRAILER_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private data class TrailerCaptionTrack(
    val code: String,
    val label: String,
    val url: String,
    val mimeType: String,
)

private data class ExtractedTrailer(
    val videoUrl: String,
    val audioUrl: String? = null,
    val isHls: Boolean = false,
    val resolutionLabel: String = "",
    val captions: List<TrailerCaptionTrack> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
)

private val trailerOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

/**
 * Splits YouTube `googlevideo.com` adaptive stream requests into 2 MB HTTP Range chunks so
 * YouTube's server delivers every chunk at full speed instead of throttling after the first ~2 MB.
 */
@UnstableApi
private class ChunkedYouTubeDataSource(
    private val upstream: OkHttpDataSource,
    private val chunkSizeBytes: Long = 2L * 1024L * 1024L,
) : DataSource {
    private var baseSpec: DataSpec? = null
    private var currentPos: Long = 0L
    private var totalRemaining: Long = C.LENGTH_UNSET.toLong()
    private var chunkedMode: Boolean = false
    private var opened: Boolean = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        val host = dataSpec.uri.host?.lowercase(Locale.ROOT).orEmpty()
        val uriStr = dataSpec.uri.toString()
        val isYtMedia = "googlevideo.com" in host && !uriStr.contains(".m3u8")
        if (!isYtMedia) {
            chunkedMode = false
            opened = true
            return upstream.open(dataSpec)
        }
        chunkedMode = true
        currentPos = dataSpec.position
        totalRemaining = dataSpec.length
        return openNextChunk(initial = true)
    }

    private fun openNextChunk(initial: Boolean): Long {
        val spec = baseSpec ?: throw java.io.IOException("DataSpec missing")
        if (opened) {
            runCatching { upstream.close() }
            opened = false
        }
        val reqLen = if (totalRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(chunkSizeBytes, totalRemaining)
        } else {
            chunkSizeBytes
        }
        if (reqLen <= 0L) return C.RESULT_END_OF_INPUT.toLong()
        val chunkSpec = spec.buildUpon()
            .setPosition(currentPos)
            .setLength(reqLen)
            .build()
        val openedLen = upstream.open(chunkSpec)
        opened = true
        if (initial && totalRemaining == C.LENGTH_UNSET.toLong()) {
            val contentRange = upstream.responseHeaders["Content-Range"]?.firstOrNull()
                ?: upstream.responseHeaders["content-range"]?.firstOrNull()
            val parsedTotal = contentRange?.substringAfter('/', "")?.trim()?.toLongOrNull()
            if (parsedTotal != null && parsedTotal > currentPos) {
                totalRemaining = parsedTotal - currentPos
                return totalRemaining
            }
            if (openedLen != C.LENGTH_UNSET.toLong()) {
                totalRemaining = openedLen
            }
            return openedLen
        }
        return if (totalRemaining != C.LENGTH_UNSET.toLong()) totalRemaining else openedLen
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!chunkedMode) return upstream.read(buffer, offset, length)
        if (totalRemaining == 0L) return C.RESULT_END_OF_INPUT
        var bytesRead = upstream.read(buffer, offset, length)
        if (bytesRead == C.RESULT_END_OF_INPUT && totalRemaining > 0L) {
            openNextChunk(initial = false)
            bytesRead = upstream.read(buffer, offset, length)
        }
        if (bytesRead > 0) {
            currentPos += bytesRead
            if (totalRemaining != C.LENGTH_UNSET.toLong()) {
                totalRemaining = (totalRemaining - bytesRead).coerceAtLeast(0L)
            }
        }
        return bytesRead
    }

    override fun getUri(): Uri? = upstream.uri ?: baseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        baseSpec = null
        if (opened) {
            opened = false
            upstream.close()
        }
    }
}

/**
 * Embedded yt-dlp resolver (youtubedl-android) running 100% locally on the Android TV box.
 * - Uses `--dump-single-json --skip-download --no-cache-dir` (zero disk writes).
 * - Strictly prefers ORIGINAL audio tracks (rejects YouTube AI auto-dubs).
 * - Preserves exact HTTP headers returned by yt-dlp so ExoPlayer never hits HTTP 403.
 * - Automatically updates the embedded yt-dlp binary once per session if extraction fails.
 */
private object YtDlpTrailerResolver {
    @Volatile
    private var initialized = false

    @Volatile
    private var autoUpdatedThisSession = false

    private fun ensureInit(appContext: android.content.Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            YoutubeDL.getInstance().init(appContext)
            initialized = true
        }
    }

    private fun describeError(t: Throwable): String {
        val self = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.name
        val cause = t.cause?.let { c ->
            val cm = c.message?.takeIf { it.isNotBlank() } ?: c.javaClass.name
            " <- ${c.javaClass.simpleName}:$cm"
        }.orEmpty()
        return "$self$cause".take(140)
    }

    suspend fun resolve(context: android.content.Context, videoId: String): Result<ExtractedTrailer> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        runCatching {
            ensureInit(appCtx)
            extractOnce(videoId)
        }.recoverCatching { firstErr ->
            val errInfo = describeError(firstErr)
            tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "YTDLP_INIT_OR_EXEC_ERR id=$videoId init=$initialized err=$errInfo")
            if (initialized && !autoUpdatedThisSession) {
                autoUpdatedThisSession = true
                val retried = runCatching {
                    YoutubeDL.getInstance().updateYoutubeDL(appCtx)
                    extractOnce(videoId)
                }.getOrNull()
                if (retried != null) return@recoverCatching retried
            }
            // Matching-UA InnerTube fallback (passes exact client User-Agent to ExoPlayer so zero HTTP 403!)
            resolveDirectInnerTubeFallback(videoId) ?: throw IllegalStateException(errInfo, firstErr)
        }
    }

    private fun resolveDirectInnerTubeFallback(videoId: String): ExtractedTrailer? {
        data class ClientSpec(
            val name: String,
            val version: String,
            val ua: String,
            val thirdParty: Boolean,
            val extraClientFields: Map<String, Any> = emptyMap(),
        )
        val clients = listOf(
            ClientSpec(
                name = "ANDROID_VR",
                version = "1.60.19",
                ua = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                thirdParty = false,
                extraClientFields = mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "osName" to "Android", "osVersion" to "12L", "androidSdkVersion" to 32),
            ),
            ClientSpec(
                name = "IOS",
                version = "20.10.4",
                ua = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                thirdParty = false,
                extraClientFields = mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82"),
            ),
            ClientSpec(
                name = "WEB_EMBEDDED_PLAYER",
                version = "1.20250401.01.00",
                ua = DEFAULT_TRAILER_UA,
                thirdParty = true,
            ),
        )
        for (c in clients) {
            val found = runCatching { queryInnerTubeClient(videoId, c.name, c.version, c.ua, c.thirdParty, c.extraClientFields) }.getOrNull()
            if (found != null) {
                tv.own.owntv.features.diagnostics.UserActionTracker.record(
                    "TRL",
                    "FALLBACK_OK client=${c.name} res=${found.resolutionLabel} hls=${found.isHls}",
                )
                return found
            }
        }
        return null
    }

    private fun queryInnerTubeClient(
        videoId: String,
        clientName: String,
        clientVersion: String,
        ua: String,
        thirdParty: Boolean,
        extraClientFields: Map<String, Any>,
    ): ExtractedTrailer? {
        val clientObj = JSONObject().apply {
            put("clientName", clientName)
            put("clientVersion", clientVersion)
            put("hl", "es-419")
            put("gl", "AR")
            for ((k, v) in extraClientFields) put(k, v)
        }
        val ctxObj = JSONObject().apply {
            put("client", clientObj)
            if (thirdParty) {
                put("thirdParty", JSONObject().apply { put("embedUrl", "https://www.youtube.com/") })
            }
        }
        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("context", ctxObj)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()

        val req = okhttp3.Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", ua)
            .header("Content-Type", "application/json")
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/embed/$videoId")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        trailerOkHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val root = JSONObject(body)
            val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            if (!status.equals("OK", ignoreCase = true)) return null
            val sd = root.optJSONObject("streamingData") ?: return null
            val clientHeaders = mapOf("User-Agent" to ua)

            val captions = ArrayList<TrailerCaptionTrack>()
            val capArr = root.optJSONObject("captions")
                ?.optJSONObject("playerCaptionsTracklistRenderer")
                ?.optJSONArray("captionTracks")
            if (capArr != null) {
                for (i in 0 until capArr.length()) {
                    val ct = capArr.optJSONObject(i) ?: continue
                    val base = ct.optString("baseUrl").trim()
                    val code = ct.optString("languageCode").trim().ifBlank { "und" }
                    val label = ct.optJSONObject("name")?.optString("simpleText")?.takeIf { it.isNotBlank() }
                        ?: code.uppercase(Locale.ROOT)
                    if (base.startsWith("http")) {
                        val vtt = if ("fmt=" in base) base else "$base&fmt=vtt"
                        captions.add(TrailerCaptionTrack(code, label, vtt, MimeTypes.TEXT_VTT))
                    }
                }
            }
            val sortedCaptions = captions.distinctBy { it.code }.sortedBy {
                when {
                    it.code.startsWith("es", ignoreCase = true) -> 0
                    it.code.startsWith("en", ignoreCase = true) -> 1
                    else -> 2
                }
            }

            // 1. Prefer HLS manifest on IOS client (zero 403, carries matching original audio cleanly!)
            val hls = sd.optString("hlsManifestUrl").trim().takeIf { it.startsWith("http") }
            if (hls != null && clientName == "IOS") {
                return ExtractedTrailer(
                    videoUrl = hls,
                    audioUrl = null,
                    isHls = true,
                    resolutionLabel = "HLS",
                    captions = sortedCaptions,
                    headers = clientHeaders,
                )
            }

            // 2. Adaptive formats (H.264 MP4 <= 1080p + strictly ORIGINAL M4A audio, with exact matching User-Agent!)
            val adaptive = sd.optJSONArray("adaptiveFormats")
            var bestVidUrl: String? = null
            var bestVidHeight = 0
            var bestVidBitrate = 0
            var bestAudUrl: String? = null
            var bestAudRank = Int.MAX_VALUE
            var bestAudBitrate = 0
            if (adaptive != null) {
                for (i in 0 until adaptive.length()) {
                    val f = adaptive.optJSONObject(i) ?: continue
                    val u = f.optString("url").trim()
                    if (!u.startsWith("http")) continue
                    val mime = f.optString("mimeType").lowercase(Locale.ROOT)
                    val br = f.optInt("bitrate", 0)
                    if (mime.startsWith("video/mp4") && ("avc1" in mime || "h264" in mime)) {
                        val h = f.optInt("height", 0)
                        if (h in 1..1080 && (h > bestVidHeight || (h == bestVidHeight && br > bestVidBitrate))) {
                            bestVidHeight = h
                            bestVidBitrate = br
                            bestVidUrl = u
                        }
                    } else if (mime.startsWith("audio/mp4")) {
                        val trackObj = f.optJSONObject("audioTrack")
                        val displayName = trackObj?.optString("displayName").orEmpty().lowercase(Locale.ROOT)
                        val isOriginal = displayName.contains("original") ||
                            (trackObj?.optBoolean("audioIsDefault", false) == true && !displayName.contains("auto"))
                        val isDub = displayName.contains("auto") || displayName.contains("dub") || displayName.contains("doblaje")
                        val rank = when {
                            isOriginal -> 0
                            trackObj == null -> 1
                            !isDub -> 2
                            else -> 3
                        }
                        if (rank < bestAudRank || (rank == bestAudRank && br > bestAudBitrate)) {
                            bestAudRank = rank
                            bestAudBitrate = br
                            bestAudUrl = u
                        }
                    }
                }
            }
            if (bestVidUrl != null && bestAudUrl != null) {
                return ExtractedTrailer(
                    videoUrl = bestVidUrl,
                    audioUrl = bestAudUrl,
                    isHls = false,
                    resolutionLabel = "${bestVidHeight}p",
                    captions = sortedCaptions,
                    headers = clientHeaders,
                )
            }

            // 3. Fallback to HLS if available or muxed progressive MP4
            if (hls != null) {
                return ExtractedTrailer(
                    videoUrl = hls,
                    audioUrl = null,
                    isHls = true,
                    resolutionLabel = "HLS",
                    captions = sortedCaptions,
                    headers = clientHeaders,
                )
            }
            val formats = sd.optJSONArray("formats")
            var muxUrl: String? = null
            var muxH = 0
            if (formats != null) {
                for (i in 0 until formats.length()) {
                    val f = formats.optJSONObject(i) ?: continue
                    val u = f.optString("url").trim()
                    if (!u.startsWith("http")) continue
                    val h = f.optInt("height", 0)
                    if (h >= muxH) {
                        muxH = h
                        muxUrl = u
                    }
                }
            }
            if (muxUrl != null) {
                return ExtractedTrailer(
                    videoUrl = muxUrl,
                    audioUrl = null,
                    isHls = false,
                    resolutionLabel = if (muxH > 0) "${muxH}p" else "MP4",
                    captions = sortedCaptions,
                    headers = clientHeaders,
                )
            }
            return null
        }
    }

    private fun extractOnce(videoId: String): ExtractedTrailer {
        val url = "https://www.youtube.com/watch?v=$videoId"
        val request = YoutubeDLRequest(url).apply {
            addOption("--dump-single-json")
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            addOption("--no-cache-dir")
            addOption("--skip-download")
            addOption(
                "-f",
                "bestvideo[height<=1080][vcodec^=avc1][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080][ext=mp4]/best[height<=1080]/best",
            )
        }
        val response = YoutubeDL.getInstance().execute(request)
        val rawOut = response.out?.trim().orEmpty()
        val jsonStart = rawOut.indexOf('{')
        if (jsonStart < 0) {
            val errLine = response.err?.lineSequence()?.lastOrNull { it.isNotBlank() }?.take(120) ?: "Sin datos JSON"
            throw IllegalStateException(errLine)
        }
        val root = JSONObject(rawOut.substring(jsonStart))
        val rootHeaders = parseHeaders(root.optJSONObject("http_headers"))
        val captions = parseCaptions(root.optJSONObject("subtitles"))
        val formats = root.optJSONArray("formats")

        // 1. Pick best H.264 MP4 video-only (<=1080p) + best ORIGINAL M4A audio from `formats`
        if (formats != null && formats.length() > 0) {
            val videoOnly = pickBestVideoOnly(formats)
            val audioOnly = pickBestOriginalAudio(formats)
            if (videoOnly != null && audioOnly != null) {
                val headers = rootHeaders + parseHeaders(videoOnly.optJSONObject("http_headers"))
                val h = videoOnly.optInt("height", 0)
                return ExtractedTrailer(
                    videoUrl = videoOnly.optString("url"),
                    audioUrl = audioOnly.optString("url"),
                    isHls = false,
                    resolutionLabel = if (h > 0) "${h}p" else "HD",
                    captions = captions,
                    headers = headers,
                )
            }
        }

        // 2. Fallback to yt-dlp's own `requested_formats`
        val reqFormats = root.optJSONArray("requested_formats")
        if (reqFormats != null && reqFormats.length() >= 2) {
            val f0 = reqFormats.optJSONObject(0)
            val f1 = reqFormats.optJSONObject(1)
            val u0 = f0?.optString("url").orEmpty()
            val u1 = f1?.optString("url").orEmpty()
            if (u0.startsWith("http") && u1.startsWith("http")) {
                val headers = rootHeaders + parseHeaders(f0?.optJSONObject("http_headers"))
                val h = f0?.optInt("height", 0) ?: 0
                return ExtractedTrailer(
                    videoUrl = u0,
                    audioUrl = u1,
                    isHls = u0.contains(".m3u8"),
                    resolutionLabel = if (h > 0) "${h}p" else "HD",
                    captions = captions,
                    headers = headers,
                )
            }
        }

        // 3. Fallback to best muxed progressive MP4 or HLS stream
        if (formats != null && formats.length() > 0) {
            val muxed = pickBestMuxed(formats)
            if (muxed != null) {
                val u = muxed.optString("url")
                val headers = rootHeaders + parseHeaders(muxed.optJSONObject("http_headers"))
                val h = muxed.optInt("height", 0)
                return ExtractedTrailer(
                    videoUrl = u,
                    audioUrl = null,
                    isHls = u.contains(".m3u8") || muxed.optString("protocol").contains("m3u8", ignoreCase = true),
                    resolutionLabel = if (h > 0) "${h}p" else "MP4",
                    captions = captions,
                    headers = headers,
                )
            }
        }

        // 4. Direct root `url` / `manifest_url`
        val directUrl = root.optString("url").takeIf { it.startsWith("http") }
            ?: root.optString("manifest_url").takeIf { it.startsWith("http") }
            ?: throw IllegalStateException("No se encontró flujo reproducible")
        val h = root.optInt("height", 0)
        return ExtractedTrailer(
            videoUrl = directUrl,
            audioUrl = null,
            isHls = directUrl.contains(".m3u8"),
            resolutionLabel = if (h > 0) "${h}p" else "HLS",
            captions = captions,
            headers = rootHeaders,
        )
    }

    private fun parseHeaders(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k).trim()
            if (k.isNotBlank() && v.isNotBlank()) out[k] = v
        }
        return out
    }

    private fun parseCaptions(subsObj: JSONObject?): List<TrailerCaptionTrack> {
        if (subsObj == null) return emptyList()
        val list = ArrayList<TrailerCaptionTrack>()
        val keys = subsObj.keys()
        while (keys.hasNext()) {
            val code = keys.next().trim()
            if (code.isBlank() || code.equals("live_chat", ignoreCase = true)) continue
            val arr = subsObj.optJSONArray(code) ?: continue
            var pickedUrl: String? = null
            var pickedMime: String? = null
            var pickedName: String? = null
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val ext = entry.optString("ext").lowercase(Locale.ROOT)
                val u = entry.optString("url").trim()
                if (!u.startsWith("http")) continue
                val name = entry.optString("name").trim().takeIf { it.isNotBlank() }
                if (ext == "vtt") {
                    pickedUrl = u
                    pickedMime = MimeTypes.TEXT_VTT
                    pickedName = name
                    break
                } else if (ext == "ttml" && pickedUrl == null) {
                    pickedUrl = u
                    pickedMime = MimeTypes.APPLICATION_TTML
                    pickedName = name
                }
            }
            if (pickedUrl != null && pickedMime != null) {
                list.add(TrailerCaptionTrack(code, pickedName ?: code.uppercase(Locale.ROOT), pickedUrl, pickedMime))
            }
        }
        return list.sortedBy {
            when {
                it.code.startsWith("es", ignoreCase = true) -> 0
                it.code.startsWith("en", ignoreCase = true) -> 1
                else -> 2
            }
        }
    }

    private fun isDirectHttpProtocol(f: JSONObject): Boolean {
        val proto = f.optString("protocol").lowercase(Locale.ROOT)
        val u = f.optString("url")
        if (!u.startsWith("http")) return false
        return (proto.isEmpty() || proto == "https" || proto == "http") && !u.contains(".m3u8")
    }

    private fun pickBestVideoOnly(formats: JSONArray): JSONObject? {
        var best: JSONObject? = null
        var bestIsAvcMp4 = false
        var bestH = 0
        var bestTbr = 0.0
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            if (!isDirectHttpProtocol(f)) continue
            val vcodec = f.optString("vcodec").lowercase(Locale.ROOT)
            val acodec = f.optString("acodec").lowercase(Locale.ROOT)
            if (vcodec.isBlank() || vcodec == "none" || (acodec.isNotBlank() && acodec != "none")) continue
            val h = f.optInt("height", 0)
            if (h !in 1..1080) continue
            val ext = f.optString("ext").lowercase(Locale.ROOT)
            val isAvcMp4 = ext == "mp4" && ("avc1" in vcodec || "h264" in vcodec)
            val tbr = f.optDouble("tbr", 0.0)
            val better = when {
                best == null -> true
                isAvcMp4 != bestIsAvcMp4 -> isAvcMp4
                h != bestH -> h > bestH
                else -> tbr > bestTbr
            }
            if (better) {
                best = f
                bestIsAvcMp4 = isAvcMp4
                bestH = h
                bestTbr = tbr
            }
        }
        return best
    }

    private fun pickBestOriginalAudio(formats: JSONArray): JSONObject? {
        var best: JSONObject? = null
        var bestRank = Int.MAX_VALUE
        var bestIsM4a = false
        var bestAbr = 0.0
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            if (!isDirectHttpProtocol(f)) continue
            val vcodec = f.optString("vcodec").lowercase(Locale.ROOT)
            val acodec = f.optString("acodec").lowercase(Locale.ROOT)
            if (acodec.isBlank() || acodec == "none" || (vcodec.isNotBlank() && vcodec != "none")) continue
            val note = f.optString("format_note").lowercase(Locale.ROOT)
            val langPref = f.optInt("language_preference", 0)
            val isOriginal = "original" in note || langPref >= 10
            val isAutoDub = "dubbed" in note || "auto" in note || "doblaje" in note || langPref < 0
            val isDesc = "descriptive" in note || "audio description" in note
            val rank = when {
                isOriginal -> 0
                !isAutoDub && !isDesc -> 1
                isAutoDub -> 3
                isDesc -> 4
                else -> 2
            }
            val ext = f.optString("ext").lowercase(Locale.ROOT)
            val isM4a = ext == "m4a" || acodec.startsWith("mp4a")
            val abr = f.optDouble("abr", f.optDouble("tbr", 0.0))
            val better = when {
                best == null -> true
                rank != bestRank -> rank < bestRank
                isM4a != bestIsM4a -> isM4a
                else -> abr > bestAbr
            }
            if (better) {
                best = f
                bestRank = rank
                bestIsM4a = isM4a
                bestAbr = abr
            }
        }
        return best
    }

    private fun pickBestMuxed(formats: JSONArray): JSONObject? {
        var best: JSONObject? = null
        var bestIsMp4 = false
        var bestH = 0
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val u = f.optString("url")
            if (!u.startsWith("http")) continue
            val vcodec = f.optString("vcodec").lowercase(Locale.ROOT)
            val acodec = f.optString("acodec").lowercase(Locale.ROOT)
            if (vcodec == "none" || acodec == "none") continue
            val h = f.optInt("height", 0)
            if (h > 1080) continue
            val isMp4 = f.optString("ext").equals("mp4", ignoreCase = true) && !u.contains(".m3u8")
            val better = when {
                best == null -> true
                isMp4 != bestIsMp4 -> isMp4
                else -> h > bestH
            }
            if (better) {
                best = f
                bestIsMp4 = isMp4
                bestH = h
            }
        }
        return best
    }
}

/**
 * 100% embedded Android TV trailer player powered by yt-dlp (youtubedl-android) + Media3 ExoPlayer:
 * - Extracts direct streams locally on the TV Box (no external server, no WebView, no leaving OwnTV).
 * - Unified OwnTV HUD Dock with focusable accumulated seek bar, transport buttons, and transparent subtitles.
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
    val onAccent = stageAccent.onAccent
    val playPauseFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }
    val hiddenCatchFocus = remember { FocusRequester() }

    val safeId = remember(videoKey) { videoKey.replace(Regex("""[^A-Za-z0-9_-]"""), "") }
    var retryTick by remember(safeId) { mutableIntStateOf(0) }
    var extracted by remember(safeId, retryTick) { mutableStateOf<ExtractedTrailer?>(null) }
    var resolving by remember(safeId, retryTick) { mutableStateOf(true) }
    var errorMessage by remember(safeId, retryTick) { mutableStateOf<String?>(null) }

    var exoPlayerRef by remember { mutableStateOf<ExoPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var hudVisible by remember { mutableStateOf(true) }
    var hudTick by remember { mutableIntStateOf(0) }
    var osdBadge by remember { mutableStateOf<Pair<OwnTVIcon, String>?>(null) }
    var osdTick by remember { mutableIntStateOf(0) }
    var activeCaptionIdx by remember(safeId) { mutableIntStateOf(-1) }
    var exited by remember { mutableStateOf(false) }

    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            onExit()
        }
    }

    // 1. Extract YouTube stream locally via embedded yt-dlp (youtubedl-android)
    LaunchedEffect(safeId, retryTick) {
        if (safeId.isBlank()) {
            exitOnce()
            return@LaunchedEffect
        }
        resolving = true
        errorMessage = null
        val res = YtDlpTrailerResolver.resolve(context, safeId)
        res.onSuccess { stream ->
            extracted = stream
            resolving = false
            tv.own.owntv.features.diagnostics.UserActionTracker.record(
                "TRL",
                "YTDLP_OK res=${stream.resolutionLabel} merged=${stream.audioUrl != null} hls=${stream.isHls} subs=${stream.captions.size}",
            )
        }.onFailure { err ->
            resolving = false
            val msg = err.message?.take(80) ?: err.javaClass.simpleName
            errorMessage = "No se pudo cargar el tráiler ($msg)."
            tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "YTDLP_ERR id=$safeId err=$msg")
        }
    }

    // 2. Build & manage Media3 ExoPlayer with exact HTTP headers from yt-dlp
    DisposableEffect(extracted) {
        val stream = extracted
        if (stream == null) {
            onDispose { }
        } else {
            val okFactory = OkHttpDataSource.Factory(trailerOkHttpClient).apply {
                val ua = stream.headers["User-Agent"] ?: stream.headers["user-agent"] ?: DEFAULT_TRAILER_UA
                setUserAgent(ua)
                val extraHeaders = stream.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
                if (extraHeaders.isNotEmpty()) setDefaultRequestProperties(extraHeaders)
            }
            val dsFactory = DataSource.Factory {
                ChunkedYouTubeDataSource(okFactory.createDataSource())
            }
            val msFactory = DefaultMediaSourceFactory(dsFactory)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    20_000, // minBufferMs
                    60_000, // maxBufferMs
                    4_000,  // bufferForPlaybackMs (smooth startup buffer)
                    5_000,  // bufferForPlaybackAfterRebufferMs
                )
                .build()
            val exo = ExoPlayer.Builder(context)
                .setMediaSourceFactory(msFactory)
                .setLoadControl(loadControl)
                .build()

            val subConfigs = stream.captions.map { cap ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(cap.url))
                    .setMimeType(cap.mimeType)
                    .setLanguage(cap.code)
                    .setLabel(cap.label)
                    .build()
            }
            val videoItemBuilder = MediaItem.Builder()
                .setUri(stream.videoUrl)
                .setSubtitleConfigurations(subConfigs)
            if (stream.isHls) videoItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            val videoSource = msFactory.createMediaSource(videoItemBuilder.build())

            val finalSource = if (stream.audioUrl != null) {
                val audioSource = msFactory.createMediaSource(MediaItem.fromUri(stream.audioUrl))
                MergingMediaSource(videoSource, audioSource)
            } else {
                videoSource
            }

            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()

            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> isBuffering = true
                        Player.STATE_READY -> {
                            isBuffering = false
                            val dur = exo.duration
                            if (dur > 0L && dur != C.TIME_UNSET) durationMs = dur
                        }
                        Player.STATE_ENDED -> exitOnce()
                        else -> Unit
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onPlayerError(error: PlaybackException) {
                    tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "EXO_ERR code=${error.errorCodeName}")
                    errorMessage = "Error al reproducir el tráiler (${error.errorCodeName})."
                }
            })

            exo.setMediaSource(finalSource)
            exo.playWhenReady = true
            exo.prepare()
            exoPlayerRef = exo

            onDispose {
                exoPlayerRef = null
                runCatching { exo.release() }
            }
        }
    }

    LaunchedEffect(exoPlayerRef) {
        val exo = exoPlayerRef ?: return@LaunchedEffect
        while (true) {
            val pos = exo.currentPosition
            val dur = exo.duration
            if (pos >= 0L) positionMs = pos
            if (dur > 0L && dur != C.TIME_UNSET) durationMs = dur
            delay(350L)
        }
    }

    LaunchedEffect(hudVisible, errorMessage) {
        if (errorMessage != null) return@LaunchedEffect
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

    fun togglePlay() {
        val exo = exoPlayerRef ?: return
        val nextPlay = !exo.isPlaying
        exo.playWhenReady = nextPlay
        isPlaying = nextPlay
        osdBadge = (if (nextPlay) OwnTVIcon.PLAY else OwnTVIcon.PAUSE) to (if (nextPlay) "Reproduciendo" else "En pausa")
        osdTick++
        hudVisible = true
        hudTick++
    }

    fun seekToMs(targetMs: Long) {
        val exo = exoPlayerRef ?: return
        val maxPos = if (durationMs > 1_000L) durationMs - 1_000L else Long.MAX_VALUE
        val clamped = targetMs.coerceIn(0L, maxPos)
        exo.setSeekParameters(if (clamped >= exo.currentPosition) SeekParameters.NEXT_SYNC else SeekParameters.PREVIOUS_SYNC)
        exo.seekTo(clamped)
        exo.setSeekParameters(SeekParameters.EXACT)
        positionMs = clamped
        hudVisible = true
        hudTick++
    }

    fun seekBySec(deltaSec: Int) {
        val exo = exoPlayerRef ?: return
        seekToMs(exo.currentPosition + deltaSec * 1_000L)
        osdBadge = (if (deltaSec < 0) OwnTVIcon.SEEK_BACK else OwnTVIcon.SEEK_FORWARD) to (if (deltaSec < 0) "${deltaSec}s" else "+${deltaSec}s")
        osdTick++
    }

    fun restart() {
        seekToMs(0L)
        exoPlayerRef?.playWhenReady = true
        osdBadge = OwnTVIcon.SKIP_PREVIOUS to "Inicio"
        osdTick++
    }

    val captions = extracted?.captions.orEmpty()
    fun cycleCaptions() {
        val exo = exoPlayerRef ?: return
        if (captions.isEmpty()) return
        val nextIdx = if (activeCaptionIdx + 1 >= captions.size) -1 else activeCaptionIdx + 1
        activeCaptionIdx = nextIdx
        if (nextIdx < 0) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            osdBadge = OwnTVIcon.SUBTITLE to "Subtítulos: Desactivados"
        } else {
            val track = captions[nextIdx]
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setPreferredTextLanguage(track.code)
                .build()
            osdBadge = OwnTVIcon.SUBTITLE to "Subtítulos: ${track.label}"
        }
        osdTick++
        hudVisible = true
        hudTick++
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
                    if (e.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_CAPTIONS && captions.isNotEmpty()) {
                        cycleCaptions()
                        return@onPreviewKeyEvent true
                    }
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
            val activeExo = exoPlayerRef
            if (activeExo != null && errorMessage == null) {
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
                            subtitleView?.apply {
                                setApplyEmbeddedStyles(false)
                                setStyle(
                                    CaptionStyleCompat(
                                        AndroidColor.WHITE,
                                        AndroidColor.TRANSPARENT,
                                        AndroidColor.TRANSPARENT,
                                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                        AndroidColor.BLACK,
                                        null,
                                    ),
                                )
                            }
                            player = activeExo
                        }
                    },
                    update = { view ->
                        if (view.player !== activeExo) view.player = activeExo
                    },
                )
            }

            if (!hudVisible && errorMessage == null) {
                Box(Modifier.size(1.dp).focusRequester(hiddenCatchFocus).focusable())
            }

            if ((resolving || isBuffering) && errorMessage == null) {
                Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                    OwnTVSpinner(sizeDp = 48)
                }
            }

            if ((hudVisible || !isPlaying) && errorMessage == null) {
                // Top title banner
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
                        extracted?.resolutionLabel?.takeIf { it.isNotBlank() }?.let { res ->
                            Text(
                                text = res,
                                style = stageText(14, 700),
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.mpx))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.mpx, vertical = 4.mpx),
                            )
                        }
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

                // Bottom unified OwnTV Dock with focusable accumulated SeekBar & transport buttons
                val hudFocusAccent = StageAccent(accent, onAccent, Color.White)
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
                        TrailerSeekBar(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            accent = accent,
                            focusRequester = seekBarFocus,
                            downTarget = playPauseFocus,
                            onSeekCommit = ::seekToMs,
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties { if (durationMs > 0L) up = seekBarFocus }
                                .focusGroup(),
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
                                onClick = { seekBySec(-10) },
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
                                onClick = { seekBySec(10) },
                            )

                            if (captions.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                val subLabel = if (activeCaptionIdx in captions.indices) {
                                    "Subs: ${captions[activeCaptionIdx].label}"
                                } else {
                                    "Subtítulos"
                                }
                                TrailerToolPill(
                                    icon = OwnTVIcon.SUBTITLE,
                                    label = subLabel,
                                    active = activeCaptionIdx >= 0,
                                    accent = accent,
                                    focusAccent = hudFocusAccent,
                                    onClick = ::cycleCaptions,
                                )
                            }
                        }
                    }
                }
            }

            errorMessage?.let { err ->
                StagePopup(
                    onDismiss = exitOnce,
                    title = title?.takeIf { it.isNotBlank() } ?: "Tráiler",
                    body = err,
                    buttons = {
                        StageButton(
                            text = "Reintentar",
                            onClick = { retryTick++ },
                            icon = OwnTVIcon.REFRESH,
                            tinted = true,
                        )
                        StageButton(
                            text = "Cerrar",
                            onClick = exitOnce,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun TrailerSeekBar(
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    focusRequester: FocusRequester,
    downTarget: FocusRequester,
    onSeekCommit: (Long) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var scrubTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(scrubTick) {
        if (scrubTick == 0) return@LaunchedEffect
        delay(260L)
        val target = scrubMs ?: return@LaunchedEffect
        onSeekCommit(target)
        delay(320L)
        if (scrubMs == target) scrubMs = null
    }

    val shownMs = scrubMs ?: positionMs
    val progress = if (durationMs > 0L) (shownMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = formatTrailerMs(shownMs),
            style = stageText(16, 700),
            color = if (focused) accent else Color.White.copy(alpha = 0.90f),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
                .focusRequester(focusRequester)
                .focusProperties { down = downTarget }
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || durationMs <= 0L) return@onKeyEvent false
                    val maxPos = (durationMs - 1_000L).coerceAtLeast(0L)
                    when (e.key) {
                        Key.DirectionLeft -> {
                            scrubMs = ((scrubMs ?: positionMs) - 10_000L).coerceIn(0L, maxPos)
                            scrubTick++
                            true
                        }
                        Key.DirectionRight -> {
                            scrubMs = ((scrubMs ?: positionMs) + 10_000L).coerceIn(0L, maxPos)
                            scrubTick++
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            val t = scrubMs
                            if (t != null) {
                                onSeekCommit(t)
                                scrubMs = null
                                true
                            } else false
                        }
                        else -> false
                    }
                }
                .focusable(interactionSource = interaction),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (focused) 8.dp else 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = if (focused) 0.34f else 0.20f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent),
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
            Box(contentAlignment = Alignment.TopEnd) {
                OwnTVIcon(icon, tint = if (active && !focused) accent else Color.White, modifier = Modifier.size(20.dp))
                if (active && !focused) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
            AnimatedVisibility(
                visible = focused,
                enter = expandHorizontally(ownTvTween(140)) + fadeIn(ownTvTween(140)),
                exit = shrinkHorizontally(ownTvTween(140)) + fadeOut(ownTvTween(140)),
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = label,
                        style = stageText(15.5f, 700),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (active) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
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
