package app.done.dynamic.player

import coil3.request.allowHardware
import app.done.dynamic.ui.theme.hudAccent
import app.done.dynamic.ui.theme.hudInk
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.EpisodeEntity
import app.done.dynamic.core.epg.displayLogoUrl
import app.done.dynamic.core.live.ProviderTags
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.DOneTheme
import app.done.dynamic.ui.theme.animationsOn

// ---------------- Frameless PNG Channel Logo ----------------

@Composable
internal fun ChannelLogo(
    logoUrl: String?,
    title: String?,
    heightDp: Int = 58,
    modifier: Modifier = Modifier,
) {
    val maxWidthDp = (heightDp * 2.25f).toInt()
    Box(
        modifier = modifier
            .height(heightDp.dp)
            .widthIn(min = heightDp.dp, max = maxWidthDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        val cleanLogoModel = app.done.dynamic.ui.components.rememberCleanLogoModel(logoUrl)
        if (cleanLogoModel != null) {
            AsyncImage(
                model = cleanLogoModel,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxHeight().widthIn(max = maxWidthDp.dp),
            )
        } else {
            Text(
                (title ?: "?").take(4).uppercase(),
                style = app.done.dynamic.ui.theme.stageText(22, 800),
                color = hudAccent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

// ---------------- Clean Top Bar (VOD Info Banner or Back Only on Live) ----------------

@Composable
internal fun TopBar(
    player: PlaybackEngine,
    isLive: Boolean,
    chips: List<String>,
    duration: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    vodPlot: String? = null,
    vodArtworkUrl: String? = null,
    vodArtworkLandscape: Boolean = false,
    vodYear: Int? = null,
    vodRating: Double? = null,
) {
    if (isLive) {
        // Back is handled directly by the TV remote's Back button — keep the top edge clean.
        return
    }

    // VOD Info Banner (EPG-style header for Movies & Series: poster/episode backdrop + title + metadata + plot)
    val meta by player.currentMeta.collectAsStateWithLifecycle()
    val displayTitle = meta.title?.takeIf { it.isNotBlank() }
        ?: meta.episodeNumber?.let { stringResource(R.string.player_episode_number, it) }
        ?: ""
    val localizedSubtitle = meta.localizedSubtitle()
    val titleArt = meta.titleLogoUrl
    var titleArtFailed by remember(titleArt) { mutableStateOf(false) }
    val showTitleArt = titleArt != null && !titleArtFailed
    val isEpisode = meta.seasonNumber != null || meta.episodeNumber != null
    val res by player.videoRes.collectAsStateWithLifecycle()
    val ultraHdBadge = isUltraHd(res)
    val seasonEpisodeBadge = if (isEpisode) {
        buildString {
            meta.seasonNumber?.let { append("${PlayerStyleCopy.seasonShortPrefix}$it") }
            if (meta.seasonNumber != null && meta.episodeNumber != null) append(" · ")
            meta.episodeNumber?.let { append("${PlayerStyleCopy.episodeShortPrefix}$it") }
        }.takeIf { it.isNotBlank() }
    } else null

    val effectiveYear = meta.year?.takeIf { it.isNotBlank() } ?: vodYear?.toString()
    val effectiveRating = vodRating?.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.ROOT, "★ %.1f", it) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 22.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {

        if (!vodArtworkUrl.isNullOrBlank()) {
            val artMod = if (vodArtworkLandscape) {
                Modifier.height(92.dp).aspectRatio(16f / 9f)
            } else {
                Modifier.height(112.dp).aspectRatio(2f / 3f)
            }
            val artCtx = coil3.compose.LocalPlatformContext.current
            val artReq = remember(vodArtworkUrl, vodArtworkLandscape, artCtx) {
                coil3.request.ImageRequest.Builder(artCtx)
                    .data(vodArtworkUrl)
                    .size(if (vodArtworkLandscape) 320 else 180, if (vodArtworkLandscape) 180 else 270)
                    .precision(coil3.size.Precision.INEXACT)
                    .memoryCacheKey(if (vodArtworkLandscape) "ep_hw_320_$vodArtworkUrl" else "poster_hw_180_$vodArtworkUrl")
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = artReq,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = artMod
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, hudInk.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
            )
        }

        Column(Modifier.weight(1f)) {
            if (isEpisode && !localizedSubtitle.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        localizedSubtitle,
                        style = app.done.dynamic.ui.theme.stageText(20, 700),
                        color = hudAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    seasonEpisodeBadge?.let { tag ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(hudAccent.copy(alpha = 0.20f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(tag, style = app.done.dynamic.ui.theme.stageText(17, 800), color = hudAccent)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }

            if (showTitleArt && titleArt != null && !isEpisode) {
                app.done.dynamic.ui.stage.StageTitleArt(
                    url = titleArt,
                    contentDescription = displayTitle,
                    onFailed = { titleArtFailed = true },
                    modifier = Modifier.padding(bottom = 4.dp).widthIn(max = 380.dp).fillMaxWidth().height(58.dp),
                )
            } else {
                Text(
                    displayTitle,
                    style = app.done.dynamic.ui.theme.stageText(30, 800),
                    color = hudInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(5.dp))
            CleanBadgeStrip(
                isLive = false,
                year = effectiveYear,
                rating = effectiveRating,
                duration = duration,
                chips = chips,
                res = res,
                ultraHdBadge = ultraHdBadge,
            )

            vodPlot?.takeIf { it.isNotBlank() }?.let { plot ->
                Spacer(Modifier.height(6.dp))
                Text(
                    plot,
                    style = app.done.dynamic.ui.theme.stageText(19, 400),
                    color = hudInk.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(end = 16.dp),
                )
            }
        }
    }
}

/** Clean user-friendly quality/metadata pills — never displays technical engine codes (EXO/MPV). */
@Composable
private fun CleanBadgeStrip(
    isLive: Boolean,
    year: String?,
    rating: String?,
    duration: Long,
    chips: List<String>,
    res: String?,
    ultraHdBadge: Boolean,
) {
    val showBitrate by app.done.dynamic.player.PlaybackUiPrefs.showStreamBitrate.collectAsStateWithLifecycle()
    val cleanChips = remember(chips, showBitrate) {
        chips.mapNotNull { simplifyTechChip(it, showBitrate) }.distinct().take(5)
    }
    FlowRow(
        maxLines = 1,
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (ultraHdBadge) UltraHdBadge("4K")
        val durMin = (duration / 60000).toInt()
        val durFormatted = when {
            durMin <= 0 -> null
            durMin >= 60 -> {
                val h = durMin / 60
                val m = durMin % 60
                if (m > 0) "${h} h ${m} min" else "${h} h"
            }
            else -> stringResource(R.string.player_duration_minutes, durMin)
        }
        val parts = buildList {
            year?.takeIf { it.isNotBlank() }?.let { add(it) }
            rating?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (!isLive && durFormatted != null) add(durFormatted)
            addAll(if (ultraHdBadge) cleanChips.filterNot { it == "4K" || it == "UHD" } else cleanChips)
        }
        parts.forEach { label ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(hudInk.copy(alpha = 0.10f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    label,
                    style = app.done.dynamic.ui.theme.stageText(17, 700),
                    color = hudInk.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun simplifyTechChip(raw: String, showBitrate: Boolean): String? {
    val t = raw.trim()
    val u = t.uppercase()
    if (u.isEmpty() || u == "EXO" || u == "MPV" || u == "HW" || u == "SW" ||
        u.contains("HZ") || u.contains("FPS") || u == "16:9" || u == "4:3" ||
        u == "STEREO" || u == "MONO" || u == "5.1" || u == "7.1" || u.contains("ATMOS") ||
        u.startsWith("EAC3") || u.startsWith("AC3") || u.startsWith("DTS") ||
        u.startsWith("AAC") || u.startsWith("OPUS") || u.startsWith("TRUEHD") ||
        u.startsWith("MP2") || u.startsWith("MP3") || u.startsWith("PCM") || u.startsWith("FLAC")
    ) {
        return null
    }
    if (u.contains("MB/S") || u.contains("MBPS") || u.contains("KB/S") || u.contains("KBPS")) {
        if (!showBitrate) return null
        val num = Regex("""\d+(?:[.,]\d+)?""").find(t)?.value ?: return null
        return if (u.contains("KB")) "$num Kb/s" else "$num Mb/s"
    }
    return when {
        u.contains("2160") || u == "4K" || u == "UHD" -> "4K"
        u.contains("1080") || u == "FHD" -> "FHD"
        u.contains("720") || u == "HD" -> "HD"
        u.contains("480") || u.contains("576") || u == "SD" -> "SD"
        u.contains("DOLBY") || u == "DV" -> "Dolby Vision"
        u.contains("HDR") -> "HDR"
        else -> null
    }
}

@Composable
private fun UltraHdBadge(label: String) {
    Text(
        label,
        style = app.done.dynamic.ui.theme.stageText(17, 800),
        color = Color(0xFF1A1300),
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFFE2B23C))
            .padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

// ---------------- Unified Live Channel + EPG + Clock Header ----------------

/**
 * Detailed Live TV EPG header: Channel Logo + optional #Number (respects Settings) + Channel Name + Quality
 * on the left, detailed AHORA / DESPUÉS (`liveEpgCard`) in the center, and floating Clock on the right.
 * No extra bottom progress bar.
 */
@Composable
internal fun LiveEpgBannerContent(
    title: String,
    numberLabel: String?,
    logoUrl: String?,
    chips: List<String>,
    watchingWallMs: Long?,
    liveEpgCard: (@Composable () -> Unit)?,
    matchLine: (@Composable () -> Unit)?,
) {
    val cleanTitle = remember(title) { ProviderTags.parse(title).name.ifBlank { title } }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.widthIn(min = 148.dp, max = 216.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ChannelLogo(
                logoUrl = logoUrl,
                title = cleanTitle,
                heightDp = 48,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                numberLabel?.takeIf { it.isNotBlank() }?.let { num ->
                    Text(
                        num,
                        style = app.done.dynamic.ui.theme.stageText(19, 800),
                        color = hudAccent,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    cleanTitle,
                    style = app.done.dynamic.ui.theme.stageText(20, 800),
                    color = hudInk,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(),
                )
            }
            if (chips.isNotEmpty()) {
                CleanBadgeStrip(
                    isLive = true,
                    year = null,
                    rating = null,
                    duration = 0L,
                    chips = chips,
                    res = null,
                    ultraHdBadge = chips.any { it.contains("2160") || it.equals("4K", true) },
                )
            }
            matchLine?.invoke()
        }
        if (liveEpgCard != null) {
            Spacer(Modifier.width(18.dp))
            Box(Modifier.weight(1f)) {
                liveEpgCard()
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.width(14.dp))
        PlayerClock(watchingMs = watchingWallMs)
    }
}

/**
 * Zapping-only rounded floating EPG card (shown when changing channels without pressing OK):
 * displays Logo + Channel + detailed AHORA/DESPUÉS EPG + Clock, without buttons or bottom progress bar.
 */
@Composable
internal fun UnifiedZapBanner(
    player: PlaybackEngine,
    zapChannel: DirectTuneChannelInfo?,
    chips: List<String>,
    watchingWallMs: Long?,
    liveEpgCard: (@Composable () -> Unit)?,
    liveEpgNowNext: app.done.dynamic.core.live.EpgNowNext? = null,
    zapGuide: (@Composable () -> Unit)?,
    matchLine: (@Composable () -> Unit)?,
    style: PlayerHudStyle,
    topDock: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val meta by player.currentMeta.collectAsStateWithLifecycle()
    val title = zapChannel?.name?.takeIf { it.isNotBlank() } ?: meta.title.orEmpty()
    // Respect channel numbers setting strictly: zapChannel.number is already null when disabled in Settings.
    val numberLabel = zapChannel?.number?.let { "#$it" }
    val logoUrl = zapChannel?.logoUrl ?: meta.logoUrl

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 18.dp),
    ) {
        Dock(
            modifier = Modifier.fillMaxWidth(),
            style = PlayerHudStyle.UNIFIED_BAR,
        ) {
            LiveEpgBannerContent(
                title = title,
                numberLabel = numberLabel,
                logoUrl = logoUrl,
                chips = chips,
                watchingWallMs = watchingWallMs,
                liveEpgCard = liveEpgCard,
                matchLine = matchLine,
            )
        }
    }
}

/** Direct-tune digit entry card. */
@Composable
internal fun ChannelNumberCard(digits: String, modifier: Modifier = Modifier, error: String? = null) {
    val caretAlpha = if (!animationsOn) 1f else {
        val caret = rememberInfiniteTransition(label = "tuneCaret")
        val blink by caret.animateFloat(
            initialValue = 1f, targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Reverse),
            label = "tuneCaretAlpha",
        )
        blink
    }
    val countdown = remember { Animatable(0f) }
    val accent = hudAccent
    LaunchedEffect(digits, error) {
        if (error != null) { countdown.snapTo(0f); return@LaunchedEffect }
        countdown.snapTo(1f)
        countdown.animateTo(0f, tween(DIRECT_TUNE_TIMEOUT_MS.toInt(), easing = LinearEasing))
    }
    val track = hudInk.copy(alpha = 0.08f)
    Column(
        modifier
            .widthIn(min = 148.dp, max = 340.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE0101218))
            .border(1.dp, hudInk.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .drawWithContent {
                drawContent()
                val barHeight = 3.dp.toPx()
                val top = Offset(0f, size.height - barHeight)
                drawRect(track, topLeft = top, size = Size(size.width, barHeight))
                drawRect(accent, topLeft = top, size = Size(size.width * countdown.value, barHeight))
            }
            .padding(bottom = 3.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)) {
            Text(
                stringResource(R.string.player_channel_label),
                style = app.done.dynamic.ui.theme.stageText(19, 600), color = accent, fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    digits,
                    style = app.done.dynamic.ui.theme.stageText(42, 700), color = hudInk, fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                )
                if (error == null) {
                    Box(
                        Modifier.padding(start = 4.dp, bottom = 4.dp).width(3.dp).height(22.dp)
                            .clip(RoundedCornerShape(2.dp)).background(accent.copy(alpha = caretAlpha)),
                    )
                }
            }
            error?.let {
                Text(it, style = app.done.dynamic.ui.theme.stageText(21, 700), color = Color(0xFFFF8A80), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------- Bottom Bar (Unified / Separated / Cinema / Compact — NO center pause button!) ----------------

@Composable
internal fun BottomBar(
    player: PlaybackEngine,
    nav: NavState,
    isPlaying: Boolean,
    isLive: Boolean,
    position: () -> Long,
    duration: Long,
    audioCount: Int,
    subCount: Int,
    zoomMode: ZoomMode,
    onRewindLive: (() -> Unit)?,
    onForwardLive: (() -> Unit)?,
    onScrubLive: ((Int) -> Unit)?,
    timeshiftOffset: () -> Int?,
    onGoToLive: (() -> Unit)?,
    onOpenJumpBack: (() -> Unit)?,
    primaryFocus: FocusRequester,
    modifier: Modifier = Modifier,
    jumpBackIsArchive: Boolean = false,
    liveProgrammes: List<LiveProgramme> = emptyList(),
    liveGaps: () -> List<LongRange> = { emptyList() },
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onPreviousChannel: (() -> Unit)? = null,
    onOpenChannelList: (() -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    onOtherChannels: (() -> Unit)? = null,
    otherChannelsCount: Int = 0,
    onOpenDialog: (HudDialog) -> Unit,
    seekFocus: FocusRequester? = null,
    seekUpFocus: FocusRequester? = null,
    style: PlayerHudStyle = PlayerHudStyle.UNIFIED_BAR,
    chips: List<String> = emptyList(),
    watchingWallMs: Long? = null,
    liveEpgCard: (@Composable () -> Unit)? = null,
    liveEpgNowNext: app.done.dynamic.core.live.EpgNowNext? = null,
    zapChannel: DirectTuneChannelInfo? = null,
    matchLine: (@Composable () -> Unit)? = null,
    onCycleStyle: (() -> Unit)? = null,
    recentChannels: List<ChannelEntity> = emptyList(),
    recentNowPlaying: Map<Long, String> = emptyMap(),
    recentProgrammes: Map<Long, app.done.dynamic.core.parser.XtEpgEntry> = emptyMap(),
    onSelectRecentChannel: ((ChannelEntity) -> Unit)? = null,
    showRecentStrip: Boolean = false,
    onToggleRecentStrip: (() -> Unit)? = null,
    onCloseRecentStrip: (() -> Unit)? = null,
    recentButtonFocus: FocusRequester? = null,
    recentStripFocus: FocusRequester? = null,
    vodEpisodes: List<EpisodeEntity> = emptyList(),
    vodEpisodeProgress: Map<Long, Float> = emptyMap(),
    vodCompletedEpisodeIds: Set<Long> = emptySet(),
    currentEpisodeId: Long? = null,
    onSelectEpisode: ((EpisodeEntity) -> Unit)? = null,
    showEpisodesStrip: Boolean = false,
    onToggleEpisodesStrip: (() -> Unit)? = null,
    onCloseEpisodesStrip: (() -> Unit)? = null,
    episodesButtonFocus: FocusRequester? = null,
    episodesStripFocus: FocusRequester? = null,
    vodSourcesCount: Int = 0,
    transportIndicator: Pair<DOneIcon, String>? = null,
    isRadioMedia: Boolean = false,
    radioStations: List<ChannelEntity> = emptyList(),
    radioFavoriteIds: Set<Long> = emptySet(),
    onSelectRadioStation: ((ChannelEntity) -> Unit)? = null,
    onPrevRadioStation: (() -> Unit)? = null,
    onNextRadioStation: (() -> Unit)? = null,
) {
    val timeshiftOffsetSec = timeshiftOffset()
    val meta by player.currentMeta.collectAsStateWithLifecycle()
    val seekStep by player.seekStepMs.collectAsStateWithLifecycle()
    // v153: do NOT read position() here — avoids recomposing all VOD buttons on every playback tick.

    val hasRadioStrip = isRadioMedia && radioStations.size > 1 && onSelectRadioStation != null
    val hasRecent = hasRadioStrip || (isLive && recentChannels.isNotEmpty() && onSelectRecentChannel != null)
    val hasEpisodes = !isLive && vodEpisodes.size > 1 && onSelectEpisode != null
    val totalTracksBadge = (if (audioCount > 1) audioCount else 0) + subCount
    val compact = false
    val containerModifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 18.dp)

    val downTarget = when {
        showRecentStrip && recentStripFocus != null -> recentStripFocus
        showEpisodesStrip && episodesStripFocus != null -> episodesStripFocus
        else -> null
    }

    val liveTitle = zapChannel?.name?.takeIf { it.isNotBlank() } ?: meta.title.orEmpty()
    val liveNumLabel = zapChannel?.number?.let { "#$it" }
    val liveLogoUrl = zapChannel?.logoUrl ?: meta.logoUrl

    Column(
        modifier = containerModifier,
    ) {
        Dock(modifier = Modifier.fillMaxWidth(), style = PlayerHudStyle.UNIFIED_BAR) {
            val rowFocusMod = Modifier
                .focusProperties {
                    if (downTarget != null) down = downTarget
                    if (!isLive && duration > 0 && seekFocus != null) up = seekFocus
                }
                .focusGroup()

            if (isRadioMedia) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = rowFocusMod.fillMaxWidth(),
                ) {
                    if (onPrevRadioStation != null) {
                        CircleButton(DOneIcon.SKIP_PREVIOUS, size = 44) { onPrevRadioStation() }
                    }
                    CircleButton(
                        if (isPlaying) DOneIcon.PAUSE else DOneIcon.PLAY,
                        size = 50,
                        primary = true,
                        modifier = Modifier.focusRequester(primaryFocus),
                    ) { player.togglePlayPause() }
                    if (onNextRadioStation != null) {
                        CircleButton(DOneIcon.SKIP_NEXT, size = 44) { onNextRadioStation() }
                    }
                    if (hasRadioStrip && onToggleRecentStrip != null) {
                        Spacer(Modifier.width(8.dp))
                        CtrlButton(
                            DOneIcon.HEADPHONES,
                            active = showRecentStrip,
                            label = "Emisoras",
                            alwaysShowLabel = false,
                        ) { onToggleRecentStrip() }
                    }
                    Spacer(Modifier.weight(1f))
                    if (onToggleFavorite != null) {
                        CtrlButton(
                            DOneIcon.FAVORITE,
                            active = favorite,
                            activeTint = DOneTheme.colors.favorite,
                            label = stringResource(R.string.player_tool_favorite),
                            alwaysShowLabel = false,
                        ) { onToggleFavorite() }
                    }
                    CtrlButton(
                        DOneIcon.BEDTIME,
                        label = stringResource(R.string.player_sleep_timer),
                    ) { onOpenDialog(HudDialog.SLEEP_TIMER) }
                    CtrlButton(
                        DOneIcon.AUDIO,
                        label = stringResource(R.string.player_volume),
                    ) { onOpenDialog(HudDialog.VOLUME) }
                }
            } else if (isLive) {
                // Live TV unified rounded card on OK: detailed AHORA/DESPUÉS EPG + controls TOGETHER in ONE card!
                // No bottom progress bar, no Pause, no Previous Channel, Formato moved inside Parámetros.
                LiveEpgBannerContent(
                    title = liveTitle,
                    numberLabel = liveNumLabel,
                    logoUrl = liveLogoUrl,
                    chips = chips,
                    watchingWallMs = watchingWallMs,
                    liveEpgCard = liveEpgCard,
                    matchLine = matchLine,
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                Spacer(Modifier.height(10.dp))

                if (onScrubLive != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            LiveTimelineBar(
                                offsetSec = timeshiftOffsetSec ?: 0,
                                programmes = liveProgrammes,
                                liveEdgeMs = System.currentTimeMillis(),
                                onScrub = onScrubLive,
                                focusRequester = seekFocus,
                                gaps = liveGaps,
                            )
                        }
                        if (timeshiftOffsetSec != null && timeshiftOffsetSec > 1) {
                            Spacer(Modifier.width(12.dp))
                            LiveStateBadge(timeshiftOffsetSec)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = rowFocusMod.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (onGoToLive != null && onScrubLive != null) {
                            GoLivePill(enabled = (timeshiftOffsetSec ?: 0) > 1) { onGoToLive() }
                        }
                        if (onOpenChannelList != null) {
                            CtrlButton(
                                DOneIcon.EPG,
                                label = PlayerStyleCopy.channelsToolLabel,
                                alwaysShowLabel = false,
                                modifier = Modifier.focusRequester(primaryFocus),
                            ) { onOpenChannelList() }
                        }
                        CtrlButton(
                            DOneIcon.AUDIO,
                            badge = null,
                            label = PlayerStyleCopy.audioSubsToolLabel,
                            alwaysShowLabel = false,
                            modifier = if (onOpenChannelList == null) Modifier.focusRequester(primaryFocus) else Modifier,
                        ) { onOpenDialog(HudDialog.AUDIO_SUBS) }
                        if (hasRecent && onToggleRecentStrip != null) {
                            CtrlButton(
                                DOneIcon.HISTORY,
                                active = showRecentStrip,
                                label = PlayerStyleCopy.recentToolLabel,
                                modifier = if (recentButtonFocus != null) Modifier.focusRequester(recentButtonFocus) else Modifier,
                            ) { onToggleRecentStrip() }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CtrlButton(
                            DOneIcon.INFO,
                            label = PlayerStyleCopy.infoToolLabel,
                            alwaysShowLabel = false,
                        ) { onOpenDialog(HudDialog.PROGRAM_INFO) }
                        if (onToggleFavorite != null) {
                            CtrlButton(
                                DOneIcon.FAVORITE,
                                active = favorite,
                                activeTint = DOneTheme.colors.favorite,
                                label = stringResource(R.string.player_tool_favorite),
                            ) { onToggleFavorite() }
                        }
                        CtrlButton(
                            DOneIcon.SETTINGS,
                            label = PlayerStyleCopy.paramsToolLabel,
                            alwaysShowLabel = false,
                        ) { onOpenDialog(HudDialog.PARAMS) }
                    }
                }
            } else {
                // Unified 100% transparent VOD layout (Movies & Series)
                if (duration > 0) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            VodTimeline(player, position, duration, seekFocus, seekUpFocus)
                        }
                        Spacer(Modifier.width(16.dp))
                        PlayerClock(watchingMs = null, remainingMs = { (duration - position()).coerceAtLeast(0L) })
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        PlayerClock(watchingMs = null, endsAtMs = null)
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = rowFocusMod.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircleButton(
                            icon = DOneIcon.SKIP_PREVIOUS,
                            size = 44,
                        ) {
                            if (hasEpisodes && nav.hasPrev && position() <= 10_000L) {
                                player.previous()
                            } else {
                                player.seekTo(0L)
                            }
                        }
                        CircleButton(
                            icon = DOneIcon.SEEK_BACK,
                            size = 44,
                        ) { player.seekBy(-seekStep) }
                        CircleButton(
                            icon = if (isPlaying) DOneIcon.PAUSE else DOneIcon.PLAY,
                            size = 48,
                            primary = true,
                            modifier = Modifier.focusRequester(primaryFocus),
                        ) { player.togglePlayPause() }
                        CircleButton(
                            icon = DOneIcon.SEEK_FORWARD,
                            size = 44,
                        ) { player.seekBy(seekStep) }
                        if (nav.hasNext) {
                            CircleButton(
                                icon = DOneIcon.SKIP_NEXT,
                                size = 44,
                            ) { player.next() }
                        }
                        Spacer(Modifier.width(6.dp))
                        CtrlButton(
                            DOneIcon.AUDIO,
                            badge = null,
                            label = PlayerStyleCopy.audioSubsToolLabel,
                            alwaysShowLabel = false,
                        ) { onOpenDialog(HudDialog.AUDIO_SUBS) }
                        if (hasEpisodes && onToggleEpisodesStrip != null) {
                            CtrlButton(
                                DOneIcon.LIST,
                                active = showEpisodesStrip,
                                label = PlayerStyleCopy.episodesToolLabel,
                                alwaysShowLabel = false,
                                modifier = if (episodesButtonFocus != null) Modifier.focusRequester(episodesButtonFocus) else Modifier,
                            ) { onToggleEpisodesStrip() }
                        }
                        if (vodSourcesCount > 1) {
                            CtrlButton(
                                DOneIcon.LAYERS,
                                badge = null,
                                label = PlayerStyleCopy.vodSourcesLabel,
                                alwaysShowLabel = false,
                            ) { onOpenDialog(HudDialog.VOD_SOURCES) }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CtrlButton(
                            DOneIcon.INFO,
                            label = PlayerStyleCopy.infoToolLabel,
                            alwaysShowLabel = false,
                        ) { onOpenDialog(HudDialog.PROGRAM_INFO) }
                        if (onToggleFavorite != null) {
                            CtrlButton(
                                DOneIcon.FAVORITE,
                                active = favorite,
                                activeTint = DOneTheme.colors.favorite,
                                label = stringResource(R.string.player_tool_favorite),
                            ) { onToggleFavorite() }
                        }
                        CtrlButton(
                            DOneIcon.SETTINGS,
                            label = PlayerStyleCopy.paramsToolLabel,
                            alwaysShowLabel = false,
                        ) { onOpenDialog(HudDialog.PARAMS) }
                    }
                }
            }

            // Expandable strips rendered seamlessly inside the SAME translucent black bottom band (zero gap!)
            if (hasRadioStrip && showRecentStrip && onSelectRadioStation != null) {
                Spacer(Modifier.height(12.dp))
                RadioStationsBottomStrip(
                    stations = radioStations,
                    favoriteIds = radioFavoriteIds,
                    onSelect = onSelectRadioStation,
                    firstFocus = recentStripFocus,
                    style = style,
                )
            } else if (hasRecent && showRecentStrip && onSelectRecentChannel != null) {
                Spacer(Modifier.height(12.dp))
                RecentChannelsBottomStrip(
                    channels = recentChannels,
                    nowPlaying = recentNowPlaying,
                    nowProgrammes = recentProgrammes,
                    onSelect = onSelectRecentChannel,
                    onNavigateUp = onCloseRecentStrip,
                    firstFocus = recentStripFocus,
                    style = style,
                )
            }

            if (hasEpisodes && showEpisodesStrip && onSelectEpisode != null) {
                Spacer(Modifier.height(12.dp))
                EpisodesStripHost(
                    position = position,
                    duration = duration,
                    episodes = vodEpisodes,
                    episodeProgress = vodEpisodeProgress,
                    completedEpisodeIds = vodCompletedEpisodeIds,
                    currentEpisodeId = currentEpisodeId,
                    onSelect = onSelectEpisode,
                    onNavigateUp = onCloseEpisodesStrip,
                    firstFocus = episodesStripFocus,
                    style = style,
                )
            }
        }
    }
}

@Composable
private fun RecentChannelsBottomStrip(
    channels: List<ChannelEntity>,
    nowPlaying: Map<Long, String>,
    nowProgrammes: Map<Long, app.done.dynamic.core.parser.XtEpgEntry>,
    onSelect: (ChannelEntity) -> Unit,
    onNavigateUp: (() -> Unit)? = null,
    firstFocus: FocusRequester?,
    style: PlayerHudStyle,
) {
    val nowMs = app.done.dynamic.features.live.rememberMinuteClock()
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            PlayerStyleCopy.recentStripTitle,
            style = app.done.dynamic.ui.theme.stageText(18, 700),
            color = hudInk.copy(alpha = 0.65f),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp && onNavigateUp != null) {
                        onNavigateUp()
                        true
                    } else false
                }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            itemsIndexed(channels.take(12), key = { _, ch -> ch.id }) { idx, ch ->
                val cleanName = remember(ch.name) { ProviderTags.parse(ch.name).name.ifBlank { ch.name } }
                val prog = nowProgrammes[ch.id]
                val progTitle = prog?.title?.takeIf { it.isNotBlank() } ?: nowPlaying[ch.id]?.takeIf { it.isNotBlank() }
                val progress = prog?.let { p ->
                    val span = (p.stopMs - p.startMs).coerceAtLeast(1L)
                    ((nowMs - p.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                }
                val minsLeft = prog?.let { p -> ((p.stopMs - nowMs).coerceAtLeast(0L) + 59_999L) / 60_000L }
                StageSurface(
                    onClick = { onSelect(ch) },
                    radius = 16.dp,
                    modifier = Modifier
                        .width(268.dp)
                        .height(86.dp)
                        .then(if (idx == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier),
                    focusStyle = StageFocus.FX,
                    idle = Modifier
                        .background(Color.Black.copy(alpha = 0.50f), RoundedCornerShape(14.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                    accent = hudFocus(ring = hudAccent),
                    contentAlignment = Alignment.CenterStart,
                ) { focused ->
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            ChannelLogo(logoUrl = ch.displayLogoUrl, title = cleanName, heightDp = 42)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    cleanName,
                                    style = app.done.dynamic.ui.theme.stageText(17.5f, 800),
                                    color = hudInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = when {
                                    progTitle != null && minsLeft != null && minsLeft > 0L -> "$progTitle · ${minsLeft} min"
                                    progTitle != null -> progTitle
                                    else -> null
                                }
                                subtitle?.let { sub ->
                                    Text(
                                        sub,
                                        style = app.done.dynamic.ui.theme.stageText(14.5f, 500),
                                        color = hudInk.copy(alpha = if (focused) 0.90f else 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (progress != null) {
                                    Box(
                                        Modifier
                                            .padding(top = 3.dp)
                                            .fillMaxWidth()
                                            .height(3.5.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(hudInk.copy(alpha = 0.18f)),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(progress)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(hudAccent),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioStationsBottomStrip(
    stations: List<ChannelEntity>,
    favoriteIds: Set<Long>,
    onSelect: (ChannelEntity) -> Unit,
    firstFocus: FocusRequester?,
    style: PlayerHudStyle,
) {
    val ordered = remember(stations, favoriteIds) {
        stations.sortedByDescending { it.id in favoriteIds }.take(20)
    }
    Dock(modifier = Modifier.fillMaxWidth(), style = style) {
        Text(
            PlayerStyleCopy.radioStationsTitle,
            style = app.done.dynamic.ui.theme.stageText(18, 700),
            color = hudInk.copy(alpha = 0.65f),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 12.dp),
        ) {
            itemsIndexed(ordered, key = { _, ch -> ch.id }) { idx, ch ->
                val cleanName = remember(ch.name) { ProviderTags.parse(ch.name).name.ifBlank { ch.name } }
                val isFav = ch.id in favoriteIds
                StageSurface(
                    onClick = { onSelect(ch) },
                    radius = 14.dp,
                    modifier = Modifier
                        .width(230.dp)
                        .height(74.dp)
                        .then(if (idx == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier),
                    focusStyle = StageFocus.FX,
                    idle = Modifier.background(hudInk.copy(alpha = 0.06f), RoundedCornerShape(14.dp)),
                    accent = hudFocus(ring = hudAccent),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChannelLogo(logoUrl = ch.displayLogoUrl, title = cleanName, heightDp = 42)
                        Text(
                            cleanName,
                            style = app.done.dynamic.ui.theme.stageText(18, 700),
                            color = hudInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isFav) {
                            DOneIcon(DOneIcon.FAVORITE, tint = hudAccent, modifier = Modifier.size(16.dp), filled = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodesBottomStrip(
    episodes: List<EpisodeEntity>,
    episodeProgress: Map<Long, Float> = emptyMap(),
    completedEpisodeIds: Set<Long> = emptySet(),
    currentEpisodeId: Long?,
    currentEpisodeLiveProgress: Float? = null,
    onSelect: (EpisodeEntity) -> Unit,
    onNavigateUp: (() -> Unit)? = null,
    firstFocus: FocusRequester?,
    style: PlayerHudStyle,
) {
    val seasons = remember(episodes) {
        episodes.map { it.seasonNumber }.distinct().sortedWith(compareBy<Int> { it == 0 }.thenBy { it })
    }
    val currentEpSeason = remember(episodes, currentEpisodeId) {
        episodes.firstOrNull { it.id == currentEpisodeId }?.seasonNumber ?: seasons.firstOrNull() ?: 1
    }
    var selectedSeason by remember(currentEpSeason, seasons) { mutableStateOf(currentEpSeason) }
    var seasonSwitchedByUser by remember(currentEpSeason, seasons) { mutableStateOf(false) }
    val visibleEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.seasonNumber == selectedSeason }.sortedBy { it.episodeNumber }
    }
    val activeSeasonTabFocus = remember { FocusRequester() }
    val epRowState = rememberLazyListState()

    // Always jump back to episode 1 (index 0) whenever the user switches to a different season.
    LaunchedEffect(selectedSeason, seasonSwitchedByUser) {
        if (seasonSwitchedByUser) {
            runCatching { epRowState.scrollToItem(0) }
        } else {
            val curIdx = visibleEpisodes.indexOfFirst { it.id == currentEpisodeId }.coerceAtLeast(0)
            runCatching { epRowState.scrollToItem(curIdx) }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (seasons.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Temporada",
                    style = app.done.dynamic.ui.theme.stageText(22, 700),
                    color = hudInk.copy(alpha = 0.72f),
                    maxLines = 1,
                )
                val seasonEpCounts = remember(episodes) { episodes.groupingBy { it.seasonNumber }.eachCount() }
                LazyRow(
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp && onNavigateUp != null) {
                                onNavigateUp()
                                true
                            } else false
                        }
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    itemsIndexed(seasons, key = { _, s -> s }) { _, s ->
                        val active = s == selectedSeason
                        val numLabel = if (s == 0) "Especiales" else s.toString()
                        val epCount = seasonEpCounts[s] ?: 0
                        StageSurface(
                            onClick = {
                                if (selectedSeason != s) {
                                    seasonSwitchedByUser = true
                                    selectedSeason = s
                                }
                            },
                            radius = 10.dp,
                            modifier = Modifier
                                .height(48.dp)
                                .then(if (active) Modifier.focusRequester(activeSeasonTabFocus) else Modifier),
                            focusStyle = StageFocus.FX,
                            idle = Modifier,
                            accent = hudFocus(ring = hudAccent),
                            contentAlignment = Alignment.Center,
                        ) { focused ->
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = numLabel,
                                        style = app.done.dynamic.ui.theme.stageText(22, if (active || focused) 800 else 600),
                                        color = when {
                                            focused -> Color.White
                                            active -> hudAccent
                                            else -> hudInk.copy(alpha = 0.85f)
                                        },
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "($epCount)",
                                        style = app.done.dynamic.ui.theme.stageText(17, 600),
                                        color = if (focused) Color.White.copy(alpha = 0.78f) else hudInk.copy(alpha = 0.60f),
                                        maxLines = 1,
                                    )
                                }
                                Box(
                                    Modifier
                                        .width(28.dp)
                                        .height(3.dp)
                                        .background(
                                            if (active) (if (focused) Color.White else hudAccent) else Color.Transparent,
                                            RoundedCornerShape(2.dp),
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
        LazyRow(
            state = epRowState,
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                        if (seasons.isNotEmpty()) {
                            runCatching { activeSeasonTabFocus.requestFocus() }.getOrDefault(false)
                        } else if (onNavigateUp != null) {
                            onNavigateUp()
                            true
                        } else false
                    } else false
                }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 12.dp),
        ) {
            itemsIndexed(visibleEpisodes, key = { _, ep -> ep.id }) { idx, ep ->
                val isCurrent = ep.id == currentEpisodeId
                val focusThis = (!seasonSwitchedByUser && selectedSeason == currentEpSeason && currentEpisodeId != null && isCurrent) ||
                    ((seasonSwitchedByUser || selectedSeason != currentEpSeason || currentEpisodeId == null) && idx == 0)
                StageSurface(
                    onClick = { onSelect(ep) },
                    radius = 14.dp,
                    modifier = Modifier
                        .width(248.dp)
                        .height(92.dp)
                        .then(if (focusThis && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier),
                    focusStyle = StageFocus.FX,
                    idle = Modifier
                        .background(
                            if (isCurrent) hudAccent.copy(alpha = 0.16f) else hudInk.copy(alpha = 0.06f),
                            RoundedCornerShape(14.dp),
                        ),
                    accent = hudFocus(ring = hudAccent),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF141820)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val watched = ep.id in completedEpisodeIds
                            val epFrac = when {
                                isCurrent && currentEpisodeLiveProgress != null && currentEpisodeLiveProgress > 0.01f -> currentEpisodeLiveProgress
                                watched -> 1f
                                else -> episodeProgress[ep.id]
                            }
                            val epThumbUrl = ep.imageUrl?.takeIf { it.isNotBlank() }
                            if (epThumbUrl != null) {
                                val epThumbCtx = coil3.compose.LocalPlatformContext.current
                                val epThumbReq = remember(epThumbUrl, epThumbCtx) {
                                    coil3.request.ImageRequest.Builder(epThumbCtx)
                                        .data(epThumbUrl)
                                        .size(320, 180)
                                        .precision(coil3.size.Precision.INEXACT)
                                        .memoryCacheKey("ep_hw_320_$epThumbUrl")
                                        .allowHardware(true)
                                        .build()
                                }
                                AsyncImage(
                                    model = epThumbReq,
                                    contentDescription = ep.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    alpha = if (watched && !isCurrent) 0.68f else 1f,
                                )
                            } else {
                                DOneIcon(DOneIcon.PLAY, tint = hudInk.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
                            }
                            if (watched) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(hudAccent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DOneIcon(DOneIcon.CHECK, tint = Color.Black, modifier = Modifier.size(13.dp))
                                }
                            }
                            if (epFrac != null && epFrac > 0.01f) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.Black.copy(alpha = 0.72f)),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(epFrac.coerceIn(0.05f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(hudAccent),
                                    )
                                }
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${PlayerStyleCopy.seasonShortPrefix}${ep.seasonNumber} · ${PlayerStyleCopy.episodeShortPrefix}${ep.episodeNumber}",
                                style = app.done.dynamic.ui.theme.stageText(15, 700),
                                color = if (isCurrent) hudAccent else hudInk.copy(alpha = 0.65f),
                                maxLines = 1,
                            )
                            Text(
                                ep.name,
                                style = app.done.dynamic.ui.theme.stageText(18, 700),
                                color = hudInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolClusterDivider() {
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(22.dp)
            .background(hudInk.copy(alpha = 0.15f)),
    )
}

@Composable
private fun VodTimeline(player: PlaybackEngine, position: () -> Long, duration: Long, seekFocus: FocusRequester?, upFocus: FocusRequester?) {
    val seekStep by player.seekStepMs.collectAsStateWithLifecycle()
    val buffered by player.bufferedMs.collectAsStateWithLifecycle()
    val pos = position()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TimeCap(formatTime(pos), Alignment.Start)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            SeekBar(positionMs = pos, durationMs = duration, bufferedMs = buffered, stepMs = seekStep, onSeek = { player.seekBy(it) }, onSeekTo = { player.seekTo(it) }, focusRequester = seekFocus, upFocus = upFocus)
        }
        Spacer(Modifier.width(10.dp))
        TimeCap(formatTime(duration), Alignment.End)
    }
}

@Composable
private fun EpisodesStripHost(
    position: () -> Long,
    duration: Long,
    episodes: List<EpisodeEntity>,
    episodeProgress: Map<Long, Float>,
    completedEpisodeIds: Set<Long>,
    currentEpisodeId: Long?,
    onSelect: (EpisodeEntity) -> Unit,
    onNavigateUp: (() -> Unit)?,
    firstFocus: FocusRequester?,
    style: PlayerHudStyle,
) {
    val liveCurrentFrac = if (duration > 0L) (position().toFloat() / duration.toFloat()).coerceIn(0f, 1f) else null
    EpisodesBottomStrip(
        episodes = episodes,
        episodeProgress = episodeProgress,
        completedEpisodeIds = completedEpisodeIds,
        currentEpisodeId = currentEpisodeId,
        currentEpisodeLiveProgress = liveCurrentFrac,
        onSelect = onSelect,
        onNavigateUp = onNavigateUp,
        firstFocus = firstFocus,
        style = style,
    )
}

@Composable
private fun EndCardActionButton(
    text: String,
    icon: DOneIcon,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StageSurface(
        onClick = onClick,
        radius = 999.dp,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        accent = hudFocus(ring = hudAccent),
        modifier = modifier.height(42.dp),
        contentAlignment = Alignment.Center,
    ) { focused ->
        val fg = when {
            focused -> Color.White
            primary -> hudAccent
            else -> Color.White.copy(alpha = 0.78f)
        }
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DOneIcon(icon, tint = fg, filled = primary, modifier = Modifier.size(16.dp))
            Text(
                text = text,
                style = app.done.dynamic.ui.theme.stageText(15.5f, 800),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NextEpisodeCard(
    seconds: () -> Int,
    totalSeconds: Int,
    title: String,
    backdropUrl: String?,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    atCredits: Boolean = false,
) {
    val secsLeft = seconds().coerceAtLeast(0)
    val frac = if (totalSeconds > 0) (secsLeft.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .width(468.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .height(84.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!backdropUrl.isNullOrBlank()) {
                val bgCtx = coil3.compose.LocalPlatformContext.current
                val bgReq = remember(backdropUrl, bgCtx) {
                    coil3.request.ImageRequest.Builder(bgCtx)
                        .data(backdropUrl)
                        .size(320, 180)
                        .precision(coil3.size.Precision.INEXACT)
                        .memoryCacheKey("ep_hw_320_$backdropUrl")
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = bgReq,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DOneIcon(DOneIcon.PLAY, hudInk.copy(alpha = 0.45f), Modifier.size(26.dp))
            }
            Text(
                text = "${secsLeft}s",
                style = app.done.dynamic.ui.theme.stageText(13, 800),
                color = hudAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = "SIGUIENTE EPISODIO",
                style = app.done.dynamic.ui.theme.stageText(12.5f, 800),
                color = hudAccent,
                maxLines = 1,
            )
            Text(
                text = title,
                style = app.done.dynamic.ui.theme.stageText(17.5f, 800),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudAccent),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp).focusGroup(),
            ) {
                EndCardActionButton(
                    text = "Ver ahora",
                    icon = DOneIcon.PLAY,
                    primary = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                EndCardActionButton(
                    text = stringResource(if (atCredits) R.string.player_watch_credits else R.string.common_cancel),
                    icon = DOneIcon.CLOSE,
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
internal fun RecommendedMovieEndCard(
    seconds: () -> Int,
    totalSeconds: Int,
    title: String,
    subtitle: String?,
    posterUrl: String?,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    eyebrowLabel: String = "RECOMENDADA",
) {
    val secsLeft = seconds().coerceAtLeast(0)
    val frac = if (totalSeconds > 0) (secsLeft.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    Row(
        modifier = modifier
            .width(468.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(102.dp)
                .height(153.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!posterUrl.isNullOrBlank()) {
                val pCtx = coil3.compose.LocalPlatformContext.current
                val pReq = remember(posterUrl, pCtx) {
                    coil3.request.ImageRequest.Builder(pCtx)
                        .data(posterUrl)
                        .size(180, 270)
                        .precision(coil3.size.Precision.INEXACT)
                        .memoryCacheKey("poster_hw_180_$posterUrl")
                        .allowHardware(true)
                        .build()
                }
                AsyncImage(
                    model = pReq,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DOneIcon(DOneIcon.MOVIES, hudInk.copy(alpha = 0.4f), Modifier.size(34.dp))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "$eyebrowLabel · ${secsLeft}s",
                style = app.done.dynamic.ui.theme.stageText(12.5f, 800),
                color = hudAccent,
            )
            Text(
                text = title,
                style = app.done.dynamic.ui.theme.stageText(19, 800),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = app.done.dynamic.ui.theme.stageText(14, 500),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudAccent),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp).focusGroup(),
            ) {
                EndCardActionButton(
                    text = "Ver ahora",
                    icon = DOneIcon.PLAY,
                    primary = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                EndCardActionButton(
                    text = stringResource(R.string.common_cancel),
                    icon = DOneIcon.CLOSE,
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
internal fun NextEpisodeNotice(title: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            stringResource(R.string.content_action_next_episode),
            style = app.done.dynamic.ui.theme.stageText(24, 600),
            color = hudAccent,
            fontWeight = FontWeight.Bold,
        )
        if (title.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                style = app.done.dynamic.ui.theme.stageText(23, 500),
                color = hudInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.player_keep_credits), style = app.done.dynamic.ui.theme.stageText(19, 500), color = hudInk)
    }
}
