package tv.own.owntv.features.live

import tv.own.owntv.ui.components.onDpadLeft
import tv.own.owntv.core.epg.displayLogoUrl
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.focus.FocusRequester as RowFocus
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import androidx.tv.material3.Text
import tv.own.owntv.R
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import tv.own.owntv.core.customize.CustomizeKeys
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.database.entity.ContentOrderEntity
import tv.own.owntv.features.categorylock.focusListAfterSheet
import tv.own.owntv.features.categorylock.rememberListPinFocus
import tv.own.owntv.features.customize.MoveToCategoryDialog
import tv.own.owntv.features.settings.SettingsViewModel
import tv.own.owntv.core.settings.PanelSection
import tv.own.owntv.features.settings.data.computePanelWidths
import tv.own.owntv.features.settings.rememberPanelShares
import tv.own.owntv.features.shell.components.RailCategoryMenu
import tv.own.owntv.ui.components.MoveOrderOverlay
import tv.own.owntv.core.live.hasFixedOrder
import tv.own.owntv.ui.components.chNavPaging
import tv.own.owntv.ui.components.jumpLazyListTo
import tv.own.owntv.ui.components.longPressMenuGuard
import tv.own.owntv.ui.components.trapAllFocusExit
import tv.own.owntv.core.model.ContentMenu
import tv.own.owntv.ui.components.MenuAction
import tv.own.owntv.ui.components.arranged
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.OwnTVSpinner
import tv.own.owntv.ui.components.TextInputDialog
import tv.own.owntv.ui.components.gridFocusTarget
import tv.own.owntv.ui.format.rememberBestDateFormatter
import tv.own.owntv.ui.format.rememberSystemTimeFormatter
import tv.own.owntv.core.live.LiveKey
import tv.own.owntv.core.live.ProviderTags

