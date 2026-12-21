package app.done.dynamic.features.epg

import app.done.dynamic.ui.theme.stageTone
import app.done.dynamic.ui.theme.LocalStagePalette
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import app.done.dynamic.ui.components.chNavPaging
import app.done.dynamic.ui.components.jumpLazyListTo
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.EpgProgrammeEntity
import app.done.dynamic.core.epg.displayLogoUrl
import app.done.dynamic.core.settings.SettingsRepository
import app.done.dynamic.features.home.durationText
import app.done.dynamic.features.live.LivePlate
import app.done.dynamic.player.EpgHeaderStyle
import app.done.dynamic.player.PlayerStyleCopy
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.DOnePopup
import app.done.dynamic.ui.components.DOneSpinner
import app.done.dynamic.ui.components.longPressMenuGuard
import app.done.dynamic.ui.components.trapAllFocusExit
import app.done.dynamic.ui.format.rememberSystemTimeFormatter
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageGroupLabel
import app.done.dynamic.ui.stage.StageMenu
import app.done.dynamic.ui.stage.StageMenuHeader
import app.done.dynamic.ui.stage.StageMenuItem
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.stage.StageSwitch
import app.done.dynamic.ui.stage.StageTool
import app.done.dynamic.ui.stage.drawInnerRing
import app.done.dynamic.ui.stage.stageFocusLook
import app.done.dynamic.ui.stage.stageGlass
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.mpxSp
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

private const val Tabular = "tnum"

/** Frameless PNG channel logo for the EPG rows and headers — no box, no border, soft halo for dark logos. */
@Composable
internal fun GuideFramelessLogo(
    logoUrl: String?,
    title: String?,
    height: Dp,
    maxWidth: Dp,
    modifier: Modifier = Modifier,
    fallbackLogoUrl: String? = null,
) {
    val a = stageAccent
    val primaryUrl = logoUrl?.trim()?.takeIf { it.isNotEmpty() }
    val secondaryUrl = fallbackLogoUrl?.trim()?.takeIf { it.isNotEmpty() && it != primaryUrl }
    // 0 = primary clean logo, 1 = primary raw without transform, 2 = secondary fallback URL, 3 = monogram text
    var attempt by remember(primaryUrl, secondaryUrl) { mutableIntStateOf(if (primaryUrl != null) 0 else if (secondaryUrl != null) 2 else 3) }
    val activeUrl = when (attempt) {
        0, 1 -> primaryUrl
        2 -> secondaryUrl
        else -> null
    }
    val cleanModel = if (attempt == 0) app.done.dynamic.ui.components.rememberCleanLogoModel(activeUrl) else app.done.dynamic.ui.components.rememberSizedLogoModel(activeUrl)
    Box(
        modifier = modifier
            .width(maxWidth)
            .height(height),
        contentAlignment = Alignment.Center,
    ) {
        if (cleanModel != null && attempt < 3) {
            AsyncImage(
                model = cleanModel,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                onError = {
                    attempt = when {
                        attempt == 0 -> 1
                        attempt == 1 && secondaryUrl != null -> 2
                        else -> 3
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                (title ?: "?").take(3).uppercase(),
                style = stageText(16, 800),
                color = a.accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

/** Compact live clock integrated inside the EPG header. */
@Composable
internal fun GuideHeaderClock(modifier: Modifier = Modifier) {
    val formatTime = rememberSystemTimeFormatter()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            nowMs = System.currentTimeMillis()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.mpx))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 14.mpx, vertical = 6.mpx),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            formatTime(nowMs),
            style = stageText(22, 700).copy(fontFeatureSettings = Tabular),
            color = StageColors.Text,
            maxLines = 1,
        )
    }
}

@Composable
internal fun GuideVideo(
    channel: ChannelEntity?,
    channelLine: String?,
    nowTitle: String?,
    previewEngine: app.done.dynamic.player.LivePreviewEngine,
    showVideo: Boolean,
    modifier: Modifier = Modifier,
    unified: Boolean = false,
) {
    val previewState by previewEngine.state.collectAsStateWithLifecycle()
    val playing = showVideo && previewState != app.done.dynamic.player.LivePreviewEngine.State.ERROR &&
        previewState != app.done.dynamic.player.LivePreviewEngine.State.IDLE
    val r = if (unified) 16.mpx else 22.mpx
    Box(
        modifier
            .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(r))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (channel != null) {
            GuideFramelessLogo(
                logoUrl = channel.displayLogoUrl,
                title = channel.name,
                height = if (unified) 74.mpx else 108.mpx,
                maxWidth = if (unified) 170.mpx else 240.mpx,
            )
        }
        if (playing) app.done.dynamic.player.ExoPreviewSurface(engine = previewEngine, modifier = Modifier.fillMaxSize())
        if (showVideo && previewState == app.done.dynamic.player.LivePreviewEngine.State.LOADING) DOneSpinner(sizeDp = 24)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.54f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        Box(Modifier.fillMaxSize().drawBehind { drawInnerRing(Color.White.copy(alpha = 0.10f), 1.mpx.toPx(), r.toPx()) })
        if (channel != null) {
            Text(
                buildAnnotatedString {
                    append(channelLine.orEmpty())
                    if (!nowTitle.isNullOrBlank()) {
                        withStyle(SpanStyle(color = StageColors.Muted, fontWeight = FontWeight.SemiBold)) {
                            append(" · $nowTitle")
                        }
                    }
                },
                style = stageText(if (unified) 15 else 18, 700),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = if (unified) 14.mpx else 20.mpx,
                        end = if (unified) 14.mpx else 20.mpx,
                        bottom = if (unified) 11.mpx else 15.mpx,
                    ),
            )
        }
    }
}

