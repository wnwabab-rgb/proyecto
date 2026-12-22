package app.done.dynamic.features.shell.components

import androidx.compose.ui.unit.em
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import coil3.request.allowHardware
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.EpgProgrammeEntity
import app.done.dynamic.core.epg.displayLogoUrl
import app.done.dynamic.core.i18n.HorizontalDirection
import app.done.dynamic.core.i18n.horizontalDirection
import app.done.dynamic.core.live.ProviderTags
import app.done.dynamic.core.parser.XtEpgEntry
import app.done.dynamic.features.epg.EpgViewModel
import app.done.dynamic.features.epg.GuideFramelessLogo
import app.done.dynamic.features.home.relativeLastWatchedLabel
import app.done.dynamic.features.live.LiveStageRow
import app.done.dynamic.features.settings.SettingsViewModel
import app.done.dynamic.ui.components.chNavPaging
import app.done.dynamic.ui.components.trapAllFocusExit
import app.done.dynamic.ui.components.jumpLazyListTo
import app.done.dynamic.ui.format.rememberSystemTimeFormatter
import app.done.dynamic.ui.stage.PlaylistMark
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageKeyHints
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.stage.stageGlass
import app.done.dynamic.ui.stage.stageSelectedBar
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.StageRadii
import app.done.dynamic.ui.theme.gradientWash
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

