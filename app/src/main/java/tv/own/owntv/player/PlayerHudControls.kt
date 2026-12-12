package tv.own.owntv.player

import tv.own.owntv.ui.theme.hudOnAccent
import tv.own.owntv.ui.theme.hudAccent
import tv.own.owntv.ui.theme.hudShade
import tv.own.owntv.ui.theme.hudInk
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.tv.material3.Text
import tv.own.owntv.R
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageMenu
import tv.own.owntv.ui.stage.StageMenuHeader
import tv.own.owntv.ui.stage.StageMenuItem
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.OwnTVPopup
import tv.own.owntv.ui.components.trapAllFocusExit
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.ownTvTween
import tv.own.owntv.ui.format.localizedDecimal
import tv.own.owntv.ui.format.rememberSystemTimeFormatter

@Composable
internal fun formatTime(ms: Long): String = tv.own.owntv.ui.components.formatTimestamp(ms)

@Composable
internal fun mmss(sec: Int): String = tv.own.owntv.ui.components.formatTimestamp(sec * 1000L)

@Composable
internal fun hudFocus(ring: Color) = tv.own.owntv.ui.theme.StageAccent(hudAccent, hudOnAccent, ring)

@Composable
internal fun CircleButton(icon: OwnTVIcon, size: Int, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    StageSurface(
        onClick = onClick,
        radius = (size / 2f).dp,
        modifier = modifier.size(size.dp),
        focusStyle = StageFocus.FILLED,
        idle = Modifier.background(if (primary) hudInk.copy(alpha = 0.95f) else hudInk.copy(alpha = 0.12f), CircleShape),
        accent = hudFocus(ring = hudInk),
        contentAlignment = Alignment.Center,
    ) { focused ->
        OwnTVIcon(
            icon,
            tint = when {
                focused -> hudOnAccent
                primary -> tv.own.owntv.ui.theme.stageTone(Color(0xFF0A0B0F), Color.White)
                else -> hudInk
            },
            filled = true,
            modifier = Modifier.size((size * 0.44f).dp),
        )
    }
}

@Composable
internal fun Dock(
    modifier: Modifier = Modifier,
    style: PlayerHudStyle = PlayerHudStyle.UNIFIED_BAR,
    content: @Composable ColumnScope.() -> Unit,
) {
    val radius = when (style) {
        PlayerHudStyle.MINIMAL_COMPACT -> 22.dp
        PlayerHudStyle.CINEMA_GLASS -> 18.dp
        else -> 20.dp
    }
    val bg = when (style) {
        PlayerHudStyle.CINEMA_GLASS -> Color(0x990A0C12)
        PlayerHudStyle.MINIMAL_COMPACT -> Color(0xDC0B0D14)
        PlayerHudStyle.SEPARATED_EPG -> Color(0xD90B0D13)
        PlayerHudStyle.UNIFIED_BAR -> Color(0xE00A0C12)
    }
    val rim = when (style) {
        PlayerHudStyle.CINEMA_GLASS -> Modifier.border(1.dp, hudInk.copy(alpha = 0.08f), RoundedCornerShape(radius))
        else -> Modifier.border(1.dp, hudInk.copy(alpha = 0.14f), RoundedCornerShape(radius))
    }
    Column(
        modifier
            .background(bg, RoundedCornerShape(radius))
            .then(rim)
            .padding(
                horizontal = if (style == PlayerHudStyle.MINIMAL_COMPACT) 18.dp else 22.dp,
                vertical = if (style == PlayerHudStyle.UNIFIED_BAR) 16.dp else 14.dp,
            ),
        content = content,
    )
}

