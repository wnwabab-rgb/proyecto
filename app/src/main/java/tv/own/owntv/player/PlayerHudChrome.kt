package tv.own.owntv.player

import tv.own.owntv.ui.theme.hudAccent
import tv.own.owntv.ui.theme.hudInk
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import tv.own.owntv.R
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.theme.OwnTVTheme
import tv.own.owntv.ui.theme.animationsOn

// ---------------- Top bar ----------------

@Composable
internal fun TopBar(
    player: PlaybackEngine,
    isLive: Boolean,
    chips: List<String>,
    duration: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    centre: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    style: PlayerHudStyle = PlayerHudStyle.PREMIUM,
) {
    if (style == PlayerHudStyle.OTT_BAR) {
        Row(
            modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(OwnTVIcon.BACK, size = 40, onClick = onBack)
            Spacer(Modifier.weight(1f))
            centre?.invoke()
        }
        return
    }

    val meta by player.currentMeta.collectAsStateWithLifecycle()
    val displayTitle = meta.title?.takeIf { it.isNotBlank() }
        ?: meta.episodeNumber?.let { stringResource(R.string.player_episode_number, it) }
        ?: ""
    val localizedSubtitle = meta.localizedSubtitle()
    val titleArt = meta.titleLogoUrl.takeUnless { isLive }
    var titleArtFailed by remember(titleArt) { mutableStateOf(false) }
    val showTitleArt = titleArt != null && !titleArtFailed
    val episode = meta.seasonNumber != null || meta.episodeNumber != null
    val res by player.videoRes.collectAsStateWithLifecycle()
    val ultraHdBadge = !isLive && isUltraHd(res)
    val vodSubtitle = if (isLive) {
        meta.subtitle
    } else {
        buildList {
            localizedSubtitle?.takeIf { it.isNotBlank() && !(showTitleArt && episode) }?.let(::add)
            meta.seasonNumber?.let { add(stringResource(R.string.player_season_number, it)) }
        }.joinToString(stringResource(R.string.content_metadata_separator)).ifBlank { null }
    }

    val horizontalPad = if (style == PlayerHudStyle.COMPACT) 36.dp else 24.dp
    val logoSize = if (style == PlayerHudStyle.COMPACT) 42 else 48

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = horizontalPad, vertical = 20.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            CircleButton(OwnTVIcon.BACK, size = 40, onClick = onBack)
            Spacer(Modifier.width(14.dp))
            if (isLive) {
                ChannelLogo(meta.logoUrl, displayTitle, size = logoSize)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                val chipRow: @Composable () -> Unit = {
                    TechChipStrip(
                        isLive = isLive,
                        year = meta.year,
                        duration = duration,
                        chips = chips,
                        res = res,
                        ultraHdBadge = ultraHdBadge,
                        premiumPills = style == PlayerHudStyle.PREMIUM,
                    )
                }
                if (isLive) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        meta.subtitle?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                style = tv.own.owntv.ui.theme.stageText(30, 700),
                                color = hudAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            displayTitle,
                            style = tv.own.owntv.ui.theme.stageText(32, 700),
                            color = hudInk,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    chipRow()
                    below?.invoke()
                } else {
                    if (showTitleArt && titleArt != null) {
                        tv.own.owntv.ui.stage.StageTitleArt(
                            url = titleArt,
                            contentDescription = if (episode) meta.subtitle else displayTitle,
                            onFailed = { titleArtFailed = true },
                            modifier = Modifier.padding(bottom = 4.dp).widthIn(max = 420.dp).fillMaxWidth().height(72.dp),
                        )
                    }
                    vodSubtitle?.let {
                        Text(it, style = tv.own.owntv.ui.theme.stageText(22, 600), color = hudInk.copy(alpha = 0.58f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!showTitleArt || episode) {
                        Text(displayTitle, style = tv.own.owntv.ui.theme.stageText(32, 700), color = hudInk, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(4.dp))
                    chipRow()
                }
            }
        }
        if (centre != null) {
            Spacer(Modifier.width(20.dp))
            centre()
            Spacer(Modifier.width(20.dp))
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Top) {
            if (trailing != null) trailing()
        }
    }
}

