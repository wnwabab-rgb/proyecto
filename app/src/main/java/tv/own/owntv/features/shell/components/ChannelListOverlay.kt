package tv.own.owntv.features.shell.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import tv.own.owntv.R
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.database.entity.EpgProgrammeEntity
import tv.own.owntv.core.epg.displayLogoUrl
import tv.own.owntv.core.i18n.HorizontalDirection
import tv.own.owntv.core.i18n.horizontalDirection
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.core.parser.XtEpgEntry
import tv.own.owntv.features.epg.EpgViewModel
import tv.own.owntv.features.epg.GuideFramelessLogo
import tv.own.owntv.features.home.relativeLastWatchedLabel
import tv.own.owntv.features.live.LiveStageRow
import tv.own.owntv.features.settings.SettingsViewModel
import tv.own.owntv.ui.components.chNavPaging
import tv.own.owntv.ui.components.trapAllFocusExit
import tv.own.owntv.ui.components.jumpLazyListTo
import tv.own.owntv.ui.format.rememberSystemTimeFormatter
import tv.own.owntv.ui.stage.PlaylistMark
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageKeyHints
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.stage.stageGlass
import tv.own.owntv.ui.stage.stageSelectedBar
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.StageRadii
import tv.own.owntv.ui.theme.gradientWash
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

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
    focusSuspended: Boolean = false,
) {
    val history = watchedAt != null
    val playingIndex = remember(channels, currentId) { channels.indexOfFirst { it.id == currentId } }
    val currentIndex = remember(channels, playingIndex, history) {
        when {
            history && playingIndex == 0 && channels.size > 1 -> 1
            else -> playingIndex.coerceAtLeast(0)
        }
    }
    var focusedChannel by remember(channels, currentIndex) { mutableStateOf(channels.getOrNull(currentIndex)) }
    BackHandler { onDismiss() }

    val shade = tv.own.owntv.ui.theme.stageTone(Color(2, 5, 6), Color(244, 247, 245))
    Box(
        modifier = modifier
            .fillMaxSize()
            .trapAllFocusExit()
            .focusGroup()
            .gradientWash(
                vertical = false,
                *(if (alignEnd) arrayOf(0.32f to Color.Transparent, 0.58f to shade.copy(alpha = 0.45f), 1f to shade.copy(alpha = 0.78f))
                else arrayOf(0f to shade.copy(alpha = 0.78f), 0.58f to shade.copy(alpha = 0.48f), 0.85f to Color.Transparent)),
            ),
    ) {
        val channelPanelFocus = remember { FocusRequester() }
        val scheduleFirstFocus = remember { FocusRequester() }
        var showSchedule by remember { mutableStateOf(false) }
        var scheduleHasFocus by remember { mutableStateOf(false) }
        val canOpenSchedule = !alignEnd && !history && focusedChannel != null
        var wasFocusSuspended by remember { mutableStateOf(focusSuspended) }
        LaunchedEffect(focusSuspended) {
            if (wasFocusSuspended && !focusSuspended) {
                withFrameNanos { }
                runCatching { channelPanelFocus.requestFocus() }
            }
            wasFocusSuspended = focusSuspended
        }
        LaunchedEffect(showSchedule, focusedChannel?.id) {
            if (showSchedule) {
                kotlinx.coroutines.delay(90)
                runCatching { scheduleFirstFocus.requestFocus() }
            }
        }
        BackHandler(enabled = !focusSuspended && (showSchedule || scheduleHasFocus)) {
            showSchedule = false
            scheduleHasFocus = false
            runCatching { channelPanelFocus.requestFocus() }
        }
        Row(
            modifier = Modifier
                .align(if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 20.mpx, vertical = 22.mpx)
                .fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(16.mpx),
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
                onFocusChannel = { focusedChannel = it },
                onMinute = onMinute,
                outward = if (alignEnd) HorizontalDirection.END else HorizontalDirection.START,
                onOutward = if (!alignEnd && onOpenCategories != null) onOpenCategories else onDismiss,
                outwardHint = when {
                    onOpenCategories != null -> (if (alignEnd) "▶" else "◀") to stringResource(R.string.content_category_browser_title)
                    alignEnd -> "▶" to stringResource(R.string.content_close)
                    else -> null
                },
                onToggleFavorite = onToggleFavorite,
                onNavigateToSchedule = if (canOpenSchedule) {
                    {
                        showSchedule = true
                        runCatching { scheduleFirstFocus.requestFocus() }.getOrDefault(true)
                    }
                } else null,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(if (history) 780.mpx else 700.mpx),
            )
            // On-demand EPG schedule panel: stays hidden until the user presses ▶ Right from a channel row!
            if (canOpenSchedule && showSchedule) {
                ChannelSideEpgPanel(
                    channel = focusedChannel!!,
                    firstItemFocus = scheduleFirstFocus,
                    onFocusChanged = { scheduleHasFocus = it },
                    onReturnToChannels = {
                        showSchedule = false
                        scheduleHasFocus = false
                        runCatching { channelPanelFocus.requestFocus() }
                    },
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(520.mpx),
                )
            }
        }
    }
}

/**
 * Side EPG schedule pane shown beside the channel list inside the player.
 * Displays the focused channel's full readable schedule without shrinking the live stream.
 */
