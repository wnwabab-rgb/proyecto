package app.done.dynamic.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.icu.util.TimeZone as IcuTimeZone
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.focusProperties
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpeRequest
import org.schabi.newpipe.extractor.downloader.Response as NpeResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import app.done.dynamic.core.metadata.TrailerKeys
import app.done.dynamic.player.CircleButton
import app.done.dynamic.player.Dock
import app.done.dynamic.player.PlayerClock
import app.done.dynamic.player.PlayerHudStyle
import app.done.dynamic.player.PlayerStylePrefs
import app.done.dynamic.player.SeekBar
import app.done.dynamic.player.TimeCap
import app.done.dynamic.player.formatTime
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.theme.gradientWash
import app.done.dynamic.ui.theme.hudAccent
import app.done.dynamic.ui.theme.hudInk
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.dOneTween
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val TRAILER_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

internal data class HardwareTrailerStream(
    val videoUrl: String,
    val audioUrl: String?,
    val isHls: Boolean,
    val label: String,
    val qualityBadge: String,
    val useChunkedRange: Boolean = true,
)

private val trailerDirectHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

/**
 * Auto-detects the device's 2-letter ISO country code without permissions or hardcoded countries:
 * 1. ICU TimeZone region (e.g. `America/Argentina/Buenos_Aires` -> `AR`, `America/Mexico_City` -> `MX`).
 * 2. System Locale country (only valid 2-letter ISO codes, skipping `419` / empty).
 * 3. Safe fallback `US`.
 */
private fun detectDeviceCountryCode(): String {
    val tzRegion = runCatching {
        IcuTimeZone.getRegion(TimeZone.getDefault().id)
    }.getOrNull()?.trim()?.uppercase(Locale.ROOT)
    if (tzRegion != null && tzRegion.length == 2 && tzRegion.all { it in 'A'..'Z' } && tzRegion != "ZZ") {
        return tzRegion
    }
    val locCountry = Locale.getDefault().country.trim().uppercase(Locale.ROOT)
    if (locCountry.length == 2 && locCountry.all { it in 'A'..'Z' }) {
        return locCountry
    }
    return "US"
}

private fun detectDeviceLanguageCode(): String {
    val lang = Locale.getDefault().language.trim().lowercase(Locale.ROOT)
    return if (lang.length in 2..3 && lang.all { it in 'a'..'z' }) lang else "es"
}

private class OkHttpNewPipeDownloader(
    private val client: OkHttpClient,
    private val acceptLanguage: String,
) : Downloader() {
    override fun execute(request: NpeRequest): NpeResponse {
        val method = request.httpMethod()
        val url = request.url()
        val data = request.dataToSend()
        val body = when {
            data != null -> data.toRequestBody(null)
            method.equals("POST", ignoreCase = true) || method.equals("PUT", ignoreCase = true) ->
                ByteArray(0).toRequestBody(null)
            else -> null
        }
        val builder = Request.Builder()
            .method(method, body)
            .url(url)
            .header("User-Agent", TRAILER_USER_AGENT)
            .header("Accept-Language", acceptLanguage)

        var hasCookie = false
        for ((headerName, values) in request.headers()) {
            if (values.isEmpty()) continue
            if (headerName.equals("Cookie", ignoreCase = true)) hasCookie = true
            builder.removeHeader(headerName)
            for (v in values) {
                builder.addHeader(headerName, v)
            }
        }
        if (!hasCookie && (url.contains("youtube.com", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true))) {
            builder.header("Cookie", "SOCS=CAI")
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val bodyText = resp.body?.string()
            val latestUrl = resp.request.url.toString()
            return NpeResponse(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                bodyText,
                latestUrl,
            )
        }
    }
}

