package app.done.dynamic.features.home

import coil3.request.allowHardware
import app.done.dynamic.ui.theme.stageTone
import app.done.dynamic.ui.stage.backdropLeftWash
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import app.done.dynamic.R
import app.done.dynamic.core.database.dao.TrendingDao
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.MovieEntity
import app.done.dynamic.core.database.entity.SeriesEntity
import app.done.dynamic.core.database.entity.MetadataCacheEntity
import app.done.dynamic.core.home.HeroItem
import app.done.dynamic.core.home.TrendingHomeItem
import app.done.dynamic.core.launcher.LauncherContinuationItem
import app.done.dynamic.core.metadata.MetadataImages
import app.done.dynamic.core.model.HomeLiveRowMode
import app.done.dynamic.core.model.HomeRow
import app.done.dynamic.core.model.HomeTrendingStyle
import app.done.dynamic.core.trending.ProviderVariantParser
import app.done.dynamic.features.shell.components.MediaDetailsScreen
import app.done.dynamic.features.shell.components.MediaDetailsUi
import app.done.dynamic.features.movies.MovieViewModel
import app.done.dynamic.features.series.SeriesViewModel
import app.done.dynamic.player.HeroPreviewEngine
import app.done.dynamic.ui.components.InAppToast
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.TrailerPlayerScreen
import app.done.dynamic.ui.components.rememberInAppToast
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StagePoster
import app.done.dynamic.ui.stage.StageStill
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.stage.StageTag
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.components.trapDownRightFocusExit
import app.done.dynamic.ui.components.trapRightFocusExit
import app.done.dynamic.ui.theme.dissolveEdges
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.mpxSp
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import java.util.Locale
import app.done.dynamic.ui.theme.gradientWash

/*
 * Home, Stage (hero, rows, pager). With Trending drawn full-bleed, the top of the screen
 * is the trending title over its dissolving backdrop, and Keep watching sits under it in large stills.
 * Once focus goes down into the rows, the hero folds into one line (eyebrow + title) and the rows move up.
 * Both states are one list, so the focused card is the same composable before and after the fold.
 */

/** The row gap; the headings' design positions below already include it. */
private val RowGap = 40.mpx

/** How far the full hero's text sits above the design's (`top: 170px`), and the rows with it: the
 *  top-left corner is empty, and the rows below are what the screen is short of. */
private val HeroLift = 60.mpx

/** Screen-top to the Keep watching heading under the full hero (`top: 744px`, less [HeroLift]), less the row gap. */
private val HeroHeight = 744.mpx - HeroLift - RowGap

/** Screen-top to the first row heading once the hero is folded (`top: 228px`), less the row gap. */
private val CompactHeroHeight = 228.mpx - RowGap

