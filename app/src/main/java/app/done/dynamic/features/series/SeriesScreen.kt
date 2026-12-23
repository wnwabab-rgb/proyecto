@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.done.dynamic.features.series

import coil3.request.allowHardware
import app.done.dynamic.ui.components.onDpadLeft
import app.done.dynamic.ui.stage.backdropLeftWash
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import app.done.dynamic.features.categorylock.focusListAfterSheet
import app.done.dynamic.features.live.LiveCategories
import app.done.dynamic.core.live.ProviderTags
import app.done.dynamic.core.live.hasFixedOrder
import app.done.dynamic.features.live.edgeScrollSpec
import app.done.dynamic.features.shell.components.VodCinematicBackdrop
import app.done.dynamic.features.shell.components.VodDetailsCard
import app.done.dynamic.features.shell.components.VodHeader
import app.done.dynamic.features.shell.components.VodHero
import app.done.dynamic.features.shell.components.VodListRow
import app.done.dynamic.features.shell.components.VodPosterArt
import app.done.dynamic.features.shell.components.VodSortMenu
import app.done.dynamic.features.shell.components.VodSortTool
import app.done.dynamic.features.shell.components.VodFixedSortTool
import app.done.dynamic.features.shell.components.VodStepper
import app.done.dynamic.features.shell.components.VodTitleInfo
import app.done.dynamic.features.shell.components.cinematicQualityBadges
import app.done.dynamic.features.shell.components.vodCategoryEntries
import app.done.dynamic.features.shell.components.vodCount
import app.done.dynamic.features.shell.components.vodLine
import app.done.dynamic.features.shell.components.vodRating
import app.done.dynamic.features.shell.components.vodSortLabel
import app.done.dynamic.features.shell.components.VodMeta
import app.done.dynamic.features.shell.components.vodRuntime
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.stage.StageEpisode
import app.done.dynamic.ui.stage.StageGroupLabel
import app.done.dynamic.ui.stage.StageKeyHints
import app.done.dynamic.ui.stage.StageMenuChoice
import app.done.dynamic.ui.stage.StageMenuHeader
import app.done.dynamic.ui.stage.StageMenuItem
import app.done.dynamic.ui.stage.StagePoster
import app.done.dynamic.ui.stage.StageProgress
import app.done.dynamic.ui.stage.StageRow
import app.done.dynamic.ui.theme.dissolveEdges
import app.done.dynamic.ui.theme.gradientWash
import app.done.dynamic.ui.theme.mpxSp
import androidx.compose.foundation.layout.aspectRatio
import app.done.dynamic.ui.stage.StageSearchField
import app.done.dynamic.ui.stage.StageSegmented
import app.done.dynamic.ui.stage.StageTool
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
// Aliased: the grid and list versions share a name, and both are used in this file.
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import app.done.dynamic.features.live.LiveRailItem
import app.done.dynamic.features.live.displayLabel
import org.koin.androidx.compose.koinViewModel
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.core.customize.CustomizeKeys
import app.done.dynamic.core.database.entity.ContentOrderEntity
import app.done.dynamic.core.database.entity.EpisodeEntity
import app.done.dynamic.core.database.entity.SeriesEntity
import app.done.dynamic.core.settings.PanelSection
import app.done.dynamic.features.settings.data.computePanelWidths
import app.done.dynamic.core.settings.SettingsRepository
import app.done.dynamic.features.settings.rememberPanelShares
import app.done.dynamic.features.shell.components.RailCategoryMenu
import app.done.dynamic.ui.components.MoveOrderOverlay
import app.done.dynamic.ui.components.InAppToast
import app.done.dynamic.ui.components.rememberInAppToast
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.DOneSpinner
import app.done.dynamic.ui.components.ResumeDialog
import app.done.dynamic.ui.components.TrailerPlayerScreen
import app.done.dynamic.ui.components.chNavPaging
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import app.done.dynamic.ui.components.gridFocusTarget
import app.done.dynamic.ui.components.trapDownRightFocusExit
import app.done.dynamic.ui.format.localizedInteger
import app.done.dynamic.ui.format.rememberAirDateFormatter
import app.done.dynamic.core.live.LiveKey