internal object NewPipeTrailerEngine {
    @Volatile private var initialized = false
    private val youtubeIdRegex = Regex("""(?:[?&]v=|youtu\.be/|shorts/|embed/)([A-Za-z0-9_-]{11})""")
    private val trailingYearRegex = Regex("""\s*[\(\[]\s*(?:19|20)\d{2}\s*[\)\]]\s*$""")
    private val bracketTagRegex = Regex("""\s*\[[^\]]{1,24}\]\s*""")

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                val lang = detectDeviceLanguageCode()
                val country = detectDeviceCountryCode()
                val acceptLang = "$lang-$country,$lang;q=0.9,en;q=0.8"
                NewPipe.init(
                    OkHttpNewPipeDownloader(trailerDirectHttp, acceptLang),
                    Localization(lang, country),
                    ContentCountry(country),
                )
                app.done.dynamic.features.diagnostics.UserActionTracker.record(
                    "TRL",
                    "NPE_INIT lang=$lang country=$country",
                )
                initialized = true
            }
        }
    }

    private fun parseHeight(resolution: String?): Int =
        Regex("\\d+").find(resolution.orEmpty())?.value?.toIntOrNull() ?: 0

    private fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return youtubeIdRegex.find(url)?.groupValues?.getOrNull(1)
    }

    private fun cleanTitleForSearch(raw: String?): String {
        val base = raw.orEmpty()
            .replace(bracketTagRegex, " ")
            .replace(trailingYearRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return base.take(72)
    }

    private fun isDubbedAudio(a: org.schabi.newpipe.extractor.stream.AudioStream): Boolean {
        val tt = a.audioTrackType?.name.orEmpty().uppercase(Locale.ROOT)
        val tn = a.audioTrackName.orEmpty().lowercase(Locale.ROOT)
        val tid = a.audioTrackId.orEmpty().lowercase(Locale.ROOT)
        return tt == "DUBBED" ||
            tt == "DESCRIPTIVE" ||
            "dub" in tn ||
            "doblaj" in tn ||
            "doblad" in tn ||
            "autodub" in tn ||
            "auto-dub" in tn ||
            "auto" in tn ||
            "ai" in tn ||
            "traduc" in tn ||
            "translat" in tn ||
            "descriptive" in tn ||
            "descriptiv" in tn ||
            ".10" in tid ||
            tid.endsWith(".2")
    }

    private fun resolveBlocking(
        videoId: String,
        maxHeight: Int = 1080,
        tagPrefix: String = "NPE",
    ): Pair<List<HardwareTrailerStream>, String?> {
        return try {
            ensureInit()
            val capHeight = if (maxHeight <= 720) 720 else 1080
            val watchUrl = "https://www.youtube.com/watch?v=$videoId"
            val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
            val list = ArrayList<HardwareTrailerStream>(5)

            // 1. Adaptive video-only (<=capHeight, prefer H.264 MP4 then VP9, skip AV1) + ORIGINAL audio track
            //    Strictly excludes dubbed / AI auto-dubbed tracks so trailers always play in original audio.
            val videoOnly = info.videoOnlyStreams.orEmpty().filter { it.isUrl && it.content.startsWith("http") }
            val avcBest = videoOnly
                .filter { v ->
                    val mime = v.format?.mimeType.orEmpty().lowercase(Locale.ROOT)
                    val codec = v.codec.orEmpty().lowercase(Locale.ROOT)
                    val h = parseHeight(v.resolution)
                    h in 1..capHeight && mime.startsWith("video/mp4") && (codec.isEmpty() || "avc" in codec || "h264" in codec)
                }
                .maxWithOrNull(compareBy<org.schabi.newpipe.extractor.stream.VideoStream> { parseHeight(it.resolution) }.thenBy { it.bitrate })
            val vp9Best = if (avcBest == null) {
                videoOnly
                    .filter { v ->
                        val h = parseHeight(v.resolution)
                        val codec = v.codec.orEmpty().lowercase(Locale.ROOT)
                        h in 1..capHeight && !codec.startsWith("av01")
                    }
                    .maxWithOrNull(compareBy<org.schabi.newpipe.extractor.stream.VideoStream> { parseHeight(it.resolution) }.thenBy { it.bitrate })
            } else null

            val audioStreams = info.audioStreams.orEmpty().filter { it.isUrl && it.content.startsWith("http") }
            val nonDubAudio = audioStreams.filterNot(::isDubbedAudio)
            val audioPool = nonDubAudio.ifEmpty { audioStreams }
            val bestAudio = audioPool
                .sortedWith(
                    compareBy<org.schabi.newpipe.extractor.stream.AudioStream> { a ->
                        val tt = a.audioTrackType?.name.orEmpty().uppercase(Locale.ROOT)
                        val tn = a.audioTrackName.orEmpty().lowercase(Locale.ROOT)
                        val tid = a.audioTrackId.orEmpty().lowercase(Locale.ROOT)
                        when {
                            tt == "ORIGINAL" || "original" in tn || tid.endsWith(".4") -> 0
                            tt.isEmpty() && tid.isEmpty() -> 1
                            else -> 2
                        }
                    }.thenBy { a ->
                        val mime = a.format?.mimeType.orEmpty().lowercase(Locale.ROOT)
                        if (mime.contains("mp4") || mime.contains("m4a")) 0 else 1
                    }.thenByDescending { it.averageBitrate },
                )
                .firstOrNull()

            val chosenVideo = avcBest ?: vp9Best
            if (chosenVideo != null && bestAudio != null) {
                val h = parseHeight(chosenVideo.resolution).takeIf { it > 0 } ?: capHeight
                list += HardwareTrailerStream(
                    videoUrl = chosenVideo.content,
                    audioUrl = bestAudio.content,
                    isHls = false,
                    label = "${tagPrefix}_${h}p_ORIG",
                    qualityBadge = "${h}p",
                    useChunkedRange = true,
                )
                list += HardwareTrailerStream(
                    videoUrl = chosenVideo.content,
                    audioUrl = bestAudio.content,
                    isHls = false,
                    label = "${tagPrefix}_${h}p_DIRECT",
                    qualityBadge = "${h}p",
                    useChunkedRange = false,
                )
            }

            // 2. HLS manifest fallback (used only when adaptive video+original audio is unavailable)
            val hls = info.hlsUrl?.trim()?.takeIf { it.startsWith("http") }
            if (hls != null) {
                list += HardwareTrailerStream(
                    videoUrl = hls,
                    audioUrl = null,
                    isHls = true,
                    label = "${tagPrefix}_HLS",
                    qualityBadge = "${capHeight}p",
                    useChunkedRange = false,
                )
            }

            // 3. Progressive muxed MP4 fallback (single URL with video+audio)
            val muxed = info.videoStreams.orEmpty()
                .filter { v ->
                    val h = parseHeight(v.resolution)
                    v.isUrl && v.content.startsWith("http") && h in 1..capHeight
                }
                .maxByOrNull { parseHeight(it.resolution) }
            if (muxed != null) {
                val h = parseHeight(muxed.resolution).takeIf { it > 0 } ?: 360
                list += HardwareTrailerStream(
                    videoUrl = muxed.content,
                    audioUrl = null,
                    isHls = false,
                    label = "${tagPrefix}_MUX_${h}p",
                    qualityBadge = "${h}p",
                    useChunkedRange = false,
                )
            }

            list.distinctBy { "${it.videoUrl}|${it.audioUrl}|${it.useChunkedRange}" } to null
        } catch (t: Throwable) {
            emptyList<HardwareTrailerStream>() to (t.javaClass.simpleName + ": " + (t.message ?: "").take(80))
        }
    }

    suspend fun resolve(videoId: String, maxHeight: Int = 1080): Pair<List<HardwareTrailerStream>, String?> = withContext(Dispatchers.IO) {
        resolveBlocking(videoId, maxHeight = maxHeight, tagPrefix = "NPE")
    }

    /** Resolves a YouTube Live (or video) URL from an M3U channel into a direct HLS/progressive stream URL. */
    suspend fun resolveYouTubeLiveStreamUrl(rawUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit()
            val info = StreamInfo.getInfo(ServiceList.YouTube, rawUrl.trim())
            val hls = info.hlsUrl?.trim()?.takeIf { it.startsWith("http") }
            if (hls != null) {
                app.done.dynamic.features.diagnostics.UserActionTracker.record("YT_LIVE", "OK_HLS")
                return@runCatching hls
            }
            val dash = info.dashMpdUrl?.trim()?.takeIf { it.startsWith("http") }
            if (dash != null) {
                app.done.dynamic.features.diagnostics.UserActionTracker.record("YT_LIVE", "OK_DASH")
                return@runCatching dash
            }
            val muxed = info.videoStreams.orEmpty()
                .filter { v ->
                    v.isUrl && v.content.startsWith("http") &&
                        parseHeight(v.resolution) in 1..1080
                }
                .maxWithOrNull(compareBy<org.schabi.newpipe.extractor.stream.VideoStream> { parseHeight(it.resolution) }.thenBy { it.bitrate })
            if (muxed != null) {
                app.done.dynamic.features.diagnostics.UserActionTracker.record("YT_LIVE", "OK_MUXED")
                return@runCatching muxed.content
            }
            app.done.dynamic.features.diagnostics.UserActionTracker.record("YT_LIVE", "EMPTY")
            null
        }.onFailure { err ->
            app.done.dynamic.features.diagnostics.UserActionTracker.record(
                "YT_LIVE",
                "ERR ${err.javaClass.simpleName}",
            )
        }.getOrNull()
    }

    /**
     * Automatic fallback for YouTube Kids / UNPLAYABLE trailer IDs:
     * 1) Searches YouTube first for a genuine Latin American Spanish trailer (excluding AI dubs,
     *    fandubs, concept trailers and Spain Spanish).
     * 2) Falls back to original-language official trailers if no playable LatAm stream is found.
     */
    suspend fun resolveAlternativeByTitle(
        rawTitle: String?,
        excludedIds: Set<String>,
        maxHeight: Int = 1080,
    ): Triple<List<HardwareTrailerStream>, String?, Int> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTitleForSearch(rawTitle)
        if (cleanTitle.length < 2) return@withContext Triple(emptyList(), null, 0)
        ensureInit()

        val titleTokens = cleanTitle.lowercase(Locale.ROOT)
            .split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.length >= 3 }
        val aiWordRegex = Regex("""\b(?:ia|ai)\b""")
        val attemptedIds = excludedIds.toMutableSet()
        var totalTried = 0

        fun collectCandidates(
            queries: List<String>,
            preferLatam: Boolean,
            maxCandidates: Int,
        ): List<String> {
            val scored = LinkedHashMap<String, Int>()
            for (q in queries) {
                if (scored.size >= maxCandidates) break
                val items = runCatching {
                    val qhFactory = ServiceList.YouTube.searchQHFactory
                    val qh = runCatching { qhFactory.fromQuery(q, listOf("videos"), "") }
                        .getOrElse { qhFactory.fromQuery(q) }
                    SearchInfo.getInfo(ServiceList.YouTube, qh).relatedItems.orEmpty()
                }.getOrDefault(emptyList())

                for (raw in items) {
                    val item = raw as? StreamInfoItem ?: continue
                    if (item.streamType != StreamType.VIDEO_STREAM) continue
                    val dur = item.duration
                    if (dur < 20L || dur > 360L) continue
                    val id = extractVideoId(item.url) ?: continue
                    if (id in attemptedIds || id in scored) continue

                    val nameLower = item.name.orEmpty().lowercase(Locale.ROOT)
                    val uploaderLower = item.uploaderName.orEmpty().lowercase(Locale.ROOT)
                    val isTrailerText = "trailer" in nameLower || "tráiler" in nameLower ||
                        "avance" in nameLower || "teaser" in nameLower
                    val isFakeOrAi = "fandub" in nameLower || "fan dub" in nameLower ||
                        "fan made" in nameLower || "fan-made" in nameLower ||
                        "concept" in nameLower || "concepto" in nameLower ||
                        "doblaje ia" in nameLower || "con ia" in nameLower ||
                        "ai dub" in nameLower || "autodub" in nameLower ||
                        "auto-dub" in nameLower || "parodia" in nameLower ||
                        "parody" in nameLower || aiWordRegex.containsMatchIn(nameLower)
                    if (isFakeOrAi) continue

                    val isBadText = "reaction" in nameLower || "reacción" in nameLower ||
                        "review" in nameLower || "reseña" in nameLower ||
                        "explained" in nameLower || "ending" in nameLower ||
                        "gameplay" in nameLower || "full episode" in nameLower ||
                        "episodio completo" in nameLower || "resumen" in nameLower
                    if (isBadText && !isTrailerText) continue

                    val matchedTokens = titleTokens.count { it in nameLower }
                    if (titleTokens.isNotEmpty() && matchedTokens == 0) continue

                    if (preferLatam) {
                        val isSpain = "castellano" in nameLower ||
                            "español españa" in nameLower ||
                            "espanol espana" in nameLower ||
                            "español de españa" in nameLower ||
                            "spain" in nameLower ||
                            "españa" in uploaderLower
                        if (isSpain) continue
                        val hasLatamMarker = "latino" in nameLower || "latam" in nameLower ||
                            "latinoam" in nameLower || "español" in nameLower ||
                            "espanol" in nameLower || "doblado" in nameLower ||
                            "latinoam" in uploaderLower || "latam" in uploaderLower ||
                            "méxico" in uploaderLower || "mexico" in uploaderLower ||
                            "hispanoam" in uploaderLower || "español" in uploaderLower
                        if (!hasLatamMarker) continue
                    }

                    var score = 0
                    if (isTrailerText) score += 50
                    if (preferLatam && ("latino" in nameLower || "latam" in nameLower || "latinoam" in uploaderLower || "latam" in uploaderLower)) {
                        score += 30
                    }
                    if ("official" in nameLower || "oficial" in nameLower) score += 15
                    if (dur in 45L..210L) score += 15
                    score += matchedTokens * 8
                    if ("kids" in uploaderLower || "jr" in uploaderLower) score -= 20
                    if ("trailers" in uploaderLower || "netflix" in uploaderLower ||
                        "disney" in uploaderLower || "warner" in uploaderLower ||
                        "universal" in uploaderLower || "sony" in uploaderLower ||
                        "paramount" in uploaderLower || "20th century" in uploaderLower ||
                        "lionsgate" in uploaderLower || "prime video" in uploaderLower ||
                        "cinépolis" in uploaderLower || "cinepolis" in uploaderLower ||
                        "sensacine" in uploaderLower || "ign" in uploaderLower ||
                        "rotten tomatoes" in uploaderLower
                    ) {
                        score += 12
                    }
                    scored[id] = score
                }
            }
            return scored.entries
                .sortedByDescending { it.value }
                .map { it.key }
                .take(maxCandidates)
        }

        // Phase 1: Latin American Spanish (native track only; resolveBlocking excludes AI/auto-dubs)
        val latamIds = collectCandidates(
            queries = listOf("$cleanTitle trailer español latino"),
            preferLatam = true,
            maxCandidates = 3,
        )
        app.done.dynamic.features.diagnostics.UserActionTracker.record(
            "TRL",
            "NPE_ALT_LAT_SEARCH title=${cleanTitle.take(36)} found=${latamIds.size}",
        )
        for (altId in latamIds) {
            attemptedIds += altId
            totalTried++
            val (streams, _) = resolveBlocking(altId, maxHeight = maxHeight, tagPrefix = "NPE_ALT_LAT")
            if (streams.isNotEmpty()) {
                return@withContext Triple(streams, altId, totalTried)
            }
        }

        // Phase 2: Original language fallback
        val origIds = collectCandidates(
            queries = listOf(
                "$cleanTitle trailer",
                "$cleanTitle official trailer",
            ),
            preferLatam = false,
            maxCandidates = 4,
        )
        app.done.dynamic.features.diagnostics.UserActionTracker.record(
            "TRL",
            "NPE_ALT_SEARCH title=${cleanTitle.take(36)} found=${origIds.size}",
        )
        for (altId in origIds) {
            attemptedIds += altId
            totalTried++
            val (streams, _) = resolveBlocking(altId, maxHeight = maxHeight, tagPrefix = "NPE_ALT")
            if (streams.isNotEmpty()) {
                return@withContext Triple(streams, altId, totalTried)
            }
        }
        Triple(emptyList(), null, totalTried)
    }
}