/** Live TV: the channel list, the stage beside it and the categories as a sheet or a column. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LiveScreen(
    onFullscreen: () -> Unit,
    onChildFocused: () -> Unit,
    modifier: Modifier = Modifier,
    previewEnabled: Boolean = true,
    restoreFocus: Boolean = false,
    onRestored: () -> Unit = {},
    /**
     * Pins the list to one folder and takes the category rail away — how More → Favourites and
     * More → History show channels without a second copy of this list existing.
     */
    lockedKey: LiveKey? = null,
    /** Guide view (Live TV tool row): opens the TV Guide until an in-place guide exists. */
    onOpenGuide: () -> Unit = {},
    /** Hands the shell Live TV's way in from the top header bar. */
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
) {
    val vm: LiveViewModel = koinViewModel()
    val lockVm: tv.own.owntv.features.categorylock.CategoryLockViewModel = koinViewModel()
    // Locking and unlocking are one pair: the pin belongs to this screen's lifetime, not to the view
    // model's. On the television that view model is a single instance shared with the browse section,
    // so a pin left behind froze its category rail. `DisposableEffect` (not `LaunchedEffect`) also
    // means the pin is in place before the first frame, so the list never flashes the wrong folder.
    if (lockedKey != null) {
        val pinned = lockedKey
        DisposableEffect(pinned) {
            vm.lock(pinned)
            onDispose { vm.unlock() }
        }
    }
    val railItems by vm.railItems.collectAsStateWithLifecycle()
    val providerNames by vm.providerNames.collectAsStateWithLifecycle()
    val showingFolders by vm.showingFolders.collectAsStateWithLifecycle()
    val hasCategories = remember(railItems, lockedKey) {
        lockedKey == null && railItems.any { it.key is LiveKey.Folder || it.key is LiveKey.Custom }
    }
    val inFolderGrid = hasCategories && showingFolders
    val headerOffset = if (hasCategories) 1 else 0
    val railFocus = remember { FocusRequester() }
    val selectedKey by vm.selectedKey.collectAsStateWithLifecycle()
    val count by vm.count.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val showChannelNumbers by vm.showChannelNumbers.collectAsStateWithLifecycle()
    val externalPlayerOn by vm.externalPlayerOn.collectAsStateWithLifecycle()
    val catchupPlayer by vm.catchupPlayer.collectAsStateWithLifecycle()
    val previewChannel by vm.previewChannel.collectAsStateWithLifecycle()
    val previewCategoryName by vm.previewCategoryName.collectAsStateWithLifecycle()
    val previewArmed by vm.previewArmed.collectAsStateWithLifecycle()
    val previewBlockedSingleSession by vm.previewBlockedSingleSession.collectAsStateWithLifecycle()
    val nowNext by vm.nowNext.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    /** The search field's keyboard is open — ◀ then moves the text cursor, not to Categories. */
    var searchEditing by remember { mutableStateOf(false) }
    val sortMode by vm.sortMode.collectAsStateWithLifecycle()
    val livePreviewSetting by vm.livePreviewEnabled.collectAsStateWithLifecycle()
    val previewOnOk by vm.livePreviewOnOk.collectAsStateWithLifecycle()
    val paneChannel by vm.paneChannel.collectAsStateWithLifecycle()
    val channels = vm.channels.collectAsLazyPagingItems()
    val moveState by vm.moveState.collectAsStateWithLifecycle()
    val categoryMoveState by vm.categoryMoveState.collectAsStateWithLifecycle()

    // Current programme title for each loaded channel (id → title), against the stored guide. Drives
    // the small "now playing" subtitle on each channel row. Channels with no guide are absent from the
    // map → their row shows no second line.
    //
    // An appended page asks only about the channels it added; the view model keeps the rest. This
    // used to re-query every loaded channel on every append and again every 60 seconds, which deep
    // in a large category was a dozen chunked queries a minute to learn nothing new.
    val nowPlaying by vm.nowPlaying.collectAsStateWithLifecycle()
    // "Seguir viendo" now lives cleanly inside Live TV Categories (LiveKey.History) instead of an extra top strip.
    val loadedChannels = if (inFolderGrid) emptyList() else channels.itemSnapshotList.items.filterNotNull()
    LaunchedEffect(inFolderGrid, loadedChannels.size, loadedChannels.firstOrNull()?.id, loadedChannels.lastOrNull()?.id) {
        if (!inFolderGrid && loadedChannels.isNotEmpty()) vm.ensureNowPlaying(loadedChannels)
    }
    // Fast EPG warm-up after entering a channel list (skipped while browsing the folder grid to save CPU/RAM)
    LaunchedEffect(inFolderGrid, selectedKey) {
        if (inFolderGrid) return@LaunchedEffect
        for (waitMs in listOf(600L, 1_600L)) {
            kotlinx.coroutines.delay(waitMs)
            val snap = channels.itemSnapshotList.items.filterNotNull()
            if (snap.isNotEmpty()) {
                vm.refreshNowPlaying(snap)
                if (nowNext == null) {
                    val target = previewChannel ?: snap.firstOrNull()
                    if (target != null) vm.onChannelFocused(target)
                }
            }
        }
    }
    // Turnover happens on the minute while viewing channels
    LaunchedEffect(inFolderGrid) {
        if (inFolderGrid) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000 - (now % 60_000))
            vm.refreshNowPlaying(channels.itemSnapshotList.items.filterNotNull())
        }
    }
    val rowClockMs = rememberMinuteClock()
    // Preview runs only when the player isn't busy (previewEnabled) AND the user hasn't turned it off.
    // Video preview disabled in Live TV browse (screenshot 599 style — zero Amlogic decoder churn).
    val effectivePreview = false

    // NOTE: do NOT stop the player when LiveScreen leaves composition — going fullscreen disposes
    // this screen, and stopping here would abort the stream that was just started. Playback is
    // stopped on fullscreen exit (shell BackHandler) instead.

    // Auto-select first TV channel only when inside a channel list (not while browsing the folder grid).
    LaunchedEffect(inFolderGrid, channels.itemCount, previewChannel?.id, effectivePreview) {
        if (inFolderGrid) return@LaunchedEffect
        val cur = previewChannel
        val curIsRadio = cur != null && tv.own.owntv.core.parser.OtvMetadataStore.isRadioChannel(cur.sourceId, cur.remoteId, cur.name, cur.streamUrl)
        if (curIsRadio) vm.clearRadioPreviewIfActive()
        if ((cur == null || curIsRadio) && channels.itemCount > 0) {
            val first = channels.peek(0) ?: channels.itemSnapshotList.items.firstOrNull()
            if (first != null) {
                vm.onChannelFocused(first)
                if (effectivePreview) vm.playPreview(first)
            }
        }
    }

    // In-pane preview: play the focused channel after focus settles.
    LaunchedEffect(previewChannel?.id, effectivePreview, previewArmed, previewOnOk) {
        if (previewOnOk || !effectivePreview) return@LaunchedEffect
        val ch = previewChannel ?: return@LaunchedEffect
        if (tv.own.owntv.core.parser.OtvMetadataStore.isRadioChannel(ch.sourceId, ch.remoteId, ch.name, ch.streamUrl)) return@LaunchedEffect
        delay(650)
        vm.playPreview(ch)
    }
    // With "OK previews first" the pane plays only what OK chose (or the channel just watched full
    // screen); this takes it back whenever the pane can play again — back from the player or another tab.
    LaunchedEffect(effectivePreview, previewArmed, previewOnOk) {
        if (!previewOnOk || !effectivePreview || !previewArmed) return@LaunchedEffect
        vm.paneChannel.value?.let(vm::playPreview)
    }

    val initialSavedScroll = remember { vm.savedListScrollOf(selectedKey) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(
        initialFirstVisibleItemIndex = initialSavedScroll.first,
        initialFirstVisibleItemScrollOffset = initialSavedScroll.second,
    )
    val selFocus = remember { FocusRequester() }
    val firstItemFocus = remember { FocusRequester() }
    // Right from the rail on an empty list: the list's search box, so a search with no results can be cleared.
    val listSearchFocus = remember { FocusRequester() }

    // CH+- key paging: shared settings + a hoisted rail state so the same modifier can page both the
    // category rail and this channel list. Channel-list pane focus is tracked separately from rail
    // focus so chNavPaging only consumes the keys for whichever pane is active.
    val settingsVm: SettingsViewModel = koinViewModel()
    val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
    val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
    val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
    val rememberLive by settingsVm.rememberLastLive.collectAsStateWithLifecycle()

    // "Remember last item per category": ON → each category keeps its own scroll position via a per-category
    // state map (so A→B→A lands back where you were in A). OFF → reset the shared state to the top whenever
    // the category changes (fixes the cross-category scroll-leak bug).
    val perCategoryStates = remember { mutableStateMapOf<LiveKey, androidx.compose.foundation.lazy.LazyListState>() }
    val perCategoryChannelIds = remember { mutableStateMapOf<LiveKey, Long>() }
    val effectiveListState =
        if (rememberLive) perCategoryStates.getOrPut(selectedKey) {
            val saved = vm.savedListScrollOf(selectedKey)
            androidx.compose.foundation.lazy.LazyListState(saved.first, saved.second)
        }
        else listState
    var lastResetKey by remember { mutableStateOf(selectedKey) }
    LaunchedEffect(selectedKey, rememberLive) {
        if (!rememberLive && selectedKey != lastResetKey) {
            lastResetKey = selectedKey
            vm.saveListScroll(selectedKey, 0, 0)
            runCatching { listState.scrollToItem(0) }
        } else {
            lastResetKey = selectedKey
        }
    }
    DisposableEffect(selectedKey, effectiveListState, inFolderGrid) {
        onDispose {
            if (!inFolderGrid) {
                vm.saveListScroll(selectedKey, effectiveListState.firstVisibleItemIndex, effectiveListState.firstVisibleItemScrollOffset)
            }
        }
    }
    val catListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val categoryQuery by vm.categoryQuery.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var channelPaneFocused by remember { mutableStateOf(false) }
    var railPaneFocused by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ChannelEntity?>(null) }
    var matchingEpg by remember { mutableStateOf<ChannelEntity?>(null) }
    var offsettingEpg by remember { mutableStateOf<ChannelEntity?>(null) }
    var catchupChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    // The channel the "Schedule recording…" dialog is open for (#2).
    var schedulingChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    // Programme picked in the catch-up dialog, awaiting the "Watch from start / Watch channel" choice.
    // The Live picker used to start the archive straight from the pick, so the same programme opened
    // from the Guide (which asks) and from here behaved differently — this makes the two match.
    var catchupDetail by remember {
        mutableStateOf<Pair<ChannelEntity, tv.own.owntv.core.database.entity.EpgProgrammeEntity>?>(null)
    }
    var contextChannel by remember { mutableStateOf<ChannelEntity?>(null) } // long-press quick menu
    // Multiview: whether the menu offers it at all, how many tiles the grid has, and the confirmation
    // after a channel is kept (null = nothing to say).
    val liveSettings = koinInject<tv.own.owntv.core.settings.SettingsRepository>()
    val multiviewEnabled by liveSettings.multiviewEnabled.collectAsStateWithLifecycle(false)
    val multiviewTiles by liveSettings.multiviewTiles.collectAsStateWithLifecycle(
        tv.own.owntv.core.live.DEFAULT_MULTIVIEW_TILES,
    )
    // Also says where a scheduled recording landed ("Will record Sat 21:00").
    val multiviewToast = tv.own.owntv.ui.components.rememberInAppToast()
    val recordingChannelIds by vm.recordingChannelIds.collectAsStateWithLifecycle()
    // Resolved through resources rather than stringResource: the count is only known inside the click.
    val multiviewRes = androidx.compose.ui.platform.LocalResources.current
    var contextCategory by remember { mutableStateOf<LiveRailItem?>(null) }
    // The rail row a category menu was opened from, kept after the menu closes so the cursor can go
    // back to that exact row. Held as a key, not an index: a Move changes the row's position.
    var contextCategoryKey by remember { mutableStateOf<LiveKey?>(null) }
    var railFocusRow by remember { mutableStateOf<Int?>(null) }
    // The channel the "Move to category…" flow is moving, with the origin captured at
    // menu-open time (the rail can't change under the modal, but capturing is still safer).
    var moveItem by remember { mutableStateOf<ChannelEntity?>(null) }
    var moveOriginKey by remember { mutableStateOf<String?>(null) }
    var moveOriginName by remember { mutableStateOf<String?>(null) }
    var creatingCategory by remember { mutableStateOf(false) }
    // When the long-press menu closes (Cancel, Favourite, Hide) WITHOUT opening another dialog, return focus
    // to the channel it was opened from — otherwise focus falls back to the nav panel.
    var contextMenuOpen by remember { mutableStateOf(false) }
    // Id of the channel the context menu was opened on, plus a dedicated requester bound to that row.
    // The previous restore was racy (delay(60) + selFocus bound to the *previewed* channel): when the
    // menu scrim disposed the focused menu button, Compose auto-restored focus and the category rail's
    // entry-redirect pinned it to the rail before selFocus.requestFocus() ran. Tracking the long-press
    // target by id and binding a dedicated requester makes the restore deterministic.
    var contextChannelId by remember { mutableStateOf<Long?>(null) }
    val contextFocus = remember { FocusRequester() }
    var enteringMoveMode by remember { mutableStateOf(false) }
    LaunchedEffect(moveState) { if (moveState != null) enteringMoveMode = false }
    // Bring row [idx] on screen only when it is not already fully there: returning focus to a row
    // that is visible must not yank the list so that row jumps to the top.
    suspend fun revealRow(idx: Int) {
        val lazyIdx = idx + headerOffset
        val info = effectiveListState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == lazyIdx }
        val fullyVisible = row != null && row.offset >= info.viewportStartOffset && row.offset + row.size <= info.viewportEndOffset
        if (!fullyVisible) runCatching { effectiveListState.scrollToItem(lazyIdx) }
    }
    // One requester per row position, for ▲/▼ stepping. Only composed rows are attached.
    val rowRequesters = remember { HashMap<Int, RowFocus>() }
    fun rowFocus(i: Int): RowFocus = rowRequesters.getOrPut(i) { RowFocus() }
    // Move to row [i]: scroll just enough to show it with one row of room (the edge-scroll rule), wait for
    // it to be laid out, then focus it. Works for a held key: nothing depends on focus search.
    // The row a burst of presses is heading for: every press counts from there, not from the row that
    // still has focus, and the newest press cancels the step still in flight.
    var stepTarget by remember { mutableStateOf<Int?>(null) }
    var stepJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun stepTo(i: Int) {
        stepTarget = i
        stepJob?.cancel()
        stepJob = scope.launch {
            val lazyIdx = i + headerOffset
            val info = effectiveListState.layoutInfo
            val row = info.visibleItemsInfo.firstOrNull { it.index == lazyIdx }
            val step = ((info.visibleItemsInfo.firstOrNull()?.size ?: 0) + info.mainAxisItemSpacing).toFloat()
            val delta = when {
                row == null -> if (lazyIdx > (info.visibleItemsInfo.lastOrNull()?.index ?: 0)) step else -step
                row.offset - step < info.viewportStartOffset -> row.offset - step - info.viewportStartOffset
                row.offset + row.size + step > info.viewportEndOffset -> row.offset + row.size + step - info.viewportEndOffset
                else -> 0f
            }
            if (delta != 0f) {
                val snapped = if (step > 0f) {
                    if (delta > 0f) kotlin.math.ceil((delta / step).toDouble()).toFloat() * step
                    else kotlin.math.floor((delta / step).toDouble()).toFloat() * step
                } else delta
                runCatching { effectiveListState.scrollBy(snapped) }
            }
            if (effectiveListState.layoutInfo.visibleItemsInfo.none { it.index == lazyIdx }) runCatching { effectiveListState.scrollToItem(lazyIdx) }
            withFrameNanos { }
            runCatching { rowFocus(i).requestFocus() }
            stepTarget = null
        }
    }
    // Land focus back on the long-pressed channel's row (or a sensible fallback if it's gone).
    suspend fun restoreToContextRow() {
        val targetId = contextChannelId
        if (targetId == null) { runCatching { selFocus.requestFocus() }; return }

        val idx = channels.itemSnapshotList.items.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            revealRow(idx)
            withFrameNanos { } // wait one frame so the row is laid out and contextFocus is attached
            runCatching { contextFocus.requestFocus() }
        } else {
            // Row is gone (e.g. "Hide channel" removed it) — clear the anchor and land on the first row.
            contextChannelId = null
            runCatching { firstItemFocus.requestFocus() }
        }
    }
    LaunchedEffect(contextChannel) {
        val opened = contextChannel != null
        if (opened) { contextMenuOpen = true; return@LaunchedEffect }
        if (!contextMenuOpen) return@LaunchedEffect
        contextMenuOpen = false
        // A follow-up dialog (rename / match EPG / catch-up / move) grabs focus itself — only restore
        // for plain closes (Cancel, Favourite, Hide, Close). Those dialogs restore on their own close.
        if (renaming != null || matchingEpg != null || offsettingEpg != null || catchupChannel != null || schedulingChannel != null || enteringMoveMode ||
            moveItem != null || creatingCategory
        ) return@LaunchedEffect
        restoreToContextRow()
    }
    // The context menu closes before the shared Move-to-category dialog opens. Treat both the move
    // picker and its nested New-category prompt as one focus-owning flow, then restore the original
    // row only after the whole flow closes. Otherwise the menu-close effect can steal focus behind
    // the new dialog.
    var moveCategoryWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(moveItem, creatingCategory) {
        if (moveItem != null || creatingCategory) {
            moveCategoryWasOpen = true
        } else if (moveCategoryWasOpen) {
            moveCategoryWasOpen = false
            restoreToContextRow()
        }
    }
    // Rename restoration: re-assert row focus after dialog closes.
    var renameWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(renaming) {
        if (renaming != null) { renameWasOpen = true; return@LaunchedEffect }
        if (!renameWasOpen) return@LaunchedEffect
        renameWasOpen = false
        repeat(5) {
            delay(200)
            restoreToContextRow()
        }
    }
    // Catch-up restoration.
    var catchupWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(catchupChannel, catchupDetail) {
        if (catchupChannel != null || catchupDetail != null) { catchupWasOpen = true; return@LaunchedEffect }
        if (!catchupWasOpen) return@LaunchedEffect
        catchupWasOpen = false
        restoreToContextRow()
    }
    // Schedule-recording restoration.
    var schedulingWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(schedulingChannel) {
        if (schedulingChannel != null) { schedulingWasOpen = true; return@LaunchedEffect }
        if (!schedulingWasOpen) return@LaunchedEffect
        schedulingWasOpen = false
        restoreToContextRow()
    }
    // Channel reorder restoration.
    var reorderWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(moveState) {
        if (moveState != null) { reorderWasOpen = true; return@LaunchedEffect }
        if (!reorderWasOpen) return@LaunchedEffect
        reorderWasOpen = false
        restoreToContextRow()
    }
    // The Match EPG dialog grabbed focus while open — when it closes (pick/clear/dismiss), put focus
    // back on the channel it was opened for instead of letting it fall to the nav panel.
    var matchEpgWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(matchingEpg) {
        if (matchingEpg != null) { matchEpgWasOpen = true; return@LaunchedEffect }
        if (!matchEpgWasOpen) return@LaunchedEffect
        matchEpgWasOpen = false
        restoreToContextRow()
        // Picking a match rewrites customizations, which recreates the pager on its own schedule —
        // the rebuilt rows land a moment later and yank focus off the row we just restored, and the
        // exact timing varies with list size. Re-assert the target row briefly instead of racing a
        // single load-state transition.
        repeat(5) {
            delay(200)
            restoreToContextRow()
        }
    }
    // Same for the EPG-offset dialog: it owns focus while open, so hand it back to the channel row.
    var epgOffsetWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(offsettingEpg) {
        if (offsettingEpg != null) { epgOffsetWasOpen = true; return@LaunchedEffect }
        if (!epgOffsetWasOpen) return@LaunchedEffect
        epgOffsetWasOpen = false
        restoreToContextRow()
    }
    // Category rail focus restoration.
    var contextCategoryWasOpen by remember { mutableStateOf(false) }
    var categoryMoveWasOpen by remember { mutableStateOf(false) }
    // Land on the row the menu was opened from; fall back to the column if that row is gone (Hide).
    fun restoreToContextCategory() {
        val row = contextCategoryKey?.let { k -> railItems.indexOfFirst { it.key == k } }?.takeIf { it >= 0 }
        contextCategoryKey = null
        if (row != null) railFocusRow = row else runCatching { railFocus.requestFocus() }
    }
    LaunchedEffect(contextCategory, categoryMoveState) {
        if (contextCategory != null) contextCategoryWasOpen = true
        if (categoryMoveState != null) categoryMoveWasOpen = true

        if (contextCategory == null && contextCategoryWasOpen && categoryMoveState == null) {
            contextCategoryWasOpen = false
            if (!categoryMoveWasOpen) {
                kotlinx.coroutines.delay(60)
                restoreToContextCategory()
            }
        }
        if (categoryMoveState == null && categoryMoveWasOpen) {
            categoryMoveWasOpen = false
            kotlinx.coroutines.delay(60)
            restoreToContextCategory()
        }
    }
    // Returning from fullscreen: scroll to and focus the channel you were watching (waits for the list to load).
    // Also used by "Startup → Live · Favorites": there's no remembered channel yet, so land on the first row
    // (not the nav panel).
    LaunchedEffect(restoreFocus, channels.itemCount, inFolderGrid) {
        if (!restoreFocus || inFolderGrid || channels.itemCount == 0) return@LaunchedEffect
        val ch = previewChannel
        var focused = false
        for (attempt in 0 until 16) {
            val snap = channels.itemSnapshotList.items
            val idx = if (ch != null) snap.indexOfFirst { it.id == ch.id } else -1
            if (idx >= 0) {
                val lazyIdx = idx + headerOffset
                val vis = effectiveListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == lazyIdx }
                if (vis == null) {
                    // Only scroll if user zapped inside fullscreen to a channel outside the current viewport
                    runCatching { effectiveListState.scrollToItem(lazyIdx) }
                    withFrameNanos { }
                }
                focused = runCatching { rowFocus(idx).requestFocus() }.getOrDefault(false) ||
                    runCatching { selFocus.requestFocus() }.getOrDefault(false)
                if (focused) break
            } else if (attempt >= 4) {
                focused = runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)
                if (focused) break
            }
            withFrameNanos { }
        }
        if (!focused) runCatching { firstItemFocus.requestFocus() }
        onRestored()
    }
    // Search's "Go to channel": scroll to where the channel sits so that part of the list loads, find
    // its row by id and focus it. The list can still be the old category's for a moment, so focus is
    // re-asserted for a short while; nothing found after ~5 s lands on the first row.
    val reveal by vm.reveal.collectAsStateWithLifecycle()
    LaunchedEffect(reveal, selectedKey) {
        val r = reveal ?: return@LaunchedEffect
        if (selectedKey != r.key) return@LaunchedEffect
        if (rememberLive) perCategoryChannelIds[selectedKey] = r.id
        var found = false
        for (attempt in 0 until 50) {
            if (channels.itemCount > 0) {
                val idx = channels.itemSnapshotList.indexOfFirst { it?.id == r.id }
                if (idx >= 0) {
                    revealRow(idx)
                    withFrameNanos { }
                    if (runCatching { selFocus.requestFocus() }.getOrDefault(false)) found = true
                    if (found && attempt >= 8) break
                } else {
                    runCatching { effectiveListState.scrollToItem(r.position.coerceAtMost(channels.itemCount - 1)) }
                }
            }
            delay(100)
        }
        if (!found) runCatching { firstItemFocus.requestFocus() }
        vm.revealDone()
    }

    val selectedIndex = railItems.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val selectedItem = railItems.getOrNull(selectedIndex)
    val selectedLabel = selectedItem?.displayLabel() ?: stringResource(R.string.content_category_all_channels)

    val liveLayout by vm.liveLayout.collectAsStateWithLifecycle()
    val nowProgrammes by vm.nowProgrammes.collectAsStateWithLifecycle()
    val playlistMarks by vm.playlistMarks.collectAsStateWithLifecycle()
    // Floating categories drawer removed: categories render as a full-width 3-column transparent folder grid.
    val separate = false
    var categoriesOpen by remember { mutableStateOf(false) }
    var sheetHadFocus by remember { mutableStateOf(false) }
    val folderGridState = rememberLazyGridState()
    val folderFocusers = remember { HashMap<LiveKey, FocusRequester>() }
    fun folderFocusFor(key: LiveKey): FocusRequester = folderFocusers.getOrPut(key) { FocusRequester() }
    val backToFoldersFocus = remember { FocusRequester() }

    fun focusFolderGrid(): Boolean {
        val targetKey = railItems.firstOrNull { it.key == selectedKey }?.key ?: railItems.firstOrNull()?.key
        return (targetKey != null && runCatching { folderFocusFor(targetKey).requestFocus() }.getOrDefault(false)) ||
            (railItems.firstOrNull()?.key?.let { runCatching { folderFocusFor(it).requestFocus() }.getOrDefault(false) } ?: false)
    }

    // The current channel's row (or folder grid when browsing folders).
    fun focusCurrentRow(): Boolean =
        if (inFolderGrid) focusFolderGrid()
        else runCatching { selFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { contextFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { firstItemFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { backToFoldersFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { listSearchFocus.requestFocus() }.getOrDefault(false)
    DisposableEffect(onEntryHook, inFolderGrid, selectedKey) {
        onEntryHook?.invoke { focusCurrentRow() }
        onDispose { onEntryHook?.invoke(null) }
    }
    val railCounts by vm.railCounts.collectAsStateWithLifecycle()
    // The channel whose Program details page is open; focus returns to its row when it closes.
    var programmeDetails by remember { mutableStateOf<ChannelEntity?>(null) }
    // The day the page opens on: today for Program details, yesterday for the channel's archive.
    var programmeDay by remember { mutableIntStateOf(0) }
    LaunchedEffect(categoriesOpen) {
        if (categoriesOpen) {
            if (vm.categoryQuery.value.isNotEmpty()) vm.setCategoryQuery("")
            withFrameNanos { }
            runCatching { railFocus.requestFocus() }
        }
        // However the sheet closed (Back, a pick, ◀ to the rail), the next one starts fresh.
        else sheetHadFocus = false
    }

    // Focus from the categories to the channel list: the remembered channel, else the first row (a
    // locked category's Enter PIN button holds its requester), else the search field.
    fun focusChannelList() {
        val targetId = if (rememberLive) perCategoryChannelIds[selectedKey] ?: previewChannel?.id else previewChannel?.id
        scope.launch {
            if (channels.itemCount > 0) {
                val targetIdx = if (targetId != null) {
                    channels.itemSnapshotList.items.indexOfFirst { it.id == targetId }.takeIf { it >= 0 } ?: 0
                } else 0
                revealRow(targetIdx)
                withFrameNanos { }
                repeat(3) {
                    if (targetId != null && focusCurrentRow()) return@launch
                    if (runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) return@launch
                    withFrameNanos { }
                }
            } else if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                runCatching { listSearchFocus.requestFocus() }
            }
        }
    }
    val listPin = rememberListPinFocus(channels.itemCount, firstItemFocus, { revealRow(0) }) { focusChannelList() }
    // Back inside a folder's channel list returns straight to the folder grid (remembering the opened folder).
    BackHandler(
        enabled = hasCategories && !inFolderGrid &&
            programmeDetails == null && catchupChannel == null && contextChannel == null &&
            contextCategory == null && renaming == null && matchingEpg == null &&
            offsettingEpg == null && moveState == null && categoryMoveState == null &&
            !lockVm.prompting,
    ) {
        vm.showCategoryFolders()
    }
    LaunchedEffect(inFolderGrid, railItems.size) {
        if (inFolderGrid && railItems.isNotEmpty()) {
            val idx = railItems.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
            val alreadyVisible = folderGridState.layoutInfo.visibleItemsInfo.any { it.index == idx }
            if (!alreadyVisible) runCatching { folderGridState.scrollToItem(idx) }
            withFrameNanos { }
            if (!focusFolderGrid()) {
                withFrameNanos { }
                focusFolderGrid()
            }
        }
    }
    fun openCategories() { if (hasCategories) vm.showCategoryFolders() }

    val (categoryEntries, groupsHeading) = liveCategoryEntries(railItems, railCounts)
    val headerLabel = if (selectedItem?.key is LiveKey.Folder || selectedItem?.key is LiveKey.Custom) ProviderTags.parse(selectedLabel).name else selectedLabel

    // CH± in the categories moves the highlight only; OK picks.
    var catFocusIndex by remember { mutableStateOf<Int?>(null) }
    // Browsing the categories (or the search field) keeps the preview playing, like a TV: only picking
    // another channel or leaving Live TV changes it.
    val categoriesModifier = Modifier
        .onFocusChanged {
            railPaneFocused = it.hasFocus
            // The sheet closes when focus leaves it (◀ to the rail) — not while its own menus are open,
            // and not on the "unfocused" report every node gets when it first attaches.
            if (it.hasFocus) sheetHadFocus = true
            else if (sheetHadFocus && categoriesOpen && contextCategory == null && categoryMoveState == null && !lockVm.prompting) {
                sheetHadFocus = false
                categoriesOpen = false
            }
        }
        .chNavPaging(
            enabled = chNavEnabled,
            upSkip = chNavUpSkip,
            downSkip = chNavDownSkip,
            isFocused = { railPaneFocused },
            lastIndex = { railItems.size - 1 },
            currentTargetIndex = { catFocusIndex ?: selectedIndex },
            onJumpToIndex = { idx -> catFocusIndex = idx; railFocusRow = idx },
        )
    val onCategorySelect: (Int) -> Unit = { idx ->
        val item = railItems.getOrNull(idx)
        if (item != null) {
            if (item.sealed) {
                vm.select(item.key)
                lockVm.open(tv.own.owntv.core.model.MediaType.LIVE, item.key)
            } else {
                vm.openCategoryFolder(item.key)
                focusChannelList()
            }
        }
    }
    val onCategoryLongSelect: (Int) -> Unit = { idx ->
        railItems.getOrNull(idx)?.let { item ->
            if (item.key is LiveKey.Folder || item.key is LiveKey.Custom) {
                contextCategory = item
                contextCategoryKey = item.key
            }
        }
    }

    // Manual panel widths (Settings → Layout → Panel widths), mapped onto Stage: Category = the sheet
    // (Stage) or the column (Separate), List and Preview split the rest; Preview 0% = full-width list.
    val panelShares = rememberPanelShares(PanelSection.LIVE, settingsVm)
    // The Stage layout has its own set: the sheet on its own scale, list + preview = 100.
    val panelOn by settingsVm.panelWidthEnabled.getValue(PanelSection.LIVE).collectAsStateWithLifecycle()
    val stageSaved by settingsVm.liveStageWidths.collectAsStateWithLifecycle()
    val stageWidths = stageSaved.takeIf { panelOn && !separate }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { if (it.hasFocus) onChildFocused() },
    ) {
        // Horizontal geometry is a fraction of the 1920 design width, so every zoom reflows.
        val screenW = maxWidth
        fun fx(px: Int) = screenW * (px / 1920f)
        val margin = fx(44)
        val row = screenW - margin * 2
        val previewShown = if (separate) panelShares?.preview != 0 else stageWidths?.preview != 0
        val liveHints = listOf(
            stringResource(R.string.common_ok) to stringResource(R.string.content_key_watch),
            "◀" to stringResource(R.string.content_category_browser_title),
            "▶" to "Detalles",
            stringResource(R.string.content_key_hold_ok) to stringResource(R.string.content_key_options),
        )
        val gapCat = fx(22)
        val gapStage = fx(24)
        val colW: Dp
        val listW: Dp
        val stageW: Dp
        val sheetW: Dp
        if (separate && panelShares != null) {
            val p = computePanelWidths(panelShares, row, gapCat + if (previewShown) gapStage else 0.dp)
            colW = p.category; listW = p.list; stageW = p.preview; sheetW = 0.dp
        } else if (!separate && stageWidths != null) {
            // The sheet is a share of the screen; the row between the margins is list + preview.
            val rest = (row - if (previewShown) gapStage else 0.dp).coerceAtLeast(1.dp)
            colW = 0.dp
            sheetW = screenW * (stageWidths.sheet / 100f)
            listW = rest * (stageWidths.list / 100f)
            stageW = rest - listW
        } else {
            // Wider, roomier channel list (~58% of viewport) paired with a crisp 16:9 preview pane.
            colW = 0.dp; sheetW = fx(460)
            listW = fx(1060)
            stageW = fx(748)
        }
        val listX = if (separate) margin + colW + gapCat else margin
        val listWidth = if (previewShown) listW else row - (listX - margin)

        if (separate) {
            LiveCategories(
                entries = categoryEntries,
                selectedIndex = selectedIndex,
                groupsHeading = groupsHeading,
                sheet = false,
                listState = catListState,
                onSelect = onCategorySelect,
                onLongSelect = onCategoryLongSelect,
                onNavigateRight = { focusChannelList() },
                focusRequester = railFocus,
                focusRowIndex = railFocusRow,
                onRowFocused = { railFocusRow = null },
                onRowFocus = { catFocusIndex = it },
                searchQuery = categoryQuery,
                onSearchQueryChange = vm::setCategoryQuery,
                onContentSearchChange = { q ->
                    if (q.isNotBlank() && selectedKey != LiveKey.All) vm.select(LiveKey.All)
                    vm.setSearchQuery(q)
                },
                contentSearchHint = "Buscar categoría o canal",
                modifier = categoriesModifier
                    .padding(start = margin, top = 84.mpx, bottom = 20.mpx)
                    .width(colW)
                    .fillMaxHeight(),
            )
        }

        val targetChannelIdState = remember {
            androidx.compose.runtime.derivedStateOf {
                if (rememberLive) perCategoryChannelIds[selectedKey] ?: previewChannel?.id else previewChannel?.id
            }
        }
        val targetChannelId by targetChannelIdState

        val mainTopOffset = 12.mpx

        if (inFolderGrid) {
            // Full-width 3-column transparent folder grid (zero vector icons, zero EPG/logo overhead until opened)
            val accent = stageAccent.accent
            val cardShape = RoundedCornerShape(14.mpx)
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = folderGridState,
                horizontalArrangement = Arrangement.spacedBy(16.mpx),
                verticalArrangement = Arrangement.spacedBy(14.mpx),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = margin,
                    end = margin,
                    top = 18.mpx,
                    bottom = 28.mpx,
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .focusGroup(),
            ) {
                itemsIndexed(categoryEntries, key = { _, e -> e.item.key.toString() }) { idx, entry ->
                    val isCurrent = entry.item.key == selectedKey
                    val countText = entry.count?.takeIf { it >= 0 }?.toString()
                    tv.own.owntv.ui.stage.StageSurface(
                        onClick = { onCategorySelect(idx) },
                        onLongClick = { onCategoryLongSelect(idx) },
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
                            if (entry.item.sealed) {
                                Text(
                                    text = "PIN",
                                    style = stageText(15, 700),
                                    color = if (focused) accent else StageColors.Muted,
                                    maxLines = 1,
                                )
                            } else if (countText != null) {
                                Text(
                                    text = countText,
                                    style = stageText(17, 600),
                                    color = if (focused) accent else StageColors.Muted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        } else {
        // Channel list on the left + detailed EPG pane on the right (no floating categories sheet)
        Box(
            Modifier.fillMaxSize(),
        ) {
            // Clean Live TV list: omit redundant title/toolbar since ◀ opens categories & search and Guía is in top bar.
            Column(
                modifier = Modifier
                    .padding(start = listX, top = mainTopOffset)
                    .width(listWidth)
                    .fillMaxHeight()
                    .onFocusChanged { channelPaneFocused = it.hasFocus }
                    .chNavPaging(
                        enabled = chNavEnabled,
                        upSkip = chNavUpSkip,
                        downSkip = chNavDownSkip,
                        isFocused = { channelPaneFocused },
                        longPressEnabled = { selectedKey != LiveKey.All },
                        lastIndex = { channels.itemCount - 1 },
                        currentTargetIndex = {
                            val pc = previewChannel
                            if (pc != null) {
                                val idx = channels.itemSnapshotList.items.indexOfFirst { it.id == pc.id }
                                if (idx >= 0) idx else effectiveListState.firstVisibleItemIndex
                            } else {
                                effectiveListState.firstVisibleItemIndex
                            }
                        },
                        onJumpToIndex = { idx ->
                            val target = channels.itemSnapshotList.items.getOrNull(idx)?.id
                            scope.launch {
                                runCatching { effectiveListState.scrollToItem(idx) }
                                withFrameNanos { }
                                if (target != null) {
                                    val item = channels.itemSnapshotList.items.firstOrNull { it.id == target }
                                    if (item != null) {
                                        // The remembered channel is the focus target, so it moves with the jump;
                                        // focus by row number, which holds whatever the row's other requesters are.
                                        vm.onChannelFocused(item)
                                        if (rememberLive) perCategoryChannelIds[selectedKey] = item.id
                                        withFrameNanos { }
                                        runCatching { rowFocus(idx).requestFocus() }
                                    }
                                } else {
                                    runCatching { firstItemFocus.requestFocus() }
                                }
                            }
                        },
                    )
                    // Entering this pane lands on a channel row, never the search field.
                    .focusProperties {
                        onEnter = {
                            if (targetChannelId == null || !focusCurrentRow()) runCatching { firstItemFocus.requestFocus() }
                        }
                    }
                    // Held Up/Down never escape the list; pinned (More) keeps Up for its tabs.
                    .focusProperties {
                        onExit = {
                            when (requestedFocusDirection) {
                                // The rows handle ◀ and ▶ themselves; from the tool row neither leaves the pane.
                                FocusDirection.Left, FocusDirection.Right -> cancelFocusChange()
                                // Allow Up to return cleanly to the top header bar; block only Down out of bounds.
                                FocusDirection.Down -> if (lockedKey == null) cancelFocusChange()
                                else -> Unit
                            }
                        }
                    }
                    .focusGroup(),
            ) {
                if (lockedKey != null || searchQuery.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.mpx),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.mpx))
                            .background(Color(0xCC111520))
                            .border(1.mpx, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.mpx))
                            .padding(horizontal = 12.mpx, vertical = 7.mpx)
                            .onPreviewKeyEvent { e -> e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown && focusCurrentRow() }
                            .focusGroup(),
                    ) {
                        tv.own.owntv.ui.stage.StageSearchField(
                            query = searchQuery,
                            onQueryChange = vm::setSearchQuery,
                            onEditingChange = { searchEditing = it },
                            placeholder = stringResource(R.string.content_search_in, headerLabel),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(listSearchFocus)
                                .onDpadLeft({ !searchEditing && lockedKey == null }) { openCategories() },
                        )
                    }
                    Spacer(Modifier.height(10.mpx))
                }
                if (channels.itemCount == 0) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        tv.own.owntv.features.categorylock.CategoryEmptyState(
                            if (selectedItem?.sealed == true) stringResource(R.string.content_category_locked_placeholder) else if (searchQuery.isNotBlank()) stringResource(R.string.content_no_channels_found, searchQuery.trim()) else stringResource(R.string.content_no_channels_here),
                            sealed = selectedItem?.sealed == true, pinFocus = firstItemFocus, horizontalAlignment = Alignment.CenterHorizontally,
                            onEnterPin = { selectedItem?.let { listPin.askedFromList(); lockVm.open(tv.own.owntv.core.model.MediaType.LIVE, it.key) } },
                            onNavigateLeft = { openCategories() }.takeIf { lockedKey == null },
                        )
                    }
                } else {
                    // The list clips whatever is drawn outside it, which cut the focused row's 44 px glow.
                    // It is laid out [glowRoom] wider at each side and padded back by the same amount,
                    // so the rows sit exactly where they did and the glow has room to show.
                    val glowRoom = 24.mpx
                    // Scroll only as far as the focused row needs to be on screen, as Home does: the TV
                    // default pins focus a third of the way down, so each ▼ moved the highlight a row
                    // and then slid the whole list back under it — a double step.
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides edgeScrollSpec) {
                    LazyColumn(
                        state = effectiveListState,
                        verticalArrangement = Arrangement.spacedBy(8.mpx),
                        modifier = Modifier.fillMaxWidth().weight(1f).layout { measurable, constraints ->
                            val extra = glowRoom.roundToPx()
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = constraints.minWidth + extra * 2, maxWidth = constraints.maxWidth + extra * 2,
                                ),
                            )
                            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = glowRoom, end = glowRoom, top = 10.mpx, bottom = 16.mpx),
                    ) {
                        if (hasCategories) {
                            item(key = "__back_to_categories__", contentType = "back_header") {
                                val backShape = RoundedCornerShape(12.mpx)
                                val accentColor = stageAccent.accent
                                tv.own.owntv.ui.stage.StageSurface(
                                    onClick = { vm.showCategoryFolders() },
                                    radius = 12.mpx,
                                    focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                                    idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.14f), backShape),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.mpx)
                                        .focusRequester(backToFoldersFocus)
                                        .onPreviewKeyEvent { e ->
                                            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
                                                e.key == androidx.compose.ui.input.key.Key.DirectionDown &&
                                                channels.itemCount > 0
                                            ) {
                                                stepTo(0)
                                                true
                                            } else false
                                        },
                                    contentAlignment = Alignment.CenterStart,
                                ) { focused ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 20.mpx),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "← Volver a categorías",
                                            style = stageText(20, 700),
                                            color = if (focused) Color.White else accentColor,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = headerLabel,
                                            style = stageText(17, 600),
                                            color = StageColors.Muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        items(
                            count = channels.itemCount,
                            key = channels.itemKey { it.id },
                            contentType = channels.itemContentType { "channel" },
                        ) { index ->
                            val channel = channels[index]
                            if (channel != null) {
                                val isPreviewed by remember(channel.id) {
                                    androidx.compose.runtime.derivedStateOf { previewChannel?.id == channel.id }
                                }
                                val isTarget by remember(channel.id) {
                                    androidx.compose.runtime.derivedStateOf { targetChannelIdState.value == channel.id }
                                }
                                val parsed = remember(channel.name) { ProviderTags.parse(channel.name) }
                                LiveStageRow(
                                    nowMs = rowClockMs,
                                    channel = channel,
                                    name = parsed,
                                    // The channel under the cursor answers from the preview itself, so the row
                                    // and the stage beside it can never disagree.
                                    now = if (isPreviewed) nowNext?.now ?: nowProgrammes[channel.id] else nowProgrammes[channel.id],
                                    nowTitle = nowPlaying[channel.id],
                                    isFavorite = favoriteIds.contains(channel.id),
                                    showNumber = showChannelNumbers,
                                    mark = playlistMarks[channel.sourceId],
                                    modifier = Modifier.gridFocusTarget(
                                        itemId = channel.id, index = index,
                                        contextId = contextChannelId, contextFocus = contextFocus,
                                        selectedId = if (isTarget) channel.id else null, selectedFocus = selFocus,
                                        firstItemFocus = firstItemFocus,
                                    ).focusRequester(rowFocus(index)).onPreviewKeyEvent { e ->
                                        if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (e.key) {
                                            // The remote's Menu key opens the same menu as holding OK.
                                            androidx.compose.ui.input.key.Key.Menu -> { contextChannel = channel; contextChannelId = channel.id; true }
                                            // Floating categories drawer removed — use Back or "← Volver a categorías" at top.
                                            androidx.compose.ui.input.key.Key.DirectionLeft -> true
                                            // ▶ or the remote's Info key: this channel's Program details page.
                                            androidx.compose.ui.input.key.Key.DirectionRight, androidx.compose.ui.input.key.Key.Info -> {
                                                contextChannelId = channel.id; programmeDay = 0; programmeDetails = channel; true
                                            }
                                            // ▲/▼ step by row number, not by focus search
                                            androidx.compose.ui.input.key.Key.DirectionDown -> (stepTarget ?: index).let { from -> from + 1 < channels.itemCount && run { stepTo(from + 1); true } }
                                            androidx.compose.ui.input.key.Key.DirectionUp -> {
                                                val from = stepTarget ?: index
                                                if (from > 0) {
                                                    stepTo(from - 1)
                                                    true
                                                } else if (hasCategories) {
                                                    scope.launch {
                                                        runCatching { effectiveListState.scrollToItem(0) }
                                                        withFrameNanos { }
                                                        runCatching { backToFoldersFocus.requestFocus() }
                                                    }
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                            else -> false
                                        }
                                    },
                                    onFocus = {
                                        vm.onChannelFocused(channel)
                                        if (rememberLive) perCategoryChannelIds[selectedKey] = channel.id
                                    },
                                    onClick = {
                                        when (okAction(previewOnOk, effectivePreview && previewShown, paneChannel?.id, channel.id)) {
                                            OkAction.PREVIEW -> vm.playPreview(channel)
                                            OkAction.WATCH -> {
                                                vm.saveListScroll(selectedKey, effectiveListState.firstVisibleItemIndex, effectiveListState.firstVisibleItemScrollOffset)
                                                vm.watchFullscreen(channel, channels.itemSnapshotList.items.filterNotNull())
                                                if (!externalPlayerOn) onFullscreen()
                                            }
                                        }
                                    },
                                    onLongClick = { contextChannel = channel; contextChannelId = channel.id },
                                )
                            }
                        }
                    }
                    }
                }
                // With the preview off the hints stay under the list, where there is nothing else to hold them.
                if (lockedKey == null && !previewShown) {
                    tv.own.owntv.ui.stage.StageKeyHints(
                        liveHints,
                        // A clear gap under the list, and 40 from the bottom rather than the design's 26:
                        // TV panels overscan the very edge away.
                        modifier = Modifier.padding(start = 16.mpx, top = 22.mpx, bottom = 40.mpx),
                    )
                }
            }

            // Control hints under the Live preview intentionally omitted so large font scales (e.g. 140%) never wrap or overlap.
        }

        // The preview sits outside the dimmed list side: a video surface under a translucent layer goes
        // black, and the show keeps playing while the categories are open.
        if (previewShown) {
            // With "OK previews first" the video and its name plate stay on the channel OK chose while
            // the programme below follows the highlight; before any OK, the highlight as before.
            val videoChannel = if (previewOnOk) paneChannel ?: previewChannel else previewChannel
            LiveStagePane(
                channel = videoChannel,
                channelName = videoChannel?.let { ProviderTags.parse(it.name).name },
                nowNext = nowNext,
                previewEngine = vm.previewEngine,
                showVideo = effectivePreview && (!previewOnOk || paneChannel != null),
                singleSessionBlocked = previewBlockedSingleSession,
                showNumber = showChannelNumbers,
                modifier = Modifier
                    .padding(start = screenW - margin - stageW, top = mainTopOffset)
                    .width(stageW),
            )
        }

        }
    }

    programmeDetails?.let { ch ->
        val epgVm: tv.own.owntv.features.epg.EpgViewModel = koinViewModel()
        tv.own.owntv.features.epg.ProgrammeDayPage(
            vm = epgVm,
            channel = ch,
            focusStartMs = null,
            startDay = programmeDay,
            onWatch = { vm.watchFullscreen(ch, emptyList()); if (!externalPlayerOn) onFullscreen() },
            onPlayFromStart = { p -> vm.playCatchupProgramme(ch, p); if (!externalPlayerOn) onFullscreen() },
            onDismiss = { programmeDetails = null; scope.launch { restoreToContextRow() } },
        )
    }
    catchupChannel?.let { ch ->
        CatchupDialog(
            channelName = ch.name,
            loadProgrammes = { vm.catchupProgrammes(ch) },
            onPick = { prog -> catchupChannel = null; catchupDetail = ch to prog },
            jumpOffsetsSec = remember(ch.id) { vm.catchupJumpOptions(ch) },
            jumpWindowSec = remember(ch.id) { vm.catchupWindowOf(ch) },
            onJump = { offset ->
                catchupChannel = null
                vm.playCatchupAt(ch, offset)
                if (!externalPlayerOn) onFullscreen()
            },
            onDismiss = { catchupChannel = null },
        )
    }

    // Same dialog the Guide shows for a programme, so both routes offer the identical choice:
    // replay from the start, tune the channel live, favourite it, or back out.
    catchupDetail?.let { (ch, prog) ->
        tv.own.owntv.features.epg.ProgrammeDetailDialog(
            channelName = ch.name,
            programme = prog,
            loadDescription = { vm.programmeDescription(it) },
            canCatchup = true, // only reachable from the catch-up picker, which already gated on this
            isFavorite = favoriteIds.contains(ch.id),
            onToggleFavorite = { vm.toggleFavorite(ch) },
            onWatch = { catchupDetail = null; vm.watchFullscreen(ch, emptyList()); if (!externalPlayerOn) onFullscreen() },
            onPlayCatchup = { catchupDetail = null; vm.playCatchupProgramme(ch, prog); onFullscreen() },
            // External: the archive went to another app, so don't mount the fullscreen player over it.
            onPlayCatchupExternal = { catchupDetail = null; vm.playCatchupExternal(ch, prog) },
            catchupPlayer = catchupPlayer,
            onDismiss = { catchupDetail = null },
            compact = true,
        )
    }

    renaming?.let { ch ->
        TextInputDialog(
            title = stringResource(R.string.content_rename_channel),
            initial = ch.name,
            hint = stringResource(R.string.content_rename_hint),
            onConfirm = { vm.renameChannel(ch, it.takeIf { t -> t.isNotBlank() }); renaming = null },
            onDismiss = { renaming = null },
        )
    }

    matchingEpg?.let { ch ->
        EpgMatchDialog(
            channelName = ch.name,
            currentMatch = vm.currentEpgMatch(ch),
            loadChannels = { q -> vm.availableEpgChannels(ch.name, q) },
            onPick = { epgId -> vm.setEpgMatch(ch, epgId); matchingEpg = null },
            onClear = { vm.setEpgMatch(ch, null); matchingEpg = null },
            onDismiss = { matchingEpg = null },
        )
    }

    offsettingEpg?.let { ch ->
        EpgOffsetDialog(
            channelName = ch.name,
            currentMinutes = vm.currentEpgShift(ch),
            globalMinutes = vm.globalEpgShift(),
            onSet = { vm.setEpgShift(ch, it) },
            onDismiss = { offsettingEpg = null },
        )
    }

    // Long-press a channel → quick actions.
    contextChannel?.let { ch ->
        // Names the entry: Archive with a guide, the upstream "Catch-up" label without one.
        val menuHasGuide by produceState(false, ch.id) { value = vm.hasGuideData(ch) }
        ChannelContextMenu(
            channel = ch,
            title = ch.name,
            subtitle = listOfNotNull(headerLabel, vm.sourceNameOf(ch.sourceId)).joinToString(" · "),
            isFavorite = favoriteIds.contains(ch.id),
            epgMatchManual = vm.currentEpgMatch(ch) != null,
            epgShiftMinutes = vm.currentEpgShift(ch),
            canMove = selectedKey is LiveKey.Folder || selectedKey is LiveKey.Custom || selectedKey == LiveKey.Favorites,
            isHistory = selectedKey == LiveKey.History,
            onToggleFavorite = { vm.toggleFavorite(ch); contextChannel = null },
            onRename = { renaming = ch; contextChannel = null },
            onHide = { vm.hideChannel(ch); contextChannel = null },
            onMatchEpg = { matchingEpg = ch; contextChannel = null },
            onEpgOffset = { offsettingEpg = ch; contextChannel = null },
            // Asked at the press, so a channel matched since the menu opened gets the Archive page.
            onCatchup = {
                contextChannel = null
                scope.launch { if (vm.hasGuideData(ch)) { programmeDay = -1; programmeDetails = ch } else catchupChannel = ch }
            },
            hasGuide = menuHasGuide,
            isRecording = ch.id in recordingChannelIds,
            onRecord = { if (ch.id in recordingChannelIds) vm.stopRecordingOn(ch) else vm.recordNow(ch); contextChannel = null },
            onScheduleRecord = { schedulingChannel = ch; contextChannel = null },
            onDetails = { programmeDay = 0; programmeDetails = ch; contextChannel = null },
            onPlayExternal = { vm.playExternal(ch); contextChannel = null },
            // Only offered once Multiview is switched on. Adding is silent apart from the toast: the
            // grid opens when the user plays a channel, which is the gesture that says "now".
            onAddToMultiview = if (multiviewEnabled) {
                {
                    vm.addToMultiview(ch, multiviewTiles)
                    multiviewToast.show(
                        multiviewRes.getString(
                            R.string.multiview_added,
                            vm.multiviewSelection.value.size,
                            multiviewTiles,
                        ),
                    )
                    contextChannel = null
                }
            } else {
                null
            },
            onMove = { contextChannel = null; enteringMoveMode = true; vm.enterMoveMode(ch, selectedKey) },
            onMoveToCategory = {
                moveOriginKey = when (val k = selectedKey) {
                    is LiveKey.Folder -> vm.folderKey(k.id)
                    is LiveKey.Custom -> k.id
                    LiveKey.Favorites -> ContentOrderEntity.FAV_CONTEXT
                    else -> null
                }
                moveOriginName = railItems.firstOrNull { it.key == selectedKey }?.title
                moveItem = ch
                contextChannel = null
            },
            onRemoveFromHistory = { vm.removeFromHistory(ch.id); contextChannel = null },
            onRemoveFromCategory = (selectedKey as? LiveKey.Custom)?.let { k -> { vm.removeFromCustomCategory(ch, k); contextChannel = null } },
            onDismiss = { contextChannel = null },
        )
    }

    val scheduledDay = tv.own.owntv.ui.format.rememberBestDateFormatter("EEEMMMd")
    val scheduledTime = tv.own.owntv.ui.format.rememberSystemTimeFormatter()
    schedulingChannel?.let { ch ->
        ScheduleRecordingDialog(
            channelName = ch.name,
            clashesFor = { start, stop -> vm.recordingClashes(ch, start, stop) },
            onSchedule = { start, stop ->
                schedulingChannel = null
                vm.scheduleRecording(ch, start, stop) { at ->
                    multiviewToast.show(multiviewRes.getString(R.string.recording_scheduled_for, scheduledDay(at) + " " + scheduledTime(at)))
                }
            },
            onDismiss = { schedulingChannel = null },
        )
    }

    tv.own.owntv.ui.components.InAppToast(multiviewToast)

    // Move to… a combined category, incl. the "＋ New category…" name prompt.
    val moveTargets by vm.moveTargets.collectAsStateWithLifecycle()
    if (creatingCategory) {
        TextInputDialog(
            title = stringResource(R.string.settings_customize_new_category_title),
            hint = stringResource(R.string.settings_customize_new_category_description),
            confirmLabel = stringResource(R.string.common_create),
            allowBlank = false,
            onConfirm = { vm.createCustomCategory(it); creatingCategory = false },
            onDismiss = { creatingCategory = false },
        )
    } else {
        moveItem?.let { ch ->
            val originKey = moveOriginKey
            if (originKey != null) {
                MoveToCategoryDialog(
                    moveTargets = moveTargets.filterNot { it.id == originKey },
                    originName = moveOriginName ?: stringResource(R.string.settings_customize_this_category),
                    onNewCategory = { creatingCategory = true },
                    onMove = { targetId, keepInOrigin ->
                        vm.moveToCategory(CustomizeKeys.channel(ch), ch.id, originKey, targetId, keepInOrigin)
                        moveItem = null
                    },
                    onDismiss = { moveItem = null },
                )
            }
        }
    }

    // Move mode overlay — intercepts D-pad Up/Down/OK/Back while reordering.
    moveState?.let { ms ->
        MoveOrderOverlay(
            title = stringResource(R.string.content_reorder_channel),
            itemNames = ms.items.map { it.name },
            activeIndex = ms.activeIndex,
            onMove = vm::move,
            onCommit = vm::commitMove,
            onCancel = vm::cancelMove,
        )
    }

    // Category Move mode overlay — intercepts D-pad Up/Down/OK/Back while reordering.
    categoryMoveState?.let { ms ->
        MoveOrderOverlay(
            title = stringResource(R.string.content_move),
            itemNames = ms.items,
            activeIndex = ms.activeIndex,
            onMove = vm::moveCategory,
            onCommit = vm::commitCategoryMove,
            onCancel = vm::cancelCategoryMove,
        )
    }

    // Gone in the same frame the move list opens, so two popups never hold focus at once.
    LaunchedEffect(categoryMoveState != null) { if (categoryMoveState != null) contextCategory = null }
    contextCategory?.takeIf { categoryMoveState == null }?.let { item ->
        RailCategoryMenu(
            item, item.displayLabel(), vm::categoryRestorePlan,
            onHide = vm::hideCategory, onMove = vm::enterCategoryMoveMode, onRestore = vm::restoreCategory,
            onToggleLock = { lockVm.toggleLock(tv.own.owntv.core.model.MediaType.LIVE, it) },
            onSealedAction = { key, action -> lockVm.open(tv.own.owntv.core.model.MediaType.LIVE, key, action) },
            onClose = { contextCategory = null },
        )
    }
    tv.own.owntv.features.categorylock.CategoryLockPrompts(
        tv.own.owntv.core.model.MediaType.LIVE,
        onAction = { key, action -> action.run(key, vm::hideCategory, vm::enterCategoryMoveMode, vm::restoreCategory) },
    ) { key, opened ->
        if (listPin.takeClose(opened)) Unit
        else if (opened && categoriesOpen) { categoriesOpen = false; focusChannelList(); listPin.openedFromCategories() }
        else railFocusRow = railItems.indexOfFirst { it.key == key }.takeIf { it >= 0 }
    }
}

