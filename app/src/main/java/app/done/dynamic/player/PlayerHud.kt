package app.done.dynamic.player

import app.done.dynamic.ui.theme.hudShade
import app.done.dynamic.ui.theme.hudInk
import app.done.dynamic.ui.theme.animationsOn
import coil3.compose.AsyncImage
import coil3.request.allowHardware
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import app.done.dynamic.ui.theme.hudAccent
import app.done.dynamic.ui.theme.DOneTheme
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.EpisodeEntity
import app.done.dynamic.core.i18n.HorizontalDirection
import app.done.dynamic.core.i18n.horizontalDirection
import app.done.dynamic.core.settings.PlayerDpadUpDownAction
import app.done.dynamic.core.settings.PlayerRemoteOptions
import app.done.dynamic.core.settings.RemoteShortcutAction
import app.done.dynamic.core.settings.RemoteShortcutPress
import app.done.dynamic.ui.components.LocalRemoteShortcuts
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.DOneSpinner
import app.done.dynamic.ui.components.displayText
import app.done.dynamic.ui.theme.gradientWash

@Composable
private fun PlaybackFailure.displayText(): String {
    androidx.compose.ui.platform.LocalConfiguration.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    return describe { id, args -> resources.getString(id, *args.toTypedArray()) }
}

internal const val DIRECT_TUNE_TIMEOUT_MS = 2_000L
private const val DIRECT_TUNE_FEEDBACK_MS = 1_500L
private const val DIRECT_TUNE_PLAYBACK_WAIT_MS = 8_000L
private const val MAX_DIRECT_TUNE_DIGITS = 5
private const val PLAYER_SHORTCUT_LONG_PRESS_MS = 600L
private val SKIP_PILL_BOTTOM = 165.dp
private const val TRACK_POLL_MS = 300L
private const val TRACK_POLL_TRIES = 20
private const val RECONNECT_NOTICE_AFTER_MS = 4_500L

internal enum class HudDialog {
    NONE, AUDIO_SUBS, AUDIO, SUBS, SPEED, ZOOM, QUALITY, VOLUME, JUMP_BACK, SLEEP_TIMER, SOURCES, VOD_SOURCES, STYLE, PARAMS, PROGRAM_INFO
}

class HudSources(
    val load: suspend () -> List<app.done.dynamic.core.live.ChannelVersion>,
    val playingId: Long,
    val onPick: (ChannelEntity) -> Unit,
)

private class Lookup(val start: app.done.dynamic.core.live.CatchupProgrammeStart?)

private sealed interface TuneOsd {
    data class Entry(val digits: String) : TuneOsd
    data class Tuned(val info: DirectTuneChannelInfo) : TuneOsd
    data class Message(val digits: String, val text: String) : TuneOsd
}