/**
 * Splits unbounded `googlevideo.com` adaptive requests into 5 MB HTTP Range chunks to prevent YouTube
 * throttling, while reading `Content-Range` total length so it stops cleanly at EOF without HTTP 416.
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
    private var knownTotalSize = C.LENGTH_UNSET.toLong()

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
            knownTotalSize = C.LENGTH_UNSET.toLong()
            return upstream.open(dataSpec)
        }
        chunkedActive = true
        rootSpec = dataSpec
        nextOffset = dataSpec.position
        totalRemaining = dataSpec.length
        knownTotalSize = C.LENGTH_UNSET.toLong()
        val openedLen = openNextChunk()
        if (openedLen == C.RESULT_END_OF_INPUT.toLong()) return 0L
        return if (totalRemaining != C.LENGTH_UNSET.toLong()) totalRemaining
        else if (knownTotalSize != C.LENGTH_UNSET.toLong()) (knownTotalSize - dataSpec.position).coerceAtLeast(0L)
        else C.LENGTH_UNSET.toLong()
    }

    private fun parseTotalSizeFromHeaders(): Long {
        val cr = upstream.responseHeaders.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value?.firstOrNull() ?: return C.LENGTH_UNSET.toLong()
        val slash = cr.lastIndexOf('/')
        if (slash < 0 || slash + 1 >= cr.length) return C.LENGTH_UNSET.toLong()
        return cr.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L } ?: C.LENGTH_UNSET.toLong()
    }

    private fun openNextChunk(): Long {
        val base = rootSpec ?: return C.LENGTH_UNSET.toLong()
        if (knownTotalSize != C.LENGTH_UNSET.toLong() && nextOffset >= knownTotalSize) {
            return C.RESULT_END_OF_INPUT.toLong()
        }
        val capByKnown = if (knownTotalSize != C.LENGTH_UNSET.toLong()) (knownTotalSize - nextOffset).coerceAtLeast(0L) else chunkSize
        val reqLen = if (totalRemaining != C.LENGTH_UNSET.toLong()) minOf(chunkSize, totalRemaining, capByKnown) else minOf(chunkSize, capByKnown)
        if (reqLen <= 0L) return C.RESULT_END_OF_INPUT.toLong()
        val sub = base.buildUpon().setPosition(nextOffset).setLength(reqLen).build()
        val opened = try {
            upstream.open(sub)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 416 && nextOffset > 0L) return C.RESULT_END_OF_INPUT.toLong()
            throw e
        }
        if (knownTotalSize == C.LENGTH_UNSET.toLong()) {
            val total = parseTotalSizeFromHeaders()
            if (total > 0L) {
                knownTotalSize = total
                if (totalRemaining == C.LENGTH_UNSET.toLong()) {
                    totalRemaining = (total - nextOffset).coerceAtLeast(0L)
                }
            }
        }
        chunkRemaining = if (opened == C.LENGTH_UNSET.toLong()) reqLen else opened
        return opened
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
        if (chunkRemaining > 0L || totalRemaining == 0L) return C.RESULT_END_OF_INPUT
        if (knownTotalSize != C.LENGTH_UNSET.toLong() && nextOffset >= knownTotalSize) return C.RESULT_END_OF_INPUT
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
        knownTotalSize = C.LENGTH_UNSET.toLong()
        upstream.close()
    }
}

/**
 * Optional manual launcher when the user explicitly taps "Abrir en YouTube" on an unavailable video.
 * Prefers SmartTube if installed, then YouTube TV / YouTube. Never called automatically.
 */