@Composable
internal fun programmeEyebrow(p: EpgProgrammeEntity, channelName: String, now: Long): String {
    val formatTime = rememberSystemTimeFormatter()
    val range = stringResource(R.string.content_live_time_range_plain, formatTime(p.startMs), formatTime(p.stopMs))
    val lead = when {
        p.startMs > now -> stringResource(R.string.content_epg_starts_in, durationText(((p.startMs - now) + 59_999) / 60_000))
        p.stopMs > now -> "AHORA"
        else -> null
    }
    val length = ((p.stopMs - p.startMs) / 60_000L).toInt().takeIf { it > 0 }?.let { stringResource(R.string.player_duration_minutes, it) }
    return listOfNotNull(lead, range, length, channelName).joinToString(" · ")
}

@Composable
internal fun programmeDetailsLine(p: EpgProgrammeEntity): String? {
    val d = p.details
    val length = d.lengthMin?.let { stringResource(R.string.player_duration_minutes, it) }
    return (d.categoryList + listOfNotNull(d.episode, d.year?.toString(), d.rating, length))
        .takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
internal fun GuideProgrammeBlock(
    eyebrow: String?,
    title: String?,
    details: String?,
    synopsis: String?,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    compact: Boolean = false,
    panoramic: Boolean = false,
) {
    val a = stageAccent
    Column(modifier.clipToBounds()) {
        if (eyebrow != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.mpx), verticalAlignment = Alignment.CenterVertically) {
                DOneIcon(DOneIcon.CLOCK, a.accent, Modifier.size(if (compact || panoramic) 15.mpx else 18.mpx))
                Text(
                    eyebrow,
                    style = stageText(if (compact || panoramic) 16 else 18, 700, 0.02.em),
                    color = a.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (title != null) {
            Text(
                title,
                style = stageText(
                    when {
                        panoramic -> 26
                        compact -> 30
                        else -> 36
                    },
                    800,
                    (if (compact || panoramic) -0.6f else -0.9f).mpxSp,
                ),
                color = StageColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    top = if (panoramic) 4.mpx else if (compact) 6.mpx else 9.mpx,
                    bottom = if (panoramic) 2.mpx else 4.mpx,
                ),
            )
        }
        if (!panoramic && details != null) {
            Text(
                details,
                style = stageText(if (compact) 16 else 18, 400),
                color = StageColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (progress != null) {
            Box(
                Modifier
                    .padding(top = if (panoramic) 5.mpx else 8.mpx)
                    .widthIn(max = if (compact || panoramic) 300.mpx else 380.mpx)
                    .fillMaxWidth()
                    .height(4.mpx)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(a.accent),
                )
            }
        }
        if (!synopsis.isNullOrBlank()) {
            Text(
                synopsis,
                style = stageText(if (compact || panoramic) 16 else 18, 400).copy(lineHeight = (if (compact || panoramic) 22f else 27f).mpxSp),
                color = stageTone(Color(0xFFCCD6D2), StageColors.Body),
                maxLines = if (panoramic) 1 else if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 1000.mpx)
                    .padding(top = if (panoramic) 5.mpx else 8.mpx),
            )
        }
    }
}

@Composable
internal fun GuideRuler(
    windowStart: Long,
    windowEnd: Long,
    now: Long,
    scrollPx: () -> Int,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberSystemTimeFormatter()
    val a = stageAccent
    val slotMs = GuideGridDefaults.SlotMin * 60_000L
    val first = windowStart + (slotMs - windowStart % slotMs) % slotMs
    val times = generateSequence(first) { it + slotMs }.takeWhile { it < windowEnd }
        .filter { kotlin.math.abs(it - now) > 10 * 60_000L }.toList()
    val nowIn = now in windowStart..windowEnd
    Layout(
        modifier = modifier.clipToBounds(),
        content = {
            times.forEach { t ->
                Text(formatTime(t), style = stageText(17, 700).copy(fontFeatureSettings = Tabular), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (nowIn) {
                val chipInk = if (a.accent.luminance() > 0.42f) Color(0xFF061014) else Color.White
                Text(
                    formatTime(now), style = stageText(15, 800).copy(fontFeatureSettings = Tabular), color = chipInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.background(a.accent, RoundedCornerShape(8.mpx)).padding(horizontal = 9.mpx, vertical = 3.mpx),
                )
            }
        },
    ) { measurables, constraints ->
        val scrollPx = scrollPx()
        val ppm = GuideGridDefaults.PxPerMin.toPx()
        val chipShift = 34.mpx.toPx()
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, pl ->
                val isChip = nowIn && i == placeables.lastIndex
                val t = if (isChip) now else times[i]
                val rawX = ((t - windowStart) / 60_000f * ppm - scrollPx - if (isChip) chipShift else 0f).toInt()
                val x = if (isChip) {
                    rawX.coerceIn(0, (constraints.maxWidth - pl.width).coerceAtLeast(0))
                } else {
                    rawX
                }
                // Never clip the leading digit of a time label (e.g. "12:30" becoming "2:30").
                if (!isChip && (x < 0 || x + pl.width > constraints.maxWidth)) return@forEachIndexed
                if (isChip && (x + pl.width <= 0 || x >= constraints.maxWidth)) return@forEachIndexed
                pl.place(IntOffset(x, if (isChip) 2.mpx.roundToPx() else 5.mpx.roundToPx()))
            }
        }
    }
}

/** Channel label column using a larger frameless PNG logo without any container box. */
@Composable
internal fun GuideChannelLabel(channel: ChannelEntity, name: String, dot: Color?, selected: Boolean, numberWidth: Dp, modifier: Modifier = Modifier) {
    val a = stageAccent
    Row(
        modifier.padding(start = 6.mpx, end = 6.mpx),
        horizontalArrangement = Arrangement.spacedBy(10.mpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(6.mpx).background(dot, RoundedCornerShape(50)))
        }
        Text(
            channel.number?.toString().orEmpty(),
            style = stageText(17, 700).copy(fontFeatureSettings = Tabular),
            color = if (selected) a.accent else StageColors.Dim,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(numberWidth),
        )
        GuideFramelessLogo(
            logoUrl = channel.displayLogoUrl,
            fallbackLogoUrl = channel.logoUrl,
            title = name,
            height = if (selected) 48.mpx else 44.mpx,
            maxWidth = 86.mpx,
        )
        Text(
            name,
            style = stageText(18, 700),
            color = if (selected) a.accent else StageColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (channel.catchup) DOneIcon(DOneIcon.REWIND, if (selected) a.accent else StageColors.Dim, Modifier.padding(end = 6.mpx).size(18.mpx))
    }
}

internal fun Modifier.guideNowLine(accent: Color): Modifier = drawBehind {
    val w = 3.mpx.toPx()
    drawRoundRect(accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2f))
}