@Composable
fun PlayerHud(
    player: PlaybackEngine,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPip: (() -> Unit)? = null,
    onAudioMode: (() -> Unit)? = null,
    onMultiview: (() -> Unit)? = null,
    onRecordThis: (() -> Unit)? = null,
    recordingThis: Boolean = false,
    inert: Boolean = false,
    externalZapTick: Int = 0,
    onChannelUp: (() -> Unit)? = null,
    onChannelDown: (() -> Unit)? = null,
    onOpenChannelList: (() -> Unit)? = null,
    onOpenHistoryList: (() -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    onRewindLive: (() -> Unit)? = null,
    onForwardLive: (() -> Unit)? = null,
    onGoToLive: (() -> Unit)? = null,
    onScrubLive: ((Int) -> Unit)? = null,
    liveProgrammes: List<LiveProgramme> = emptyList(),
    liveGaps: () -> List<LongRange> = { emptyList() },
    jumpBackOptions: (() -> List<Int>)? = null,
    onJumpBack: ((Int) -> Unit)? = null,
    onOpenArchive: (suspend () -> Boolean)? = null,
    catchupOpensArchive: Boolean = false,
    onPreviousChannel: (() -> Unit)? = null,
    jumpBackWindowSec: (() -> Int)? = null,
    jumpBackProgrammeStart: (suspend () -> app.done.dynamic.core.live.CatchupProgrammeStart?)? = null,
    timeshiftOffsetSec: (() -> Int?)? = null,
    onTuneToNumber: (suspend (Int) -> DirectTuneResult)? = null,
    directTuneContextKey: Long = 0L,
    remoteOptions: PlayerRemoteOptions = PlayerRemoteOptions(),
    compatMode: Boolean? = null,
    onToggleCompatMode: (() -> Unit)? = null,
    vodOnExo: Boolean? = null,
    onToggleVodEngine: (() -> Unit)? = null,
    onSearchSubtitles: (() -> Unit)? = null,
    onSelectLocalSubtitle: (() -> Unit)? = null,
    onFindSubtitleInFolder: (() -> Unit)? = null,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    liveEpgCard: (@Composable () -> Unit)? = null,
    liveEpgNowNext: app.done.dynamic.core.live.EpgNowNext? = null,
    zapGuide: (@Composable () -> Unit)? = null,
    zapChannel: DirectTuneChannelInfo? = null,
    watchingWallMs: (() -> Long?)? = null,
    sleepProgrammeEndMs: (() -> Long?)? = null,
    liveLeftRightRewinds: Boolean = false,
    matchLine: (@Composable () -> Unit)? = null,
    onOtherChannels: (() -> Unit)? = null,
    otherChannelsCount: Int = 0,
    onToastOk: (() -> Unit)? = null,
    sources: HudSources? = null,
    recentChannels: List<ChannelEntity> = emptyList(),
    recentNowPlaying: Map<Long, String> = emptyMap(),
    recentProgrammes: Map<Long, app.done.dynamic.core.parser.XtEpgEntry> = emptyMap(),
    onSelectRecentChannel: ((ChannelEntity) -> Unit)? = null,
    nextEpisodeArtworkUrl: String? = null,
    nextEpisodeTitleOverride: String? = null,
    recommendedMovie: app.done.dynamic.core.database.entity.MovieEntity? = null,
    onPlayRecommendedMovie: ((app.done.dynamic.core.database.entity.MovieEntity) -> Unit)? = null,
    recommendedSeries: app.done.dynamic.core.database.entity.SeriesEntity? = null,
    onPlayRecommendedSeries: ((app.done.dynamic.core.database.entity.SeriesEntity) -> Unit)? = null,
    vodPlot: String? = null,
    vodArtworkUrl: String? = null,
    vodArtworkLandscape: Boolean = false,
    vodYear: Int? = null,
    vodRating: Double? = null,
    vodEpisodes: List<EpisodeEntity> = emptyList(),
    vodEpisodeProgress: Map<Long, Float> = emptyMap(),
    vodCompletedEpisodeIds: Set<Long> = emptySet(),
    currentEpisodeId: Long? = null,
    onSelectEpisode: ((EpisodeEntity) -> Unit)? = null,
    icyTitleOverride: String? = null,
    vodSources: List<app.done.dynamic.core.parser.OtvVideoVariant> = emptyList(),
    currentVodUrl: String? = null,
    onSelectVodSource: ((app.done.dynamic.core.parser.OtvVideoVariant) -> Unit)? = null,
    preferSdr: Boolean? = null,
    onTogglePreferSdr: (() -> Unit)? = null,
    forceRadioMode: Boolean = false,
    radioStations: List<ChannelEntity> = emptyList(),
    radioFavoriteIds: Set<Long> = emptySet(),
    onSelectRadioStation: ((ChannelEntity) -> Unit)? = null,
    skipTmdbId: Int? = null,
    skipSeason: Int? = null,
    skipEpisode: Int? = null,
) {
    val timeshiftOffset: () -> Int? = { timeshiftOffsetSec?.invoke() }
    val layoutDirection = LocalLayoutDirection.current
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val position = player.position.collectAsStateWithLifecycle()
    val duration by player.duration.collectAsStateWithLifecycle()
    val buffering by player.buffering.collectAsStateWithLifecycle()
    val error by player.error.collectAsStateWithLifecycle()
    val errorInfo by player.errorInfo.collectAsStateWithLifecycle()
    val providerBackOff by player.providerBackOff.collectAsStateWithLifecycle()
    val stalledSinceMs by player.stalledSinceMs.collectAsStateWithLifecycle()
    val nav by player.nav.collectAsStateWithLifecycle()
    val videoRes by player.videoRes.collectAsStateWithLifecycle()
    val streamChips by player.streamChips.collectAsStateWithLifecycle()
    val audioCount by player.audioCount.collectAsStateWithLifecycle()
    val audioDelayMs by player.audioDelayMs.collectAsStateWithLifecycle()
    val audioDelayRemembered by player.audioDelayRemembered.collectAsStateWithLifecycle()
    val subCount by player.subCount.collectAsStateWithLifecycle()
    val zoomMode by player.zoomMode.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    val audioOnlyMedia by player.audioOnlyMedia.collectAsStateWithLifecycle()
    val isRadioActive = forceRadioMode || audioOnlyMedia
    val isLive = player.isLiveContent || (zapChannel != null && !isRadioActive)
    val tuneNotFound = stringResource(R.string.player_channel_not_found)
    val multipleChannels = stringResource(R.string.player_multiple_channels)
    val tuneFailed = stringResource(R.string.player_tune_failed)

    val context = androidx.compose.ui.platform.LocalContext.current
    remember(context) { PlayerStylePrefs.init(context); PlaybackUiPrefs.init(context) }
    val rawHudStyle by PlayerStylePrefs.playerStyle.collectAsStateWithLifecycle()
    // Movies & Series always use one unified cinema player (never Live TV EPG styles)
    // Single unified transparent edge-to-edge player design across Live TV & VOD.
    val hudStyle = PlayerHudStyle.UNIFIED_BAR
    val liveBarPos by PlaybackUiPrefs.liveBarPosition.collectAsStateWithLifecycle()
    val showPlaybackSpinner by PlaybackUiPrefs.showPlaybackSpinner.collectAsStateWithLifecycle()
    val audioDecoderMode by PlaybackUiPrefs.audioDecoderMode.collectAsStateWithLifecycle()
    val isLiveTopBar = isLive && !isRadioActive && liveBarPos == LiveBarPosition.TOP
    val engineIcyTitle by player.icyTitle.collectAsStateWithLifecycle()
    val icyTitle = icyTitleOverride?.takeIf { it.isNotBlank() } ?: engineIcyTitle

    val nextUpTitle by player.nextUpTitle.collectAsStateWithLifecycle()
    val stopsAtItemEnd by player.stopsAtItemEnd.collectAsStateWithLifecycle()
    val sleepTimer = org.koin.compose.koinInject<SleepTimer>()
    val sleepLeft by sleepTimer.remainingMs.collectAsStateWithLifecycle()
    val sleepRunning = sleepLeft != null

    var dialog by remember { mutableStateOf(HudDialog.NONE) }
    var showRecentStrip by remember { mutableStateOf(false) }
    var showEpisodesStrip by remember { mutableStateOf(false) }
    val primaryFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val catchFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    val recentButtonFocus = remember { FocusRequester() }
    val recentStripFocus = remember { FocusRequester() }
    val episodesButtonFocus = remember { FocusRequester() }
    val episodesStripFocus = remember { FocusRequester() }
    var focusSeekOnShow by remember { mutableStateOf(false) }

    // v167: Omitir intro liviano via TheIntroDB; si no recibe OK en 8s se desmonta (0 GPU/VRAM).
    var rawIntroSegments by remember(skipTmdbId, skipSeason, skipEpisode) {
        mutableStateOf<List<app.done.dynamic.core.skip.RawSkipSegment>>(emptyList())
    }
    var dismissedIntroStarts by remember(skipTmdbId, skipSeason, skipEpisode) {
        mutableStateOf<Set<Long>>(emptySet())
    }
    LaunchedEffect(skipTmdbId, skipSeason, skipEpisode, isLive, isRadioActive) {
        if (isLive || isRadioActive || skipTmdbId == null || skipTmdbId <= 0) {
            rawIntroSegments = emptyList()
            return@LaunchedEffect
        }
        val s = skipSeason?.takeIf { it > 0 } ?: return@LaunchedEffect
        val ep = skipEpisode?.takeIf { it > 0 } ?: return@LaunchedEffect
        rawIntroSegments = SkipIntroFetcher.fetchEpisodeIntro(skipTmdbId, s, ep)
    }
    val normalizedIntros = remember(rawIntroSegments, duration) {
        if (rawIntroSegments.isEmpty() || duration <= 0L) emptyList()
        else app.done.dynamic.core.skip.SkipSegments
            .normalize(rawIntroSegments, duration)
            .filter { it.kind == app.done.dynamic.core.skip.SkipKind.INTRO }
    }
    val activeIntro by remember(normalizedIntros, isLive, isRadioActive, error) {
        derivedStateOf {
            if (isLive || isRadioActive || error != null || normalizedIntros.isEmpty()) null
            else {
                val pos = position.value
                normalizedIntros.firstOrNull { seg -> pos >= seg.startMs && pos < (seg.endMs - 1_500L) }
            }
        }
    }
    val visibleIntro = activeIntro?.takeIf { it.startMs !in dismissedIntroStarts }
    LaunchedEffect(visibleIntro?.startMs) {
        val seg = visibleIntro ?: return@LaunchedEffect
        delay(8_000L)
        dismissedIntroStarts = dismissedIntroStarts + seg.startMs
    }

    val endCardEnabled by PlaybackUiPrefs.endCardEnabled.collectAsStateWithLifecycle()
    val endCardSeconds by PlaybackUiPrefs.endCardSeconds.collectAsStateWithLifecycle()
    var autoNextDismissed by remember { mutableStateOf(false) }
    val itemIdentity = remember(currentEpisodeId, nextUpTitle, recommendedMovie?.id, recommendedSeries?.id, duration) {
        "${currentEpisodeId ?: -1L}|${nextUpTitle.orEmpty()}|${recommendedMovie?.id ?: -1L}|${recommendedSeries?.id ?: -1L}|$duration"
    }
    LaunchedEffect(itemIdentity) { autoNextDismissed = false }

    val remainingEndMs: () -> Long = {
        if (!isLive && duration > 0L) (duration - position.value).coerceAtLeast(0L) else Long.MAX_VALUE
    }
    val msToAdvance: () -> Long = { remainingEndMs() }
    val endWindowMs = (endCardSeconds.coerceIn(5, 30) * 1000L)
    val inEndWindow by remember(isLive, duration, endWindowMs) {
        derivedStateOf {
            !isLive && duration > 90_000L && position.value > 30_000L &&
                (duration - position.value) in 0L..endWindowMs
        }
    }
    val nextCardDue by remember(isLive, duration, inEndWindow) {
        derivedStateOf { !isLive && duration > 0L && inEndWindow }
    }
    val resolvedNextTitle = nextEpisodeTitleOverride?.takeIf { it.isNotBlank() } ?: nextUpTitle
    // TheIntroDB end-credits awareness: if TheIntroDB identified end credits running to the end of the file,
    // trigger the movie/series recommendation card right at credits start; if there is a post-credits scene
    // (SkipAction.SKIP_CREDITS active earlier in the film), SkipPill lets the user jump straight to it.
    val recCardDue = inEndWindow
    val canShowSeriesNext = !isLive && !isRadioActive && error == null && endCardEnabled &&
        nav.hasNext && resolvedNextTitle != null && !stopsAtItemEnd && nextCardDue && !autoNextDismissed
    val canShowMovieRec = !isLive && !isRadioActive && error == null && endCardEnabled &&
        !nav.hasNext && recommendedMovie != null && onPlayRecommendedMovie != null &&
        !stopsAtItemEnd && recCardDue && !autoNextDismissed
    val canShowSeriesRec = !isLive && !isRadioActive && error == null && endCardEnabled &&
        !nav.hasNext && !canShowMovieRec && recommendedSeries != null && onPlayRecommendedSeries != null &&
        !stopsAtItemEnd && recCardDue && !autoNextDismissed
    val showNextCard = canShowSeriesNext || canShowMovieRec || canShowSeriesRec
    val showNextNotice = false

    // Live countdown for the end card (auto-plays next episode or recommended movie/series when it reaches 0).
    var endCardCountdown by remember(showNextCard, itemIdentity, endCardSeconds) {
        mutableIntStateOf(endCardSeconds.coerceIn(5, 30))
    }
    LaunchedEffect(showNextCard, itemIdentity, endCardSeconds) {
        if (!showNextCard) return@LaunchedEffect
        var sec = endCardSeconds.coerceIn(5, 30)
        endCardCountdown = sec
        while (sec > 0) {
            delay(1_000L)
            sec--
            endCardCountdown = sec
        }
        if (!autoNextDismissed) {
            autoNextDismissed = true
            when {
                canShowSeriesNext -> player.next()
                canShowMovieRec && recommendedMovie != null -> onPlayRecommendedMovie?.invoke(recommendedMovie)
                canShowSeriesRec && recommendedSeries != null -> onPlayRecommendedSeries?.invoke(recommendedSeries)
            }
        }
    }

    // Live TV starts with only the clean info banner (no buttons); pressing OK reveals buttons.
    var controlsVisible by remember { mutableStateOf(!isLive || isRadioActive) }
    var showInfo by remember { mutableStateOf(false) }
    var wakeTick by remember { mutableIntStateOf(0) }
    // Sleek inline transport indicator shown right beside the VOD timeline (Play / Pause / -10s / +10s)
    var transportIndicator by remember { mutableStateOf<Pair<DOneIcon, String>?>(null) }
    var transportTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(transportTick) {
        if (transportTick > 0) {
            delay(1_800L)
            transportIndicator = null
        }
    }
    val forceShow = error != null || dialog != HudDialog.NONE
    val showSkipPill = visibleIntro != null && !controlsVisible && !showNextCard && dialog == HudDialog.NONE && !inert
    BackHandler(enabled = showSkipPill && !forceShow) {
        visibleIntro?.let { dismissedIntroStarts = dismissedIntroStarts + it.startMs }
    }
    BackHandler(enabled = showNextCard && !forceShow) {
        autoNextDismissed = true
        player.cancelAutoNext()
    }
    BackHandler(enabled = (showRecentStrip || showEpisodesStrip) && controlsVisible && !forceShow) {
        showRecentStrip = false
        showEpisodesStrip = false
        runCatching { primaryFocus.requestFocus() }
    }
    BackHandler(enabled = controlsVisible && !showRecentStrip && !showEpisodesStrip && !forceShow) {
        controlsVisible = false
    }

    val canZap = onChannelUp != null && onChannelDown != null
    val hudHostView = androidx.compose.ui.platform.LocalView.current
    var channelFlash by remember { mutableIntStateOf(if (isLive && !isRadioActive) 1 else 0) }
    var showFlash by remember { mutableStateOf(isLive && !isRadioActive) }
    LaunchedEffect(channelFlash) {
        if (channelFlash > 0) {
            showFlash = true
            hudHostView.requestLayout()
            hudHostView.invalidate()
            delay(3_500L)
            showFlash = false
        }
    }
    // Whenever the live channel changes (via CH+/CH- from HUD or shell safety net), show the slim EPG banner!
    val playerMetaNow by player.currentMeta.collectAsStateWithLifecycle()
    var lastFlashedChannelKey by remember { mutableStateOf<String?>(null) }
    val activeZapKey = remember(zapChannel?.number, zapChannel?.name, playerMetaNow.title) {
        val name = zapChannel?.name?.takeIf { it.isNotBlank() } ?: playerMetaNow.title?.takeIf { it.isNotBlank() }
        name?.let { "${zapChannel?.number ?: -1}|$it" }
    }
    LaunchedEffect(activeZapKey, isLive, isRadioActive) {
        if (activeZapKey == null) return@LaunchedEffect
        val prev = lastFlashedChannelKey
        lastFlashedChannelKey = activeZapKey
        if (isLive && !isRadioActive && (prev == null || prev != activeZapKey)) {
            controlsVisible = false
            showFlash = true
            channelFlash++
        }
    }
    LaunchedEffect(externalZapTick) {
        if (externalZapTick > 0 && isLive && !isRadioActive) {
            controlsVisible = false
            showFlash = true
            channelFlash++
        }
    }

    var engineMsg by remember { mutableStateOf<String?>(null) }
    var engineFlash by remember { mutableIntStateOf(0) }
    LaunchedEffect(engineFlash) { if (engineFlash > 0) { delay(1800); engineMsg = null } }


    // Simplified Decoder labels (Hardware / Software — never shows EXO or MPV)
    val decoderLabel: String? = when {
        onToggleCompatMode != null -> if (compatMode == true) PlayerStyleCopy.decoderSoftware else PlayerStyleCopy.decoderHardware
        onToggleVodEngine != null -> if (vodOnExo == true) PlayerStyleCopy.decoderHardware else PlayerStyleCopy.decoderSoftware
        else -> null
    }
    val onToggleDecoder: (() -> Unit)? = when {
        onToggleCompatMode != null -> ({
            engineMsg = if (compatMode == true) PlayerStyleCopy.decoderSwitchedHardware else PlayerStyleCopy.decoderSwitchedSoftware
            engineFlash++
            onToggleCompatMode()
        })
        onToggleVodEngine != null -> ({
            engineMsg = if (vodOnExo == true) PlayerStyleCopy.decoderSwitchedSoftware else PlayerStyleCopy.decoderSwitchedHardware
            engineFlash++
            onToggleVodEngine()
        })
        else -> null
    }

    var digitBuffer by remember { mutableStateOf("") }
    var submissionRequest by remember { mutableStateOf<Int?>(null) }
    var submissionTick by remember { mutableIntStateOf(0) }
    var lookupInFlight by remember { mutableStateOf(false) }
    var tuneOsd by remember { mutableStateOf<TuneOsd?>(null) }
    var tuneOsdTick by remember { mutableIntStateOf(0) }
    val digitsActive = digitBuffer.isNotEmpty()
    val heldDigitKeys = remember { mutableSetOf<Key>() }

    val cancelDirectTune: () -> Unit = {
        digitBuffer = ""
        submissionRequest = null
        tuneOsd = null
        heldDigitKeys.clear()
        submissionTick++
        tuneOsdTick++
    }

    val zap: (Int) -> Unit = { d ->
        cancelDirectTune()
        controlsVisible = false
        showFlash = true
        (if (d < 0) onChannelUp else onChannelDown)?.invoke()
        channelFlash++
        hudHostView.requestLayout()
        hudHostView.invalidate()
        app.done.dynamic.features.diagnostics.UserActionTracker.record(
            "ZAP_HUD",
            "d=$d live=$isLive radio=$isRadioActive inert=$inert err=${error != null} top=$isLiveTopBar ch=${zapChannel?.name ?: playerMetaNow.title ?: "-"}",
        )
    }

    LaunchedEffect(digitBuffer) {
        if (digitBuffer.isEmpty()) return@LaunchedEffect
        delay(DIRECT_TUNE_TIMEOUT_MS)
        val num = digitBuffer.toIntOrNull()
        digitBuffer = ""
        if (num != null) { submissionRequest = num; submissionTick++ }
        else tuneOsd = null
    }
    LaunchedEffect(submissionTick) {
        val num = submissionRequest ?: return@LaunchedEffect
        submissionRequest = null
        lookupInFlight = true
        val result = try {
            onTuneToNumber?.invoke(num)
        } finally {
            lookupInFlight = false
            heldDigitKeys.clear()
        }
        tuneOsd = when (result) {
            is DirectTuneResult.Found -> TuneOsd.Tuned(result.channel)
            is DirectTuneResult.NotFound -> TuneOsd.Message(num.toString(), tuneNotFound)
            is DirectTuneResult.Ambiguous -> TuneOsd.Message(num.toString(), multipleChannels)
            is DirectTuneResult.Failed -> TuneOsd.Message(num.toString(), tuneFailed)
            is DirectTuneResult.Cancelled -> null
            null -> null
        }
        if (tuneOsd != null) tuneOsdTick++
    }
    LaunchedEffect(tuneOsdTick) {
        when (val osd = tuneOsd) {
            is TuneOsd.Tuned -> {
                if (osd.info.restarted) {
                    withTimeoutOrNull(DIRECT_TUNE_PLAYBACK_WAIT_MS) {
                        snapshotFlow { isPlaying && !buffering && error == null }.first { !it }
                        snapshotFlow { (isPlaying && !buffering) || error != null }.first { it }
                    }
                }
                delay(DIRECT_TUNE_FEEDBACK_MS)
                tuneOsd = null
            }
            is TuneOsd.Message -> { delay(DIRECT_TUNE_FEEDBACK_MS); tuneOsd = null }
            is TuneOsd.Entry, null -> Unit
        }
    }
    LaunchedEffect(inert) { if (inert) cancelDirectTune() }
    LaunchedEffect(dialog) { if (dialog != HudDialog.NONE) cancelDirectTune() }
    LaunchedEffect(directTuneContextKey) {
        if (digitBuffer.isNotEmpty() || submissionRequest != null) {
            digitBuffer = ""
            submissionRequest = null
            heldDigitKeys.clear()
            submissionTick++
            if (tuneOsd is TuneOsd.Entry) tuneOsd = null
        }
    }
    BackHandler(enabled = digitsActive) { digitBuffer = ""; tuneOsd = null }

    val hudScope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(forceShow) { if (forceShow) controlsVisible = true }
    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) {
            showRecentStrip = false
            showEpisodesStrip = false
        }
    }
    LaunchedEffect(controlsVisible, player) { if (controlsVisible) player.refreshStreamChips() }
    DisposableEffect(showInfo, player) {
        if (showInfo) player.refreshStreamChips()
        player.setBitrateTrackingEnabled(showInfo)
        onDispose { player.setBitrateTrackingEnabled(false) }
    }
    LaunchedEffect(controlsVisible, wakeTick, forceShow, inert, showRecentStrip, showEpisodesStrip) {
        if (controlsVisible && !forceShow && !inert) {
            val timeout = if (showRecentStrip || showEpisodesStrip) 8_000L else 5_000L
            delay(timeout)
            controlsVisible = false
        }
    }
    LaunchedEffect(showRecentStrip) {
        if (showRecentStrip) {
            delay(40)
            runCatching { recentStripFocus.requestFocus() }
        }
    }
    LaunchedEffect(showEpisodesStrip) {
        if (showEpisodesStrip) {
            delay(40)
            runCatching { episodesStripFocus.requestFocus() }
        }
    }
    val skipPillTakesFocus = false
    LaunchedEffect(showNextCard) {
        if (showNextCard) {
            controlsVisible = false
            showRecentStrip = false
            showEpisodesStrip = false
        }
    }
    LaunchedEffect(controlsVisible, error, dialog, inert, showNextCard, skipPillTakesFocus) {
        if (dialog != HudDialog.NONE || inert) return@LaunchedEffect
        withFrameNanos { }
        if (showNextCard) {
            repeat(5) {
                if (runCatching { nextFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                delay(40)
            }
            return@LaunchedEffect
        }
        if (controlsVisible && !isRadioActive) {
            val toSeek = focusSeekOnShow
            focusSeekOnShow = false
            when {
                error != null -> runCatching { retryFocus.requestFocus() }
                toSeek -> runCatching { seekFocus.requestFocus() }.onFailure { runCatching { primaryFocus.requestFocus() } }
                else -> runCatching { primaryFocus.requestFocus() }
            }

        } else {
            if (!runCatching { catchFocus.requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { catchFocus.requestFocus() }
            }
        }
    }

    val remoteShortcuts = LocalRemoteShortcuts.current
    var shortcutKeyCode by remember { mutableIntStateOf(android.view.KeyEvent.KEYCODE_UNKNOWN) }
    var shortcutPressedAt by remember { mutableStateOf(0L) }
    val okPress = remember { PlayerOkPressTracker() }
    val dispatchPlayerShortcut: (RemoteShortcutAction) -> Unit = { action ->
        when (action) {
            RemoteShortcutAction.OPEN_SUBTITLE_CONTROLS -> { controlsVisible = true; dialog = HudDialog.SUBS }
            RemoteShortcutAction.OPEN_AUDIO_CONTROLS -> { controlsVisible = true; dialog = HudDialog.AUDIO }
            RemoteShortcutAction.OPEN_ASPECT_CONTROLS -> { controlsVisible = true; dialog = HudDialog.ZOOM }
            RemoteShortcutAction.TOGGLE_PLAYBACK_INFO -> showInfo = !showInfo
            else -> remoteShortcuts.dispatch(action)
        }
    }
    val openGuideAction: (() -> Unit)? = onOpenGuide

    Box(
        modifier = modifier.fillMaxSize()
            .onPreviewKeyEvent { e ->
            if (inert) return@onPreviewKeyEvent false
            if (showNextNotice && !inert && dialog == HudDialog.NONE) {
                if (e.type == KeyEventType.KeyDown) { autoNextDismissed = true; player.cancelAutoNext() }
                return@onPreviewKeyEvent true
            }
            if (onTuneToNumber != null && !inert && dialog == HudDialog.NONE) {
                val digit = keyToDigit(e.key)
                if (digit != null) {
                    if (e.type == KeyEventType.KeyUp) {
                        heldDigitKeys.remove(e.key)
                        return@onPreviewKeyEvent true
                    }
                    if (e.type == KeyEventType.KeyDown) {
                        if (lookupInFlight || !heldDigitKeys.add(e.key)) {
                            return@onPreviewKeyEvent true
                        }
                        val enteredDigits = digitBuffer + digit
                        tuneOsd = TuneOsd.Entry(enteredDigits)
                        tuneOsdTick++
                        if (enteredDigits.length == MAX_DIRECT_TUNE_DIGITS) {
                            digitBuffer = ""
                            submissionRequest = enteredDigits.toIntOrNull()
                            submissionTick++
                        } else {
                            digitBuffer = enteredDigits
                        }
                        return@onPreviewKeyEvent true
                    }
                }
                if (e.type == KeyEventType.KeyDown && !lookupInFlight && digitsActive &&
                    (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter)
                ) {
                    val num = digitBuffer.toIntOrNull()
                    digitBuffer = ""
                    if (num != null) { submissionRequest = num; submissionTick++ }
                    return@onPreviewKeyEvent true
                }
            }
            val kc = e.nativeKeyEvent.keyCode
            val isChUp = e.key == Key.ChannelUp || e.key == Key.PageUp ||
                kc == android.view.KeyEvent.KEYCODE_CHANNEL_UP || kc == android.view.KeyEvent.KEYCODE_PAGE_UP
            val isChDown = e.key == Key.ChannelDown || e.key == Key.PageDown ||
                kc == android.view.KeyEvent.KEYCODE_CHANNEL_DOWN || kc == android.view.KeyEvent.KEYCODE_PAGE_DOWN
            if (canZap && !inert && dialog == HudDialog.NONE && (isChUp || isChDown)) {
                if (e.type == KeyEventType.KeyDown) {
                    zap(zapDirection(up = isChUp, remoteOptions))
                }
                return@onPreviewKeyEvent true
            }
            if (remoteShortcuts.enabled && !inert && dialog == HudDialog.NONE && !digitsActive) {
                val keyCode = e.nativeKeyEvent.keyCode
                val keyBindings = remoteShortcuts.bindings.filter {
                    it.keyCode == keyCode &&
                        it.action != RemoteShortcutAction.PAGE_TOWARD_FIRST &&
                        it.action != RemoteShortcutAction.PAGE_TOWARD_LAST &&
                        it.action != RemoteShortcutAction.JUMP_TO_FIRST &&
                        it.action != RemoteShortcutAction.JUMP_TO_LAST
                }
                if (keyBindings.isNotEmpty()) {
                    when (e.type) {
                        KeyEventType.KeyDown -> {
                            if (shortcutKeyCode != keyCode) {
                                shortcutKeyCode = keyCode
                                shortcutPressedAt = e.nativeKeyEvent.eventTime
                            }
                            return@onPreviewKeyEvent true
                        }
                        KeyEventType.KeyUp -> if (shortcutKeyCode == keyCode) {
                            val heldLong = e.nativeKeyEvent.eventTime - shortcutPressedAt >= PLAYER_SHORTCUT_LONG_PRESS_MS
                            val binding = if (heldLong) {
                                keyBindings.firstOrNull { it.press == RemoteShortcutPress.LONG }
                                    ?: keyBindings.firstOrNull { it.press == RemoteShortcutPress.SHORT }
                            } else {
                                keyBindings.firstOrNull { it.press == RemoteShortcutPress.SHORT }
                            }
                            shortcutKeyCode = android.view.KeyEvent.KEYCODE_UNKNOWN
                            binding?.let { dispatchPlayerShortcut(it.action) }
                            return@onPreviewKeyEvent true
                        }
                    }
                }
            }
            // OK key with controls hidden:
            // - VOD (Movies/Series): toggles Play/Pause immediately and reveals the clean HUD
            // - Live TV: follows configured OK action (default opens the clean unified HUD)
            if (isPlayerOkKey(e.key) && e.type != KeyEventType.Unknown) {
                if (showSkipPill && visibleIntro != null) {
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                        val targetEnd = visibleIntro.endMs
                        dismissedIntroStarts = dismissedIntroStarts + visibleIntro.startMs
                        player.seekTo(targetEnd)
                    }
                    return@onPreviewKeyEvent true
                }
                if (!controlsVisible && !isLive && !showNextCard && !showSkipPill && !inert && dialog == HudDialog.NONE && !digitsActive && onToastOk == null) {
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                        val nextPlay = !isPlaying
                        player.togglePlayPause()
                        transportIndicator = (if (nextPlay) DOneIcon.PLAY else DOneIcon.PAUSE) to (if (nextPlay) "Play" else "Pausa")
                        transportTick++
                        controlsVisible = true
                        wakeTick++
                    }
                    return@onPreviewKeyEvent true
                }
                val okPlan = if (controlsVisible || showNextCard || showSkipPill || inert || dialog != HudDialog.NONE || digitsActive || onToastOk != null) null
                    else playerOkPlan(remoteOptions, PlayerOkTargets(channelList = onOpenChannelList != null, guide = isLive, programmeInfo = isLive))
                val ok = okPress.onKey(e.type == KeyEventType.KeyDown, e.nativeKeyEvent.repeatCount, e.nativeKeyEvent.eventTime, okPlan)
                if (ok is PlayerOkResult.Fire) when (ok.outcome) {
                    PlayerOkOutcome.SHOW_CONTROLS -> controlsVisible = true
                    PlayerOkOutcome.CHANNEL_LIST -> onOpenChannelList?.invoke()
                    PlayerOkOutcome.GUIDE -> openGuideAction?.invoke()
                    PlayerOkOutcome.PROGRAMME_INFO -> channelFlash++
                }
                if (ok != PlayerOkResult.Pass) return@onPreviewKeyEvent true
            }
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                canZap && e.key == Key.MediaNext -> { zap(1); true }
                canZap && e.key == Key.MediaPrevious -> { zap(-1); true }
                // Down from visible bottom bar opens Recent Channels (Live) or Episodes (Series)
                controlsVisible && error == null && dialog == HudDialog.NONE && e.key == Key.DirectionDown -> {
                    when {
                        isRadioActive && !showRecentStrip && radioStations.size > 1 && onSelectRadioStation != null -> {
                            showRecentStrip = true
                            wakeTick++
                            true
                        }
                        isLive && !showRecentStrip && recentChannels.isNotEmpty() && onSelectRecentChannel != null -> {
                            showRecentStrip = true
                            wakeTick++
                            true
                        }
                        !isLive && !showEpisodesStrip && vodEpisodes.size > 1 && onSelectEpisode != null -> {
                            showEpisodesStrip = true
                            wakeTick++
                            true
                        }
                        !isLive && !showEpisodesStrip -> {
                            wakeTick++
                            false
                        }
                        else -> { wakeTick++; false }
                    }
                }
                !controlsVisible && isLive && (e.key == Key.DirectionUp || e.key == Key.DirectionDown) -> {
                    val up = e.key == Key.DirectionUp
                    when (remoteOptions.dpadUpDown) {
                        PlayerDpadUpDownAction.ZAP -> { if (canZap) zap(zapDirection(up, remoteOptions)); canZap }
                        PlayerDpadUpDownAction.CONTROLS_AND_HISTORY -> {
                            if (up && recentChannels.isNotEmpty() && onSelectRecentChannel != null) {
                                controlsVisible = true
                                showRecentStrip = true
                            } else {
                                controlsVisible = true
                            }
                            true
                        }
                        PlayerDpadUpDownAction.DISABLED -> true
                    }
                }
                !controlsVisible && !showNextCard && !isLive && error == null && (e.key == Key.DirectionUp || e.key == Key.DirectionDown || e.key == Key.Menu) -> {
                    controlsVisible = true
                    true
                }
                isRadioActive && error == null && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight) -> {
                    if (onOpenChannelList != null) onOpenChannelList()
                    true
                }
                isRadioActive && error == null && (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.MediaPlayPause) -> {
                    player.togglePlayPause()
                    true
                }
                !controlsVisible && !showNextCard && !isRadioActive && error == null && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight) &&
                    (if (onScrubLive != null) liveLeftRightRewinds else !isLive && duration > 0L) -> {
                    val back = e.key == Key.DirectionLeft
                    if (onScrubLive != null) {
                        onScrubLive(if (back) LIVE_SCRUB_STEP_SEC else -LIVE_SCRUB_STEP_SEC)
                        focusSeekOnShow = true
                        controlsVisible = true
                    } else {
                        val step = player.seekStepMs.value
                        val sec = (step / 1000L).coerceAtLeast(1L)
                        player.seekBy(if (back) -step else step)
                        transportIndicator = (if (back) DOneIcon.REWIND else DOneIcon.FORWARD) to (if (back) "-${sec}s" else "+${sec}s")
                        transportTick++
                        controlsVisible = true
                        wakeTick++
                    }
                    true
                }
                // Media Play/Pause hardware remote key on VOD reveals the bottom player bar (never center popup)
                !isLive && !isRadioActive && error == null && (e.key == Key.MediaPlayPause || e.key == Key.MediaPlay || e.key == Key.MediaPause) -> {
                    val willPause = when (e.key) {
                        Key.MediaPause -> true
                        Key.MediaPlay -> false
                        else -> isPlaying
                    }
                    if ((e.key == Key.MediaPlayPause) || (willPause && isPlaying) || (!willPause && !isPlaying)) {
                        val nextPlay = !isPlaying
                        player.togglePlayPause()
                        transportIndicator = (if (nextPlay) DOneIcon.PLAY else DOneIcon.PAUSE) to (if (nextPlay) "Play" else "Pausa")
                        transportTick++
                    }
                    controlsVisible = true
                    wakeTick++
                    true
                }
                // Left (Start) = Quick Channel List; Right (End) = TV Guide (useful instead of history!)
                onOpenChannelList != null && !isRadioActive && !controlsVisible &&
                    e.key.horizontalDirection(layoutDirection) == HorizontalDirection.START -> { onOpenChannelList(); true }
                openGuideAction != null && isLive && !controlsVisible &&
                    e.key.horizontalDirection(layoutDirection) == HorizontalDirection.END -> { openGuideAction(); true }
                onToastOk != null && !controlsVisible &&
                    (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter) -> { onToastOk(); true }
                controlsVisible -> { wakeTick++; false }
                else -> false
            }
        },
    ) {
        if (!controlsVisible && !showNextCard) {
            Box(
                Modifier.fillMaxSize().focusRequester(catchFocus).focusable()
                    .onKeyEvent { e ->
                        val kc = e.nativeKeyEvent.keyCode
                        val isZapKey = e.key == Key.ChannelUp || e.key == Key.ChannelDown ||
                            e.key == Key.PageUp || e.key == Key.PageDown ||
                            kc == android.view.KeyEvent.KEYCODE_CHANNEL_UP || kc == android.view.KeyEvent.KEYCODE_CHANNEL_DOWN ||
                            kc == android.view.KeyEvent.KEYCODE_PAGE_UP || kc == android.view.KeyEvent.KEYCODE_PAGE_DOWN
                        if (e.type == KeyEventType.KeyDown && e.key != Key.Back && !isZapKey) {
                            controlsVisible = true; true
                        } else false
                    },
            )
        }

        if (showInfo) {
            StreamInfoOverlay(player, modifier = Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 20.dp))
        }

        // Direct-tune number entry card (top-left)
        val tuned = (tuneOsd as? TuneOsd.Tuned)?.info
        Column(
            modifier = Modifier.align(Alignment.TopStart).padding(start = 28.dp, top = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val osd = tuneOsd) {
                is TuneOsd.Entry -> ChannelNumberCard(osd.digits)
                is TuneOsd.Message -> ChannelNumberCard(osd.digits, error = osd.text)
                is TuneOsd.Tuned, null -> Unit
            }
        }


        val cleanChips = streamChips.ifEmpty { listOfNotNull(videoRes) }

        val showZapBannerNow = isLive && !isRadioActive && !inert && !controlsVisible && error == null && (tuned != null || showFlash)

        // Clean Radio Stage: ambient cover backdrop, large station/album art, equalizer & ICY track info.
        // Pressing Left or Right opens the station list drawer (just like Live TV channels).
        if (isRadioActive && error == null) {
            val radioMeta by player.currentMeta.collectAsStateWithLifecycle()
            val songCoverUrl by produceState<String?>(initialValue = null, icyTitle) {
                value = if (icyTitle.isNullOrBlank()) null else RadioSongArtworkResolver.resolve(icyTitle)
            }
            val parsedTrack = remember(icyTitle) { parseRadioIcyMetadata(icyTitle) }
            val ambientArt = songCoverUrl ?: radioMeta.logoUrl
            val curStationIdx = remember(radioStations, radioMeta.title) {
                radioStations.indexOfFirst { it.name.equals(radioMeta.title, ignoreCase = true) }
            }
            val hasMultiStations = radioStations.size > 1

            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 28.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    ) {
                        RadioEqualizerBars(active = isPlaying && !buffering)
                        Text(
                            text = buildString {
                                append(if (isPlaying) "RADIO EN VIVO" else "EN PAUSA")
                                if (hasMultiStations && curStationIdx >= 0) append("  ·  ${curStationIdx + 1} / ${radioStations.size}")
                            },
                            style = app.done.dynamic.ui.theme.stageText(15, 800),
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(256.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color(0xCC111624))
                            .border(2.dp, hudAccent.copy(alpha = 0.55f), RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val radioImgCtx = coil3.compose.LocalPlatformContext.current
                        val songCoverReq = remember(songCoverUrl, radioImgCtx) {
                            songCoverUrl?.takeIf { it.isNotBlank() }?.let { u ->
                                coil3.request.ImageRequest.Builder(radioImgCtx)
                                    .data(u)
                                    .size(320, 320)
                                    .precision(coil3.size.Precision.INEXACT)
                                    .allowHardware(true)
                                    .build()
                            }
                        }
                        val radioLogoReq = remember(radioMeta.logoUrl, radioImgCtx) {
                            radioMeta.logoUrl?.takeIf { it.isNotBlank() }?.let { u ->
                                coil3.request.ImageRequest.Builder(radioImgCtx)
                                    .data(u)
                                    .size(240, 240)
                                    .scale(coil3.size.Scale.FIT)
                                    .precision(coil3.size.Precision.INEXACT)
                                    .allowHardware(true)
                                    .build()
                            }
                        }
                        when {
                            songCoverReq != null -> AsyncImage(
                                model = songCoverReq,
                                contentDescription = icyTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            radioLogoReq != null -> AsyncImage(
                                model = radioLogoReq,
                                contentDescription = radioMeta.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                            )
                            else -> DOneIcon(DOneIcon.HEADPHONES, hudAccent, Modifier.size(92.dp))
                        }
                    }

                    Text(
                        text = radioMeta.title.orEmpty(),
                        style = app.done.dynamic.ui.theme.stageText(38, 800),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (parsedTrack != null) {
                        val (artist, song) = parsedTrack
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(hudAccent.copy(alpha = 0.20f))
                                .border(1.dp, hudAccent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 26.dp, vertical = 11.dp),
                        ) {
                            RadioEqualizerBars(active = isPlaying && !buffering)
                            Text(
                                text = if (artist != null) "$song  ·  $artist" else song,
                                style = app.done.dynamic.ui.theme.stageText(21, 700),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!controlsVisible) {
                        Text(
                            text = "◀ ▶ Emisoras  ·  OK Pausar / Reanudar  ·  Back Salir",
                            style = app.done.dynamic.ui.theme.stageText(15, 600),
                            color = Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        if (showZapBannerNow && dialog == HudDialog.NONE) {
            UnifiedZapBanner(
                player = player,
                zapChannel = tuned ?: zapChannel,
                chips = cleanChips,
                watchingWallMs = watchingWallMs?.invoke(),
                liveEpgCard = liveEpgCard,
                liveEpgNowNext = liveEpgNowNext,
                zapGuide = zapGuide,
                matchLine = matchLine,
                style = hudStyle,
                topDock = isLiveTopBar,
                modifier = Modifier.align(if (isLiveTopBar) Alignment.TopCenter else Alignment.BottomCenter),
            )
        }

        if (controlsVisible && dialog == HudDialog.NONE) {
            // Lightweight pre-rendered top gradient wash ONLY on VODs so poster & metadata read cleanly (zero GPU shader cost).
            if (!isLive && !isRadioActive) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(210.dp)
                        .gradientWash(
                            vertical = true,
                            0.0f to Color.Black.copy(alpha = 0.80f),
                            0.55f to Color.Black.copy(alpha = 0.42f),
                            1.0f to Color.Transparent,
                        ),
                )
                TopBar(
                    player = player,
                    isLive = isLive,
                    chips = cleanChips,
                    duration = duration,
                    onBack = onBack,
                    vodPlot = vodPlot,
                    vodArtworkUrl = vodArtworkUrl,
                    vodArtworkLandscape = vodArtworkLandscape,
                    vodYear = vodYear,
                    vodRating = vodRating,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }

            if (error == null) {
                BottomBar(
                    player = player,
                    nav = nav,
                    isPlaying = isPlaying,
                    isLive = isLive,
                    position = { position.value },
                    duration = duration,
                    audioCount = audioCount,
                    subCount = subCount,
                    zoomMode = zoomMode,
                    onRewindLive = onRewindLive,
                    onForwardLive = onForwardLive,
                    onScrubLive = onScrubLive,
                    timeshiftOffset = timeshiftOffset,
                    onGoToLive = onGoToLive,
                    onOpenJumpBack = if (onJumpBack != null || onOpenArchive != null) { { hudScope.launch { if (onOpenArchive?.invoke() != true) dialog = HudDialog.JUMP_BACK } } } else null,
                    primaryFocus = primaryFocus,
                    jumpBackIsArchive = catchupOpensArchive,
                    liveProgrammes = liveProgrammes,
                    liveGaps = liveGaps,
                    favorite = favorite,
                    onToggleFavorite = onToggleFavorite,
                    onPreviousChannel = onPreviousChannel,
                    onOpenChannelList = onOpenChannelList?.let { cb ->
                        {
                            showRecentStrip = false
                            controlsVisible = false
                            cb()
                        }
                    },
                    onOpenGuide = openGuideAction?.let { cb ->
                        {
                            showRecentStrip = false
                            controlsVisible = false
                            cb()
                        }
                    },
                    onOtherChannels = onOtherChannels,
                    otherChannelsCount = otherChannelsCount,
                    onOpenDialog = { dialog = it },
                    seekFocus = seekFocus,
                    seekUpFocus = null,
                    style = hudStyle,
                    chips = cleanChips,
                    watchingWallMs = watchingWallMs?.invoke(),
                    liveEpgCard = liveEpgCard,
                    liveEpgNowNext = liveEpgNowNext,
                    zapChannel = zapChannel,
                    matchLine = matchLine,
                    onCycleStyle = null,
                    recentChannels = recentChannels,
                    recentNowPlaying = recentNowPlaying,
                    recentProgrammes = recentProgrammes,
                    onSelectRecentChannel = onSelectRecentChannel?.let { cb ->
                        { ch ->
                            showRecentStrip = false
                            controlsVisible = false
                            cb(ch)
                        }
                    },
                    showRecentStrip = showRecentStrip,
                    onToggleRecentStrip = { showRecentStrip = !showRecentStrip; wakeTick++ },
                    onCloseRecentStrip = {
                        showRecentStrip = false
                        wakeTick++
                        hudScope.launch {
                            withFrameNanos { }
                            if (!runCatching { recentButtonFocus.requestFocus() }.getOrDefault(false)) {
                                runCatching { primaryFocus.requestFocus() }
                            }
                        }
                    },
                    recentButtonFocus = recentButtonFocus,
                    recentStripFocus = recentStripFocus,
                    vodEpisodes = vodEpisodes,
                    vodEpisodeProgress = vodEpisodeProgress,
                    vodCompletedEpisodeIds = vodCompletedEpisodeIds,
                    currentEpisodeId = currentEpisodeId,
                    onSelectEpisode = onSelectEpisode?.let { cb ->
                        { ep ->
                            showEpisodesStrip = false
                            controlsVisible = false
                            cb(ep)
                        }
                    },
                    showEpisodesStrip = showEpisodesStrip,
                    onToggleEpisodesStrip = { showEpisodesStrip = !showEpisodesStrip; wakeTick++ },
                    onCloseEpisodesStrip = {
                        showEpisodesStrip = false
                        wakeTick++
                        hudScope.launch {
                            withFrameNanos { }
                            if (!runCatching { episodesButtonFocus.requestFocus() }.getOrDefault(false)) {
                                runCatching { primaryFocus.requestFocus() }
                            }
                        }
                    },
                    episodesButtonFocus = episodesButtonFocus,
                    episodesStripFocus = episodesStripFocus,
                    vodSourcesCount = if (!isLive) vodSources.size else 0,
                    transportIndicator = transportIndicator,
                    isRadioMedia = isRadioActive,
                    radioStations = radioStations,
                    radioFavoriteIds = radioFavoriteIds,
                    onSelectRadioStation = onSelectRadioStation?.let { cb ->
                        { ch ->
                            showRecentStrip = false
                            controlsVisible = false
                            cb(ch)
                        }
                    },
                    onPrevRadioStation = onChannelUp,
                    onNextRadioStation = onChannelDown,
                    modifier = Modifier.align(if (isLiveTopBar) Alignment.TopCenter else Alignment.BottomCenter),
                )
            }
        }

        if (canShowSeriesNext) {
            NextEpisodeCard(
                seconds = { endCardCountdown },
                totalSeconds = endCardSeconds.coerceIn(5, 30),
                title = resolvedNextTitle ?: "",
                backdropUrl = nextEpisodeArtworkUrl,
                playFocus = nextFocus,
                onPlayNow = { autoNextDismissed = true; player.next() },
                onCancel = { autoNextDismissed = true; player.cancelAutoNext() },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 140.dp),
                atCredits = false,
            )
        } else if (canShowMovieRec && recommendedMovie != null) {
            val recSubtitle = remember(recommendedMovie.id) {
                val otvGenre = app.done.dynamic.core.parser.OtvMetadataStore
                    .findForItem(recommendedMovie.streamUrl, recommendedMovie.name, "movie")
                    ?.genre?.firstOrNull()?.takeIf { it.isNotBlank() }
                listOfNotNull(
                    recommendedMovie.year?.toString(),
                    otvGenre,
                    recommendedMovie.rating?.takeIf { it > 0.0 }?.let { "★ ${String.format(java.util.Locale.getDefault(), "%.1f", it)}" },
                ).joinToString(" · ").ifBlank { null }
            }
            RecommendedMovieEndCard(
                seconds = { endCardCountdown },
                totalSeconds = endCardSeconds.coerceIn(5, 30),
                title = recommendedMovie.name,
                subtitle = recSubtitle,
                posterUrl = recommendedMovie.posterUrl,
                playFocus = nextFocus,
                onPlayNow = { autoNextDismissed = true; onPlayRecommendedMovie?.invoke(recommendedMovie) },
                onCancel = { autoNextDismissed = true },
                eyebrowLabel = "PELÍCULA RECOMENDADA",
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 140.dp),
            )
        } else if (canShowSeriesRec && recommendedSeries != null) {
            val recSeriesSub = remember(recommendedSeries.id) {
                val otvGenre = app.done.dynamic.core.parser.OtvMetadataStore
                    .findByTitle("series", recommendedSeries.name)
                    ?.genre?.firstOrNull()?.takeIf { it.isNotBlank() }
                listOfNotNull(
                    recommendedSeries.year?.toString(),
                    otvGenre,
                    recommendedSeries.rating?.takeIf { it > 0.0 }?.let { "★ ${String.format(java.util.Locale.getDefault(), "%.1f", it)}" },
                ).joinToString(" · ").ifBlank { null }
            }
            RecommendedMovieEndCard(
                seconds = { endCardCountdown },
                totalSeconds = endCardSeconds.coerceIn(5, 30),
                title = recommendedSeries.name,
                subtitle = recSeriesSub,
                posterUrl = recommendedSeries.posterUrl,
                playFocus = nextFocus,
                onPlayNow = { autoNextDismissed = true; onPlayRecommendedSeries?.invoke(recommendedSeries) },
                onCancel = { autoNextDismissed = true },
                eyebrowLabel = "SERIE RECOMENDADA",
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 140.dp),
            )
        }
        if (showSkipPill && visibleIntro != null) {
            val pillShape = RoundedCornerShape(999.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = 54.dp)
                    .clip(pillShape)
                    .background(Color(0xE6000000), pillShape)
                    .border(2.dp, hudAccent, pillShape)
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            ) {
                DOneIcon(DOneIcon.SKIP_NEXT, tint = hudAccent, modifier = Modifier.size(20.dp))
                Text(
                    text = "Omitir intro",
                    style = app.done.dynamic.ui.theme.stageText(20, 700),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
        if (showNextNotice) {
            NextEpisodeNotice(
                title = nextUpTitle ?: "",
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 140.dp),
            )
        }


        engineMsg?.let { msg ->
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    msg,
                    style = app.done.dynamic.ui.theme.stageText(23, 600),
                    color = hudInk,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE00E1016))
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
        }

        when {
            error != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.player_playback_error), style = app.done.dynamic.ui.theme.stageText(38, 700), color = Color.White)
                Spacer(Modifier.height(8.dp))
                error?.let {
                    Text(it.displayText(), style = app.done.dynamic.ui.theme.stageText(24, 400), color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.75f))
                }
                errorInfo?.reason?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it.displayText(), style = app.done.dynamic.ui.theme.stageText(22, 400), color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(0.75f))
                }
                Spacer(Modifier.height(18.dp))
                if (false) {
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        app.done.dynamic.ui.stage.StageButton(
                            stringResource(R.string.common_retry),
                            onClick = { player.retry() },
                            modifier = Modifier.focusRequester(retryFocus),
                            icon = DOneIcon.PLAY,
                            tinted = true,
                        )
                        if (onToggleDecoder != null && decoderLabel != null) {
                            app.done.dynamic.ui.stage.StageButton(
                                "${PlayerStyleCopy.decoderLabel}: $decoderLabel",
                                onClick = { onToggleDecoder() },
                                icon = DOneIcon.SWAP,
                            )
                        }
                    }
                }
            }
            buffering -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                if (showPlaybackSpinner) {
                    DOneSpinner(sizeDp = 56)
                }
                val stalledSince = stalledSinceMs
                if (providerBackOff == null && stalledSince != null) {
                    val showNotice by produceState(false, stalledSince) {
                        delay(RECONNECT_NOTICE_AFTER_MS - (android.os.SystemClock.elapsedRealtime() - stalledSince))
                        value = true
                    }
                    if (showNotice) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xD910131C))
                                .border(1.dp, hudAccent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            DOneIcon(DOneIcon.REFRESH, tint = hudAccent, modifier = Modifier.size(18.dp))
                            Text(
                                stringResource(R.string.player_reconnecting),
                                style = app.done.dynamic.ui.theme.stageText(19, 600),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                providerBackOff?.let { wait ->
                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(
                            R.string.player_provider_retry_after,
                            wait.httpCode,
                            wait.message ?: stringResource(R.string.player_provider_busy),
                            wait.secondsLeft,
                        ),
                        style = app.done.dynamic.ui.theme.stageText(24, 400),
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(0.7f),
                    )
                }
            }
        }
    }

    when (dialog) {
        HudDialog.AUDIO_SUBS, HudDialog.AUDIO, HudDialog.SUBS -> {
            var audioTracks by remember { mutableStateOf(player.audioTracks()) }
            var subTracks by remember { mutableStateOf(player.textTracks()) }
            LaunchedEffect(Unit) {
                repeat(TRACK_POLL_TRIES) {
                    if (audioTracks.isNotEmpty() && subTracks.isNotEmpty()) return@LaunchedEffect
                    delay(TRACK_POLL_MS)
                    if (audioTracks.isEmpty()) audioTracks = player.audioTracks()
                    if (subTracks.isEmpty()) subTracks = player.textTracks()
                }
            }
            val subDelay by player.subDelayMs.collectAsStateWithLifecycle()
            AudioSubtitleDialog(
                audioTracks = audioTracks,
                subTracks = subTracks,
                initialFocusSubs = dialog == HudDialog.SUBS,
                onSelectAudio = { picked ->
                    app.done.dynamic.features.diagnostics.UserActionTracker.record("TRK", "AUDIO id=${picked.mpvId} lang=${picked.lang.orEmpty()} label=${picked.label}")
                    player.selectAudio(picked.mpvId)
                    audioTracks = audioTracks.map { t -> t.copy(selected = t.mpvId == picked.mpvId) }
                    hudScope.launch {
                        delay(260)
                        val latest = player.audioTracks()
                        if (latest.isNotEmpty()) {
                            val next = if (latest.any { it.selected }) latest
                            else latest.map { t -> t.copy(selected = t.mpvId == picked.mpvId) }
                            if (next != audioTracks) audioTracks = next
                        }
                    }
                },
                onSelectSub = { picked ->
                    app.done.dynamic.features.diagnostics.UserActionTracker.record("TRK", "SUB id=${picked.mpvId} lang=${picked.lang.orEmpty()} img=${picked.image} label=${picked.label}")
                    player.selectSubtitle(picked.mpvId)
                    subTracks = subTracks.map { t -> t.copy(selected = t.mpvId == picked.mpvId) }
                    hudScope.launch {
                        delay(260)
                        val latest = player.textTracks()
                        if (latest.isNotEmpty() && latest != subTracks) subTracks = latest
                    }
                },
                onSubOff = {
                    player.disableSubtitles()
                    subTracks = subTracks.map { t -> t.copy(selected = false) }
                },
                onDismiss = { dialog = HudDialog.NONE },
                audioDelayMs = if (player.audioDelayAvailable()) audioDelayMs else null,
                onAdjustAudioDelay = if (player.audioDelayAvailable()) ({ d -> player.adjustAudioDelay(d) }) else null,
                audioDelayRemembered = audioDelayRemembered,
                onToggleRememberAudioDelay = if (player.audioDelayAvailable()) ({ player.toggleRememberAudioDelay() }) else null,
                onSearchSubtitles = null,
                onSelectLocalSubtitle = null,
                onFindSubtitleInFolder = null,
                subDelayMs = subDelay,
                onAdjustSubDelay = if (player.subtitleTimingAvailable()) player::adjustSubtitleDelay else null,
                onResetSubDelay = player::resetSubtitleDelay,
            )
        }
        HudDialog.PARAMS -> {
            val heights by player.videoQualities.collectAsStateWithLifecycle()
            val pick by player.videoQualityPick.collectAsStateWithLifecycle()
            val qualityLabel = pick?.let { stringResource(R.string.settings_video_quality_lines, it) }
                ?: stringResource(R.string.settings_auto)
            PlayerParamsDialog(
                isLive = isLive,
                decoderLabel = decoderLabel,
                onToggleDecoder = onToggleDecoder,
                audioDecoderValue = audioDecoderMode.displayName,
                onCycleAudioDecoder = {
                    val next = audioDecoderMode.next()
                    PlaybackUiPrefs.setAudioDecoderMode(context, next)
                    engineMsg = "Audio: ${next.displayName}"
                    engineFlash++
                },
                preferSdrOn = preferSdr,
                onTogglePreferSdr = onTogglePreferSdr?.let { cb ->
                    {
                        cb()
                        engineMsg = if (preferSdr == true) "HDR → SDR: Desactivado" else "HDR → SDR: Activado"
                        engineFlash++
                    }
                },
                vodSourcesCount = if (!isLive) vodSources.size else 0,
                onOpenVodSources = if (!isLive && vodSources.size > 1 && onSelectVodSource != null) ({ dialog = HudDialog.VOD_SOURCES }) else null,
                hasQuality = heights.isNotEmpty(),
                qualityValue = qualityLabel,
                onOpenQuality = { dialog = HudDialog.QUALITY },
                speedValue = formatSpeed(speed),
                onOpenSpeed = { dialog = HudDialog.SPEED },
                zoomValue = stringResource(zoomMode.labelRes),
                onOpenZoom = { dialog = HudDialog.ZOOM },
                styleValue = hudStyle.shortLabel,
                onOpenStyle = { dialog = HudDialog.STYLE },
                barPositionValue = liveBarPos.displayName,
                onToggleBarPosition = {
                    val next = liveBarPos.next()
                    PlaybackUiPrefs.setLiveBarPosition(context, next)
                    engineMsg = "Barra TV: ${next.displayName}"
                    engineFlash++
                },
                hasSources = sources != null,
                onOpenSources = { dialog = HudDialog.SOURCES },
                sleepRunning = sleepRunning,
                onOpenSleepTimer = { dialog = HudDialog.SLEEP_TIMER },
                onPip = onPip,
                onAudioMode = onAudioMode,
                onMultiview = onMultiview,
                onRecordThis = onRecordThis,
                recordingThis = recordingThis,
                infoOn = showInfo,
                onToggleInfo = { showInfo = !showInfo },
                onDismiss = { dialog = HudDialog.NONE },
            )
        }
        HudDialog.SPEED -> SpeedDialog(current = speed, onSelect = { player.setSpeed(it); dialog = HudDialog.NONE }, onDismiss = { dialog = HudDialog.NONE })
        HudDialog.ZOOM -> ZoomDialog(current = zoomMode, onSelect = { player.setZoomModeByUser(it); dialog = HudDialog.NONE }, onDismiss = { dialog = HudDialog.NONE })
        HudDialog.QUALITY -> {
            val heights = remember { player.videoQualities.value }
            val pick by player.videoQualityPick.collectAsStateWithLifecycle()
            QualityDialog(heights, pick, onSelect = { player.selectVideoQuality(it); dialog = HudDialog.NONE }, onDismiss = { dialog = HudDialog.NONE })
        }
        HudDialog.PROGRAM_INFO -> {
            val curMeta by player.currentMeta.collectAsStateWithLifecycle()
            val fmtInfoTime = app.done.dynamic.ui.format.rememberSystemTimeFormatter()
            if (isLive) {
                val nowProg = liveEpgNowNext?.now
                val nextProg = liveEpgNowNext?.next
                val chTitle = zapChannel?.name?.takeIf { it.isNotBlank() }
                    ?: curMeta.title?.takeIf { it.isNotBlank() }
                    ?: "TV en vivo"
                val timeLine = nowProg?.let { p ->
                    val durMin = ((p.stopMs - p.startMs) / 60_000L).coerceAtLeast(1L)
                    val durTxt = if (durMin >= 60L) "${durMin / 60}h ${(durMin % 60).toString().padStart(2, '0')}m" else "${durMin}m"
                    "${fmtInfoTime(p.startMs)} - ${fmtInfoTime(p.stopMs)}  ·  $durTxt"
                }
                val catLine = liveEpgNowNext?.nowDetails?.categoryList?.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                val nextLine = nextProg?.let { p -> "${fmtInfoTime(p.startMs)}  ${p.title}" }
                ProgramInfoDialog(
                    isLive = true,
                    title = nowProg?.title ?: chTitle,
                    eyebrow = if (nowProg != null) chTitle else null,
                    timeLine = timeLine,
                    categoryLine = catLine,
                    description = nowProg?.description,
                    nextProgrammeLine = nextLine,
                    onDismiss = { dialog = HudDialog.NONE },
                )
            } else {
                val vodTitle = curMeta.title?.takeIf { it.isNotBlank() } ?: PlayerStyleCopy.infoDialogTitle
                val vodMetaLine = listOfNotNull(
                    vodYear?.toString(),
                    vodRating?.takeIf { it > 0.0 }?.let { "★ ${String.format(java.util.Locale.getDefault(), "%.1f", it)}" },
                    duration.takeIf { it >= 60_000L }?.let { ms ->
                        val mins = (ms / 60_000L).toInt()
                        if (mins >= 60) "${mins / 60}h ${(mins % 60).toString().padStart(2, '0')}m" else "${mins}m"
                    },
                ).joinToString("  ·  ").ifBlank { null }
                ProgramInfoDialog(
                    isLive = false,
                    title = vodTitle,
                    eyebrow = curMeta.subtitle?.takeIf { it.isNotBlank() },
                    timeLine = vodMetaLine,
                    categoryLine = null,
                    description = vodPlot,
                    nextProgrammeLine = null,
                    onDismiss = { dialog = HudDialog.NONE },
                )
            }
        }
        HudDialog.VOLUME -> VolumeDialog(player, onDismiss = { dialog = HudDialog.NONE })
        HudDialog.SOURCES -> sources?.let { s ->
            SourcesDialog(s, onDismiss = { dialog = HudDialog.NONE })
        } ?: run { dialog = HudDialog.NONE }
        HudDialog.VOD_SOURCES -> if (vodSources.size > 1 && onSelectVodSource != null) {
            VodSourcesDialog(
                variants = vodSources,
                currentUrl = currentVodUrl,
                onSelect = { v ->
                    dialog = HudDialog.NONE
                    onSelectVodSource(v)
                    engineMsg = v.name?.takeIf { it.isNotBlank() } ?: v.height?.let { "Fuente ${it}p" } ?: "Cambiando fuente…"
                    engineFlash++
                },
                onDismiss = { dialog = HudDialog.NONE },
            )
        } else {
            dialog = HudDialog.NONE
        }
        HudDialog.SLEEP_TIMER -> SleepTimerDialog(
            timer = sleepTimer,
            programmeEndMs = remember { sleepProgrammeEndMs?.invoke() },
            onDismiss = { dialog = HudDialog.NONE },
        )
        HudDialog.STYLE -> PlayerStyleDialog(
            current = hudStyle,
            onSelect = { picked ->
                PlayerStylePrefs.setPlayerStyle(context, picked)
                dialog = HudDialog.NONE
                engineMsg = picked.displayName
                engineFlash++
            },
            onDismiss = { dialog = HudDialog.NONE },
        )
        HudDialog.JUMP_BACK -> {
            val options = remember { jumpBackOptions?.invoke().orEmpty() }
            val windowSec = remember { jumpBackWindowSec?.invoke() ?: 0 }
            val programmeStart by produceState<Lookup?>(null) {
                value = Lookup(jumpBackProgrammeStart?.invoke())
            }
            val start = programmeStart?.start
            when {
                programmeStart == null -> Unit
                options.isEmpty() && start == null -> dialog = HudDialog.NONE
                else -> app.done.dynamic.features.live.CatchupJumpDialog(
                    title = stringResource(R.string.content_catchup_jump),
                    offsetsSec = options,
                    windowSec = windowSec,
                    programmeStart = start,
                    onPick = { dialog = HudDialog.NONE; onJumpBack?.invoke(it) },
                    onDismiss = { dialog = HudDialog.NONE },
                )
            }
        }
        HudDialog.NONE -> Unit
    }
}