@Composable
fun SeriesScreen(
    onFullscreen: () -> Unit,
    onChildFocused: () -> Unit,
    modifier: Modifier = Modifier,
    restoreFocus: Boolean = false,
    onRestored: () -> Unit = {},
    /**
     * Pins the grid to one folder and takes the category rail away — how More → Favourites and
     * More → History show shows without a second copy of this grid existing.
     */
    lockedKey: LiveKey? = null,
    /** Hands the shell this screen's way in from the rail (Separate: the open category; Cinematic: the title). */
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    onFocusHeader: (() -> Unit)? = null,
    autoFocusToken: Int = 0,
    onHeaderVisibleChange: (Boolean) -> Unit = {},
) {
    val vm: SeriesViewModel = koinViewModel()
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
    val openedSeries by vm.openedSeries.collectAsStateWithLifecycle()

    // Track leaving a show so the grid can put focus back on the poster you came from (the episode
    // view that held focus is unmounted on Back — focus would otherwise die and land on the sidebar).
    // The show itself, not "the selected one": the grid's way in can focus the first poster before
    // the opened one is laid out, and that makes the first poster the selected show.
    var returnToShowId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(openedSeries) { openedSeries?.let { returnToShowId = it.id } }
    // Where that show sat in the titles, when it was opened from them: the list reloads from its
    // first page on the way back, so a show further down is found only after scrolling there again.
    var returnToIndex by remember { mutableIntStateOf(-1) }

    // Keep SeriesGrid mounted behind EpisodeView (mirroring MoviesScreen + MovieDetailOverlay) so Back
    // hands focus straight onto the exact series poster in the SAME frame — never jumping to top "Inicio".
    var focusSeriesGridNow by remember { mutableStateOf<(() -> Boolean)?>(null) }
    val detailOpen = openedSeries != null
    if (!detailOpen && restoreFocus) onRestored()
    Box(modifier = Modifier.fillMaxSize()) {
        if (!detailOpen) {
            SeriesGrid(
                vm = vm,
                onChildFocused = onChildFocused,
                restoreShowId = returnToShowId,
                restoreShowIndex = returnToIndex,
                onOpenAt = { returnToIndex = it },
                onRestoredSelected = { returnToShowId = null; returnToIndex = -1 },
                lockedKey = lockedKey,
                detailOpen = false,
                onRegisterFocusCurrent = { focusSeriesGridNow = it },
                onEntryHook = onEntryHook,
                autoFocusToken = autoFocusToken,
                onHeaderVisibleChange = onHeaderVisibleChange,
                modifier = modifier,
            )
        } else {
            openedSeries?.let { show ->
                EpisodeView(
                    series = show,
                    vm = vm,
                    onFullscreen = onFullscreen,
                    onChildFocused = onChildFocused,
                    restoreFocus = restoreFocus,
                    onRestored = onRestored,
                    onEntryHook = onEntryHook,
                    onFocusHeader = onFocusHeader,
                    onBeforeClose = { focusSeriesGridNow?.invoke() },
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun SeriesGrid(
    vm: SeriesViewModel,
    onChildFocused: () -> Unit,
    restoreShowId: Long? = null,
    restoreShowIndex: Int = -1,
    onOpenAt: (Int) -> Unit = {},
    onRestoredSelected: () -> Unit = {},
    /** Non-null while this grid is a More screen's stage — see [SeriesScreen]. */
    lockedKey: LiveKey? = null,
    detailOpen: Boolean = false,
    onRegisterFocusCurrent: ((() -> Boolean)?) -> Unit = {},
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    autoFocusToken: Int = 0,
    onHeaderVisibleChange: (Boolean) -> Unit = {},
    modifier: Modifier,
) {
    val alreadyDownloadedMessage = stringResource(R.string.content_already_downloaded)
    val railItems by vm.railItems.collectAsStateWithLifecycle()
    val lockVm: app.done.dynamic.features.categorylock.CategoryLockViewModel = koinViewModel()
    val selectedKey by vm.selectedKey.collectAsStateWithLifecycle()
    val count by vm.count.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val seriesProgress by vm.seriesProgress.collectAsStateWithLifecycle()
    val completedSeriesIds by vm.completedSeriesIds.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val sortMode by vm.sortMode.collectAsStateWithLifecycle()
    val catalogFilter by vm.catalogFilter.collectAsStateWithLifecycle()
    var genreFilterOpen by remember { mutableStateOf(false) }
    var yearFilterOpen by remember { mutableStateOf(false) }
    val storedViewMode by vm.viewMode.collectAsStateWithLifecycle()
    val selectedSeries by vm.selectedSeries.collectAsStateWithLifecycle()
    val selectedSeriesMeta by vm.selectedSeriesMeta.collectAsStateWithLifecycle()
    val metadataMode by vm.metadataMode.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val toast = rememberInAppToast()
    val series = vm.series.collectAsLazyPagingItems()
    val moveState by vm.moveState.collectAsStateWithLifecycle()
    val categoryMoveState by vm.categoryMoveState.collectAsStateWithLifecycle()
    var contextCategory by remember { mutableStateOf<LiveRailItem?>(null) }
    // The rail row a category menu was opened from, kept after the menu closes so the cursor can go
    // back to that exact row. Held as a key, not an index: a Move changes the row's position.
    var contextCategoryKey by remember { mutableStateOf<LiveKey?>(null) }
    var railFocusRow by remember { mutableStateOf<Int?>(null) }
    val railFocus = remember { FocusRequester() }
    // In-app trailer playback; non-null = fullscreen player open with this YouTube key.
    var trailerVideoKey by remember { mutableStateOf<String?>(null) }
    var trailerTitle by remember { mutableStateOf<String?>(null) }
    val contextSeriesId: Long? = null
    val contextFocus = remember { androidx.compose.ui.focus.FocusRequester() }

    val selectedIndex = railItems.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val selectedItem = railItems.getOrNull(selectedIndex)
    val selectedLabel = selectedItem?.displayLabel(R.string.content_category_all_series) ?: stringResource(R.string.content_category_all_series)
    val gridSelFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val firstItemFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Right from the rail on an empty list: the list's search box, so a search with no results can be cleared.
    val listSearchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    // CH+- key paging (grid + category rail). gridPaneFocused/railPaneFocused gate which pane acts.
    val scope = rememberCoroutineScope()
    val settingsVm: app.done.dynamic.features.settings.SettingsViewModel = koinViewModel()
    val vodLayout by settingsVm.vodLayout.collectAsStateWithLifecycle()
    // Cinematic is the browse section's; More → Favourites / History pin the plain Separate list.
    val cinematic = vodLayout == SettingsRepository.VodLayout.CINEMATIC && lockedKey == null
    val cinematicDetailsPct by settingsVm.cinematicDetailsHeight(PanelSection.SERIES).collectAsStateWithLifecycle()
    // Cinematic is grid-only. The stored choice is deliberately not rewritten, so switching back to
    // Separate restores the user's List.
    val viewMode = if (cinematic) SettingsRepository.VodViewMode.GRID else storedViewMode
    val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
    val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
    val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
    val rememberSeries by settingsVm.rememberLastSeries.collectAsStateWithLifecycle()

    // "Remember last item per category": ON → each category keeps its own scroll position (per-category
    // grid + list states). OFF → reset the shared grid/list states to the top on category change
    // (fixes the cross-category scroll-leak bug).
    val perCategoryGrid = remember { mutableStateMapOf<LiveKey, androidx.compose.foundation.lazy.grid.LazyGridState>() }
    val perCategoryList = remember { mutableStateMapOf<LiveKey, androidx.compose.foundation.lazy.LazyListState>() }
    val perCategorySeriesIds = remember { mutableStateMapOf<LiveKey, Long>() }
    // NOTE: plain constructors, not remember*State() — these are created lazily inside getOrPut, so a
    // @Composable/rememberSaveable call here would register slots conditionally and corrupt the slot table.
    val effectiveGridState = if (rememberSeries) perCategoryGrid.getOrPut(selectedKey) { androidx.compose.foundation.lazy.grid.LazyGridState() } else gridState
    val effectiveListState = if (rememberSeries) perCategoryList.getOrPut(selectedKey) { androidx.compose.foundation.lazy.LazyListState() } else listState
    val seriesAtTop by remember(effectiveGridState, effectiveListState, viewMode, detailOpen) {
        androidx.compose.runtime.derivedStateOf {
            if (detailOpen) false
            else if (viewMode == SettingsRepository.VodViewMode.LIST) effectiveListState.firstVisibleItemIndex == 0 && effectiveListState.firstVisibleItemScrollOffset < 40
            else effectiveGridState.firstVisibleItemIndex == 0 && effectiveGridState.firstVisibleItemScrollOffset < 40
        }
    }
    LaunchedEffect(seriesAtTop) { onHeaderVisibleChange(seriesAtTop) }
    LaunchedEffect(selectedKey, rememberSeries) {
        if (!rememberSeries) {
            if (viewMode == SettingsRepository.VodViewMode.LIST) {
                runCatching { listState.scrollToItem(0) }
            } else {
                runCatching { gridState.scrollToItem(0) }
            }
        }
    }
    // The List view scrolls a LazyListState, the grids (Cinematic and Separate) a LazyGridState.
    val usesList = viewMode == SettingsRepository.VodViewMode.LIST
    fun isIndexVisible(i: Int): Boolean = if (usesList) {
        effectiveListState.layoutInfo.visibleItemsInfo.any { it.index == i }
    } else {
        effectiveGridState.layoutInfo.visibleItemsInfo.any { it.index == i }
    }
    suspend fun scrollToIndex(i: Int) {
        runCatching { if (usesList) effectiveListState.scrollToItem(i) else effectiveGridState.scrollToItem(i) }
    }
    suspend fun scrollToIndexIfOffscreen(i: Int) {
        if (!isIndexVisible(i)) scrollToIndex(i)
    }
    val stepper = remember { VodStepper(scope) { effectiveListState } }
    val playlistMarks by vm.playlistMarks.collectAsStateWithLifecycle()
    // Separate keeps the categories on screen; Cinematic opens them as a sheet (◀, or the Categories tool).
    var categoriesOpen by remember { mutableStateOf(false) }
    var sheetHadFocus by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    val sortFocus = remember { FocusRequester() }
    val categoriesVisible = lockedKey == null && (!cinematic || categoriesOpen)
    val railCounts by (if (categoriesVisible) vm.railCounts else remember { kotlinx.coroutines.flow.MutableStateFlow(emptyMap<LiveKey, Int>()) })
        .collectAsStateWithLifecycle()
    val catListState = androidx.compose.foundation.lazy.rememberLazyListState()
    var gridPaneFocused by remember { mutableStateOf(false) }
    var railPaneFocused by remember { mutableStateOf(false) }
    // Tiles the provider gave no artwork for: ask for the TMDB poster already cached from an earlier
    // focus, so the placeholder is only shown when nothing at all is known (mirrors Movies).
    val cachedPosters by vm.cachedPosters.collectAsStateWithLifecycle()
    LaunchedEffect(effectiveGridState, effectiveListState, viewMode, series) {
        val grid = !usesList
        snapshotFlow {
            val indices = if (grid) effectiveGridState.layoutInfo.visibleItemsInfo.map { it.index }
            else effectiveListState.layoutInfo.visibleItemsInfo.map { it.index }
            indices.filter { it < series.itemCount }
                .mapNotNull { series.peek(it) }
                .filter { it.posterUrl.isNullOrBlank() }
        }.distinctUntilChanged().collect { vm.onPosterlessVisible(it) }
    }
    val seriesPreloadCtx = coil3.compose.LocalPlatformContext.current
    LaunchedEffect(effectiveGridState, effectiveListState, viewMode, series.itemCount, selectedKey, cachedPosters) {
        val grid = !usesList
        snapshotFlow {
            if (grid) {
                val info = effectiveGridState.layoutInfo.visibleItemsInfo
                (info.minOfOrNull { it.index } ?: 0) to (info.maxOfOrNull { it.index } ?: 0)
            } else {
                val info = effectiveListState.layoutInfo.visibleItemsInfo
                (info.minOfOrNull { it.index } ?: 0) to (info.maxOfOrNull { it.index } ?: 0)
            }
        }.distinctUntilChanged().collectLatest { (firstIdx, lastIdx) ->
            val count = series.itemCount
            if (count <= 0) return@collectLatest
            delay(120L)
            val loader = coil3.SingletonImageLoader.get(seriesPreloadCtx)
            val end = (lastIdx + 12).coerceAtMost(count - 1)
            for (i in firstIdx.coerceAtLeast(0)..end) {
                val s = runCatching { series.peek(i) }.getOrNull() ?: continue
                val u = s.posterUrl?.takeIf { it.isNotBlank() } ?: cachedPosters[s.id] ?: continue
                loader.enqueue(
                    coil3.request.ImageRequest.Builder(seriesPreloadCtx)
                        .data(u)
                        .size(180, 270)
                        .precision(coil3.size.Precision.INEXACT)
                        .memoryCacheKey("poster_hw_180_$u")
                        .allowHardware(true)
                        .build(),
                )
            }
        }
    }

    // Back from a show's episodes: scroll the grid to the poster you opened, then focus it. It may be
    // far down and not composed, so without scrolling the focus request fails and focus falls to the
    // sidebar (the same scroll-then-focus fix Movies uses).
    LaunchedEffect(restoreShowId, series.itemCount) {
        val showId = restoreShowId ?: return@LaunchedEffect
        if (series.itemCount == 0) return@LaunchedEffect
        // By position, placeholders included: `items` drops pages not loaded yet and shifts the index.
        var idx = series.itemSnapshotList.indexOfFirst { it?.id == showId }
        if (idx < 0 && restoreShowIndex in 0 until series.itemCount) {
            // Its page is not loaded yet: scrolling to where it sat loads it; wait up to about a second.
            scrollToIndex(restoreShowIndex)
            repeat(60) {
                if (idx < 0) {
                    withFrameNanos { }
                    idx = series.itemSnapshotList.indexOfFirst { it?.id == showId }
                }
            }
        }
        val show = series.itemSnapshotList.getOrNull(idx)
        if (show != null) {
            // Keep the exact viewport scroll position when the poster is ALREADY visible on screen!
            scrollToIndexIfOffscreen(idx)
            var landed = false
            repeat(24) {
                if (!landed) {
                    if (selectedSeries?.id != show.id) vm.onSeriesFocused(show)
                    if (rememberSeries) perCategorySeriesIds[selectedKey] = show.id
                    if (it > 0) scrollToIndexIfOffscreen(idx)
                }
                withFrameNanos { }
                if (!landed || !gridPaneFocused) {
                    landed = runCatching { gridSelFocus.requestFocus() }.getOrDefault(false) && selectedSeries?.id == show.id
                    if (landed) return@repeat
                    if (it >= 10 && !gridPaneFocused) runCatching { firstItemFocus.requestFocus() }
                }
            }
        } else {
            repeat(12) {
                if (gridPaneFocused) return@repeat
                if (runCatching { gridSelFocus.requestFocus() }.getOrDefault(false)) return@repeat
                if (runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) return@repeat
                withFrameNanos { }
            }
        }
        onRestoredSelected()
    }
    // Closing the long-press context menu must return focus inside this pane, never the category rail.
    //   - Item still present (Favourite toggle / Download / Cancel): re-focus the same item by id.
    //   - Item removed (Remove from history, or un-Favourite on the Favorites category): the paged
    //     list no longer contains it, so focus the NEAREST surviving neighbour by position (the item
    //     that slid into the removed slot, else the new last item, else first item). Only if the whole
    //     category is now empty do we let focus leave (there's nothing here to land on).
    // The show the cursor was on: after a long-press it carries contextFocus instead of gridSelFocus
    // (gridFocusTarget prefers it), so both are tried before the first show (fix playbook 6).
    fun focusCurrentTitle(): Boolean =
        runCatching { gridSelFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { contextFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { firstItemFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { listSearchFocus.requestFocus() }.getOrDefault(false)
    // From the categories to the shows: the remembered one, else the first; a locked one's Enter PIN button; else the search field.
    fun focusTitles(resetToFirst: Boolean = false) {
        val targetId = if (resetToFirst) null else if (rememberSeries) perCategorySeriesIds[selectedKey] else null
        scope.launch {
            if (series.itemCount > 0) {
                val targetIdx = targetId?.let { id -> series.itemSnapshotList.items.indexOfFirst { it.id == id }.takeIf { it >= 0 } } ?: 0
                scrollToIndex(targetIdx)
                withFrameNanos { }
                // A category just picked is still loading: the first attempt can land on a title of the
                // old list, which then vanishes and drops focus to the rail. So keep watching for about
                // 0.7 s and take focus back whenever the titles lost it.
                repeat(40) {
                    if (!gridPaneFocused) {
                        if (!(targetId != null && focusCurrentTitle())) runCatching { firstItemFocus.requestFocus() }
                    }
                    withFrameNanos { }
                }
            } else if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                runCatching { listSearchFocus.requestFocus() }
            }
        }
    }

    // The way in from the rail: Separate lands on the open category in the column (as Live TV's
    // Separate panels), Cinematic on the title the hero shows. The shell's focus restorer would
    // otherwise return to whatever had focus last, such as the search field.
    DisposableEffect(onRegisterFocusCurrent) {
        onRegisterFocusCurrent(::focusCurrentTitle)
        onDispose { onRegisterFocusCurrent(null) }
    }
    DisposableEffect(onEntryHook, cinematic, detailOpen) {
        if (!detailOpen) {
            onEntryHook?.invoke {
                // The column's own row path (scrolls to it if needed), not the list's first child: the search field.
                if (!cinematic && lockedKey == null) { railFocusRow = selectedIndex; true } else focusCurrentTitle() || run { focusTitles(); true }
            }
        }
        onDispose { if (!detailOpen) onEntryHook?.invoke(null) }
    }

    // Manual panel widths (Settings → Layout → Panel widths), mapped onto Stage: Separate = the column,
    // the posters and the details card (Poster panel 0% = no card); Cinematic = the sheet and the hero height.
    val panelShares = rememberPanelShares(PanelSection.SERIES, settingsVm)
    val cinematicSheetPct by settingsVm.cinematicSheetWidth(PanelSection.SERIES).collectAsStateWithLifecycle()
    LaunchedEffect(series.itemCount, selectedSeries?.id) {
        if (selectedSeries == null && series.itemCount > 0) {
            runCatching { series.peek(0) }.getOrNull()?.let { vm.onSeriesFocused(it) }
        }
    }
    // v157: foco quieto en la barra superior al cambiar a Series (baja al primer poster al pulsar Abajo).
    val selectedMeta = selectedSeriesMeta?.takeIf { it.seriesId == selectedSeries?.id }?.cache
    val titleInfo = selectedSeries?.takeUnless { selectedItem?.sealed == true || series.itemCount == 0 }?.let { seriesTitleInfo(it, selectedMeta, metadataMode.tmdbWins) }
    val (categoryEntries, groupsHeading) = vodCategoryEntries(railItems, railCounts, playlistMarks, series = true)
    val headerLabel = if (selectedItem?.key is LiveKey.Folder || selectedItem?.key is LiveKey.Custom) ProviderTags.parse(selectedLabel).name else selectedLabel

    // Back closes the sheet: one level out, to the current show (or the list's way in when a lock emptied it).
    BackHandler(enabled = !detailOpen && categoriesOpen) {
        if (series.itemCount > 0 || selectedItem?.sealed == true) {
            categoriesOpen = false
            focusListAfterSheet(scope, ::focusCurrentTitle, { gridPaneFocused }, ::focusTitles)
        } else {
            categoriesOpen = false
        }
    }
    LaunchedEffect(categoriesOpen) {
        if (categoriesOpen) {
            if (vm.categoryQuery.value.isNotEmpty()) vm.setCategoryQuery("")
            withFrameNanos { }
            runCatching { railFocus.requestFocus() }
        }
        // However the sheet closed (Back, a pick, ◀ to the rail), the next one starts fresh.
        else sheetHadFocus = false
    }
    // CH± in the categories moves the highlight only; OK picks.
    var catFocusIndex by remember { mutableStateOf<Int?>(null) }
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
    var pendingFirstForKey by remember { mutableStateOf<LiveKey?>(null) }
    var pendingPrevFirstId by remember { mutableStateOf<Long?>(null) }
    val firstSnapshotSeriesId = series.itemSnapshotList.items.firstOrNull()?.id
    val seriesRefreshState = series.loadState.refresh
    LaunchedEffect(selectedKey, pendingFirstForKey, categoriesOpen, series.itemCount, firstSnapshotSeriesId, seriesRefreshState) {
        val targetKey = pendingFirstForKey ?: return@LaunchedEffect
        if (selectedKey != targetKey || series.itemCount == 0) return@LaunchedEffect
        val firstItem = (if (series.itemCount > 0) runCatching { series.peek(0) }.getOrNull() else null) ?: series.itemSnapshotList.items.firstOrNull() ?: return@LaunchedEffect
        val isRefreshDone = seriesRefreshState is androidx.paging.LoadState.NotLoading
        if (pendingPrevFirstId != null && firstItem.id == pendingPrevFirstId && !isRefreshDone) return@LaunchedEffect
        if (pendingPrevFirstId != null && firstItem.id == pendingPrevFirstId) {
            delay(60)
        }
        val settledFirst = (if (series.itemCount > 0) runCatching { series.peek(0) }.getOrNull() else null) ?: series.itemSnapshotList.items.firstOrNull() ?: firstItem
        val savedId = if (rememberSeries) perCategorySeriesIds[targetKey] else null
        val heroShow = savedId?.let { id -> series.itemSnapshotList.items.firstOrNull { it.id == id } } ?: settledFirst
        if (savedId == null) scrollToIndex(0)
        vm.onSeriesFocused(heroShow)
        if (!categoriesOpen) {
            withFrameNanos { }
            if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { firstItemFocus.requestFocus() }
            }
        }
        pendingFirstForKey = null
        pendingPrevFirstId = null
    }
    // Keep hero plot synchronized whenever a new category's first item finishes loading while GÉNEROS is open.
    LaunchedEffect(categoriesOpen, selectedKey, firstSnapshotSeriesId, seriesRefreshState) {
        if (!categoriesOpen || seriesRefreshState !is androidx.paging.LoadState.NotLoading) return@LaunchedEffect
        val items = series.itemSnapshotList.items
        if (items.isEmpty()) return@LaunchedEffect
        val curId = selectedSeries?.id
        if (curId == null || items.none { it.id == curId }) {
            val savedId = if (rememberSeries) perCategorySeriesIds[selectedKey] else null
            val chosen = savedId?.let { id -> items.firstOrNull { it.id == id } } ?: items.first()
            vm.onSeriesFocused(chosen)
        }
    }
    val onCategorySelect: (Int) -> Unit = { idx ->
        val item = railItems.getOrNull(idx)
        val hasSavedInCat = item != null && rememberSeries && perCategorySeriesIds.containsKey(item.key)
        if (item != null) {
            if (!hasSavedInCat) perCategorySeriesIds.remove(item.key)
            pendingPrevFirstId = (if (series.itemCount > 0) runCatching { series.peek(0) }.getOrNull() else null)?.id ?: series.itemSnapshotList.items.firstOrNull()?.id
            pendingFirstForKey = item.key
            vm.select(item.key)
        }
        if (item?.sealed == true) {
            lockVm.open(app.done.dynamic.core.model.MediaType.SERIES, item.key)
        } else if (categoriesOpen) {
            // Keep Categories open and focus pinned on the selected category while showing the grid behind it!
            railFocusRow = idx
        }
    }
    val onCategoryLongSelect: (Int) -> Unit = { idx ->
        railItems.getOrNull(idx)?.let { item ->
            if (item.key is LiveKey.Folder || (item.key is LiveKey.Custom && item.key != SeriesViewModel.RECENT_14_DAYS_LIVE_KEY)) {
                contextCategory = item
                contextCategoryKey = item.key
            }
        }
    }
    val targetSeriesId = (if (rememberSeries) perCategorySeriesIds[selectedKey] else null) ?: selectedSeries?.id
    val openMenu: (app.done.dynamic.core.database.entity.SeriesEntity, Int) -> Unit = { show, _ ->
        val wasFav = favoriteIds.contains(show.id)
        vm.toggleFavorite(show)
        toast.show(if (wasFav) "Quitado de Mi lista · ${show.name}" else "Agregado a Mi lista · ${show.name}")
    }
    var focusDebounceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val onShowFocus: (app.done.dynamic.core.database.entity.SeriesEntity) -> Unit = { show ->
        if (rememberSeries) perCategorySeriesIds[selectedKey] = show.id
        focusDebounceJob?.cancel()
        if (selectedSeries == null) {
            vm.onSeriesFocused(show)
        } else {
            focusDebounceJob = scope.launch {
                kotlinx.coroutines.delay(260L)
                vm.onSeriesFocused(show)
            }
        }
    }
    val posterOf: (app.done.dynamic.core.database.entity.SeriesEntity) -> String? = { it.posterUrl?.takeIf { u -> u.isNotBlank() } ?: cachedPosters[it.id] }
    val playHint = stringResource(R.string.common_ok) to stringResource(R.string.content_episodes)
    val optionsHint = stringResource(R.string.content_key_hold_ok) to stringResource(R.string.content_category_favorites)

    // The toolbar and the titles: one focus group, entered on a title, never the search field.
    val paneModifier = Modifier
        .onFocusChanged { gridPaneFocused = it.hasFocus }
        .chNavPaging(
            enabled = chNavEnabled,
            upSkip = chNavUpSkip,
            downSkip = chNavDownSkip,
            isFocused = { gridPaneFocused },
            // On the "All" list (every series) a long-press jump to the very last item is
            // pointless and janks, so disable long-press there — short-press skipping stays.
            longPressEnabled = { selectedKey != LiveKey.All },
            lastIndex = { series.itemCount - 1 },
            currentTargetIndex = {
                val sel = selectedSeries
                val idx = if (sel != null) series.itemSnapshotList.items.indexOfFirst { it.id == sel.id } else -1
                if (idx >= 0) idx
                else if (usesList) effectiveListState.firstVisibleItemIndex
                else effectiveGridState.firstVisibleItemIndex
            },
            onJumpToIndex = { idx ->
                // Scroll the target into view, then set it as the selected show so selFocus binds to it
                // (gridFocusTarget keys on selectedSeries.id), and request focus after one frame.
                scope.launch {
                    val item = series.itemSnapshotList.items.getOrNull(idx)
                    scrollToIndex(idx)
                    withFrameNanos { }
                    if (item != null) {
                        // The remembered show is the focus target, so it must move with the jump.
                        onShowFocus(item)
                        withFrameNanos { }
                        runCatching { gridSelFocus.requestFocus() }
                    } else {
                        runCatching { firstItemFocus.requestFocus() }
                    }
                }
            },
        )
        .focusProperties {
            onEnter = {
                // Only redirect to posters when entering from the side categories sheet — never hijack
                // Down navigation from the top nav bar or plot, so every toolbar button stays easily selectable!
                if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Right) {
                    val landed = (targetSeriesId != null && focusCurrentTitle()) || runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)
                    if (landed) cancelFocusChange()
                }
            }
        }
        .focusProperties {
            onExit = {
                when (requestedFocusDirection) {
                    // Cinematic's first column opens the sheet itself; in Separate, ◀ out of the first
                    // column reaches the category column. Nothing lies to the right.
                    androidx.compose.ui.focus.FocusDirection.Left -> if (cinematic) cancelFocusChange()
                    androidx.compose.ui.focus.FocusDirection.Right -> cancelFocusChange()
                    // Allow Up to return cleanly to the top header bar; block only Down out of bounds.
                    androidx.compose.ui.focus.FocusDirection.Down ->
                        if (lockedKey == null) cancelFocusChange()
                    else -> Unit
                }
            }
        }
        .focusGroup()
    // ◀ from the search field opens the categories, as from the titles — with a query too (a search that
    // found nothing here may be in another category), but not while typing, where ◀ moves the cursor.
    // A locked category's Enter PIN opens them the same way.
    var searchEditing by remember { mutableStateOf(false) }
    fun openCategories() { if (cinematic) categoriesOpen = true else runCatching { railFocus.requestFocus() } }
    val searchLeft = Modifier.onDpadLeft({ !searchEditing && lockedKey == null }) { openCategories() }
    val listPin = app.done.dynamic.features.categorylock.rememberListPinFocus(series.itemCount, firstItemFocus, { scrollToIndex(0) }) { focusTitles() }
    val sealed = selectedItem?.sealed == true
    val onEnterPin: () -> Unit = { selectedItem?.let { listPin.askedFromList(); lockVm.open(app.done.dynamic.core.model.MediaType.SERIES, it.key) } }
    val emptyText = if (sealed) stringResource(R.string.content_category_locked_placeholder) else if (searchQuery.isNotBlank()) stringResource(R.string.content_no_series_found, searchQuery.trim()) else stringResource(R.string.content_no_series_here)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { if (it.hasFocus) onChildFocused() },
    ) {
        // Horizontal geometry is a fraction of the 1920 design width, so every zoom reflows.
        val screenW = maxWidth
        fun fx(px: Int) = screenW * (px / 1920f)
        if (cinematic) {
            val heroTop = 76.mpx
            val heroH = if (panelShares != null) maxHeight * (cinematicDetailsPct / 100f) else 304.mpx
            val toolTop = heroTop + heroH
            val dockedGenresOpen = categoriesOpen && lockedKey == null
            Row(Modifier.fillMaxSize()) {
                if (dockedGenresOpen) {
                    app.done.dynamic.features.shell.components.VodGenresSidebar(
                        entries = categoryEntries,
                        selectedIndex = selectedIndex,
                        listState = catListState,
                        focusRequester = railFocus,
                        focusRowIndex = railFocusRow,
                        onRowFocused = { railFocusRow = null },
                        onRowFocus = { catFocusIndex = it },
                        onSelect = { idx ->
                            val item = railItems.getOrNull(idx)
                            if (item != null && !item.sealed && item.key == selectedKey && series.itemCount > 0) {
                                scope.launch {
                                    scrollToIndex(0)
                                    val first = if (series.itemCount > 0) runCatching { series.peek(0) }.getOrNull() else null
                                    (first ?: series.itemSnapshotList.items.firstOrNull())?.let { vm.onSeriesFocused(it) }
                                    withFrameNanos { }
                                    runCatching { firstItemFocus.requestFocus() }
                                    categoriesOpen = false
                                    repeat(14) { frame ->
                                        withFrameNanos { }
                                        if (!gridPaneFocused) {
                                            if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                                                runCatching { gridSelFocus.requestFocus() }
                                            }
                                        } else if (frame >= 3) {
                                            return@launch
                                        }
                                    }
                                }
                            } else {
                                onCategorySelect(idx)
                            }
                        },
                        onLongSelect = onCategoryLongSelect,
                        onNavigateRight = {
                            if (series.itemCount > 0 || selectedItem?.sealed == true || searchQuery.isNotBlank()) {
                                scope.launch {
                                    if (series.itemCount > 0) {
                                        scrollToIndex(0)
                                        val first = runCatching { series.peek(0) }.getOrNull() ?: series.itemSnapshotList.items.firstOrNull()
                                        first?.let { vm.onSeriesFocused(it) }
                                    }
                                    withFrameNanos { }
                                    runCatching { firstItemFocus.requestFocus() }
                                    categoriesOpen = false
                                    repeat(14) { frame ->
                                        withFrameNanos { }
                                        if (!gridPaneFocused) {
                                            if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                                                runCatching { gridSelFocus.requestFocus() }
                                            }
                                        } else if (frame >= 3) {
                                            return@launch
                                        }
                                    }
                                }
                            }
                        },
                        searchQuery = searchQuery,
                        onSearchQueryChange = vm::setSearchQuery,
                        searchPlaceholder = "Buscar series",
                        onNavigateLeft = {
                            if (series.itemCount > 0 || selectedItem?.sealed == true || searchQuery.isNotBlank()) {
                                scope.launch {
                                    if (series.itemCount > 0) {
                                        scrollToIndex(0)
                                        val first = runCatching { series.peek(0) }.getOrNull() ?: series.itemSnapshotList.items.firstOrNull()
                                        first?.let { vm.onSeriesFocused(it) }
                                    }
                                    withFrameNanos { }
                                    runCatching { firstItemFocus.requestFocus() }
                                    categoriesOpen = false
                                    repeat(14) { frame ->
                                        withFrameNanos { }
                                        if (!gridPaneFocused) {
                                            if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                                                runCatching { gridSelFocus.requestFocus() }
                                            }
                                        } else if (frame >= 3) {
                                            return@launch
                                        }
                                    }
                                }
                            }
                        },
                        modifier = categoriesModifier
                            .width(400.mpx)
                            .fillMaxHeight(),
                    )
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                    val contentW = maxWidth
                    val sidePad = if (dockedGenresOpen) 32.mpx else fx(64)
                var showSeriesBrowsePlot by remember(titleInfo?.title) { mutableStateOf(false) }
                VodCinematicBackdrop(
                    url = titleInfo?.backdropUrl,
                    series = true,
                    modifier = Modifier.align(Alignment.TopEnd),
                    height = toolTop,
                )
                titleInfo?.let { info ->
                    VodHero(
                        info = info,
                        modifier = Modifier
                            .padding(start = sidePad, top = heroTop)
                            .width((contentW * 0.56f).coerceAtMost(980.mpx))
                            .height(heroH),
                        onClickPlot = null,
                        sectionLabel = null,
                        categoryLabel = null,
                        itemCount = null,
                    )
                }
                if (showSeriesBrowsePlot && !titleInfo?.plot.isNullOrBlank()) {
                    app.done.dynamic.ui.stage.StagePopup(
                        onDismiss = { showSeriesBrowsePlot = false },
                        title = titleInfo?.title.orEmpty(),
                        width = 860.mpx,
                    ) {
                        Text(
                            text = titleInfo?.plot.orEmpty().replace(Regex("""\s+"""), " ").trim(),
                            style = stageText(22f, 400).copy(lineHeight = 32.mpxSp),
                            color = StageColors.Text,
                        )
                    }
                }
                Column(Modifier.padding(top = toolTop).fillMaxSize().then(paneModifier)) {
                    // Clean Series view (same as Live TV & Movies): no redundant top bar; ◀ opens Categories.
                    if (searchQuery.isNotBlank() || !catalogFilter.isEmpty) {
                        Row(
                            Modifier
                                .padding(start = fx(72), end = fx(64), bottom = 6.mpx)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (searchQuery.isNotBlank()) {
                                app.done.dynamic.features.movies.MovieOutlinedChip(
                                    text = "Búsqueda: ${searchQuery.trim()} ✕",
                                    icon = DOneIcon.CLOSE,
                                    active = true,
                                    onClick = {
                                        focusCurrentTitle()
                                        vm.setCategoryQuery("")
                                        vm.setSearchQuery("")
                                        focusTitles(resetToFirst = true)
                                    },
                                )
                            }
                            if (!catalogFilter.isEmpty) {
                                val chipText = listOfNotNull(catalogFilter.person, catalogFilter.genre, catalogFilter.year?.toString()).joinToString(" · ")
                                app.done.dynamic.features.movies.MovieOutlinedChip(
                                    text = "$chipText ✕",
                                    icon = DOneIcon.CLOSE,
                                    active = true,
                                    onClick = {
                                        focusCurrentTitle()
                                        vm.clearCatalogFilter()
                                        focusTitles(resetToFirst = true)
                                    },
                                )
                            }
                        }
                    }
                    if (series.itemCount == 0) {
                        if (seriesRefreshState is androidx.paging.LoadState.NotLoading || sealed) {
                            app.done.dynamic.features.categorylock.CategoryEmptyState(emptyText, sealed, onEnterPin, firstItemFocus, Modifier.padding(start = fx(84), top = 60.mpx), onNavigateLeft = { openCategories() })
                        }
                    } else {
                        // Unified 186x279 poster sizing (8 across on 1080p) matching Home, Movies & "Más como esto".
                        // Keep exact same physical poster size (~156mpx); columns adapt automatically when Genres opens.
                        val gapH = 12.mpx
                        val rowW = contentW - sidePad * 2
                        val columns = ((rowW + gapH) / (156.mpx + gapH)).toInt().coerceAtLeast(1)
                        val posterW = (rowW - gapH * (columns - 1)) / columns
                        val posterH = posterW * 1.5f
                        val gridCellFocusers = remember(selectedKey) { HashMap<Int, FocusRequester>() }
                        fun cellFocus(i: Int): FocusRequester = gridCellFocusers.getOrPut(i) { FocusRequester() }
                        var verticalStepJob by remember(selectedKey) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                        var pendingVerticalTarget by remember(selectedKey) { mutableIntStateOf(-1) }
                        var lastVerticalStepMs by remember(selectedKey) { mutableStateOf(0L) }
                        fun stepGridVertical(target: Int) {
                            lastVerticalStepMs = android.os.SystemClock.uptimeMillis()
                            pendingVerticalTarget = target
                            verticalStepJob?.cancel()
                            verticalStepJob = scope.launch {
                                try {
                                    val info = effectiveGridState.layoutInfo
                                    if (info.visibleItemsInfo.none { it.index == target }) {
                                        val lastVis = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                                        val rowH = (info.visibleItemsInfo.firstOrNull()?.size?.height ?: 0) + info.mainAxisItemSpacing
                                        if (rowH > 0) {
                                            val delta = if (target > lastVis) rowH.toFloat() else -rowH.toFloat()
                                            runCatching { effectiveGridState.scrollBy(delta) }
                                        }
                                        if (effectiveGridState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                                            val anchor = (target - columns).coerceAtLeast(0)
                                            runCatching { effectiveGridState.scrollToItem(anchor) }
                                        }
                                    }
                                    repeat(6) {
                                        withFrameNanos { }
                                        if (runCatching { cellFocus(target).requestFocus() }.getOrDefault(false)) return@launch
                                    }
                                } finally {
                                    if (pendingVerticalTarget == target) pendingVerticalTarget = -1
                                }
                            }
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                            LazyVerticalGrid(
                                state = effectiveGridState,
                                columns = GridCells.Fixed(columns),
                                horizontalArrangement = Arrangement.spacedBy(gapH),
                                verticalArrangement = Arrangement.spacedBy(16.mpx),
                                contentPadding = PaddingValues(start = sidePad, end = sidePad, top = 16.mpx, bottom = 44.mpx),
                                modifier = Modifier.fillMaxWidth().weight(1f).trapDownRightFocusExit().focusGroup(),
                            ) {
                                items(count = series.itemCount, key = series.itemKey { it.id }, contentType = series.itemContentType { "series" }) { index ->
                                    val show = series[index] ?: return@items
                                    StagePoster(
                                        title = show.name,
                                        rating = show.rating?.takeIf { it > 0 }?.let(::vodRating),
                                        width = posterW, height = posterH,
                                        progress = null,
                                        watched = show.id in completedSeriesIds,
                                        favorite = favoriteIds.contains(show.id),
                                        onClick = { onOpenAt(index); vm.openSeries(show) },
                                        onLongClick = { openMenu(show, index) },
                                        modifier = Modifier
                                            .focusRequester(cellFocus(index))
                                            .gridFocusTarget(
                                                itemId = show.id, index = index,
                                                contextId = contextSeriesId, contextFocus = contextFocus,
                                                selectedId = targetSeriesId, selectedFocus = gridSelFocus,
                                                firstItemFocus = firstItemFocus,
                                            )
                                            .onFocusChanged { if (it.isFocused) onShowFocus(show) }
                                            .onPreviewKeyEvent { e ->
                                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (e.key) {
                                                    Key.Menu -> { openMenu(show, index); true }
                                                    // ◀ from the first column opens Genres (blocked briefly during rapid vertical scroll).
                                                    Key.DirectionLeft -> {
                                                        if (index % columns == 0) {
                                                            val now = android.os.SystemClock.uptimeMillis()
                                                            if (pendingVerticalTarget < 0 && now - lastVerticalStepMs > 280L) {
                                                                categoriesOpen = true
                                                            }
                                                            true
                                                        } else false
                                                    }
                                                    // Exact same-column vertical step without stacking coroutines or losing focus on Paging3 pages.
                                                    Key.DirectionDown -> {
                                                        val base = if (pendingVerticalTarget >= 0) pendingVerticalTarget else index
                                                        val target = base + columns
                                                        if (target < series.itemCount) { stepGridVertical(target) }
                                                        true
                                                    }
                                                    Key.DirectionUp -> {
                                                        val base = if (pendingVerticalTarget >= 0) pendingVerticalTarget else index
                                                        if (base >= columns) { stepGridVertical(base - columns); true } else false
                                                    }
                                                    else -> false
                                                }
                                            },
                                    ) { VodPosterArt(posterOf(show), DOneIcon.SERIES, fallbackTitle = show.name) }
                                }
                            }
                        }
                    }
                }
            }
            }
        } else {
            // Separate panels: the category column, the titles, the details card.
            val locked = lockedKey != null
            val margin = if (locked) 0.dp else fx(64)
            val rightEdge = if (locked) screenW else fx(1880)
            val gapCol = if (locked) 0.dp else fx(26)
            val gapCard = fx(30)
            val cardShown = panelShares?.preview != 0
            val p = panelShares?.let { computePanelWidths(it, rightEdge - margin, gapCol + if (cardShown) gapCard else 0.dp) }
            val colW = if (locked) 0.dp else p?.category ?: fx(350)
            val cardW = if (!cardShown) 0.dp else p?.preview ?: fx(550)
            val listX = margin + colW + gapCol
            val listW = if (cardShown) (rightEdge - cardW - gapCard - listX) else rightEdge - listX
            val top = if (locked) 0.mpx else 156.mpx
            if (!locked) {
                VodHeader(
                    section = stringResource(R.string.common_nav_series), category = headerLabel, count = vodCount(true, count).takeUnless { sealed },
                    showChevron = false, modifier = Modifier.padding(start = fx(84), top = 80.mpx).width(fx(860)),
                )
                LiveCategories(
                    searchQuery = vm.categoryQuery.collectAsStateWithLifecycle().value,
                    onSearchQueryChange = vm::setCategoryQuery,
                    onContentSearchChange = { q ->
                        if (q.isNotBlank() && selectedKey != LiveKey.All) vm.select(LiveKey.All)
                        vm.setSearchQuery(q)
                    },
                    contentSearchHint = "Buscar categoría o serie",
                    entries = categoryEntries,
                    selectedIndex = selectedIndex,
                    groupsHeading = groupsHeading,
                    sheet = false,
                    listState = catListState,
                    onSelect = onCategorySelect,
                    onLongSelect = onCategoryLongSelect,
                    onNavigateRight = { focusTitles() },
                    focusRequester = railFocus,
                    focusRowIndex = railFocusRow,
                    onRowFocused = { railFocusRow = null },
                    onRowFocus = { catFocusIndex = it },
                    modifier = categoriesModifier
                        .padding(start = margin, top = top, bottom = 24.mpx)
                        .width(colW)
                        .fillMaxHeight(),
                )
            }
            Column(Modifier.padding(start = listX, top = top).width(listW).fillMaxHeight().then(paneModifier)) {
                Row(
                    Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StageSearchField(
                        query = searchQuery, onQueryChange = vm::setSearchQuery,
                        placeholder = stringResource(R.string.content_search_in, headerLabel),
                        modifier = Modifier.weight(1f).focusRequester(listSearchFocus).then(searchLeft),
                        onEditingChange = { searchEditing = it },
                    )
                    if (selectedKey.hasFixedOrder) {
                        VodFixedSortTool(Modifier.focusRequester(sortFocus))
                    } else {
                        StageTool(text = null, icon = DOneIcon.SORT, value = vodSortLabel(sortMode), trailingIcon = DOneIcon.CHEVRON_DOWN, onClick = { sortOpen = true }, modifier = Modifier.focusRequester(sortFocus))
                    }
                    StageSegmented(
                        options = listOf(stringResource(R.string.settings_view_grid), stringResource(R.string.settings_view_list)),
                        selected = if (viewMode == SettingsRepository.VodViewMode.LIST) 1 else 0,
                        icons = listOf(DOneIcon.GRID, DOneIcon.LIST),
                        onSelect = { i -> if ((i == 1) != (viewMode == SettingsRepository.VodViewMode.LIST)) vm.toggleViewMode() },
                    )
                }
                // The lists clip what is drawn outside them, which cut the focused card's glow: they are
                // laid out [glowRoom] wider at each side and padded back by the same amount.
                val glowRoom = 24.mpx
                val glowWide = Modifier.layout { measurable, constraints ->
                    val extra = glowRoom.roundToPx()
                    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra * 2, maxWidth = constraints.maxWidth + extra * 2))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
                }
                if (series.itemCount == 0) {
                    if (seriesRefreshState is androidx.paging.LoadState.NotLoading || sealed) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            app.done.dynamic.features.categorylock.CategoryEmptyState(emptyText, sealed, onEnterPin, firstItemFocus, horizontalAlignment = Alignment.CenterHorizontally, onNavigateLeft = { openCategories() }.takeIf { lockedKey == null })
                        }
                    }
                } else if (viewMode == SettingsRepository.VodViewMode.LIST) {
                    Spacer(Modifier.height(20.mpx))
                    CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                        LazyColumn(
                            state = effectiveListState,
                            verticalArrangement = Arrangement.spacedBy(6.mpx),
                            contentPadding = PaddingValues(start = glowRoom, end = glowRoom, bottom = 16.mpx),
                            modifier = Modifier.fillMaxWidth().weight(1f).then(glowWide).trapDownRightFocusExit().focusGroup(),
                        ) {
                            items(count = series.itemCount, key = series.itemKey { it.id }, contentType = series.itemContentType { "series" }) { index ->
                                val show = series[index] ?: return@items
                                VodListRow(
                                    title = show.name,
                                    line = vodLine(show.year, show.rating, null),
                                    posterUrl = posterOf(show),
                                    placeholder = DOneIcon.SERIES,
                                    progress = null,
                                    mark = playlistMarks[show.sourceId],
                                    onClick = { onOpenAt(index); vm.openSeries(show) },
                                    onLongClick = { openMenu(show, index) },
                                    modifier = Modifier
                                        .gridFocusTarget(
                                            itemId = show.id, index = index,
                                            contextId = contextSeriesId, contextFocus = contextFocus,
                                            selectedId = targetSeriesId, selectedFocus = gridSelFocus,
                                            firstItemFocus = firstItemFocus,
                                        )
                                        .focusRequester(stepper.focus(index))
                                        .onFocusChanged { if (it.isFocused) onShowFocus(show) }
                                        .onPreviewKeyEvent { e ->
                                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (e.key) {
                                                Key.Menu -> { openMenu(show, index); true }
                                                Key.DirectionLeft -> !locked && run { runCatching { railFocus.requestFocus() }; true }
                                                // Step by row number: a held key outran the paged list and stopped (playbook 2).
                                                Key.DirectionDown -> (stepper.target ?: index).let { from -> from + 1 < series.itemCount && run { stepper.stepTo(from + 1); true } }
                                                Key.DirectionUp -> (stepper.target ?: index).let { from -> from > 0 && run { stepper.stepTo(from - 1); true } }
                                                else -> false
                                            }
                                        },
                                )
                            }
                        }
                    }
                } else {
                    // 156 × 234 posters 20 apart (5 across in an 860 panel); a wider panel gains columns.
                    val columns = ((listW + 14.mpx) / 156.mpx).toInt().coerceAtLeast(1)
                    val posterW = (listW - 20.mpx * (columns - 1)) / columns
                    // A fixed gap under the toolbar that scrolled posters never enter (as Cinematic).
                    Spacer(Modifier.height(20.mpx))
                    CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                        LazyVerticalGrid(
                            state = effectiveGridState,
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(20.mpx),
                            verticalArrangement = Arrangement.spacedBy(30.mpx),
                            contentPadding = PaddingValues(start = glowRoom, end = glowRoom, top = 12.mpx, bottom = 24.mpx),
                            modifier = Modifier.fillMaxWidth().weight(1f).then(glowWide).trapDownRightFocusExit().focusGroup(),
                        ) {
                            items(count = series.itemCount, key = series.itemKey { it.id }, contentType = series.itemContentType { "series" }) { index ->
                                val show = series[index] ?: return@items
                                StagePoster(
                                    title = show.name,
                                    rating = show.rating?.takeIf { it > 0 }?.let(::vodRating),
                                    width = posterW, height = posterW * 1.5f,
                                    compact = true,
                                    progress = null,
                                    watched = show.id in completedSeriesIds,
                                    favorite = favoriteIds.contains(show.id),
                                    onClick = { onOpenAt(index); vm.openSeries(show) },
                                    onLongClick = { openMenu(show, index) },
                                    modifier = Modifier
                                        .gridFocusTarget(
                                            itemId = show.id, index = index,
                                            contextId = contextSeriesId, contextFocus = contextFocus,
                                            selectedId = targetSeriesId, selectedFocus = gridSelFocus,
                                            firstItemFocus = firstItemFocus,
                                        )
                                        .onFocusChanged { if (it.isFocused) onShowFocus(show) }
                                        .onPreviewKeyEvent { e ->
                                            if (e.type == KeyEventType.KeyDown && e.key == Key.Menu) { openMenu(show, index); true } else false
                                        },
                                ) { VodPosterArt(posterOf(show), DOneIcon.SERIES, fallbackTitle = show.name) }
                            }
                        }
                    }
                }
            }
            if (cardShown) {
                VodDetailsCard(
                    info = titleInfo,
                    hints = listOf(playHint, optionsHint),
                    series = true,
                    modifier = Modifier
                        .padding(start = rightEdge - cardW, top = if (locked) 0.mpx else 118.mpx, bottom = if (locked) 0.mpx else 32.mpx)
                        .width(cardW)
                        .fillMaxHeight(),
                )
            }
        }

        // Floating categories overlay removed — Genres now dock cleanly on the left without overlapping.
    }

    if (sortOpen) {
        VodSortMenu(
            series = true, current = sortMode,
            x = if (cinematic) 470f else 880f, top = if (cinematic) 250.mpx else 186.mpx,
            onPick = vm::setSort,
            onDismiss = { sortOpen = false; runCatching { sortFocus.requestFocus() } },
        )
    }

    if (genreFilterOpen) {
        val genres = remember { app.done.dynamic.core.parser.OtvMetadataStore.allGenres("series") }
        app.done.dynamic.ui.stage.StagePopup(
            onDismiss = { genreFilterOpen = false },
            title = "Filtrar por género",
            width = 560.mpx,
        ) {
            app.done.dynamic.ui.stage.StagePopupOption(
                title = "Todos los géneros",
                chosen = catalogFilter.genre == null,
                onClick = { vm.setFilterGenre(null); genreFilterOpen = false },
            )
            genres.forEach { g ->
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = g,
                    chosen = catalogFilter.genre.equals(g, ignoreCase = true),
                    onClick = { vm.setFilterGenre(g); genreFilterOpen = false },
                )
            }
        }
    }
    if (yearFilterOpen) {
        val years = remember { (2026 downTo 1980).toList() }
        app.done.dynamic.ui.stage.StagePopup(
            onDismiss = { yearFilterOpen = false },
            title = "Filtrar por año",
            width = 480.mpx,
        ) {
            app.done.dynamic.ui.stage.StagePopupOption(
                title = "Todos los años",
                chosen = catalogFilter.year == null,
                onClick = { vm.setFilterYear(null); yearFilterOpen = false },
            )
            years.forEach { y ->
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = y.toString(),
                    chosen = catalogFilter.year == y,
                    onClick = { vm.setFilterYear(y); yearFilterOpen = false },
                )
            }
        }
    }
        trailerVideoKey?.let { key ->
        TrailerPlayerScreen(videoKey = key, title = trailerTitle, onExit = { trailerVideoKey = null })
    }

    // Move mode overlay.
    moveState?.let { ms ->
        MoveOrderOverlay(
            title = stringResource(R.string.content_reorder_series),
            itemNames = ms.items.map { it.name },
            activeIndex = ms.activeIndex,
            onMove = vm::move,
            onCommit = vm::commitMove,
            onCancel = vm::cancelMove,
        )
    }

    // Category Move mode overlay.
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
            item, item.displayLabel(R.string.content_category_all_series), vm::categoryRestorePlan,
            onHide = vm::hideCategory, onMove = vm::enterCategoryMoveMode, onRestore = vm::restoreCategory,
            onToggleLock = { lockVm.toggleLock(app.done.dynamic.core.model.MediaType.SERIES, it) },
            onSealedAction = { key, action -> lockVm.open(app.done.dynamic.core.model.MediaType.SERIES, key, action) },
            onClose = { contextCategory = null },
        )
    }
    app.done.dynamic.features.categorylock.CategoryLockPrompts(
        app.done.dynamic.core.model.MediaType.SERIES,
        onAction = { key, action -> action.run(key, vm::hideCategory, vm::enterCategoryMoveMode, vm::restoreCategory) },
    ) { key, opened ->
        if (listPin.takeClose(opened)) Unit
        else if (opened && categoriesOpen) { categoriesOpen = false; focusTitles(); listPin.openedFromCategories() }
        else railFocusRow = railItems.indexOfFirst { it.key == key }.takeIf { it >= 0 }
    }

    // Restore focus to the rail when the context menu or category move mode closes.
    // Land on the row the menu was opened from; fall back to the column if that row is gone (Hide).
    fun restoreToContextCategory() {
        val row = contextCategoryKey?.let { k -> railItems.indexOfFirst { it.key == k } }?.takeIf { it >= 0 }
        contextCategoryKey = null
        if (row != null) railFocusRow = row else runCatching { railFocus.requestFocus() }
    }
    var catMenuWasOpen by remember { mutableStateOf(false) }
    var categoryMoveWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(contextCategory, categoryMoveState) {
        if (contextCategory != null) catMenuWasOpen = true
        if (categoryMoveState != null) categoryMoveWasOpen = true

        if (contextCategory == null && catMenuWasOpen && categoryMoveState == null) {
            catMenuWasOpen = false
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

    InAppToast(toast)
}

/** Parse a stored JSON array of strings (genres/cast); empty on null/blank/bad JSON. */
private fun jsonStringList(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }.getOrDefault(emptyList())
}

