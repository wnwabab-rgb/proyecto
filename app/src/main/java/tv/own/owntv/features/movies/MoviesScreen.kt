@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package tv.own.owntv.features.movies

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import tv.own.owntv.ui.components.onDpadLeft
import tv.own.owntv.features.categorylock.focusListAfterSheet
import tv.own.owntv.features.live.LiveCategories
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.core.live.hasFixedOrder
import tv.own.owntv.features.live.edgeScrollSpec
import tv.own.owntv.features.shell.components.VodCinematicBackdrop
import tv.own.owntv.features.shell.components.VodDetailsCard
import tv.own.owntv.features.shell.components.VodGroupDetails
import tv.own.owntv.features.shell.components.VodGroupLibrary
import tv.own.owntv.features.shell.components.VodGroupOrganise
import tv.own.owntv.features.shell.components.VodGroupWatch
import tv.own.owntv.features.shell.components.VodHeader
import tv.own.owntv.features.shell.components.VodHero
import tv.own.owntv.features.shell.components.VodListRow
import tv.own.owntv.features.shell.components.VodOptionsMenu
import tv.own.owntv.features.shell.components.VodPosterArt
import tv.own.owntv.features.shell.components.VodSortMenu
import tv.own.owntv.features.shell.components.VodSortTool
import tv.own.owntv.features.shell.components.VodFixedSortTool
import tv.own.owntv.features.shell.components.VodStepper
import tv.own.owntv.features.shell.components.VodTitleInfo
import tv.own.owntv.features.shell.components.cinematicQualityBadges
import tv.own.owntv.features.shell.components.vodCategoryEntries
import tv.own.owntv.features.shell.components.vodCount
import tv.own.owntv.features.shell.components.vodLine
import tv.own.owntv.features.shell.components.vodRating
import tv.own.owntv.features.shell.components.vodSortLabel
import tv.own.owntv.ui.stage.StageKeyHints
import tv.own.owntv.ui.stage.StagePoster
import tv.own.owntv.ui.stage.StageSearchField
import tv.own.owntv.ui.stage.StageSegmented
import tv.own.owntv.ui.stage.StageTool
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.mpxSp
import tv.own.owntv.ui.theme.stageText
import tv.own.owntv.ui.theme.StageColors
import coil3.compose.AsyncImage
import androidx.tv.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import tv.own.owntv.ui.theme.stageAccent
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import tv.own.owntv.features.live.LiveRailItem
import tv.own.owntv.features.live.displayLabel
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.R
import tv.own.owntv.core.customize.CustomizeKeys
import tv.own.owntv.core.database.entity.ContentOrderEntity
import tv.own.owntv.core.database.entity.MovieEntity
import tv.own.owntv.features.customize.MoveToCategoryDialog
import tv.own.owntv.ui.components.TextInputDialog
import tv.own.owntv.core.settings.PanelSection
import tv.own.owntv.features.settings.data.computePanelWidths
import tv.own.owntv.core.settings.SettingsRepository
import tv.own.owntv.features.settings.rememberPanelShares
import tv.own.owntv.features.shell.components.RailCategoryMenu
import tv.own.owntv.features.shell.components.MediaDetailsScreen
import tv.own.owntv.ui.components.MoveOrderOverlay
import tv.own.owntv.ui.components.InAppToast
import tv.own.owntv.ui.components.rememberInAppToast
import tv.own.owntv.core.model.ContentMenu
import tv.own.owntv.ui.components.MenuAction
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.ResumeDialog
import tv.own.owntv.ui.components.SetTmdbNameDialog
import tv.own.owntv.ui.components.TrailerPlayerScreen
import tv.own.owntv.ui.components.chNavPaging
import tv.own.owntv.ui.components.gridFocusTarget
import tv.own.owntv.ui.components.trapDownRightFocusExit
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import tv.own.owntv.ui.format.localizedInteger
import tv.own.owntv.core.live.LiveKey
import tv.own.owntv.ui.theme.gradientWash