@Composable
private fun RadioEqualizerBars(active: Boolean) {
    val heights = if (!active || !animationsOn) {
        listOf(0.45f, 0.75f, 0.55f, 0.85f)
    } else {
        val transition = rememberInfiniteTransition(label = "radioEq")
        listOf(
            transition.animateFloat(0.28f, 1.0f, infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse), label = "b0").value,
            transition.animateFloat(0.95f, 0.25f, infiniteRepeatable(tween(580, easing = LinearEasing), RepeatMode.Reverse), label = "b1").value,
            transition.animateFloat(0.35f, 0.92f, infiniteRepeatable(tween(410, easing = LinearEasing), RepeatMode.Reverse), label = "b2").value,
            transition.animateFloat(0.82f, 0.30f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "b3").value,
        )
    }
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(18.dp),
    ) {
        heights.forEach { frac ->
            Box(
                Modifier
                    .width(3.dp)
                    .height((18f * frac).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(hudAccent),
            )
        }
    }
}


internal fun parseRadioIcyMetadata(raw: String?): Pair<String?, String>? {
    val clean = raw?.trim()?.takeIf { it.length >= 3 } ?: return null
    val parts = clean.split(" - ", " – ", " — ", limit = 2).map { it.trim() }.filter { it.isNotEmpty() }
    return if (parts.size == 2) parts[0] to parts[1] else null to clean
}