/**
 * ☰ Channel options: the Stage options menu, 540 wide over the stage, above the scrim. Header
 * = the logo plate, "256 · Sky Cinema Premieren" and "category · playlist"; the actions in the groups
 * WATCH · CHANNEL · GUIDE DATA · ORGANISE with their values (Catch-up "7 days", Match EPG "Auto",
 * EPG time offset "Global"). The order and visibility are the user's (Settings › Long-press menus ›
 * Live TV); in the shipped order a group label is drawn wherever the group changes, in the user's own
 * order there are none.
 */
@Composable
private fun ChannelContextMenu(
    channel: ChannelEntity,
    title: String,
    subtitle: String?,
    isFavorite: Boolean,
    canMove: Boolean,
    isHistory: Boolean,
    epgMatchManual: Boolean,
    epgShiftMinutes: Int?,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onHide: () -> Unit,
    onMatchEpg: () -> Unit,
    onEpgOffset: () -> Unit,
    onCatchup: () -> Unit,
    // Whether the catch-up entry opens the Archive page; without a guide it opens "Go back to…".
    hasGuide: Boolean,
    // A recording of this channel is running: Record becomes Stop recording.
    isRecording: Boolean,
    onRecord: () -> Unit,
    onScheduleRecord: () -> Unit,
    onPlayExternal: () -> Unit,
    // Null unless Multiview is switched on: keep this channel for the grid.
    onAddToMultiview: (() -> Unit)?,
    onMove: () -> Unit,
    // "Move to category…": send this channel into a user's combined category.
    onMoveToCategory: () -> Unit,
    onRemoveFromHistory: () -> Unit,
    // Only inside a custom category: take the channel out of that category alone.
    onRemoveFromCategory: (() -> Unit)?,
    // This channel's Program details page (a TV-only action in core's catalogue).
    onDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    androidx.activity.compose.BackHandler { onDismiss() }
    val catchupValue = channel.catchupDays.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.settings_epg_guide_days_value, it, it) }
    val matchValue = if (epgMatchManual) stringResource(R.string.settings_manual) else stringResource(R.string.settings_auto)
    val offsetValue = epgShiftMinutes?.let { liveEpgShiftLabel(it) } ?: stringResource(R.string.content_epg_offset_global_short)
    // Group ids = the four groups, in their order.
    val watch = 0; val chan = 1; val guide = 2; val organise = 3; val details = 4
    val actions = buildList {
        add(MenuAction("programme_details", stringResource(R.string.content_programme_details), OwnTVIcon.INFO, group = details, onClick = onDetails))
        if (channel.catchup) add(MenuAction("catchup", stringResource(if (hasGuide) R.string.content_channel_archive else R.string.content_catchup), OwnTVIcon.REWIND, group = watch, onClick = onCatchup))
        // Recording & Multiview actions removed in D ONE flat mode.
        // Always offered, regardless of the Live TV external-player default — this is the per-channel
        // escape hatch for a stream neither in-app engine can open (same as Movies/Series/Downloads).
        add(MenuAction("play_external", stringResource(R.string.content_play_external_short), OwnTVIcon.EXTERNAL, group = watch, onClick = onPlayExternal))
        add(MenuAction("favourite", if (isFavorite) stringResource(R.string.content_remove_favourite) else stringResource(R.string.content_add_favourite), OwnTVIcon.FAVORITE, group = chan, onClick = onToggleFavorite))
        add(MenuAction("rename", stringResource(R.string.content_rename), OwnTVIcon.PENCIL, group = chan, onClick = onRename))
        add(MenuAction("hide", stringResource(R.string.content_hide_channel), OwnTVIcon.EYE_OFF, group = chan, onClick = onHide))
        if (isHistory) add(MenuAction("remove_history", stringResource(R.string.content_remove_history), OwnTVIcon.HISTORY, group = chan, onClick = onRemoveFromHistory))
        add(MenuAction("match_epg", stringResource(R.string.content_match_epg), OwnTVIcon.EPG, group = guide, onClick = onMatchEpg))
        add(MenuAction("epg_offset", stringResource(R.string.content_epg_time_offset), OwnTVIcon.CLOCK, group = guide, onClick = onEpgOffset))
        if (canMove) {
            add(MenuAction("move", stringResource(R.string.content_move), OwnTVIcon.MOVE, group = organise, onClick = onMove))
            add(MenuAction("move_to_category", stringResource(R.string.content_move_to_category), OwnTVIcon.FOLDER, group = organise, onClick = onMoveToCategory))
        }
        if (onRemoveFromCategory != null) {
            add(MenuAction("remove_from_category", stringResource(R.string.content_remove_from_category), OwnTVIcon.CLOSE, group = organise, onClick = onRemoveFromCategory))
        }
    }
    val values = mapOf("catchup" to catchupValue, "match_epg" to matchValue, "epg_offset" to offsetValue)
    val groupLabels = listOf(
        stringResource(R.string.content_menu_group_watch),
        stringResource(R.string.content_menu_group_channel),
        stringResource(R.string.content_menu_group_guide_data),
        stringResource(R.string.content_menu_group_organise),
        stringResource(R.string.content_menu_group_details),
    ).map { it.uppercase(androidx.compose.ui.text.intl.Locale.current.platformLocale) }
    tv.own.owntv.ui.components.OwnTVPopup(onDismissRequest = onDismiss, stageLayout = true) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(tv.own.owntv.ui.theme.StageColors.Scrim).longPressMenuGuard(),
        ) {
            val w = maxWidth
            tv.own.owntv.ui.stage.StageMenu(
                Modifier
                    .padding(start = w * (930f / 1920f), top = 118.mpx, bottom = 24.mpx)
                    .width(540.mpx)
                    .verticalScroll(rememberScrollState())
                    .trapAllFocusExit()
                    .focusGroup(),
            ) {
                tv.own.owntv.ui.stage.StageMenuHeader(
                    title = listOfNotNull(channel.number?.toString(), ProviderTags.parse(channel.name).name).joinToString(" · "),
                    subtitle = subtitle,
                    leading = {
                        val cleanLogo = tv.own.owntv.ui.components.rememberCleanLogoModel(channel.displayLogoUrl)
                        Box(Modifier.size(70.mpx, 50.mpx), contentAlignment = Alignment.Center) {
                            if (cleanLogo != null) {
                                AsyncImage(
                                    model = cleanLogo,
                                    contentDescription = channel.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                LivePlate(channel.displayLogoUrl, 70.mpx, 50.mpx)
                            }
                        }
                    },
                )
                val menu = arranged(ContentMenu.LIVE, actions)
                var previousGroup: Int? = null
                menu.actions.forEachIndexed { index, action ->
                    if (menu.headings && action.group != previousGroup) tv.own.owntv.ui.stage.StageGroupLabel(groupLabels[action.group])
                    previousGroup = action.group
                    tv.own.owntv.ui.stage.StageMenuItem(
                        text = action.label,
                        icon = action.icon,
                        iconFilled = action.icon == OwnTVIcon.REC,
                        value = values[action.key],
                        onClick = action.onClick,
                        modifier = if (index == 0) Modifier.focusRequester(focus) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun formatCatchupTime(
    startMs: Long,
    stopMs: Long,
    formatTime: (Long) -> String,
): String {
    val formatDay = rememberBestDateFormatter("EEE")
    val day = formatDay(startMs)
    return stringResource(R.string.content_live_day_time_range, day, formatTime(startMs), formatTime(stopMs))
}

/** Live TV catch-up: pick a recent (already-aired) programme on a catch-up channel to replay from start. */
@Composable
private fun CatchupDialog(
    channelName: String,
    loadProgrammes: suspend () -> List<tv.own.owntv.core.database.entity.EpgProgrammeEntity>,
    onPick: (tv.own.owntv.core.database.entity.EpgProgrammeEntity) -> Unit,
    // Fallback for a channel with an archive but no guide: there are no programmes to name, but the
    // archive is still there, so offer times instead of a dead-end "go match your EPG" message.
    jumpOffsetsSec: List<Int>,
    jumpWindowSec: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val formatTime = rememberSystemTimeFormatter()
    val settingsVm: SettingsViewModel = koinViewModel()
    val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
    val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
    val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val list by androidx.compose.runtime.produceState<List<tv.own.owntv.core.database.entity.EpgProgrammeEntity>?>(initialValue = null) {
        value = runCatching { loadProgrammes() }.getOrDefault(emptyList())
    }
    // "Choose exact time…" opens on top of this dialog, same as the player's route into it.
    var manualTime by remember { mutableStateOf(false) }
    if (manualTime) {
        CatchupManualTimeDialog(
            windowSec = jumpWindowSec,
            onPick = { manualTime = false; onJump(it) },
            onDismiss = { manualTime = false },
        )
    }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(list) {
        // Still loading, or nothing focusable at all (no programmes AND no archive to jump into).
        if (list == null || (list!!.isEmpty() && jumpOffsetsSec.isEmpty())) return@LaunchedEffect
        kotlinx.coroutines.delay(60); runCatching { firstFocus.requestFocus() }
    }
    val noGuide = list?.isEmpty() == true && jumpOffsetsSec.isNotEmpty()
    // A Stage popup: its own window, so nothing behind can take focus (as EpgMatchDialog / the menus).
    tv.own.owntv.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.content_catchup_title, channelName),
        body = stringResource(if (noGuide) R.string.content_catchup_jump_prompt else R.string.content_catchup_prompt),
        eyebrow = null,
        scroll = false,
        buttons = { tv.own.owntv.ui.stage.StageButton(stringResource(R.string.content_close), onClick = onDismiss, height = 56.mpx, textSize = 19) },
    ) {
        when (val progs = list) {
            null -> Box(Modifier.fillMaxWidth().height(100.mpx), contentAlignment = Alignment.Center) { OwnTVSpinner(sizeDp = 28) }
            else -> if (progs.isEmpty()) {
                // No guide for this channel. The archive still exists, so offer times to jump to; only
                // fall back to the "match your EPG" note when there is no archive window either.
                if (jumpOffsetsSec.isNotEmpty()) {
                    CatchupJumpRows(
                        offsetsSec = jumpOffsetsSec,
                        firstFocus = firstFocus,
                        onPick = onJump,
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        onChooseExact = { manualTime = true },
                    )
                } else {
                    Text(stringResource(R.string.content_catchup_empty), style = tv.own.owntv.ui.theme.stageText(18, 500), color = tv.own.owntv.ui.theme.StageColors.Muted)
                }
            } else {
                // CH+ / CH− page the list as they do every other list: the row jumped to takes over
                // [firstFocus], so the focus request lands on it.
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                var targetIndex by remember(progs) { androidx.compose.runtime.mutableIntStateOf(0) }
                var focusedIndex by remember(progs) { androidx.compose.runtime.mutableIntStateOf(0) }
                var listFocused by remember { mutableStateOf(false) }
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false)
                        .onFocusChanged { listFocused = it.hasFocus }
                        .chNavPaging(
                            enabled = chNavEnabled,
                            upSkip = chNavUpSkip,
                            downSkip = chNavDownSkip,
                            isFocused = { listFocused },
                            lastIndex = { progs.lastIndex },
                            currentTargetIndex = { focusedIndex },
                            onJumpToIndex = { idx ->
                                targetIndex = idx
                                scope.jumpLazyListTo(listState, idx) { firstFocus.requestFocus() }
                            },
                        ),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.mpx),
                ) {
                    itemsIndexed(progs, key = { _, p -> p.id }) { index, p ->
                        tv.own.owntv.ui.stage.StagePopupOption(
                            title = p.title, subtitle = formatCatchupTime(p.startMs, p.stopMs, formatTime), onClick = { onPick(p) },
                            modifier = Modifier
                                .onFocusChanged { if (it.isFocused) focusedIndex = index }
                                .then(if (index == targetIndex) Modifier.focusRequester(firstFocus) else Modifier),
                            leading = { tv.own.owntv.ui.stage.StagePopupIcon(tv.own.owntv.ui.components.OwnTVIcon.CATCHUP) },
                        )
                    }
                }
            }
        }
    }
}