// ---------------------------------------------------------------------------------------------
// Menus
// ---------------------------------------------------------------------------------------------

@Composable
internal fun GuideMenuHost(x: Float, top: Dp, width: Dp, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler { onDismiss() }
    DOnePopup(onDismissRequest = onDismiss, stageLayout = true) {
        BoxWithConstraints(Modifier.fillMaxSize().background(StageColors.Scrim).longPressMenuGuard()) {
            StageMenu(
                Modifier
                    .padding(start = (maxWidth * (x / 1920f)).coerceAtMost(maxWidth - width), top = top, bottom = 24.mpx)
                    .width(width)
                    .verticalScroll(rememberScrollState())
                    .trapAllFocusExit()
                    .focusGroup(),
                content = content,
            )
        }
    }
}

internal class GuideProgrammeActions(
    val reminderSet: Boolean,
    val onReminder: (() -> Unit)?,
    val onWatchChannel: () -> Unit,
    val onWatchFromStart: (() -> Unit)?,
    val startsAt: Long,
    val catchupPlayer: SettingsRepository.CatchupPlayer,
    val onCatchupPlayer: (SettingsRepository.CatchupPlayer) -> Unit,
    val recordLabel: String,
    val onRecord: (() -> Unit)?,
    val seriesActive: Boolean,
    val onSeries: (() -> Unit)?,
    val onRecordFromCatchup: (() -> Unit)?,
    val isFavorite: Boolean,
    val onFavorite: () -> Unit,
    val epgOffsetValue: String?,
    val onEpgOffset: (() -> Unit)?,
)