/** Build the fullscreen TMDB-details payload for a series, applying the source mode's merge precedence. */
@Composable
private fun buildSeriesDetails(
    s: SeriesEntity,
    meta: app.done.dynamic.core.database.entity.MetadataCacheEntity?,
    tmdbWins: Boolean,
): app.done.dynamic.features.shell.components.MediaDetailsUi {
    val providerPoster = s.posterUrl?.takeIf { it.isNotBlank() }
    val tmdbPoster = app.done.dynamic.core.metadata.MetadataImages.poster(meta?.posterPath)
    val poster = if (tmdbWins) tmdbPoster ?: providerPoster else providerPoster ?: tmdbPoster
    val backdrop = app.done.dynamic.core.metadata.MetadataImages.backdrop(meta?.backdropPath)
        ?: s.backdropUrl?.takeIf { it.isNotBlank() }
    val plot = if (tmdbWins) meta?.overview ?: s.plot else s.plot?.takeIf { it.isNotBlank() } ?: meta?.overview
    val year = if (tmdbWins) meta?.year ?: s.year else s.year ?: meta?.year
    val rating = if (tmdbWins) meta?.rating?.takeIf { it > 0 } ?: s.rating?.takeIf { it > 0 }
        else s.rating?.takeIf { it > 0 } ?: meta?.rating?.takeIf { it > 0 }
    val metaLine = listOfNotNull(year?.let { localizedInteger(it, grouping = false) }, rating?.let { stringResource(R.string.content_rating, it) }).joinToString(stringResource(R.string.content_metadata_separator))
    return app.done.dynamic.features.shell.components.MediaDetailsUi(
        title = s.name,
        backdropUrl = backdrop,
        logoUrl = app.done.dynamic.core.metadata.MetadataImages.logo(meta?.logoPath),
        posterUrl = poster,
        metaLine = metaLine,
        genres = jsonStringList(meta?.genresJson),
        plot = plot,
        cast = app.done.dynamic.core.metadata.MetadataCast.parse(meta?.castJson),
    )
}