/** Where the rows start when there is no hero: just below the top-right cluster. */
private val NoHeroTop = 110.mpx

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    /** The shell's own Movies and Series view models: the trending menu downloads through them. */
    movieVm: MovieViewModel,
    seriesVm: SeriesViewModel,
    onPlayMovie: (movieId: Long, positionMs: Long) -> Unit,
    onPlayEpisode: (seriesId: Long, episodeId: Long, positionMs: Long) -> Unit,
    onPlayChannel: (channelId: Long, zapChannels: List<ChannelEntity>) -> Unit,
    onActivateTrending: (TrendingHomeItem, onUnavailable: () -> Unit) -> Unit,
    onOpenMovie: (MovieEntity) -> Unit,
    onOpenSeries: (SeriesEntity) -> Unit,
    onOpenTrendingSearch: (String) -> Unit,
    onChildFocused: () -> Unit,
    modifier: Modifier = Modifier,
    restoreFocus: Boolean = false,
    restoreTrendingSearchFocus: Boolean = false,
    onRestored: () -> Unit = {},
    previewEnabled: Boolean = true,
    firstRowFocusRequester: FocusRequester? = null,
    /** The content's left edge: beside the resting capsule (150), or 64 inside a docked rail's reserve. */
    contentStart: Dp = 150.mpx,
    /**
     * Hands the shell Home's own way in, for ▶ out of the rail: the control that last had focus, or Play.
     * (A plain request on the content area drills to the nearest card instead.) Null on leaving.
     */
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    /** Sports Hub: ▶ on a Live sports card opens its match page. */
    onOpenMatch: (app.done.dynamic.core.sports.model.Match) -> Unit = {},
    autoFocusToken: Int = 0,
    onHeaderVisibleChange: (Boolean) -> Unit = {},
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    // Asked for only while the row is switched on (Layout → Home rows); off costs nothing.
    val sportsCards = emptyList<Any>()
    val trendingUnavailableMessage = stringResource(R.string.home_trending_unavailable)
    val heroPreviewEngine = koinInject<HeroPreviewEngine>()
    val engineState by heroPreviewEngine.state.collectAsStateWithLifecycle()
    val isPreviewActive by vm.isPreviewActive.collectAsStateWithLifecycle()
    val lastInteractionMs by vm.lastHeroInteractionMs.collectAsStateWithLifecycle()
    val favoriteMovies by vm.favoriteMovieIds.collectAsStateWithLifecycle()
    val favoriteSeries by vm.favoriteSeriesIds.collectAsStateWithLifecycle()
    val homeMovieProgress by movieVm.movieProgress.collectAsStateWithLifecycle()
    val homeCompletedSeries by seriesVm.completedSeriesIds.collectAsStateWithLifecycle()
    val libraryLoadingTitles by vm.libraryLoadingTitles.collectAsStateWithLifecycle()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val homeScope = rememberCoroutineScope()
    val heroFocus = remember { FocusRequester() }
    val fallbackFocus = remember { FocusRequester() }
    val trendingPrimaryFocus = remember { FocusRequester() }
    val trendingTrailerFocus = remember { FocusRequester() }
    val trendingDetailsFocus = remember { FocusRequester() }
    val trendingVersionsFocus = remember { FocusRequester() }
    val trendingToast = rememberInAppToast()
    var trailerVideoKey by remember { mutableStateOf<String?>(null) }
    var trailerTitle by remember { mutableStateOf<String?>(null) }
    var detailsItem by remember { mutableStateOf<TrendingHomeItem?>(null) }
    var contextContinueHero by remember { mutableStateOf<HeroItem?>(null) }
    var contextContinuePoster by remember { mutableStateOf<Pair<LauncherContinuationItem, Boolean>?>(null) }
    val movieDownloads by movieVm.downloadStates.collectAsStateWithLifecycle()
    val alreadyDownloadedMessage = stringResource(R.string.content_already_downloaded)
    var detailsMetadata by remember { mutableStateOf<MetadataCacheEntity?>(null) }
    var detailsTmdbWins by remember { mutableStateOf(false) }
    // Focus is on the hero (its buttons or pager): the list must not scroll, and the hero stays unfolded.
    val heroFocused = remember { mutableStateOf(false) }
    // Focus has gone down into the rows: the hero folds into its one-line form.
    var inRows by remember { mutableStateOf(false) }
    val rowFirstFocusRequesters = remember { HomeRow.entries.associateWith { FocusRequester() } }
    // A Keep watching card plays its preview only after 3 s of continuous focus (the dwell below).
    var previewIndex by remember { mutableStateOf(-1) }
    var focusedHeroIndex by remember { mutableStateOf(-1) }
    val orderedRows = state.config.visibleOrder
    val hasCatalogRecs = state.recentFeatured.isNotEmpty() ||
        state.recentlyAddedMovies.isNotEmpty() ||
        state.recentlyAddedSeries.isNotEmpty()
    val heroVisible = HomeRow.HERO in orderedRows
    val hasNonHeroContent = orderedRows.any { it != HomeRow.HERO && rowHasData(it, state, sportsCards.size) }
    val showHeroFallback = false
    val renderRows = orderedRows.filter { rowCanRender(it, state, showHeroFallback, sportsCards.size) }
    val firstDataRow = renderRows.firstOrNull { it != HomeRow.HERO && rowHasData(it, state, sportsCards.size) }
    val showAllHiddenState = orderedRows.isEmpty()
    val showEmptyState = orderedRows.isNotEmpty() && renderRows.isEmpty() && !hasCatalogRecs
    // Lightweight solid "Recién agregados" top showcase (zero blur, zero animations, zero auto-rotate).
    val fullBleed = false
    val showRecentHero = state.recentFeatured.isNotEmpty()
    var activeFeaturedIndex by remember { mutableIntStateOf(0) }
    val featuredHeroFocus = remember { FocusRequester() }
    val posterHero = false
    var posterIndex by remember { mutableIntStateOf(0) }
    val rowFocusRequester: (HomeRow) -> FocusRequester? = { row ->
        if (row == renderRows.firstOrNull() && firstRowFocusRequester != null) {
            firstRowFocusRequester
        } else when (row) {
            HomeRow.TRENDING -> trendingPrimaryFocus
            HomeRow.HERO -> when {
                state.heroItems.isNotEmpty() -> heroFocus
                showHeroFallback -> fallbackFocus
                else -> null
            }
            else -> rowFirstFocusRequesters[row]
        }
    }
    val playFocus = rowFocusRequester(HomeRow.TRENDING) ?: trendingPrimaryFocus
    // The control that last had focus on Home, so ▶ out of the rail comes back to exactly it (rail
    // carry-over). Compose's own restorer cannot follow a card inside a lazy row inside a lazy column.
    var lastFocus by remember { mutableStateOf<FocusRequester?>(null) }
    val track: (FocusRequester) -> Unit = { lastFocus = it }
    var homeListFocused by remember { mutableStateOf(false) }
    var handledAutoFocusToken by remember { mutableIntStateOf(0) }
    val latestEntry by androidx.compose.runtime.rememberUpdatedState(
        lastFocus ?: when {
            fullBleed -> playFocus
            showRecentHero -> featuredHeroFocus
            else -> renderRows.firstOrNull()?.let(rowFocusRequester)
        },
    )
    DisposableEffect(onEntryHook) {
        onEntryHook?.invoke { latestEntry?.let { runCatching { it.requestFocus() }.getOrDefault(false) } ?: false }
        onDispose { onEntryHook?.invoke(null) }
    }

    val onNonHeroFocused = remember(vm, heroPreviewEngine) {
        {
            vm.setHeroFocused(false)
            heroPreviewEngine.stop()
            previewIndex = -1
            inRows = true
            onChildFocused()
        }
    }

    LaunchedEffect(focusedHeroIndex) {
        if (focusedHeroIndex != -1) return@LaunchedEffect
        // Focus moves between cards very quickly (old loses focus before new gains). Debounce the
        // "left the row" signal so the preview state does not flap while navigating within the row.
        kotlinx.coroutines.delay(40L)
        if (focusedHeroIndex != -1) return@LaunchedEffect
        vm.setHeroFocused(false)
        heroPreviewEngine.stop()
        previewIndex = -1
    }

    // Dwell-to-preview: only after 3 s of uninterrupted focus, so quick D-pad sweeps never start a video.
    LaunchedEffect(focusedHeroIndex) {
        val index = focusedHeroIndex
        if (index < 0) return@LaunchedEffect
        kotlinx.coroutines.delay(3_000L)
        if (focusedHeroIndex == index) previewIndex = index
    }

    LaunchedEffect(previewEnabled) {
        vm.setPreviewEnabled(previewEnabled)
        if (!previewEnabled) vm.stopPreview()
    }

    // The engine is an app-scoped singleton; make sure the preview can't outlive the Home screen.
    DisposableEffect(heroPreviewEngine) {
        onDispose { heroPreviewEngine.stop() }
    }

    // The fold: the list starts again at the top, so the rows sit right under the one-line hero.
    LaunchedEffect(inRows) {
        if (fullBleed) runCatching { listState.scrollToItem(0) }
    }

    LaunchedEffect(orderedRows, state.trendingItems, state.heroItems, state.recentLive, state.favoriteLive, state.recentGuide, state.favoriteGuide, state.continueMovies, state.continueSeries, state.favoriteMovies, state.favoriteSeries, restoreFocus, restoreTrendingSearchFocus) {
        if (orderedRows.isEmpty()) {
            if (restoreFocus) onRestored()
            return@LaunchedEffect
        }

        val targetRow = when {
            restoreTrendingSearchFocus && state.trendingItems.isNotEmpty() -> HomeRow.TRENDING
            restoreFocus && heroVisible && state.heroItems.isNotEmpty() -> HomeRow.HERO
            restoreFocus && showHeroFallback -> HomeRow.HERO
            restoreFocus -> firstDataRow
            else -> null
        }
        val targetIndex = targetRow?.let { renderRows.indexOf(it) } ?: 0
        runCatching { listState.scrollToItem(targetIndex.coerceAtLeast(0)) }

        // Only pull focus INTO the Home content when returning from the player (restoreFocus). On a cold
        // start or a tab switch, leave focus on the rail's Home item so the nav is immediately navigable.
        if (restoreFocus || restoreTrendingSearchFocus) {
            kotlinx.coroutines.delay(60)
            val focusTarget = when {
                restoreTrendingSearchFocus && state.trendingItems.isNotEmpty() -> trendingVersionsFocus
                showRecentHero -> featuredHeroFocus
                heroVisible && state.heroItems.isNotEmpty() -> rowFocusRequester(HomeRow.HERO)
                showHeroFallback -> rowFocusRequester(HomeRow.HERO)
                firstDataRow != null -> rowFocusRequester(firstDataRow)
                else -> null
            }
            if (focusTarget != null) runCatching { focusTarget.requestFocus() }
            onRestored()
        }
    }

    // v157: foco quieto en la barra superior al entrar/cambiar a Inicio (sin salto forzado a Ver ahora).

    // While the first load runs, nothing but the Stage background behind: not the empty state (which
    // would look wrong, and vanish, for a user who does have history), and no placeholder blocks.
    if (state.isLoading) return
    if (showAllHiddenState) {
        AllRowsHiddenState(modifier = modifier.fillMaxSize())
        return
    }
    if (showEmptyState) {
        val syncBusy by org.koin.compose.koinInject<app.done.dynamic.core.sync.SyncActivityTracker>().active.collectAsStateWithLifecycle()
        val epgBusy by org.koin.compose.koinInject<app.done.dynamic.core.sync.EpgActivityTracker>().active.collectAsStateWithLifecycle()
        var gracePeriodOver by remember { mutableStateOf(false) }
        LaunchedEffect(syncBusy.isNotEmpty(), epgBusy.isNotEmpty()) {
            if (syncBusy.isEmpty() && epgBusy.isEmpty()) {
                // Re-query Home immediately once sync/EPG settle so Home never stays stuck on the spinner.
                vm.refresh()
                kotlinx.coroutines.delay(1_500)
                vm.refresh()
                kotlinx.coroutines.delay(2_500)
                gracePeriodOver = true
            } else {
                gracePeriodOver = false
            }
        }
        if (libraryLoadingTitles > 0 || syncBusy.isNotEmpty() || epgBusy.isNotEmpty() || !gracePeriodOver) {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                app.done.dynamic.ui.components.DOneSpinner(sizeDp = 44)
            }
        } else {
            EmptyHomeState(modifier = modifier.fillMaxSize())
        }
        return
    }

    val hero = state.heroItems.getOrNull(state.activeHeroIndex)
    // Scroll only as far as the focused row needs to be fully on screen (focus on Favourite
    // channels leaves Keep watching and the folded title where they are). The TV default instead pins
    // the focused item a third of the way down, which slid the whole page up on every ▼. The hero
    // itself never scrolls.
    val density = LocalDensity.current
    val homeTopGuardPx = with(density) { 92.mpx.toPx() }
    val homeBottomGuardPx = with(density) { 40.mpx.toPx() }
    val homeBringIntoViewSpec = remember(homeTopGuardPx, homeBottomGuardPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                if (heroFocused.value) return 0f
                val leading = offset - homeTopGuardPx
                val trailing = offset + size - (containerSize - homeBottomGuardPx)
                return when {
                    leading >= 0f && trailing <= 0f -> 0f
                    leading < 0f || size > containerSize - homeTopGuardPx - homeBottomGuardPx -> leading
                    else -> trailing
                }
            }
        }
    }
    // The rows inside read the spec above too, and flush to the row's own edge the last card (scaled up,
    // with its ring) ran off the screen. Across a row, keep the card inside the row's padding instead:
    // [contentStart] before it, the 64 every row ends with after it.
    val rowBringIntoViewSpec = remember(contentStart, density) {
        val before = with(density) { contentStart.toPx() }
        val after = with(density) { 128.mpx.toPx() }
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val leading = offset - before
                val trailing = offset + size - (containerSize - after)
                return when {
                    leading >= 0f && trailing <= 0f -> 0f
                    leading < 0f || size > containerSize - before - after -> leading
                    else -> trailing
                }
            }
        }
    }
    val trendingItem = state.trendingItems.getOrNull(state.activeTrendingIndex)
        ?.takeIf { fullBleed && state.trendingItems.size >= TrendingDao.MIN_ELIGIBLE_ITEMS }
    val posterItem = state.trendingItems.getOrNull(posterIndex)
        ?.takeIf { posterHero && state.trendingItems.size >= TrendingDao.MIN_ELIGIBLE_ITEMS }
    // ▲ from the row right under a folded hero unfolds it and lands on Play — there is nothing focusable
    // in the one-line form for focus search to find.
    val hasVodKeepWatching = HomeRow.HERO in renderRows && state.heroItems.any { it !is HeroItem.LiveHero }
    val hasRecentlyAddedTop = !hasVodKeepWatching && (state.recentlyAddedMovies.isNotEmpty() || state.recentlyAddedSeries.isNotEmpty())
    val firstRowUnderHero = if (fullBleed) renderRows.getOrNull(1) else if (showRecentHero && !hasRecentlyAddedTop) renderRows.firstOrNull() else null
    val unfoldOnUp = Modifier.onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
            inRows = false
            homeScope.launch {
                listState.scrollToItem(0)
                kotlinx.coroutines.delay(30)
                runCatching { (if (showRecentHero) featuredHeroFocus else playFocus).requestFocus() }
            }
            true
        } else false
    }

    // The Stage page itself is painted by the shell, full width, so it also runs under a docked rail.
    val activeFeatured = state.recentFeatured.getOrNull(activeFeaturedIndex.coerceIn(0, (state.recentFeatured.size - 1).coerceAtLeast(0)))
    Box(modifier.fillMaxSize()) {
        trendingItem?.let { TrendingBackdrop(it, folded = inRows, modifier = Modifier.align(Alignment.TopEnd)) }
        posterItem?.let { TrendingBackdrop(it, folded = true, modifier = Modifier.align(Alignment.TopEnd)) }
        val carouselOnScreen by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60 }
        }
        LaunchedEffect(carouselOnScreen) {
            onHeaderVisibleChange(carouselOnScreen)
        }
        val homePreloadCtx = LocalPlatformContext.current
        LaunchedEffect(state.recentFeatured) {
            if (state.recentFeatured.isEmpty()) return@LaunchedEffect
            val loader = coil3.SingletonImageLoader.get(homePreloadCtx)
            state.recentFeatured.forEach { feat ->
                val u = feat.backdropUrl?.takeIf { it.isNotBlank() } ?: return@forEach
                loader.enqueue(
                    ImageRequest.Builder(homePreloadCtx)
                        .data(u)
                        .size(640, 360)
                        .scale(coil3.size.Scale.FIT)
                        .precision(coil3.size.Precision.INEXACT)
                        .memoryCacheKey("bg_hw_640_$u")
                        .allowHardware(true)
                        .build(),
                )
            }
        }
        if (showRecentHero && activeFeatured != null) {
            FeaturedHeroBackdrop(activeFeatured.backdropUrl, folded = !carouselOnScreen, modifier = Modifier.align(Alignment.TopEnd))
        }
        val combinedRecentlyAdded = remember(state.recentlyAddedMovies, state.recentlyAddedSeries) {
            fun normalizedAdded(ts: Long?): Long {
                val v = ts ?: 0L
                return if (v > 10_000_000_000L) v / 1000L else v
            }
            val merged = ArrayList<Pair<Long, Any>>(state.recentlyAddedMovies.size + state.recentlyAddedSeries.size)
            state.recentlyAddedMovies.forEach { merged.add(normalizedAdded(it.addedAt) to it) }
            state.recentlyAddedSeries.forEach { merged.add(normalizedAdded(it.addedAt) to it) }
            merged.sortWith(
                compareByDescending<Pair<Long, Any>> { it.first }
                    .thenBy { (_, item) ->
                        when (item) {
                            is MovieEntity -> item.sortOrder
                            is SeriesEntity -> item.sortOrder
                            else -> 0
                        }
                    }
                    .thenBy { (_, item) ->
                        when (item) {
                            is MovieEntity -> item.id
                            is SeriesEntity -> item.id
                            else -> 0L
                        }
                    },
            )
            merged.take(15).map { it.second }
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides homeBringIntoViewSpec) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .onFocusChanged { homeListFocused = it.hasFocus; if (it.hasFocus) onChildFocused() }
                    // ▶ out of the rail comes back to the card it left from (rail carry-over): every level
                    // of the list remembers its focused child. Trap Down/Right exits so fast scrolling
                    // never jumps out of Home into the rail or top bar.
                    .trapDownRightFocusExit()
                    .focusGroup(),
                state = listState,
                contentPadding = PaddingValues(top = if (fullBleed || posterItem != null || showRecentHero) 0.dp else NoHeroTop, bottom = 92.mpx),
                verticalArrangement = Arrangement.spacedBy(RowGap),
            ) {
                if (showRecentHero && activeFeatured != null) {
                    item(key = "featured_recent_carousel") {
                        val isFav = when (activeFeatured) {
                            is HomeFeaturedItem.Movie -> activeFeatured.movie.id in favoriteMovies
                            is HomeFeaturedItem.Series -> activeFeatured.series.id in favoriteSeries
                        }
                        val firstRowIsKeepWatching = renderRows.firstOrNull() == HomeRow.HERO && state.heroItems.any { it !is HeroItem.LiveHero }
                        LaunchedEffect(activeFeatured.stableKey) {
                            vm.resolveFeaturedLogo(activeFeatured)
                        }
                        val featuredMovieHero = (activeFeatured as? HomeFeaturedItem.Movie)?.let { mf ->
                            state.heroItems.filterIsInstance<HeroItem.MovieHero>()
                                .firstOrNull { it.movie.id == mf.movie.id }
                        }
                        val featuredMovieResumeMs = (activeFeatured as? HomeFeaturedItem.Movie)?.let { mf ->
                            featuredMovieHero?.positionMs
                                ?: state.continueMovies.firstOrNull { it.sourceItemId == mf.movie.id }?.positionMs
                                ?: 0L
                        } ?: 0L
                        val featuredMovieDurationMs = (activeFeatured as? HomeFeaturedItem.Movie)?.let { mf ->
                            featuredMovieHero?.durationMs?.takeIf { it > 0L }
                                ?: mf.movie.durationSecs?.takeIf { it > 0 }?.let { it * 1000L }
                                ?: 0L
                        } ?: 0L
                        val featuredSeriesHero = (activeFeatured as? HomeFeaturedItem.Series)?.let { sf ->
                            state.heroItems.filterIsInstance<HeroItem.SeriesHero>()
                                .firstOrNull { it.series.id == sf.series.id }
                        }
                        val primaryLabel = when (activeFeatured) {
                            is HomeFeaturedItem.Movie -> if (featuredMovieResumeMs >= 10_000L) {
                                val left = if (featuredMovieDurationMs > featuredMovieResumeMs) {
                                    timeLeftText(((featuredMovieDurationMs - featuredMovieResumeMs).coerceAtLeast(0L) + 59_999L) / 60_000L)
                                } else null
                                if (left != null) "Continuar · $left" else "Continuar"
                            } else "Ver ahora"
                            is HomeFeaturedItem.Series -> if (featuredSeriesHero != null) {
                                val ep = featuredSeriesHero.episode
                                when {
                                    featuredSeriesHero.positionMs >= 10_000L -> {
                                        val left = if (featuredSeriesHero.durationMs > featuredSeriesHero.positionMs) {
                                            timeLeftText(((featuredSeriesHero.durationMs - featuredSeriesHero.positionMs).coerceAtLeast(0L) + 59_999L) / 60_000L)
                                        } else null
                                        if (left != null) "Continuar T${ep.seasonNumber} E${ep.episodeNumber} · $left"
                                        else "Continuar T${ep.seasonNumber} E${ep.episodeNumber}"
                                    }
                                    ep.seasonNumber == 1 && ep.episodeNumber == 1 -> "Ver episodio 1"
                                    else -> "Ver T${ep.seasonNumber} E${ep.episodeNumber}"
                                }
                            } else {
                                "Ver episodio 1"
                            }
                        }
                        val secondaryLabel = when (activeFeatured) {
                            is HomeFeaturedItem.Movie -> "Ir a la película"
                            is HomeFeaturedItem.Series -> "Ir a la serie"
                        }
                        RecentlyAddedHeroCarousel(
                            item = activeFeatured,
                            logoUrl = state.featuredLogos[activeFeatured.stableKey],
                            items = state.recentFeatured,
                            activeIndex = activeFeaturedIndex.coerceIn(0, (state.recentFeatured.size - 1).coerceAtLeast(0)),
                            primaryLabel = primaryLabel,
                            secondaryLabel = secondaryLabel,
                            folded = false,
                            heroHeight = 580.mpx,
                            compactPlot = false,
                            start = contentStart,
                            primaryFocusRequester = featuredHeroFocus,
                            onNavigate = { activeFeaturedIndex = it },
                            onPlay = { f ->
                                when (f) {
                                    is HomeFeaturedItem.Movie -> onPlayMovie(f.movie.id, featuredMovieResumeMs)
                                    is HomeFeaturedItem.Series -> {
                                        if (featuredSeriesHero != null) {
                                            onPlayEpisode(f.series.id, featuredSeriesHero.episode.id, featuredSeriesHero.positionMs)
                                        } else {
                                            onPlayEpisode(f.series.id, 0L, 0L)
                                        }
                                    }
                                }
                            },
                            onOpenDetail = { f ->
                                when (f) {
                                    is HomeFeaturedItem.Movie -> onOpenMovie(f.movie)
                                    is HomeFeaturedItem.Series -> onOpenSeries(f.series)
                                }
                            },
                            track = track,
                            onFocusChanged = { focused ->
                                if (focused) {
                                    inRows = false
                                    vm.setHeroFocused(false)
                                    heroPreviewEngine.stop()
                                    previewIndex = -1
                                    onChildFocused()
                                    homeScope.launch { runCatching { listState.animateScrollToItem(0) } }
                                }
                            },
                        )
                    }
                }
                if (!hasVodKeepWatching && combinedRecentlyAdded.isNotEmpty()) {
                    item(key = "catalog_recently_added_top") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                            CatalogRecommendationRow(
                                title = "Agregados recientemente",
                                items = combinedRecentlyAdded,
                                key = { item ->
                                    when (item) {
                                        is MovieEntity -> item.id * 2L
                                        is SeriesEntity -> item.id * 2L + 1L
                                        else -> item.hashCode().toLong()
                                    }
                                },
                                name = { item ->
                                    when (item) {
                                        is MovieEntity -> item.name
                                        is SeriesEntity -> item.name
                                        else -> ""
                                    }
                                },
                                poster = { item ->
                                    when (item) {
                                        is MovieEntity -> item.posterUrl
                                        is SeriesEntity -> item.posterUrl
                                        else -> null
                                    }
                                },
                                rating = { item ->
                                    when (item) {
                                        is MovieEntity -> item.rating
                                        is SeriesEntity -> item.rating
                                        else -> null
                                    }
                                },
                                isFavorite = { item ->
                                    when (item) {
                                        is MovieEntity -> item.id in favoriteMovies
                                        is SeriesEntity -> item.id in favoriteSeries
                                        else -> false
                                    }
                                },
                                isWatched = { item ->
                                    when (item) {
                                        is MovieEntity -> homeMovieProgress[item.id]?.let { movieVm.isMovieCompleted(it) } == true
                                        is SeriesEntity -> item.id in homeCompletedSeries
                                        else -> false
                                    }
                                },
                                onItemLongClick = { item ->
                                    when (item) {
                                        is MovieEntity -> {
                                            val wasFav = item.id in favoriteMovies
                                            movieVm.toggleFavorite(item)
                                            trendingToast.show(if (wasFav) "Quitado de Mi lista · ${item.name}" else "Agregado a Mi lista · ${item.name}")
                                        }
                                        is SeriesEntity -> {
                                            val wasFav = item.id in favoriteSeries
                                            seriesVm.toggleFavorite(item)
                                            trendingToast.show(if (wasFav) "Quitado de Mi lista · ${item.name}" else "Agregado a Mi lista · ${item.name}")
                                        }
                                    }
                                },
                                start = contentStart,
                                onItemClick = { item ->
                                    when (item) {
                                        is MovieEntity -> onOpenMovie(item)
                                        is SeriesEntity -> onOpenSeries(item)
                                    }
                                },
                                onFocus = onNonHeroFocused,
                                track = track,
                                modifier = if (showRecentHero) unfoldOnUp else Modifier,
                            )
                        }
                    }
                }
                itemsIndexed(renderRows, key = { _, row -> row.name }) { index, row ->
                    val firstItemFocusRequester = rowFocusRequester(row)
                    // With no hero above it, the first row is the top of the page: back at it, show the page
                    // from the top. Bringing the focused card into view alone stopped as soon as the card
                    // showed, leaving the row's heading (Keep watching) cut off above the screen. A full-bleed
                    // or poster hero has its own way back up (see [unfoldOnUp]), so this stays out of its way.
                    val topRow = index == 0 && !fullBleed && posterItem == null && !showRecentHero
                    // The row right under a folded hero goes back to the top too, so the folded title
                    // shows above it again instead of being scrolled away.
                    val scrollsToTop = topRow || row == firstRowUnderHero
                    val toTop = Modifier.onFocusChanged { if (it.hasFocus) homeScope.launch { listState.animateScrollToItem(0) } }
                    val rowModifier = when {
                        row == firstRowUnderHero -> unfoldOnUp.then(toTop)
                        topRow -> toTop
                        else -> Modifier
                    }
                    // Focus entering a row also brings the whole row into view, heading included: the
                    // focused card alone stopped the list as soon as the card showed, so coming back up
                    // left each row's heading cut off above the screen. Not the Trending row, whose hero
                    // places itself, nor the rows that scroll the whole page back up instead. A Column, not a
                    // Box: the Posters layout's Trending item is two children, the folded title line and the
                    // poster row, and they must stack as they do directly in the list.
                    val rowArea = remember { BringIntoViewRequester() }
                    Column(
                        if (row == HomeRow.TRENDING || scrollsToTop) Modifier else Modifier
                            .bringIntoViewRequester(rowArea)
                            .onFocusChanged { if (it.hasFocus) homeScope.launch { rowArea.bringIntoView() } },
                    ) {
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                        when (row) {
                            HomeRow.TRENDING -> if (state.trendingItems.size < TrendingDao.MIN_ELIGIBLE_ITEMS) {
                                // Too few titles to be a "trending" row at all, so the row is not drawn.
                            } else if (!fullBleed || trendingItem == null) {
                                posterItem?.let { FoldedHeroLine(it, contentStart, height = CompactHeroHeight + RowGap) }
                                TrendingPosterRow(
                                    // Room for the focused poster's lift under the heading when the line sits above.
                                    headerGap = if (posterItem != null) 16.mpx else 0.dp,
                                    // Compose's one-line poster title is 10 px shorter than Chrome's (measured).
                                    bottomGap = if (posterItem != null) 10.mpx else 0.dp,
                                    onItemFocused = { posterIndex = it },
                                    title = row.displayTitle(),
                                    items = state.trendingItems,
                                    start = contentStart,
                                    onItemClick = { item ->
                                        onActivateTrending(item) {
                                            trendingToast.show(trendingUnavailableMessage)
                                            vm.refresh()
                                        }
                                    },
                                    isFavorite = { item ->
                                        when (item) {
                                            is TrendingHomeItem.Movie -> item.movie.id in favoriteMovies
                                            is TrendingHomeItem.Series -> item.series.id in favoriteSeries
                                        }
                                    },
                                    isWatched = { item ->
                                        when (item) {
                                            is TrendingHomeItem.Movie -> homeMovieProgress[item.movie.id]?.let { movieVm.isMovieCompleted(it) } == true
                                            is TrendingHomeItem.Series -> item.series.id in homeCompletedSeries
                                        }
                                    },
                                    onLongClick = { item ->
                                        val wasFav = when (item) {
                                            is TrendingHomeItem.Movie -> item.movie.id in favoriteMovies
                                            is TrendingHomeItem.Series -> item.series.id in favoriteSeries
                                        }
                                        val label = item.snapshot.localizedTitle
                                        vm.toggleTrendingFavorite(item)
                                        trendingToast.show(if (wasFav) "Quitado de Mi lista · $label" else "Agregado a Mi lista · $label")
                                    },
                                    onFocus = onNonHeroFocused,
                                    firstItemFocusRequester = firstItemFocusRequester ?: trendingPrimaryFocus,
                                    track = track,
                                )
                            } else {
                                val favourite = when (trendingItem) {
                                    is TrendingHomeItem.Movie -> trendingItem.movie.id in favoriteMovies
                                    is TrendingHomeItem.Series -> trendingItem.series.id in favoriteSeries
                                }
                                TrendingHero(
                                    item = trendingItem,
                                    items = state.trendingItems,
                                    activeIndex = state.activeTrendingIndex,
                                    extras = state.trendingExtras[trendingItem.stableKey] ?: TrendingExtras(),
                                    seasonCount = (trendingItem as? TrendingHomeItem.Series)?.let { state.trendingSeasonCounts[it.series.id] },
                                    favourite = favourite,
                                    folded = inRows,
                                    start = contentStart,
                                    primaryFocusRequester = playFocus,
                                    trailerFocusRequester = trendingTrailerFocus,
                                    detailsFocusRequester = trendingDetailsFocus,
                                    versionsFocusRequester = trendingVersionsFocus,
                                    onNavigate = vm::navigateTrending,
                                    onActivate = { item ->
                                        onActivateTrending(item) {
                                            trendingToast.show(trendingUnavailableMessage)
                                            vm.refresh()
                                        }
                                    },
                                    onTrailer = { item ->
                                        vm.stopPreview()
                                        trailerTitle = item.snapshot.localizedTitle
                                        trailerVideoKey = item.snapshot.trailerKey
                                    },
                                    onDetails = { item ->
                                        vm.stopPreview()
                                        homeScope.launch {
                                            val current = vm.revalidateTrendingItem(item) ?: return@launch
                                            val resolved = vm.resolveTrendingDetails(current)
                                            detailsMetadata = resolved.cache
                                            detailsTmdbWins = resolved.tmdbWins
                                            detailsItem = current
                                        }
                                    },
                                    onAllVersions = { item ->
                                        vm.stopPreview()
                                        onOpenTrendingSearch(item.snapshot.canonicalTitle)
                                    },
                                    onToggleFavourite = vm::toggleTrendingFavorite,
                                    track = track,
                                    onFocusChanged = { focused ->
                                        heroFocused.value = focused
                                        if (focused) {
                                            inRows = false
                                            vm.setHeroFocused(false)
                                            heroPreviewEngine.stop()
                                            previewIndex = -1
                                            onChildFocused()
                                        }
                                    },
                                )
                            }

                            HomeRow.HERO -> if (state.heroItems.isNotEmpty()) {
                                KeepWatchingRow(
                                    title = row.displayTitle(),
                                    items = state.heroItems.filterNot { it is HeroItem.LiveHero },
                                    big = fullBleed && !inRows,
                                    start = contentStart,
                                    metadata = state.heroMetadata,
                                    recentGuide = state.recentGuide,
                                    previewIndex = previewIndex,
                                    engine = heroPreviewEngine,
                                    engineState = engineState,
                                    firstFocusRequester = firstItemFocusRequester ?: heroFocus,
                                    onCardFocusChanged = { index, hasFocus ->
                                        if (hasFocus) {
                                            if (previewIndex != index) {
                                                heroPreviewEngine.stop() // stop the previous card's video first
                                                previewIndex = -1 // the dwell timer starts it again after 3 s
                                            }
                                            inRows = true
                                            focusedHeroIndex = index
                                            vm.onHeroUserNavigate(index)
                                            vm.setHeroFocused(true)
                                            onChildFocused()
                                        } else if (focusedHeroIndex == index) {
                                            focusedHeroIndex = -1
                                        }
                                    },
                                    onPlay = { item ->
                                        when (item) {
                                            is HeroItem.MovieHero -> onPlayMovie(item.movie.id, item.positionMs)
                                            is HeroItem.SeriesHero -> onPlayEpisode(item.series.id, item.episode.id, item.positionMs)
                                            is HeroItem.LiveHero -> onPlayChannel(item.channel.id, state.recentLive)
                                        }
                                    },
                                    onLongClick = { hero -> contextContinueHero = hero },
                                    track = track,
                                    modifier = rowModifier,
                                )
                            } else {
                                HeroFallbackPane(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = contentStart).then(rowModifier),
                                    focusRequester = firstItemFocusRequester ?: fallbackFocus,
                                    onChildFocused = onNonHeroFocused,
                                )
                            }

                            HomeRow.LIVE_SPORTS -> Unit

                            HomeRow.RECENT_CHANNELS -> HomeLiveRow(
                                title = row.displayTitle(),
                                mode = state.config.recentLiveMode,
                                channels = state.recentLive,
                                guide = state.recentGuide,
                                onChannelClick = onPlayChannel,
                                onFocus = onNonHeroFocused,
                                firstItemFocusRequester = firstItemFocusRequester,
                                start = contentStart,
                                track = track,
                                modifier = rowModifier.focusProperties {
                                    onEnter = {
                                        if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) {
                                            firstItemFocusRequester?.let {
                                                cancelFocusChange()
                                                runCatching { it.requestFocus() }
                                            }
                                        }
                                    }
                                },
                            )

                            HomeRow.FAVORITE_CHANNELS -> HomeLiveRow(
                                title = row.displayTitle(),
                                mode = state.config.favoriteLiveMode,
                                channels = state.favoriteLive,
                                guide = state.favoriteGuide,
                                onChannelClick = onPlayChannel,
                                onFocus = onNonHeroFocused,
                                firstItemFocusRequester = firstItemFocusRequester,
                                start = contentStart,
                                track = track,
                                modifier = rowModifier,
                            )

                            HomeRow.FAVORITE_MOVIES -> FavoritePosterRow(
                                title = row.displayTitle(),
                                items = state.favoriteMovies,
                                key = { it.id },
                                name = { it.name },
                                poster = { it.posterUrl },
                                start = contentStart,
                                onItemClick = onOpenMovie,
                                onFocus = onNonHeroFocused,
                                firstItemFocusRequester = firstItemFocusRequester,
                                track = track,
                                modifier = rowModifier,
                            )

                            HomeRow.FAVORITE_SERIES -> FavoritePosterRow(
                                title = row.displayTitle(),
                                items = state.favoriteSeries,
                                key = { it.id },
                                name = { it.name },
                                poster = { it.posterUrl },
                                start = contentStart,
                                onItemClick = onOpenSeries,
                                onFocus = onNonHeroFocused,
                                firstItemFocusRequester = firstItemFocusRequester,
                                track = track,
                                modifier = rowModifier,
                            )

                            HomeRow.CONTINUE_MOVIES -> ContinuePosterRow(
                                title = row.displayTitle(),
                                items = state.continueMovies,
                                start = contentStart,
                                onItemClick = { onPlayMovie(it.sourceItemId, it.positionMs) },
                                onLongClick = { contextContinuePoster = it to true },
                                onFocus = onNonHeroFocused,
                                firstItemFocusRequester = firstItemFocusRequester,
                                track = track,
                                modifier = rowModifier,
                            )

                            HomeRow.CONTINUE_SERIES -> ContinuePosterRow(
                                title = row.displayTitle(),
                                items = state.continueSeries,
                                start = contentStart,
                                onItemClick = { onPlayEpisode(0L, it.targetItemId, it.positionMs) },
                                onLongClick = { contextContinuePoster = it to false },
                                onFocus = onNonHeroFocused,
                                firstItemFocusRequester = firstItemFocusRequester,
                                track = track,
                                modifier = rowModifier,
                            )
                        }
                    }
                    }
                }
                if (!state.becauseWatchedTitle.isNullOrBlank() && state.becauseWatchedMovies.isNotEmpty()) {
                    item(key = "catalog_because_movies") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                            CatalogRecommendationRow(
                                title = "Porque viste ${state.becauseWatchedTitle}",
                                items = state.becauseWatchedMovies,
                                key = { it.id },
                                name = { it.name },
                                poster = { it.posterUrl },
                                rating = { it.rating },
                                isFavorite = { it.id in favoriteMovies },
                                isWatched = { homeMovieProgress[it.id]?.let { p -> movieVm.isMovieCompleted(p) } == true },
                                onItemLongClick = { m ->
                                    val wasFav = m.id in favoriteMovies
                                    movieVm.toggleFavorite(m)
                                    trendingToast.show(if (wasFav) "Quitado de Mi lista · ${m.name}" else "Agregado a Mi lista · ${m.name}")
                                },
                                start = contentStart,
                                onItemClick = onOpenMovie,
                                onFocus = onNonHeroFocused,
                                track = track,
                            )
                        }
                    }
                }
                if (!state.becauseWatchedSeriesTitle.isNullOrBlank() && state.becauseWatchedSeries.isNotEmpty()) {
                    item(key = "catalog_because_series") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                            CatalogRecommendationRow(
                                title = "Porque viste ${state.becauseWatchedSeriesTitle}",
                                items = state.becauseWatchedSeries,
                                key = { it.id },
                                name = { it.name },
                                poster = { it.posterUrl },
                                rating = { it.rating },
                                isFavorite = { it.id in favoriteSeries },
                                isWatched = { it.id in homeCompletedSeries },
                                onItemLongClick = { s ->
                                    val wasFav = s.id in favoriteSeries
                                    seriesVm.toggleFavorite(s)
                                    trendingToast.show(if (wasFav) "Quitado de Mi lista · ${s.name}" else "Agregado a Mi lista · ${s.name}")
                                },
                                start = contentStart,
                                onItemClick = onOpenSeries,
                                onFocus = onNonHeroFocused,
                                track = track,
                            )
                        }
                    }
                }
                if (hasVodKeepWatching && combinedRecentlyAdded.isNotEmpty()) {
                    item(key = "catalog_recently_added_combined") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                            CatalogRecommendationRow(
                                title = "Agregados recientemente",
                                items = combinedRecentlyAdded,
                                key = { item ->
                                    when (item) {
                                        is MovieEntity -> item.id * 2L
                                        is SeriesEntity -> item.id * 2L + 1L
                                        else -> item.hashCode().toLong()
                                    }
                                },
                                name = { item ->
                                    when (item) {
                                        is MovieEntity -> item.name
                                        is SeriesEntity -> item.name
                                        else -> ""
                                    }
                                },
                                poster = { item ->
                                    when (item) {
                                        is MovieEntity -> item.posterUrl
                                        is SeriesEntity -> item.posterUrl
                                        else -> null
                                    }
                                },
                                rating = { item ->
                                    when (item) {
                                        is MovieEntity -> item.rating
                                        is SeriesEntity -> item.rating
                                        else -> null
                                    }
                                },
                                isFavorite = { item ->
                                    when (item) {
                                        is MovieEntity -> item.id in favoriteMovies
                                        is SeriesEntity -> item.id in favoriteSeries
                                        else -> false
                                    }
                                },
                                isWatched = { item ->
                                    when (item) {
                                        is MovieEntity -> homeMovieProgress[item.id]?.let { movieVm.isMovieCompleted(it) } == true
                                        is SeriesEntity -> item.id in homeCompletedSeries
                                        else -> false
                                    }
                                },
                                onItemLongClick = { item ->
                                    when (item) {
                                        is MovieEntity -> {
                                            val wasFav = item.id in favoriteMovies
                                            movieVm.toggleFavorite(item)
                                            trendingToast.show(if (wasFav) "Quitado de Mi lista · ${item.name}" else "Agregado a Mi lista · ${item.name}")
                                        }
                                        is SeriesEntity -> {
                                            val wasFav = item.id in favoriteSeries
                                            seriesVm.toggleFavorite(item)
                                            trendingToast.show(if (wasFav) "Quitado de Mi lista · ${item.name}" else "Agregado a Mi lista · ${item.name}")
                                        }
                                    }
                                },
                                start = contentStart,
                                onItemClick = { item ->
                                    when (item) {
                                        is MovieEntity -> onOpenMovie(item)
                                        is SeriesEntity -> onOpenSeries(item)
                                    }
                                },
                                onFocus = onNonHeroFocused,
                                track = track,
                                modifier = if (showRecentHero && renderRows.isEmpty() && (state.becauseWatchedTitle.isNullOrBlank() || (state.becauseWatchedMovies.isEmpty() && state.becauseWatchedSeries.isEmpty()))) unfoldOnUp else Modifier,
                            )
                        }
                    }
                }
                if (state.topRatedMovies.isNotEmpty()) {
                    item(key = "catalog_top_movies") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                            CatalogRecommendationRow(
                                title = "Recomendadas · Películas",
                                items = state.topRatedMovies,
                                key = { it.id },
                                name = { it.name },
                                poster = { it.posterUrl },
                                rating = { it.rating },
                                isFavorite = { it.id in favoriteMovies },
                                isWatched = { homeMovieProgress[it.id]?.let { p -> movieVm.isMovieCompleted(p) } == true },
                                onItemLongClick = { m ->
                                    val wasFav = m.id in favoriteMovies
                                    movieVm.toggleFavorite(m)
                                    trendingToast.show(if (wasFav) "Quitado de Mi lista · ${m.name}" else "Agregado a Mi lista · ${m.name}")
                                },
                                start = contentStart,
                                onItemClick = onOpenMovie,
                                onFocus = onNonHeroFocused,
                                track = track,
                            )
                        }
                    }
                }
                if (state.topRatedSeries.isNotEmpty()) {
                    item(key = "catalog_top_series") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rowBringIntoViewSpec) {
                            CatalogRecommendationRow(
                                title = "Recomendadas · Series",
                                items = state.topRatedSeries,
                                key = { it.id },
                                name = { it.name },
                                poster = { it.posterUrl },
                                rating = { it.rating },
                                isFavorite = { it.id in favoriteSeries },
                                isWatched = { it.id in homeCompletedSeries },
                                onItemLongClick = { s ->
                                    val wasFav = s.id in favoriteSeries
                                    seriesVm.toggleFavorite(s)
                                    trendingToast.show(if (wasFav) "Quitado de Mi lista · ${s.name}" else "Agregado a Mi lista · ${s.name}")
                                },
                                start = contentStart,
                                onItemClick = onOpenSeries,
                                onFocus = onNonHeroFocused,
                                track = track,
                            )
                        }
                    }
                }
            }
        }
        // While a large playlist keeps loading in the background, say so where Now Trending will appear:
        // an empty top of Home with no explanation reads as broken. Only at the top of the list, so the
        // rows never scroll under it, and gone once Trending shows or the library is whole. Trending is
        // promised only while its row is switched on.
        val atTop by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
        }
        if (libraryLoadingTitles > 0 && state.trendingItems.size < TrendingDao.MIN_ELIGIBLE_ITEMS && atTop) {
            LibraryLoadingBanner(
                libraryLoadingTitles,
                trendingOn = HomeRow.TRENDING in orderedRows,
                modifier = Modifier.align(Alignment.TopStart).padding(start = contentStart, top = 40.mpx),
            )
        }
    }

    // The preview starts after the card has settled, so decoder setup does not compete with the focus
    // lift. A trailer counts as "not previewing": leaving the preview decoding behind the trailer window
    // costs a second video pipeline for a picture nobody can see.
    LaunchedEffect(isPreviewActive, hero, previewIndex, focusedHeroIndex, lastInteractionMs, trailerVideoKey) {
        if (!isPreviewActive || trailerVideoKey != null || hero == null || previewIndex < 0 ||
            focusedHeroIndex != previewIndex
        ) {
            heroPreviewEngine.stop()
            return@LaunchedEffect
        }

        val scheduledIndex = previewIndex
        val scheduledHero = hero
        val interactionStamp = lastInteractionMs

        heroPreviewEngine.stop()
        kotlinx.coroutines.delay(520L)
        if (!isPreviewActive || interactionStamp != lastInteractionMs) return@LaunchedEffect
        if (focusedHeroIndex != scheduledIndex || previewIndex != scheduledIndex) return@LaunchedEffect
        if (scheduledHero != state.heroItems.getOrNull(state.activeHeroIndex)) return@LaunchedEffect

        vm.startPreview(scheduledHero)
    }

    trailerVideoKey?.let { key ->
        TrailerPlayerScreen(videoKey = key, title = trailerTitle) {
            trailerVideoKey = null
            homeScope.launch {
                kotlinx.coroutines.delay(60)
                runCatching { trendingTrailerFocus.requestFocus() }
            }
        }
    }
    detailsItem?.let { item ->
        MediaDetailsScreen(details = item.toDetailsUi(detailsMetadata, detailsTmdbWins), onExit = {
            detailsItem = null
            detailsMetadata = null
            homeScope.launch {
                kotlinx.coroutines.delay(60)
                runCatching { trendingDetailsFocus.requestFocus() }
            }
        })
    }
    contextContinueHero?.let { hero ->
        val title = when (hero) {
            is HeroItem.MovieHero -> hero.item.title
            is HeroItem.SeriesHero -> hero.series.name
            is HeroItem.LiveHero -> hero.channel.name
        }
        val subtitle = when (hero) {
            is HeroItem.MovieHero -> "Película · Continuar viendo"
            is HeroItem.SeriesHero -> "Serie · T${hero.episode.seasonNumber} E${hero.episode.episodeNumber}"
            is HeroItem.LiveHero -> "TV en vivo"
        }
        app.done.dynamic.ui.stage.StagePopup(
            onDismiss = { contextContinueHero = null },
            title = title,
            body = subtitle,
            width = 620.mpx,
        ) {
            when (hero) {
                is HeroItem.MovieHero -> {
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Ir a la ficha",
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.INFO) },
                        onClick = {
                            contextContinueHero = null
                            onOpenMovie(hero.movie)
                        },
                    )
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Marcar como vista",
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.CHECK) },
                        onClick = {
                            contextContinueHero = null
                            movieVm.markMovieWatched(hero.movie)
                            vm.refresh()
                            homeScope.launch {
                                kotlinx.coroutines.delay(140)
                                if (!runCatching { heroFocus.requestFocus() }.getOrDefault(false)) {
                                    runCatching { featuredHeroFocus.requestFocus() }
                                }
                            }
                        },
                    )
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Quitar de Continuar viendo",
                        danger = true,
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.TRASH, StageColors.Danger) },
                        onClick = {
                            contextContinueHero = null
                            movieVm.removeFromHistory(hero.movie.id)
                            vm.refresh()
                            homeScope.launch {
                                kotlinx.coroutines.delay(140)
                                if (!runCatching { heroFocus.requestFocus() }.getOrDefault(false)) {
                                    runCatching { featuredHeroFocus.requestFocus() }
                                }
                            }
                        },
                    )
                }
                is HeroItem.SeriesHero -> {
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Ir a la serie",
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.INFO) },
                        onClick = {
                            contextContinueHero = null
                            onOpenSeries(hero.series)
                        },
                    )
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Marcar episodio como visto",
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.CHECK) },
                        onClick = {
                            contextContinueHero = null
                            seriesVm.markEpisodeWatched(hero.episode)
                            vm.refresh()
                            homeScope.launch {
                                kotlinx.coroutines.delay(140)
                                if (!runCatching { heroFocus.requestFocus() }.getOrDefault(false)) {
                                    runCatching { featuredHeroFocus.requestFocus() }
                                }
                            }
                        },
                    )
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = "Quitar de Continuar viendo",
                        danger = true,
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.TRASH, StageColors.Danger) },
                        onClick = {
                            contextContinueHero = null
                            seriesVm.removeFromHistory(hero.series.id)
                            vm.refresh()
                            homeScope.launch {
                                kotlinx.coroutines.delay(140)
                                if (!runCatching { heroFocus.requestFocus() }.getOrDefault(false)) {
                                    runCatching { featuredHeroFocus.requestFocus() }
                                }
                            }
                        },
                    )
                }
                is HeroItem.LiveHero -> Unit
            }
        }
    }
    contextContinuePoster?.let { (item, isMovie) ->
        app.done.dynamic.ui.stage.StagePopup(
            onDismiss = { contextContinuePoster = null },
            title = item.title,
            body = if (isMovie) "Película · Continuar viendo" else "Serie · Continuar viendo",
            width = 620.mpx,
        ) {
            app.done.dynamic.ui.stage.StagePopupOption(
                title = "Continuar viendo",
                leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.PLAY) },
                onClick = {
                    contextContinuePoster = null
                    if (isMovie) onPlayMovie(item.sourceItemId, item.positionMs)
                    else onPlayEpisode(0L, item.targetItemId, item.positionMs)
                },
            )
            app.done.dynamic.ui.stage.StagePopupOption(
                title = "Marcar como visto",
                leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.CHECK) },
                onClick = {
                    contextContinuePoster = null
                    if (isMovie) movieVm.markMovieWatchedById(item.sourceItemId)
                    else seriesVm.markEpisodeWatchedById(item.targetItemId)
                    vm.refresh()
                },
            )
            app.done.dynamic.ui.stage.StagePopupOption(
                title = "Quitar de Continuar viendo",
                danger = true,
                leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.TRASH, StageColors.Danger) },
                onClick = {
                    contextContinuePoster = null
                    if (isMovie) movieVm.removeFromHistory(item.sourceItemId)
                    else seriesVm.removeFromHistory(item.sourceItemId)
                    vm.refresh()
                },
            )
        }
    }
    // "Download all episodes" from the trending menu asks first, as it does on the Series page.
    seriesVm.bulkDownloadAsk.collectAsStateWithLifecycle().value?.let { ask ->
        app.done.dynamic.features.settings.ConfirmDialog(
            title = pluralStringResource(R.plurals.content_download_episodes_confirm, ask.episodes, ask.episodes),
            message = stringResource(R.string.content_download_episodes_confirm_message),
            onConfirm = { seriesVm.answerBulkDownload(true) },
            onDismiss = { seriesVm.answerBulkDownload(false) },
            confirmLabel = R.string.content_download,
        )
    }
    InAppToast(trendingToast)
}