@Composable
internal fun guideProgrammeActions(
    vm: EpgViewModel,
    ch: ChannelEntity,
    p: EpgProgrammeEntity,
    now: Long,
    onWatch: () -> Unit,
    onPlayFromStart: () -> Unit,
    onEpgOffset: () -> Unit,
): GuideProgrammeActions {
    val recordingRows by vm.recordingRows.collectAsStateWithLifecycle()
    val reminderRows by vm.reminderRows.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteChannelIds.collectAsStateWithLifecycle()
    val catchupPlayer by vm.catchupPlayer.collectAsStateWithLifecycle()
    val recording = remember(recordingRows, ch.id, p.startMs) { vm.recordingFor(ch, p) }
    val seriesRule by androidx.compose.runtime.produceState<app.done.dynamic.core.database.entity.RecordingRuleEntity?>(null, ch.id, p.title, recordingRows) {
        value = vm.seriesRuleFor(ch, p)
    }
    val canCatchup = vm.canCatchup(ch, p, now)
    val upcoming = p.stopMs > now
    val status = recording?.status
    return GuideProgrammeActions(
        reminderSet = reminderRows.any { it.channelId == ch.id && it.startMs == p.startMs },
        onReminder = if (p.startMs > now) ({ vm.toggleReminder(ch, p) }) else null,
        onWatchChannel = onWatch,
        onWatchFromStart = if (canCatchup) onPlayFromStart else null,
        startsAt = p.startMs,
        catchupPlayer = catchupPlayer,
        onCatchupPlayer = vm::setCatchupPlayer,
        recordLabel = stringResource(
            when (status) {
                app.done.dynamic.core.model.RecordingStatus.RECORDING -> R.string.recording_stop
                app.done.dynamic.core.model.RecordingStatus.SCHEDULED -> R.string.common_cancel
                else -> R.string.recording_record
            },
        ),
        onRecord = when (status) {
            app.done.dynamic.core.model.RecordingStatus.RECORDING -> ({ vm.stopRecording(recording) })
            app.done.dynamic.core.model.RecordingStatus.SCHEDULED -> ({ vm.cancelRecording(recording) })
            else -> if (upcoming) ({ vm.record(ch, p) }) else null
        },
        seriesActive = seriesRule != null,
        onSeries = if (upcoming) ({ seriesRule?.let { vm.stopSeries(it) } ?: vm.recordSeries(ch, p) }) else null,
        onRecordFromCatchup = if (!upcoming && canCatchup && recording == null) ({ vm.record(ch, p) }) else null,
        isFavorite = ch.id in favoriteIds,
        onFavorite = { vm.toggleFavoriteChannel(ch) },
        epgOffsetValue = vm.currentEpgShift(ch)?.let { app.done.dynamic.features.live.liveEpgShiftLabel(it) }
            ?: stringResource(R.string.content_epg_offset_global_short),
        onEpgOffset = onEpgOffset,
    )
}