/** Manual EPG matching: pick which guide channel this channel uses (search across all EPG feeds).
 *  Shared with the Guide screen (long-press a channel → Match EPG). */
@Composable
internal fun EpgMatchDialog(
    channelName: String,
    currentMatch: String?,
    loadChannels: suspend (String) -> List<tv.own.owntv.core.epg.GuideCandidate>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results by androidx.compose.runtime.produceState<List<tv.own.owntv.core.epg.GuideCandidate>?>(initialValue = null, query) {
        kotlinx.coroutines.delay(250)
        value = runCatching { loadChannels(query) }.getOrDefault(emptyList())
    }
    androidx.activity.compose.BackHandler { onDismiss() }

    // Pull focus into the dialog once the list first arrives (first result, else the search bar).
    // One-shot, so later search-driven reloads don't steal focus from the field while typing.
    val firstItemFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    // The buttons sit below a list of up to a few hundred guide channels, so ▶ on any row jumps to them:
    // walking the whole list down was the only other way to reach Clear match.
    val buttonsFocus = remember { FocusRequester() }
    var didInitialFocus by remember { mutableStateOf(false) }
    LaunchedEffect(results) {
        if (didInitialFocus || results == null) return@LaunchedEffect
        didInitialFocus = true
        kotlinx.coroutines.delay(60)
        if (results!!.isNotEmpty()) runCatching { firstItemFocus.requestFocus() }
        else runCatching { searchFocus.requestFocus() }
    }

    // The Stage picker: a menu panel over the scrim, focus trapped inside, the list capped so Close stays reachable.
    tv.own.owntv.ui.components.OwnTVPopup(onDismissRequest = onDismiss, stageLayout = true) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().background(tv.own.owntv.ui.theme.StageColors.Scrim),
            contentAlignment = Alignment.Center,
        ) {
            tv.own.owntv.ui.stage.StageMenu(Modifier.width(640.mpx).trapAllFocusExit().focusGroup()) {
                tv.own.owntv.ui.stage.StageMenuHeader(
                    title = stringResource(R.string.content_match_epg),
                    subtitle = if (currentMatch != null) {
                        stringResource(R.string.content_epg_match_prompt_current, channelName, currentMatch)
                    } else {
                        stringResource(R.string.content_epg_match_prompt, channelName)
                    },
                )
                tv.own.owntv.ui.stage.StageSearchField(
                    query = query, onQueryChange = { query = it },
                    placeholder = stringResource(R.string.content_search_guide_channels).trimEnd('…'),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.mpx).focusRequester(searchFocus),
                )
                Spacer(Modifier.height(12.mpx))
                val list = results
                when {
                    list == null -> androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(120.mpx), contentAlignment = Alignment.Center) { OwnTVSpinner(sizeDp = 24) }
                    list.isEmpty() -> Text(
                        if (query.isBlank()) stringResource(R.string.content_no_epg_data) else stringResource(R.string.content_no_guide_channels, query),
                        style = tv.own.owntv.ui.theme.stageText(18, 500), color = tv.own.owntv.ui.theme.StageColors.Muted,
                        modifier = Modifier.padding(horizontal = 14.mpx, vertical = 12.mpx),
                    )
                    else -> LazyColumn(
                        Modifier.fillMaxWidth().height(400.mpx).onPreviewKeyEvent { e ->
                            if (e.key == Key.DirectionRight) {
                                if (e.type == KeyEventType.KeyDown) runCatching { buttonsFocus.requestFocus() }
                                true
                            } else {
                                false
                            }
                        },
                    ) {
                        items(list, key = { it.epgChannelId }) { epg ->
                            tv.own.owntv.ui.stage.StageMenuItem(
                                text = epg.displayName ?: epg.epgChannelId,
                                value = epg.epgChannelId.takeIf { epg.displayName != null },
                                checked = epg.epgChannelId == currentMatch,
                                onClick = { onPick(epg.epgChannelId) },
                                modifier = if (epg == list.first()) Modifier.focusRequester(firstItemFocus) else Modifier,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.mpx),
                    horizontalArrangement = Arrangement.spacedBy(12.mpx, Alignment.End),
                ) {
                    if (currentMatch != null) {
                        tv.own.owntv.ui.stage.StageButton(stringResource(R.string.content_clear_match), onClick = onClear, height = 56.mpx, textSize = 19, modifier = Modifier.focusRequester(buttonsFocus))
                    }
                    tv.own.owntv.ui.stage.StageButton(
                        stringResource(R.string.content_close), onClick = onDismiss, height = 56.mpx, textSize = 19, tinted = true,
                        modifier = if (currentMatch == null) Modifier.focusRequester(buttonsFocus) else Modifier,
                    )
                }
            }
        }
    }
}