private fun rowHasData(row: HomeRow, state: HomeUiState, sportsCards: Int): Boolean = when (row) {
    HomeRow.TRENDING -> state.trendingItems.size >= TrendingDao.MIN_ELIGIBLE_ITEMS
    HomeRow.LIVE_SPORTS -> false
    HomeRow.HERO -> state.heroItems.any { it !is HeroItem.LiveHero }
    // v157: Inicio de VODs muestra solo Peliculas y Series (Canales favoritos/recientes viven en TV en vivo y Mi lista).
    HomeRow.RECENT_CHANNELS -> false
    HomeRow.FAVORITE_CHANNELS -> false
    // Movies & Series favorites now live exclusively in the dedicated "Mi Lista" tab.
    HomeRow.FAVORITE_MOVIES -> false
    HomeRow.FAVORITE_SERIES -> false
    // Discarded below: Movies & Series continuation now live exclusively in the top "Seguir viendo" row.
    HomeRow.CONTINUE_MOVIES -> false
    HomeRow.CONTINUE_SERIES -> false
}

private fun rowCanRender(row: HomeRow, state: HomeUiState, showHeroFallback: Boolean, sportsCards: Int): Boolean =
    when (row) {
        HomeRow.HERO -> state.heroItems.any { it !is HeroItem.LiveHero } || showHeroFallback
        else -> rowHasData(row, state, sportsCards)
    }