private fun openTrailerExternally(context: Context, videoId: String): String? {
    val uri = Uri.parse("https://www.youtube.com/watch?v=$videoId")
    val preferredPackages = listOf(
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.stable",
        "com.liskovsoft.smarttubetv.beta",
        "com.liskovsoft.videomanager",
        "com.google.android.youtube.tv",
        "com.google.android.youtube",
    )
    val pm = context.packageManager
    for (pkg in preferredPackages) {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(pm) != null) {
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return pkg
            }
        }
    }
    val generic = Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    if (generic.resolveActivity(pm) != null && runCatching { context.startActivity(generic) }.isSuccess) {
        return "generic"
    }
    return null
}

private fun friendlyTrailerError(reason: String): String = when {
    reason.contains("UNPLAYABLE", ignoreCase = true) ||
        reason.contains("ContentNotAvailableException", ignoreCase = true) ->
        "YouTube restringió este tráiler (contenido infantil o bloqueado)."
    reason.contains("403", ignoreCase = true) ->
        "YouTube rechazó el acceso directo al video (HTTP 403)."
    reason.contains("ReCaptcha", ignoreCase = true) || reason.contains("429", ignoreCase = true) ->
        "YouTube pidió verificación temporal. Probá nuevamente en unos minutos."
    else -> "No se pudo reproducir el tráiler ($reason)."
}

