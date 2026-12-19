@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package tv.own.owntv.features.epg

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.R
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.database.entity.EpgProgrammeEntity
import tv.own.owntv.core.epg.displayLogoUrl
import tv.own.owntv.core.live.LiveKey
import tv.own.owntv.core.model.RecordingStatus
import tv.own.owntv.core.settings.SettingsRepository
import tv.own.owntv.features.live.LiveCategories
import tv.own.owntv.features.live.LiveViewModel
import tv.own.owntv.features.live.OkAction
import tv.own.owntv.features.live.okAction
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.features.live.edgeScrollSpec
import tv.own.owntv.features.live.liveCategoryEntries
import tv.own.owntv.features.live.liveEpgShiftLabel
import tv.own.owntv.player.EpgHeaderStyle
import tv.own.owntv.player.PlayerStylePrefs
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.OwnTVSpinner
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.shownColor
import tv.own.owntv.ui.stage.stageFocusLook
import tv.own.owntv.ui.stage.StageSearchField
import tv.own.owntv.ui.stage.StageTool
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.mpxSp
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

@Composable
private fun epgMessageText(message: EpgMessage): String = when (message) {
    EpgMessage.CreateProfile -> stringResource(R.string.content_epg_create_profile)
    EpgMessage.AddPlaylist -> stringResource(R.string.content_epg_add_playlist)
    is EpgMessage.NoChannelsForQuery -> stringResource(R.string.content_epg_no_channels_query, message.query)
    EpgMessage.MismatchedIds -> stringResource(R.string.content_epg_mismatched_ids)
}

@Composable
internal fun epgMatchSummaryText(summary: EpgMatchSummary): String = when (summary) {
    EpgMatchSummary.CatchupUnavailable -> stringResource(R.string.content_epg_catchup_unavailable)
    EpgMatchSummary.MatchedNoProgrammes -> stringResource(R.string.content_epg_matched_no_programmes)
    EpgMatchSummary.AddPlaylist -> stringResource(R.string.content_epg_add_playlist_first)
    EpgMatchSummary.NoData -> stringResource(R.string.content_epg_no_match_data)
    EpgMatchSummary.AllMatched -> stringResource(R.string.content_epg_all_matched)
    is EpgMatchSummary.NoMatch -> stringResource(R.string.content_epg_no_match, summary.channelName)
    is EpgMatchSummary.AutoMatched -> if (summary.review > 0) {
        stringResource(
            R.string.content_epg_auto_matched,
            pluralStringResource(R.plurals.content_epg_auto_matched_applied, summary.applied, summary.applied),
            pluralStringResource(R.plurals.content_epg_auto_matched_review, summary.review, summary.review),
        )
    } else {
        pluralStringResource(R.plurals.content_epg_auto_matched_no_review, summary.applied, summary.applied)
    }
}

private fun programmeAt(progs: List<EpgProgrammeEntity>?, time: Long): EpgProgrammeEntity? =
    progs?.firstOrNull { time in it.startMs until it.stopMs }

private const val GAP_STEP_MS = 30L * 60 * 1000
private const val ARCHIVE_ROW_VISIBLE_MS = 600L
internal const val NO_CURSOR = -1L

internal data class GuideRowFocusArgs(val selectedRow: Boolean, val cursorTime: Long, val cellMode: Boolean)

internal fun guideRowFocusArgs(
    index: Int,
    focusedRow: Int,
    cursorTime: Long,
    inCellMode: Boolean,
    gridHasFocus: Boolean,
): GuideRowFocusArgs {
    val sel = index == focusedRow
    return GuideRowFocusArgs(
        selectedRow = gridHasFocus && sel,
        cursorTime = if (sel) cursorTime else NO_CURSOR,
        cellMode = sel && inCellMode,
    )
}

