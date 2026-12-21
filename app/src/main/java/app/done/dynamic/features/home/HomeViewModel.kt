package app.done.dynamic.features.home

import androidx.compose.runtime.Immutable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.done.dynamic.core.content.AdultCategoryClassifier
import app.done.dynamic.core.customize.CustomizationStore
import app.done.dynamic.core.customize.SectionCustomizations
import app.done.dynamic.core.database.dao.CategoryDao
import app.done.dynamic.core.database.dao.ChannelDao
import app.done.dynamic.core.database.dao.MovieDao
import app.done.dynamic.core.database.dao.ProfileDao
import app.done.dynamic.core.database.dao.SeriesDao
import app.done.dynamic.core.database.dao.SourceDao
import app.done.dynamic.core.database.dao.TrendingDao
import app.done.dynamic.core.database.dao.resolveExistingProfileId
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.MovieEntity
import app.done.dynamic.core.database.entity.SeriesEntity
import app.done.dynamic.core.database.entity.MetadataCacheEntity
import app.done.dynamic.core.home.GuideSliceState
import app.done.dynamic.core.home.HeroItem
import app.done.dynamic.core.home.HomeFeedReader
import app.done.dynamic.core.home.TrendingHomeItem
import app.done.dynamic.core.home.homeKey
import app.done.dynamic.core.launcher.LauncherContinuationItem
import app.done.dynamic.core.model.HomeConfig
import app.done.dynamic.core.model.MediaType
import app.done.dynamic.core.metadata.MetadataImages
import app.done.dynamic.core.metadata.MetadataRepository
import app.done.dynamic.core.settings.SettingsRepository
import app.done.dynamic.core.categorylock.sealedCategoryKeys
import app.done.dynamic.core.sync.LibraryLoading
import app.done.dynamic.player.HeroPreviewEngine

@Immutable
data class HomeHeroMetadata(
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val plot: String? = null,
)

/**
 * What the Trending hero's info line and buttons need beyond the snapshot: TMDB genres (empty until the
 * cached details are read, or when TMDB has none) and how many entries of the same title the active
 * playlists hold ("All versions 3").
 */
@Immutable
data class TrendingExtras(
    val genres: List<String> = emptyList(),
    val versions: Int = 1,
    /** TMDB title art, shown instead of the text title when there is one (as the films/series hero). */
    val logoUrl: String? = null,
)

@Immutable
data class TrendingDetailsMetadata(
    val cache: MetadataCacheEntity?,
    val tmdbWins: Boolean,
)

@Immutable
sealed interface HomeFeaturedItem {
    val stableKey: String
    val title: String
    val year: Int?
    val rating: Double?
    val plot: String?
    val backdropUrl: String?
    val posterUrl: String?
    val trailerKey: String?
    val genres: List<String>
    val addedAt: Long

    @Immutable
    data class Movie(
        val movie: MovieEntity,
        override val trailerKey: String?,
        override val genres: List<String>,
        val bgUrl: String?,
    ) : HomeFeaturedItem {
        override val stableKey: String get() = "recent_movie:${movie.id}"
        override val title: String get() = movie.name
        override val year: Int? get() = movie.year
        override val rating: Double? get() = movie.rating
        override val plot: String? get() = movie.plot
        override val backdropUrl: String? get() = bgUrl ?: movie.backdropUrl ?: movie.posterUrl
        override val posterUrl: String? get() = movie.posterUrl
        override val addedAt: Long get() = (movie.addedAt ?: 0L).let { if (it > 10_000_000_000L) it / 1000L else it }
    }

    @Immutable
    data class Series(
        val series: SeriesEntity,
        override val trailerKey: String?,
        override val genres: List<String>,
        val bgUrl: String?,
    ) : HomeFeaturedItem {
        override val stableKey: String get() = "recent_series:${series.id}"
        override val title: String get() = series.name
        override val year: Int? get() = series.year
        override val rating: Double? get() = series.rating
        override val plot: String? get() = series.plot
        override val backdropUrl: String? get() = bgUrl ?: series.backdropUrl ?: series.posterUrl
        override val posterUrl: String? get() = series.posterUrl
        override val addedAt: Long get() = (series.addedAt ?: 0L).let { if (it > 10_000_000_000L) it / 1000L else it }
    }
}

@Immutable
data class HomeUiState(
    val trendingItems: List<TrendingHomeItem> = emptyList(),
    val activeTrendingIndex: Int = 0,
    val trendingPreferredLanguage: String = "EN",
    val trendingSeasonCounts: Map<Long, Int> = emptyMap(),
    /** Keyed by [TrendingHomeItem.stableKey]; filled for the title on screen. */
    val trendingExtras: Map<String, TrendingExtras> = emptyMap(),
    val heroItems: List<HeroItem> = emptyList(),
    val activeHeroIndex: Int = 0,
    val continueMovies: List<LauncherContinuationItem> = emptyList(),
    val continueSeries: List<LauncherContinuationItem> = emptyList(),
    val heroMetadata: Map<String, HomeHeroMetadata> = emptyMap(),
    /** On-demand title logos for the Featured Hero Carousel (local OTV/M3U first, TMDB only for shown slide). */
    val featuredLogos: Map<String, String> = emptyMap(),
    val recentLive: List<ChannelEntity> = emptyList(),
    val favoriteLive: List<ChannelEntity> = emptyList(),
    val favoriteMovies: List<MovieEntity> = emptyList(),
    val favoriteSeries: List<SeriesEntity> = emptyList(),
    val recentFeatured: List<HomeFeaturedItem> = emptyList(),
    val recentlyAddedMovies: List<MovieEntity> = emptyList(),
    val recentlyAddedSeries: List<SeriesEntity> = emptyList(),
    val topRatedMovies: List<MovieEntity> = emptyList(),
    val topRatedSeries: List<SeriesEntity> = emptyList(),
    val becauseWatchedTitle: String? = null,
    val becauseWatchedMovies: List<MovieEntity> = emptyList(),
    val becauseWatchedSeriesTitle: String? = null,
    val becauseWatchedSeries: List<SeriesEntity> = emptyList(),
    val config: HomeConfig = HomeConfig(),
    val recentGuide: GuideSliceState = GuideSliceState(),
    val favoriteGuide: GuideSliceState = GuideSliceState(),
    /**
     * True until the first [HomeViewModel.loadHomeData] completes. Home's queries are profile-scoped and
     * already indexed, but on a cold boot their first reads come off slow eMMC (pages not yet in the OS
     * page cache) — that's the ~half-second gap between the shell painting and `home-data`. While that
     * runs Home draws nothing over the background rather than flashing the empty state (which looks wrong
     * for a user who does have history). Flips to false the moment real data publishes, and stays false
     * thereafter (refreshes don't blank it again).
     */
    val isLoading: Boolean = true,
)

/** What the shared top-bar Continue chip points at. */
enum class ContinueKind { LIVE, MOVIE, EPISODE }
enum class ContinueAction { RESUME, PLAY, NEXT_UP, LAST_CHANNEL }

/** A single resumable target: semantic action and display name. */
@Immutable
data class ContinueTarget(
    val kind: ContinueKind,
    /** Display name (movie/series/channel). */
    val name: String,
    val action: ContinueAction,
    val channelId: Long = -1L,
    val movieId: Long = -1L,
    val seriesId: Long = -1L,
    val episodeId: Long = -1L,
    val positionMs: Long = 0L,
)