private fun HeroItem.heroKey(): String = when (this) {
    is HeroItem.MovieHero -> "movie:${movie.id}"
    is HeroItem.SeriesHero -> "episode:${episode.id}"
    is HeroItem.LiveHero -> "live:${channel.id}"
}

private fun trendingBackdrop(item: TrendingHomeItem): String? =
    MetadataImages.backdrop(item.snapshot.backdropPath, size = "w780")
        ?: when (item) {
            is TrendingHomeItem.Movie -> item.movie.backdropUrl ?: item.movie.posterUrl
            is TrendingHomeItem.Series -> item.series.backdropUrl ?: item.series.posterUrl
        }

/** A rating as the design writes it: one decimal, in the user's number format ("8.4", "8,4"). */
private fun ratingText(rating: Double): String = String.format(Locale.getDefault(), "%.1f", rating)

/**
 * `.fadeimg` behind the hero: right-aligned, 1500 of the 1920 width at 16:9, dissolving into the page on
 * its left (34%) and bottom (38%), with the 70% → 0 wash across its left 60% so the title always reads.
 * Folded, it is 560 high at 55%, without the wash.
 */
@Composable
private fun TrendingBackdrop(item: TrendingHomeItem, folded: Boolean, modifier: Modifier = Modifier) {
    val url = trendingBackdrop(item) ?: return
    BoxWithConstraints(modifier.fillMaxWidth(1500f / 1920f)) {
        val height = maxWidth * (if (folded) 560f else 844f) / 1500f
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .alpha(if (folded) 0.55f else 1f)
                .dissolveEdges(start = 0.34f, bottom = 0.38f, wash = StageColors.Wash),
        ) {
            val heroCtx = LocalPlatformContext.current
            val heroReq = remember(url, heroCtx) {
                ImageRequest.Builder(heroCtx)
                    .data(url)
                    .size(640, 360)
                    .precision(coil3.size.Precision.INEXACT)
                    .memoryCacheKey("bg_hw_640_$url")
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(model = heroReq, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (!folded) {
                Box(Modifier.fillMaxSize().backdropLeftWash(0f to 0.70f, 0.30f to 0.35f, 0.60f to 0f, 1f to 0f))
            }
        }
    }
}

/** "↗ #3 in Trending · Movies": 18/700 in the accent. */
@Composable
private fun TrendingEyebrow(item: TrendingHomeItem, withTag: Boolean) {
    val accent = stageAccent.accent
    Row(horizontalArrangement = Arrangement.spacedBy(10.mpx), verticalAlignment = Alignment.CenterVertically) {
        DOneIcon(DOneIcon.TREND, tint = accent, modifier = Modifier.size(18.mpx))
        Text(
            stringResource(
                R.string.home_trending_rank,
                item.snapshot.trendingRank,
                stringResource(if (item is TrendingHomeItem.Movie) R.string.common_nav_movies else R.string.common_nav_series),
            ),
            style = stageText(18, 700, 0.02f.em()), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (withTag) {
            Spacer(Modifier.width(6.mpx))
            StageTag(stringResource(R.string.home_trending_in_playlist))
        }
    }
}

/**
 * Reports this control to Home when it takes focus, as the place ▶ out of the rail returns to. Pass the
 * control's own [requester] when it already has one; otherwise one is made for it.
 */
@Composable
internal fun Modifier.tracked(requester: FocusRequester? = null, track: (FocusRequester) -> Unit): Modifier {
    val own = remember { FocusRequester() }
    return (if (requester == null) focusRequester(own) else this)
        .onFocusChanged { if (it.hasFocus) track(requester ?: own) }
}

private fun Float.em() = androidx.compose.ui.unit.TextUnit(this, androidx.compose.ui.unit.TextUnitType.Em)

@Composable
private fun TrendingHero(
    item: TrendingHomeItem,
    items: List<TrendingHomeItem>,
    activeIndex: Int,
    extras: TrendingExtras,
    seasonCount: Int?,
    favourite: Boolean,
    folded: Boolean,
    start: Dp,
    primaryFocusRequester: FocusRequester,
    trailerFocusRequester: FocusRequester,
    detailsFocusRequester: FocusRequester,
    versionsFocusRequester: FocusRequester,
    onNavigate: (Int) -> Unit,
    onActivate: (TrendingHomeItem) -> Unit,
    onTrailer: (TrendingHomeItem) -> Unit,
    onDetails: (TrendingHomeItem) -> Unit,
    onAllVersions: (TrendingHomeItem) -> Unit,
    onToggleFavourite: (TrendingHomeItem) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    track: (FocusRequester) -> Unit,
) {
    var heroHasFocus by remember { mutableStateOf(false) }
    var resetClock by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    val intervalMs = 10_000L

    fun navigate(index: Int) {
        onNavigate(index)
        progress = 0f
        resetClock++
    }

    // The automatic advance, every 10 s. It waits while the hero holds focus, so the title never changes
    // under the user's finger — and, folded, nothing of it is on screen to advance.
    // Auto-rotation timer disabled in D ONE solid mode (zero 80ms loop / zero idle GPU recompositions).

    if (folded) {
        FoldedHeroLine(item, start)
        return
    }

    val snapshot = item.snapshot
    val quality = ProviderVariantParser.displaySignals(snapshot.providerRawName).quality.label
    val runtime = when (item) {
        is TrendingHomeItem.Movie -> item.movie.durationSecs?.takeIf { it >= 60 }?.let { durationText(it / 60L) }
        is TrendingHomeItem.Series -> seasonCount?.let { pluralStringResource(R.plurals.home_trending_seasons, it, it) }
    }
    val meta = listOfNotNull(
        snapshot.year?.toString(),
        extras.genres.take(2).joinToString(", ").ifBlank { null },
        runtime,
    )
    var titleLines by remember(snapshot.localizedTitle) { mutableIntStateOf(1) }

    Box(
        Modifier
            .fillMaxWidth()
            .height(HeroHeight)
            .onFocusChanged {
                heroHasFocus = it.hasFocus
                onFocusChanged(it.hasFocus)
            }
            .focusRestorer()
            .focusGroup(),
    ) {
        // Never squeezed by the fixed height: a child that did not fit would be measured to nothing.
        Column(
            Modifier.padding(start = start, top = 170.mpx - HeroLift).width(900.mpx)
                .wrapContentHeight(Alignment.Top, unbounded = true),
        ) {
            TrendingEyebrow(item, withTag = true)
            // 18 in the design; Compose's trimmed 112 line box starts its glyphs 10 px lower than
            // Chrome's `line-height: 1` box (measured on the TV).
            Spacer(Modifier.height(8.mpx))
            // The title art when TMDB has it, as the films and series hero do; the text title otherwise,
            // and if the art fails to load. 170 high, the room the films hero gives it.
            var logoFailed by remember(extras.logoUrl) { mutableStateOf(false) }
            val showLogo = !extras.logoUrl.isNullOrBlank() && !logoFailed
            if (showLogo) {
                app.done.dynamic.ui.stage.StageTitleArt(
                    url = extras.logoUrl,
                    contentDescription = snapshot.localizedTitle,
                    onFailed = { logoFailed = true },
                    modifier = Modifier.fillMaxWidth().height(170.mpx),
                )
            } else {
                Text(
                    snapshot.localizedTitle,
                    style = stageText(112, 800, (-3).mpxSp).copy(
                        lineHeight = 112.mpxSp,
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                    ),
                    color = StageColors.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { titleLines = it.lineCount },
                )
            }
            Spacer(Modifier.height(18.mpx))
            Row(horizontalArrangement = Arrangement.spacedBy(16.mpx), verticalAlignment = Alignment.CenterVertically) {
                val metaStyle = stageText(21, 600)
                val metaColor = stageTone(Color(0xFFD3DCD8), StageColors.Body)
                meta.forEachIndexed { i, part ->
                    if (i > 0) Text("•", style = metaStyle, color = metaColor.copy(alpha = 0.4f))
                    Text(part, style = metaStyle, color = metaColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                snapshot.rating?.let { rating ->
                    if (meta.isNotEmpty()) Text("•", style = metaStyle, color = metaColor.copy(alpha = 0.4f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.mpx), verticalAlignment = Alignment.CenterVertically) {
                        Text("★", style = stageText(20, 700), color = StageColors.RatingStar)
                        Text(ratingText(rating), style = stageText(20, 700), color = StageColors.RatingStar)
                    }
                }
                quality?.let { StageTag(it) }
            }
            snapshot.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                Spacer(Modifier.height(20.mpx))
                Text(
                    overview,
                    style = stageText(22, 400).copy(lineHeight = (22 * 1.55f).mpxSp),
                    color = StageColors.Body,
                    // Four lines as drawn; a title that needs a second line (112 high) takes three of
                    // them, so the pager still ends above the Keep watching heading.
                    // The title art is 170 high, 58 more than one title line, so it costs two of them.
                    maxLines = if (titleLines > 1) 1 else if (showLogo) 2 else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 760.mpx),
                )
            }
            Spacer(Modifier.height(36.mpx))
            Row(horizontalArrangement = Arrangement.spacedBy(14.mpx), verticalAlignment = Alignment.CenterVertically) {
                val isMovie = item is TrendingHomeItem.Movie
                // The labelled buttons get what the two round ones leave, as one group: long French or
                // German labels otherwise took the whole row and Info and ♥ got none (#4). Inside the group
                // each keeps its own width; only when they do not all fit does the last one shorten to "…".
                Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(14.mpx), verticalAlignment = Alignment.CenterVertically) {
                    StageButton(
                        text = stringResource(if (isMovie) R.string.home_trending_play else R.string.home_trending_open_episodes),
                        onClick = { onActivate(item) },
                        icon = if (isMovie) DOneIcon.PLAY else DOneIcon.SERIES,
                        iconFilled = isMovie,
                        modifier = Modifier.focusRequester(primaryFocusRequester).tracked(primaryFocusRequester, track),
                    )
                    if (!snapshot.trailerKey.isNullOrBlank()) {
                        StageButton(
                            text = stringResource(R.string.home_trending_trailer),
                            onClick = { onTrailer(item) },
                            icon = DOneIcon.PLAY_CIRCLE,
                            modifier = Modifier.focusRequester(trailerFocusRequester).tracked(trailerFocusRequester, track),
                        )
                    }
                    StageButton(
                        text = stringResource(R.string.home_trending_all_versions),
                        onClick = { onAllVersions(item) },
                        icon = DOneIcon.LAYERS,
                        trailing = extras.versions.takeIf { it > 1 }?.toString(),
                        modifier = Modifier.focusRequester(versionsFocusRequester).tracked(versionsFocusRequester, track),
                    )
                }
                StageButton(
                    text = null,
                    onClick = { onDetails(item) },
                    icon = DOneIcon.INFO,
                    round = true,
                    modifier = Modifier.focusRequester(detailsFocusRequester).tracked(detailsFocusRequester, track),
                )
                StageButton(
                    text = null,
                    onClick = { onToggleFavourite(item) },
                    icon = DOneIcon.FAVORITE,
                    iconFilled = favourite,
                    round = true,
                    modifier = Modifier.tracked(track = track),
                )
            }
            Spacer(Modifier.height(32.mpx))
            TrendingPager(
                count = items.size,
                activeIndex = activeIndex,
                progress = progress,
                onNavigate = ::navigate,
                modifier = Modifier.tracked(track = track),
            )
        }
    }
}

/** The hero folded to its eyebrow and a 60/800 title, nothing focusable. */
@Composable
private fun FoldedHeroLine(item: TrendingHomeItem, start: Dp, height: Dp = CompactHeroHeight) {
    Box(Modifier.fillMaxWidth().height(height).padding(start = start, top = 64.mpx)) {
        Column {
            TrendingEyebrow(item, withTag = false)
            // 8 in the design; Compose's 60 px line box starts its glyphs 13 px higher than
            // Chrome's (measured on the TV).
            Spacer(Modifier.height(21.mpx))
            Text(
                item.snapshot.localizedTitle,
                style = stageText(60, 800, (-1.5).mpxSp), color = StageColors.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 1100.mpx),
            )
        }
    }
}