private fun cursorStep(progs: List<EpgProgrammeEntity>, cursor: Long, dir: Int, windowStart: Long, windowEnd: Long): Long {
    val cur = programmeAt(progs, cursor)
    val target = if (dir > 0) {
        val from = cur?.stopMs ?: cursor
        val next = progs.firstOrNull { it.startMs >= from && it.startMs > cursor }
        when {
            cur != null && (next == null || next.startMs - cur.stopMs > GAP_STEP_MS) -> cur.stopMs
            cur != null -> next!!.startMs
            next != null && next.startMs - cursor <= GAP_STEP_MS -> next.startMs
            else -> cursor + GAP_STEP_MS
        }
    } else {
        val until = cur?.startMs ?: cursor
        val prev = progs.lastOrNull { it.stopMs <= until }
        when {
            cur != null && (prev == null || cur.startMs - prev.stopMs > GAP_STEP_MS) -> cur.startMs - GAP_STEP_MS
            cur != null -> prev!!.startMs
            prev != null && cursor - prev.stopMs <= GAP_STEP_MS -> prev.startMs
            else -> cursor - GAP_STEP_MS
        }
    }
    return target.coerceIn(windowStart, windowEnd - 1)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EpgScreen(
    modifier: Modifier = Modifier,
    onFullscreen: () -> Unit = {},
    onAddEpg: () -> Unit = {},
    restoreFocus: Boolean = false,
    onRestored: () -> Unit = {},
    onPlayChannel: (channel: ChannelEntity, channels: List<ChannelEntity>, key: LiveKey) -> Unit,
    onPlayCatchup: (channel: ChannelEntity, programme: EpgProgrammeEntity) -> Unit,
    previewEnabled: Boolean = true,
    liveMode: Boolean = false,
    onListView: () -> Unit = {},
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    transparentOverlay: Boolean = false,
    onDismissOverlay: (() -> Unit)? = null,
) {
    val vm: EpgViewModel = koinViewModel()
    val liveVm: LiveViewModel = koinViewModel()
    val context = LocalContext.current
    remember(context) { PlayerStylePrefs.init(context); tv.own.owntv.player.PlaybackUiPrefs.init(context) }
    val headerStyle by PlayerStylePrefs.epgHeaderStyle.collectAsStateWithLifecycle()
    // Guide preview is always pinned to TOP (decoupled from the player HUD bar position so it never drops down).
    val headerPos = tv.own.owntv.player.LiveBarPosition.TOP
    val epgViewMode by tv.own.owntv.player.PlaybackUiPrefs.epgViewMode.collectAsStateWithLifecycle()
    val advancedMode by tv.own.owntv.player.PlaybackUiPrefs.advancedSettingsMode.collectAsStateWithLifecycle()
    val showChannelNumbers by liveVm.showChannelNumbers.collectAsStateWithLifecycle()
    val programmeHits by vm.programmeSearchHits.collectAsStateWithLifecycle()
    val programmeSearching by vm.programmeSearching.collectAsStateWithLifecycle()

    val state by vm.state.collectAsStateWithLifecycle()
    val cacheRevision by vm.cacheRevision.collectAsStateWithLifecycle()
    val liveNow by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val query by vm.query.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val matchSummary by vm.matchSummary.collectAsStateWithLifecycle()
    val sortGuide by vm.sortGuide.collectAsStateWithLifecycle()
    val categoryFilter by vm.categoryFilter.collectAsStateWithLifecycle()
    val guideWidthShares by vm.guideWidthShares.collectAsStateWithLifecycle()
    val catchupPlayer by vm.catchupPlayer.collectAsStateWithLifecycle()
    val recordingRows by vm.recordingRows.collectAsStateWithLifecycle()
    val reminderRows by vm.reminderRows.collectAsStateWithLifecycle()
    val leadMinutes by vm.reminderLeadMinutes.collectAsStateWithLifecycle()
    val railItems = liveVm.railItems.collectAsStateWithLifecycle().value.let { all -> remember(all) { all.filterNot { it.sealed } } }
    val liveSelected by liveVm.selectedKey.collectAsStateWithLifecycle()
    val playlistMarks by liveVm.playlistMarks.collectAsStateWithLifecycle()
    val livePreviewSetting by liveVm.livePreviewEnabled.collectAsStateWithLifecycle()
    val previewChannel by liveVm.previewChannel.collectAsStateWithLifecycle()
    val previewArmed by liveVm.previewArmed.collectAsStateWithLifecycle()
    val guidePreview by vm.guidePreview.collectAsStateWithLifecycle()

    val categoryKey: LiveKey? = if (liveMode) liveSelected.takeUnless { it == LiveKey.All } else categoryFilter
    val followsLive by liveVm.guideFollowsLive.collectAsStateWithLifecycle()
    val showingFolders by vm.showingFolders.collectAsStateWithLifecycle()
    val folderEpgCounts by vm.folderEpgCounts.collectAsStateWithLifecycle()
    val folderCountsLoaded by vm.folderCountsLoaded.collectAsStateWithLifecycle()
    val hasCategories = remember(railItems, liveMode, transparentOverlay) {
        !liveMode && !transparentOverlay && railItems.any { it.key is LiveKey.Folder || it.key is LiveKey.Custom }
    }
    val inFolderGrid = hasCategories && showingFolders
    LaunchedEffect(liveMode, liveSelected) { if (liveMode) vm.placeCategoryFilter(liveSelected) }
    LaunchedEffect(hasCategories, inFolderGrid) {
        if (inFolderGrid) {
            vm.refreshFolderEpgCounts()
        } else if (!hasCategories) {
            vm.placeCategoryFilter(null)
            vm.loadIfStale()
        } else {
            vm.loadIfStale()
        }
    }

    val previewOnOk by vm.guidePreviewOnOk.collectAsStateWithLifecycle()
    val paneChannel by liveVm.paneChannel.collectAsStateWithLifecycle()
    // Video preview disabled in EPG (screenshot 2606 full-screen grid — instant open).
    val effectivePreview = false
    val okPreviews: (ChannelEntity) -> Boolean = { ch ->
        okAction(previewOnOk, effectivePreview, paneChannel?.id?.takeIf { previewArmed }, ch.id) == OkAction.PREVIEW
    }
    LaunchedEffect(guidePreview) { if (!guidePreview && previewEnabled) liveVm.stopPreview() }
    // Auto-select & preview the first TV channel upon entering Guide (clearing any leftover radio).
    LaunchedEffect(inFolderGrid, state.channels.size, previewChannel?.id, effectivePreview, transparentOverlay) {
        if (inFolderGrid || transparentOverlay || state.channels.isEmpty()) return@LaunchedEffect
        val cur = previewChannel
        val curIsRadio = cur != null && tv.own.owntv.core.parser.OtvMetadataStore.isRadioChannel(cur.sourceId, cur.remoteId, cur.name, cur.streamUrl)
        if (curIsRadio) liveVm.clearRadioPreviewIfActive()
        if (cur == null || curIsRadio) {
            val first = state.channels.first()
            liveVm.onChannelFocused(first)
            if (effectivePreview) liveVm.playPreview(first)
        }
    }
    LaunchedEffect(previewChannel?.id, effectivePreview, previewArmed) {
        if (!effectivePreview) return@LaunchedEffect
        val ch = previewChannel ?: return@LaunchedEffect
        if (tv.own.owntv.core.parser.OtvMetadataStore.isRadioChannel(ch.sourceId, ch.remoteId, ch.name, ch.streamUrl)) return@LaunchedEffect
        if (!previewOnOk) delay(650)
        liveVm.playPreview(ch)
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val rowListState = rememberLazyListState()

    val ppm = with(density) { GuideGridDefaults.PxPerMin.toPx() }
    var timelinePx by remember { mutableIntStateOf(0) }
    var scrollPx by remember { mutableIntStateOf(0) }
    val readScrollPx = remember { { scrollPx } }
    fun pxAt(t: Long): Float = (t - state.windowStart) / 60_000f * ppm
    fun maxScroll(): Int = (pxAt(state.windowEnd) - timelinePx).toInt().coerceAtLeast(0)
    fun timeAt(px: Float): Long = state.windowStart + (px / ppm * 60_000f).toLong()
    fun showTime(t: Long) {
        scrollPx = (pxAt(t) - timelinePx * 0.25f).toInt().coerceIn(0, maxScroll())
    }
    LaunchedEffect(state.windowStart, timelinePx, state.channels.isNotEmpty()) {
        if (timelinePx > 0 && state.channels.isNotEmpty()) showTime(System.currentTimeMillis())
    }

    val rowRequesters = remember { HashMap<Int, FocusRequester>() }
    fun rowFocus(i: Int): FocusRequester = rowRequesters.getOrPut(i) { FocusRequester() }
    var focusedRow by remember { mutableIntStateOf(0) }
    var gridHasFocus by remember { mutableStateOf(false) }
    var cursorTime by remember { mutableStateOf(System.currentTimeMillis()) }
    var inCellMode by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Pair<ChannelEntity, EpgProgrammeEntity?>?>(null) }

    var stepTarget by remember { mutableStateOf<Int?>(null) }
    var stepJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun stepTo(i: Int) {
        stepTarget = i
        stepJob?.cancel()
        stepJob = scope.launch {
            val info = rowListState.layoutInfo
            val row = info.visibleItemsInfo.firstOrNull { it.index == i }
            val step = ((info.visibleItemsInfo.firstOrNull()?.size ?: 0) + info.mainAxisItemSpacing).toFloat()
            val delta = when {
                row == null -> if (i > (info.visibleItemsInfo.lastOrNull()?.index ?: 0)) step else -step
                row.offset - step < info.viewportStartOffset -> row.offset - step - info.viewportStartOffset
                row.offset + row.size + step > info.viewportEndOffset -> row.offset + row.size + step - info.viewportEndOffset
                else -> 0f
            }
            if (delta != 0f) runCatching { rowListState.scrollBy(delta) }
            if (rowListState.layoutInfo.visibleItemsInfo.none { it.index == i }) runCatching { rowListState.scrollToItem(i) }
            withFrameNanos { }
            runCatching { rowFocus(i).requestFocus() }
            stepTarget = null
        }
    }
    fun focusGrid(row: Int = focusedRow) {
        val i = row.coerceIn(0, (state.channels.size - 1).coerceAtLeast(0))
        scope.launch {
            val visible = rowListState.layoutInfo.visibleItemsInfo.any { it.index == i }
            if (!visible) runCatching { rowListState.scrollToItem(i) }
            withFrameNanos { }
            if (!runCatching { rowFocus(i).requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { rowFocus(i).requestFocus() }
            }
        }
    }
    LaunchedEffect(cursorTime, timelinePx) {
        if (!gridHasFocus || timelinePx <= 0 || cursorTime <= 0L) return@LaunchedEffect
        val x = pxAt(cursorTime)
        val margin = GuideGridDefaults.SlotMin * ppm
        when {
            x < scrollPx + margin -> scrollPx = (x - margin).toInt().coerceIn(0, maxScroll())
            x > scrollPx + timelinePx - margin -> scrollPx = (x - timelinePx + margin).toInt().coerceIn(0, maxScroll())
        }
    }

    var categoryOpenedFor by remember { mutableStateOf<Long?>(null) }
    // When mounted as a transparent overlay over a playing Live channel, ALWAYS focus the exact playing channel row!
    var overlayFocusedOnce by remember(transparentOverlay) { mutableStateOf(false) }
    LaunchedEffect(transparentOverlay, state.loading, state.channels.size, previewChannel?.id) {
        if (!transparentOverlay || overlayFocusedOnce || state.loading || state.channels.isEmpty()) return@LaunchedEffect
        val targetId = liveVm.playingChannel?.id ?: previewChannel?.id
        val playingIdx = targetId?.let { id -> state.channels.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
        focusedRow = playingIdx
        overlayFocusedOnce = true
        runCatching { rowListState.scrollToItem(playingIdx) }
        repeat(4) {
            withFrameNanos { }
            if (runCatching { rowFocus(playingIdx).requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(40)
        }
    }

    LaunchedEffect(restoreFocus, state.loading, state.channels, transparentOverlay) {
        if (transparentOverlay || !restoreFocus || state.loading) return@LaunchedEffect
        if (state.channels.isEmpty()) {
            vm.focusPlayingOnLoad = false
            return@LaunchedEffect
        }
        val playing = previewChannel.takeIf { vm.focusPlayingOnLoad && previewEnabled }
        val playingIdx = playing?.let { ch -> state.channels.indexOfFirst { it.id == ch.id } } ?: -1
        if (playing != null && playingIdx < 0 && categoryOpenedFor != playing.id) {
            categoryOpenedFor = playing.id
            val key = liveVm.railKeyOf(playing)
            if (key != (categoryKey ?: LiveKey.All)) {
                if (liveMode) liveVm.show(key) else vm.placeCategoryFilter(key)
                return@LaunchedEffect
            }
        }
        vm.focusPlayingOnLoad = false
        categoryOpenedFor = null
        val idx = if (playing != null && playingIdx >= 0) {
            vm.noteChannelTuned(playing)
            liveVm.onChannelFocused(playing)
            playingIdx
        } else {
            vm.lastTunedChannelId?.let { id -> state.channels.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
        }
        focusedRow = idx
        delay(80)
        focusGrid(idx)
        onRestored()
    }

    var menuFor by remember { mutableStateOf<Pair<ChannelEntity, EpgProgrammeEntity>?>(null) }
    var detailsFor by remember { mutableStateOf<Pair<ChannelEntity, EpgProgrammeEntity>?>(null) }
    var channelMenuFor by remember { mutableStateOf<ChannelEntity?>(null) }
    var recordMenuFor by remember { mutableStateOf<Pair<ChannelEntity, EpgProgrammeEntity>?>(null) }
    var askPlayerFor by remember { mutableStateOf<Pair<ChannelEntity, EpgProgrammeEntity>?>(null) }
    var matchingChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var offsetChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var orderOpen by remember { mutableStateOf(false) }
    var dayOpen by remember { mutableStateOf(false) }
    var headerStyleOpen by remember { mutableStateOf(false) }
    // Floating categories sheet removed — replaced by full-width 3-column transparent folder grid.
    var searchOpen by remember { mutableStateOf(false) }
    var searchHadFocus by remember { mutableStateOf(false) }
    var returnTo by remember { mutableStateOf<(() -> Unit)?>(null) }
    val anyOverlay = menuFor != null || detailsFor != null || channelMenuFor != null || recordMenuFor != null || askPlayerFor != null || matchingChannel != null ||
        offsetChannel != null || orderOpen || dayOpen || headerStyleOpen || review.isNotEmpty()
    var hadOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(anyOverlay) {
        if (anyOverlay) { hadOverlay = true; return@LaunchedEffect }
        if (!hadOverlay) return@LaunchedEffect
        hadOverlay = false
        delay(60)
        (returnTo ?: { focusGrid() }).invoke()
    }
    LaunchedEffect(gridHasFocus, anyOverlay) { if (gridHasFocus && cursorTime <= 0L) cursorTime = System.currentTimeMillis() }

    val channelsNow = state.channels
    val watch: (ChannelEntity) -> Unit = { ch ->
        vm.noteChannelTuned(ch)
        onPlayChannel(ch, channelsNow, categoryKey ?: LiveKey.All)
    }
    val playFromStart: (ChannelEntity, EpgProgrammeEntity) -> Unit = { ch, p ->
        when (catchupPlayer) {
            SettingsRepository.CatchupPlayer.ASK -> askPlayerFor = ch to p
            SettingsRepository.CatchupPlayer.INTERNAL -> { vm.noteChannelTuned(ch); onPlayCatchup(ch, p) }
            SettingsRepository.CatchupPlayer.EXTERNAL -> { vm.noteChannelTuned(ch); vm.playCatchupExternal(ch, p) }
        }
    }
    val onOk: (ChannelEntity, EpgProgrammeEntity?) -> Unit = { ch, p ->
        val now = System.currentTimeMillis()
        if (p != null && p.stopMs <= now && vm.canCatchup(ch, p, now)) playFromStart(ch, p) else watch(ch)
    }

    @Composable
    fun actionsFor(ch: ChannelEntity, p: EpgProgrammeEntity): GuideProgrammeActions = guideProgrammeActions(
        vm, ch, p, liveNow,
        onWatch = { watch(ch) },
        onPlayFromStart = { playFromStart(ch, p) },
        onPickEpg = { matchingChannel = ch },
        onEpgOffset = { offsetChannel = ch },
    )

    val (entries, groupsHeading) = liveCategoryEntries(railItems, folderEpgCounts)
    val folderEntries = remember(entries, folderEpgCounts, folderCountsLoaded) {
        val nonAll = entries.filterNot { it.item.key == LiveKey.All }
        val withEpg = nonAll.filter { (folderEpgCounts[it.item.key] ?: 0) > 0 }
        when {
            withEpg.isNotEmpty() -> withEpg
            !folderCountsLoaded -> emptyList()
            else -> nonAll
        }
    }
    val folderGridState = rememberLazyGridState()
    val folderFocusers = remember { HashMap<LiveKey, FocusRequester>() }
    fun folderFocusFor(key: LiveKey): FocusRequester = folderFocusers.getOrPut(key) { FocusRequester() }
    fun focusFolderGrid(): Boolean {
        val target = folderEntries.firstOrNull { it.item.key == categoryKey }?.item?.key
            ?: folderEntries.firstOrNull()?.item?.key
        return (target != null && runCatching { folderFocusFor(target).requestFocus() }.getOrDefault(false)) ||
            (folderEntries.firstOrNull()?.item?.key?.let { runCatching { folderFocusFor(it).requestFocus() }.getOrDefault(false) } ?: false)
    }
    val categoryEntry = entries.firstOrNull { it.item.key == (categoryKey ?: LiveKey.All) }
    val categoryLabel = categoryEntry?.label ?: stringResource(R.string.content_category_all_channels)
    val prefix = categoryLabel.takeIf { categoryKey is LiveKey.Folder || categoryKey is LiveKey.Custom }
    fun rowName(ch: ChannelEntity): String {
        val name = ProviderTags.parse(ch.name).name
        val rest = prefix?.let { p -> name.takeIf { it.startsWith("$p ", ignoreCase = true) }?.substring(p.length)?.trim() }
        return rest?.takeIf { it.isNotEmpty() } ?: name
    }
    val remindersByChannel = remember(reminderRows) { reminderRows.groupBy({ it.channelId }, { it.startMs }).mapValues { it.value.toSet() } }
    val recordingsByChannel = remember(recordingRows) {
        recordingRows.filter { it.status != RecordingStatus.CANCELLED }
            .groupBy({ it.channelId }, { it.programmeStartMs }).mapValues { it.value.toSet() }
    }

    val dayTool = remember { FocusRequester() }
    val categoryTool = remember { FocusRequester() }
    val orderTool = remember { FocusRequester() }
    val headerStyleTool = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val sheetFocus = remember { FocusRequester() }
    val catListState = rememberLazyListState()

    DisposableEffect(onEntryHook, inFolderGrid, categoryKey, folderEntries.size) {
        onEntryHook?.invoke {
            if (inFolderGrid) {
                focusFolderGrid()
            } else {
                state.channels.isNotEmpty() &&
                    runCatching { rowFocus(focusedRow.coerceIn(0, state.channels.size - 1)).requestFocus() }.getOrDefault(false)
            }
        }
        onDispose { onEntryHook?.invoke(null) }
    }

    BackHandler(enabled = transparentOverlay && !searchOpen && onDismissOverlay != null) { onDismissOverlay?.invoke() }
    BackHandler(enabled = hasCategories && !inFolderGrid && !anyOverlay && !searchOpen) {
        vm.showCategoryFolders()
    }
    LaunchedEffect(inFolderGrid, folderEntries.size) {
        if (inFolderGrid && folderEntries.isNotEmpty()) {
            val idx = folderEntries.indexOfFirst { it.item.key == categoryKey }.coerceAtLeast(0)
            val alreadyVisible = folderGridState.layoutInfo.visibleItemsInfo.any { it.index == idx }
            if (!alreadyVisible) runCatching { folderGridState.scrollToItem(idx) }
            withFrameNanos { }
            focusFolderGrid()
        }
    }
    LaunchedEffect(searchOpen) { if (searchOpen) { withFrameNanos { }; runCatching { searchFocus.requestFocus() } } }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .then(
                if (transparentOverlay) {
                    Modifier
                        .background(
                            Brush.verticalGradient(
                                0f to Color(0xCC060912),
                                0.5f to Color(0xBA090F1D),
                                1f to Color(0xD9050810),
                            ),
                        )
                        .padding(horizontal = 28.mpx, vertical = 18.mpx)
                        .clip(RoundedCornerShape(26.mpx))
                        .background(Color(0xA60B1120))
                        .border(1.mpx, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.mpx))
                } else Modifier,
            )
            .focusGroup(),
    ) {
        val screenW = maxWidth
        fun fx(px: Int) = screenW * (px / 1920f)
        val labelW = guideWidthShares?.let { (screenW - fx(112)) * (it.channels / 100f) } ?: (screenW * 0.28f)
        val timelineW = screenW - fx(48) - labelW - fx(64)
        LaunchedEffect(timelineW) { timelinePx = with(density) { timelineW.roundToPx() } }

        val top = selected ?: state.channels.getOrNull(focusedRow)?.let { ch -> ch to programmeAt(vm.cachedProgrammes(ch), liveNow) }
        val topChannel = top?.first
        val topProgramme = top?.second
        val full by produceState<EpgProgrammeEntity?>(null, topProgramme?.id) {
            val id = topProgramme?.id?.takeIf { it > 0 } ?: run { value = null; return@produceState }
            delay(220L)
            value = vm.programmeFull(id)
        }
        val shown = full ?: topProgramme
        val programmeProgress = shown?.let { p ->
            if (liveNow in p.startMs until p.stopMs && p.stopMs > p.startMs) {
                ((liveNow - p.startMs).toFloat() / (p.stopMs - p.startMs).toFloat()).coerceIn(0f, 1f)
            } else null
        }
        val videoChannel = if (effectivePreview) previewChannel ?: topChannel else topChannel
        val videoChannelLine = videoChannel?.let { listOfNotNull(it.number?.toString(), ProviderTags.parse(it.name).name).joinToString(" · ") }
        val videoNowTitle = videoChannel?.let { ch -> programmeAt(vm.cachedProgrammes(ch), liveNow)?.takeIf { liveNow < it.stopMs }?.title }

        val epgHeaderBlock: @Composable () -> Unit = {
            if (topChannel != null) {
                val chName = ProviderTags.parse(topChannel.name).name
                val chNum = if (showChannelNumbers) topChannel.number?.let { "CH $it · " }.orEmpty() else ""
                val fmtHdr = tv.own.owntv.ui.format.rememberSystemTimeFormatter()
                val accentHdr = stageAccent.accent
                val progIconUrl = remember(topChannel.epgChannelId, shown?.startMs, shown?.title) {
                    if (shown == null) null
                    else tv.own.owntv.core.epg.EpgProgrammeIcons.find(topChannel.epgChannelId, shown.startMs, shown.title)
                }
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .padding(start = fx(64), end = fx(64), top = 8.mpx, bottom = 12.mpx)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "$chNum$chName".uppercase(),
                                style = stageText(19, 700),
                                color = accentHdr,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.mpx))
                            Text(
                                text = shown?.title ?: chName,
                                style = stageText(34, 800),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (shown != null) {
                                Spacer(Modifier.height(8.mpx))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.mpx),
                                ) {
                                    Text(
                                        text = "${fmtHdr(shown.startMs)} - ${fmtHdr(shown.stopMs)}",
                                        style = stageText(19, 700),
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                    if (programmeProgress != null) {
                                        Box(
                                            Modifier
                                                .width(150.mpx)
                                                .height(5.mpx)
                                                .clip(RoundedCornerShape(999.mpx))
                                                .background(Color.White.copy(alpha = 0.16f)),
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth(programmeProgress)
                                                    .fillMaxHeight()
                                                    .background(accentHdr),
                                            )
                                        }
                                        val minsLeft = ((shown.stopMs - liveNow) / 60_000L).coerceAtLeast(1L)
                                        Text(
                                            text = "Quedan $minsLeft min",
                                            style = stageText(17, 500),
                                            color = StageColors.Muted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            shown?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                Spacer(Modifier.height(8.mpx))
                                Text(
                                    text = desc,
                                    style = stageText(19, 400).copy(lineHeight = 26.mpxSp),
                                    color = Color(0xFFE6EEEC),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (!progIconUrl.isNullOrBlank()) {
                            val eCtx = coil3.compose.LocalPlatformContext.current
                            val eReq = remember(progIconUrl, eCtx) {
                                coil3.request.ImageRequest.Builder(eCtx)
                                    .data(progIconUrl)
                                    .size(480, 270)
                                    .scale(coil3.size.Scale.FIT)
                                    .build()
                            }
                            coil3.compose.AsyncImage(
                                model = eReq,
                                contentDescription = shown?.title,
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                modifier = Modifier
                                    .heightIn(max = 180.mpx)
                                    .widthIn(max = 320.mpx)
                                    .clip(RoundedCornerShape(10.mpx)),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.mpx)
                            .background(Color.White.copy(alpha = 0.10f)),
                    )
                }
            }
        }

        val agendaProgrammeFocus = remember { FocusRequester() }
        val activeChannel = state.channels.getOrNull(focusedRow.coerceIn(0, (state.channels.size - 1).coerceAtLeast(0)))
        val agendaProgrammes by produceState<List<EpgProgrammeEntity>?>(
            initialValue = activeChannel?.let { vm.cachedProgrammes(it) },
            activeChannel?.id,
            cacheRevision,
        ) {
            val ch = activeChannel ?: run { value = emptyList(); return@produceState }
            value = vm.cachedProgrammes(ch) ?: vm.programmesFor(ch)
        }
        val agendaFormatTime = tv.own.owntv.ui.format.rememberSystemTimeFormatter()

        if (inFolderGrid) {
            val accent = stageAccent.accent
            val cardShape = RoundedCornerShape(14.mpx)
            if (!folderCountsLoaded && folderEntries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    OwnTVSpinner(sizeDp = 44)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = folderGridState,
                    horizontalArrangement = Arrangement.spacedBy(16.mpx),
                    verticalArrangement = Arrangement.spacedBy(14.mpx),
                    contentPadding = PaddingValues(
                        start = fx(64),
                        end = fx(64),
                        top = 18.mpx,
                        bottom = 28.mpx,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusGroup(),
                ) {
                    itemsIndexed(folderEntries, key = { _, e -> e.item.key.toString() }) { _, entry ->
                        val isCurrent = entry.item.key == categoryKey
                        val epgCount = folderEpgCounts[entry.item.key]
                        tv.own.owntv.ui.stage.StageSurface(
                            onClick = {
                                focusedRow = 0
                                scope.launch { runCatching { rowListState.scrollToItem(0) } }
                                vm.openCategoryFolder(entry.item.key)
                            },
                            radius = 14.mpx,
                            focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                            idle = Modifier.border(
                                width = 1.mpx,
                                color = if (isCurrent) accent.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.14f),
                                shape = cardShape,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.mpx)
                                .focusRequester(folderFocusFor(entry.item.key)),
                            contentAlignment = Alignment.CenterStart,
                        ) { focused ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.mpx),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.mpx),
                            ) {
                                Text(
                                    text = entry.label,
                                    style = stageText(22, 700),
                                    color = when {
                                        focused -> Color.White
                                        isCurrent -> accent
                                        else -> Color(0xFFE6EEEC)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (epgCount != null && epgCount > 0) {
                                    Text(
                                        text = epgCount.toString(),
                                        style = stageText(17, 600),
                                        color = if (focused) accent else StageColors.Muted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
        Column(Modifier.fillMaxSize()) {
            if (transparentOverlay) {
                val accentColor = stageAccent.accent
                val fmtOverlay = agendaFormatTime
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 28.mpx, end = 28.mpx, top = 16.mpx, bottom = 6.mpx)
                        .clip(RoundedCornerShape(18.mpx))
                        .background(Color(0x9910182B))
                        .border(1.mpx, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.mpx))
                        .padding(horizontal = 18.mpx, vertical = 12.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.mpx),
                ) {
                    if (topChannel != null) {
                        GuideFramelessLogo(
                            logoUrl = topChannel.displayLogoUrl,
                            fallbackLogoUrl = topChannel.logoUrl,
                            title = topChannel.name,
                            height = 46.mpx,
                            maxWidth = 84.mpx,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.mpx)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.mpx),
                        ) {
                            Text(
                                text = topChannel?.let {
                                    listOfNotNull(it.number?.toString()?.let { n -> "#$n" }, ProviderTags.parse(it.name).name).joinToString(" · ")
                                } ?: "Guía de TV",
                                style = stageText(16, 700),
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            shown?.let { p ->
                                Text(
                                    text = "${fmtOverlay(p.startMs)} – ${fmtOverlay(p.stopMs)}",
                                    style = stageText(14, 600),
                                    color = StageColors.Muted,
                                    maxLines = 1,
                                )
                            }
                        }
                        Text(
                            text = shown?.title ?: "Sin información de programa",
                            style = stageText(22, 800),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (programmeProgress != null) {
                            Box(
                                Modifier
                                    .padding(top = 3.mpx)
                                    .fillMaxWidth(0.55f)
                                    .height(4.mpx)
                                    .clip(RoundedCornerShape(999.mpx))
                                    .background(Color.White.copy(alpha = 0.16f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(programmeProgress)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.mpx))
                                        .background(accentColor),
                                )
                            }
                        }
                    }
                    GuideHeaderClock()
                }
            } else if (headerPos == tv.own.owntv.player.LiveBarPosition.TOP) {
                epgHeaderBlock()
            }

            // Control line — scrollable left tools + pinned right search so nothing clips on 1080p TVs.
            val viewDay by remember { derivedStateOf { localMidnight(cursorTime) } }
            val controlsScroll = rememberScrollState()
            Row(
                Modifier
                    .padding(start = fx(64), end = fx(64), top = 8.mpx)
                    .fillMaxWidth()
                    .height(46.mpx)
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(controlsScroll),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(if (liveMode) R.string.common_nav_live_tv else R.string.content_epg_title),
                        style = stageText(30, 800), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.mpx, end = 6.mpx),
                    )
                    StageTool(
                        text = null, icon = OwnTVIcon.CALENDAR, value = guideDayLabel(viewDay), trailingIcon = OwnTVIcon.CHEVRON_DOWN,
                        onClick = { returnTo = { runCatching { dayTool.requestFocus() } }; dayOpen = true },
                        modifier = Modifier.focusRequester(dayTool),
                    )
                    StageTool(text = "Ahora", icon = OwnTVIcon.NOW, onClick = { val t = System.currentTimeMillis(); cursorTime = t; showTime(t) })
                    if (hasCategories && !transparentOverlay) {
                        StageTool(
                            text = "← Categorías",
                            value = categoryLabel,
                            valueAccent = true,
                            onClick = { vm.showCategoryFolders() },
                            modifier = Modifier.focusRequester(categoryTool).widthIn(max = 300.mpx),
                        )
                    }
                    // Single unified transparent Guide design (legacy 3 header styles removed).
                    if (liveMode && !transparentOverlay) StageTool(text = stringResource(R.string.content_live_list_view), icon = OwnTVIcon.LIST, onClick = onListView)
                }
                if (searchOpen || query.isNotEmpty()) {
                    StageSearchField(
                        query = query, onQueryChange = vm::setQuery,
                        placeholder = "Buscar canal o programa",
                        modifier = Modifier.width(280.mpx).focusRequester(searchFocus)
                            .onFocusChanged {
                                if (it.hasFocus) searchHadFocus = true
                                else if (searchHadFocus && query.isEmpty()) { searchHadFocus = false; searchOpen = false }
                            },
                    )
                } else {
                    StageTool(text = null, icon = OwnTVIcon.SEARCH, onClick = { searchOpen = true })
                }
            }

            if (query.trim().length >= 2 && (programmeSearching || programmeHits.isNotEmpty())) {
                val accent = stageAccent.accent
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = fx(64), end = fx(64), top = 8.mpx),
                    verticalArrangement = Arrangement.spacedBy(6.mpx),
                ) {
                    Text(
                        text = if (programmeSearching && programmeHits.isEmpty()) "Buscando programas…" else "Programas encontrados (${programmeHits.size})",
                        style = stageText(14, 700),
                        color = accent,
                    )
                    if (programmeHits.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(10.mpx),
                        ) {
                            itemsIndexed(programmeHits, key = { idx, h -> "${h.channel.id}_${h.programme.startMs}_$idx" }) { _, hit ->
                                val airingNow = liveNow in hit.programme.startMs until hit.programme.stopMs
                                val chName = rowName(hit.channel)
                                tv.own.owntv.ui.stage.StageSurface(
                                    onClick = { onOk(hit.channel, hit.programme) },
                                    onLongClick = { returnTo = null; menuFor = hit.channel to hit.programme },
                                    radius = 12.mpx,
                                    focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                                    idle = Modifier.background(
                                        if (airingNow) accent.copy(alpha = 0.16f) else Color(0xBB10131C),
                                        RoundedCornerShape(12.mpx),
                                    ),
                                    modifier = Modifier
                                        .width(300.mpx)
                                        .height(82.mpx)
                                        .onFocusChanged { if (it.isFocused) selected = hit.channel to hit.programme },
                                ) { focused ->
                                    Row(
                                        Modifier.fillMaxSize().padding(horizontal = 12.mpx, vertical = 8.mpx),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.mpx),
                                    ) {
                                        EpgCleanChannelLogo(
                                            logoUrl = hit.channel.displayLogoUrl,
                                            title = chName,
                                            height = 38.mpx,
                                            maxWidth = 68.mpx,
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.mpx),
                                            ) {
                                                Text(
                                                    if (airingNow) "AHORA" else agendaFormatTime(hit.programme.startMs),
                                                    style = stageText(12, 800),
                                                    color = if (focused) StageColors.FxText else accent,
                                                )
                                                Text(
                                                    chName,
                                                    style = stageText(13, 600),
                                                    color = if (focused) StageColors.FxText.copy(alpha = 0.85f) else StageColors.Muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                hit.programme.title,
                                                style = stageText(16, 800),
                                                color = if (focused) StageColors.FxText else StageColors.Text,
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
            }

            // Default 2-column readable Agenda EPG (handles continuous short programmes like Baby TV effortlessly)
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 12.mpx, bottom = 8.mpx)) {
                when {
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { OwnTVSpinner(sizeDp = 44) }
                    !state.hasEpgSources && state.channels.isEmpty() -> GuideEmpty(
                        title = stringResource(R.string.content_epg_empty),
                        body = stringResource(R.string.content_epg_add_description),
                        action = stringResource(R.string.content_epg_add), onAction = onAddEpg,
                    )
                    state.channels.isEmpty() && state.message == EpgMessage.MismatchedIds -> GuideEmpty(
                        title = stringResource(R.string.content_epg_no_guide),
                        body = epgMessageText(EpgMessage.MismatchedIds),
                        action = stringResource(R.string.content_epg_match_button), actionIcon = OwnTVIcon.SPARKLE, onAction = vm::autoMatchEpg,
                    )
                    state.channels.isEmpty() -> GuideEmpty(title = state.message?.let { epgMessageText(it) } ?: stringResource(R.string.content_epg_no_guide))
                    epgViewMode == tv.own.owntv.player.EpgViewMode.GRID -> {
                        val numberW = if (showChannelNumbers) 54.mpx else 0.mpx
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = fx(48), end = fx(64)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(34.mpx),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Spacer(Modifier.width(labelW))
                                GuideRuler(
                                    windowStart = state.windowStart,
                                    windowEnd = state.windowEnd,
                                    now = liveNow,
                                    scrollPx = readScrollPx,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            val nowLineAccent = stageAccent.accent
                            val nowLineDensity = androidx.compose.ui.platform.LocalDensity.current
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .drawWithContent {
                                        drawContent()
                                        if (liveNow in state.windowStart..state.windowEnd) {
                                            val labelPx = with(nowLineDensity) { labelW.toPx() }
                                            val pxPerMin = with(nowLineDensity) { GuideGridDefaults.PxPerMin.toPx() }
                                            val lineX = labelPx + ((liveNow - state.windowStart) / 60_000f) * pxPerMin - readScrollPx().toFloat()
                                            if (lineX in labelPx..size.width) {
                                                drawLine(
                                                    color = nowLineAccent,
                                                    start = androidx.compose.ui.geometry.Offset(lineX, 0f),
                                                    end = androidx.compose.ui.geometry.Offset(lineX, size.height),
                                                    strokeWidth = with(nowLineDensity) { 2.mpx.toPx() },
                                                )
                                            }
                                        }
                                    },
                            ) {
                            CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides edgeScrollSpec) {
                                LazyColumn(
                                    state = rowListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onFocusChanged { gridHasFocus = it.hasFocus }
                                        .focusProperties { onEnter = { runCatching { rowFocus(focusedRow.coerceIn(0, state.channels.size - 1)).requestFocus() } } }
                                        .focusGroup(),
                                    verticalArrangement = Arrangement.spacedBy(4.mpx),
                                    contentPadding = PaddingValues(bottom = 14.mpx),
                                ) {
                                    itemsIndexed(state.channels, key = { _, ch -> ch.id }) { index, channel ->
                                        GuideRow(
                                            vm = vm,
                                            channel = channel,
                                            name = rowName(channel),
                                            dot = null,
                                            labelWidth = labelW,
                                            numberWidth = numberW,
                                            showNumber = showChannelNumbers,
                                            windowStart = state.windowStart,
                                            windowEnd = state.windowEnd,
                                            now = liveNow,
                                            scrollPx = readScrollPx,
                                            focusRequester = rowFocus(index),
                                            selectedRow = index == focusedRow,
                                            cursorTime = if (cursorTime > 0L) cursorTime else liveNow,
                                            cellMode = index == focusedRow,
                                            onEnterCell = {
                                                if (cursorTime <= 0L) cursorTime = liveNow
                                                inCellMode = true
                                            },
                                            recordingStarts = recordingsByChannel[channel.id].orEmpty(),
                                            reminderStarts = remindersByChannel[channel.id].orEmpty(),
                                            onFocused = {
                                                focusedRow = index
                                                if (!transparentOverlay && (!effectivePreview || !previewOnOk)) liveVm.onChannelFocused(channel)
                                            },
                                            onCursor = { t -> cursorTime = t },
                                            onShow = { prog -> selected = channel to prog },
                                            onStep = { delta ->
                                                val to = (stepTarget ?: index) + delta
                                                when {
                                                    to in state.channels.indices -> { stepTo(to); true }
                                                    delta < 0 -> false
                                                    else -> true
                                                }
                                            },
                                            onOk = { prog ->
                                                if (!transparentOverlay && okPreviews(channel)) liveVm.onChannelFocused(channel)
                                                else onOk(channel, prog)
                                            },
                                            onMenu = { prog ->
                                                returnTo = null
                                                if (prog != null) menuFor = channel to prog else channelMenuFor = channel
                                            },
                                            onDetails = { prog ->
                                                returnTo = null
                                                if (prog != null) detailsFor = channel to prog
                                            },
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                    else -> {
                        val accent = stageAccent.accent
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = fx(64)),
                            horizontalArrangement = Arrangement.spacedBy(18.mpx),
                        ) {
                            // Left column: Channels
                            CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides edgeScrollSpec) {
                                LazyColumn(
                                    state = rowListState,
                                    modifier = Modifier
                                        .weight(0.46f)
                                        .fillMaxHeight()
                                        .onFocusChanged { gridHasFocus = it.hasFocus }
                                        .focusProperties { onEnter = { runCatching { rowFocus(focusedRow.coerceIn(0, state.channels.size - 1)).requestFocus() } } }
                                        .focusGroup(),
                                    verticalArrangement = Arrangement.spacedBy(6.mpx),
                                    contentPadding = PaddingValues(bottom = 16.mpx),
                                ) {
                                    itemsIndexed(state.channels, key = { _, ch -> ch.id }) { index, channel ->
                                        val isCurrent = index == focusedRow
                                        val rowProgs by produceState(
                                            initialValue = vm.cachedProgrammes(channel),
                                            channel.id,
                                            cacheRevision,
                                        ) {
                                            value = vm.cachedProgrammes(channel) ?: vm.programmesFor(channel)
                                        }
                                        val nowShow = remember(rowProgs, liveNow) {
                                            programmeAt(rowProgs, liveNow)
                                        }
                                        val chName = rowName(channel)
                                        tv.own.owntv.ui.stage.StageSurface(
                                            onClick = {
                                                if (!transparentOverlay && okPreviews(channel)) liveVm.onChannelFocused(channel)
                                                else onOk(channel, nowShow)
                                            },
                                            onLongClick = { returnTo = null; channelMenuFor = channel },
                                            radius = 14.mpx,
                                            focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                                            idle = Modifier.background(
                                                if (isCurrent) accent.copy(alpha = 0.14f) else Color(0xAA10131A),
                                                RoundedCornerShape(14.mpx),
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(84.mpx)
                                                .focusRequester(rowFocus(index))
                                                .onFocusChanged {
                                                    if (it.isFocused) {
                                                        focusedRow = index
                                                        inCellMode = false
                                                        selected = channel to nowShow
                                                        if (!transparentOverlay && (!effectivePreview || !previewOnOk)) liveVm.onChannelFocused(channel)
                                                    }
                                                }
                                                .onPreviewKeyEvent { e ->
                                                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                    when (e.key) {
                                                        Key.DirectionRight -> {
                                                            inCellMode = true
                                                            runCatching { agendaProgrammeFocus.requestFocus() }
                                                            true
                                                        }
                                                        Key.DirectionDown -> {
                                                            val to = (stepTarget ?: index) + 1
                                                            if (to < state.channels.size) { stepTo(to); true } else true
                                                        }
                                                        Key.DirectionUp -> {
                                                            val to = (stepTarget ?: index) - 1
                                                            if (to >= 0) { stepTo(to); true } else false
                                                        }
                                                        Key.Menu -> { returnTo = null; channelMenuFor = channel; true }
                                                        else -> false
                                                    }
                                                },
                                        ) { focused ->
                                            Row(
                                                Modifier.fillMaxSize().padding(horizontal = 14.mpx),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.mpx),
                                            ) {
                                                if (showChannelNumbers) {
                                                    channel.number?.let { num ->
                                                        Text(
                                                            num.toString(),
                                                            style = stageText(17, 700),
                                                            color = if (focused) StageColors.FxText.copy(alpha = 0.75f) else StageColors.Dim,
                                                            modifier = Modifier.width(44.mpx),
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                                EpgCleanChannelLogo(
                                                    logoUrl = channel.displayLogoUrl,
                                                    title = chName,
                                                    height = 48.mpx,
                                                    maxWidth = 92.mpx,
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        chName,
                                                        style = stageText(21, 800),
                                                        color = if (focused) StageColors.FxText else StageColors.Text,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = if (focused) Modifier.basicMarquee() else Modifier,
                                                    )
                                                    nowShow?.let { ns ->
                                                        Text(
                                                            ns.title,
                                                            style = stageText(16, 500),
                                                            color = if (focused) StageColors.FxText.copy(alpha = 0.82f) else StageColors.Muted,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = if (focused) Modifier.basicMarquee() else Modifier,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Right column: Full readable vertical schedule of focused channel
                            val dayStart = localMidnight(cursorTime)
                            val dayEnd = dayStart + 24L * 3_600_000L
                            val visibleProgs = remember(agendaProgrammes, dayStart, dayEnd, liveNow) {
                                val all = agendaProgrammes.orEmpty()
                                val sameDay = all.filter { it.stopMs > dayStart && it.startMs < dayEnd }
                                val filtered = if (dayStart == localMidnight(liveNow)) {
                                    sameDay.filter { it.stopMs > liveNow - 30 * 60_000L }.ifEmpty { sameDay }
                                } else sameDay
                                filtered.ifEmpty { all.filter { it.stopMs > liveNow - 30 * 60_000L }.take(30) }
                            }
                            val progListState = rememberLazyListState()
                            LaunchedEffect(activeChannel?.id, dayStart) {
                                val nowIdx = visibleProgs.indexOfFirst { liveNow in it.startMs until it.stopMs }.coerceAtLeast(0)
                                runCatching { progListState.scrollToItem(nowIdx) }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(18.mpx))
                                    .background(Color(0xAA0D1017))
                                    .border(1.mpx, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.mpx))
                                    .padding(14.mpx),
                            ) {
                                if (visibleProgs.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (agendaProgrammes == null) "Cargando programación…" else stringResource(R.string.content_epg_no_programme),
                                            style = stageText(18, 500),
                                            color = StageColors.Muted,
                                        )
                                    }
                                } else {
                                    val firstAirIdx = visibleProgs.indexOfFirst { liveNow in it.startMs until it.stopMs }.coerceAtLeast(0)
                                    LazyColumn(
                                        state = progListState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .onFocusChanged { if (it.hasFocus) inCellMode = true }
                                            .focusGroup(),
                                        verticalArrangement = Arrangement.spacedBy(8.mpx),
                                        contentPadding = PaddingValues(bottom = 14.mpx),
                                    ) {
                                        itemsIndexed(visibleProgs, key = { _, p -> "${p.id}_${p.startMs}" }) { pIdx, prog ->
                                            val airingNow = liveNow in prog.startMs until prog.stopMs
                                            val span = (prog.stopMs - prog.startMs).coerceAtLeast(1L)
                                            val progFrac = ((liveNow - prog.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                                            val mins = ((prog.stopMs - prog.startMs) / 60_000L).toInt().coerceAtLeast(1)
                                            tv.own.owntv.ui.stage.StageSurface(
                                                onClick = { activeChannel?.let { ch -> onOk(ch, prog) } },
                                                onLongClick = { activeChannel?.let { ch -> returnTo = null; menuFor = ch to prog } },
                                                radius = 14.mpx,
                                                focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                                                idle = Modifier.background(
                                                    if (airingNow) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
                                                    RoundedCornerShape(14.mpx),
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(if (pIdx == firstAirIdx) Modifier.focusRequester(agendaProgrammeFocus) else Modifier)
                                                    .onFocusChanged {
                                                        if (it.isFocused && activeChannel != null) {
                                                            selected = activeChannel to prog
                                                        }
                                                    }
                                                    .onPreviewKeyEvent { e ->
                                                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
                                                            inCellMode = false
                                                            runCatching { rowFocus(focusedRow.coerceIn(0, state.channels.size - 1)).requestFocus() }
                                                            true
                                                        } else false
                                                    },
                                            ) { focused ->
                                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.mpx, vertical = 12.mpx)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.mpx),
                                                    ) {
                                                        if (airingNow) {
                                                            Text(
                                                                "AHORA",
                                                                style = stageText(12, 800),
                                                                color = if (focused) StageColors.FxText else accent,
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(5.mpx))
                                                                    .background(if (focused) Color.White.copy(alpha = 0.18f) else accent.copy(alpha = 0.18f))
                                                                    .padding(horizontal = 7.mpx, vertical = 2.mpx),
                                                            )
                                                        }
                                                        Text(
                                                            "${agendaFormatTime(prog.startMs)} – ${agendaFormatTime(prog.stopMs)}",
                                                            style = stageText(16.5f, 700),
                                                            color = if (focused) StageColors.FxText else StageColors.Muted,
                                                        )
                                                        Text(
                                                            "· $mins min",
                                                            style = stageText(15.5f, 500),
                                                            color = if (focused) StageColors.FxText.copy(alpha = 0.78f) else StageColors.Dim,
                                                        )
                                                    }
                                                    Spacer(Modifier.height(5.mpx))
                                                    Text(
                                                        prog.title,
                                                        style = stageText(22, 800),
                                                        color = if (focused) StageColors.FxText else StageColors.Text,
                                                        maxLines = if (focused) 1 else 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = if (focused) Modifier.basicMarquee() else Modifier,
                                                    )
                                                    prog.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                                        Spacer(Modifier.height(4.mpx))
                                                        Text(
                                                            desc,
                                                            style = stageText(15.5f, 400),
                                                            color = if (focused) StageColors.FxText.copy(alpha = 0.82f) else StageColors.Muted,
                                                            maxLines = 2,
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
                                                                    .fillMaxWidth(progFrac)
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
                    }
                }
            }

            // Guide preview is always pinned to top.
        }
        }
    }

    menuFor?.let { (ch, p) ->
        val formatTime = tv.own.owntv.ui.format.rememberSystemTimeFormatter()
        GuideProgrammeMenu(
            title = p.title,
            subtitle = listOf(
                stringResource(R.string.content_live_time_range_plain, formatTime(p.startMs), formatTime(p.stopMs)),
                listOfNotNull(ch.number?.toString(), ProviderTags.parse(ch.name).name).joinToString(" "),
            ).joinToString(" · "),
            actions = actionsFor(ch, p),
            leadMinutes = leadMinutes,
            onDetails = { detailsFor = ch to p },
            onDismiss = { menuFor = null },
        )
    }
    detailsFor?.let { (ch, p) ->
        ProgrammeDayPage(
            vm = vm,
            channel = ch,
            focusStartMs = p.startMs,
            onWatch = { watch(ch) },
            onPlayFromStart = { prog -> playFromStart(ch, prog) },
            onDismiss = { detailsFor = null },
        )
    }
    recordMenuFor?.let { (ch, p) -> GuideRecordMenu(title = p.title, actions = actionsFor(ch, p), onDismiss = { recordMenuFor = null }) }
    askPlayerFor?.let { (ch, p) ->
        GuideCatchupChooser(
            onInternal = { vm.noteChannelTuned(ch); onPlayCatchup(ch, p) },
            onExternal = { vm.noteChannelTuned(ch); vm.playCatchupExternal(ch, p) },
            onDismiss = { askPlayerFor = null },
        )
    }
    if (orderOpen) {
        val showEmpty by vm.showEmpty.collectAsStateWithLifecycle()
        GuideOrderMenu(
            current = sortGuide, onPick = vm::setGuideSort,
            showEmpty = showEmpty, onShowEmpty = vm::setShowEmpty,
            showPreview = guidePreview, onShowPreview = vm::setGuidePreview,
            headerStyle = headerStyle,
            onToggleHeaderStyle = { PlayerStylePrefs.setEpgHeaderStyle(context, headerStyle.next()) },
            onDismiss = { orderOpen = false },
        )
    }
    if (headerStyleOpen) {
        GuideHeaderStyleMenu(
            current = headerStyle,
            onPick = { PlayerStylePrefs.setEpgHeaderStyle(context, it) },
            onDismiss = { headerStyleOpen = false },
        )
    }
    channelMenuFor?.let { ch ->
        GuideChannelMenu(
            channel = ch,
            isFavorite = ch.id in vm.favoriteChannelIds.collectAsStateWithLifecycle().value,
            epgOffsetValue = vm.currentEpgShift(ch)?.let { liveEpgShiftLabel(it) } ?: stringResource(R.string.content_epg_offset_global_short),
            onWatch = { watch(ch) },
            onFavorite = { vm.toggleFavoriteChannel(ch) },
            onAutoMatch = { vm.autoMatchOne(ch) },
            onPickEpg = { matchingChannel = ch },
            onEpgOffset = { offsetChannel = ch },
            onDismiss = { channelMenuFor = null },
        )
    }
    if (dayOpen) {
        val days = remember(state.windowStart, state.windowEnd) {
            generateSequence(localMidnight(state.windowStart)) { localMidnight(it + 36L * 60 * 60 * 1000) }.takeWhile { it < state.windowEnd }.toList()
        }
        val currentDay by remember { derivedStateOf { localMidnight(timeAt(scrollPx + timelinePx * 0.25f)) } }
        GuideDayMenu(
            days = days,
            currentDay = currentDay,
            onPick = { day ->
                val now = System.currentTimeMillis()
                val target = day + (now - localMidnight(now))
                cursorTime = target
                showTime(target)
            },
            onDismiss = { dayOpen = false },
        )
    }
    offsetChannel?.let { channel ->
        tv.own.owntv.features.live.EpgOffsetDialog(
            channelName = channel.name,
            currentMinutes = vm.currentEpgShift(channel),
            globalMinutes = vm.globalEpgShift(),
            onSet = { vm.setEpgShift(channel, it) },
            onDismiss = { offsetChannel = null },
        )
    }
    matchingChannel?.let { channel ->
        tv.own.owntv.features.live.EpgMatchDialog(
            channelName = channel.name,
            currentMatch = vm.currentEpgMatch(channel),
            loadChannels = { vm.availableEpgChannels(channel.name, it) },
            onPick = { vm.setEpgMatch(channel, it); matchingChannel = null },
            onClear = { vm.setEpgMatch(channel, null); matchingChannel = null },
            onDismiss = { matchingChannel = null },
        )
    }
    if (review.isNotEmpty()) {
        val includeLogos by vm.includeGuideLogos.collectAsStateWithLifecycle()
        val settingsVm: tv.own.owntv.features.settings.SettingsViewModel = koinViewModel()
        val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
        val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
        val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
        GuideReviewPopup(
            suggestions = review,
            matchedCount = (matchSummary as? EpgMatchSummary.AutoMatched)?.applied,
            includeLogos = includeLogos,
            onIncludeLogos = vm::setIncludeGuideLogos,
            onAccept = vm::acceptSuggestion,
            onSkip = vm::dismissSuggestion,
            onAcceptAll = vm::acceptAllSuggestions,
            onSkipAll = vm::clearReview,
            onDone = vm::clearReview,
            chNavEnabled = chNavEnabled,
            chNavUpSkip = chNavUpSkip,
            chNavDownSkip = chNavDownSkip,
        )
    }
}

@Composable
private fun GuideRow(
    vm: EpgViewModel,
    channel: ChannelEntity,
    name: String,
    dot: Color?,
    labelWidth: androidx.compose.ui.unit.Dp,
    numberWidth: androidx.compose.ui.unit.Dp,
    showNumber: Boolean = true,
    windowStart: Long,
    windowEnd: Long,
    now: Long,
    scrollPx: () -> Int,
    focusRequester: FocusRequester,
    selectedRow: Boolean,
    cursorTime: Long,
    cellMode: Boolean,
    onEnterCell: () -> Unit,
    recordingStarts: Set<Long>,
    reminderStarts: Set<Long>,
    onFocused: () -> Unit,
    onCursor: (Long) -> Unit,
    onShow: (EpgProgrammeEntity?) -> Unit,
    onStep: (Int) -> Boolean,
    onOk: (EpgProgrammeEntity?) -> Unit,
    onMenu: (EpgProgrammeEntity?) -> Unit,
    onDetails: (EpgProgrammeEntity?) -> Unit,
) {
    val cacheRevision by vm.cacheRevision.collectAsStateWithLifecycle()
    val programmes by produceState(initialValue = vm.cachedProgrammes(channel), channel.id, windowStart, cacheRevision) {
        value = vm.cachedProgrammes(channel) ?: vm.programmesFor(channel)
    }
    var focused by remember { mutableStateOf(false) }
    var okDown by remember { mutableStateOf(false) }
    LaunchedEffect(focused, cursorTime, programmes) { if (focused) onShow(programmeAt(programmes, cursorTime)) }
    val rowSelected = focused && !cellMode
    Row(Modifier.fillMaxWidth().height(GuideGridDefaults.RowHeight), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .width(labelWidth)
                .fillMaxHeight()
                .padding(end = 8.mpx)
                .border(
                    width = if (selectedRow) 2.mpx else 1.mpx,
                    color = if (selectedRow) stageAccent.accent else Color.White.copy(alpha = 0.13f),
                    shape = RoundedCornerShape(14.mpx),
                )
                .padding(horizontal = 12.mpx),
            horizontalArrangement = Arrangement.spacedBy(10.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showNumber) {
                Text(
                    channel.number?.toString().orEmpty(),
                    style = stageText(20, 700),
                    color = if (selectedRow) stageAccent.accent else StageColors.Dim,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.width(numberWidth),
                )
            }
            EpgCleanChannelLogo(
                logoUrl = channel.displayLogoUrl,
                title = name,
                height = 54.mpx,
                maxWidth = 92.mpx,
            )
            Text(
                name,
                style = stageText(21, 700),
                color = if (selectedRow) StageColors.Text else StageColors.Body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).then(if (selectedRow) Modifier.basicMarquee() else Modifier),
            )
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
                .onPreviewKeyEvent { e ->
                    val progs = programmes.orEmpty()
                    val down = e.type == KeyEventType.KeyDown
                    when (e.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            val repeat = e.nativeKeyEvent.repeatCount
                            if (down && repeat == 0) okDown = true
                            else if (down && okDown) { okDown = false; onMenu(programmeAt(progs, cursorTime)) }
                            else if (!down && okDown) { okDown = false; if (cellMode) onOk(programmeAt(progs, cursorTime)) else onEnterCell() }
                            true
                        }
                        Key.Menu -> { if (down) onMenu(programmeAt(progs, cursorTime)); true }
                        Key.Info -> { if (down) onDetails(programmeAt(progs, cursorTime)); true }
                        Key.DirectionLeft -> if (!cellMode) false else {
                            val next = cursorStep(progs, cursorTime, -1, windowStart, windowEnd)
                            if (next >= cursorTime || cursorTime <= windowStart + 60_000L) {
                                false
                            } else {
                                if (down) onCursor(next)
                                true
                            }
                        }
                        Key.DirectionRight -> {
                            if (down && !cellMode) onEnterCell()
                            else if (down) onCursor(cursorStep(progs, cursorTime, +1, windowStart, windowEnd))
                            true
                        }
                        Key.DirectionUp -> if (down) onStep(-1) else true
                        Key.DirectionDown -> if (down) onStep(+1) else true
                        else -> false
                    }
                }
                .focusable()
                .then(if (rowSelected) Modifier.stageFocusLook(tv.own.owntv.ui.stage.StageFocus.FX, 14.mpx) else Modifier),
        ) {
            programmes?.let { progs ->
                val catchupIds = remember(progs, channel, now) { progs.filter { vm.canCatchup(channel, it, now) }.mapTo(HashSet()) { it.id } }
                ProgrammeStripCanvas(
                    programmes = progs,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    now = now,
                    focusTime = if (focused && cellMode) cursorTime else null,
                    catchupIds = catchupIds,
                    recordingStarts = recordingStarts,
                    reminderStarts = reminderStarts,
                    scrollPx = scrollPx,
                )
            }
        }
    }
}

@Composable
private fun GuideEmpty(title: String, body: String? = null, action: String? = null, actionIcon: OwnTVIcon = OwnTVIcon.ADD, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().padding(bottom = 80.mpx), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = stageText(24, 700), color = StageColors.Text, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 900.mpx))
            if (body != null) {
                Text(body, style = stageText(19, 400), color = StageColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 900.mpx).padding(top = 8.mpx))
            }
            if (action != null) {
                Spacer(Modifier.height(24.mpx))
                StageButton(action, onClick = onAction, icon = actionIcon, height = 56.mpx, textSize = 19)
            }
        }
    }
}

@Composable
private fun GuideKeyHints(cellMode: Boolean) {
    val hints = if (cellMode) {
        listOf(
            stringResource(R.string.common_ok) to stringResource(R.string.content_key_watch),
            "◀ ▶" to stringResource(R.string.content_key_programmes),
            stringResource(R.string.common_back) to stringResource(R.string.content_key_channels),
            stringResource(R.string.content_key_hold_ok) to stringResource(R.string.content_key_options),
        )
    } else {
        listOf(
            stringResource(R.string.common_ok) to stringResource(R.string.content_key_browse),
            "▲ ▼" to stringResource(R.string.content_key_channels),
            "◀" to stringResource(R.string.content_key_menu),
            stringResource(R.string.content_key_hold_ok) to stringResource(R.string.content_key_options),
        )
    }
    tv.own.owntv.ui.stage.StageKeyHints(hints)
}


@Composable
private fun EpgCleanChannelLogo(
    logoUrl: String?,
    title: String?,
    height: androidx.compose.ui.unit.Dp,
    maxWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val cleanModel = tv.own.owntv.ui.components.rememberCleanLogoModel(logoUrl)
    Box(
        modifier = modifier
            .height(height)
            .widthIn(min = height, max = maxWidth),
        contentAlignment = Alignment.Center,
    ) {
        if (cleanModel != null) {
            AsyncImage(
                model = cleanModel,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxHeight().widthIn(max = maxWidth),
            )
        } else {
            Text(
                (title ?: "?").take(4).uppercase(),
                style = stageText(16, 800),
                color = stageAccent.accent,
                maxLines = 1,
            )
        }
    }
}