@Composable
private fun TechChipStrip(
    isLive: Boolean,
    year: String?,
    duration: Long,
    chips: List<String>,
    res: String?,
    ultraHdBadge: Boolean,
    premiumPills: Boolean,
) {
    FlowRow(
        maxLines = 1,
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (premiumPills) 6.dp else 8.dp),
    ) {
        if (ultraHdBadge) res?.let { UltraHdBadge(it) }
        val durMin = (duration / 60000)
        val parts = buildList {
            year?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (!isLive && durMin > 0) add(stringResource(R.string.player_duration_minutes, durMin))
            addAll(if (ultraHdBadge) chips.filterNot { it == res } else chips)
        }
        parts.forEachIndexed { i, label ->
            if (premiumPills) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(hudInk.copy(alpha = 0.09f))
                        .border(0.8.dp, hudInk.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        label,
                        style = tv.own.owntv.ui.theme.stageText(19, 700),
                        color = hudInk.copy(alpha = 0.80f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (i > 0) Box(Modifier.size(3.dp).clip(CircleShape).background(hudInk.copy(alpha = 0.3f)))
                    Text(
                        label,
                        style = tv.own.owntv.ui.theme.stageText(21, 700),
                        color = hudInk.copy(alpha = 0.58f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun OttUnifiedHeader(
    player: PlaybackEngine,
    isLive: Boolean,
    chips: List<String>,
    duration: Long,
    liveEpgCard: (@Composable () -> Unit)?,
    matchLine: (@Composable () -> Unit)?,
) {
    val meta by player.currentMeta.collectAsStateWithLifecycle()
    val res by player.videoRes.collectAsStateWithLifecycle()
    val displayTitle = meta.title?.takeIf { it.isNotBlank() }
        ?: meta.episodeNumber?.let { stringResource(R.string.player_episode_number, it) }
        ?: ""
    val localizedSubtitle = meta.localizedSubtitle()
    val ultraHdBadge = !isLive && isUltraHd(res)

    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLive) {
            ChannelLogo(meta.logoUrl, displayTitle, size = 50)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLive && !meta.subtitle.isNullOrBlank()) {
                    Text(
                        meta.subtitle!!,
                        style = tv.own.owntv.ui.theme.stageText(28, 700),
                        color = hudAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    displayTitle,
                    style = tv.own.owntv.ui.theme.stageText(30, 700),
                    color = hudInk,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!isLive && !localizedSubtitle.isNullOrBlank()) {
                Text(
                    localizedSubtitle,
                    style = tv.own.owntv.ui.theme.stageText(20, 600),
                    color = hudInk.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            TechChipStrip(
                isLive = isLive,
                year = meta.year,
                duration = duration,
                chips = chips,
                res = res,
                ultraHdBadge = ultraHdBadge,
                premiumPills = true,
            )
            matchLine?.invoke()
        }
        if (isLive && liveEpgCard != null) {
            Spacer(Modifier.width(18.dp))
            Box(Modifier.widthIn(max = 460.dp)) { liveEpgCard() }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(hudInk.copy(alpha = 0.10f)),
    )
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun UltraHdBadge(label: String) {
    Text(
        label,
        style = tv.own.owntv.ui.theme.stageText(18, 800),
        color = Color(0xFF1A1300),
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xFFE2B23C)).padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

@Composable
private fun ChannelLogo(logoUrl: String?, title: String?, size: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xE614161D))
            .border(1.dp, hudInk.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (!logoUrl.isNullOrBlank()) {
            AsyncImage(model = logoUrl, contentDescription = null, modifier = Modifier.fillMaxSize().padding(4.dp))
        } else {
            Text(
                (title ?: "?").take(3).uppercase(),
                style = tv.own.owntv.ui.theme.stageText(20, 700),
                color = hudInk.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun ChannelOsdCard(
    title: String?,
    subtitle: String?,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    guide: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .widthIn(max = if (guide != null) 460.dp else 360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE0101218))
            .border(1.dp, hudInk.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(hudAccent),
        )
        ChannelLogo(logoUrl = logoUrl, title = title, size = 46)
        Column {
            Text(title ?: "", style = tv.own.owntv.ui.theme.stageText(25, 700), color = hudInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = tv.own.owntv.ui.theme.stageText(19, 600), color = hudAccent.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            guide?.invoke()
        }
    }
}

@Composable
internal fun ChannelCard(player: PlaybackEngine, modifier: Modifier = Modifier, guide: (@Composable () -> Unit)? = null) {
    val meta by player.currentMeta.collectAsStateWithLifecycle()
    val displayTitle = meta.title?.takeIf { it.isNotBlank() }
        ?: meta.episodeNumber?.let { stringResource(R.string.player_episode_number, it) }
        ?: ""
    ChannelOsdCard(title = displayTitle, subtitle = meta.localizedSubtitle(), logoUrl = meta.logoUrl, modifier = modifier, guide = guide)
}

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
            .border(1.dp, hudInk.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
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
                style = tv.own.owntv.ui.theme.stageText(20, 500), color = accent, fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    digits,
                    style = tv.own.owntv.ui.theme.stageText(43, 400), color = hudInk, fontWeight = FontWeight.Bold,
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
                Text(it, style = tv.own.owntv.ui.theme.stageText(22, 700), color = Color(0xFFFF8A80), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---------------- Center transport ----------------

@Composable
internal fun CenterControls(
    player: PlaybackEngine,
    nav: NavState,
    isPlaying: Boolean,
    isLive: Boolean,
    onRewindLive: (() -> Unit)?,
    onForwardLive: (() -> Unit)?,
    timeshiftOffset: () -> Int?,
    playFocus: FocusRequester,
    modifier: Modifier = Modifier,
    style: PlayerHudStyle = PlayerHudStyle.PREMIUM,
) {
    val seekStep by player.seekStepMs.collectAsStateWithLifecycle()
    val rewindMode = onRewindLive != null
    val timeshiftOffsetSec = timeshiftOffset()
    val timeshifting = timeshiftOffsetSec != null
    val playSize = if (style == PlayerHudStyle.COMPACT) 58 else 64
    val stepSize = if (style == PlayerHudStyle.COMPACT) 42 else 46

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (timeshifting) {
            Text(
                if (timeshiftOffsetSec <= 1) stringResource(R.string.player_at_live_edge) else stringResource(R.string.player_behind_live, mmss(timeshiftOffsetSec)),
                style = tv.own.owntv.ui.theme.stageText(24, 600),
                color = hudAccent,
            )
            Spacer(Modifier.height(12.dp))
        }
        TransportCapsule(style = style) {
            if (nav.hasPrev) CircleButton(OwnTVIcon.SKIP_PREVIOUS, size = stepSize) { player.previous() }
            when {
                rewindMode -> CircleButton(OwnTVIcon.REWIND, size = stepSize) { onRewindLive() }
                !isLive -> CircleButton(OwnTVIcon.REWIND, size = stepSize) { player.seekBy(-seekStep) }
            }
            CircleButton(
                if (isPlaying) OwnTVIcon.PAUSE else OwnTVIcon.PLAY,
                size = playSize,
                primary = true,
                modifier = Modifier.focusRequester(playFocus),
            ) { player.togglePlayPause() }
            when {
                rewindMode && timeshifting -> CircleButton(OwnTVIcon.FORWARD, size = stepSize) { onForwardLive?.invoke() }
                !isLive && !rewindMode -> CircleButton(OwnTVIcon.FORWARD, size = stepSize) { player.seekBy(seekStep) }
            }
            if (nav.hasNext) CircleButton(OwnTVIcon.SKIP_NEXT, size = stepSize) { player.next() }
        }
    }
}

// ---------------- Bottom bar ----------------

@Composable
internal fun BottomBar(
    player: PlaybackEngine,
    isLive: Boolean,
    position: () -> Long,
    duration: Long,
    volume: Int,
    audioCount: Int,
    subCount: Int,
    zoomMode: ZoomMode,
    speedLabel: String,
    onScrubLive: ((Int) -> Unit)?,
    timeshiftOffset: () -> Int?,
    onGoToLive: (() -> Unit)?,
    onOpenJumpBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    jumpBackIsArchive: Boolean = false,
    liveProgrammes: List<LiveProgramme> = emptyList(),
    liveGaps: () -> List<LongRange> = { emptyList() },
    compatMode: Boolean?,
    onToggleCompatMode: (() -> Unit)?,
    vodOnExo: Boolean?,
    onToggleVodEngine: (() -> Unit)?,
    onInfo: (() -> Unit)? = null,
    infoOn: Boolean = false,
    onReport: (() -> Unit)? = null,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onPreviousChannel: (() -> Unit)? = null,
    onOtherChannels: (() -> Unit)? = null,
    otherChannelsCount: Int = 0,
    hasSources: Boolean = false,
    onOpenDialog: (HudDialog) -> Unit,
    onPip: (() -> Unit)?,
    onAudioMode: (() -> Unit)?,
    onMultiview: (() -> Unit)? = null,
    onRecordThis: (() -> Unit)? = null,
    recordingThis: Boolean = false,
    seekFocus: FocusRequester? = null,
    seekUpFocus: FocusRequester? = null,
    onBack: () -> Unit,
    style: PlayerHudStyle = PlayerHudStyle.PREMIUM,
    chips: List<String> = emptyList(),
    liveEpgCard: (@Composable () -> Unit)? = null,
    matchLine: (@Composable () -> Unit)? = null,
    onCycleStyle: (() -> Unit)? = null,
    onOpenStyleDialog: (() -> Unit)? = null,
) {
    val timeshiftOffsetSec = timeshiftOffset()
    val sleepLeft = org.koin.compose.koinInject<SleepTimer>().remainingMs.collectAsStateWithLifecycle()
    val sleepRunning by remember { androidx.compose.runtime.derivedStateOf { sleepLeft.value != null } }
    val qualities by player.videoQualities.collectAsStateWithLifecycle()
    val qualityPick by player.videoQualityPick.collectAsStateWithLifecycle()

    val dockModifier = when (style) {
        PlayerHudStyle.COMPACT -> modifier.fillMaxWidth(0.86f).padding(bottom = 22.dp)
        PlayerHudStyle.OTT_BAR -> modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        else -> modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 20.dp)
    }

    Dock(modifier = dockModifier, style = style) {
        if (style == PlayerHudStyle.OTT_BAR) {
            OttUnifiedHeader(
                player = player,
                isLive = isLive,
                chips = chips,
                duration = duration,
                liveEpgCard = liveEpgCard,
                matchLine = matchLine,
            )
        }

        // Band A — Timeline (never shows an ugly "LIVE" badge on normal live channels)
        when {
            onScrubLive != null -> {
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
                Spacer(Modifier.height(12.dp))
            }
            !isLive && duration > 0 -> {
                VodTimeline(player, position, duration, seekFocus, seekUpFocus)
                Spacer(Modifier.height(12.dp))
            }
            isLive && timeshiftOffsetSec != null && timeshiftOffsetSec > 1 -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    LiveStateBadge(timeshiftOffsetSec)
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        // Band B — Organized tool clusters with subtle separators
        val hasNavGroup = (onGoToLive != null && onScrubLive != null && (timeshiftOffsetSec ?: 0) > 1) ||
            onPreviousChannel != null || onOpenJumpBack != null || hasSources || onOtherChannels != null
        val hasActionGroup = onToggleFavorite != null || onPip != null || onAudioMode != null ||
            onMultiview != null || onRecordThis != null

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().focusGroup()) {
            // Left cluster: Live/Nav -> Tracks & Playback
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onGoToLive != null && onScrubLive != null) {
                    GoLivePill(enabled = (timeshiftOffsetSec ?: 0) > 1) { onGoToLive() }
                }
                if (onPreviousChannel != null) {
                    CtrlButton(OwnTVIcon.HISTORY, label = stringResource(R.string.player_previous_channel)) { onPreviousChannel() }
                }
                if (onOpenJumpBack != null) {
                    CtrlButton(
                        OwnTVIcon.CATCHUP,
                        label = stringResource(if (jumpBackIsArchive) R.string.content_channel_archive else R.string.player_tool_catchup),
                    ) { onOpenJumpBack() }
                }
                if (hasSources) {
                    CtrlButton(OwnTVIcon.PLAYLIST, label = stringResource(R.string.player_tool_sources)) { onOpenDialog(HudDialog.SOURCES) }
                }
                if (onOtherChannels != null) {
                    CtrlButton(OwnTVIcon.LIST, label = stringResource(R.string.sports_other_channels_count, otherChannelsCount)) { onOtherChannels() }
                }

                if (hasNavGroup) ToolClusterDivider()

                // Core tracks & picture controls in consistent order
                CtrlButton(OwnTVIcon.AUDIO, badge = audioCount.takeIf { it > 1 }, label = stringResource(R.string.player_tool_audio)) { onOpenDialog(HudDialog.AUDIO) }
                CtrlButton(OwnTVIcon.SUBTITLE, badge = subCount.takeIf { it > 0 }, label = stringResource(R.string.player_tool_subtitles)) { onOpenDialog(HudDialog.SUBS) }
                if (qualities.isNotEmpty()) {
                    CtrlButton(OwnTVIcon.VIDEO, active = qualityPick != null, label = stringResource(R.string.player_tool_quality)) { onOpenDialog(HudDialog.QUALITY) }
                }
                CtrlButton(
                    OwnTVIcon.ASPECT,
                    active = zoomMode != ZoomMode.FIT,
                    label = stringResource(R.string.player_tool_aspect),
                    value = stringResource(zoomMode.labelRes),
                    onLongClick = { onOpenDialog(HudDialog.ZOOM) },
                ) { player.setZoomModeByUser(ZoomMode.entries[(zoomMode.ordinal + 1) % ZoomMode.entries.size]) }
                if (!isLive) {
                    SpeedButton(
                        label = speedLabel,
                        active = speedLabel != stringResource(R.string.player_speed_normal_short),
                        toolLabel = stringResource(R.string.player_tool_speed),
                    ) { onOpenDialog(HudDialog.SPEED) }
                }
                CtrlButton(volumeIcon(volume), label = stringResource(R.string.player_tool_volume)) { onOpenDialog(HudDialog.VOLUME) }
            }

            Spacer(Modifier.weight(1f))

            // Right cluster: Quick Actions -> Engine, HUD Style & Diagnostics
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onToggleFavorite != null) {
                    CtrlButton(
                        OwnTVIcon.FAVORITE,
                        active = favorite,
                        activeTint = OwnTVTheme.colors.favorite,
                        label = stringResource(R.string.player_tool_favorite),
                    ) { onToggleFavorite() }
                }
                if (onPip != null) {
                    CtrlButton(OwnTVIcon.PIP, label = stringResource(R.string.player_tool_mini)) { onPip() }
                }
                if (onAudioMode != null) {
                    CtrlButton(OwnTVIcon.HEADPHONES, label = stringResource(R.string.player_tool_audio_only)) { onAudioMode() }
                }
                if (onMultiview != null) {
                    CtrlButton(OwnTVIcon.LIST_GRID, label = stringResource(R.string.multiview_button)) { onMultiview() }
                }
                if (onRecordThis != null) {
                    CtrlButton(
                        OwnTVIcon.LIVE_TV,
                        active = recordingThis,
                        activeTint = Color(0xFFEF4444),
                        label = stringResource(if (recordingThis) R.string.recording_stop else R.string.recording_record),
                    ) { onRecordThis() }
                }
                CtrlButton(OwnTVIcon.BEDTIME, active = sleepRunning, label = stringResource(R.string.player_sleep_timer)) { onOpenDialog(HudDialog.SLEEP_TIMER) }

                if (hasActionGroup || sleepRunning) ToolClusterDivider()

                if (onToggleCompatMode != null) {
                    EngineToggle(
                        label = stringResource(if (compatMode == true) R.string.player_engine_mpv else R.string.player_engine_exo),
                        active = compatMode == true,
                        toolLabel = stringResource(R.string.player_tool_engine),
                    ) { onToggleCompatMode() }
                }
                if (onToggleVodEngine != null) {
                    EngineToggle(
                        label = stringResource(if (vodOnExo == true) R.string.player_engine_exo else R.string.player_engine_mpv),
                        active = vodOnExo == true,
                        toolLabel = stringResource(R.string.player_tool_engine),
                    ) { onToggleVodEngine() }
                }
                if (onOpenStyleDialog != null || onCycleStyle != null) {
                    CtrlButton(
                        OwnTVIcon.SPARKLE,
                        active = style != PlayerHudStyle.PREMIUM,
                        label = PlayerStyleCopy.styleToolLabel,
                        value = style.shortLabel,
                        onLongClick = onCycleStyle,
                    ) { (onOpenStyleDialog ?: onCycleStyle)?.invoke() }
                }
                if (onInfo != null) {
                    CtrlButton(OwnTVIcon.INFO, active = infoOn, label = stringResource(R.string.player_tool_info)) { onInfo() }
                }
                if (infoOn && onReport != null) {
                    CtrlButton(OwnTVIcon.SHARE, label = stringResource(R.string.player_tool_report)) { onReport() }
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
            .background(hudInk.copy(alpha = 0.14f)),
    )
}

private fun volumeIcon(volume: Int): OwnTVIcon = when {
    volume == 0 -> OwnTVIcon.VOLUME_MUTE
    volume < 50 -> OwnTVIcon.VOLUME_LOW
    else -> OwnTVIcon.VOLUME_HIGH
}

@Composable
private fun VodTimeline(player: PlaybackEngine, position: () -> Long, duration: Long, seekFocus: FocusRequester?, upFocus: FocusRequester?) {
    val seekStep by player.seekStepMs.collectAsStateWithLifecycle()
    val buffered by player.bufferedMs.collectAsStateWithLifecycle()
    val pos = position()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TimeCap(formatTime(pos), Alignment.Start)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            SeekBar(positionMs = pos, durationMs = duration, bufferedMs = buffered, stepMs = seekStep, onSeek = { player.seekBy(it) }, focusRequester = seekFocus, upFocus = upFocus)
        }
        Spacer(Modifier.width(12.dp))
        TimeCap(stringResource(R.string.player_time_remaining, formatTime((duration - pos).coerceAtLeast(0))), Alignment.End)
    }
}

@Composable
internal fun NextEpisodeCard(
    seconds: () -> Int,
    title: String,
    playFocus: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    atCredits: Boolean = false,
) {
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE0101218))
            .border(1.dp, hudInk.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            stringResource(R.string.player_next_episode, seconds()),
            style = tv.own.owntv.ui.theme.stageText(25, 600),
            color = hudAccent,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            title,
            style = tv.own.owntv.ui.theme.stageText(25, 500),
            color = hudInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tv.own.owntv.ui.stage.StageButton(
                stringResource(R.string.player_play_now),
                onClick = onPlayNow,
                modifier = Modifier.focusRequester(playFocus),
                icon = OwnTVIcon.PLAY,
                tinted = true,
            )
            tv.own.owntv.ui.stage.StageButton(
                stringResource(if (atCredits) R.string.player_watch_credits else R.string.common_cancel),
                onClick = onCancel,
                icon = OwnTVIcon.CLOSE,
            )
        }
    }
}

@Composable
internal fun SkipPill(
    action: tv.own.owntv.player.SkipAction,
    focus: FocusRequester,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    tv.own.owntv.ui.stage.StageButton(
        stringResource(
            when (action) {
                tv.own.owntv.player.SkipAction.SKIP_INTRO -> R.string.player_skip_intro
                tv.own.owntv.player.SkipAction.SKIP_RECAP -> R.string.player_skip_recap
                tv.own.owntv.player.SkipAction.SKIP_CREDITS -> R.string.player_skip_credits
                tv.own.owntv.player.SkipAction.SKIP_PREVIEW -> R.string.player_skip_preview
                tv.own.owntv.player.SkipAction.NEXT_EPISODE -> R.string.content_action_next_episode
            },
        ),
        onClick = onSkip,
        modifier = modifier.focusRequester(focus),
        icon = OwnTVIcon.SKIP_NEXT,
        tinted = true,
    )
}

@Composable
internal fun NextEpisodeNotice(title: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE0101218))
            .border(1.dp, hudInk.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            stringResource(R.string.content_action_next_episode),
            style = tv.own.owntv.ui.theme.stageText(25, 600),
            color = hudAccent,
            fontWeight = FontWeight.Bold,
        )
        if (title.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                style = tv.own.owntv.ui.theme.stageText(25, 500),
                color = hudInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.player_keep_credits), style = tv.own.owntv.ui.theme.stageText(20, 500), color = hudInk)
    }
}