/**
 * The segmented progress under the hero buttons, one segment per trending title. The current one is
 * 70 wide and fills over the 10 s; the ones before it are full. ▼ from the buttons focuses it (the FX
 * look, current segment in the focus colour) and ◀ ▶ then change the title directly — see
 * [trendingPagerTarget].
 */
@Composable
private fun TrendingPager(count: Int, activeIndex: Int, progress: Float, onNavigate: (Int) -> Unit, modifier: Modifier = Modifier) {
    val a = stageAccent
    StageSurface(
        onClick = {},
        radius = 18.mpx,
        focusStyle = StageFocus.FX,
        modifier = modifier
            .offset(x = (-14).mpx)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val delta = when (e.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onPreviewKeyEvent false
                }
                trendingPagerTarget(activeIndex, count, delta)?.let { onNavigate(it); true } ?: false
            },
    ) { focused ->
        Row(
            modifier = Modifier.padding(horizontal = 14.mpx, vertical = 10.mpx),
            horizontalArrangement = Arrangement.spacedBy(10.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(count) { i ->
                val isActive = i == activeIndex
                Box(
                    Modifier
                        .size(if (isActive) 10.mpx else 7.mpx)
                        .background(
                            color = when {
                                isActive && focused -> a.focus
                                isActive -> a.accent
                                focused -> Color.White.copy(alpha = 0.48f)
                                else -> Color.White.copy(alpha = 0.26f)
                            },
                            shape = androidx.compose.foundation.shape.CircleShape,
                        ),
                )
            }
        }
    }
}