@Composable
fun ChannelListOverlay(
    channels: List<ChannelEntity>,
    currentId: Long?,
    onSelect: (ChannelEntity) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    nowProgrammes: Map<Long, XtEpgEntry> = emptyMap(),
    nowPlaying: Map<Long, String> = emptyMap(),
    favoriteIds: Set<Long> = emptySet(),
    playlistMarks: Map<Long, PlaylistMark> = emptyMap(),
    title: String? = null,
    alignEnd: Boolean = false,
    showNumbers: Boolean = true,
    watchedAt: Map<Long, Long>? = null,
    onOpenCategories: (() -> Unit)? = null,
    onToggleFavorite: ((ChannelEntity) -> Unit)? = null,
    onMinute: (List<ChannelEntity>) -> Unit = {},
    initialFocusId: Long? = null,
    onFocusChannelChanged: ((ChannelEntity) -> Unit)? = null,
) {
    val history = watchedAt != null
    val playingIndex = remember(channels, currentId) { channels.indexOfFirst { it.id == currentId } }
    val restoredIndex = remember(channels, initialFocusId) {
        initialFocusId?.let { id -> channels.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
    }
    val currentIndex = remember(channels, playingIndex, restoredIndex, history) {
        when {
            restoredIndex != null -> restoredIndex
            history && playingIndex == 0 && channels.size > 1 -> 1
            else -> playingIndex.coerceAtLeast(0)
        }
    }
    var focusedChannel by remember(channels, currentIndex) { mutableStateOf(channels.getOrNull(currentIndex)) }
    BackHandler { onDismiss() }

    val epgVm: EpgViewModel = koinViewModel()
    val overlayClockMs = app.done.dynamic.features.live.rememberMinuteClock()
    val focusedProgrammes by produceState<List<EpgProgrammeEntity>>(emptyList(), focusedChannel?.id) {
        val ch = focusedChannel ?: run { value = emptyList(); return@produceState }
        val cached = epgVm.cachedProgrammes(ch)
        if (cached != null) {
            value = cached
            return@produceState
        }
        delay(90)
        value = epgVm.programmesFor(ch)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .trapAllFocusExit()
            .focusGroup()
            .background(Color.Black.copy(alpha = 0.72f)),
    ) {
        val channelPanelFocus = remember { FocusRequester() }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.mpx, vertical = 14.mpx),
            horizontalArrangement = Arrangement.spacedBy(10.mpx),
        ) {
            ChannelListPanel(
                channels = channels,
                currentId = currentId,
                entryIndex = currentIndex,
                onSelect = onSelect,
                nowProgrammes = nowProgrammes,
                nowPlaying = nowPlaying,
                favoriteIds = favoriteIds,
                playlistMarks = playlistMarks,
                title = title,
                showNumbers = showNumbers,
                watchedAt = watchedAt,
                focusTarget = channelPanelFocus,
                onFocusChannel = { focusedChannel = it; onFocusChannelChanged?.invoke(it) },
                onMinute = onMinute,
                outward = if (alignEnd) HorizontalDirection.END else HorizontalDirection.START,
                onOutward = if (!alignEnd && onOpenCategories != null) onOpenCategories else onDismiss,
                outwardHint = null,
                onToggleFavorite = onToggleFavorite,
                onNavigateToSchedule = null,
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(0.56f),
            )

            // Unified right EPG column matching Emisiones en directo & Radio (pure hairlines, zero outer boxes)
            val ch = focusedChannel
            if (ch != null && !history) {
                Box(
                    Modifier
                        .width(1.mpx)
                        .fillMaxHeight()
                        .padding(vertical = 18.mpx)
                        .background(Color.White.copy(alpha = 0.10f)),
                )
                val formatTime = rememberSystemTimeFormatter()
                val accent = stageAccent.accent
                val nowProg = focusedProgrammes.firstOrNull { overlayClockMs in it.startMs until it.stopMs }
                val fallbackNow = nowProgrammes[ch.id]
                val upcoming = focusedProgrammes.filter { it.startMs >= overlayClockMs }.take(7)
                val titleNow = nowProg?.title ?: fallbackNow?.title ?: nowPlaying[ch.id]
                val startMs = nowProg?.startMs ?: fallbackNow?.startMs ?: 0L
                val stopMs = nowProg?.stopMs ?: fallbackNow?.stopMs ?: 0L
                val progImageUrl = remember(ch.epgChannelId, startMs, titleNow) {
                    if (titleNow.isNullOrBlank()) null
                    else app.done.dynamic.core.epg.EpgProgrammeIcons.find(ch.epgChannelId, startMs, titleNow)
                }

                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.44f),
                    verticalArrangement = Arrangement.spacedBy(0.mpx),
                ) {
                    // Top borderless section: channel + programme + optional hardware EPG image + progress
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.mpx, vertical = 20.mpx),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.mpx),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(Modifier.weight(1f)) {
                                val numPrefix = if (showNumbers && ch.number != null) "CH ${ch.number} · " else ""
                                Text(
                                    text = "$numPrefix${ProviderTags.parse(ch.name).name}",
                                    style = stageText(18, 700),
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!titleNow.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.mpx))
                                    Text(
                                        text = titleNow,
                                        style = stageText(30, 800),
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (stopMs > startMs && startMs > 0L) {
                                        val durMin = ((stopMs - startMs) / 60_000L).coerceAtLeast(1L)
                                        val durText = if (durMin >= 60L) "${durMin / 60}h ${(durMin % 60).toString().padStart(2, '0')}m" else "${durMin}m"
                                        Spacer(Modifier.height(6.mpx))
                                        Text(
                                            text = "${formatTime(startMs)} - ${formatTime(stopMs)}  ·  $durText",
                                            style = stageText(17, 600),
                                            color = StageColors.Muted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            if (!progImageUrl.isNullOrBlank()) {
                                val imgCtx = coil3.compose.LocalPlatformContext.current
                                val imgReq = remember(progImageUrl, imgCtx) {
                                    coil3.request.ImageRequest.Builder(imgCtx)
                                        .data(progImageUrl)
                                        .size(288, 162)
                                        .scale(coil3.size.Scale.FIT)
                                        .precision(coil3.size.Precision.INEXACT)
                                        .memoryCacheKey("epg_hw_288_$progImageUrl")
                                        .allowHardware(true)
                                        .build()
                                }
                                coil3.compose.AsyncImage(
                                    model = imgReq,
                                    contentDescription = titleNow,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    modifier = Modifier
                                        .size(288.mpx, 162.mpx)
                                        .clip(RoundedCornerShape(10.mpx)),
                                )
                            }
                        }

                        if (!titleNow.isNullOrBlank()) {
                            val desc = nowProg?.description?.takeIf { it.isNotBlank() } ?: fallbackNow?.description?.takeIf { it.isNotBlank() }
                            if (!desc.isNullOrBlank()) {
                                Spacer(Modifier.height(10.mpx))
                                Text(
                                    text = desc,
                                    style = stageText(19, 400),
                                    color = Color(0xFFDCE4E1),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (stopMs > startMs && overlayClockMs in startMs until stopMs) {
                                val progress = ((overlayClockMs - startMs).toFloat() / (stopMs - startMs).toFloat()).coerceIn(0f, 1f)
                                val minsLeft = ((stopMs - overlayClockMs) / 60_000L).coerceAtLeast(1L)
                                Spacer(Modifier.height(14.mpx))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.mpx),
                                ) {
                                    app.done.dynamic.ui.stage.StageProgress(progress, Modifier.weight(1f), flat = true)
                                    Text(
                                        text = "${minsLeft}m",
                                        style = stageText(15, 600),
                                        color = StageColors.Muted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.height(8.mpx))
                            Text(
                                text = stringResource(R.string.content_epg_no_programme),
                                style = stageText(17, 400),
                                color = StageColors.Muted,
                            )
                        }
                    }

                    // Bottom borderless upcoming schedule: up to 7 items grouped by HOY / MANANA (same typography)
                    if (upcoming.isNotEmpty()) {
                        val todayKey = remember(overlayClockMs) {
                            val c = java.util.Calendar.getInstance().apply { timeInMillis = overlayClockMs }
                            c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
                        }
                        fun dayKeyOf(ms: Long): Int {
                            val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
                            return c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
                        }
                        val todayItems = upcoming.filter { dayKeyOf(it.startMs) <= todayKey }
                        val tomorrowItems = upcoming.filter { dayKeyOf(it.startMs) > todayKey }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.mpx)
                                .height(1.mpx)
                                .background(Color.White.copy(alpha = 0.10f)),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.mpx, vertical = 14.mpx),
                            verticalArrangement = Arrangement.spacedBy(10.mpx),
                        ) {
                            @Composable
                            fun renderOverlayProg(p: EpgProgrammeEntity) {
                                val inMin = ((p.startMs - overlayClockMs) / 60_000L).coerceAtLeast(1L)
                                val inText = if (inMin >= 60L) "en ${inMin / 60}h ${inMin % 60} min" else "en $inMin min"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.mpx),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = formatTime(p.startMs),
                                        style = stageText(23, 700),
                                        color = accent,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = p.title,
                                        style = stageText(25, 700),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = inText,
                                        style = stageText(19, 500),
                                        color = StageColors.Muted,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (todayItems.isNotEmpty()) {
                                Text(
                                    text = "HOY",
                                    style = stageText(13, 800, 0.12.em),
                                    color = StageColors.Dim,
                                    maxLines = 1,
                                )
                                todayItems.forEach { renderOverlayProg(it) }
                            }
                            if (tomorrowItems.isNotEmpty()) {
                                if (todayItems.isNotEmpty()) Spacer(Modifier.height(4.mpx))
                                Text(
                                    text = "MAÑANA",
                                    style = stageText(13, 800, 0.12.em),
                                    color = StageColors.Dim,
                                    maxLines = 1,
                                )
                                tomorrowItems.forEach { renderOverlayProg(it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChannelListPanel(
    channels: List<ChannelEntity>,
    currentId: Long?,
    entryIndex: Int,
    onSelect: (ChannelEntity) -> Unit,
    outward: HorizontalDirection,
    onOutward: () -> Unit,
    outwardHint: Pair<String, String>?,
    modifier: Modifier = Modifier,
    nowProgrammes: Map<Long, XtEpgEntry> = emptyMap(),
    nowPlaying: Map<Long, String> = emptyMap(),
    favoriteIds: Set<Long> = emptySet(),
    playlistMarks: Map<Long, PlaylistMark> = emptyMap(),
    title: String? = null,
    showNumbers: Boolean = true,
    watchedAt: Map<Long, Long>? = null,
    focusTarget: FocusRequester = remember { FocusRequester() },
    autoFocus: Boolean = true,
    onFocusChannel: (ChannelEntity) -> Unit = {},
    onToggleFavorite: ((ChannelEntity) -> Unit)? = null,
    onMinute: (List<ChannelEntity>) -> Unit = {},
    onNavigateToSchedule: (() -> Boolean)? = null,
) {
    val layoutDirection = LocalLayoutDirection.current
    val history = watchedAt != null
    val playingIndex = remember(channels, currentId) { channels.indexOfFirst { it.id == currentId } }
    val listState = rememberLazyListState()
    val listIdentity = remember(channels) {
        if (channels.isEmpty()) "0" else "${channels.size}:${channels.first().id}:${channels.last().id}"
    }
    var targetIndex by remember(listIdentity) { mutableIntStateOf(entryIndex) }
    var focusedIndex by remember(listIdentity) { mutableIntStateOf(entryIndex) }
    var listFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val nowMs = app.done.dynamic.features.live.rememberMinuteClock()
    val openedAt = remember { nowMs }
    LaunchedEffect(nowMs) {
        if (nowMs == openedAt) return@LaunchedEffect
        val onScreen = listState.layoutInfo.visibleItemsInfo.mapNotNull { channels.getOrNull(it.index) }
        if (onScreen.isNotEmpty()) onMinute(onScreen)
    }
    val settingsVm: SettingsViewModel = koinViewModel()
    val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
    val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
    val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
    LaunchedEffect(if (autoFocus) listIdentity else channels) {
        val idx = targetIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
        runCatching { listState.scrollToItem(idx) }
        if (autoFocus) {
            withFrameNanos { }
            runCatching { focusTarget.requestFocus() }
        }
    }

    val accent = stageAccent.accent
    Column(
        modifier = modifier
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    e.key.horizontalDirection(layoutDirection) == outward -> {
                        onOutward()
                        true
                    }
                    onNavigateToSchedule != null && e.key == Key.DirectionRight -> {
                        targetIndex = focusedIndex
                        onNavigateToSchedule()
                    }
                    else -> false
                }
            }
            .padding(horizontal = 16.mpx, vertical = 26.mpx),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.mpx, end = 14.mpx),
            horizontalArrangement = Arrangement.spacedBy(16.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title ?: stringResource(R.string.content_channel_overlay_title),
                    style = stageText(26, 800), color = StageColors.Text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    "· " + pluralStringResource(R.plurals.content_live_channel_count, channels.size, channels.size),
                    style = stageText(18, 500), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text("TV", style = stageText(17, 500), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val playing = channels.getOrNull(playingIndex)
        val subLine = when {
            history -> stringResource(R.string.content_history_overlay_hint)
            playing != null -> listOfNotNull(
                stringResource(R.string.shell_now_playing),
                playing.number?.toString()?.takeIf { showNumbers },
                ProviderTags.parse(playing.name).name,
            ).joinToString(" · ")
            else -> null
        }
        subLine?.let {
            Text(
                it, style = stageText(16, 400), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.mpx, end = 14.mpx, top = 4.mpx, bottom = 12.mpx),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onFocusChanged { listFocused = it.hasFocus }
                .chNavPaging(
                    enabled = chNavEnabled,
                    upSkip = chNavUpSkip,
                    downSkip = chNavDownSkip,
                    isFocused = { listFocused },
                    lastIndex = { channels.lastIndex },
                    currentTargetIndex = { focusedIndex },
                    onJumpToIndex = { idx ->
                        targetIndex = idx
                        scope.jumpLazyListTo(listState, idx) { focusTarget.requestFocus() }
                    },
                ),
            contentPadding = PaddingValues(horizontal = 4.mpx, vertical = 4.mpx),
            verticalArrangement = Arrangement.spacedBy(6.mpx),
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, ch ->
                val isPlaying = index == playingIndex
                LiveStageRow(
                    nowMs = nowMs,
                    channel = ch,
                    name = ProviderTags.parse(ch.name),
                    now = nowProgrammes[ch.id],
                    nowTitle = nowPlaying[ch.id],
                    isFavorite = ch.id in favoriteIds,
                    showNumber = showNumbers,
                    mark = playlistMarks[ch.sourceId],
                    onFocus = { focusedIndex = index; targetIndex = index; onFocusChannel(ch) },
                    onClick = { onSelect(ch) },
                    onLongClick = { onToggleFavorite?.invoke(ch) },
                    trailing = watchedAt?.let { times ->
                        {
                            Text(
                                if (isPlaying) stringResource(R.string.shell_now_playing)
                                else times[ch.id]?.let { relativeLastWatchedLabel(it, nowMs) }.orEmpty(),
                                style = stageText(15, if (isPlaying) 700 else 500),
                                color = if (isPlaying) accent else StageColors.Dim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    modifier = Modifier
                        .then(if (isPlaying) Modifier.stageSelectedBar(accent, 22.mpx) else Modifier)
                        .then(if (index == targetIndex) Modifier.focusRequester(focusTarget) else Modifier),
                )
            }
        }
        // Clean channel list: omit bottom remote key hints to keep the overlay clutter-free.
    }
}