/**
 * Per-channel EPG time offset. Providers often hang both the East and the West stream of a network
 * off ONE guide, so one of them runs hours out; this moves that channel's guide only. Shared with the
 * Guide screen (long-press a channel → EPG offset). The change is written on "Done", so stepping
 * through a few hours is a single edit.
 */
@Composable
internal fun EpgOffsetDialog(
    channelName: String,
    currentMinutes: Int?,
    globalMinutes: Int,
    onSet: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableStateOf(currentMinutes ?: globalMinutes) }
    val valueFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { valueFocus.requestFocus() } }
    tv.own.owntv.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.content_epg_time_offset),
        body = stringResource(R.string.content_epg_offset_channel_description, channelName),
        eyebrow = null,
        width = 760.mpx,
        buttons = {
            if (currentMinutes != null) tv.own.owntv.ui.stage.StageButton(stringResource(R.string.content_epg_offset_use_global), onClick = { onSet(null); onDismiss() }, height = 56.mpx, textSize = 19)
            tv.own.owntv.ui.stage.StageButton(stringResource(R.string.common_cancel), onClick = onDismiss, height = 56.mpx, textSize = 19)
            tv.own.owntv.ui.stage.StageButton(stringResource(R.string.common_done), onClick = { onSet(minutes); onDismiss() }, height = 56.mpx, textSize = 19, tinted = true)
        },
    ) {
        // ◀ ▶ shift by half an hour, -12 h … +14 h; Done keeps it.
        tv.own.owntv.ui.stage.StageSurface(
            onClick = { onSet(minutes); onDismiss() },
            radius = 18.mpx,
            focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
            modifier = Modifier.fillMaxWidth().height(84.mpx).focusRequester(valueFocus).onPreviewKeyEvent { e ->
                val d = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
                if (d != 0 && e.type == KeyEventType.KeyDown) minutes = (minutes + d * 30).coerceIn(-12 * 60, 14 * 60)
                d != 0
            },
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.mpx), verticalAlignment = Alignment.CenterVertically) {
                tv.own.owntv.ui.components.OwnTVIcon(tv.own.owntv.ui.components.OwnTVIcon.CHEVRON, tv.own.owntv.ui.theme.StageColors.Muted, Modifier.size(26.mpx).graphicsLayer { rotationZ = 180f })
                Text(liveEpgShiftLabel(minutes), style = tv.own.owntv.ui.theme.stageText(36, 800), color = tv.own.owntv.ui.theme.stageAccent.accent, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
                tv.own.owntv.ui.components.OwnTVIcon(tv.own.owntv.ui.components.OwnTVIcon.CHEVRON, tv.own.owntv.ui.theme.StageColors.Muted, Modifier.size(26.mpx))
            }
        }
        Text(
            stringResource(if (currentMinutes == null) R.string.content_epg_offset_following_global else R.string.content_epg_offset_channel_only, liveEpgShiftLabel(globalMinutes)),
            style = tv.own.owntv.ui.theme.stageText(15, 500), color = tv.own.owntv.ui.theme.StageColors.Muted, modifier = Modifier.padding(top = 12.mpx),
        )
    }
}