/** A provider may omit an episode title. Keep the fallback in Compose so it follows the active locale. */
@Composable
private fun episodeDisplayTitle(episode: EpisodeEntity): String =
    episode.name.takeIf { it.isNotBlank() } ?: stringResource(R.string.player_episode_number, episode.episodeNumber)

/** Build the fullscreen TMDB-details payload for an episode (still as the hero; no 2:3 poster). */
@Composable
private fun buildEpisodeDetails(
    ep: EpisodeEntity,
    meta: app.done.dynamic.core.database.entity.MetadataCacheEntity?,
    tmdbWins: Boolean,
): app.done.dynamic.features.shell.components.MediaDetailsUi {
    val still = app.done.dynamic.core.metadata.MetadataImages.backdrop(meta?.backdropPath ?: meta?.posterPath)
        ?: ep.imageUrl?.takeIf { it.isNotBlank() }
    val title = if (tmdbWins) meta?.title?.takeIf { it.isNotBlank() } ?: episodeDisplayTitle(ep) else episodeDisplayTitle(ep)
    val plot = if (tmdbWins) meta?.overview ?: ep.plot else ep.plot?.takeIf { it.isNotBlank() } ?: meta?.overview
    val metaLine = listOfNotNull(
        rememberAirDateLabel(ep, meta) ?: meta?.year?.let { localizedInteger(it, grouping = false) },
        meta?.rating?.takeIf { it > 0 }?.let { stringResource(R.string.content_rating, it) },
    ).joinToString(stringResource(R.string.content_metadata_separator))
    return app.done.dynamic.features.shell.components.MediaDetailsUi(
        title = title,
        subtitle = stringResource(R.string.content_season_episode, ep.seasonNumber, ep.episodeNumber),
        backdropUrl = still,
        posterUrl = null,
        metaLine = metaLine,
        plot = plot,
    )
}