@Composable
internal fun TimeCap(text: String, alignment: Alignment.Horizontal) {
    Column(Modifier.width(68.dp), horizontalAlignment = alignment) {
        Text(
            text,
            style = tv.own.owntv.ui.theme.stageText(21, 700).copy(textDirection = TextDirection.Content),
            color = hudInk.copy(alpha = 0.80f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LiveStateBadge(offsetSec: Int?) {
    val behind = offsetSec != null && offsetSec > 1
    if (!behind) return
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xD9E8A33D))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        OwnTVIcon(
            OwnTVIcon.REWIND,
            tint = Color(0xFF14110A),
            filled = true,
            modifier = Modifier.size(12.dp),
        )
        Text(
            stringResource(R.string.player_live_offset, mmss(offsetSec!!)),
            style = tv.own.owntv.ui.theme.stageText(18, 700).copy(textDirection = TextDirection.Content),
            color = Color(0xFF14110A),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun GoLivePill(enabled: Boolean, onClick: () -> Unit) {
    if (!enabled) return
    StageSurface(
        onClick = onClick,
        radius = 12.dp,
        modifier = Modifier.width(GO_LIVE_SLOT_DP.dp).heightIn(min = 44.dp),
        focusStyle = StageFocus.FILLED,
        idle = Modifier.background(Color(0xE0E50914), RoundedCornerShape(12.dp)),
        accent = hudFocus(ring = hudInk),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val tint = if (focused) hudOnAccent else Color.White
            OwnTVIcon(OwnTVIcon.LIVE_DOT, tint = tint, filled = true, modifier = Modifier.size(14.dp))
            Text(stringResource(R.string.player_go_live), style = tv.own.owntv.ui.theme.stageText(22, 700), color = tint, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val GO_LIVE_SLOT_DP = 108

@Composable
private fun ExpandingLabel(visible: Boolean, label: String, value: String?, tint: Color) {
    AnimatedVisibility(
        visible = visible,
        enter = expandHorizontally(ownTvTween(140)) + fadeIn(ownTvTween(140)),
        exit = shrinkHorizontally(ownTvTween(140)) + fadeOut(ownTvTween(140)),
    ) {
        Row(
            Modifier.padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                label,
                style = tv.own.owntv.ui.theme.stageText(22, 600),
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = TOOL_LABEL_MAX_DP.dp),
            )
            if (value != null) {
                Text(value, style = tv.own.owntv.ui.theme.stageText(21, 600), color = tint.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private const val TOOL_LABEL_MAX_DP = 152

@Composable
internal fun formatSpeed(speed: Double): String = if (speed == 1.0) {
    stringResource(R.string.player_speed_normal_short)
} else {
    stringResource(R.string.player_speed, localizedDecimal(speed))
}

@Composable
internal fun CtrlButton(
    icon: OwnTVIcon,
    badge: Int? = null,
    active: Boolean = false,
    activeTint: Color = hudAccent,
    label: String,
    value: String? = null,
    alwaysShowLabel: Boolean = false,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    StageSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        radius = 12.dp,
        modifier = modifier.height(44.dp).widthIn(min = 44.dp),
        focusStyle = StageFocus.FX,
        idle = Modifier.background(hudInk.copy(alpha = 0.07f), RoundedCornerShape(12.dp)),
        accent = hudFocus(ring = hudAccent),
        contentAlignment = Alignment.Center,
    ) { focused ->
        val showText = focused || alwaysShowLabel
        val pad by animateDpAsState(if (showText) 12.dp else 0.dp, ownTvTween(140), label = "toolPadding")
        val tint = if (active) activeTint else if (focused) hudInk else hudInk.copy(alpha = 0.84f)
        Row(Modifier.padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                OwnTVIcon(icon, tint = tint, filled = true, modifier = Modifier.size(21.dp))
                if (badge != null && !showText) {
                    Box(
                        Modifier.align(Alignment.TopEnd).size(15.dp).clip(CircleShape).background(hudAccent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.common_number_grouped, badge), style = tv.own.owntv.ui.theme.stageText(16, 700), color = hudOnAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
            ExpandingLabel(showText, label, value ?: badge?.let { stringResource(R.string.common_number_grouped, it) }, tint)
        }
    }
}

@Composable
internal fun PlayerStyleDialog(
    current: PlayerHudStyle,
    onSelect: (PlayerHudStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { onDismiss() }
    OwnTVPopup(onDismissRequest = onDismiss, stageLayout = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StageColors.Scrim)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            StageMenu(
                modifier = Modifier
                    .width(620.mpx)
                    .trapAllFocusExit()
                    .focusGroup(),
            ) {
                StageMenuHeader(
                    title = PlayerStyleCopy.dialogTitle,
                    subtitle = PlayerStyleCopy.dialogSubtitle,
                )
                PlayerHudStyle.entries.forEach { style ->
                    val selected = style == current
                    StageMenuItem(
                        text = style.displayName,
                        icon = OwnTVIcon.SPARKLE,
                        value = style.tagline,
                        checked = selected,
                        onClick = { onSelect(style) },
                        modifier = if (selected) Modifier.focusRequester(focus) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.Playhead(frac: Float) {
    Box(Modifier.fillMaxWidth(frac), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(hudAccent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(hudAccent))
        }
    }
}

@Composable
internal fun SeekBar(
    positionMs: Long, durationMs: Long, bufferedMs: Long, stepMs: Long, onSeek: (Long) -> Unit, focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    onSeekTo: ((Long) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var scrubTargetMs by remember { mutableStateOf<Long?>(null) }
    var scrubTick by remember { mutableIntStateOf(0) }

    // Accumulate rapid Left/Right taps on the seek bar into one clean jump after 280ms quiet (or immediately on OK).
    LaunchedEffect(scrubTick) {
        if (scrubTick == 0) return@LaunchedEffect
        delay(280L)
        val target = scrubTargetMs ?: return@LaunchedEffect
        if (onSeekTo != null) onSeekTo(target) else onSeek(target - positionMs)
        delay(350L)
        if (scrubTargetMs == target) scrubTargetMs = null
    }
    LaunchedEffect(focused) {
        if (!focused) {
            val target = scrubTargetMs
            if (target != null) {
                if (onSeekTo != null) onSeekTo(target) else onSeek(target - positionMs)
                scrubTargetMs = null
            }
        }
    }

    val shownPosMs = scrubTargetMs ?: positionMs
    val frac = if (durationMs > 0) (shownPosMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val bufferedFrac = if (durationMs > 0) (bufferedMs.toFloat() / durationMs).coerceIn(frac, 1f) else frac
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier.fillMaxWidth().height(24.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (upFocus != null) Modifier.focusProperties { up = upFocus } else Modifier)
                .onKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown) when (e.key) {
                        Key.DirectionLeft -> {
                            val base = scrubTargetMs ?: positionMs
                            val maxPos = (durationMs - 1_000L).coerceAtLeast(0L)
                            scrubTargetMs = (base - stepMs).coerceIn(0L, maxPos)
                            scrubTick++
                            true
                        }
                        Key.DirectionRight -> {
                            val base = scrubTargetMs ?: positionMs
                            val maxPos = (durationMs - 1_000L).coerceAtLeast(0L)
                            scrubTargetMs = (base + stepMs).coerceIn(0L, maxPos)
                            scrubTick++
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            val target = scrubTargetMs
                            if (target != null) {
                                if (onSeekTo != null) onSeekTo(target) else onSeek(target - positionMs)
                                scrubTargetMs = null
                                true
                            } else false
                        }
                        else -> false
                    } else false
                }
                .focusable(interactionSource = interaction),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(if (focused) 6.dp else 4.dp).clip(RoundedCornerShape(50)).background(hudInk.copy(alpha = if (focused) 0.36f else 0.20f))) {
                Box(Modifier.fillMaxWidth(bufferedFrac).fillMaxHeight().clip(RoundedCornerShape(50)).background(hudInk.copy(alpha = 0.28f)))
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(hudAccent))
            }
            if (focused) {
                Playhead(frac)
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.atFraction(frac).offset(y = (-32).dp).clip(RoundedCornerShape(8.dp)).background(Color(0xE60C0E14)).padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            formatTime(shownPosMs.coerceAtLeast(0L)),
                            style = tv.own.owntv.ui.theme.stageText(21, 700).copy(textDirection = TextDirection.Content),
                            color = hudInk,
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.atFraction(fraction: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val width = constraints.maxWidth
    val x = (fraction * width - placeable.width / 2f).roundToInt()
        .coerceIn(0, (width - placeable.width).coerceAtLeast(0))
    layout(width, placeable.height) { placeable.place(x, 0) }
}

internal const val LIVE_SCRUB_STEP_SEC = 60

@Composable
internal fun LiveTimelineBar(
    offsetSec: Int,
    programmes: List<LiveProgramme>,
    liveEdgeMs: Long,
    onScrub: (Int) -> Unit,
    focusRequester: FocusRequester? = null,
    gaps: () -> List<LongRange> = { emptyList() },
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val frac = offsetFrac(offsetSec)
    val ticks = remember(programmes, liveEdgeMs / 60_000L) { liveTicks(programmes, liveEdgeMs) }
    val here = remember(programmes, liveEdgeMs / 60_000L, offsetSec) { programmeAt(programmes, liveEdgeMs, offsetSec) }
    val clock = rememberSystemTimeFormatter()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier.fillMaxWidth().height(24.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown) when (e.key) {
                        Key.DirectionLeft -> { onScrub(LIVE_SCRUB_STEP_SEC); true }
                        Key.DirectionRight -> { onScrub(-LIVE_SCRUB_STEP_SEC); true }
                        else -> false
                    } else false
                }
                .focusable(interactionSource = interaction),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(if (focused) 6.dp else 4.dp).clip(RoundedCornerShape(50)).background(hudInk.copy(alpha = if (focused) 0.36f else 0.20f))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(hudAccent))
            }
            liveGapSpans(gaps(), liveEdgeMs).forEach { span ->
                Box(Modifier.fillMaxWidth(span.endFrac), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        Modifier.fillMaxWidth((span.endFrac - span.startFrac) / span.endFrac)
                            .height(if (focused) 6.dp else 4.dp)
                            .background(hudShade(0.75f)),
                    )
                }
            }
            val hereStartFrac = here?.let { offsetFrac(((liveEdgeMs - it.startMs) / 1000L).toInt()) }
            ticks.forEach { tick ->
                if (tick.startFrac <= 0f || tick.startFrac >= 1f) return@forEach
                val current = tick.startFrac == hereStartFrac
                Box(Modifier.fillMaxWidth(tick.startFrac), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        Modifier.width(if (current) 2.dp else 1.dp).height(if (focused) 12.dp else 10.dp)
                            .background(hudInk.copy(alpha = if (current) 0.85f else 0.35f)),
                    )
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(hudAccent))
            }
            if (focused) {
                Playhead(frac)
                Box(Modifier.fillMaxWidth(frac), contentAlignment = Alignment.CenterEnd) {
                    Box(Modifier.padding(bottom = 30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xE60C0E14)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        val atClock = clock(liveEdgeMs - offsetSec.coerceAtLeast(0) * 1000L)
                        Text(
                            when {
                                here != null -> stringResource(R.string.player_live_scrub_at, atClock, here.title)
                                offsetSec <= 1 -> atClock
                                else -> stringResource(R.string.player_live_offset, mmss(offsetSec))
                            },
                            style = tv.own.owntv.ui.theme.stageText(21, 700).copy(textDirection = TextDirection.Content),
                            color = hudInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 320.dp),
                        )
                    }
                }
            }
        }
    }
}