/** Remind me's value: "5 min before", or "At the start" when the reminder comes at the start. */
@Composable
internal fun reminderLeadText(minutes: Int): String =
    if (minutes == 0) stringResource(R.string.settings_reminder_at_start)
    else stringResource(R.string.content_remind_before, stringResource(R.string.player_duration_minutes, minutes))

@Composable
internal fun liveEpgShiftLabel(minutes: Int): String {
    if (minutes == 0) return stringResource(R.string.common_off)
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: java.util.Locale.US
    val number = java.text.NumberFormat.getIntegerInstance(locale)
    val sign = if (minutes < 0) "−" else "+"
    val absolute = kotlin.math.abs(minutes)
    val hours = absolute / 60
    val remainder = absolute % 60
    return when {
        hours == 0 -> stringResource(R.string.content_epg_shift_minutes, sign, number.format(remainder))
        remainder == 0 -> stringResource(R.string.content_epg_shift_hours, sign, number.format(hours))
        else -> stringResource(
            R.string.content_epg_shift_hours_minutes,
            sign,
            number.format(hours),
            number.format(remainder),
        )
    }
}

/** Compact horizontal "Recientes" carousel shown in Live TV above the channel list and preview pane. */
@Composable
private fun LiveRecentChannelsCarousel(
    channels: List<ChannelEntity>,
    nowProgrammes: Map<Long, tv.own.owntv.core.parser.XtEpgEntry>,
    nowPlaying: Map<Long, String>,
    nowMs: Long,
    firstItemFocus: FocusRequester,
    onFocusChannel: (ChannelEntity) -> Unit,
    onWatchChannel: (ChannelEntity) -> Unit,
    onMoveDown: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = tv.own.owntv.ui.theme.stageAccent.accent
    LazyRow(
        modifier = modifier
            .onPreviewKeyEvent { e ->
                e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown && onMoveDown()
            }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.mpx),
        contentPadding = PaddingValues(horizontal = 8.mpx, vertical = 4.mpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(channels, key = { _, ch -> "recent_${ch.id}" }) { idx, ch ->
            val cleanName = remember(ch.name) { ProviderTags.parse(ch.name).name.ifBlank { ch.name } }
            val prog = nowProgrammes[ch.id]
            val progTitle = prog?.title ?: nowPlaying[ch.id]
            val progress = prog?.let { p ->
                val span = (p.stopMs - p.startMs).coerceAtLeast(1L)
                ((nowMs - p.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            }
            tv.own.owntv.ui.stage.StageSurface(
                onClick = { onWatchChannel(ch) },
                radius = 16.mpx,
                focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                idle = Modifier
                    .background(Color(0xC8111622), RoundedCornerShape(16.mpx))
                    .border(1.mpx, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.mpx)),
                modifier = Modifier
                    .width(268.mpx)
                    .height(82.mpx)
                    .then(if (idx == 0) Modifier.focusRequester(firstItemFocus) else Modifier)
                    .onFocusChanged { if (it.isFocused) onFocusChannel(ch) },
            ) { focused ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.mpx)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.mpx, vertical = 8.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.mpx),
                    ) {
                        tv.own.owntv.features.epg.GuideFramelessLogo(
                            logoUrl = ch.displayLogoUrl,
                            title = cleanName,
                            height = 42.mpx,
                            maxWidth = 68.mpx,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.mpx),
                        ) {
                            Text(
                                text = cleanName,
                                style = tv.own.owntv.ui.theme.stageText(16.5f, 800),
                                color = if (focused) tv.own.owntv.ui.theme.StageColors.FxText else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            progTitle?.takeIf { it.isNotBlank() }?.let { prog ->
                                Text(
                                    text = prog,
                                    style = tv.own.owntv.ui.theme.stageText(14.5f, 500),
                                    color = if (focused) tv.own.owntv.ui.theme.StageColors.FxText.copy(alpha = 0.92f) else tv.own.owntv.ui.theme.StageColors.Text.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (progress != null) {
                                Box(
                                    Modifier
                                        .padding(top = 3.mpx)
                                        .fillMaxWidth()
                                        .height(3.5.mpx)
                                        .clip(RoundedCornerShape(999.mpx))
                                        .background(if (focused) Color.Black.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.16f)),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(progress)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.mpx))
                                            .background(if (focused) tv.own.owntv.ui.theme.StageColors.FxText else accent),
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