internal object RadioSongArtworkResolver {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun resolve(rawTitle: String): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val key = rawTitle.trim().lowercase(java.util.Locale.ROOT)
        if (key.length < 3) return@withContext null
        cache[key]?.let { return@withContext it.ifEmpty { null } }
        val found = runCatching {
            val encoded = java.net.URLEncoder.encode(rawTitle.trim(), "UTF-8")
            val url = java.net.URL("https://itunes.apple.com/search?term=$encoded&entity=song&limit=1")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("User-Agent", "OwnTV/1.0")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val json = org.json.JSONObject(reader.readText())
                val arr = json.optJSONArray("results")
                val first = if (arr != null && arr.length() > 0) arr.optJSONObject(0) else null
                first?.optString("artworkUrl100", "")
                    ?.takeIf { it.isNotBlank() }
                    ?.replace("100x100bb", "600x600bb")
                    ?.replace("100x100", "600x600")
            }
        }.getOrNull()
        if (cache.size > 120) cache.clear()
        cache[key] = found.orEmpty()
        found
    }
}

internal object SkipIntroFetcher {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<app.done.dynamic.core.skip.RawSkipSegment>>()

    suspend fun fetchEpisodeIntro(
        tmdbId: Int,
        season: Int,
        episode: Int,
    ): List<app.done.dynamic.core.skip.RawSkipSegment> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val key = "$tmdbId:$season:$episode"
        cache[key]?.let { return@withContext it }
        val result = runCatching {
            val url = java.net.URL("https://api.theintrodb.org/v4/media?tmdb_id=$tmdbId&season=$season&episode=$episode")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 3_500
                readTimeout = 3_500
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "D-ONE/1.0")
            }
            try {
                if (conn.responseCode != 200) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                app.done.dynamic.core.skip.SkipSegments.parse(body)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
        if (cache.size > 40) cache.clear()
        cache[key] = result
        result
    }
}