/**
 * The series page: the show's backdrop at the top right, the crumb "‹ Series ·
 * **Crunchyroll**", the title 92/800, the meta line, a two-line synopsis, the Resume / Favourite /
 * Download season / ⋯ buttons, the season tabs with the Grid | List switch and the episode order tool,
 * then the episodes as 16:9 tiles or as list rows. The header stays put; only the episodes scroll.
 */
@Composable
private fun EpisodeView(
    series: SeriesEntity,
    vm: SeriesViewModel,
    onFullscreen: () -> Unit,
    onChildFocused: () -> Unit,
    restoreFocus: Boolean,
    onRestored: () -> Unit,
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    onFocusHeader: (() -> Unit)? = null,
    onBeforeClose: () -> Unit = {},
    modifier: Modifier,
) {
    val alreadyDownloadedMessage = stringResource(R.string.content_already_downloaded)
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val downloadsAllowed = false
    val loading by vm.episodesLoading.collectAsStateWithLifecycle()
    val episodesFailure by vm.episodesFailure.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val downloads = emptyMap<Long, Any>()
    val selectedSeason by vm.selectedSeason.collectAsStateWithLifecycle()
    val lastPlayedId by vm.lastPlayedEpisodeId.collectAsStateWithLifecycle()
    val selectedEpisode by vm.selectedEpisode.collectAsStateWithLifecycle()
    val selectedEpisodeMeta by vm.selectedEpisodeMeta.collectAsStateWithLifecycle()
    val selectedSeriesMeta by vm.selectedSeriesMeta.collectAsStateWithLifecycle()
    val railItems by vm.railItems.collectAsStateWithLifecycle()
    val metadataMode by vm.metadataMode.collectAsStateWithLifecycle()
    val episodeProgress by vm.episodeProgress.collectAsStateWithLifecycle()
    val completedIds by vm.completedEpisodeIds.collectAsStateWithLifecycle()
    val completedSeriesIds by vm.completedSeriesIds.collectAsStateWithLifecycle()
    val hideWatched by vm.hideWatched.collectAsStateWithLifecycle()
    val seriesOrder by vm.seriesOrder.collectAsStateWithLifecycle()
    val nextUpId by vm.nextUpEpisodeId.collectAsStateWithLifecycle()
    val globalEpisodeLayout by app.done.dynamic.player.PlaybackUiPrefs.episodeLayoutMode.collectAsStateWithLifecycle()
    val episodeHorizontalCarousel = globalEpisodeLayout == app.done.dynamic.player.EpisodeLayoutMode.CAROUSEL
    val isEpisodeGrid = globalEpisodeLayout == app.done.dynamic.player.EpisodeLayoutMode.GRID
    val epCarouselState = androidx.compose.foundation.lazy.rememberLazyListState()
    // On-demand bottom drawer: 0 = closed (clean hero, zero episode/suggestion GPU load), 1 = Episodios, 2 = Sugerencias
    var openDrawer by remember(series.id) { mutableIntStateOf(0) }
    var relatedShows by remember(series.id) { mutableStateOf<List<SeriesEntity>>(emptyList()) }
    LaunchedEffect(series.id) {
        openDrawer = 0
        relatedShows = runCatching { vm.relatedSeries(series) }.getOrDefault(emptyList())
    }
    val relatedRowState = androidx.compose.foundation.lazy.rememberLazyListState()
    val firstRelatedFocus = remember { FocusRequester() }
    val episodesBtnFocus = remember { FocusRequester() }
    val suggestionsBtnFocus = remember { FocusRequester() }
    val epListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val epGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val seasonMeta by vm.seasonEpisodeMeta.collectAsStateWithLifecycle()
    // Long-running shows have more seasons than fit on one line (12+): the tabs scroll.
    val seasonRowState = androidx.compose.foundation.lazy.rememberLazyListState()
    val selFocus = remember { FocusRequester() }
    val firstEpFocus = remember { FocusRequester() }
    var initialFocused by remember(series.id) { mutableStateOf(false) }
    var trailerVideoKey by remember { mutableStateOf<String?>(null) }
    // Target episode id for chNavPaging jumps.
    var contextEpisodeId by remember { mutableStateOf<Long?>(null) }
    val epContextFocus = remember { FocusRequester() }
    val toast = rememberInAppToast()

    val heroPlayFocus = remember { FocusRequester() }
    val plotFocus = remember { FocusRequester() }
    val activeSeasonFocus = remember { FocusRequester() }
    val seriesCastBtnFocus = remember { FocusRequester() }
    val drawerScope = rememberCoroutineScope()
    BackHandler {
        if (openDrawer != 0) {
            val targetBtn = when (openDrawer) {
                1 -> episodesBtnFocus
                2 -> suggestionsBtnFocus
                3 -> seriesCastBtnFocus
                else -> heroPlayFocus
            }
            openDrawer = 0
            drawerScope.launch {
                withFrameNanos { }
                if (!runCatching { targetBtn.requestFocus() }.getOrDefault(false)) {
                    runCatching { heroPlayFocus.requestFocus() }
                }
            }
        } else {
            onBeforeClose()
            vm.closeSeries()
        }
    }
    DisposableEffect(onEntryHook, openDrawer) {
        onEntryHook?.invoke {
            if (openDrawer == 1) {
                runCatching { selFocus.requestFocus() }.getOrDefault(false) ||
                    runCatching { firstEpFocus.requestFocus() }.getOrDefault(false) ||
                    runCatching { heroPlayFocus.requestFocus() }.getOrDefault(false)
            } else {
                runCatching { heroPlayFocus.requestFocus() }.getOrDefault(false)
            }
        }
        onDispose { onEntryHook?.invoke(null) }
    }
    // The show's own details (backdrop, genres, synopsis) are resolved for the focused show; opening one
    // from Home or a Continue pill never focused it in the grid.
    LaunchedEffect(series.id) { vm.onSeriesFocused(series) }
    val seriesMeta = selectedSeriesMeta?.takeIf { it.seriesId == series.id }?.cache
    val info = seriesTitleInfo(series, seriesMeta, metadataMode.tmdbWins)
    val categoryName = series.categoryId
        ?.let { id -> railItems.firstOrNull { it.key == LiveKey.Folder(id) } }
        ?.let { ProviderTags.parse(it.displayLabel(R.string.content_category_all_series)).name }

    /** Scrolls whichever episode layout is live, so focus handling stays layout-agnostic. */
    suspend fun scrollEpisodes(index: Int) {
        when {
            episodeHorizontalCarousel -> epCarouselState.scrollToItem(index)
            isEpisodeGrid -> epGridState.scrollToItem(index)
            else -> epListState.scrollToItem(index)
        }
    }

    // Seasons and episodes are ordered independently (the Episode order menu); both sort explicitly.
    // Specials (season 0) always come after the numbered seasons, in either order.
    val seasons = remember(episodes, seriesOrder.seasonsDescending) {
        episodes.map { it.seasonNumber }.distinct()
            .let { if (seriesOrder.seasonsDescending) it.sortedDescending() else it.sorted() }
            .sortedBy { it == 0 }
    }
    val activeSeason = if (seasons.contains(selectedSeason)) selectedSeason else seasons.firstOrNull() ?: 1
    val seasonEpisodes = remember(episodes, activeSeason) {
        episodes.filter { it.seasonNumber == activeSeason }
            .sortedBy { ep -> ep.episodeNumber }
    }
    // "Hide watched" drops episodes watched to ≥95%. Focus-index math below uses this list so a
    // filtered-out last-watched episode falls back to the first visible one instead of losing focus.
    val visibleEpisodes = remember(seasonEpisodes, hideWatched, completedIds) {
        if (hideWatched) seasonEpisodes.filterNot { it.id in completedIds } else seasonEpisodes
    }

    var heroPlayFocused by remember(series.id) { mutableStateOf(false) }
    var userInteractedHero by remember(series.id) { mutableStateOf(false) }
    // Opening a show: land focus cleanly on the main action button (episodes stay closed until requested).
    LaunchedEffect(series.id, restoreFocus) {
        if (initialFocused) return@LaunchedEffect
        if (restoreFocus) { initialFocused = true; return@LaunchedEffect }
        initialFocused = true
        heroPlayFocused = false
        userInteractedHero = false
        repeat(16) { attempt ->
            withFrameNanos { }
            if (userInteractedHero) return@LaunchedEffect
            if (!heroPlayFocused) {
                runCatching { heroPlayFocus.requestFocus() }
            }
            if (attempt == 2 || attempt == 6 || attempt == 11) delay(40)
            if (heroPlayFocused && attempt >= 3) return@LaunchedEffect
        }
    }

    // Resume flow: AUTO continues silently, ASK prompts (≥10s saved), NEVER starts from zero.
    val resumeMode by vm.resumeMode.collectAsStateWithLifecycle()
    // Global external-player toggle: never mount the fullscreen in-app player (it spins up mpv)
    // when playback is handed to an external app.
    val goFullscreen: () -> Unit = { onFullscreen() }
    val scope = rememberCoroutineScope()
    // CH+- key paging for the episodes.
    val settingsVm: app.done.dynamic.features.settings.SettingsViewModel = koinViewModel()
    val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
    val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
    val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
    var epPaneFocused by remember { mutableStateOf(false) }
    var resumePrompt by remember { mutableStateOf<Pair<EpisodeEntity, Long>?>(null) }
    val startEpisode: (EpisodeEntity) -> Unit = { ep ->
        scope.launch {
            val pos = vm.savedPositionMs(ep)
            when {
                resumeMode == SettingsRepository.ResumeMode.ASK && pos >= 10_000 -> resumePrompt = ep to pos
                resumeMode == SettingsRepository.ResumeMode.AUTO && pos > 0 -> { vm.playEpisode(ep, pos); goFullscreen() }
                else -> { vm.playEpisode(ep, 0); goFullscreen() }
            }
        }
    }

    // Returning from fullscreen: focus watched episode if Episodes drawer is open, else hero play button.
    LaunchedEffect(restoreFocus, visibleEpisodes.size, openDrawer) {
        if (!restoreFocus) return@LaunchedEffect
        if (openDrawer == 1) {
            val idx = lastPlayedId?.let { id -> visibleEpisodes.indexOfFirst { it.id == id } } ?: -1
            if (idx >= 0) {
                runCatching { scrollEpisodes(idx) }
                delay(60)
                runCatching { selFocus.requestFocus() }
            } else {
                withFrameNanos { }
                runCatching { firstEpFocus.requestFocus() }
            }
        } else {
            withFrameNanos { }
            runCatching { heroPlayFocus.requestFocus() }
        }
        onRestored()
    }

    // A new order or season starts at its top when Episodes drawer is open.
    var orderSeen by remember { mutableStateOf(false) }
    LaunchedEffect(seriesOrder, activeSeason, openDrawer) {
        if (orderSeen && openDrawer == 1) {
            runCatching { scrollEpisodes(0) }
        } else {
            orderSeen = true
        }
    }
    // Keep the active season's tab in view when Episodes drawer is open.
    LaunchedEffect(activeSeason, seasons.size, openDrawer) {
        if (openDrawer == 1 && seasons.size > 1) {
            val idx = seasons.indexOf(activeSeason)
            if (idx >= 0) runCatching { seasonRowState.scrollToItem(idx) }
        }
    }

    // What the main button plays: the next-up episode (resumed when started), else the first one.
    val target = nextUpId?.let { id -> episodes.firstOrNull { it.id == id } }
        ?: episodes.minWithOrNull(app.done.dynamic.core.content.EpisodeOrder.episodes)
    val targetProgress = target?.let { episodeProgress[it.id] }
        ?.takeIf { it.positionMs > 0 && it.durationMs > 0 && target.id !in completedIds }
    // The episode's own title: the provider's without its show/code prefix, TMDB's where that leaves
    // nothing (or first, in TMDB-first mode), else "Episode 3".
    val resources = androidx.compose.ui.platform.LocalResources.current
    val epName: (EpisodeEntity, app.done.dynamic.core.database.entity.MetadataCacheEntity?) -> String = { ep, meta ->
        val tmdb = meta?.title?.takeIf { it.isNotBlank() }
        val own = app.done.dynamic.core.content.EpisodeTitles.clean(ep.name, series.name)
        (if (metadataMode.tmdbWins) tmdb ?: own else own ?: tmdb)
            ?: resources.getString(R.string.player_episode_number, ep.episodeNumber)
    }
    // Without the provider's length, the one playback learned. "Mark as watched" replaces that progress with a
    // 1 ms marker, which read as "0 min", so the marker is skipped and the learned length kept while open.
    val learnedSecs = remember(series.id) { HashMap<Long, Int>() }
    val durationSecs: (EpisodeEntity) -> Int? = { ep ->
        ep.durationSecs?.takeIf { it > 0 }
            ?: episodeProgress[ep.id]?.durationMs?.takeIf { it >= 60_000 }?.let { (it / 1000).toInt() }?.also { learnedSecs[ep.id] = it }
            ?: learnedSecs[ep.id]
    }
    // What is left of a started episode, at least a minute ("12 min left").
    val secondsLeft: (EpisodeEntity) -> Int? = { ep ->
        episodeProgress[ep.id]?.takeIf { it.positionMs > 0 && it.durationMs > 0 && ep.id !in completedIds }
            ?.let { (((it.durationMs - it.positionMs) / 1000).toInt()).coerceAtLeast(60) }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(app.done.dynamic.ui.theme.LocalStagePalette.current.page)
            .onFocusChanged { if (it.hasFocus) onChildFocused() }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) userInteractedHero = true
                false
            }
            // Keep D-pad focus strictly inside EpisodeView so directional moves NEVER leak into
            // the hidden SeriesGrid mounted behind it. Moving up to the top header uses onFocusHeader.
            .focusProperties {
                onExit = {
                    if (requestedFocusDirection == FocusDirection.Up ||
                        requestedFocusDirection == FocusDirection.Down ||
                        requestedFocusDirection == FocusDirection.Left ||
                        requestedFocusDirection == FocusDirection.Right
                    ) {
                        cancelFocusChange()
                    }
                }
            }
            .focusGroup(),
    ) {
        // Horizontal geometry is a fraction of the 1920 design width, so every zoom reflows.
        val screenW = maxWidth
        fun fx(px: Int) = screenW * (px / 1920f)
        EpisodesBackdrop(info.backdropUrl ?: info.posterUrl, Modifier.align(Alignment.TopEnd))
        Column(Modifier.fillMaxSize()) {
            val seriesOtv = remember(series.id, series.name) {
                app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, series.name, "series")
            }
            val tmdbCastExtra = remember(seriesMeta?.tmdbId) {
                app.done.dynamic.core.metadata.TmdbExtraStore.get("tv", seriesMeta?.tmdbId)
            }
            val seriesDirectors = seriesOtv?.director.orEmpty().filter { it.isNotBlank() }
                .ifEmpty { tmdbCastExtra?.directors.orEmpty() }
                .take(4)
            val seriesCast = seriesOtv?.cast.orEmpty().filter { it.isNotBlank() }
                .ifEmpty { app.done.dynamic.core.metadata.MetadataCast.names(seriesMeta?.castJson) }
                .take(12)
            val seriesCountryLine = seriesOtv?.country.orEmpty().filter { it.isNotBlank() }
                .ifEmpty { tmdbCastExtra?.countries.orEmpty() }
                .take(2).joinToString(", ").ifBlank { null }
            val ageBadge = seriesOtv?.ageRating?.takeIf { it.isNotBlank() } ?: if (seriesOtv?.adult == true) "+18" else null
            var showFullSeriesPlot by remember(series.id) { mutableStateOf(false) }
            val seriesPlotClean = remember(info.plot) { info.plot?.takeIf { it.isNotBlank() }?.replace(Regex("""\s+"""), " ")?.trim() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = fx(84), top = 68.mpx, end = fx(64))
                    .height(400.mpx),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(26.mpx),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "SERIE",
                        style = stageText(14, 800),
                        color = app.done.dynamic.ui.theme.stageAccent.accent,
                        maxLines = 1,
                    )
                    ageBadge?.let { badge ->
                        Text(
                            badge,
                            style = stageText(13, 800),
                            color = if (badge == "+18") Color(0xFFFF8A80) else StageColors.Text,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.mpx))
                                .background(if (badge == "+18") Color(0x33FF5252) else Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 8.mpx, vertical = 2.mpx),
                        )
                    }
                    seriesOtv?.status?.takeIf { it.isNotBlank() }?.let { status ->
                        val ongoing = status.contains("emisión", ignoreCase = true)
                        Text(
                            status,
                            style = stageText(13, 800),
                            color = if (ongoing) Color(0xFF69F0AE) else StageColors.Muted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.mpx))
                                .background(if (ongoing) Color(0x2269F0AE) else Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = 8.mpx, vertical = 2.mpx),
                        )
                    }
                }
                Spacer(Modifier.height(4.mpx))
                var logoFailed by remember(info.logoUrl) { mutableStateOf(false) }
                val logo = info.logoUrl?.takeIf { it.isNotBlank() && !logoFailed }
                if (logo != null) {
                    app.done.dynamic.ui.stage.StageTitleArt(
                        url = logo,
                        contentDescription = series.name,
                        onFailed = { logoFailed = true },
                        alignment = Alignment.BottomStart,
                        modifier = Modifier.fillMaxWidth(0.72f).height(96.mpx),
                    )
                } else {
                    app.done.dynamic.features.shell.components.VodHeroTitle(series.name, Modifier.heightIn(max = 88.mpx))
                }
                val seasonsLabel = seasons.count { it > 0 }.takeIf { it > 0 }?.let {
                    androidx.compose.ui.res.pluralStringResource(R.plurals.home_trending_seasons, it, it)
                }
                VodMeta(
                    parts = listOfNotNull(
                        info.year?.toString(),
                        info.genres.takeIf { it.isNotEmpty() }?.joinToString(", "),
                        seasonsLabel,
                    ),
                    rating = info.rating, tags = info.tags, size = 19,
                    highlightParts = setOfNotNull(info.year?.toString(), seasonsLabel),
                    modifier = Modifier.padding(top = 4.mpx, bottom = 4.mpx),
                )
                if (seriesPlotClean != null) {
                    var plotOverflows by remember(seriesPlotClean) { mutableStateOf(false) }
                    app.done.dynamic.ui.stage.StageSurface(
                        onClick = { showFullSeriesPlot = true },
                        radius = 14.mpx,
                        focusStyle = app.done.dynamic.ui.stage.StageFocus.FX,
                        idle = Modifier,
                        modifier = Modifier
                            .widthIn(max = 1080.mpx)
                            .focusRequester(plotFocus)
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key) {
                                    Key.DirectionDown -> {
                                        runCatching { heroPlayFocus.requestFocus() }
                                        true
                                    }
                                    Key.DirectionUp -> true
                                    Key.DirectionLeft, Key.DirectionRight -> true
                                    else -> false
                                }
                            },
                    ) { focused ->
                        Column(Modifier.padding(horizontal = 14.mpx, vertical = 6.mpx)) {
                            Text(
                                seriesPlotClean,
                                style = stageText(20f, 500).copy(lineHeight = 26.mpxSp),
                                color = if (focused) StageColors.FxText else Color.White.copy(alpha = 0.95f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { res -> plotOverflows = res.hasVisualOverflow },
                            )
                            if (plotOverflows || focused) {
                                Text(
                                    "OK para leer sinopsis completa",
                                    style = stageText(14, 700),
                                    color = if (focused) StageColors.FxText else app.done.dynamic.ui.theme.stageAccent.accent,
                                    modifier = Modifier.padding(top = 2.mpx),
                                )
                            }
                        }
                    }
                }
                if (showFullSeriesPlot && seriesPlotClean != null) {
                    app.done.dynamic.ui.stage.StagePopup(
                        onDismiss = { showFullSeriesPlot = false },
                        title = series.name,
                        width = 860.mpx,
                        transparent = true,
                    ) {
                        Text(
                            text = seriesPlotClean,
                            style = stageText(22f, 400).copy(lineHeight = 32.mpxSp),
                            color = StageColors.Text,
                        )
                    }
                }
                }
            }
            Spacer(Modifier.height(12.mpx))
            Row(
                    Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (e.key) {
                                Key.DirectionDown -> {
                                    when (openDrawer) {
                                        1 -> {
                                            if (!runCatching { activeSeasonFocus.requestFocus() }.getOrDefault(false)) {
                                                if (visibleEpisodes.isNotEmpty()) {
                                                    scope.launch {
                                                        runCatching { scrollEpisodes(0) }
                                                        withFrameNanos { }
                                                        runCatching { firstEpFocus.requestFocus() }
                                                    }
                                                }
                                            }
                                        }
                                        2 -> {
                                            if (relatedShows.isNotEmpty()) {
                                                scope.launch {
                                                    runCatching { relatedRowState.scrollToItem(0) }
                                                    withFrameNanos { }
                                                    runCatching { firstRelatedFocus.requestFocus() }
                                                }
                                            }
                                        }
                                    }
                                    true
                                }
                                Key.DirectionUp -> {
                                    if (seriesPlotClean != null) {
                                        runCatching { plotFocus.requestFocus() }
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(14.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val seriesTrailerKey = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", series.name)?.youtubeVideoId
                        ?: seriesMeta?.trailerKey?.takeIf { it.isNotBlank() }
                    val hasTrailerBtn = !seriesTrailerKey.isNullOrBlank()
                    if (target != null) {
                        val epCode = "T${target.seasonNumber} E${target.episodeNumber}"
                        val resumeEp = targetProgress != null && targetProgress.positionMs >= 10_000L
                        val resumeLeftText = if (resumeEp) {
                            secondsLeft(target)?.let { stringResource(R.string.home_time_left, vodRuntime(it)) }
                        } else null
                        val playEpLabel = when {
                            resumeEp && resumeLeftText != null -> "Continuar $epCode · $resumeLeftText"
                            resumeEp -> "Continuar $epCode"
                            target.seasonNumber == 1 && target.episodeNumber == 1 -> "Ver ahora"
                            else -> "Ver $epCode"
                        }
                        app.done.dynamic.features.shell.components.VodActionCircleButton(
                            icon = DOneIcon.PLAY,
                            label = playEpLabel,
                            onClick = { startEpisode(target) },
                            iconFilled = true,
                            alwaysExpanded = true,
                            height = 62.mpx,
                            textSize = 21,
                            modifier = Modifier
                                .focusRequester(heroPlayFocus)
                                .onFocusChanged { heroPlayFocused = it.isFocused },
                        )
                    }
                    app.done.dynamic.features.shell.components.VodActionCircleButton(
                        icon = DOneIcon.LIST,
                        label = "Episodios",
                        active = openDrawer == 1,
                        onClick = {
                            val next = if (openDrawer == 1) 0 else 1
                            openDrawer = next
                            if (next == 1) {
                                scope.launch {
                                    withFrameNanos { }
                                    val focusedSeason = runCatching { activeSeasonFocus.requestFocus() }.getOrDefault(false)
                                    if (!focusedSeason && visibleEpisodes.isNotEmpty()) {
                                        val idx = lastPlayedId?.let { id -> visibleEpisodes.indexOfFirst { it.id == id } } ?: -1
                                        if (idx >= 0) {
                                            runCatching { scrollEpisodes(idx) }
                                            withFrameNanos { }
                                            runCatching { selFocus.requestFocus() }
                                        } else {
                                            runCatching { scrollEpisodes(0) }
                                            withFrameNanos { }
                                            runCatching { firstEpFocus.requestFocus() }
                                        }
                                    }
                                }
                            }
                        },
                        height = 62.mpx,
                        textSize = 21,
                        modifier = Modifier
                            .focusRequester(episodesBtnFocus)
                            .then(if (target == null) Modifier.focusRequester(heroPlayFocus) else Modifier),
                    )
                    val favourite = favoriteIds.contains(series.id)
                    app.done.dynamic.features.shell.components.VodActionCircleButton(
                        icon = if (favourite) DOneIcon.CHECK else DOneIcon.ADD,
                        label = if (favourite) "En mi lista" else "Mi lista",
                        active = favourite,
                        onClick = { vm.toggleFavorite(series) },
                        height = 62.mpx,
                        textSize = 21,
                    )
                    if (hasTrailerBtn) {
                        app.done.dynamic.features.shell.components.VodActionCircleButton(
                            icon = DOneIcon.TRAILER,
                            label = "Tráiler",
                            onClick = { trailerVideoKey = seriesTrailerKey },
                            height = 62.mpx,
                            textSize = 21,
                        )
                    }
                    if (seriesDirectors.isNotEmpty() || seriesCast.isNotEmpty() || !seriesCountryLine.isNullOrBlank()) {
                        app.done.dynamic.features.shell.components.VodActionCircleButton(
                            icon = DOneIcon.PERSON,
                            label = "Elenco",
                            active = openDrawer == 3,
                            onClick = { openDrawer = if (openDrawer == 3) 0 else 3 },
                            height = 62.mpx,
                            textSize = 21,
                            modifier = Modifier.focusRequester(seriesCastBtnFocus),
                        )
                    }
                    if (relatedShows.isNotEmpty()) {
                        app.done.dynamic.features.shell.components.VodActionCircleButton(
                            icon = DOneIcon.SPARKLE,
                            label = "Sugerencias",
                            active = openDrawer == 2,
                            onClick = {
                                val next = if (openDrawer == 2) 0 else 2
                                openDrawer = next
                                if (next == 2) {
                                    scope.launch {
                                        withFrameNanos { }
                                        if (relatedRowState.firstVisibleItemIndex != 0) {
                                            runCatching { relatedRowState.scrollToItem(0) }
                                            withFrameNanos { }
                                        }
                                        if (!runCatching { firstRelatedFocus.requestFocus() }.getOrDefault(false)) {
                                            withFrameNanos { }
                                            runCatching { firstRelatedFocus.requestFocus() }
                                        }
                                    }
                                }
                            },
                            height = 62.mpx,
                            textSize = 21,
                            modifier = Modifier.focusRequester(suggestionsBtnFocus),
                        )
                    }
            }
            }

            if (openDrawer == 1 && seasons.isNotEmpty()) {
                // Season tabs shown ONLY when the user opens "Episodios" (compact T1, T2, ... labels).
                Row(
                    Modifier
                        .padding(top = 14.mpx)
                        .fillMaxWidth()
                        .height(46.mpx)
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
                                if (visibleEpisodes.isNotEmpty()) {
                                    scope.launch {
                                        runCatching { scrollEpisodes(0) }
                                        withFrameNanos { }
                                        runCatching { firstEpFocus.requestFocus() }
                                    }
                                    true
                                } else false
                            } else if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                                if (!runCatching { episodesBtnFocus.requestFocus() }.getOrDefault(false)) {
                                    runCatching { heroPlayFocus.requestFocus() }
                                }
                                true
                            } else false
                        }
                        .focusProperties {
                            onEnter = {
                                if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) {
                                    cancelFocusChange()
                                    if (!runCatching { activeSeasonFocus.requestFocus() }.getOrDefault(false)) {
                                        val idx = seasons.indexOf(activeSeason).coerceAtLeast(0)
                                        scope.launch {
                                            runCatching { seasonRowState.scrollToItem(idx) }
                                            withFrameNanos { }
                                            runCatching { activeSeasonFocus.requestFocus() }
                                        }
                                    }
                                }
                            }
                        }
                        .focusGroup(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val seasonAccent = app.done.dynamic.ui.theme.stageAccent.accent
                    val seasonEpCounts = remember(episodes) { episodes.groupingBy { it.seasonNumber }.eachCount() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = fx(84)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.mpx),
                    ) {
                        Text(
                            text = "Temporada",
                            style = stageText(19, 700),
                            color = StageColors.Muted,
                            maxLines = 1,
                        )
                        androidx.compose.foundation.lazy.LazyRow(
                            state = seasonRowState,
                            horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            contentPadding = PaddingValues(start = 4.mpx, end = fx(64)),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(seasons, key = { it }) { season ->
                                val isSelected = season == activeSeason
                                val epCount = seasonEpCounts[season] ?: 0
                                app.done.dynamic.ui.stage.StageSurface(
                                    onClick = {
                                        if (activeSeason != season) {
                                            vm.selectSeason(season)
                                            scope.launch { runCatching { scrollEpisodes(0) } }
                                        }
                                    },
                                    radius = 10.mpx,
                                    focusStyle = app.done.dynamic.ui.stage.StageFocus.FX,
                                    idle = Modifier,
                                    modifier = Modifier
                                        .height(42.mpx)
                                        .then(if (isSelected) Modifier.focusRequester(activeSeasonFocus) else Modifier),
                                    contentAlignment = Alignment.Center,
                                ) { focused ->
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.mpx, vertical = 4.mpx),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.mpx),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(5.mpx),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = if (season == 0) stringResource(R.string.content_season_specials) else season.toString(),
                                                style = stageText(19, if (isSelected || focused) 800 else 600),
                                                color = when {
                                                    focused -> Color.White
                                                    isSelected -> seasonAccent
                                                    else -> Color.White.copy(alpha = 0.80f)
                                                },
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "($epCount)",
                                                style = stageText(15, 600),
                                                color = if (focused) Color.White.copy(alpha = 0.72f) else StageColors.Muted,
                                                maxLines = 1,
                                            )
                                        }
                                        Box(
                                            Modifier
                                                .width(24.mpx)
                                                .height(2.5.mpx)
                                                .background(
                                                    if (isSelected) (if (focused) Color.White else seasonAccent) else Color.Transparent,
                                                    RoundedCornerShape(2.mpx),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Episodes container fills all remaining vertical space cleanly
            val epModifierFor: (Int, EpisodeEntity, Boolean) -> Modifier = { index, ep, isTopRow ->
                Modifier
                    .then(if (ep.id == lastPlayedId) Modifier.focusRequester(selFocus) else Modifier)
                    .then(if (index == 0) Modifier.focusRequester(firstEpFocus) else Modifier)
                    .then(if (ep.id == contextEpisodeId) Modifier.focusRequester(epContextFocus) else Modifier)
                    .onFocusChanged { if (it.isFocused) vm.onEpisodeFocused(ep) }
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            e.key == Key.Menu -> {
                                val watched = ep.id in completedIds
                                if (watched) vm.markEpisodeUnwatched(ep) else vm.markEpisodeWatched(ep)
                                toast.show(if (watched) "Marcado como no visto · T${ep.seasonNumber} E${ep.episodeNumber}" else "Marcado como visto · T${ep.seasonNumber} E${ep.episodeNumber}")
                                true
                            }
                            e.key == Key.DirectionUp && isTopRow -> {
                                if (!runCatching { activeSeasonFocus.requestFocus() }.getOrDefault(false)) {
                                    val idx = seasons.indexOf(activeSeason).coerceAtLeast(0)
                                    scope.launch {
                                        runCatching { seasonRowState.scrollToItem(idx) }
                                        withFrameNanos { }
                                        runCatching { activeSeasonFocus.requestFocus() }
                                    }
                                }
                                true
                            }
                            else -> false
                        }
                    }
            }
            val epArea = Modifier
                .padding(top = 8.mpx)
                .fillMaxWidth()
                .weight(1f)
            .onFocusChanged { epPaneFocused = it.hasFocus }
            .chNavPaging(
                enabled = chNavEnabled,
                upSkip = chNavUpSkip,
                downSkip = chNavDownSkip,
                isFocused = { epPaneFocused },
                lastIndex = { visibleEpisodes.lastIndex },
                currentTargetIndex = {
                    val sel = selectedEpisode
                    if (sel != null) visibleEpisodes.indexOfFirst { it.id == sel.id }
                    else if (isEpisodeGrid) epGridState.firstVisibleItemIndex else epListState.firstVisibleItemIndex
                },
                onJumpToIndex = { idx ->
                    // The target becomes the context anchor so epContextFocus binds to it, then scroll + focus.
                    val jump = visibleEpisodes.getOrNull(idx) ?: return@chNavPaging
                    contextEpisodeId = jump.id
                    vm.onEpisodeFocused(jump)
                    scope.launch {
                        runCatching { scrollEpisodes(idx) }
                        withFrameNanos { }
                        runCatching { epContextFocus.requestFocus() }
                    }
                },
            )
        val openMenu: (EpisodeEntity) -> Unit = { ep ->
            val watched = ep.id in completedIds
            if (watched) vm.markEpisodeUnwatched(ep) else vm.markEpisodeWatched(ep)
            toast.show(if (watched) "Marcado como no visto · T${ep.seasonNumber} E${ep.episodeNumber}" else "Marcado como visto · T${ep.seasonNumber} E${ep.episodeNumber}")
        }
        when {
            openDrawer == 0 -> Spacer(Modifier.weight(1f))
            openDrawer == 3 && (seriesDirectors.isNotEmpty() || seriesCast.isNotEmpty() || !seriesCountryLine.isNullOrBlank()) -> {
                val accent = app.done.dynamic.ui.theme.stageAccent.accent
                Column(
                    modifier = Modifier
                        .padding(start = fx(84), end = fx(64), top = 24.mpx)
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.mpx),
                ) {
                    if (seriesDirectors.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.mpx)) {
                            Text("DIRECCIÓN", style = stageText(14, 800), color = accent)
                            Text(
                                text = seriesDirectors.joinToString(", "),
                                style = stageText(22f, 600).copy(lineHeight = 30.mpxSp),
                                color = StageColors.Text,
                            )
                        }
                    }
                    if (seriesCast.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.mpx)) {
                            Text("REPARTO", style = stageText(14, 800), color = accent)
                            Text(
                                text = seriesCast.joinToString("  ·  "),
                                style = stageText(21f, 500).copy(lineHeight = 30.mpxSp),
                                color = StageColors.Text,
                            )
                        }
                    }
                    if (!seriesCountryLine.isNullOrBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.mpx)) {
                            Text("PAÍS", style = stageText(14, 800), color = accent)
                            Text(
                                text = seriesCountryLine,
                                style = stageText(21f, 500).copy(lineHeight = 30.mpxSp),
                                color = StageColors.Text,
                            )
                        }
                    }
                }
            }
            openDrawer == 2 && relatedShows.isNotEmpty() -> {
                val relDensity = LocalDensity.current
                val relBringSpec = remember(relDensity, screenW) {
                    val beforePx = with(relDensity) { fx(84).toPx() }
                    val afterPx = with(relDensity) { 48.mpx.toPx() }
                    object : BringIntoViewSpec {
                        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                            val leading = offset - beforePx
                            val trailing = offset + size - (containerSize - afterPx)
                            return when {
                                leading >= 0f && trailing <= 0f -> 0f
                                leading < 0f || size > containerSize - beforePx - afterPx -> leading
                                else -> trailing
                            }
                        }
                    }
                }
                Column(Modifier.padding(top = 18.mpx).fillMaxWidth().weight(1f)) {
                    Text(
                        text = "Sugerencias",
                        style = stageText(26, 800),
                        color = StageColors.Text,
                        modifier = Modifier.padding(start = fx(84), bottom = 6.mpx),
                    )
                    CompositionLocalProvider(LocalBringIntoViewSpec provides relBringSpec) {
                        androidx.compose.foundation.lazy.LazyRow(
                            state = relatedRowState,
                            horizontalArrangement = Arrangement.spacedBy(12.mpx),
                            contentPadding = PaddingValues(start = fx(84), end = fx(64), top = 12.mpx, bottom = 18.mpx),
                            modifier = Modifier.fillMaxWidth().weight(1f).onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                                    if (!runCatching { suggestionsBtnFocus.requestFocus() }.getOrDefault(false)) {
                                        runCatching { heroPlayFocus.requestFocus() }
                                    }
                                    true
                                } else false
                            },
                        ) {
                            itemsIndexed(relatedShows, key = { _, s -> s.id }) { idx, rel ->
                                StagePoster(
                                    title = rel.name,
                                    rating = rel.rating?.takeIf { it > 0.0 }?.let(::vodRating),
                                    width = 186.mpx,
                                    height = 279.mpx,
                                    watched = rel.id in completedSeriesIds,
                                    favorite = rel.id in favoriteIds,
                                    onClick = {
                                        runCatching { heroPlayFocus.requestFocus() }
                                        openDrawer = 0
                                        vm.openSeries(rel, pushToBackStack = true)
                                    },
                                    modifier = if (idx == 0) Modifier.focusRequester(firstRelatedFocus) else Modifier,
                                ) {
                                    VodPosterArt(rel.posterUrl, DOneIcon.SERIES)
                                }
                            }
                        }
                    }
                }
            }
            openDrawer == 1 && loading && episodes.isEmpty() -> Box(epArea, contentAlignment = Alignment.Center) { DOneSpinner(sizeDp = 48) }
            episodes.isEmpty() -> Box(epArea, contentAlignment = Alignment.Center) {
                val failure = episodesFailure
                Text(
                    if (failure != null) stringResource(R.string.content_episodes_load_failed, failure)
                    else stringResource(R.string.content_no_episodes),
                    style = stageText(20, 500), color = StageColors.Muted,
                )
            }
            episodeHorizontalCarousel -> {
                val carDensity = LocalDensity.current
                val carBringSpec = remember(carDensity, screenW) {
                    val beforePx = with(carDensity) { fx(84).toPx() }
                    val afterPx = with(carDensity) { 128.mpx.toPx() }
                    object : BringIntoViewSpec {
                        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                            val leading = offset - beforePx
                            val trailing = offset + size - (containerSize - afterPx)
                            return when {
                                leading >= 0f && trailing <= 0f -> 0f
                                leading < 0f || size > containerSize - beforePx - afterPx -> leading
                                else -> trailing
                            }
                        }
                    }
                }
                val epPreloadCtx = coil3.compose.LocalPlatformContext.current
                LaunchedEffect(activeSeason, visibleEpisodes, seasonMeta) {
                    if (visibleEpisodes.isEmpty()) return@LaunchedEffect
                    val loader = coil3.SingletonImageLoader.get(epPreloadCtx)
                    visibleEpisodes.take(12).forEach { ep ->
                        val u = episodeStillUrl(ep, seasonMeta[ep.id], series, "w300")?.takeIf { it.isNotBlank() } ?: return@forEach
                        loader.enqueue(
                            coil3.request.ImageRequest.Builder(epPreloadCtx)
                                .data(u)
                                .size(320, 180)
                                .precision(coil3.size.Precision.INEXACT)
                                .memoryCacheKey("ep_hw_320_$u")
                                .allowHardware(true)
                                .build(),
                        )
                    }
                }
                CompositionLocalProvider(LocalBringIntoViewSpec provides carBringSpec) {
                    androidx.compose.foundation.lazy.LazyRow(
                        state = epCarouselState,
                        horizontalArrangement = Arrangement.spacedBy(24.mpx),
                        contentPadding = PaddingValues(start = fx(84), end = 128.mpx, top = 16.mpx, bottom = 18.mpx),
                        modifier = epArea,
                    ) {
                        itemsIndexed(visibleEpisodes, key = { _, ep -> ep.id }) { index, ep ->
                            val meta = seasonMeta[ep.id]
                            val completed = ep.id in completedIds
                            val prog = episodeProgress[ep.id]
                            val title = epName(ep, meta)
                            val epPlot = if (metadataMode.tmdbWins) meta?.overview ?: ep.plot else ep.plot?.takeIf { it.isNotBlank() } ?: meta?.overview
                            val aired = rememberAirDateLabel(ep, meta)
                            StageEpisode(
                                title = title,
                                line = null,
                                styledLine = episodeStyledLine(aired, durationSecs(ep), secondsLeft(ep), watched = false),
                                plot = epPlot,
                                number = localizedInteger(ep.episodeNumber, grouping = false),
                                watched = completed,
                                progress = prog?.takeIf { it.durationMs > 0 }?.let { (it.positionMs.toFloat() / it.durationMs).coerceIn(0f, 1f) },
                                onClick = { startEpisode(ep) },
                                onLongClick = { openMenu(ep) },
                                width = 380.mpx,
                                height = 214.mpx,
                                modifier = epModifierFor(index, ep, true),
                            ) { filter -> EpisodeStill(episodeStillUrl(ep, meta, series, "w300"), filter) }
                        }
                    }
                }
            }
            isEpisodeGrid -> {
                // 336 × 189 stills 26 apart, 5 across at 1920; a wider screen gains columns.
                val rowW = screenW - fx(84) - fx(52)
                val columns = ((rowW + 26.mpx) / 362.mpx).toInt().coerceAtLeast(1)
                val tileW = (rowW - 26.mpx * (columns - 1)) / columns
                CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                    LazyVerticalGrid(
                        state = epGridState,
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(26.mpx),
                        verticalArrangement = Arrangement.spacedBy(33.mpx),
                        contentPadding = PaddingValues(start = fx(84), end = fx(52), top = 24.mpx, bottom = 40.mpx),
                        modifier = epArea,
                    ) {
                        gridItemsIndexed(visibleEpisodes, key = { _, ep -> ep.id }) { index, ep ->
                            val meta = seasonMeta[ep.id]
                            val completed = ep.id in completedIds
                            val prog = episodeProgress[ep.id]
                            val title = epName(ep, meta)
                            val epPlot = if (metadataMode.tmdbWins) meta?.overview ?: ep.plot else ep.plot?.takeIf { it.isNotBlank() } ?: meta?.overview
                            val aired = rememberAirDateLabel(ep, meta)
                            StageEpisode(
                                title = title,
                                line = null,
                                styledLine = episodeStyledLine(aired, durationSecs(ep), secondsLeft(ep), watched = false),
                                plot = epPlot,
                                number = localizedInteger(ep.episodeNumber, grouping = false),
                                watched = completed,
                                progress = prog?.takeIf { it.durationMs > 0 }?.let { (it.positionMs.toFloat() / it.durationMs).coerceIn(0f, 1f) },
                                onClick = { startEpisode(ep) },
                                onLongClick = { openMenu(ep) },
                                width = tileW, height = tileW * (189f / 336f),
                                modifier = epModifierFor(index, ep, index < columns),
                            ) { filter -> EpisodeStill(episodeStillUrl(ep, meta, series, "w300"), filter) }
                        }
                    }
                }
            }
            else -> {
                // `.dl` rows 1790 × 138, 12 apart, the still 224 × 126.
                CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                    LazyColumn(
                        state = epListState,
                        verticalArrangement = Arrangement.spacedBy(12.mpx),
                        contentPadding = PaddingValues(start = fx(68), end = fx(62), top = 20.mpx, bottom = 40.mpx),
                        modifier = epArea,
                    ) {
                        itemsIndexed(visibleEpisodes, key = { _, ep -> ep.id }) { index, ep ->
                            val meta = seasonMeta[ep.id]
                            val completed = ep.id in completedIds
                            val prog = episodeProgress[ep.id]
                            val title = epName(ep, meta)
                            val plot = if (metadataMode.tmdbWins) meta?.overview ?: ep.plot else ep.plot?.takeIf { it.isNotBlank() } ?: meta?.overview
                            StageRow(
                                onClick = { startEpisode(ep) },
                                onLongClick = { openMenu(ep) },
                                height = 138.mpx, horizontalPadding = 22.mpx, gap = 24.mpx, radius = 24.mpx,
                                modifier = epModifierFor(index, ep, index == 0).fillMaxWidth(),
                            ) { focused ->
                                Box(Modifier.size(224.mpx, 126.mpx).clip(RoundedCornerShape(14.mpx))) {
                                    EpisodeStill(episodeStillUrl(ep, meta, series, "w300"), null)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.content_episode_numbered, localizedInteger(ep.episodeNumber, grouping = false), title),
                                        style = stageText(24, 700), color = if (focused) StageColors.FxText else StageColors.Text,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        episodeStyledLine(rememberAirDateLabel(ep, meta), durationSecs(ep), null, watched = completed),
                                        style = stageText(17, 400), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.mpx),
                                    )
                                    plot?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            it, style = stageText(16, 400), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 6.mpx),
                                        )
                                    }
                                }
                                Box(Modifier.width(300.mpx)) {
                                    val fraction = if (completed) 1f else prog?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs }
                                    if (fraction != null && fraction > 0f) StageProgress(fraction, Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    trailerVideoKey?.let { key -> TrailerPlayerScreen(videoKey = key, title = series.name, onExit = { trailerVideoKey = null }) }

    resumePrompt?.let { (ep, pos) ->
        ResumeDialog(
            positionMs = pos,
            onResume = { resumePrompt = null; vm.playEpisode(ep, pos); goFullscreen() },
            onStartOver = { resumePrompt = null; vm.playEpisode(ep, 0); goFullscreen() },
            onDismiss = { resumePrompt = null },
        )
    }

    InAppToast(toast)
}