/**
 * Hardware-accelerated in-app YouTube trailer player powered by NewPipeExtractor + Media3 ExoPlayer
 * styled with OwnTV's native player HUD (Dock, SeekBar, TimeCap, PlayerClock, CircleButton):
 * - 100% native hardware decode (~630 MB RAM free on 2 GB TV boxes).
 * - Auto-detects device country/language for NewPipeExtractor.
 * - Automatic NewPipeExtractor SearchInfo fallback when a trailer ID is blocked (e.g. YouTube Kids).
 * - Clean D-pad TV navigation: Back exits directly (no redundant close button in the Dock).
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
    remember(context) {
        PlayerStylePrefs.init(context)
        app.done.dynamic.player.PlaybackUiPrefs.init(context)
    }
    val hudStyle by PlayerStylePrefs.playerStyle.collectAsStateWithLifecycle()
    val trailerMaxHeight by app.done.dynamic.player.PlaybackUiPrefs.trailerMaxHeight.collectAsStateWithLifecycle()

    val keyCatchFocus = remember { FocusRequester() }
    val playButtonFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }

    val candidateIds = remember(videoKey) {
        TrailerKeys.split(videoKey)
            .map { it.replace(Regex("[^A-Za-z0-9_-]"), "") }
            .filter { it.isNotBlank() }
            .distinct()
    }
    var candidateIdx by remember(videoKey) { mutableIntStateOf(0) }
    var retryTick by remember(videoKey) { mutableIntStateOf(0) }
    val activeId = candidateIds.getOrNull(candidateIdx).orEmpty()

    var hwCandidates by remember(activeId, retryTick) { mutableStateOf<List<HardwareTrailerStream>>(emptyList()) }
    var hwIdx by remember(activeId, retryTick) { mutableIntStateOf(0) }
    var resumePositionMs by remember(activeId, retryTick) { mutableLongStateOf(0L) }
    var altSearchAttempted by remember(videoKey, retryTick) { mutableStateOf(false) }
    var altSearchTick by remember(videoKey, retryTick) { mutableIntStateOf(0) }
    var lastFailureReason by remember(videoKey, retryTick) { mutableStateOf<String?>(null) }
    val hwStream = hwCandidates.getOrNull(hwIdx)

    var isBuffering by remember(activeId, retryTick) { mutableStateOf(true) }
    var errorMessage by remember(videoKey, retryTick) { mutableStateOf<String?>(null) }

    var exoRef by remember { mutableStateOf<ExoPlayer?>(null) }
    var exoPrepared by remember(activeId, retryTick, hwIdx) { mutableStateOf(false) }
    var exoPrebufferDone by remember(activeId, retryTick, hwIdx) { mutableStateOf(false) }
    var exoSurfaceBound by remember(activeId, retryTick, hwIdx) { mutableStateOf(false) }
    var trailerResizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var showTrailerParams by remember { mutableStateOf(false) }

    // OwnTV HUD visibility & live timeline state (only polled while HUD is visible -> 0 overhead during playback!)
    var showHud by remember { mutableStateOf(false) }
    var hudTick by remember { mutableIntStateOf(0) }
    var barPosMs by remember { mutableLongStateOf(0L) }
    var barBufMs by remember { mutableLongStateOf(0L) }
    var barDurMs by remember { mutableLongStateOf(0L) }
    var exoPaused by remember { mutableStateOf(false) }
    var exited by remember { mutableStateOf(false) }

    val exitOnce: () -> Unit = {
        if (!exited) {
            exited = true
            runCatching { exoRef?.pause() }
            onExit()
        }
    }

    fun handleTrailerFailure(reason: String) {
        if (candidateIdx + 1 < candidateIds.size) {
            candidateIdx++
            return
        }
        // Before giving up, automatically search YouTube for a non-Kids upload of this title's trailer
        if (!altSearchAttempted && !title.isNullOrBlank()) {
            altSearchAttempted = true
            lastFailureReason = reason
            isBuffering = true
            altSearchTick++
            return
        }
        isBuffering = false
        errorMessage = friendlyTrailerError(reason)
    }

    fun syncBarFromExo(exo: ExoPlayer) {
        val pos = exo.currentPosition
        val buf = exo.bufferedPosition
        val dur = exo.duration
        if (pos >= 0L) barPosMs = pos
        if (buf >= 0L) barBufMs = buf
        if (dur > 0L && dur != C.TIME_UNSET) barDurMs = dur
    }

    fun revealHud() {
        exoRef?.let(::syncBarFromExo)
        showHud = true
        hudTick++
    }

    fun togglePlay() {
        val exo = exoRef ?: return
        exoPrebufferDone = true
        val next = !exo.isPlaying
        exo.playWhenReady = next
        exoPaused = !next
        syncBarFromExo(exo)
        showHud = true
        hudTick++
    }

    fun seekToMs(targetRaw: Long) {
        val exo = exoRef ?: return
        exoPrebufferDone = true
        val dur = exo.duration.takeIf { it > 0L && it != C.TIME_UNSET }
        val target = if (dur != null) targetRaw.coerceIn(0L, (dur - 1_000L).coerceAtLeast(0L)) else targetRaw.coerceAtLeast(0L)
        exo.setSeekParameters(if (target >= exo.currentPosition) SeekParameters.NEXT_SYNC else SeekParameters.PREVIOUS_SYNC)
        exo.seekTo(target)
        exo.setSeekParameters(SeekParameters.EXACT)
        barPosMs = target
        if (dur != null) barDurMs = dur
        showHud = true
        hudTick++
    }

    fun seekByMs(deltaMs: Long) {
        val exo = exoRef ?: return
        seekToMs(exo.currentPosition + deltaMs)
    }

    LaunchedEffect(activeId) {
        if (activeId.isBlank()) exitOnce()
    }

    // 1. Primary resolution via NewPipeExtractor
    LaunchedEffect(activeId, retryTick, trailerMaxHeight) {
        if (activeId.isBlank()) return@LaunchedEffect
        hwCandidates = emptyList()
        hwIdx = 0
        resumePositionMs = 0L
        isBuffering = true
        errorMessage = null
        val (list, err) = NewPipeTrailerEngine.resolve(activeId, maxHeight = trailerMaxHeight)
        if (list.isNotEmpty()) {
            app.done.dynamic.features.diagnostics.UserActionTracker.record(
                "TRL",
                "NPE_OK id=$activeId mode=${list.first().label} alts=${list.size}",
            )
            hwCandidates = list
        } else {
            app.done.dynamic.features.diagnostics.UserActionTracker.record(
                "TRL",
                "NPE_ERR id=$activeId err=${err ?: "EMPTY"}",
            )
            handleTrailerFailure(err ?: "sin flujos")
        }
    }

    // 1b. Automatic SearchInfo fallback when all primary IDs failed (e.g. Made for Kids UNPLAYABLE)
    LaunchedEffect(altSearchTick) {
        if (altSearchTick == 0) return@LaunchedEffect
        isBuffering = true
        val (altStreams, altId, tried) = NewPipeTrailerEngine.resolveAlternativeByTitle(
            rawTitle = title,
            excludedIds = candidateIds.toSet(),
            maxHeight = trailerMaxHeight,
        )
        if (altStreams.isNotEmpty() && altId != null) {
            app.done.dynamic.features.diagnostics.UserActionTracker.record(
                "TRL",
                "NPE_ALT_OK orig=$activeId alt=$altId mode=${altStreams.first().label} tried=$tried",
            )
            hwIdx = 0
            hwCandidates = altStreams
        } else {
            app.done.dynamic.features.diagnostics.UserActionTracker.record(
                "TRL",
                "NPE_ALT_NONE orig=$activeId tried=$tried",
            )
            isBuffering = false
            errorMessage = friendlyTrailerError(lastFailureReason ?: "UNPLAYABLE")
        }
    }

    // 2. Build hardware ExoPlayer paused — prepare() waits until PlayerView surface is attached!
    DisposableEffect(hwStream) {
        val stream = hwStream
        if (stream == null) {
            onDispose { }
        } else {
            val okFactory = OkHttpDataSource.Factory(trailerDirectHttp).setUserAgent(TRAILER_USER_AGENT)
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
                    val capW = if (trailerMaxHeight >= 1080) 1920 else 1280
                    val capH = if (trailerMaxHeight >= 1080) 1080 else 720
                    val capBitrate = if (trailerMaxHeight >= 1080) 8_000_000 else 3_500_000
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setMaxVideoSize(capW, capH)
                        .setMaxVideoBitrate(capBitrate)
                        .setPreferredAudioRoleFlags(C.ROLE_FLAG_MAIN)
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

            var enforcedOriginalAudio = false
            exo.addListener(object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    if (enforcedOriginalAudio || !stream.isHls) return
                    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    if (audioGroups.isEmpty()) return
                    fun isDubFormat(fmt: androidx.media3.common.Format): Boolean {
                        val lbl = fmt.label.orEmpty().lowercase(Locale.ROOT)
                        val id = fmt.id.orEmpty().lowercase(Locale.ROOT)
                        return (fmt.roleFlags and (C.ROLE_FLAG_DUB or C.ROLE_FLAG_DESCRIBES_VIDEO)) != 0 ||
                            "dub" in lbl || "doblaj" in lbl || "doblad" in lbl || "auto" in lbl || "ai" in lbl || ".10" in id
                    }
                    val selectedIsDub = audioGroups.any { g ->
                        (0 until g.length).any { idx -> g.isTrackSelected(idx) && isDubFormat(g.getTrackFormat(idx)) }
                    }
                    if (!selectedIsDub) return
                    var bestGroup: Tracks.Group? = null
                    var bestTrackIdx = -1
                    var bestScore = Int.MAX_VALUE
                    for (g in audioGroups) {
                        for (idx in 0 until g.length) {
                            if (!g.isTrackSupported(idx)) continue
                            val fmt = g.getTrackFormat(idx)
                            if (isDubFormat(fmt)) continue
                            val lbl = fmt.label.orEmpty().lowercase(Locale.ROOT)
                            val id = fmt.id.orEmpty().lowercase(Locale.ROOT)
                            val score = when {
                                "original" in lbl || id.endsWith(".4") -> 0
                                (fmt.roleFlags and C.ROLE_FLAG_MAIN) != 0 -> 1
                                else -> 2
                            }
                            if (score < bestScore) {
                                bestScore = score
                                bestGroup = g
                                bestTrackIdx = idx
                            }
                        }
                    }
                    if (bestGroup != null && bestTrackIdx >= 0) {
                        enforcedOriginalAudio = true
                        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(bestGroup.mediaTrackGroup, bestTrackIdx))
                            .build()
                    }
                }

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
                    var nextIdx = hwIdx + 1
                    // On HTTP 403 from YouTube's adaptive URL (*_ORIG), *_DIRECT hits the exact same
                    // rejected CDN URL without chunked range and fails with 403 again (~3.4s wasted).
                    // Jump straight to HLS when available.
                    if (httpCode == 403 && !stream.isHls && nextIdx + 1 < hwCandidates.size &&
                        hwCandidates[nextIdx].label.endsWith("_DIRECT")
                    ) {
                        nextIdx++
                    }
                    if (nextIdx < hwCandidates.size) {
                        val nextLabel = hwCandidates[nextIdx].label
                        app.done.dynamic.features.diagnostics.UserActionTracker.record(
                            "TRL",
                            "HW_RETRY id=$activeId mode=${stream.label} code=${error.errorCodeName} http=${httpCode ?: -1} -> $nextLabel",
                        )
                        isBuffering = true
                        hwIdx = nextIdx
                    } else {
                        app.done.dynamic.features.diagnostics.UserActionTracker.record(
                            "TRL",
                            "HW_EXO_ERR id=$activeId mode=${stream.label} code=${error.errorCodeName} http=${httpCode ?: -1}",
                        )
                        hwCandidates = emptyList()
                        handleTrailerFailure(httpCode?.let { "HTTP $it" } ?: error.errorCodeName)
                    }
                }
            })
            exo.setMediaSource(finalSrc)
            if (resumePositionMs > 1_000L) exo.seekTo(resumePositionMs)
            exo.playWhenReady = false
            exoRef = exo
            onDispose {
                exoRef = null
                runCatching { exo.release() }
            }
        }
    }

    // 3. Prepare ONLY once surface is bound, then hold paused until ~3.5s cushion is buffered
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

    // Auto-hide OwnTV HUD after 3.8s while playing; poll position ONLY while HUD is visible
    LaunchedEffect(showHud, hudTick, exoPaused) {
        if (!showHud) return@LaunchedEffect
        val deadline = if (exoPaused) Long.MAX_VALUE else android.os.SystemClock.elapsedRealtime() + 3_800L
        while (showHud && (exoPaused || android.os.SystemClock.elapsedRealtime() < deadline)) {
            exoRef?.let(::syncBarFromExo)
            delay(250L)
        }
        if (!exoPaused) showHud = false
    }

    // Focus routing between hidden key catcher and OwnTV Play/Pause CircleButton
    LaunchedEffect(showHud, errorMessage, retryTick) {
        if (errorMessage != null) return@LaunchedEffect
        delay(50L)
        if (showHud) {
            runCatching { playButtonFocus.requestFocus() }
        } else {
            runCatching { keyCatchFocus.requestFocus() }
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
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || errorMessage != null) return@onPreviewKeyEvent false
                    if (showHud) {
                        hudTick++
                        when (e.key) {
                            Key.MediaPlayPause, Key.Spacebar -> {
                                togglePlay()
                                true
                            }
                            Key.MediaRewind -> {
                                seekByMs(-10_000L)
                                true
                            }
                            Key.MediaFastForward -> {
                                seekByMs(10_000L)
                                true
                            }
                            else -> false
                        }
                    } else {
                        when (e.key) {
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> {
                                togglePlay()
                                true
                            }
                            Key.DirectionLeft, Key.MediaRewind -> {
                                seekByMs(-10_000L)
                                true
                            }
                            Key.DirectionRight, Key.MediaFastForward -> {
                                seekByMs(10_000L)
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown -> {
                                revealHud()
                                true
                            }
                            else -> false
                        }
                    }
                },
        ) {
            val activeExo = exoRef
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
                            player = activeExo
                            post { exoSurfaceBound = true }
                        }
                    },
                    update = { view ->
                        if (view.resizeMode != trailerResizeMode) {
                            view.resizeMode = trailerResizeMode
                        }
                        if (view.player !== activeExo) {
                            view.player = activeExo
                            view.post { exoSurfaceBound = true }
                        }
                    },
                )
            }

            if (errorMessage == null && !showHud) {
                Box(
                    Modifier
                        .size(2.dp)
                        .focusRequester(keyCatchFocus)
                        .focusable(),
                )
            }

            // OwnTV Native HUD Overlay (Top title header + Bottom Dock with SeekBar & CircleButtons — zero blur, no X button!)
            AnimatedVisibility(
                visible = showHud && errorMessage == null && activeExo != null,
                enter = fadeIn(dOneTween(140)),
                exit = fadeOut(dOneTween(200)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .align(Alignment.TopCenter)
                            .gradientWash(
                                vertical = true,
                                0.0f to Color.Black.copy(alpha = 0.78f),
                                0.6f to Color.Black.copy(alpha = 0.36f),
                                1.0f to Color.Transparent,
                            )
                            .padding(horizontal = 32.dp, vertical = 22.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(hudAccent.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "TRÁILER",
                                    style = stageText(14, 800),
                                    color = hudAccent,
                                )
                            }
                            Text(
                                text = title?.takeIf { it.isNotBlank() } ?: "Tráiler",
                                style = stageText(26, 800),
                                color = hudInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }

                    val dockContainerMod = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 18.dp)
                    val endsAtMs = if (barDurMs > 0L) {
                        System.currentTimeMillis() + (barDurMs - barPosMs).coerceAtLeast(0L)
                    } else null

                    Dock(modifier = dockContainerMod, style = hudStyle) {
                        if (barDurMs > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TimeCap(formatTime(barPosMs), Alignment.Start)
                                Spacer(Modifier.width(10.dp))
                                Box(Modifier.weight(1f)) {
                                    SeekBar(
                                        positionMs = barPosMs,
                                        durationMs = barDurMs,
                                        bufferedMs = barBufMs,
                                        stepMs = 10_000L,
                                        onSeek = { delta -> seekByMs(delta) },
                                        onSeekTo = { target -> seekToMs(target) },
                                        focusRequester = seekBarFocus,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                TimeCap(formatTime(barDurMs), Alignment.End)
                                Spacer(Modifier.width(14.dp))
                                PlayerClock(watchingMs = null, endsAtMs = endsAtMs)
                            }
                            Spacer(Modifier.height(12.dp))
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties {
                                    if (barDurMs > 0L) up = seekBarFocus
                                }
                                .focusGroup(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircleButton(
                                    icon = DOneIcon.SKIP_PREVIOUS,
                                    size = 44,
                                ) { seekToMs(0L) }
                                CircleButton(
                                    icon = DOneIcon.SEEK_BACK,
                                    size = 44,
                                ) { seekByMs(-10_000L) }
                                CircleButton(
                                    icon = if (exoPaused) DOneIcon.PLAY else DOneIcon.PAUSE,
                                    size = 50,
                                    primary = true,
                                    modifier = Modifier.focusRequester(playButtonFocus),
                                ) { togglePlay() }
                                CircleButton(
                                    icon = DOneIcon.SEEK_FORWARD,
                                    size = 44,
                                ) { seekByMs(10_000L) }
                            }
                            Spacer(Modifier.weight(1f))
                            app.done.dynamic.player.CtrlButton(
                                icon = DOneIcon.SETTINGS,
                                label = "Parámetros",
                                alwaysShowLabel = false,
                            ) { showTrailerParams = true }
                        }
                    }
                }
            }

            if (showTrailerParams) {
                val fmtLabel = when (trailerResizeMode) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Llenar"
                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Estirar"
                    else -> "Ajustar"
                }
                app.done.dynamic.ui.stage.StagePopup(
                    onDismiss = { showTrailerParams = false },
                    title = "Parámetros de reproducción",
                    eyebrow = null,
                    width = 580.dp,
                    transparent = true,
                ) {
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Formato",
                        value = fmtLabel,
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.ASPECT) },
                        onClick = {
                            trailerResizeMode = when (trailerResizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                    )
                }
            }

            val showTrailerSpinner by app.done.dynamic.player.PlaybackUiPrefs.showPlaybackSpinner.collectAsStateWithLifecycle()
            if (showTrailerSpinner && isBuffering && errorMessage == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    DOneSpinner(sizeDp = 44)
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
                            .widthIn(max = 820.mpx)
                            .clip(RoundedCornerShape(22.mpx))
                            .background(Color(0xF2121722))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.mpx))
                            .padding(32.mpx),
                    ) {
                        DOneIcon(DOneIcon.PLAY_CIRCLE, tint = accent, modifier = Modifier.size(48.mpx))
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
                                icon = DOneIcon.REFRESH,
                                tinted = true,
                                onClick = {
                                    candidateIdx = 0
                                    altSearchAttempted = false
                                    lastFailureReason = null
                                    errorMessage = null
                                    isBuffering = true
                                    retryTick++
                                },
                                modifier = Modifier.focusRequester(retryFocus),
                            )
                            if (activeId.isNotBlank()) {
                                StageButton(
                                    text = "Abrir en YouTube",
                                    icon = DOneIcon.EXTERNAL,
                                    onClick = {
                                        val launched = openTrailerExternally(context, activeId)
                                        if (launched != null) {
                                            app.done.dynamic.features.diagnostics.UserActionTracker.record(
                                                "TRL",
                                                "EXT_MANUAL id=$activeId pkg=$launched",
                                            )
                                            exitOnce()
                                        }
                                    },
                                )
                            }
                            StageButton(
                                text = "Salir",
                                icon = DOneIcon.CLOSE,
                                onClick = exitOnce,
                            )
                        }
                    }
                }
            }
        }
    }
}