class HomeViewModel(
    private val feed: HomeFeedReader,
    private val movieDao: MovieDao,
    private val seriesDao: SeriesDao,
    private val channelDao: ChannelDao,
    private val categoryDao: CategoryDao,
    private val sourceDao: SourceDao,
    private val settings: SettingsRepository,
    private val profileDao: ProfileDao,
    private val heroPreviewEngine: HeroPreviewEngine,
    private val historyDao: app.done.dynamic.core.database.dao.HistoryDao,
    private val progressDao: app.done.dynamic.core.database.dao.ProgressDao,
    private val metadata: MetadataRepository,
    private val trendingDao: TrendingDao,
    private val favoriteDao: app.done.dynamic.core.database.dao.FavoriteDao,
    private val userDataWriter: app.done.dynamic.core.backup.UserDataWriter,
    private val customize: CustomizationStore,
    private val libraryLoading: LibraryLoading,
    private val xtreamClient: app.done.dynamic.core.parser.XtreamClient,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /**
     * Single entry point for "rebuild the Home rails". Every trigger goes through here rather than
     * calling loadHomeData directly, because there is more than one of them and on a cold start they
     * all fire at once: the trending-table observer below gets Room's immediate first emission, and the
     * shell runs its own refresh as soon as Home is the selected section. Measured on a TCL, that put
     * two full loads — ~15 dependent queries each — on the database concurrently at the single most
     * contended moment of launch, and the two completion stamps landed 6ms apart, so the second one was
     * pure duplicated work. Conflating buffer + debounce collapses that burst into one load, and
     * collectLatest keeps a genuine post-sync invalidation from queueing behind a stale in-flight pass.
     */
    private val reloadRequests = MutableSharedFlow<Long?>(
        replay = 1, // the first request is emitted before the collector below is running — don't lose it
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        viewModelScope.launch {
            reloadRequests.collectLatest { known ->
                (known ?: currentProfileId())?.let { profileId ->
                    loadHomeData(profileId)
                }
            }
        }
        // Room invalidates this after the worker atomically replaces a snapshot, so Home updates even
        // when the user stays on the screen throughout a background post-sync refresh.
        //
        // drop(1) discards Room's *initial* emission, which carries no news: it fires the moment this
        // flow is collected, and loadHomeData reads the trending table itself anyway, so acting on it
        // only duplicated the load the shell already asks for when Home becomes the selected section.
        // On a cold start that duplicate was the single largest delay on the screen — the two triggers
        // arrived hundreds of milliseconds apart, so no amount of coalescing could merge them without
        // holding the first one back. Only genuine post-first invalidations reach here now.
        viewModelScope.launch {
            trendingDao.observeAllItems().drop(1).collect {
                reloadRequests.emit(null)
            }
        }
        viewModelScope.launch {
            app.done.dynamic.core.parser.OtvMetadataStore.lastSyncNotice.drop(1).collect { notice ->
                if (notice != null) reloadRequests.emit(null)
            }
        }
        // Reload Home immediately whenever any playlist finishes syncing (fixes blank Home posters after fresh install!)
        viewModelScope.launch {
            sourceDao.observeAll()
                .map { sources -> sources.map { it.id to it.lastSyncAt } }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    reloadRequests.emit(null)
                }
        }
        viewModelScope.launch {
            var wasLoading = false
            libraryLoading.titles.collect { count ->
                if (count > 0) wasLoading = true
                else if (wasLoading) {
                    wasLoading = false
                    reloadRequests.emit(null)
                }
            }
        }
        // A lock closing or opening (the relock on leaving the app, a PIN entry) changes which titles
        // the rows may show. drop(1): the shell asks for the first load.
        viewModelScope.launch {
            customize.sealedCategoryKeys(settings.activeProfileId).drop(1).collect { reloadRequests.emit(null) }
        }
        // A film or show gaining or losing a resume point — one watched on another device and brought
        // over by a local sync above all — changes Continue Watching while Home may be on screen. Keyed
        // on which titles have one, not on positions: playback saves a position every few seconds. A
        // profile switch is not news here (the shell asks for that load), so only a change within one
        // profile reloads.
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            var lastProfile: Long? = null
            settings.activeProfileId
                .flatMapLatest { pid ->
                    if (pid < 0) flowOf(null)
                    else combine(
                        progressDao.observeMovieProgress(pid).map { rows -> rows.mapTo(HashSet()) { it.itemId } },
                        progressDao.observeLatestEpisodeProgressPerSeries(pid).map { rows -> rows.mapTo(HashSet()) { it.seriesId } },
                    ) { films, shows -> Triple(pid, films, shows) }
                }
                .distinctUntilChanged()
                .collect { titles ->
                    val pid = titles?.first
                    if (pid != null && pid == lastProfile) reloadRequests.emit(pid)
                    lastProfile = pid
                }
        }
    }

    // --- The single most-recent resumable item, for the shared top-bar Continue chip. ---
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val continueTarget: StateFlow<ContinueTarget?> = settings.activeProfileId
        .flatMapLatest { pid ->
            if (pid < 0) flowOf(null)
            // The section's customizations ride along so a rename in Customize retitles the chip at once.
            else combine(historyDao.observeMostRecent(pid), customize.sealedCategoryKeys(flowOf(pid))) { h, _ -> h }
                .flatMapLatest { h ->
                    if (h == null) return@flatMapLatest flowOf(null)
                    val section = if (h.mediaType == MediaType.EPISODE) MediaType.SERIES else h.mediaType
                    customize.observe(pid, section).map { cust -> resolveContinue(pid, h, cust) }
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun resolveContinue(
        pid: Long,
        h: app.done.dynamic.core.database.entity.WatchHistoryEntity,
        cust: SectionCustomizations,
    ): ContinueTarget? = when (h.mediaType) {
        MediaType.MOVIE -> movieDao.getById(h.itemId)?.let { m ->
            if (!AdultCategoryClassifier.allows(pid, m.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, m.categoryId)) return@let null
            val pos = progressDao.get(pid, MediaType.MOVIE, m.id)?.positionMs ?: 0L
            ContinueTarget(ContinueKind.MOVIE, cust.displayName(m), if (pos > 0) ContinueAction.RESUME else ContinueAction.PLAY, movieId = m.id, positionMs = pos)
        }
        MediaType.EPISODE -> seriesDao.getEpisodeById(h.itemId)?.let { ep ->
            seriesDao.getSeriesById(ep.seriesId)?.let { s ->
                if (!AdultCategoryClassifier.allows(pid, s.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, s.categoryId)) return@let null
                val pos = progressDao.get(pid, MediaType.EPISODE, ep.id)?.positionMs ?: 0L
                ContinueTarget(ContinueKind.EPISODE, cust.displayName(s), if (pos > 0) ContinueAction.RESUME else ContinueAction.NEXT_UP, seriesId = ep.seriesId, episodeId = ep.id, positionMs = pos)
            }
        }
        MediaType.LIVE -> channelDao.getById(h.itemId)?.let { c ->
            if (!AdultCategoryClassifier.allows(pid, c.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, c.categoryId)) return@let null
            ContinueTarget(ContinueKind.LIVE, cust.displayName(c), ContinueAction.LAST_CHANNEL, channelId = c.id)
        }
        else -> null
    }

    private val _heroFocused = MutableStateFlow(false)
    private val _previewEnabled = MutableStateFlow(true)
    private val _lastHeroInteractionMs = MutableStateFlow(0L)
    private val resolvingHeroKeys = mutableSetOf<String>()
    private var emptyRetryCount = 0

    val lastHeroInteractionMs: StateFlow<Long> = _lastHeroInteractionMs.asStateFlow()

    val isPreviewActive: StateFlow<Boolean> =
        combine(_heroFocused, _previewEnabled, settings.heroPreviewEnabled, _uiState) { focused, enabled, setting, state ->
            focused && enabled && setting && state.heroItems.isNotEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setPreviewEnabled(enabled: Boolean) {
        _previewEnabled.value = enabled
    }

    fun setHeroFocused(focused: Boolean) {
        _heroFocused.value = focused
    }

    fun navigateHero(index: Int) {
        val items = _uiState.value.heroItems
        if (index !in items.indices) return
        _uiState.value = _uiState.value.copy(activeHeroIndex = index)
    }

    fun navigateTrending(index: Int) {
        val items = _uiState.value.trendingItems
        if (index !in items.indices) return
        _uiState.value = _uiState.value.copy(activeTrendingIndex = index)
        resolveTrendingExtras(items[index])
    }

    /** Titles stored so far while one of this profile's playlists still loads after setup; 0 once none does. */
    val libraryLoadingTitles: StateFlow<Int> = libraryLoading.titles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Favourite ids per type, for the hero's ♥ (the same favourites Movies and Series show). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun favoriteIds(type: MediaType): StateFlow<Set<Long>> = settings.activeProfileId
        .flatMapLatest { pid -> if (pid < 0) flowOf(emptyList()) else favoriteDao.observeFavoriteIds(pid, type) }
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val favoriteMovieIds: StateFlow<Set<Long>> = favoriteIds(MediaType.MOVIE)
    val favoriteSeriesIds: StateFlow<Set<Long>> = favoriteIds(MediaType.SERIES)

    fun toggleFeaturedFavorite(item: HomeFeaturedItem) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            when (item) {
                is HomeFeaturedItem.Movie -> {
                    if (item.movie.id in favoriteMovieIds.value) {
                        userDataWriter.removeFavorite(pid, MediaType.MOVIE, item.movie.id)
                    } else {
                        favoriteDao.add(app.done.dynamic.core.database.entity.FavoriteEntity(profileId = pid, mediaType = MediaType.MOVIE, itemId = item.movie.id))
                    }
                }
                is HomeFeaturedItem.Series -> {
                    if (item.series.id in favoriteSeriesIds.value) {
                        userDataWriter.removeFavorite(pid, MediaType.SERIES, item.series.id)
                    } else {
                        favoriteDao.add(app.done.dynamic.core.database.entity.FavoriteEntity(profileId = pid, mediaType = MediaType.SERIES, itemId = item.series.id))
                    }
                }
            }
        }
    }

    fun toggleTrendingFavorite(item: TrendingHomeItem) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            val (type, id, favs) = when (item) {
                is TrendingHomeItem.Movie -> Triple(MediaType.MOVIE, item.movie.id, favoriteMovieIds.value)
                is TrendingHomeItem.Series -> Triple(MediaType.SERIES, item.series.id, favoriteSeriesIds.value)
            }
            if (id in favs) {
                userDataWriter.removeFavorite(pid, type, id)
            } else {
                favoriteDao.add(app.done.dynamic.core.database.entity.FavoriteEntity(profileId = pid, mediaType = type, itemId = id))
            }
        }
    }

    private val resolvingTrendingKeys = mutableSetOf<String>()

    /** Genres and title art from the cached TMDB details, and the count of same-title entries in the active playlists. */
    private fun resolveTrendingExtras(item: TrendingHomeItem) {
        val key = item.stableKey
        if (_uiState.value.trendingExtras.containsKey(key) || !resolvingTrendingKeys.add(key)) return
        viewModelScope.launch {
            try {
                val extras = withContext(Dispatchers.IO) {
                    val cache = runCatching { resolveTrendingDetails(item).cache }.getOrNull()
                    val genres = cache?.genresJson
                        ?.let { json -> runCatching { org.json.JSONArray(json) }.getOrNull() }
                        ?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) } }
                        .orEmpty()
                    TrendingExtras(
                        genres = genres,
                        versions = runCatching { versionCount(item) }.getOrDefault(1),
                        logoUrl = MetadataImages.logo(cache?.logoPath),
                    )
                }
                _uiState.value = _uiState.value.copy(trendingExtras = _uiState.value.trendingExtras + (key to extras))
            } finally {
                resolvingTrendingKeys.remove(key)
            }
        }
    }

    /**
     * Entries of the same title (same title signature, the year within one where both have one) across
     * the playlists the section is showing — what "All versions" then lists.
     */
    private suspend fun versionCount(item: TrendingHomeItem): Int {
        val pid = currentProfileId() ?: return 1
        val (type, signature, year) = when (item) {
            is TrendingHomeItem.Movie -> Triple(MediaType.MOVIE, item.movie.titleSignature, item.movie.parsedYear)
            is TrendingHomeItem.Series -> Triple(MediaType.SERIES, item.series.titleSignature, item.series.parsedYear)
        }
        if (signature.isBlank()) return 1
        val sources = app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, pid, type)
        val rows = sources.flatMap { sid ->
            when (type) {
                MediaType.MOVIE -> movieDao.trendingExact(sid, listOf(signature))
                else -> seriesDao.trendingExact(sid, listOf(signature))
            }
        }
        return rows.count { row -> year == null || row.parsedYear == null || kotlin.math.abs(row.parsedYear!! - year) <= 1 }
            .coerceAtLeast(1)
    }

    /** Re-resolve the exact saved provider row immediately before an action in case a sync replaced it. */
    suspend fun revalidateTrendingItem(item: TrendingHomeItem): TrendingHomeItem? = withContext(Dispatchers.IO) {
        when (item) {
            is TrendingHomeItem.Movie -> movieDao.getById(item.movie.id)
                ?.takeIf { it.sourceId == item.snapshot.sourceId }
                ?.let { item.copy(movie = it) }
            is TrendingHomeItem.Series -> seriesDao.getSeriesById(item.series.id)
                ?.takeIf { it.sourceId == item.snapshot.sourceId }
                ?.let { item.copy(series = it) }
        }
    }

    /** Load the same full cached TMDB payload used by Movies/Series details, using Trending's exact id. */
    suspend fun resolveTrendingDetails(item: TrendingHomeItem): TrendingDetailsMetadata = withContext(Dispatchers.IO) {
        val config = settings.metadataConfig()
        val cache = when (item) {
            is TrendingHomeItem.Movie -> metadata.resolveKnownMovie(item.movie, item.snapshot.tmdbId)
            is TrendingHomeItem.Series -> metadata.resolveKnownSeries(item.series, item.snapshot.tmdbId)
        }
        TrendingDetailsMetadata(cache = cache, tmdbWins = config.mode.tmdbWins)
    }

    fun onHeroUserNavigate(index: Int) {
        _lastHeroInteractionMs.value = System.currentTimeMillis()
        navigateHero(index)
        resolveHeroMetadata(index)
    }

    fun stopPreview() {
        heroPreviewEngine.stop()
    }

    /**
     * Start the hero preview for [hero] with the SAME request identity the player would use: the
     * playlist's User-Agent plus the item's own headers. Without them a source that needs a custom UA or
     * a Referer had a home screen that 403'd on every preview while the item itself played fine.
     */
    suspend fun startPreview(hero: HeroItem) {
        val source = withContext(Dispatchers.IO) {
            runCatching { sourceDao.getById(hero.sourceId) }.getOrNull()
        }
        heroPreviewEngine.play(
            hero.streamUrl, hero.seekToMs, source?.userAgent,
            app.done.dynamic.core.settings.SourceOverrides.headersWithReferer(hero.httpHeaders, source),
        )
    }

    /**
     * [profileId] lets a caller that already holds a *validated* active profile skip the lookup this
     * would otherwise do — a settings read plus a database round-trip that measured ~99ms on a TCL,
     * spent while the rails are still blank. The shell qualifies: it only composes once the launch
     * gate has confirmed the active id against Room's profile list. Everyone else passes nothing and
     * gets the lookup.
     */
    fun refresh(profileId: Long? = null) {
        reloadRequests.tryEmit(profileId?.takeIf { it >= 0 })
    }

    /** Clears previous playlist's in-memory rails & featured artwork immediately upon switching lists. */
    fun clearForPlaylistSwitch() {
        _uiState.value = HomeUiState()
    }

    /**
     * The rails themselves are core's — the phone app builds the same feed from the same reader. What
     * stays here is what only a television does with it: the caches keyed to the previous pass, and the
     * hero carousel's position.
     */
    private suspend fun loadHomeData(profileId: Long) {
        val previous = _uiState.value
        // Run Home feed and base catalog queries concurrently so Home paints 2-3x faster on TV boxes
        val (data, baseCatalog) = coroutineScope {
            val feedDeferred = async(Dispatchers.IO) { feed.load(profileId) }
            val catalogDeferred = async(Dispatchers.IO) { loadBaseCatalog(profileId) }
            feedDeferred.await() to catalogDeferred.await()
        }
        val (mergedHeroItems, mergedContinueSeries) = withContext(Dispatchers.IO) {
            augmentSeriesContinuation(profileId, data.heroItems, data.continueSeries, data.config)
        }
        val rec = withContext(Dispatchers.IO) {
            buildCatalogRecommendations(profileId, baseCatalog, mergedHeroItems, data.continueMovies, mergedContinueSeries, data.favoriteMovies, data.favoriteSeries)
        }
        _uiState.value = HomeUiState(
            trendingItems = data.trendingItems,
            activeTrendingIndex = previous.activeTrendingIndex
                .coerceIn(0, (data.trendingItems.size - 1).coerceAtLeast(0)),
            trendingPreferredLanguage = data.trendingPreferredLanguage,
            trendingSeasonCounts = data.trendingSeasonCounts,
            trendingExtras = previous.trendingExtras.filterKeys { key -> data.trendingItems.any { it.stableKey == key } },
            heroItems = mergedHeroItems,
            activeHeroIndex = 0,
            continueMovies = data.continueMovies,
            continueSeries = mergedContinueSeries,
            heroMetadata = previous.heroMetadata.filterKeys { key -> mergedHeroItems.any { it.homeKey == key } },
            featuredLogos = previous.featuredLogos.filterKeys { key -> rec.featured.any { it.stableKey == key } },
            recentLive = data.recentLive.ifEmpty { rec.fallbackLive },
            favoriteLive = data.favoriteLive,
            favoriteMovies = data.favoriteMovies,
            favoriteSeries = data.favoriteSeries,
            recentFeatured = rec.featured,
            recentlyAddedMovies = rec.recentMovies,
            recentlyAddedSeries = rec.recentSeries,
            topRatedMovies = rec.topRatedMovies,
            topRatedSeries = rec.topRatedSeries,
            becauseWatchedTitle = rec.becauseWatchedTitle,
            becauseWatchedMovies = rec.becauseWatchedMovies,
            becauseWatchedSeriesTitle = rec.becauseWatchedSeriesTitle,
            becauseWatchedSeries = rec.becauseWatchedSeries,
            config = data.config,
            recentGuide = data.recentGuide,
            favoriteGuide = data.favoriteGuide,
            isLoading = false,
        )
        app.done.dynamic.core.util.Perf.stamp("home-data")
        val emptyNow = mergedHeroItems.isEmpty() && rec.featured.isEmpty() && rec.recentMovies.isEmpty() && rec.recentSeries.isEmpty() && rec.topRatedMovies.isEmpty() && rec.topRatedSeries.isEmpty() && data.recentLive.isEmpty() && rec.fallbackLive.isEmpty()
        if (emptyNow && emptyRetryCount < 5) {
            emptyRetryCount++
            val backoffMs = 1_000L * emptyRetryCount
            viewModelScope.launch {
                delay(backoffMs)
                reloadRequests.emit(profileId)
            }
        } else if (!emptyNow) {
            emptyRetryCount = 0
        }
        _uiState.value.trendingItems.getOrNull(_uiState.value.activeTrendingIndex)?.let(::resolveTrendingExtras)
        _uiState.value.recentFeatured.firstOrNull()?.let(::resolveFeaturedLogo)
        // Enrich the 5 Featured Carousel items from Xtream get_vod_info if their panel omitted metadata.
        enrichFeaturedXtreamItems(_uiState.value.recentFeatured)
        // Keep watching shows every card as a still, so each needs its artwork up front, not on focus.
        _uiState.value.heroItems.indices.forEach { resolveHeroMetadata(it) }
    }

    private fun enrichFeaturedXtreamItems(items: List<HomeFeaturedItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            items.forEach { item ->
                val mf = item as? HomeFeaturedItem.Movie ?: return@forEach
                val m = mf.movie
                val remoteId = m.remoteId?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
                val existingOtv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")
                val alreadyRich = !m.plot.isNullOrBlank() &&
                    (!m.backdropUrl.isNullOrBlank() || !existingOtv?.backdropUrl.isNullOrBlank() || !existingOtv?.bgUrl.isNullOrBlank()) &&
                    (mf.genres.isNotEmpty() || existingOtv?.genre?.isNotEmpty() == true)
                if (alreadyRich) return@forEach
                if (!resolvingHeroKeys.add("xtfeat:${m.id}")) return@forEach
                try {
                    val src = runCatching { sourceDao.getById(m.sourceId) }.getOrNull() ?: return@forEach
                    if (src.type != app.done.dynamic.core.model.SourceType.XTREAM) return@forEach
                    val info = runCatching { xtreamClient.getVodInfo(src, remoteId) }.getOrNull() ?: return@forEach
                    val mergedOtv = (existingOtv ?: app.done.dynamic.core.parser.OtvExtraMeta(title = m.name)).let { cur ->
                        cur.copy(
                            trailer = cur.trailer?.takeIf { it.isNotBlank() } ?: info.trailer,
                            backdropUrl = cur.backdropUrl?.takeIf { it.isNotBlank() } ?: info.backdropUrl,
                            cast = cur.cast.ifEmpty { info.cast },
                            director = cur.director.ifEmpty { info.director },
                            genre = cur.genre.ifEmpty { info.genre },
                            country = cur.country.ifEmpty { info.country },
                            tmdbId = cur.tmdbId?.takeIf { it.isNotBlank() } ?: info.tmdbId,
                        )
                    }
                    app.done.dynamic.core.parser.OtvMetadataStore.putMeta(m.streamUrl, m.name, "movie", mergedOtv)
                    val updatedMovie = m.copy(
                        plot = m.plot?.takeIf { it.isNotBlank() } ?: info.plot,
                        backdropUrl = m.backdropUrl?.takeIf { it.isNotBlank() } ?: info.backdropUrl,
                        posterUrl = m.posterUrl?.takeIf { it.isNotBlank() } ?: info.posterUrl,
                        year = m.year ?: info.year,
                        durationSecs = m.durationSecs?.takeIf { it > 0 } ?: info.durationSecs,
                        rating = m.rating?.takeIf { it > 0.0 } ?: info.rating,
                    )
                    if (updatedMovie != m) {
                        runCatching { movieDao.updateAll(listOf(updatedMovie)) }
                    }
                    val updatedItem = mf.copy(
                        movie = updatedMovie,
                        trailerKey = mf.trailerKey?.takeIf { it.isNotBlank() } ?: mergedOtv.youtubeVideoId,
                        genres = mf.genres.ifEmpty { mergedOtv.genre },
                        bgUrl = mf.bgUrl?.takeIf { it.isNotBlank() } ?: mergedOtv.bgUrl ?: mergedOtv.backdropUrl,
                    )
                    val curList = _uiState.value.recentFeatured
                    val idx = curList.indexOfFirst { it.stableKey == mf.stableKey }
                    if (idx >= 0) {
                        val nextList = curList.toMutableList().apply { this[idx] = updatedItem }
                        _uiState.value = _uiState.value.copy(recentFeatured = nextList)
                    }
                } finally {
                    resolvingHeroKeys.remove("xtfeat:${m.id}")
                }
            }
        }
    }

    private fun resolveHeroMetadata(index: Int) {
        val item = _uiState.value.heroItems.getOrNull(index) ?: return
        if (item is HeroItem.LiveHero) return

        val key = item.homeKey
        if (_uiState.value.heroMetadata.containsKey(key)) return
        if (!resolvingHeroKeys.add(key)) return

        viewModelScope.launch {
            try {
                // Off the cold-start path: the rails paint first, the stills fill in after.
                delay(250)
                if (_uiState.value.heroItems.none { it.homeKey == key }) return@launch

                val resolved = withContext(Dispatchers.IO) { heroMetadata(item) } ?: return@launch
                _uiState.value = _uiState.value.copy(
                    heroMetadata = _uiState.value.heroMetadata + (key to resolved),
                )
            } finally {
                resolvingHeroKeys.remove(key)
            }
        }
    }

    /** Resolve title logo on demand for the currently displayed Featured Hero Carousel slide (local OTV/M3U first, TMDB only if absent). */
    fun resolveFeaturedLogo(item: HomeFeaturedItem) {
        val key = item.stableKey
        if (_uiState.value.featuredLogos.containsKey(key)) return
        if (!resolvingHeroKeys.add("feat:$key")) return
        viewModelScope.launch {
            try {
                val localLogo = when (item) {
                    is HomeFeaturedItem.Movie -> app.done.dynamic.core.parser.OtvMetadataStore
                        .findForItem(item.movie.streamUrl, item.movie.name, "movie")?.titleLogoUrl
                    is HomeFeaturedItem.Series -> app.done.dynamic.core.parser.OtvMetadataStore
                        .findByTitle("series", item.series.name)?.titleLogoUrl
                }?.takeIf { it.isNotBlank() }
                val logoUrl = localLogo ?: withContext(Dispatchers.IO) {
                    when (item) {
                        is HomeFeaturedItem.Movie -> MetadataImages.logo(runCatching { metadata.resolveMovie(item.movie) }.getOrNull()?.logoPath)
                        is HomeFeaturedItem.Series -> MetadataImages.logo(runCatching { metadata.resolveSeries(item.series) }.getOrNull()?.logoPath)
                    }
                }
                if (!logoUrl.isNullOrBlank()) {
                    _uiState.value = _uiState.value.copy(
                        featuredLogos = _uiState.value.featuredLogos + (key to logoUrl),
                    )
                }
            } finally {
                resolvingHeroKeys.remove("feat:$key")
            }
        }
    }

    private suspend fun heroMetadata(item: HeroItem): HomeHeroMetadata? = when (item) {
        is HeroItem.MovieHero -> {
            var localOtv = app.done.dynamic.core.parser.OtvMetadataStore
                .findForItem(item.movie.streamUrl, item.movie.name, "movie")
            var localBg = localOtv?.bgUrl?.takeIf { it.isNotBlank() }
                ?: localOtv?.backdropUrl?.takeIf { it.isNotBlank() }
                ?: item.movie.backdropUrl?.takeIf { it.isNotBlank() }
            // For Xtream movies in "Seguir viendo", fetch get_vod_info once if horizontal backdrop is missing!
            if (localBg == null) {
                val remoteId = item.movie.remoteId?.trim()?.takeIf { it.isNotEmpty() }
                val src = if (remoteId != null) runCatching { sourceDao.getById(item.movie.sourceId) }.getOrNull() else null
                if (src != null && src.type == app.done.dynamic.core.model.SourceType.XTREAM && remoteId != null) {
                    val info = runCatching { xtreamClient.getVodInfo(src, remoteId) }.getOrNull()
                    if (info != null) {
                        val mergedOtv = (localOtv ?: app.done.dynamic.core.parser.OtvExtraMeta(title = item.movie.name)).let { cur ->
                            cur.copy(
                                trailer = cur.trailer?.takeIf { it.isNotBlank() } ?: info.trailer,
                                backdropUrl = cur.backdropUrl?.takeIf { it.isNotBlank() } ?: info.backdropUrl,
                                cast = cur.cast.ifEmpty { info.cast },
                                director = cur.director.ifEmpty { info.director },
                                genre = cur.genre.ifEmpty { info.genre },
                                country = cur.country.ifEmpty { info.country },
                                tmdbId = cur.tmdbId?.takeIf { it.isNotBlank() } ?: info.tmdbId,
                            )
                        }
                        app.done.dynamic.core.parser.OtvMetadataStore.putMeta(item.movie.streamUrl, item.movie.name, "movie", mergedOtv)
                        localOtv = mergedOtv
                        localBg = info.backdropUrl?.takeIf { it.isNotBlank() }
                        val updated = item.movie.copy(
                            plot = item.movie.plot?.takeIf { it.isNotBlank() } ?: info.plot,
                            backdropUrl = item.movie.backdropUrl?.takeIf { it.isNotBlank() } ?: info.backdropUrl,
                            posterUrl = item.movie.posterUrl?.takeIf { it.isNotBlank() } ?: info.posterUrl,
                            year = item.movie.year ?: info.year,
                            durationSecs = item.movie.durationSecs?.takeIf { it > 0 } ?: info.durationSecs,
                            rating = item.movie.rating?.takeIf { it > 0.0 } ?: info.rating,
                        )
                        if (updated != item.movie) runCatching { movieDao.updateAll(listOf(updated)) }
                    }
                }
            }
            val localLogo = localOtv?.titleLogoUrl?.takeIf { it.isNotBlank() }
            val cache = if (localLogo != null && localBg != null) null
                else runCatching { metadata.resolveMovie(item.movie) }.getOrNull()
            val logo = localLogo ?: MetadataImages.logo(cache?.logoPath)
            val bg = localBg ?: MetadataImages.backdrop(cache?.backdropPath, size = "w1280")
            if (logo != null || bg != null || !cache?.overview.isNullOrBlank()) {
                HomeHeroMetadata(
                    backdropUrl = bg,
                    logoUrl = logo,
                    plot = cache?.overview?.takeIf { it.isNotBlank() },
                )
            } else null
        }
        is HeroItem.SeriesHero -> {
            val localLogo = app.done.dynamic.core.parser.OtvMetadataStore
                .findByTitle("series", item.series.name)?.titleLogoUrl?.takeIf { it.isNotBlank() }
            val hasEpStill = !item.episode.imageUrl.isNullOrBlank()
            val episode = if (hasEpStill) null else runCatching { metadata.resolveEpisode(item.series, item.episode) }.getOrNull()
            val show = if (localLogo != null && hasEpStill) null else runCatching { metadata.resolveSeries(item.series) }.getOrNull()
            val epStill = item.episode.imageUrl?.takeIf { it.isNotBlank() }
                ?: MetadataImages.backdrop(episode?.backdropPath ?: episode?.posterPath, size = "w780")
            val logo = localLogo ?: MetadataImages.logo(show?.logoPath)
            when {
                epStill != null || logo != null || show != null || episode != null -> HomeHeroMetadata(
                    backdropUrl = epStill ?: MetadataImages.backdrop(show?.backdropPath, size = "w1280"),
                    logoUrl = logo,
                    plot = episode?.overview?.takeIf { it.isNotBlank() } ?: show?.overview?.takeIf { it.isNotBlank() },
                )
                else -> null
            }
        }
        is HeroItem.LiveHero -> null
    }

    private suspend fun currentProfileId(): Long? {
        val preferred = settings.activeProfileId.first()
        return if (preferred >= 0) profileDao.resolveExistingProfileId(preferred) else null
    }


    private data class CatalogRecommendations(
        val featured: List<HomeFeaturedItem> = emptyList(),
        val recentMovies: List<MovieEntity> = emptyList(),
        val recentSeries: List<SeriesEntity> = emptyList(),
        val topRatedMovies: List<MovieEntity> = emptyList(),
        val topRatedSeries: List<SeriesEntity> = emptyList(),
        val becauseWatchedTitle: String? = null,
        val becauseWatchedMovies: List<MovieEntity> = emptyList(),
        val becauseWatchedSeriesTitle: String? = null,
        val becauseWatchedSeries: List<SeriesEntity> = emptyList(),
        val fallbackLive: List<ChannelEntity> = emptyList(),
    )

    private data class BaseCatalog(
        val poolMovies: List<MovieEntity> = emptyList(),
        val poolSeries: List<SeriesEntity> = emptyList(),
    )

    /**
     * Supplements Home's "Seguir viendo" with any series whose latest episode has saved progress
     * (> 0 ms), even if the user switched to the next episode and backed out within the first 10s.
     * Ensures Home stays 100% in sync with what the Series detail screen shows.
     */
    private suspend fun augmentSeriesContinuation(
        profileId: Long,
        baseHeroItems: List<HeroItem>,
        baseContinueSeries: List<LauncherContinuationItem>,
        config: HomeConfig,
    ): Pair<List<HeroItem>, List<LauncherContinuationItem>> {
        if (!config.heroIncludeSeries) return baseHeroItems to baseContinueSeries
        if (!runCatching { settings.savesHistory(profileId, MediaType.SERIES) }.getOrDefault(true)) {
            return baseHeroItems to baseContinueSeries
        }
        val activeSeriesSources = runCatching {
            app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, profileId, MediaType.SERIES).toSet()
        }.getOrDefault(emptySet())
        if (activeSeriesSources.isEmpty()) return baseHeroItems to baseContinueSeries

        val allEpProgress = runCatching {
            progressDao.getForProfileType(profileId, MediaType.EPISODE)
        }.getOrDefault(emptyList())
        if (allEpProgress.isEmpty()) return baseHeroItems to baseContinueSeries

        val cust = runCatching { customize.observe(profileId, MediaType.SERIES).first() }.getOrNull()
        val hiddenCatIds = cust?.hiddenCategories?.takeIf { it.isNotEmpty() }?.let { hidden ->
            runCatching {
                categoryDao.observe(activeSeriesSources.toList(), MediaType.SERIES).first()
                    .filter { app.done.dynamic.core.customize.CustomizeKeys.category(it) in hidden }
                    .mapTo(HashSet()) { it.id }
            }.getOrDefault(emptySet())
        }.orEmpty()

        val latestBySeries = LinkedHashMap<Long, Pair<app.done.dynamic.core.database.entity.PlaybackProgressEntity, app.done.dynamic.core.database.entity.EpisodeEntity>>()
        val showById = HashMap<Long, SeriesEntity>()
        for (prog in allEpProgress) {
            if (prog.positionMs <= 0L || prog.durationMs <= 0L) continue
            val ep = seriesDao.getEpisodeById(prog.itemId) ?: continue
            val show = showById[ep.seriesId] ?: seriesDao.getSeriesById(ep.seriesId)?.also { showById[ep.seriesId] = it } ?: continue
            if (show.sourceId !in activeSeriesSources) continue
            if (!AdultCategoryClassifier.allows(profileId, show.categoryId, profileDao, categoryDao)) continue
            if (customize.sealsCategory(profileId, show.categoryId, anySession = true)) continue
            if (cust != null) {
                if (app.done.dynamic.core.customize.CustomizeKeys.series(show) in cust.hiddenItems) continue
                if (show.categoryId != null && show.categoryId in hiddenCatIds) continue
            }
            val prev = latestBySeries[show.id]
            if (prev == null || prog.updatedAt >= prev.first.updatedAt) {
                latestBySeries[show.id] = prog to ep
            }
        }

        val existingHeroSeriesIds = baseHeroItems.filterIsInstance<HeroItem.SeriesHero>().mapTo(HashSet()) { it.series.id }
        val extraHeroes = ArrayList<HeroItem.SeriesHero>()
        val extraContinuations = ArrayList<LauncherContinuationItem>()

        for ((seriesId, pair) in latestBySeries) {
            if (seriesId in existingHeroSeriesIds) continue
            val (prog, ep) = pair
            val show = showById[seriesId] ?: continue
            val complete = prog.durationMs > 0L && prog.positionMs >= (prog.durationMs * 0.95f).toLong()
            val targetEp = if (complete) {
                val ordered = seriesDao.episodesBySeriesOnce(seriesId)
                    .sortedWith(app.done.dynamic.core.content.EpisodeOrder.episodes)
                val idx = ordered.indexOfFirst { it.id == ep.id }
                if (idx >= 0 && idx < ordered.lastIndex) ordered[idx + 1] else continue
            } else ep
            val isNext = complete && targetEp.id != ep.id
            val displayShowName = cust?.itemNames?.get(app.done.dynamic.core.customize.CustomizeKeys.series(show)) ?: show.name
            val durMs = if (isNext) (targetEp.durationSecs?.times(1000L) ?: prog.durationMs) else prog.durationMs
            val posMs = if (isNext) 0L else prog.positionMs
            val item = LauncherContinuationItem(
                kind = app.done.dynamic.core.launcher.LauncherContinuationKind.EPISODE,
                sourceItemId = ep.id,
                targetItemId = targetEp.id,
                stableKey = "episode:${show.sourceId}:${show.remoteId ?: show.name}:${ep.remoteId ?: "${ep.seasonNumber}-${ep.episodeNumber}"}",
                title = targetEp.name.ifBlank { displayShowName },
                subtitle = null,
                posterUrl = show.posterUrl,
                playbackUri = app.done.dynamic.core.launcher.LauncherDeepLink.Episode(
                    seriesSourceId = show.sourceId,
                    seriesRemoteId = show.remoteId,
                    seriesName = show.name,
                    episodeRemoteId = targetEp.remoteId,
                    season = targetEp.seasonNumber,
                    episode = targetEp.episodeNumber,
                    seriesItemId = show.id,
                    episodeItemId = targetEp.id,
                ).toUri(),
                lastEngagementAt = prog.updatedAt,
                durationMs = durMs,
                positionMs = posMs,
                watchNextType = if (isNext) app.done.dynamic.core.launcher.LauncherWatchNextType.NEXT
                else app.done.dynamic.core.launcher.LauncherWatchNextType.CONTINUE,
                containerTitle = displayShowName,
                seasonNumber = targetEp.seasonNumber,
                episodeNumber = targetEp.episodeNumber,
            )
            val displayShow = if (displayShowName != show.name) show.copy(name = displayShowName) else show
            extraHeroes += HeroItem.SeriesHero(displayShow, targetEp, item)
            extraContinuations += item
        }

        if (extraHeroes.isEmpty()) return baseHeroItems to baseContinueSeries

        val mergedHeroes = (baseHeroItems + extraHeroes)
            .sortedByDescending { it.lastEngagementAt }
            .distinctBy {
                when (it) {
                    is HeroItem.SeriesHero -> "s:${it.series.id}"
                    is HeroItem.MovieHero -> "m:${it.movie.id}"
                    is HeroItem.LiveHero -> "l:${it.channel.id}"
                }
            }
            .take(10)
        val mergedContinue = (baseContinueSeries + extraContinuations)
            .sortedByDescending { it.lastEngagementAt }
            .distinctBy { it.containerTitle ?: it.stableKey }
            .take(10)
        return mergedHeroes to mergedContinue
    }

    private suspend fun loadBaseCatalog(profileId: Long): BaseCatalog = coroutineScope {
        val movieSources = runCatching {
            app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, profileId, MediaType.MOVIE)
        }.getOrDefault(emptyList())
        val seriesSources = runCatching {
            app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, profileId, MediaType.SERIES)
        }.getOrDefault(emptyList())
        val mDef = async {
            if (movieSources.isEmpty()) emptyList() else runCatching {
                val res = movieDao.pagingAllDateAdded(movieSources).load(
                    androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = 120, placeholdersEnabled = false),
                )
                (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
            }.getOrDefault(emptyList())
        }
        val sDef = async {
            if (seriesSources.isEmpty()) emptyList() else runCatching {
                val res = seriesDao.pagingAllDateAdded(seriesSources).load(
                    androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = 120, placeholdersEnabled = false),
                )
                (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
            }.getOrDefault(emptyList())
        }
        val rawMovies = mDef.await()
        val rawSeries = sDef.await()
        val isKids = runCatching { profileDao.getById(profileId)?.isKids == true }.getOrDefault(false)
        if (!isKids) return@coroutineScope BaseCatalog(rawMovies, rawSeries)

        val movieCats = if (movieSources.isEmpty()) emptyList() else runCatching { categoryDao.observe(movieSources, MediaType.MOVIE).first() }.getOrDefault(emptyList())
        val seriesCats = if (seriesSources.isEmpty()) emptyList() else runCatching { categoryDao.observe(seriesSources, MediaType.SERIES).first() }.getOrDefault(emptyList())
        val movieCatNames = movieCats.associate { it.id to it.name }
        val seriesCatNames = seriesCats.associate { it.id to it.name }
        val hiddenMovieCats = AdultCategoryClassifier.hiddenCategoryIds(movieCats, emptySet(), isKidsProfile = true)
        val hiddenSeriesCats = AdultCategoryClassifier.hiddenCategoryIds(seriesCats, emptySet(), isKidsProfile = true)

        val kidsMovies = rawMovies.filter { m ->
            if (m.categoryId != null && m.categoryId in hiddenMovieCats) return@filter false
            val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")
            AdultCategoryClassifier.isKidsAllowedTitle(
                ageRating = otv?.ageRating,
                adult = otv?.adult == true,
                genres = otv?.genre.orEmpty(),
                categoryName = m.categoryId?.let { movieCatNames[it] },
            )
        }
        val kidsSeries = rawSeries.filter { s ->
            if (s.categoryId != null && s.categoryId in hiddenSeriesCats) return@filter false
            val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
            AdultCategoryClassifier.isKidsAllowedTitle(
                ageRating = otv?.ageRating,
                adult = otv?.adult == true,
                genres = otv?.genre.orEmpty(),
                categoryName = s.categoryId?.let { seriesCatNames[it] },
            )
        }
        BaseCatalog(kidsMovies, kidsSeries)
    }

    private suspend fun buildCatalogRecommendations(
        profileId: Long,
        base: BaseCatalog,
        heroItems: List<HeroItem>,
        continueMovies: List<LauncherContinuationItem>,
        continueSeries: List<LauncherContinuationItem>,
        favoriteMovies: List<MovieEntity>,
        favoriteSeries: List<SeriesEntity>,
    ): CatalogRecommendations {
        val poolMovies = base.poolMovies
        val poolSeries = base.poolSeries

        val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
        val recentMovies = poolMovies.filter { m ->
            val ts = m.addedAt ?: return@filter false
            if (ts <= 0L) return@filter false
            val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
            sec >= cutoffSec
        }.sortedWith(
            compareByDescending<MovieEntity> { m ->
                val ts = m.addedAt ?: 0L
                if (ts > 10_000_000_000L) ts / 1000L else ts
            }.thenBy { it.sortOrder }.thenBy { it.id },
        ).take(24)
        val recentSeries = poolSeries.filter { s ->
            val ts = s.addedAt ?: return@filter false
            if (ts <= 0L) return@filter false
            val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
            sec >= cutoffSec
        }.sortedWith(
            compareByDescending<SeriesEntity> { s ->
                val ts = s.addedAt ?: 0L
                if (ts > 10_000_000_000L) ts / 1000L else ts
            }.thenBy { it.sortOrder }.thenBy { it.id },
        ).take(24)
        // Personalized taste profile from watched history, in-progress items & favorites (genres, directors, cast, categories)
        val movieHistIds = runCatching { historyDao.getForProfileType(profileId, MediaType.MOVIE).map { it.itemId } }.getOrDefault(emptyList())
        val movieProgRows = runCatching { progressDao.getForProfileType(profileId, MediaType.MOVIE) }.getOrDefault(emptyList())
        val finishedMovieIds = movieProgRows
            .filter { it.durationMs > 0L && it.positionMs >= (it.durationMs * 0.90f).toLong() }
            .mapTo(HashSet()) { it.itemId }
        val tasteMovieSeedIds = (movieHistIds.take(20) + movieProgRows.map { it.itemId }.take(20) + favoriteMovies.map { it.id }).distinct().take(35)
        val tasteMovieSeeds = if (tasteMovieSeedIds.isEmpty()) emptyList()
        else runCatching { movieDao.getByIds(tasteMovieSeedIds) }.getOrDefault(emptyList())

        val topMovies = if (tasteMovieSeeds.isEmpty()) {
            poolMovies
                .sortedByDescending { it.rating ?: 0.0 }
                .filter { (it.rating ?: 0.0) >= 6.5 }
                .ifEmpty { poolMovies.take(15) }
                .take(15)
        } else {
            val favGenres = HashMap<String, Int>()
            val favDirectors = HashMap<String, Int>()
            val favCast = HashMap<String, Int>()
            val favCategories = HashMap<Long, Int>()
            tasteMovieSeeds.forEach { sm ->
                sm.categoryId?.let { cid -> favCategories[cid] = (favCategories[cid] ?: 0) + 1 }
                val meta = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(sm.streamUrl, sm.name, "movie")
                meta?.genre?.forEach { g -> val k = g.trim().lowercase(); if (k.isNotEmpty()) favGenres[k] = (favGenres[k] ?: 0) + 1 }
                meta?.director?.forEach { d -> val k = d.trim().lowercase(); if (k.isNotEmpty()) favDirectors[k] = (favDirectors[k] ?: 0) + 1 }
                meta?.cast?.take(6)?.forEach { c -> val k = c.trim().lowercase(); if (k.isNotEmpty()) favCast[k] = (favCast[k] ?: 0) + 1 }
            }
            val seedIdSet = tasteMovieSeedIds.toHashSet()
            poolMovies
                .filter { it.id !in finishedMovieIds && it.id !in seedIdSet }
                .map { cand ->
                    val cm = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(cand.streamUrl, cand.name, "movie")
                    var taste = 0.0
                    cand.categoryId?.let { cid -> taste += (favCategories[cid] ?: 0).coerceAtMost(4) * 2.5 }
                    cm?.genre?.forEach { g -> taste += (favGenres[g.trim().lowercase()] ?: 0).coerceAtMost(5) * 3.5 }
                    cm?.director?.forEach { d -> taste += (favDirectors[d.trim().lowercase()] ?: 0).coerceAtMost(3) * 5.0 }
                    cm?.cast?.take(6)?.forEach { c -> taste += (favCast[c.trim().lowercase()] ?: 0).coerceAtMost(3) * 2.0 }
                    val quality = (cand.rating ?: 6.0).coerceIn(0.0, 10.0) * 1.2
                    cand to (taste + quality)
                }
                .sortedByDescending { it.second }
                .map { it.first }
                .ifEmpty { poolMovies.take(15) }
                .take(15)
        }

        val seriesHistIds = runCatching { historyDao.getForProfileType(profileId, MediaType.SERIES).map { it.itemId } }.getOrDefault(emptyList())
        val tasteSeriesSeedIds = (seriesHistIds.take(20) + continueSeries.map { it.sourceItemId } + favoriteSeries.map { it.id }).distinct().take(35)
        val tasteSeriesSeeds = if (tasteSeriesSeedIds.isEmpty()) emptyList()
        else runCatching { seriesDao.getSeriesByIds(tasteSeriesSeedIds) }.getOrDefault(emptyList())

        val topSeries = if (tasteSeriesSeeds.isEmpty()) {
            poolSeries
                .sortedByDescending { it.rating ?: 0.0 }
                .filter { (it.rating ?: 0.0) >= 6.5 }
                .ifEmpty { poolSeries.take(15) }
                .take(15)
        } else {
            val favGenres = HashMap<String, Int>()
            val favDirectors = HashMap<String, Int>()
            val favCast = HashMap<String, Int>()
            val favCategories = HashMap<Long, Int>()
            tasteSeriesSeeds.forEach { ss ->
                ss.categoryId?.let { cid -> favCategories[cid] = (favCategories[cid] ?: 0) + 1 }
                val meta = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", ss.name)
                meta?.genre?.forEach { g -> val k = g.trim().lowercase(); if (k.isNotEmpty()) favGenres[k] = (favGenres[k] ?: 0) + 1 }
                meta?.director?.forEach { d -> val k = d.trim().lowercase(); if (k.isNotEmpty()) favDirectors[k] = (favDirectors[k] ?: 0) + 1 }
                meta?.cast?.take(6)?.forEach { c -> val k = c.trim().lowercase(); if (k.isNotEmpty()) favCast[k] = (favCast[k] ?: 0) + 1 }
            }
            val seedIdSet = tasteSeriesSeedIds.toHashSet()
            poolSeries
                .filter { it.id !in seedIdSet }
                .map { cand ->
                    val cm = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", cand.name)
                    var taste = 0.0
                    cand.categoryId?.let { cid -> taste += (favCategories[cid] ?: 0).coerceAtMost(4) * 2.5 }
                    cm?.genre?.forEach { g -> taste += (favGenres[g.trim().lowercase()] ?: 0).coerceAtMost(5) * 3.5 }
                    cm?.director?.forEach { d -> taste += (favDirectors[d.trim().lowercase()] ?: 0).coerceAtMost(3) * 5.0 }
                    cm?.cast?.take(6)?.forEach { c -> taste += (favCast[c.trim().lowercase()] ?: 0).coerceAtMost(3) * 2.0 }
                    val quality = (cand.rating ?: 6.0).coerceIn(0.0, 10.0) * 1.2
                    cand to (taste + quality)
                }
                .sortedByDescending { it.second }
                .map { it.first }
                .ifEmpty { poolSeries.take(15) }
                .take(15)
        }

        val fallbackLive = if (poolMovies.isEmpty() && poolSeries.isEmpty() && heroItems.isEmpty()) {
            val liveSources = runCatching {
                app.done.dynamic.core.repository.activeSourceIds(settings, sourceDao, profileId, MediaType.LIVE)
            }.getOrDefault(emptyList())
            if (liveSources.isEmpty()) emptyList()
            else runCatching { channelDao.snapshotAll(liveSources, 15) }.getOrDefault(emptyList())
        } else emptyList()

        val heroMoviePool = recentMovies.ifEmpty { poolMovies }
        val heroSeriesPool = recentSeries.ifEmpty { poolSeries }
        val movieHeroCandidates = heroMoviePool.take(5).map { m ->
            val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")
            HomeFeaturedItem.Movie(
                movie = m,
                trailerKey = otv?.youtubeVideoId,
                genres = otv?.genre.orEmpty(),
                bgUrl = otv?.backdropUrl ?: otv?.bgUrl,
            )
        }
        val seriesHeroCandidates = heroSeriesPool.take(5).map { s ->
            val otv = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", s.name)
            HomeFeaturedItem.Series(
                series = s,
                trailerKey = otv?.youtubeVideoId,
                genres = otv?.genre.orEmpty(),
                bgUrl = otv?.backdropUrl ?: otv?.bgUrl,
            )
        }

        // Combine & sort newest first, keeping up to 5 featured titles for the Home Hero Carousel
        val featured = (movieHeroCandidates + seriesHeroCandidates)
            .sortedWith(
                compareByDescending<HomeFeaturedItem> { it.addedAt }
                    .thenByDescending { !it.backdropUrl.isNullOrBlank() }
                    .thenByDescending { it.rating ?: 0.0 },
            )
            .take(5)

        val seedMovieHero = heroItems.filterIsInstance<HeroItem.MovieHero>().firstOrNull()?.movie
            ?: continueMovies.firstOrNull()?.let { runCatching { movieDao.getById(it.sourceItemId) }.getOrNull() }
            ?: favoriteMovies.firstOrNull()
        val seedSeriesHero = heroItems.filterIsInstance<HeroItem.SeriesHero>().firstOrNull()?.series
            ?: continueSeries.firstOrNull()?.let { runCatching { seriesDao.getSeriesById(it.sourceItemId) }.getOrNull() }
            ?: favoriteSeries.firstOrNull()

        var becauseTitle: String? = null
        var becauseMovies: List<MovieEntity> = emptyList()
        var becauseSeriesTitle: String? = null
        var becauseSeries: List<SeriesEntity> = emptyList()

        if (seedMovieHero != null) {
            val seedMeta = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(seedMovieHero.streamUrl, seedMovieHero.name, "movie")
            val seedGenres = seedMeta?.genre.orEmpty().map { it.lowercase() }.toSet()
            val seedDirectors = seedMeta?.director.orEmpty().map { it.lowercase() }.toSet()
            val seedWords = seedMovieHero.name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 4 }.toSet()
            val scored = poolMovies.filter { it.id != seedMovieHero.id }.map { cand ->
                val cm = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(cand.streamUrl, cand.name, "movie")
                var score = 0
                if (seedMovieHero.categoryId != null && cand.categoryId == seedMovieHero.categoryId) score += 2
                if (seedGenres.isNotEmpty() && cm != null) score += cm.genre.count { it.lowercase() in seedGenres } * 4
                if (seedDirectors.isNotEmpty() && cm != null) score += cm.director.count { it.lowercase() in seedDirectors } * 5
                if (seedWords.isNotEmpty()) score += cand.name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).count { it in seedWords } * 3
                cand to score
            }.filter { it.second > 0 }
                .sortedWith(compareByDescending<Pair<MovieEntity, Int>> { it.second }.thenByDescending { it.first.rating ?: 0.0 })
                .map { it.first }
                .take(14)
            if (scored.isNotEmpty()) {
                becauseTitle = seedMovieHero.name
                becauseMovies = scored
            }
        }
        if (seedSeriesHero != null) {
            val seedMeta = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", seedSeriesHero.name)
            val seedGenres = seedMeta?.genre.orEmpty().map { it.lowercase() }.toSet()
            val seedWords = seedSeriesHero.name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 4 }.toSet()
            val scored = poolSeries.filter { it.id != seedSeriesHero.id }.map { cand ->
                val cm = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", cand.name)
                var score = 0
                if (seedSeriesHero.categoryId != null && cand.categoryId == seedSeriesHero.categoryId) score += 2
                if (seedGenres.isNotEmpty() && cm != null) score += cm.genre.count { it.lowercase() in seedGenres } * 4
                if (seedWords.isNotEmpty()) score += cand.name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).count { it in seedWords } * 3
                cand to score
            }.filter { it.second > 0 }
                .sortedWith(compareByDescending<Pair<SeriesEntity, Int>> { it.second }.thenByDescending { it.first.rating ?: 0.0 })
                .map { it.first }
                .take(14)
            val finalSeriesRecs = scored.ifEmpty {
                poolSeries.filter { it.id != seedSeriesHero.id }
                    .sortedByDescending { it.rating ?: 0.0 }
                    .take(14)
            }
            if (finalSeriesRecs.isNotEmpty()) {
                becauseSeriesTitle = seedSeriesHero.name
                becauseSeries = finalSeriesRecs
            }
        }

        return CatalogRecommendations(
            featured = featured,
            recentMovies = recentMovies.take(24),
            recentSeries = recentSeries.take(24),
            topRatedMovies = topMovies.take(15),
            topRatedSeries = topSeries.take(15),
            becauseWatchedTitle = becauseTitle,
            becauseWatchedMovies = becauseMovies,
            becauseWatchedSeriesTitle = becauseSeriesTitle,
            becauseWatchedSeries = becauseSeries,
            fallbackLive = fallbackLive,
        )
    }

}