@Composable
internal fun ChannelSideEpgPanel(
    channel: ChannelEntity,
    modifier: Modifier = Modifier,
    firstItemFocus: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {},
    onReturnToChannels: () -> Unit = {},
    epgVm: EpgViewModel = koinViewModel(),
) {
    val formatTime = rememberSystemTimeFormatter()
    val accent = stageAccent.accent
    val nowMs = tv.own.owntv.features.live.rememberMinuteClock()
    val programmes by produceState<List<EpgProgrammeEntity>?>(initialValue = epgVm.cachedProgrammes(channel), channel.id) {
        delay(120)
        val loaded = runCatching { epgVm.programmesFor(channel) }.getOrDefault(emptyList())
        value = loaded
    }
    val upcoming = remember(programmes, nowMs) {
        val list = programmes.orEmpty()
        val cut = nowMs - 15 * 60_000L
        list.filter { it.stopMs > cut }.take(18)
    }

    Column(
        modifier = modifier
            .stageGlass(StageRadii.Sheet, overContent = true)
            .border(1.mpx, Color.White.copy(alpha = 0.14f), RoundedCornerShape(StageRadii.Sheet))
            .padding(horizontal = 22.mpx, vertical = 24.mpx),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.mpx),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.mpx),
        ) {
            GuideFramelessLogo(
                logoUrl = channel.displayLogoUrl,
                title = channel.name,
                height = 54.mpx,
                maxWidth = 118.mpx,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    ProviderTags.parse(channel.name).name,
                    style = stageText(22, 800),
                    color = StageColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Programación",
                    style = stageText(15, 600),
                    color = accent,
                    maxLines = 1,
                )
            }
        }

        LaunchedEffect(channel.id, upcoming.isNotEmpty()) {
            withFrameNanos { }
            if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                kotlinx.coroutines.delay(50)
                runCatching { firstItemFocus.requestFocus() }
            }
        }
        if (upcoming.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .focusRequester(firstItemFocus)
                    .onFocusChanged { onFocusChanged(it.hasFocus) }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
                            onReturnToChannels()
                            true
                        } else false
                    }
                    .focusable(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (programmes == null) "Cargando guía…" else "Sin programación disponible",
                    style = stageText(18, 500),
                    color = StageColors.Muted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onFocusChanged { onFocusChanged(it.hasFocus) }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
                            onReturnToChannels()
                            true
                        } else false
                    }
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(10.mpx),
                contentPadding = PaddingValues(bottom = 12.mpx),
            ) {
                itemsIndexed(upcoming, key = { _, it -> "${it.id}_${it.startMs}" }) { idx, prog ->
                    val airingNow = nowMs in prog.startMs until prog.stopMs
                    val span = (prog.stopMs - prog.startMs).coerceAtLeast(1L)
                    val progress = ((nowMs - prog.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                    StageSurface(
                        onClick = {},
                        radius = 14.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier
                            .background(
                                if (airingNow) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
                                RoundedCornerShape(14.mpx),
                            )
                            .border(
                                1.mpx,
                                if (airingNow) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.06f),
                                RoundedCornerShape(14.mpx),
                            ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (idx == 0) Modifier.focusRequester(firstItemFocus) else Modifier),
                    ) { focused ->
                        val titleColor = if (focused) StageColors.FxText else StageColors.Text
                        val subColor = if (focused) StageColors.FxText.copy(alpha = 0.85f) else StageColors.Muted
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.mpx, vertical = 11.mpx),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            ) {
                                if (airingNow) {
                                    Text(
                                        "AHORA",
                                        style = stageText(12, 800),
                                        color = if (focused) StageColors.FxText else accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.mpx))
                                            .background(if (focused) Color.Black.copy(alpha = 0.22f) else accent.copy(alpha = 0.18f))
                                            .padding(horizontal = 6.mpx, vertical = 2.mpx),
                                    )
                                }
                                Text(
                                    "${formatTime(prog.startMs)} – ${formatTime(prog.stopMs)}",
                                    style = stageText(14, 600),
                                    color = if (airingNow) titleColor else subColor,
                                    maxLines = 1,
                                )
                            }
                            Spacer(Modifier.height(4.mpx))
                            Text(
                                prog.title,
                                style = stageText(18, if (airingNow) 800 else 600),
                                color = titleColor,
                                fontWeight = if (airingNow) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            prog.description?.takeIf { it.isNotBlank() && (airingNow || focused) }?.let { desc ->
                                Spacer(Modifier.height(4.mpx))
                                Text(
                                    desc,
                                    style = stageText(14, 400),
                                    color = subColor,
                                    maxLines = if (focused) 4 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (airingNow) {
                                Spacer(Modifier.height(8.mpx))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(3.mpx)
                                        .clip(RoundedCornerShape(2.mpx))
                                        .background(Color.White.copy(alpha = 0.16f)),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(progress)
                                            .fillMaxHeight()
                                            .background(if (focused) StageColors.FxText else accent),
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
    val nowMs = tv.own.owntv.features.live.rememberMinuteClock()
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
            .stageGlass(StageRadii.Sheet, overContent = true)
            .border(1.mpx, Color.White.copy(alpha = 0.14f), RoundedCornerShape(StageRadii.Sheet))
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
        StageKeyHints(
            listOfNotNull(
                stringResource(R.string.common_ok) to stringResource(R.string.content_key_watch),
                if (onToggleFavorite != null) stringResource(R.string.content_key_hold_ok) to "Favorito" else null,
                outwardHint,
                if (onNavigateToSchedule != null) "▶" to "Programación" else null,
                "CH±" to stringResource(R.string.content_key_page),
                stringResource(R.string.common_back) to stringResource(R.string.content_close),
            ),
            textSize = 16,
            modifier = Modifier.padding(start = 14.mpx, top = 14.mpx),
        )
    }
}