/**
 * Keep watching: 16:9 stills, 384 × 216 under the full hero, 336 × 189 once folded. After 3 s on a
 * card its preview plays inside the still (the card does not widen, nothing is drawn over it).
 */
@Composable
private fun KeepWatchingRow(
    title: String,
    items: List<HeroItem>,
    big: Boolean,
    start: Dp,
    metadata: Map<String, HomeHeroMetadata>,
    recentGuide: app.done.dynamic.core.home.GuideSliceState,
    previewIndex: Int,
    engine: HeroPreviewEngine,
    engineState: HeroPreviewEngine.State,
    firstFocusRequester: FocusRequester,
    onCardFocusChanged: (index: Int, hasFocus: Boolean) -> Unit,
    onPlay: (HeroItem) -> Unit,
    onLongClick: (HeroItem) -> Unit = {},
    track: (FocusRequester) -> Unit,
    modifier: Modifier = Modifier,
) {
    val w = if (big) 384 else 356
    val h = if (big) 216 else 200
    // A keyed row keeps its scroll on the first card it showed. When what was just watched moves to the
    // front, that left the new first card off-screen to the left and focus on the second: the channel the
    // user came back from looked gone from the row. A new first card brings the row back to its start.
    // Focus goes with it: coming back from the player, Home focuses the first card before the row has
    // reordered, so focus stayed on that card wherever the reorder moved it, not on what was just watched.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val firstKey = items.firstOrNull()?.heroKey()
    var rowHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(firstKey) {
        if (listState.firstVisibleItemIndex != 0) listState.scrollToItem(0)
        if (rowHasFocus) runCatching { firstFocusRequester.requestFocus() }
    }
    Column(modifier) {
        HomeRowHeader(title, small = if (big) null else items.size.toString(), start = start, big = big)
        Spacer(Modifier.height(10.mpx))
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy((if (big) 24 else 20).mpx),
            contentPadding = PaddingValues(start = start, end = 128.mpx, top = 22.mpx, bottom = 46.mpx),
            modifier = Modifier.onFocusChanged { rowHasFocus = it.hasFocus }.trapRightFocusExit().focusRestorer().focusGroup(),
        ) {
            itemsIndexed(items, key = { _, item -> item.heroKey() }) { index, item ->
                val meta = metadata[item.heroKey()]
                val liveNowMs = System.currentTimeMillis()
                val liveProg = if (item is HeroItem.LiveHero) {
                    recentGuide.programmes[item.channel.id].orEmpty()
                        .firstOrNull { liveNowMs in it.startMs until it.stopMs }
                } else null
                val still = when (item) {
                    is HeroItem.MovieHero -> {
                        val otvBg = app.done.dynamic.core.parser.OtvMetadataStore
                            .findForItem(item.movie.streamUrl, item.movie.name, "movie")
                            ?.let { it.bgUrl?.takeIf { u -> u.isNotBlank() } ?: it.backdropUrl?.takeIf { u -> u.isNotBlank() } }
                        homeStill(meta?.backdropUrl ?: otvBg, item.movie.backdropUrl, item.movie.posterUrl, null)
                    }
                    is HeroItem.SeriesHero -> {
                        val otvBg = app.done.dynamic.core.parser.OtvMetadataStore
                            .findByTitle("series", item.series.name)
                            ?.let { it.bgUrl?.takeIf { u -> u.isNotBlank() } ?: it.backdropUrl?.takeIf { u -> u.isNotBlank() } }
                        homeStill(item.episode.imageUrl?.takeIf { it.isNotBlank() } ?: meta?.backdropUrl ?: otvBg, item.series.backdropUrl, item.series.posterUrl, null)
                    }
                    is HeroItem.LiveHero -> homeStill(null, null, null, item.channel.logoUrl)
                }
                val liveProgress = liveProg?.let { p ->
                    val span = (p.stopMs - p.startMs).coerceAtLeast(1L)
                    ((liveNowMs - p.startMs).toFloat() / span).coerceIn(0f, 1f)
                }
                val cardLine = if (item is HeroItem.LiveHero && liveProg != null) {
                    val left = timeLeftText(((liveProg.stopMs - liveNowMs).coerceAtLeast(0L) + 59_999L) / 60_000L)
                    "${liveProg.title} · $left"
                } else {
                    keepWatchingLine(item)
                }
                val cardProgress = (liveProgress ?: item.durationMs.takeIf { it > 0 }?.let { item.positionMs.toFloat() / it })
                    ?.coerceIn(0f, 1f)
                StageStill(
                    title = when (item) {
                        is HeroItem.MovieHero -> item.item.title
                        is HeroItem.SeriesHero -> item.series.name
                        is HeroItem.LiveHero -> item.channel.name
                    },
                    line = cardLine,
                    onClick = { onPlay(item) },
                    onLongClick = { onLongClick(item) },
                    logoUrl = meta?.logoUrl,
                    width = w.mpx,
                    height = h.mpx,
                    titleSize = if (big) 24 else 23,
                    lineSize = if (big) 19 else 18,
                    progress = null,
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                        .tracked(track = track)
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.Menu) {
                                onLongClick(item)
                                true
                            } else false
                        }
                        .onFocusChanged { onCardFocusChanged(index, it.hasFocus) },
                ) {
                    // Floating rounded pill progress bar matching Series episode carousel (StageEpisode) pixel-for-pixel.
                    Box(Modifier.fillMaxSize()) {
                        StillArtwork(still)
                        if (cardProgress != null && cardProgress > 0f) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.mpx, vertical = 8.mpx)
                                    .height(7.mpx)
                                    .clip(RoundedCornerShape(999.mpx))
                                    .background(Color.Black.copy(alpha = 0.68f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(cardProgress.coerceIn(0.04f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.mpx))
                                        .background(stageAccent.accent),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "S1 · E2 · 31 min left", "1 h 05 min left", or when a channel was last watched. */
@Composable
private fun keepWatchingLine(item: HeroItem): String? {
    val left = if (item.durationMs > 0 && item.positionMs > 0) {
        timeLeftText(((item.durationMs - item.positionMs).coerceAtLeast(0L) + 59_999L) / 60_000L)
    } else null
    return when (item) {
        is HeroItem.MovieHero -> left
        is HeroItem.SeriesHero -> listOfNotNull(
            stringResource(R.string.content_season_episode, item.episode.seasonNumber, item.episode.episodeNumber),
            left,
        ).joinToString(" · ")
        is HeroItem.LiveHero -> relativeLastWatchedLabel(item.lastEngagementAt, System.currentTimeMillis())
    }
}

@Composable
private fun StillArtwork(still: HomeStill) {
    val platformCtx = LocalPlatformContext.current
    when (still) {
        is HomeStill.Picture -> {
            val req = remember(still.url, platformCtx) {
                ImageRequest.Builder(platformCtx).data(still.url).size(480, 270).precision(coil3.size.Precision.INEXACT).allowHardware(true).build()
            }
            AsyncImage(model = req, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        is HomeStill.Poster -> Box(Modifier.fillMaxSize().background(app.done.dynamic.ui.stage.stageStillBack), contentAlignment = Alignment.Center) {
            val bgReq = remember(still.url, platformCtx) {
                ImageRequest.Builder(platformCtx).data(still.url).size(180, 270).precision(coil3.size.Precision.INEXACT).memoryCacheKey("poster_hw_180_${still.url}").allowHardware(true).build()
            }
            val fgReq = remember(still.url, platformCtx) {
                ImageRequest.Builder(platformCtx).data(still.url).size(180, 270).precision(coil3.size.Precision.INEXACT).memoryCacheKey("poster_hw_180_${still.url}").allowHardware(true).build()
            }
            AsyncImage(model = bgReq, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(0.24f))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
            AsyncImage(model = fgReq, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(vertical = 6.mpx))
        }
        is HomeStill.Logo -> Box(Modifier.fillMaxSize().background(app.done.dynamic.ui.stage.stageStillBack), contentAlignment = Alignment.Center) {
            val cleanModel = app.done.dynamic.ui.components.rememberCleanLogoModel(still.url)
            if (cleanModel != null) {
                AsyncImage(
                    model = cleanModel,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(0.62f).padding(10.mpx),
                )
            }
        }
        HomeStill.None -> Box(Modifier.fillMaxSize().background(app.done.dynamic.ui.stage.stageStillBack), contentAlignment = Alignment.Center) {
            DOneIcon(DOneIcon.PLAY_CIRCLE, tint = StageColors.Dim, modifier = Modifier.size(40.mpx))
        }
    }
}

/**
 * The preview's video. A TextureView, not a SurfaceView: the focused card is lifted by 1.08 and clipped
 * to its corners, and only a TextureView is drawn with the card — a SurfaceView would sit unscaled and
 * square behind it.
 */
@Composable
private fun PreviewTexture(engine: HeroPreviewEngine, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var surface: Surface? = null
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        surface = Surface(st).also(engine::setSurface)
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        engine.setSurface(null)
                        surface?.release()
                        surface = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
    )
}

@Composable
internal fun relativeLastWatchedLabel(lastEngagementAt: Long, nowMs: Long): String {
    val elapsedMs = nowMs - lastEngagementAt
    if (elapsedMs < 60_000L) return stringResource(R.string.home_last_watched_now)

    val elapsedMinutes = elapsedMs / 60_000L
    if (elapsedMinutes < 60L) {
        return pluralStringResource(R.plurals.home_last_watched_minutes, elapsedMinutes.toInt(), elapsedMinutes.toInt())
    }

    val elapsedHours = elapsedMinutes / 60L
    if (elapsedHours < 24L) {
        return pluralStringResource(R.plurals.home_last_watched_hours, elapsedHours.toInt(), elapsedHours.toInt())
    }

    val elapsedDays = elapsedHours / 24L
    return pluralStringResource(R.plurals.home_last_watched_days, elapsedDays.toInt(), elapsedDays.toInt())
}

/** Continue watching movies / series: 196 × 294 posters (`.pc`), as the series row draws them. */
@Composable
private fun ContinuePosterRow(
    title: String,
    items: List<LauncherContinuationItem>,
    start: Dp,
    onItemClick: (LauncherContinuationItem) -> Unit,
    onLongClick: (LauncherContinuationItem) -> Unit = {},
    onFocus: () -> Unit,
    firstItemFocusRequester: FocusRequester?,
    track: (FocusRequester) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        HomeRowHeader(title, small = items.size.toString(), start = start)
        Spacer(Modifier.height(10.mpx))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            contentPadding = PaddingValues(start = start, end = 128.mpx, top = 24.mpx, bottom = 28.mpx),
            modifier = Modifier.trapRightFocusExit().focusRestorer().focusGroup(),
        ) {
            itemsIndexed(items, key = { _, item -> item.stableKey }) { index, item ->
                StagePoster(
                    title = item.title,
                    onClick = { onItemClick(item) },
                    onLongClick = { onLongClick(item) },
                    width = 186.mpx,
                    height = 279.mpx,
                    modifier = Modifier
                        .then(if (index == 0 && firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                        .tracked(track = track)
                        .onFocusChanged { if (it.hasFocus) onFocus() },
                ) {
                    val ctx = LocalPlatformContext.current
                    val pReq = remember(item.posterUrl, ctx) {
                        item.posterUrl?.let { u ->
                            ImageRequest.Builder(ctx)
                                .data(u)
                                .size(180, 270)
                                .precision(coil3.size.Precision.INEXACT)
                                .memoryCacheKey("poster_hw_180_$u")
                                .allowHardware(true)
                                .build()
                        }
                    }
                    AsyncImage(model = pReq, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** Favourite films or shows, in the user's Favorites order. OK opens the item, not a resume. */
@Composable
private fun <T> FavoritePosterRow(
    title: String,
    items: List<T>,
    key: (T) -> Long,
    name: (T) -> String,
    poster: (T) -> String?,
    start: Dp,
    onItemClick: (T) -> Unit,
    onFocus: () -> Unit,
    firstItemFocusRequester: FocusRequester?,
    track: (FocusRequester) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        HomeRowHeader(title, small = items.size.toString(), start = start)
        Spacer(Modifier.height(10.mpx))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            contentPadding = PaddingValues(start = start, end = 128.mpx, top = 24.mpx, bottom = 28.mpx),
            modifier = Modifier.trapRightFocusExit().focusRestorer().focusGroup(),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
                StagePoster(
                    title = name(item),
                    onClick = { onItemClick(item) },
                    width = 186.mpx,
                    height = 279.mpx,
                    modifier = Modifier
                        .then(if (index == 0 && firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                        .tracked(track = track)
                        .onFocusChanged { if (it.hasFocus) onFocus() },
                ) {
                    val pUrl = poster(item)
                    val pCtx = LocalPlatformContext.current
                    val pReq = remember(pUrl, pCtx) { pUrl?.let { ImageRequest.Builder(pCtx).data(it).size(180, 270).precision(coil3.size.Precision.INEXACT).memoryCacheKey("poster_hw_180_$it").allowHardware(true).build() } }
                    AsyncImage(model = pReq, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/**
 * Now Trending drawn as posters — the alternative to the full-bleed hero, for anyone who wants Home to
 * be one consistent set of rows. Read-only, like the hero: core's worker decides what is in it.
 */
@Composable
private fun TrendingPosterRow(
    title: String,
    items: List<TrendingHomeItem>,
    start: Dp,
    onItemClick: (TrendingHomeItem) -> Unit,
    onLongClick: (TrendingHomeItem) -> Unit,
    onFocus: () -> Unit,
    isFavorite: (TrendingHomeItem) -> Boolean = { false },
    isWatched: (TrendingHomeItem) -> Boolean = { false },
    firstItemFocusRequester: FocusRequester?,
    track: (FocusRequester) -> Unit,
    headerGap: Dp = 0.dp,
    bottomGap: Dp = 0.dp,
    onItemFocused: (Int) -> Unit = {},
) {
    Column {
        HomeRowHeader(title, small = null, start = start)
        Spacer(Modifier.height(headerGap))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            contentPadding = PaddingValues(start = start, end = 128.mpx, top = 24.mpx, bottom = 28.mpx),
            modifier = Modifier.trapRightFocusExit().focusRestorer().focusGroup(),
        ) {
            itemsIndexed(items, key = { _, item -> item.stableKey }) { index, item ->
                StagePoster(
                    title = when (item) {
                        is TrendingHomeItem.Movie -> item.movie.name
                        is TrendingHomeItem.Series -> item.series.name
                    },
                    onClick = { onItemClick(item) },
                    onLongClick = { onLongClick(item) },
                    width = 186.mpx,
                    height = 279.mpx,
                    rating = item.snapshot.rating?.let(::ratingText),
                    watched = isWatched(item),
                    favorite = isFavorite(item),
                    modifier = Modifier
                        .then(if (index == 0 && firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                        .tracked(track = track)
                        // Held OK is StagePoster's own long click; the Menu key opens the same menu.
                        .onPreviewKeyEvent { e ->
                            (e.key == Key.Menu && e.type == KeyEventType.KeyDown).also { if (it) onLongClick(item) }
                        }
                        .onFocusChanged {
                            if (it.hasFocus) {
                                onItemFocused(index)
                                onFocus()
                            }
                        },
                ) {
                    val tUrl = when (item) {
                        is TrendingHomeItem.Movie -> item.movie.posterUrl
                        is TrendingHomeItem.Series -> item.series.posterUrl
                    }
                    val tCtx = LocalPlatformContext.current
                    val tReq = remember(tUrl, tCtx) { tUrl?.let { ImageRequest.Builder(tCtx).data(it).size(180, 270).precision(coil3.size.Precision.INEXACT).memoryCacheKey("poster_hw_180_$it").allowHardware(true).build() } }
                    AsyncImage(
                        model = tReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Spacer(Modifier.height(bottomGap))
    }
}

@Composable
private fun TrendingHomeItem.toDetailsUi(meta: MetadataCacheEntity?, tmdbWins: Boolean): MediaDetailsUi {
    val snapshot = snapshot
    val providerPoster = when (this) {
        is TrendingHomeItem.Movie -> movie.posterUrl
        is TrendingHomeItem.Series -> series.posterUrl
    }
    val providerBackdrop = when (this) {
        is TrendingHomeItem.Movie -> movie.backdropUrl
        is TrendingHomeItem.Series -> series.backdropUrl
    }
    val providerTitle = when (this) {
        is TrendingHomeItem.Movie -> movie.name
        is TrendingHomeItem.Series -> series.name
    }
    val providerPlot = when (this) {
        is TrendingHomeItem.Movie -> movie.plot?.takeIf { it.isNotBlank() }
        is TrendingHomeItem.Series -> series.plot?.takeIf { it.isNotBlank() }
    }
    val tmdbPlot = meta?.overview?.takeIf { it.isNotBlank() } ?: snapshot.overview
    return MediaDetailsUi(
        title = providerTitle,
        subtitle = stringResource(if (this is TrendingHomeItem.Movie) R.string.home_trending_movie else R.string.home_trending_series),
        backdropUrl = MetadataImages.backdrop(meta?.backdropPath ?: snapshot.backdropPath, size = "w780") ?: providerBackdrop,
        posterUrl = if (tmdbWins) {
            MetadataImages.poster(meta?.posterPath ?: snapshot.posterPath, size = "w342") ?: providerPoster
        } else {
            providerPoster ?: MetadataImages.poster(meta?.posterPath ?: snapshot.posterPath, size = "w342")
        },
        metaLine = listOfNotNull(snapshot.year?.toString(), snapshot.rating?.let { stringResource(R.string.content_rating, it) }).joinToString(" · "),
        genres = trendingJsonList(meta?.genresJson),
        plot = if (tmdbWins) tmdbPlot ?: providerPlot else providerPlot ?: tmdbPlot,
        cast = app.done.dynamic.core.metadata.MetadataCast.parse(meta?.castJson),
    )
}

private fun trendingJsonList(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = org.json.JSONArray(json)
        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
    }.getOrDefault(emptyList())
}

@Composable
private fun HeroFallbackPane(
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester,
    onChildFocused: () -> Unit,
) {
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .focusRequester(focusRequester)
            .focusable()
            .onFocusChanged { if (it.hasFocus) onChildFocused() }
            .clip(RoundedCornerShape(20.dp))
            .background(app.done.dynamic.ui.theme.StageColors.GlassOff)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DOneIcon(DOneIcon.PLAY_CIRCLE, tint = app.done.dynamic.ui.theme.stageAccent.accent, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.home_no_preview),
                style = app.done.dynamic.ui.theme.stageText(29, 400),
                color = app.done.dynamic.ui.theme.StageColors.Muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_continue_empty),
                style = app.done.dynamic.ui.theme.stageText(25, 400),
                color = app.done.dynamic.ui.theme.StageColors.Muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyHomeState(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .focusProperties { canFocus = false }
            .background(app.done.dynamic.ui.theme.StageColors.GlassOff),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DOneIcon(DOneIcon.LIVE_TV, tint = app.done.dynamic.ui.theme.stageAccent.accent, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.home_start_watching),
                style = app.done.dynamic.ui.theme.stageText(40, 600),
                color = app.done.dynamic.ui.theme.StageColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_continue_empty),
                style = app.done.dynamic.ui.theme.stageText(29, 400),
                color = app.done.dynamic.ui.theme.StageColors.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AllRowsHiddenState(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .focusProperties { canFocus = false }
            .background(app.done.dynamic.ui.theme.StageColors.GlassOff),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DOneIcon(DOneIcon.LIVE_TV, tint = app.done.dynamic.ui.theme.stageAccent.accent, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.home_no_rows),
                style = app.done.dynamic.ui.theme.stageText(40, 600),
                color = app.done.dynamic.ui.theme.StageColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_enable_rows),
                style = app.done.dynamic.ui.theme.stageText(29, 400),
                color = app.done.dynamic.ui.theme.StageColors.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The "Loading your library" note at the top of Home: the count so far, and — [trendingOn] — when Now Trending will show. */
@Composable
private fun LibraryLoadingBanner(titles: Int, trendingOn: Boolean, modifier: Modifier = Modifier) {
    val count = java.text.NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0]).format(titles)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.mpx)) {
        Text(
            pluralStringResource(R.plurals.home_library_loading, titles, count),
            style = stageText(18, 600), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (trendingOn) {
            Text(
                stringResource(R.string.home_library_loading_trending),
                style = stageText(15, 500), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
@Composable
private fun FeaturedHeroBackdrop(url: String?, folded: Boolean, modifier: Modifier = Modifier) {
    if (url.isNullOrBlank() || folded) return
    Box(
        modifier
            .fillMaxWidth(0.68f)
            .aspectRatio(16f / 9f),
    ) {
        val heroCtx = LocalPlatformContext.current
        val heroReq = remember(url, heroCtx) {
            ImageRequest.Builder(heroCtx)
                .data(url)
                .size(640, 360)
                .scale(coil3.size.Scale.FIT)
                .precision(coil3.size.Precision.INEXACT)
                .memoryCacheKey("bg_hw_640_$url")
                .allowHardware(true)
                .build()
        }
        AsyncImage(
            model = heroReq,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
            alpha = 0.88f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .gradientWash(
                    vertical = false,
                    0.00f to Color.Black,
                    0.26f to Color.Black.copy(alpha = 0.68f),
                    0.58f to Color.Transparent,
                    1.00f to Color.Transparent,
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .gradientWash(
                    vertical = true,
                    0.00f to Color.Transparent,
                    0.82f to Color.Transparent,
                    0.94f to Color.Black.copy(alpha = 0.65f),
                    1.00f to Color.Black,
                ),
        )
    }
}

@Composable
private fun RecentlyAddedHeroCarousel(
    item: HomeFeaturedItem,
    logoUrl: String? = null,
    items: List<HomeFeaturedItem>,
    activeIndex: Int,
    primaryLabel: String,
    secondaryLabel: String,
    folded: Boolean,
    heroHeight: Dp = 470.mpx,
    compactPlot: Boolean = false,
    start: Dp,
    primaryFocusRequester: FocusRequester,
    onNavigate: (Int) -> Unit,
    onPlay: (HomeFeaturedItem) -> Unit,
    onOpenDetail: (HomeFeaturedItem) -> Unit,
    track: (FocusRequester) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
) {
    var heroHasFocus by remember { mutableStateOf(false) }
    var resetClock by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    val intervalMs = 8_500L

    fun navigate(index: Int) {
        onNavigate(index)
        progress = 0f
        resetClock++
    }

    // Auto-rotation timer disabled in D ONE solid mode (zero 80ms loop / zero idle GPU recompositions).

    val isMovie = item is HomeFeaturedItem.Movie
    val accent = stageAccent.accent

    if (folded) {
        Box(Modifier.fillMaxWidth().height(160.mpx).padding(start = start, top = 88.mpx)) {
            Column {
                Text(
                    if (isMovie) "RECIÉN AGREGADA · PELÍCULA" else "RECIÉN AGREGADA · SERIE",
                    style = stageText(16, 700, 0.04f.em()),
                    color = accent,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.mpx))
                Text(
                    item.title,
                    style = stageText(44, 800, (-1.0).mpxSp),
                    color = StageColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 1100.mpx),
                )
            }
        }
        return
    }

    val meta = listOfNotNull(
        item.year?.toString(),
        item.genres.take(2).joinToString(", ").ifBlank { null },
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .onFocusChanged {
                heroHasFocus = it.hasFocus
                onFocusChanged(it.hasFocus)
            }
            .focusGroup(),
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .padding(start = start, top = 74.mpx, bottom = 8.mpx)
                .width(900.mpx),
        ) {
            Text(
                text = "RECIÉN AGREGADOS",
                style = stageText(15, 700, 0.06f.em()),
                color = accent,
                maxLines = 1,
            )
            Spacer(Modifier.height(8.mpx))
            Text(
                text = item.title.uppercase(),
                style = stageText(50, 800, (-1.2).mpxSp).copy(lineHeight = 54.mpxSp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.mpx))
            Row(horizontalArrangement = Arrangement.spacedBy(14.mpx), verticalAlignment = Alignment.CenterVertically) {
                val metaStyle = stageText(20, 600)
                val metaColor = stageTone(Color(0xFFD3DCD8), StageColors.Body)
                val yearStr = item.year?.toString()
                meta.forEachIndexed { i, part ->
                    if (i > 0) Text("•", style = metaStyle, color = metaColor.copy(alpha = 0.4f))
                    val isYear = yearStr != null && part == yearStr
                    Text(
                        part,
                        style = if (isYear) stageText(20, 700) else metaStyle,
                        color = if (isYear) StageColors.Text else metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                item.rating?.takeIf { it > 0.0 }?.let { r ->
                    if (meta.isNotEmpty()) Text("•", style = metaStyle, color = metaColor.copy(alpha = 0.4f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.mpx), verticalAlignment = Alignment.CenterVertically) {
                        Text("★", style = stageText(20, 700), color = StageColors.RatingStar)
                        Text(ratingText(r), style = stageText(20, 700), color = StageColors.RatingStar)
                    }
                }
            }
            item.plot?.takeIf { it.isNotBlank() }?.let { plot ->
                Spacer(Modifier.height(10.mpx))
                Text(
                    plot.replace(Regex("""\s+"""), " ").trim(),
                    style = stageText(20.5f, 500).copy(lineHeight = 27.mpxSp),
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = if (compactPlot) 2 else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 880.mpx),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(14.mpx), verticalAlignment = Alignment.CenterVertically) {
                app.done.dynamic.features.shell.components.VodActionCircleButton(
                    icon = DOneIcon.PLAY,
                    label = primaryLabel,
                    onClick = { onPlay(item) },
                    iconFilled = true,
                    alwaysExpanded = true,
                    height = 58.mpx,
                    textSize = 20,
                    modifier = Modifier.focusRequester(primaryFocusRequester).tracked(primaryFocusRequester, track),
                )
                app.done.dynamic.features.shell.components.VodActionCircleButton(
                    icon = if (isMovie) DOneIcon.MOVIES else DOneIcon.SERIES,
                    label = secondaryLabel,
                    onClick = { onOpenDetail(item) },
                    alwaysExpanded = false,
                    height = 58.mpx,
                    textSize = 20,
                    modifier = Modifier.tracked(track = track),
                )
            }
            if (items.size > 1) {
                Spacer(Modifier.height(18.mpx))
                TrendingPager(
                    count = items.size,
                    activeIndex = activeIndex,
                    progress = progress,
                    onNavigate = ::navigate,
                    modifier = Modifier
                        .tracked(track = track)
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) {
                                runCatching { primaryFocusRequester.requestFocus() }
                                true
                            } else false
                        },
                )
            }
        }
    }
}

@Composable
private fun <T> CatalogRecommendationRow(
    title: String,
    items: List<T>,
    key: (T) -> Long,
    name: (T) -> String,
    poster: (T) -> String?,
    rating: (T) -> Double?,
    start: Dp,
    onItemClick: (T) -> Unit,
    onFocus: () -> Unit,
    track: (FocusRequester) -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: (T) -> Boolean = { false },
    isWatched: (T) -> Boolean = { false },
    onItemLongClick: ((T) -> Unit)? = null,
) {
    Column(modifier) {
        HomeRowHeader(title, small = items.size.toString(), start = start)
        Spacer(Modifier.height(10.mpx))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            contentPadding = PaddingValues(start = start, end = 128.mpx, top = 24.mpx, bottom = 28.mpx),
            modifier = Modifier.trapRightFocusExit().focusRestorer().focusGroup(),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { _, item ->
                StagePoster(
                    title = name(item),
                    rating = null,
                    watched = isWatched(item),
                    favorite = isFavorite(item),
                    onClick = { onItemClick(item) },
                    onLongClick = onItemLongClick?.let { cb -> { cb(item) } },
                    width = 156.mpx,
                    height = 234.mpx,
                    modifier = Modifier
                        .tracked(track = track)
                        .onFocusChanged { if (it.hasFocus) onFocus() },
                ) {
                    app.done.dynamic.features.shell.components.VodPosterArt(
                        url = poster(item),
                        placeholder = DOneIcon.MOVIES,
                        fallbackTitle = name(item),
                    )
                }
            }
        }
    }
}