/**
 * The day an episode first aired, ready to render, or null when nothing knows it. Asked for by a
 * user whose series run to thousands of episodes, where the titles are near-identical and the
 * number stops being a landmark long before episode nine hundred.
 */
@Composable
private fun rememberAirDateLabel(
    episode: EpisodeEntity,
    meta: app.done.dynamic.core.database.entity.MetadataCacheEntity?,
): String? {
    val format = rememberAirDateFormatter()
    val ms = app.done.dynamic.core.content.AirDate.of(episode.airDateMs, meta?.airDate)
    return ms?.let(format)
}

/**
 * What the hero and the details card show for [series], with the source mode's precedence: provider first,
 * TMDB filling the gaps — flipped when the source mode is TMDB-only. A show has no runtime of its own.
 */
internal fun seriesTitleInfo(
    series: app.done.dynamic.core.database.entity.SeriesEntity,
    meta: app.done.dynamic.core.database.entity.MetadataCacheEntity?,
    tmdbWins: Boolean,
): VodTitleInfo {
    val otv = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", series.name)
    val providerPlot = series.plot?.takeIf { it.isNotBlank() }
    val providerPoster = series.posterUrl?.takeIf { it.isNotBlank() }
    val tmdbPoster = app.done.dynamic.core.metadata.MetadataImages.poster(meta?.posterPath)
    val otvBg = otv?.backdropUrl?.takeIf { it.isNotBlank() } ?: otv?.bgUrl?.takeIf { it.isNotBlank() }
    val mergedGenres = jsonStringList(meta?.genresJson).ifEmpty { otv?.genre.orEmpty() }
        .filterNot { g -> val s = g.trim().uppercase(); s.matches(Regex("^\\+?\\d{1,2}\\+?$")) || s == "ATP" }
    return VodTitleInfo(
        title = series.name,
        logoUrl = otv?.titleLogoUrl?.takeIf { it.isNotBlank() } ?: app.done.dynamic.core.metadata.MetadataImages.logo(meta?.logoPath),
        backdropUrl = otvBg
            ?: app.done.dynamic.core.metadata.MetadataImages.backdrop(meta?.backdropPath, size = "w780")
            ?: series.backdropUrl?.takeIf { it.isNotBlank() },
        posterUrl = if (tmdbWins) tmdbPoster ?: providerPoster else providerPoster ?: tmdbPoster,
        year = if (tmdbWins) meta?.year ?: series.year else series.year ?: meta?.year,
        genres = mergedGenres,
        runtimeSecs = null,
        rating = if (tmdbWins) meta?.rating?.takeIf { it > 0 } ?: series.rating?.takeIf { it > 0 }
            else series.rating?.takeIf { it > 0 } ?: meta?.rating?.takeIf { it > 0 },
        tags = cinematicQualityBadges(series.qualityRank, series.advertisedCapabilities),
        plot = if (tmdbWins) meta?.overview ?: providerPlot else providerPlot ?: meta?.overview,
        cast = app.done.dynamic.core.metadata.MetadataCast.parse(meta?.castJson),
    )
}