@Composable
fun MoviesScreen(
    onFullscreen: () -> Unit,
    onChildFocused: () -> Unit,
    modifier: Modifier = Modifier,
    restoreFocus: Boolean = false,
    onRestored: () -> Unit = {},
    /**
     * Pins the grid to one folder and takes the category rail away — how More → Favourites and
     * More → History show films without a second copy of this grid existing.
     */
    lockedKey: LiveKey? = null,
    /** Hands the shell this screen's way in from the rail (Separate: the open category; Cinematic: the title). */
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    onFocusHeader: (() -> Unit)? = null,
    onHeaderVisibleChange: (Boolean) -> Unit = {},
) {
    val vm: MovieViewModel = koinViewModel()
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
    val alreadyDownloadedMessage = stringResource(R.string.content_already_downloaded)
    val refetchingTmdbMessage = stringResource(R.string.content_refetching_tmdb)
    val researchingTmdbMessage = stringResource(R.string.content_researching_tmdb)
    val railItems by vm.railItems.collectAsStateWithLifecycle()
    val selectedKey by vm.selectedKey.collectAsStateWithLifecycle()
    val count by vm.count.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val sortMode by vm.sortMode.collectAsStateWithLifecycle()
    val storedViewMode by vm.viewMode.collectAsStateWithLifecycle()
    val selectedMovie by vm.selectedMovie.collectAsStateWithLifecycle()
    val openedMovie by vm.openedMovie.collectAsStateWithLifecycle()
    val catalogFilter by vm.catalogFilter.collectAsStateWithLifecycle()
    var genreFilterOpen by remember { mutableStateOf(false) }
    var yearFilterOpen by remember { mutableStateOf(false) }
    val selectedMovieMeta by vm.selectedMovieMeta.collectAsStateWithLifecycle()
    val metadataMode by vm.metadataMode.collectAsStateWithLifecycle()
    val moveState by vm.moveState.collectAsStateWithLifecycle()
    val categoryMoveState by vm.categoryMoveState.collectAsStateWithLifecycle()
    var contextMovie by remember { mutableStateOf<MovieEntity?>(null) }
    var contextCategory by remember { mutableStateOf<LiveRailItem?>(null) }
    // The rail row a category menu was opened from, kept after the menu closes so the cursor can go
    // back to that exact row. Held as a key, not an index: a Move changes the row's position.
    var contextCategoryKey by remember { mutableStateOf<LiveKey?>(null) }
    var railFocusRow by remember { mutableStateOf<Int?>(null) }
    val railFocus = remember { FocusRequester() }
    // The movie the "Move to category…" flow is moving, with the origin captured at
    // menu-open time (the rail can't change under the modal, but capturing is still safer).
    var moveItem by remember { mutableStateOf<MovieEntity?>(null) }
    var moveOriginKey by remember { mutableStateOf<String?>(null) }
    var moveOriginName by remember { mutableStateOf<String?>(null) }
    var creatingCategory by remember { mutableStateOf(false) }
    // Fullscreen TMDB details window; null = closed.
    var detailsMovie by remember { mutableStateOf<MovieEntity?>(null) }
    // "Set TMDB name" dialog target; null = closed.
    var setTmdbNameMovie by remember { mutableStateOf<MovieEntity?>(null) }
    // In-app trailer playback; non-null = fullscreen player open with this YouTube key.
    var trailerVideoKey by remember { mutableStateOf<String?>(null) }
    var trailerTitle by remember { mutableStateOf<String?>(null) }
    // Downloaded subtitles for the movie whose context menu is open; drives the
    // "Delete subtitles" action + its popup. Reloaded on menu open and after each delete.
    var contextMovieSubs by remember { mutableStateOf<List<tv.own.owntv.core.database.dao.LinkedSubtitle>>(emptyList()) }
    var showDeleteSubs by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val toast = rememberInAppToast()
    // Id + list position of the movie the context menu was opened on. The id re-focuses the same item
    // when it survives (Favourite/Download/Cancel); when the item is REMOVED (Remove from history, or
    // un-Favourite while on the Favorites category), it's gone from the paged list, so we re-focus the
    // nearest surviving neighbour by position instead of escaping to the category rail.
    var contextMovieId by remember { mutableStateOf<Long?>(null) }
    var contextMovieIndex by remember { mutableStateOf(-1) }
    val contextFocus = remember { FocusRequester() }
    val selectedProgress by vm.selectedProgress.collectAsStateWithLifecycle()
    val movieProgress by vm.movieProgress.collectAsStateWithLifecycle()
    val downloadStates by vm.downloadStates.collectAsStateWithLifecycle()
    val movies = vm.movies.collectAsLazyPagingItems()
    val resumeMode by vm.resumeMode.collectAsStateWithLifecycle()
    // Global external-player toggle: never mount the fullscreen in-app player (it spins up mpv)
    // when playback is handed to an external app.
    val externalPlayerOn by vm.externalPlayerOn.collectAsStateWithLifecycle()
    val goFullscreen: () -> Unit = { if (!externalPlayerOn) onFullscreen() }

    val selectedIndex = railItems.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val selectedItem = railItems.getOrNull(selectedIndex)
    val selectedLabel = selectedItem?.displayLabel(R.string.content_category_all_movies) ?: stringResource(R.string.content_category_all_movies)

    // Resume flow: AUTO continues silently, ASK prompts (≥10s saved), NEVER starts from zero.
    val scope = rememberCoroutineScope()
    var resumePrompt by remember { mutableStateOf<Pair<MovieEntity, Long>?>(null) }
    val startMovie: (MovieEntity) -> Unit = { m ->
        scope.launch {
            val pos = vm.savedPositionMs(m)
            when {
                resumeMode == SettingsRepository.ResumeMode.ASK && pos >= 10_000 -> resumePrompt = m to pos
                resumeMode == SettingsRepository.ResumeMode.AUTO && pos > 0 -> { vm.play(m, pos); goFullscreen() }
                else -> { vm.play(m, 0); goFullscreen() }
            }
        }
    }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val selFocus = remember { FocusRequester() }
    val firstItemFocus = remember { FocusRequester() }
    val detailPlayFocus = remember { FocusRequester() }
    // Right from the rail on an empty list: the list's search box, so a search with no results can be cleared.
    val listSearchFocus = remember { FocusRequester() }

    // CH+- key paging: shared settings + hoisted rail state. gridPaneFocused/railPaneFocused let
    // chNavPaging consume the keys only for whichever pane is focused.
    val settingsVm: tv.own.owntv.features.settings.SettingsViewModel = koinViewModel()
    val vodLayout by settingsVm.vodLayout.collectAsStateWithLifecycle()
    // Cinematic is the browse section's; More → Favourites / History pin the plain Separate list.
    val cinematic = vodLayout == SettingsRepository.VodLayout.CINEMATIC && lockedKey == null
    val cinematicDetailsPct by settingsVm.cinematicDetailsHeight(PanelSection.MOVIES).collectAsStateWithLifecycle()
    // Cinematic is grid-only: the List rows have nowhere to put a full-bleed backdrop. The stored
    // choice is deliberately not rewritten, so switching back to Separate restores the user's List.
    val viewMode = if (cinematic) SettingsRepository.VodViewMode.GRID else storedViewMode
    val chNavEnabled by settingsVm.chNavEnabled.collectAsStateWithLifecycle()
    val chNavUpSkip by settingsVm.chNavUpSkip.collectAsStateWithLifecycle()
    val chNavDownSkip by settingsVm.chNavDownSkip.collectAsStateWithLifecycle()
    val rememberMovies by settingsVm.rememberLastMovies.collectAsStateWithLifecycle()

    // "Remember last item per category": ON → each category keeps its own scroll position (per-category
    // grid + list states, so view-mode toggles also keep their offsets). OFF → reset the shared grid/list
    // states to the top whenever the category changes (fixes the cross-category scroll-leak bug).
    val perCategoryGrid = remember { mutableStateMapOf<LiveKey, LazyGridState>() }
    val perCategoryList = remember { mutableStateMapOf<LiveKey, LazyListState>() }
    val perCategoryMovieIds = remember { mutableStateMapOf<LiveKey, Long>() }
    // NOTE: plain constructors, not remember*State() — these are created lazily inside getOrPut, so a
    // @Composable/rememberSaveable call here would register slots conditionally and corrupt the slot table.
    val effectiveGridState = if (rememberMovies) perCategoryGrid.getOrPut(selectedKey) { LazyGridState() } else gridState
    val effectiveListState = if (rememberMovies) perCategoryList.getOrPut(selectedKey) { LazyListState() } else listState
    val movieAtTop by remember(effectiveGridState, effectiveListState, viewMode, openedMovie) {
        androidx.compose.runtime.derivedStateOf {
            if (openedMovie != null) false
            else if (viewMode == SettingsRepository.VodViewMode.LIST) effectiveListState.firstVisibleItemIndex == 0 && effectiveListState.firstVisibleItemScrollOffset < 40
            else effectiveGridState.firstVisibleItemIndex == 0 && effectiveGridState.firstVisibleItemScrollOffset < 40
        }
    }
    LaunchedEffect(movieAtTop) { onHeaderVisibleChange(movieAtTop) }
    LaunchedEffect(selectedKey, rememberMovies) {
        if (!rememberMovies) { runCatching { gridState.scrollToItem(0) }; runCatching { listState.scrollToItem(0) } }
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
    val catListState = rememberLazyListState()
    var gridPaneFocused by remember { mutableStateOf(false) }
    var railPaneFocused by remember { mutableStateOf(false) }
    // Tiles the provider gave no artwork for: ask for the TMDB poster already cached from an earlier
    // focus, so the placeholder is only shown when nothing at all is known. peek() reads the loaded
    // page without triggering a fetch.
    val cachedPosters by vm.cachedPosters.collectAsStateWithLifecycle()
    LaunchedEffect(effectiveGridState, effectiveListState, viewMode, movies) {
        val grid = !usesList
        snapshotFlow {
            val info = if (grid) effectiveGridState.layoutInfo.visibleItemsInfo.map { it.index }
            else effectiveListState.layoutInfo.visibleItemsInfo.map { it.index }
            info.filter { it < movies.itemCount }
                .mapNotNull { movies.peek(it) }
                .filter { it.posterUrl.isNullOrBlank() }
        }.distinctUntilChanged().collect { vm.onPosterlessVisible(it) }
    }
    // Returning from the player: scroll to and focus the movie you just played (waits for the grid to load).
    LaunchedEffect(restoreFocus, movies.itemCount) {
        if (!restoreFocus || movies.itemCount == 0) return@LaunchedEffect
        val sel = selectedMovie
        val idx = if (sel != null) movies.itemSnapshotList.items.indexOfFirst { it.id == sel.id } else -1
        if (idx >= 0) {
            // Scroll whichever layout is on screen: scrolling only the grid state left LIST view
            // unscrolled, so a movie further down was never composed and focus fell to the category rail
            // instead of the film just played. Same defect as the Series back-from-show restore.
            scrollToIndex(idx)
            delay(60)
            runCatching { selFocus.requestFocus() }
        }
        onRestored()
    }
    // Search's "Go to movie": the same as Live TV's — scroll to where the movie sits, find its title by
    // id and focus it, re-asserting while the old category's titles may still be showing.
    val reveal by vm.reveal.collectAsStateWithLifecycle()
    LaunchedEffect(reveal, selectedKey) {
        val r = reveal ?: return@LaunchedEffect
        if (selectedKey != r.key) return@LaunchedEffect
        if (rememberMovies) perCategoryMovieIds[selectedKey] = r.id
        var found = false
        for (attempt in 0 until 50) {
            if (movies.itemCount > 0) {
                val idx = movies.itemSnapshotList.indexOfFirst { it?.id == r.id }
                if (idx >= 0) {
                    if (!gridPaneFocused) scrollToIndex(idx)
                    withFrameNanos { }
                    if (runCatching { selFocus.requestFocus() }.getOrDefault(false)) found = true
                    if (found && attempt >= 8) break
                } else {
                    scrollToIndex(r.position.coerceAtMost(movies.itemCount - 1))
                }
            }
            delay(100)
        }
        if (!found) runCatching { firstItemFocus.requestFocus() }
        vm.revealDone()
    }
    // Closing the long-press context menu must return focus inside this pane, never the category rail.
    //   - Item still present (Favourite toggle / Download / Cancel): re-focus the same item by id.
    //   - Item removed (Remove from history, or un-Favourite on the Favorites category): the paged
    //     list no longer contains it, so focus the NEAREST surviving neighbour by position (the item
    //     that slid into the removed slot, else the new last item, else first item). Only if the whole
    //     category is now empty do we let focus leave (there's nothing here to land on).
    LaunchedEffect(contextMovie, moveItem, creatingCategory, moveState) {
        if (contextMovie != null) return@LaunchedEffect
        // Opening the TMDB Details window or the Set TMDB name dialog closes the menu; don't yank focus
        // back to the grid — they need it (and trap it). The grid is refocused when they close (see below).
        if (detailsMovie != null) return@LaunchedEffect
        if (setTmdbNameMovie != null) return@LaunchedEffect
        if (trailerVideoKey != null) return@LaunchedEffect
        // The context menu closes before MoveToCategoryDialog (and its nested name prompt) opens, and
        // the reorder overlay owns focus while it is up. Do not focus the grid behind any of them;
        // this effect re-runs when the whole flow closes and restores the row below.
        if (moveItem != null || creatingCategory || moveState != null) return@LaunchedEffect

        val targetId = contextMovieId
        if (targetId == null) { contextMovieIndex = -1; return@LaunchedEffect }
        val items = movies.itemSnapshotList.items
        val idx = items.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            // Item survived — re-focus it directly.
            scrollToIndex(idx)
            withFrameNanos { }
            runCatching { contextFocus.requestFocus() }
        } else {
            // Item was removed. Wait for the paged list to settle, then land on the nearest survivor.
            withFrameNanos { }
            val settled = movies.itemSnapshotList.items.filterNotNull()
            if (settled.isEmpty()) {
                runCatching { firstItemFocus.requestFocus() } // nothing left; firstItemFocus attaches to the next item that loads
            } else {
                val neighbor = settled.getOrNull(contextMovieIndex.coerceAtLeast(0)) ?: settled.last()
                val neighborIdx = items.indexOfFirst { it.id == neighbor.id }.coerceAtLeast(0)
                scrollToIndex(neighborIdx)
                // selFocus is bound to selectedMovie; reuse the generic firstItemFocus path only if that
                // fails. Here we re-purpose contextFocus by re-binding it: re-request after a frame so the
                // neighbour row (now at contextMovieIndex) receives focus.
                contextMovieId = neighbor.id
                withFrameNanos { }
                runCatching { contextFocus.requestFocus() }
            }
        }
        contextMovieIndex = -1
    }

    // The title the cursor was on: after a long-press it carries contextFocus instead of selFocus
    // (gridFocusTarget prefers it), so both are tried before the first title (fix playbook 6).
    fun focusCurrentTitle(): Boolean {
        if (runCatching { selFocus.requestFocus() }.getOrDefault(false)) return true
        if (runCatching { contextFocus.requestFocus() }.getOrDefault(false)) return true
        if (runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) return true
        if (runCatching { listSearchFocus.requestFocus() }.getOrDefault(false)) return true
        return runCatching { sortFocus.requestFocus() }.getOrDefault(false)
    }
    // From the categories to the titles: the remembered movie, else the first; a locked one's Enter PIN button; else the search field.
    fun focusTitles(resetToFirst: Boolean = false) {
        val targetId = if (resetToFirst) null else if (rememberMovies) perCategoryMovieIds[selectedKey] else null
        scope.launch {
            if (movies.itemCount > 0) {
                val targetIdx = targetId?.let { id -> movies.itemSnapshotList.items.indexOfFirst { it.id == id }.takeIf { it >= 0 } } ?: 0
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
    val movieDetailOpen = openedMovie != null
    var lastOpenedMovieId by remember { mutableStateOf<Long?>(null) }
    var lastOpenedMovieIndex by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    LaunchedEffect(openedMovie?.id) {
        val cur = openedMovie
        if (cur != null) {
            lastOpenedMovieId = cur.id
            vm.onMovieFocused(cur)
        } else if (lastOpenedMovieId != null) {
            val restoreId = lastOpenedMovieId
            val savedIdx = lastOpenedMovieIndex
            lastOpenedMovieId = null
            lastOpenedMovieIndex = -1
            // Wait for MovieDetailOverlay to unmount, then restore focus directly on the exact poster
            // WITHOUT yanking the scroll position when it is already visible on screen!
            withFrameNanos { }
            val idx = movies.itemSnapshotList.indexOfFirst { it?.id == restoreId }.takeIf { it >= 0 }
                ?: savedIdx.takeIf { it in 0 until movies.itemCount }
            if (idx != null) scrollToIndexIfOffscreen(idx)
            repeat(16) {
                if (gridPaneFocused) return@LaunchedEffect
                if (runCatching { selFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                if (it >= 6 && focusCurrentTitle()) return@LaunchedEffect
                withFrameNanos { }
            }
        }
    }
    DisposableEffect(onEntryHook, cinematic, movieDetailOpen) {
        onEntryHook?.invoke {
            when {
                movieDetailOpen -> runCatching { detailPlayFocus.requestFocus() }.getOrDefault(false)
                !cinematic && lockedKey == null -> { railFocusRow = selectedIndex; true }
                else -> focusCurrentTitle() || run { focusTitles(); true }
            }
        }
        onDispose { onEntryHook?.invoke(null) }
    }

    // Manual panel widths (Settings → Layout → Panel widths), mapped onto Stage: Separate = the column,
    // the posters and the details card (Poster panel 0% = no card); Cinematic = the sheet and the hero height.
    val panelShares = rememberPanelShares(PanelSection.MOVIES, settingsVm)
    val cinematicSheetPct by settingsVm.cinematicSheetWidth(PanelSection.MOVIES).collectAsStateWithLifecycle()
    LaunchedEffect(movies.itemCount, selectedMovie?.id) {
        if (selectedMovie == null && movies.itemCount > 0) {
            movies.peek(0)?.let { vm.onMovieFocused(it) }
        }
    }
    val xtreamMetaVer by vm.xtreamMetaVersion.collectAsStateWithLifecycle()
    val effectiveSelectedMovie = remember(selectedMovie, xtreamMetaVer) { selectedMovie?.let { vm.enrichedMovie(it) } }
    val selectedMeta = selectedMovieMeta?.takeIf { it.movieId == effectiveSelectedMovie?.id }?.cache
    val titleInfo = effectiveSelectedMovie?.takeUnless { selectedItem?.sealed == true || movies.itemCount == 0 }?.let { movieTitleInfo(it, selectedMeta, metadataMode.tmdbWins) }
    val selectedTrailerKey = selectedMovie?.let { m ->
        tv.own.owntv.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")?.youtubeVideoId
            ?: if (metadataMode.enrich) selectedMeta?.trailerKey else null
    }
    val (categoryEntries, groupsHeading) = vodCategoryEntries(railItems, railCounts, playlistMarks, series = false)
    val headerLabel = if (selectedItem?.key is LiveKey.Folder || selectedItem?.key is LiveKey.Custom) ProviderTags.parse(selectedLabel).name else selectedLabel

    // Back closes the sheet: move to titles only when there is something focusable (never jump to Inicio on empty category).
    BackHandler(enabled = categoriesOpen) {
        if (movies.itemCount > 0 || selectedItem?.sealed == true) {
            categoriesOpen = false
            focusListAfterSheet(scope, ::focusCurrentTitle, { gridPaneFocused }, ::focusTitles)
        } else {
            categoriesOpen = false
        }
    }
    LaunchedEffect(categoriesOpen) {
        if (categoriesOpen) {
            // Re-opening Categories always restores the clean original state (search bar + full category list)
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
    LaunchedEffect(selectedKey, pendingFirstForKey, categoriesOpen, movies.itemCount, movies.itemSnapshotList.items.firstOrNull()?.id) {
        val targetKey = pendingFirstForKey ?: return@LaunchedEffect
        if (selectedKey != targetKey || movies.itemCount == 0) return@LaunchedEffect
        scrollToIndex(0)
        movies.peek(0)?.let { vm.onMovieFocused(it) }
        // Only pull focus into the grid if the Categories sheet is NOT open (keeps focus on selected category!)
        if (!categoriesOpen) {
            withFrameNanos { }
            if (!runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { firstItemFocus.requestFocus() }
            }
        }
        pendingFirstForKey = null
    }
    val onCategorySelect: (Int) -> Unit = { idx ->
        val item = railItems.getOrNull(idx)
        val hasSavedInCat = item != null && rememberMovies && perCategoryMovieIds.containsKey(item.key)
        if (item != null && !hasSavedInCat) {
            perCategoryMovieIds.remove(item.key)
            pendingFirstForKey = item.key
        }
        item?.let { vm.select(it.key) }
        if (item?.sealed == true) {
            lockVm.open(tv.own.owntv.core.model.MediaType.MOVIE, item.key)
        } else if (categoriesOpen) {
            // Keep Categories open and focus pinned on the selected category while updating the grid behind it!
            railFocusRow = idx
        }
    }
    val onCategoryLongSelect: (Int) -> Unit = { idx ->
        railItems.getOrNull(idx)?.let { item ->
            if (item.key is LiveKey.Folder || (item.key is LiveKey.Custom && item.key != MovieViewModel.RECENT_14_DAYS_LIVE_KEY)) {
                contextCategory = item
                contextCategoryKey = item.key
            }
        }
    }
    val targetMovieId = (if (rememberMovies) perCategoryMovieIds[selectedKey] else null) ?: selectedMovie?.id
    val openMenu: (MovieEntity, Int) -> Unit = { movie, index -> contextMovie = movie; contextMovieId = movie.id; contextMovieIndex = index }
    var focusDebounceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val onMovieFocus: (MovieEntity) -> Unit = { movie ->
        if (rememberMovies) perCategoryMovieIds[selectedKey] = movie.id
        focusDebounceJob?.cancel()
        if (selectedMovie == null) {
            vm.onMovieFocused(movie)
        } else {
            focusDebounceJob = scope.launch {
                kotlinx.coroutines.delay(240L)
                vm.onMovieFocused(movie)
            }
        }
    }
    val posterOf: (MovieEntity) -> String? = { it.posterUrl?.takeIf { u -> u.isNotBlank() } ?: cachedPosters[it.id] }
    val playHint = stringResource(R.string.common_ok) to stringResource(R.string.content_play)
    val optionsHint = stringResource(R.string.content_key_hold_ok) to stringResource(R.string.content_key_options)

    // The toolbar and the titles: one focus group, entered on a title, never the search field.
    val paneModifier = Modifier
        .onFocusChanged { gridPaneFocused = it.hasFocus }
        .chNavPaging(
            enabled = chNavEnabled,
            upSkip = chNavUpSkip,
            downSkip = chNavDownSkip,
            isFocused = { gridPaneFocused },
            // On the "All" list (every movie) a long-press jump to the very last item is
            // pointless and janks, so disable long-press there — short-press skipping stays.
            longPressEnabled = { selectedKey != LiveKey.All },
            lastIndex = { movies.itemCount - 1 },
            currentTargetIndex = {
                val sel = selectedMovie
                val idx = if (sel != null) movies.itemSnapshotList.items.indexOfFirst { it.id == sel.id } else -1
                if (idx >= 0) idx
                else if (usesList) effectiveListState.firstVisibleItemIndex
                else effectiveGridState.firstVisibleItemIndex
            },
            onJumpToIndex = { idx ->
                // Scroll the target into view, then set it as the selected movie so selFocus binds to it
                // (gridFocusTarget keys on selectedMovie.id), and request focus after one frame.
                scope.launch {
                    val item = movies.itemSnapshotList.items.getOrNull(idx)
                    scrollToIndex(idx)
                    withFrameNanos { }
                    if (item != null) {
                        // The remembered title is the focus target, so it must move with the jump.
                        onMovieFocus(item)
                        withFrameNanos { }
                        runCatching { selFocus.requestFocus() }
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
                    val landed = (targetMovieId != null && focusCurrentTitle()) || runCatching { firstItemFocus.requestFocus() }.getOrDefault(false)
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
    val listPin = tv.own.owntv.features.categorylock.rememberListPinFocus(movies.itemCount, firstItemFocus, { scrollToIndex(0) }) { focusTitles() }
    val sealed = selectedItem?.sealed == true
    val onEnterPin: () -> Unit = { selectedItem?.let { listPin.askedFromList(); lockVm.open(tv.own.owntv.core.model.MediaType.MOVIE, it.key) } }
    val emptyText = if (sealed) stringResource(R.string.content_category_locked_placeholder) else if (searchQuery.isNotBlank()) stringResource(R.string.content_no_movies_found, searchQuery.trim()) else stringResource(R.string.content_no_movies_here)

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
            val heroH = if (panelShares != null) maxHeight * (cinematicDetailsPct / 100f) else 248.mpx
            val toolTop = heroTop + heroH
            Box(Modifier.fillMaxSize().then(if (categoriesOpen) Modifier.graphicsLayer { alpha = 0.36f } else Modifier)) {
                var showBrowsePlotPopup by remember(titleInfo?.title) { mutableStateOf(false) }
                VodCinematicBackdrop(titleInfo?.backdropUrl, series = false, Modifier.align(Alignment.TopEnd))
                val browseWash = StageColors.Wash
                Box(
                    Modifier
                        .fillMaxSize()
                        .gradientWash(
                            vertical = false,
                            0.00f to browseWash.copy(alpha = 0.78f),
                            0.38f to browseWash.copy(alpha = 0.58f),
                            0.64f to browseWash.copy(alpha = 0.28f),
                            0.86f to browseWash.copy(alpha = 0.08f),
                            1.00f to Color.Transparent,
                        ),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .gradientWash(
                            vertical = true,
                            0.00f to browseWash.copy(alpha = 0.24f),
                            0.26f to Color.Transparent,
                            0.56f to browseWash.copy(alpha = 0.36f),
                            0.86f to browseWash.copy(alpha = 0.78f),
                            1.00f to browseWash.copy(alpha = 0.92f),
                        ),
                )
                titleInfo?.let { info ->
                    VodHero(
                        info = info,
                        modifier = Modifier.padding(start = fx(84), top = heroTop).width(fx(1140)).height(heroH),
                        onClickPlot = null,
                        sectionLabel = stringResource(R.string.common_nav_movies),
                        categoryLabel = headerLabel,
                        itemCount = count.takeIf { it > 0 } ?: movies.itemCount.takeIf { it > 0 },
                    )
                }
                if (showBrowsePlotPopup && !titleInfo?.plot.isNullOrBlank()) {
                    tv.own.owntv.ui.stage.StagePopup(
                        onDismiss = { showBrowsePlotPopup = false },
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
                    // Clean Movies view (same as Live TV): no redundant top filter bar; ◀ opens Categories.
                    // Only show a compact clear chip if an active search or filter is narrowing the list.
                    if (searchQuery.isNotBlank() || !catalogFilter.isEmpty) {
                        Row(
                            Modifier
                                .padding(start = fx(72), end = fx(64), bottom = 6.mpx)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (searchQuery.isNotBlank()) {
                                MovieOutlinedChip(
                                    text = "Búsqueda: ${searchQuery.trim()} ✕",
                                    icon = OwnTVIcon.CLOSE,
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
                                MovieOutlinedChip(
                                    text = "$chipText ✕",
                                    icon = OwnTVIcon.CLOSE,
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
                    if (movies.itemCount == 0) {
                        tv.own.owntv.features.categorylock.CategoryEmptyState(emptyText, sealed, onEnterPin, firstItemFocus, Modifier.padding(start = fx(84), top = 60.mpx), onNavigateLeft = { openCategories() })
                    } else {
                        // Unified 186x279 poster sizing (8 across on 1080p) matching Home & "Más como esto".
                        val sidePad = fx(64)
                        val gapH = 12.mpx
                        val rowW = screenW - sidePad * 2
                        val columns = ((rowW + gapH) / (156.mpx + gapH)).toInt().coerceAtLeast(1)
                        val posterW = (rowW - gapH * (columns - 1)) / columns
                        val posterH = posterW * 1.5f
                        CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                            LazyVerticalGrid(
                                state = effectiveGridState,
                                columns = GridCells.Fixed(columns),
                                horizontalArrangement = Arrangement.spacedBy(gapH),
                                verticalArrangement = Arrangement.spacedBy(16.mpx),
                                contentPadding = PaddingValues(start = sidePad, end = sidePad, top = 16.mpx, bottom = 44.mpx),
                                modifier = Modifier.fillMaxWidth().weight(1f).trapDownRightFocusExit().focusGroup(),
                            ) {
                                items(count = movies.itemCount, key = movies.itemKey { it.id }, contentType = movies.itemContentType { "movie" }) { index ->
                                    val movie = movies[index] ?: return@items
                                    val prog = movieProgress[movie.id]
                                    val done = prog?.let { vm.isMovieCompleted(it) } == true
                                    StagePoster(
                                        title = movie.name,
                                        rating = movie.rating?.takeIf { it > 0 }?.let(::vodRating),
                                        width = posterW, height = posterH,
                                        progress = null,
                                        watched = done,
                                        onClick = { lastOpenedMovieIndex = index; vm.openMovie(movie) },
                                        onLongClick = { openMenu(movie, index) },
                                        modifier = Modifier
                                            .gridFocusTarget(
                                                itemId = movie.id, index = index,
                                                contextId = contextMovieId, contextFocus = contextFocus,
                                                selectedId = targetMovieId, selectedFocus = selFocus,
                                                firstItemFocus = firstItemFocus,
                                            )
                                            .onFocusChanged { if (it.isFocused) onMovieFocus(movie) }
                                            .onPreviewKeyEvent { e ->
                                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (e.key) {
                                                    Key.Menu -> { openMenu(movie, index); true }
                                                    // ◀ from the first column opens the categories.
                                                    Key.DirectionLeft -> index % columns == 0 && run { categoriesOpen = true; true }
                                                    else -> false
                                                }
                                            },
                                    ) { VodPosterArt(posterOf(movie), OwnTVIcon.MOVIES, fallbackTitle = movie.name) }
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
                    section = stringResource(R.string.common_nav_movies), category = headerLabel, count = vodCount(false, count).takeUnless { sealed },
                    showChevron = false, modifier = Modifier.padding(start = fx(84), top = 80.mpx).width(fx(860)),
                )
                LiveCategories(
                    searchQuery = vm.categoryQuery.collectAsStateWithLifecycle().value,
                    onSearchQueryChange = vm::setCategoryQuery,
                    onContentSearchChange = { q ->
                        if (q.isNotBlank() && selectedKey != LiveKey.All) vm.select(LiveKey.All)
                        vm.setSearchQuery(q)
                    },
                    contentSearchHint = "Buscar categoría o película",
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
                        StageTool(text = null, icon = OwnTVIcon.SORT, value = vodSortLabel(sortMode), trailingIcon = OwnTVIcon.CHEVRON_DOWN, onClick = { sortOpen = true }, modifier = Modifier.focusRequester(sortFocus))
                    }
                    selectedMovie?.takeUnless { sealed || movies.itemCount == 0 }?.let { focusedMovie ->
                        selectedTrailerKey?.let { key ->
                            StageTool(text = "Tráiler", icon = OwnTVIcon.PLAY_CIRCLE, onClick = { trailerTitle = focusedMovie.name; trailerVideoKey = key })
                        }
                    }
                    StageSegmented(
                        options = listOf(stringResource(R.string.settings_view_grid), stringResource(R.string.settings_view_list)),
                        selected = if (viewMode == SettingsRepository.VodViewMode.LIST) 1 else 0,
                        icons = listOf(OwnTVIcon.GRID, OwnTVIcon.LIST),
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
                if (movies.itemCount == 0) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        tv.own.owntv.features.categorylock.CategoryEmptyState(emptyText, sealed, onEnterPin, firstItemFocus, horizontalAlignment = Alignment.CenterHorizontally, onNavigateLeft = { openCategories() }.takeIf { lockedKey == null })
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
                            items(count = movies.itemCount, key = movies.itemKey { it.id }, contentType = movies.itemContentType { "movie" }) { index ->
                                val movie = movies[index] ?: return@items
                                val prog = movieProgress[movie.id]
                                val done = prog?.let { vm.isMovieCompleted(it) } == true
                                VodListRow(
                                    title = movie.name,
                                    line = vodLine(movie.year, movie.rating, movie.durationSecs),
                                    posterUrl = posterOf(movie),
                                    placeholder = OwnTVIcon.MOVIES,
                                    progress = null,
                                    mark = playlistMarks[movie.sourceId],
                                    onClick = { lastOpenedMovieIndex = index; vm.openMovie(movie) },
                                    onLongClick = { openMenu(movie, index) },
                                    modifier = Modifier
                                        .gridFocusTarget(
                                            itemId = movie.id, index = index,
                                            contextId = contextMovieId, contextFocus = contextFocus,
                                            selectedId = targetMovieId, selectedFocus = selFocus,
                                            firstItemFocus = firstItemFocus,
                                        )
                                        .focusRequester(stepper.focus(index))
                                        .onFocusChanged { if (it.isFocused) onMovieFocus(movie) }
                                        .onPreviewKeyEvent { e ->
                                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            when (e.key) {
                                                Key.Menu -> { openMenu(movie, index); true }
                                                Key.DirectionLeft -> !locked && run { runCatching { railFocus.requestFocus() }; true }
                                                // Step by row number: a held key outran the paged list and stopped (playbook 2).
                                                Key.DirectionDown -> (stepper.target ?: index).let { from -> from + 1 < movies.itemCount && run { stepper.stepTo(from + 1); true } }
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
                            items(count = movies.itemCount, key = movies.itemKey { it.id }, contentType = movies.itemContentType { "movie" }) { index ->
                                val movie = movies[index] ?: return@items
                                val prog = movieProgress[movie.id]
                                val done = prog?.let { vm.isMovieCompleted(it) } == true
                                StagePoster(
                                    title = movie.name,
                                    rating = movie.rating?.takeIf { it > 0 }?.let(::vodRating),
                                    width = posterW, height = posterW * 1.5f,
                                    compact = true,
                                    progress = null,
                                    watched = done,
                                    onClick = { lastOpenedMovieIndex = index; vm.openMovie(movie) },
                                    onLongClick = { openMenu(movie, index) },
                                    modifier = Modifier
                                        .gridFocusTarget(
                                            itemId = movie.id, index = index,
                                            contextId = contextMovieId, contextFocus = contextFocus,
                                            selectedId = targetMovieId, selectedFocus = selFocus,
                                            firstItemFocus = firstItemFocus,
                                        )
                                        .onFocusChanged { if (it.isFocused) onMovieFocus(movie) }
                                        .onPreviewKeyEvent { e ->
                                            if (e.type == KeyEventType.KeyDown && e.key == Key.Menu) { openMenu(movie, index); true } else false
                                        },
                                ) { VodPosterArt(posterOf(movie), OwnTVIcon.MOVIES, fallbackTitle = movie.name) }
                            }
                        }
                    }
                }
            }
            if (cardShown) {
                VodDetailsCard(
                    info = titleInfo,
                    hints = listOf(playHint, optionsHint),
                    series = false,
                    modifier = Modifier
                        .padding(start = rightEdge - cardW, top = if (locked) 0.mpx else 118.mpx, bottom = if (locked) 0.mpx else 32.mpx)
                        .width(cardW)
                        .fillMaxHeight(),
                )
            }
        }

        if (categoriesOpen) {
            LiveCategories(
                searchQuery = vm.categoryQuery.collectAsStateWithLifecycle().value,
                onSearchQueryChange = vm::setCategoryQuery,
                    onContentSearchChange = { q ->
                        if (q.isNotBlank() && selectedKey != LiveKey.All) vm.select(LiveKey.All)
                        vm.setSearchQuery(q)
                    },
                    contentSearchHint = "Buscar categoría o película",
                entries = categoryEntries,
                selectedIndex = selectedIndex,
                groupsHeading = groupsHeading,
                sheet = true,
                listState = catListState,
                onSelect = onCategorySelect,
                onLongSelect = onCategoryLongSelect,
                onNavigateRight = {
                    if (movies.itemCount > 0 || selectedItem?.sealed == true) {
                        categoriesOpen = false
                        focusTitles(resetToFirst = searchQuery.isNotBlank() || pendingFirstForKey != null)
                    }
                },
                focusRequester = railFocus,
                focusRowIndex = railFocusRow,
                onRowFocused = { railFocusRow = null },
                onRowFocus = { catFocusIndex = it },
                sheetHint = stringResource(R.string.common_nav_movies),
                modifier = categoriesModifier
                    .padding(start = fx(24), top = 24.mpx, bottom = 24.mpx)
                    .width(
                        // Panel widths › Categories sheet (Cinematic): its own % of the screen, as Live TV's Stage sheet.
                        if (panelShares != null && cinematic) screenW * (cinematicSheetPct / 100f) else fx(450),
                    )
                    .fillMaxHeight(),
            )
        }
    }

    if (sortOpen) {
        VodSortMenu(
            series = false, current = sortMode,
            x = if (cinematic) 470f else 880f, top = if (cinematic) 250.mpx else 186.mpx,
            onPick = vm::setSort,
            onDismiss = { sortOpen = false; runCatching { sortFocus.requestFocus() } },
        )
    }

    resumePrompt?.let { (m, pos) ->
        ResumeDialog(
            positionMs = pos,
            onResume = { resumePrompt = null; vm.play(m, pos); goFullscreen() },
            onStartOver = { resumePrompt = null; vm.play(m, 0); goFullscreen() },
            onDismiss = { resumePrompt = null },
        )
    }

    // Load the opened movie's downloaded subtitles so the menu can show "Delete subtitles".
    LaunchedEffect(contextMovie?.id) {
        contextMovieSubs = contextMovie?.let { runCatching { vm.downloadedSubtitles(it) }.getOrDefault(emptyList()) } ?: emptyList()
    }

    // Long-press (or the remote's Menu key) on a movie → ☰ Title options.
    contextMovie?.let { m ->
        val alreadyDownloaded = downloadStates[m.id] != null
        // Movie details only when enrichment is on AND a confident match resolved for THIS movie.
        val cacheForM = selectedMovieMeta?.takeIf { it.movieId == m.id }?.cache
        val watched = selectedProgress?.takeIf { selectedMovie?.id == m.id }?.let { vm.isMovieCompleted(it) } ?: false
        val trailerKey = tv.own.owntv.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")?.youtubeVideoId
            ?: if (metadataMode.enrich) cacheForM?.trailerKey else null
        val inHistory by androidx.compose.runtime.produceState(selectedKey == LiveKey.History, m.id) { value = vm.isInHistory(m) }
        val canMove = selectedKey is LiveKey.Folder || (selectedKey is LiveKey.Custom && selectedKey != MovieViewModel.RECENT_14_DAYS_LIVE_KEY) || selectedKey == LiveKey.Favorites
        val actions = buildList {
            add(MenuAction("play_trailer", stringResource(R.string.content_play_trailer), OwnTVIcon.PLAY_CIRCLE, group = VodGroupWatch) {
                trailerKey?.let { contextMovie = null; trailerTitle = m.name; trailerVideoKey = it }
            })
            // One-off external playback, independent of the global "External player" toggle.
            add(MenuAction("play_external", stringResource(R.string.content_play_external_short), OwnTVIcon.EXTERNAL, group = VodGroupWatch) {
                contextMovie = null; vm.playExternal(m)
            })
            add(MenuAction("favourite", stringResource(if (favoriteIds.contains(m.id)) R.string.content_remove_favourite else R.string.content_add_favourite), OwnTVIcon.FAVORITE, group = VodGroupLibrary) {
                vm.toggleFavorite(m); contextMovie = null
            })
            add(MenuAction("mark_watched", stringResource(if (watched) R.string.content_mark_unwatched else R.string.content_mark_watched), OwnTVIcon.CHECK, group = VodGroupLibrary) {
                if (watched) vm.markMovieUnwatched(m) else vm.markMovieWatched(m)
                contextMovie = null
            })
            if (canMove) {
                add(MenuAction("move", stringResource(R.string.content_move), OwnTVIcon.MOVE, group = VodGroupOrganise) {
                    contextMovie = null; vm.enterMoveMode(m, selectedKey)
                })
                // "Move to category…": send this movie into a user's combined category.
                add(MenuAction("move_to_category", stringResource(R.string.content_move_to_category), OwnTVIcon.FOLDER, group = VodGroupOrganise) {
                    moveOriginKey = when (val k = selectedKey) {
                        is LiveKey.Folder -> vm.folderKey(k.id)
                        is LiveKey.Custom -> k.id
                        LiveKey.Favorites -> ContentOrderEntity.FAV_CONTEXT
                        else -> null
                    }
                    moveOriginName = railItems.firstOrNull { it.key == selectedKey }?.title
                    moveItem = m
                    contextMovie = null
                })
            }
            add(MenuAction("hide", stringResource(R.string.common_hide), OwnTVIcon.EYE_OFF, group = VodGroupOrganise) { vm.hideMovie(m); contextMovie = null })
            add(MenuAction("tmdb_details", stringResource(R.string.content_movie_details), OwnTVIcon.INFO, group = VodGroupDetails) {
                if (cacheForM != null) { contextMovie = null; detailsMovie = m }
            })
            // Update details and Set TMDB name: only while enrichment is on.
            if (metadataMode.enrich) {
                add(MenuAction("refetch_tmdb", stringResource(R.string.content_refetch_tmdb), OwnTVIcon.REFRESH, group = VodGroupDetails) {
                    contextMovie = null
                    toast.show(refetchingTmdbMessage)
                    vm.refetchMovieMeta(m)
                })
                add(MenuAction("set_tmdb_name", stringResource(R.string.content_set_tmdb_name), OwnTVIcon.PENCIL, group = VodGroupDetails) {
                    contextMovie = null; setTmdbNameMovie = m
                })
            }
            add(MenuAction(tv.own.owntv.core.menu.CHECK_THEINTRODB_ACTION, stringResource(R.string.content_check_theintrodb), OwnTVIcon.SKIP_NEXT, group = VodGroupDetails) {
                contextMovie = null; tv.own.owntv.features.settings.TheIntroDbCheckRequests.movie(m)
            })
            add(MenuAction("delete_subtitles", stringResource(R.string.content_delete_subtitles), OwnTVIcon.SUBTITLE, group = VodGroupDetails) {
                if (contextMovieSubs.isNotEmpty()) showDeleteSubs = true
            })
        }
        VodOptionsMenu(
            title = m.name,
            subtitle = listOfNotNull(
                m.year?.toString(),
                m.categoryId?.let { id -> categoryEntries.firstOrNull { it.item.key == LiveKey.Folder(id) }?.label },
            ).joinToString(" · ").ifBlank { null },
            posterUrl = posterOf(m),
            x = if (cinematic) 1300f else 1320f,
            menu = ContentMenu.MOVIE,
            actions = actions,
            disabled = setOfNotNull(
                "play_trailer".takeIf { trailerKey == null },
                "remove_history".takeIf { !inHistory },
                "tmdb_details".takeIf { !(metadataMode.enrich && cacheForM != null) },
                "delete_subtitles".takeIf { contextMovieSubs.isEmpty() },
            ),
            onDismiss = { contextMovie = null },
        )
    }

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
        moveItem?.let { m ->
            val originKey = moveOriginKey
            if (originKey != null) {
                MoveToCategoryDialog(
                    moveTargets = moveTargets.filterNot { it.id == originKey },
                    originName = moveOriginName ?: stringResource(R.string.settings_customize_this_category),
                    onNewCategory = { creatingCategory = true },
                    onMove = { targetId, keepInOrigin ->
                        vm.moveToCategory(CustomizeKeys.movie(m), m.id, originKey, targetId, keepInOrigin)
                        moveItem = null
                    },
                    onDismiss = { moveItem = null },
                )
            }
        }
    }

    // Per-item "Delete subtitles" popup — individual deletion; closes when none remain.
    if (showDeleteSubs) {
        val m = contextMovie
        if (m == null || contextMovieSubs.isEmpty()) {
            showDeleteSubs = false
        } else {
            tv.own.owntv.features.subtitles.SubtitleDeletePopup(
                contentTitle = m.name,
                items = contextMovieSubs,
                onDelete = { sub ->
                    vm.deleteSubtitle(sub.cacheId)
                    contextMovieSubs = contextMovieSubs.filterNot { it.cacheId == sub.cacheId }
                    // Last one deleted → close the popup AND the context menu so focus returns to the
                    // movie tile (the menu's Delete action is gone anyway).
                    if (contextMovieSubs.isEmpty()) { showDeleteSubs = false; contextMovie = null }
                },
                onDismiss = { showDeleteSubs = false },
            )
        }
    }

    // When the TMDB Details window closes, return focus to the movie it was opened from (the window
    // trapped focus, so without this it would fall to the sidebar).
    LaunchedEffect(detailsMovie) {
        if (detailsMovie == null && contextMovieId != null) {
            withFrameNanos { }
            runCatching { contextFocus.requestFocus() }
        }
    }

    // Windowed TMDB details popup — read-only, Back exits.
    detailsMovie?.let { m ->
        val cache = selectedMovieMeta?.takeIf { it.movieId == m.id }?.cache
        MediaDetailsScreen(
            details = buildMovieDetails(m, cache, metadataMode.tmdbWins),
            onExit = { detailsMovie = null },
        )
    }

    // "Set TMDB name" override dialog. Prefill once per target (saved override, else cleaned title).
    LaunchedEffect(setTmdbNameMovie) {
        if (setTmdbNameMovie == null && contextMovieId != null) {
            withFrameNanos { }
            runCatching { contextFocus.requestFocus() }
        }
    }
    setTmdbNameMovie?.let { m ->
        var prefill by remember(m.id) { mutableStateOf<MovieViewModel.TmdbNamePrefill?>(null) }
        LaunchedEffect(m.id) { prefill = vm.movieTmdbNamePrefill(m) }
        prefill?.let { p ->
            SetTmdbNameDialog(
                initialTitle = p.title,
                initialYear = p.year,
                hasOverride = p.hasOverride,
                onSave = { title, year ->
                    setTmdbNameMovie = null
                    vm.setMovieTmdbName(m, title, year)
                    toast.show(researchingTmdbMessage)
                },
                onClear = {
                    setTmdbNameMovie = null
                    vm.clearMovieTmdbName(m)
                    toast.show(researchingTmdbMessage)
                },
                onDismiss = { setTmdbNameMovie = null },
            )
        }
    }

    // In-app trailer player — fullscreen over everything; Back/Exit closes and refocuses the movie.
    LaunchedEffect(trailerVideoKey) {
        if (trailerVideoKey == null && contextMovieId != null) {
            withFrameNanos { }
            runCatching { contextFocus.requestFocus() }
        }
    }
    if (genreFilterOpen) {
        val genres = remember { tv.own.owntv.core.parser.OtvMetadataStore.allGenres("movie") }
        tv.own.owntv.ui.stage.StagePopup(
            onDismiss = { genreFilterOpen = false },
            title = "Filtrar por género",
            width = 560.mpx,
        ) {
            tv.own.owntv.ui.stage.StagePopupOption(
                title = "Todos los géneros",
                chosen = catalogFilter.genre == null,
                onClick = { vm.setFilterGenre(null); genreFilterOpen = false },
            )
            genres.forEach { g ->
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = g,
                    chosen = catalogFilter.genre.equals(g, ignoreCase = true),
                    onClick = { vm.setFilterGenre(g); genreFilterOpen = false },
                )
            }
        }
    }
    if (yearFilterOpen) {
        val years = remember { (2026 downTo 1980).toList() }
        tv.own.owntv.ui.stage.StagePopup(
            onDismiss = { yearFilterOpen = false },
            title = "Filtrar por año",
            width = 480.mpx,
        ) {
            tv.own.owntv.ui.stage.StagePopupOption(
                title = "Todos los años",
                chosen = catalogFilter.year == null,
                onClick = { vm.setFilterYear(null); yearFilterOpen = false },
            )
            years.forEach { y ->
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = y.toString(),
                    chosen = catalogFilter.year == y,
                    onClick = { vm.setFilterYear(y); yearFilterOpen = false },
                )
            }
        }
    }

    openedMovie?.let { movie ->
        val closeMovieSmoothly: () -> Unit = {
            focusCurrentTitle()
            vm.closeMovie()
        }
        val detailProgressMs = movieProgress[movie.id]?.let { prog ->
            if (!vm.isMovieCompleted(prog) && prog.positionMs >= 10_000L) prog.positionMs else 0L
        } ?: 0L
        MovieDetailOverlay(
            movie = movie,
            playFocus = detailPlayFocus,
            vm = vm,
            isFavorite = movie.id in favoriteIds,
            downloadsAllowed = true,
            isDownloaded = downloadStates[movie.id] != null,
            progressMs = detailProgressMs,
            onPlay = {
                if (detailProgressMs >= 10_000L) {
                    vm.play(movie, detailProgressMs)
                    goFullscreen()
                } else {
                    vm.play(movie, 0L)
                    goFullscreen()
                }
            },
            onRestart = {
                vm.play(movie, 0L)
                goFullscreen()
            },
            onPlayVariant = { variant ->
                vm.playVariant(movie, variant, 0L)
                if (!vm.externalPlayerOn.value) onFullscreen()
            },
            onTrailer = { key -> trailerTitle = movie.name; trailerVideoKey = key },
            onToggleFavorite = { vm.toggleFavorite(movie) },
            onDownload = { vm.download(movie) },
            onOpenRelated = { rel -> vm.openMovie(rel, pushToBackStack = true) },
            onFilterGenre = { g ->
                vm.clearCatalogFilter()
                vm.setFilterGenre(g)
                closeMovieSmoothly()
            },
            onFilterPerson = { p ->
                vm.clearCatalogFilter()
                vm.setFilterPerson(p)
                closeMovieSmoothly()
            },
            onFocusHeader = onFocusHeader,
            onBack = closeMovieSmoothly,
        )
    }

    trailerVideoKey?.let { key ->
        TrailerPlayerScreen(videoKey = key, title = trailerTitle, onExit = { trailerVideoKey = null })
    }

    // Move mode overlay.
    moveState?.let { ms ->
        MoveOrderOverlay(
            title = stringResource(R.string.content_reorder_movie),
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
            item, item.displayLabel(R.string.content_category_all_movies), vm::categoryRestorePlan,
            onHide = vm::hideCategory, onMove = vm::enterCategoryMoveMode, onRestore = vm::restoreCategory,
            onToggleLock = { lockVm.toggleLock(tv.own.owntv.core.model.MediaType.MOVIE, it) },
            onSealedAction = { key, action -> lockVm.open(tv.own.owntv.core.model.MediaType.MOVIE, key, action) },
            onClose = { contextCategory = null },
        )
    }
    tv.own.owntv.features.categorylock.CategoryLockPrompts(
        tv.own.owntv.core.model.MediaType.MOVIE,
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

@Composable
private fun metaLine(movie: MovieEntity, meta: tv.own.owntv.core.database.entity.MetadataCacheEntity? = null, tmdbWins: Boolean = false): String {
    val parts = mutableListOf<String>()
    // Precedence flips with the source mode.
    val year = if (tmdbWins) meta?.year ?: movie.year else movie.year ?: meta?.year
    val rating = if (tmdbWins) meta?.rating?.takeIf { it > 0 } ?: movie.rating?.takeIf { it > 0 }
        else movie.rating?.takeIf { it > 0 } ?: meta?.rating?.takeIf { it > 0 }
    year?.let { parts.add(localizedInteger(it, grouping = false)) }
    rating?.let { parts.add(stringResource(R.string.content_rating, it)) }
    movie.durationSecs?.takeIf { it > 0 }?.let { secs ->
        val h = secs / 3600
        val m = (secs % 3600) / 60
        parts.add(if (h > 0) stringResource(R.string.content_duration_hours, h, m) else stringResource(R.string.content_duration_minutes, m))
    }
    return parts.joinToString(stringResource(R.string.content_metadata_separator))
}

/** Build the fullscreen TMDB-details payload for a movie, applying the source mode's merge precedence. */
@Composable
private fun buildMovieDetails(
    movie: MovieEntity,
    meta: tv.own.owntv.core.database.entity.MetadataCacheEntity?,
    tmdbWins: Boolean,
): tv.own.owntv.features.shell.components.MediaDetailsUi {
    val providerPoster = movie.posterUrl?.takeIf { it.isNotBlank() }
    val tmdbPoster = tv.own.owntv.core.metadata.MetadataImages.poster(meta?.posterPath)
    val poster = if (tmdbWins) tmdbPoster ?: providerPoster else providerPoster ?: tmdbPoster
    // Backdrop is TMDB-only (providers don't carry one); fall back to the provider's if it exists.
    val backdrop = tv.own.owntv.core.metadata.MetadataImages.backdrop(meta?.backdropPath)
        ?: movie.backdropUrl?.takeIf { it.isNotBlank() }
    val plot = if (tmdbWins) meta?.overview ?: movie.plot else movie.plot?.takeIf { it.isNotBlank() } ?: meta?.overview
    return tv.own.owntv.features.shell.components.MediaDetailsUi(
        title = movie.name,
        backdropUrl = backdrop,
        logoUrl = tv.own.owntv.core.metadata.MetadataImages.logo(meta?.logoPath),
        posterUrl = poster,
        metaLine = metaLine(movie, meta, tmdbWins),
        genres = jsonList(meta?.genresJson),
        plot = plot,
        cast = tv.own.owntv.core.metadata.MetadataCast.parse(meta?.castJson),
    )
}

/** Parse a stored JSON array of strings (genres/cast) back to a list; empty on null/blank/bad JSON. */
private fun jsonList(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }.getOrDefault(emptyList())
}

/**
 * What the hero and the details card show for [movie], with the source mode's precedence: provider first,
 * TMDB filling the gaps — flipped when the source mode is TMDB-only. Genres, cast and title art are TMDB's.
 */
internal fun movieTitleInfo(
    movie: MovieEntity,
    meta: tv.own.owntv.core.database.entity.MetadataCacheEntity?,
    tmdbWins: Boolean,
): VodTitleInfo {
    val otv = tv.own.owntv.core.parser.OtvMetadataStore.findForItem(movie.streamUrl, movie.name, "movie")
    val providerPlot = movie.plot?.takeIf { it.isNotBlank() }
    val providerPoster = movie.posterUrl?.takeIf { it.isNotBlank() }
    val tmdbPoster = tv.own.owntv.core.metadata.MetadataImages.poster(meta?.posterPath)
    val otvBg = otv?.bgUrl?.takeIf { it.isNotBlank() } ?: otv?.backdropUrl?.takeIf { it.isNotBlank() }
    val mergedGenres = jsonList(meta?.genresJson).ifEmpty { otv?.genre.orEmpty() }
    return VodTitleInfo(
        title = movie.name,
        logoUrl = otv?.titleLogoUrl?.takeIf { it.isNotBlank() } ?: tv.own.owntv.core.metadata.MetadataImages.logo(meta?.logoPath),
        backdropUrl = otvBg
            ?: tv.own.owntv.core.metadata.MetadataImages.backdrop(meta?.backdropPath, size = "w1280")
            ?: movie.backdropUrl?.takeIf { it.isNotBlank() },
        posterUrl = if (tmdbWins) tmdbPoster ?: providerPoster else providerPoster ?: tmdbPoster,
        year = if (tmdbWins) meta?.year ?: movie.year else movie.year ?: meta?.year,
        genres = mergedGenres,
        runtimeSecs = movie.durationSecs?.takeIf { it > 0 },
        rating = if (tmdbWins) meta?.rating?.takeIf { it > 0 } ?: movie.rating?.takeIf { it > 0 }
            else movie.rating?.takeIf { it > 0 } ?: meta?.rating?.takeIf { it > 0 },
        tags = cinematicQualityBadges(movie.qualityRank, movie.advertisedCapabilities),
        plot = if (tmdbWins) meta?.overview ?: providerPlot else providerPlot ?: meta?.overview,
        cast = tv.own.owntv.core.metadata.MetadataCast.parse(meta?.castJson),
    )
}


/**
 * Dedicated Movie Detail screen (matching Series' detail experience):
 * full-bleed dissolving backdrop, poster, title, metadata, genres/cast/director from OTV/TMDB,
 * Play / Trailer / My List / Download buttons, and a "Más como esto" recommendation row.
 */
@Composable
private fun MovieDetailOverlay(
    movie: MovieEntity,
    playFocus: FocusRequester,
    vm: MovieViewModel,
    isFavorite: Boolean,
    downloadsAllowed: Boolean,
    isDownloaded: Boolean,
    progressMs: Long = 0L,
    onPlay: () -> Unit,
    onRestart: () -> Unit = onPlay,
    onPlayVariant: (tv.own.owntv.core.parser.OtvVideoVariant) -> Unit,
    onTrailer: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onOpenRelated: (MovieEntity) -> Unit,
    onFilterGenre: (String) -> Unit,
    onFilterPerson: (String) -> Unit,
    onFocusHeader: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    val selectedMeta by vm.selectedMovieMeta.collectAsStateWithLifecycle()
    val xtreamMetaVer by vm.xtreamMetaVersion.collectAsStateWithLifecycle()
    val meta = selectedMeta?.takeIf { it.movieId == movie.id }?.cache
    val otv = remember(movie.id, movie.streamUrl, movie.name, xtreamMetaVer) {
        tv.own.owntv.core.parser.OtvMetadataStore.findForItem(movie.streamUrl, movie.name, "movie")
    }
    val variants = otv?.videos.orEmpty()
    var showVariantsPopup by remember { mutableStateOf(false) }
    val related by androidx.compose.runtime.produceState<List<MovieEntity>>(initialValue = emptyList(), movie.id) {
        value = vm.relatedMovies(movie)
    }
    val detailListState = remember(movie.id) { androidx.compose.foundation.lazy.LazyListState() }
    val relatedRowState = remember(movie.id) { androidx.compose.foundation.lazy.LazyListState() }
    LaunchedEffect(movie.id) {
        runCatching { detailListState.scrollToItem(0, 0) }
        runCatching { relatedRowState.scrollToItem(0, 0) }
        withFrameNanos { }
        if (!runCatching { playFocus.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            runCatching { playFocus.requestFocus() }
        }
    }
    LaunchedEffect(movie.id, related) {
        runCatching { relatedRowState.scrollToItem(0, 0) }
    }
    BackHandler {
        if (showVariantsPopup) showVariantsPopup = false else onBack()
    }

    val backdropUrl = otv?.backdropUrl
        ?: otv?.bgUrl
        ?: movie.backdropUrl
        ?: tv.own.owntv.core.metadata.MetadataImages.backdrop(meta?.backdropPath, size = "w780")
        ?: movie.posterUrl
    val posterUrl = movie.posterUrl
        ?: tv.own.owntv.core.metadata.MetadataImages.poster(meta?.posterPath, size = "w500")
    val trailerKey = otv?.youtubeVideoId ?: meta?.trailerKey?.takeIf { it.isNotBlank() }
    val plot = movie.plot?.takeIf { it.isNotBlank() } ?: meta?.overview?.takeIf { it.isNotBlank() }
    val yearText = movie.year?.toString() ?: meta?.year?.toString()
    val ratingVal = movie.rating?.takeIf { it > 0.0 } ?: meta?.rating?.takeIf { it > 0.0 }
    val durationText = movie.durationSecs?.takeIf { it >= 60 }?.let { secs ->
        val mins = secs / 60
        if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
    }
    val tmdbExtra = remember(meta?.tmdbId) {
        tv.own.owntv.core.metadata.TmdbExtraStore.get("movie", meta?.tmdbId)
    }
    val ageRating = otv?.ageRating?.takeIf { it.isNotBlank() } ?: if (otv?.adult == true) "+18" else null
    val countryText = otv?.country.orEmpty().filter { it.isNotBlank() }
        .ifEmpty { tmdbExtra?.countries.orEmpty() }
        .take(2).joinToString(", ").ifBlank { null }
    val genreList = otv?.genre.orEmpty()
        .ifEmpty { jsonList(meta?.genresJson) }
        .filterNot { g -> val s = g.trim().uppercase(); s.matches(Regex("^\\+?\\d{1,2}\\+?$")) || s == "ATP" }
        .take(5)
    val directorList = otv?.director.orEmpty().filter { it.isNotBlank() }
        .ifEmpty { tmdbExtra?.directors.orEmpty() }
        .take(3)
    val castList = otv?.cast.orEmpty().filter { it.isNotBlank() }
        .ifEmpty { tv.own.owntv.core.metadata.MetadataCast.names(meta?.castJson) }
        .take(8)
    var showFullPlotDialog by remember(movie.id) { mutableStateOf(false) }
    val accent = stageAccent.accent

    // Never shove the hero poster off-screen when Play button takes initial focus
    val detailBringSpec = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val trailing = offset + size - containerSize
                return when {
                    offset >= 0f && trailing <= 0f -> 0f
                    offset < 0f -> offset
                    else -> trailing
                }
            }
        }
    }
    val detailScope = rememberCoroutineScope()
    val plotFocus = remember { FocusRequester() }
    Box(
        Modifier
            .fillMaxSize()
            .background(tv.own.owntv.ui.theme.LocalStagePalette.current.page)
            // Keep D-pad focus strictly inside MovieDetailOverlay so directional moves NEVER leak
            // into the hidden Movies grid behind it. Moving up to the top header uses onFocusHeader.
            .focusProperties {
                onExit = {
                    if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Up ||
                        requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Down ||
                        requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Left ||
                        requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Right
                    ) {
                        cancelFocusChange()
                    }
                }
            }
            .focusGroup(),
    ) {
        VodCinematicBackdrop(backdropUrl, series = false, Modifier.align(Alignment.TopEnd))
        // Opción A: suave sombreado envolvente sobre el backdrop detrás de la sinopsis y metadatos
        val detailWash = StageColors.Wash
        Box(
            Modifier
                .fillMaxSize()
                .gradientWash(
                    vertical = false,
                    0.00f to detailWash.copy(alpha = 0.85f),
                    0.42f to detailWash.copy(alpha = 0.72f),
                    0.68f to detailWash.copy(alpha = 0.44f),
                    0.88f to detailWash.copy(alpha = 0.16f),
                    1.00f to Color.Transparent,
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .gradientWash(
                    vertical = true,
                    0.00f to detailWash.copy(alpha = 0.32f),
                    0.26f to Color.Transparent,
                    0.58f to detailWash.copy(alpha = 0.40f),
                    0.86f to detailWash.copy(alpha = 0.84f),
                    1.00f to detailWash.copy(alpha = 0.95f),
                ),
        )
        CompositionLocalProvider(LocalBringIntoViewSpec provides detailBringSpec) {
        androidx.compose.foundation.lazy.LazyColumn(
            state = detailListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 52.mpx, end = 52.mpx, top = 12.mpx, bottom = 24.mpx),
            verticalArrangement = Arrangement.spacedBy(16.mpx),
        ) {
            item(key = "movie_detail_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.mpx)
                        .onFocusChanged { if (it.hasFocus) detailScope.launch { runCatching { detailListState.scrollToItem(0) } } },
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(26.mpx),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        val mpCtx = coil3.compose.LocalPlatformContext.current
                        val mpReq = remember(posterUrl, mpCtx) {
                            coil3.request.ImageRequest.Builder(mpCtx).data(posterUrl).size(200, 300).build()
                        }
                        AsyncImage(
                            model = mpReq,
                            contentDescription = movie.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(200.mpx)
                                .height(300.mpx)
                                .clip(RoundedCornerShape(16.mpx)),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "PELÍCULA",
                                style = stageText(14, 800),
                                color = accent,
                                maxLines = 1,
                            )
                            ageRating?.let { badge ->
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
                        }
                        Spacer(Modifier.height(4.mpx))
                        val detailLogoUrl = otv?.titleLogoUrl?.takeIf { it.isNotBlank() }
                            ?: tv.own.owntv.core.metadata.MetadataImages.logo(meta?.logoPath)
                        var detailLogoFailed by remember(detailLogoUrl) { mutableStateOf(false) }
                        if (!detailLogoUrl.isNullOrBlank() && !detailLogoFailed) {
                            tv.own.owntv.ui.stage.StageTitleArt(
                                url = detailLogoUrl,
                                contentDescription = movie.name,
                                onFailed = { detailLogoFailed = true },
                                alignment = Alignment.BottomStart,
                                modifier = Modifier.fillMaxWidth(0.72f).height(96.mpx),
                            )
                        } else {
                            Text(
                                movie.name,
                                style = stageText(42, 800),
                                color = StageColors.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(5.mpx))
                        val genreText = genreList.takeIf { it.isNotEmpty() }?.joinToString(", ")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.mpx),
                            verticalArrangement = Arrangement.spacedBy(4.mpx),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOfNotNull(yearText, countryText, genreText, durationText).forEachIndexed { idx, part ->
                                if (idx > 0) Text("•", style = stageText(18, 500), color = StageColors.Dim)
                                val isHighlight = (yearText != null && part == yearText) || (durationText != null && part == durationText)
                                Text(
                                    part,
                                    style = stageText(18, if (isHighlight) 700 else 600),
                                    color = if (isHighlight) StageColors.Text else StageColors.Body,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            ratingVal?.let { r ->
                                Text("•", style = stageText(18, 500), color = StageColors.Dim)
                                Text(
                                    "★ ${String.format(java.util.Locale.getDefault(), "%.1f", r)}",
                                    style = stageText(18, 700),
                                    color = StageColors.RatingStar,
                                )
                            }
                        }
                        if (directorList.isNotEmpty() || castList.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.mpx),
                                modifier = Modifier
                                    .padding(top = 6.mpx)
                                    .widthIn(max = 1060.mpx),
                            ) {
                                val labelStyle = androidx.compose.ui.text.SpanStyle(
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = accent,
                                )
                                val valueStyle = androidx.compose.ui.text.SpanStyle(
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.90f),
                                )
                                if (directorList.isNotEmpty()) {
                                    Text(
                                        text = androidx.compose.ui.text.buildAnnotatedString {
                                            pushStyle(labelStyle); append("Dirección: "); pop()
                                            pushStyle(valueStyle); append(directorList.joinToString(", ")); pop()
                                        },
                                        style = stageText(17.5f, 500),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (castList.isNotEmpty()) {
                                    Text(
                                        text = androidx.compose.ui.text.buildAnnotatedString {
                                            pushStyle(labelStyle); append("Reparto: "); pop()
                                            pushStyle(valueStyle); append(castList.joinToString(", ")); pop()
                                        },
                                        style = stageText(17.5f, 500),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        plot?.let { rawPlot ->
                            val cleanPlot = rawPlot.replace(Regex("""\s+"""), " ").trim()
                            var plotOverflows by remember(cleanPlot) { mutableStateOf(false) }
                            Spacer(Modifier.height(6.mpx))
                            tv.own.owntv.ui.stage.StageSurface(
                                onClick = { showFullPlotDialog = true },
                                radius = 14.mpx,
                                focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
                                idle = Modifier,
                                modifier = Modifier
                                    .widthIn(max = 1060.mpx)
                                    .focusRequester(plotFocus)
                                    .onPreviewKeyEvent { e ->
                                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (e.key) {
                                            Key.DirectionDown -> {
                                                runCatching { playFocus.requestFocus() }
                                                true
                                            }
                                            Key.DirectionUp -> {
                                                onFocusHeader?.invoke()
                                                true
                                            }
                                            Key.DirectionLeft, Key.DirectionRight -> true
                                            else -> false
                                        }
                                    },
                            ) { focused ->
                                Column(Modifier.padding(horizontal = 14.mpx, vertical = 6.mpx)) {
                                    Text(
                                        cleanPlot,
                                        style = stageText(20f, 500).copy(lineHeight = 26.mpxSp),
                                        color = if (focused) StageColors.FxText else Color.White.copy(alpha = 0.94f),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { res -> plotOverflows = res.hasVisualOverflow },
                                    )
                                    if (plotOverflows || focused) {
                                        Text(
                                            "OK para leer sinopsis completa",
                                            style = stageText(14, 700),
                                            color = if (focused) StageColors.FxText else accent,
                                            modifier = Modifier.padding(top = 2.mpx),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.mpx))
                Row(
                            horizontalArrangement = Arrangement.spacedBy(14.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                                        if (!plot.isNullOrBlank()) {
                                            runCatching { plotFocus.requestFocus() }
                                        } else {
                                            onFocusHeader?.invoke()
                                        }
                                        true
                                    } else false
                                }
                                .focusGroup(),
                        ) {
                            val hasResume = progressMs >= 10_000L
                            tv.own.owntv.ui.stage.StageButton(
                                text = if (hasResume) "Continuar" else "Ver ahora",
                                onClick = onPlay,
                                icon = OwnTVIcon.PLAY,
                                iconFilled = true,
                                tinted = true,
                                height = 64.mpx,
                                textSize = 22,
                                modifier = Modifier.focusRequester(playFocus),
                            )
                            if (hasResume) {
                                tv.own.owntv.ui.stage.StageExpandableIconButton(
                                    icon = OwnTVIcon.REFRESH,
                                    label = "Reiniciar",
                                    onClick = onRestart,
                                    height = 64.mpx,
                                    textSize = 22,
                                )
                            }
                            tv.own.owntv.ui.stage.StageExpandableIconButton(
                                icon = if (isFavorite) OwnTVIcon.CHECK else OwnTVIcon.ADD,
                                label = if (isFavorite) "En mi lista" else "Mi lista",
                                onClick = onToggleFavorite,
                                height = 64.mpx,
                                textSize = 22,
                            )
                            if (!trailerKey.isNullOrBlank()) {
                                tv.own.owntv.ui.stage.StageExpandableIconButton(
                                    icon = OwnTVIcon.TRAILER,
                                    label = "Tráiler",
                                    onClick = { onTrailer(trailerKey) },
                                    height = 64.mpx,
                                    textSize = 22,
                                )
                            }
                            if (variants.size > 1) {
                                tv.own.owntv.ui.stage.StageButton(
                                    text = "Fuentes (${variants.size})",
                                    onClick = { showVariantsPopup = true },
                                    icon = OwnTVIcon.LAYERS,
                                    height = 64.mpx,
                                    textSize = 22,
                                )
                            }
                }
                }
            }

            // Dirección & Reparto moved above the synopsis (frameless, matching Series detail).

            if (related.isNotEmpty()) {
                item(key = "movie_detail_related") {
                    Column {
                        Text(
                            "Más como esto",
                            style = stageText(26, 800),
                            color = StageColors.Text,
                            modifier = Modifier.padding(bottom = 8.mpx),
                        )
                        val relatedDensity = LocalDensity.current
                        val relatedBringSpec = remember(relatedDensity) {
                            val beforePx = with(relatedDensity) { 14.mpx.toPx() }
                            val afterPx = with(relatedDensity) { 28.mpx.toPx() }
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
                        CompositionLocalProvider(LocalBringIntoViewSpec provides relatedBringSpec) {
                        androidx.compose.foundation.lazy.LazyRow(
                            state = relatedRowState,
                            horizontalArrangement = Arrangement.spacedBy(12.mpx),
                            contentPadding = PaddingValues(start = 14.mpx, end = 28.mpx, top = 16.mpx, bottom = 20.mpx),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                                        detailScope.launch {
                                            runCatching { detailListState.scrollToItem(0) }
                                            runCatching { playFocus.requestFocus() }
                                        }
                                        true
                                    } else false
                                }
                                .focusGroup(),
                        ) {
                            items(related, key = { it.id }) { rel ->
                                StagePoster(
                                    title = rel.name,
                                    rating = rel.rating?.takeIf { it > 0.0 }?.let(::vodRating),
                                    width = 186.mpx,
                                    height = 279.mpx,
                                    onClick = { onOpenRelated(rel) },
                                ) {
                                    VodPosterArt(rel.posterUrl, OwnTVIcon.MOVIES)
                                }
                            }
                        }
                        }
                    }
                }
            }
        }

        }

        if (showFullPlotDialog && !plot.isNullOrBlank()) {
            tv.own.owntv.ui.stage.StagePopup(
                onDismiss = { showFullPlotDialog = false },
                title = movie.name,
                width = 860.mpx,
            ) {
                Text(
                    text = plot.replace(Regex("""\s+"""), " ").trim(),
                    style = stageText(22f, 400).copy(lineHeight = 32.mpxSp),
                    color = StageColors.Text,
                )
            }
        }
        if (showVariantsPopup && variants.size > 1) {
            tv.own.owntv.ui.stage.StagePopup(
                onDismiss = { showVariantsPopup = false },
                title = "Servidores y calidades",
                width = 620.mpx,
            ) {
                variants.forEachIndexed { idx, v ->
                    val label = v.name?.takeIf { it.isNotBlank() }
                        ?: v.height?.let { "${it}p" }
                        ?: "Servidor ${idx + 1}"
                    val badge = listOfNotNull(
                        v.height?.let { "${it}p" }?.takeIf { !label.contains(it, ignoreCase = true) },
                        v.sourceFormat?.uppercase(),
                    ).joinToString(" · ").ifEmpty { null }
                    tv.own.owntv.ui.stage.StagePopupOption(
                        title = label,
                        value = badge,
                        chosen = v.video == movie.streamUrl,
                        onClick = {
                            showVariantsPopup = false
                            onPlayVariant(v)
                        },
                    )
                }
            }
        }
    }
}


@Composable
internal fun MovieOutlinedChip(
    text: String,
    icon: OwnTVIcon,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val shape = RoundedCornerShape(14.mpx)
    tv.own.owntv.ui.stage.StageSurface(
        onClick = onClick,
        radius = 14.mpx,
        focusStyle = tv.own.owntv.ui.stage.StageFocus.FX,
        idle = Modifier
            .background(if (active) Color(0xE0111622) else Color(0xD6161B26), shape)
            .border(
                1.4.mpx,
                if (active) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.28f),
                shape,
            ),
        modifier = modifier.height(44.mpx).widthIn(max = 260.mpx),
        contentAlignment = Alignment.Center,
    ) { focused ->
        val fg = when {
            focused -> StageColors.FxText
            active -> accent
            else -> StageColors.Text
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.mpx),
            horizontalArrangement = Arrangement.spacedBy(8.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OwnTVIcon(icon, fg, Modifier.size(18.mpx))
            Text(
                text = text,
                style = stageText(17, 700),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