@Composable
internal fun GuideOrderMenu(
    current: SettingsRepository.GuideSort,
    onPick: (SettingsRepository.GuideSort) -> Unit,
    showEmpty: Boolean,
    onShowEmpty: (Boolean) -> Unit,
    showPreview: Boolean,
    onShowPreview: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    headerStyle: EpgHeaderStyle? = null,
    onToggleHeaderStyle: (() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val topPos = when (headerStyle) {
        EpgHeaderStyle.PANORAMIC -> 250.mpx
        EpgHeaderStyle.UNIFIED -> 340.mpx
        else -> 460.mpx
    }
    GuideMenuHost(x = 560f, top = topPos, width = 470.mpx, onDismiss = onDismiss) {
        StageMenuHeader(title = stringResource(R.string.content_epg_order_title), subtitle = stringResource(R.string.content_epg_order_hint))
        GuideSortOrder.forEach { (sort, icon) ->
            StageMenuItem(
                text = guideSortLabel(sort), icon = icon, checked = sort == current || (sort == SettingsRepository.GuideSort.PROVIDER && current == SettingsRepository.GuideSort.LIVE_TV),
                onClick = { onPick(sort); onDismiss() },
                modifier = if (sort == current || (sort == SettingsRepository.GuideSort.PROVIDER && current == SettingsRepository.GuideSort.LIVE_TV)) Modifier.focusRequester(focus) else Modifier,
            )
        }
        StageGroupLabel(stringResource(R.string.content_menu_group_show).uppercase(androidx.compose.ui.text.intl.Locale.current.platformLocale))
        StageMenuItem(
            text = stringResource(R.string.content_epg_show_empty), icon = DOneIcon.EYE_OFF,
            value = stringResource(if (showEmpty) R.string.common_on else R.string.common_off),
            onClick = { onShowEmpty(!showEmpty); onDismiss() },
        )
        StageMenuItem(
            text = stringResource(R.string.content_epg_show_preview), icon = DOneIcon.VIDEO,
            value = stringResource(if (showPreview) R.string.common_on else R.string.common_off),
            onClick = { onShowPreview(!showPreview); onDismiss() },
        )
        if (headerStyle != null && onToggleHeaderStyle != null) {
            StageMenuItem(
                text = PlayerStyleCopy.epgHeaderToolLabel,
                icon = DOneIcon.LIST_GRID,
                value = headerStyle.shortLabel,
                onClick = { onToggleHeaderStyle(); onDismiss() },
            )
        }
    }
}

@Composable
internal fun GuideHeaderStyleMenu(
    current: EpgHeaderStyle,
    onPick: (EpgHeaderStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val topPos = when (current) {
        EpgHeaderStyle.PANORAMIC -> 250.mpx
        EpgHeaderStyle.UNIFIED -> 340.mpx
        else -> 460.mpx
    }
    GuideMenuHost(x = 760f, top = topPos, width = 560.mpx, onDismiss = onDismiss) {
        StageMenuHeader(
            title = PlayerStyleCopy.epgHeaderDialogTitle,
            subtitle = PlayerStyleCopy.epgHeaderDialogSubtitle,
        )
        EpgHeaderStyle.entries.forEach { style ->
            val selected = style == current
            StageMenuItem(
                text = style.displayName,
                icon = DOneIcon.LIST_GRID,
                value = style.tagline,
                checked = selected,
                onClick = { onPick(style); onDismiss() },
                modifier = if (selected) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
}

private val GuideSortOrder = listOf(
    SettingsRepository.GuideSort.PROVIDER to DOneIcon.SORT,
    SettingsRepository.GuideSort.ALPHA to DOneIcon.SORT,
    SettingsRepository.GuideSort.CATCHUP to DOneIcon.REWIND,
    SettingsRepository.GuideSort.FAVORITES to DOneIcon.FAVORITE,
)

@Composable
internal fun guideSortLabel(sort: SettingsRepository.GuideSort): String = stringResource(
    when (sort) {
        SettingsRepository.GuideSort.LIVE_TV, SettingsRepository.GuideSort.PROVIDER -> R.string.content_epg_sort_provider
        SettingsRepository.GuideSort.ALPHA -> R.string.content_epg_sort_alpha
        SettingsRepository.GuideSort.CATCHUP -> R.string.content_epg_sort_catchup_first
        SettingsRepository.GuideSort.FAVORITES -> R.string.content_epg_sort_favorites_first
    },
)

@Composable
internal fun GuideDayMenu(days: List<Long>, currentDay: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    GuideMenuHost(x = 250f, top = 360.mpx, width = 400.mpx, onDismiss = onDismiss) {
        days.forEach { day ->
            StageMenuItem(
                text = guideDayLabel(day), icon = DOneIcon.CALENDAR, checked = day == currentDay,
                onClick = { onPick(day); onDismiss() },
                modifier = if (day == currentDay) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
}

@Composable
internal fun guideDayLabel(day: Long): String {
    val today = localMidnight(System.currentTimeMillis())
    val formatDay = app.done.dynamic.ui.format.rememberBestDateFormatter("EEEdMMM")
    return when ((day - today) / DAY_MS_APPROX) {
        0L -> stringResource(R.string.content_epg_today)
        1L -> stringResource(R.string.content_epg_tomorrow)
        -1L -> stringResource(R.string.content_epg_yesterday)
        else -> formatDay(day)
    }
}

private const val DAY_MS_APPROX = 24L * 60 * 60 * 1000

internal fun localMidnight(ms: Long): Long = java.util.Calendar.getInstance().apply {
    timeInMillis = ms
    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
internal fun GuideCatchupChooser(onInternal: () -> Unit, onExternal: () -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    GuideMenuHost(x = 750f, top = 400.mpx, width = 470.mpx, onDismiss = onDismiss) {
        StageMenuHeader(title = stringResource(R.string.settings_catchup_player), subtitle = stringResource(R.string.content_epg_player_choice_description))
        StageMenuItem(text = stringResource(R.string.content_epg_own_player), icon = DOneIcon.PLAY, onClick = { onDismiss(); onInternal() }, modifier = Modifier.focusRequester(focus))
        StageMenuItem(text = stringResource(R.string.content_epg_external_player), icon = DOneIcon.EXTERNAL, onClick = { onDismiss(); onExternal() })
    }
}

@Composable
internal fun reminderEyebrow(reminder: app.done.dynamic.core.database.entity.ReminderEntity): String = programmeEyebrow(
    EpgProgrammeEntity(sourceId = 0, epgChannelId = "", startMs = reminder.startMs, stopMs = reminder.stopMs, title = reminder.title),
    reminder.channelName,
    System.currentTimeMillis(),
)

@Composable
internal fun ReminderPrompt(
    reminder: app.done.dynamic.core.database.entity.ReminderEntity,
    onWatch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val a = stageAccent
    val focus = remember { FocusRequester() }
    LaunchedEffect(reminder.id) { delay(60); runCatching { focus.requestFocus() } }
    BackHandler { onDismiss() }
    val eyebrow = reminderEyebrow(reminder)
    DOnePopup(onDismissRequest = onDismiss, stageLayout = true) {
        Box(Modifier.fillMaxSize().background(StageColors.Scrim), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(760.mpx)
                    .stageGlass(30.mpx, overContent = true)
                    .padding(30.mpx)
                    .trapAllFocusExit()
                    .focusGroup(),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.mpx), verticalAlignment = Alignment.CenterVertically) {
                    DOneIcon(DOneIcon.BELL, a.accent, Modifier.size(18.mpx))
                    Text(eyebrow, style = stageText(18, 700, 0.02.em), color = a.accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    reminder.title, style = stageText(38, 800), color = StageColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.mpx, bottom = 24.mpx),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.mpx)) {
                    StageButton(
                        stringResource(R.string.content_epg_watch_channel), onClick = onWatch, icon = DOneIcon.LIVE_TV,
                        height = 56.mpx, textSize = 19, modifier = Modifier.focusRequester(focus),
                    )
                    StageButton(stringResource(R.string.common_dismiss), onClick = onDismiss, height = 56.mpx, textSize = 19)
                }
            }
        }
    }
}