/**
 * The series page's backdrop: 1400 × 700 at the top right, dissolving into the page on its left (34%)
 * and bottom (38%), under a left wash (80% → 30% at 34% → 0 at 60%) and a bottom one (90% → 0 at 40%).
 */
@Composable
private fun EpisodesBackdrop(url: String?, modifier: Modifier = Modifier) {
    val wash = StageColors.Wash
    Box(modifier.fillMaxWidth(0.60f).aspectRatio(16f / 9f)) {
        if (!url.isNullOrBlank()) {
            val epBgCtx = coil3.compose.LocalPlatformContext.current
            val epBgReq = remember(url, epBgCtx) {
                coil3.request.ImageRequest.Builder(epBgCtx)
                    .data(url)
                    .size(640, 360)
                    .scale(coil3.size.Scale.FIT)
                    .precision(coil3.size.Precision.INEXACT)
                    .memoryCacheKey("bg_hw_640_$url")
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = epBgReq,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                alpha = 0.90f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().gradientWash(
                vertical = false,
                0.00f to wash,
                0.24f to wash.copy(alpha = 0.68f),
                0.56f to Color.Transparent,
                1.00f to Color.Transparent,
            ),
        )
        Box(
            Modifier.fillMaxSize().gradientWash(
                vertical = true,
                0.00f to Color.Transparent,
                0.82f to Color.Transparent,
                0.94f to wash.copy(alpha = 0.65f),
                1.00f to wash,
            ),
        )
    }
}

/**
 * An episode's picture: TMDB's still, else the provider's own picture of the episode, else the show's
 * backdrop (16:9 like the still), else its poster. The show's art only stands in for a missing still.
 */
private fun episodeStillUrl(
    ep: EpisodeEntity,
    meta: app.done.dynamic.core.database.entity.MetadataCacheEntity?,
    series: SeriesEntity,
    size: String,
): String? = ep.imageUrl?.takeIf { it.isNotBlank() }
    ?: app.done.dynamic.core.parser.OtvMetadataStore.findByStreamUrl(ep.streamUrl)?.backdropUrl?.takeIf { it.isNotBlank() }
    ?: app.done.dynamic.core.metadata.MetadataImages.backdrop(meta?.backdropPath, size = size)
    ?: series.backdropUrl?.takeIf { it.isNotBlank() }
    ?: series.posterUrl?.takeIf { it.isNotBlank() }

@Composable
private fun EpisodeStill(url: String?, filter: androidx.compose.ui.graphics.ColorFilter?) {
    Box(Modifier.fillMaxSize().background(StageColors.Ink.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
        if (!url.isNullOrBlank()) {
            val stCtx = coil3.compose.LocalPlatformContext.current
            val stReq = remember(url, stCtx) {
                coil3.request.ImageRequest.Builder(stCtx)
                    .data(url)
                    .size(320, 180)
                    .precision(coil3.size.Precision.INEXACT)
                    .memoryCacheKey("ep_hw_320_$url")
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(model = stReq, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = filter, modifier = Modifier.fillMaxSize())
        } else {
            DOneIcon(DOneIcon.SERIES, StageColors.Dim, Modifier.size(40.mpx))
        }
    }
}

/**
 * Episode metadata line with duration & time-left highlighted in crisp white (weight 700),
 * while air date, separator dots and watched label stay muted so the episode title stays primary.
 */
@Composable
private fun episodeStyledLine(
    aired: String?,
    durationSecs: Int?,
    secondsLeft: Int?,
    watched: Boolean,
): androidx.compose.ui.text.AnnotatedString {
    val durText = durationSecs?.let { vodRuntime(it) }
    val leftText = secondsLeft?.let { stringResource(R.string.home_time_left, vodRuntime(it)) }
    val watchedText = if (watched) stringResource(R.string.content_episode_watched) else null
    val parts = listOfNotNull(
        aired?.let { it to false },
        durText?.let { it to true },
        leftText?.let { it to true },
        watchedText?.let { it to false },
    )
    val timeStyle = androidx.compose.ui.text.SpanStyle(
        color = StageColors.Text,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
    )
    return androidx.compose.ui.text.buildAnnotatedString {
        parts.forEachIndexed { idx, (text, isTime) ->
            if (idx > 0) append(" · ")
            if (isTime) {
                pushStyle(timeStyle)
                append(text)
                pop()
            } else {
                append(text)
            }
        }
    }
}
