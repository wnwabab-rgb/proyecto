@file:OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)

package app.done.dynamic.features.series

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import app.done.dynamic.core.customize.CustomizationStore
import app.done.dynamic.core.customize.SectionCustomizations
import app.done.dynamic.core.content.seriesCountFlow
import app.done.dynamic.core.categorylock.clearWhenSealed
import app.done.dynamic.core.categorylock.lockAwareCountsByContexts
import app.done.dynamic.core.categorylock.visibleOnceRead
import app.done.dynamic.core.customize.seals
import app.done.dynamic.core.customize.sealsItemIn
import app.done.dynamic.core.customize.CategoryMove
import app.done.dynamic.core.customize.CategoryRailEditor
import app.done.dynamic.core.customize.railCategories
import app.done.dynamic.core.customize.CustomizeKeys
import app.done.dynamic.core.database.dao.CategoryDao
import app.done.dynamic.core.database.dao.ContentOrderDao
import app.done.dynamic.core.database.dao.CustomCategoryDao
import app.done.dynamic.core.database.dao.FavoriteDao
import app.done.dynamic.core.database.dao.HistoryDao
import app.done.dynamic.core.database.dao.ProgressDao
import app.done.dynamic.core.database.dao.ProfileDao
import app.done.dynamic.core.database.dao.SeriesDao
import app.done.dynamic.core.database.dao.SeriesSortOrderDao
import app.done.dynamic.core.database.dao.SourceDao
import app.done.dynamic.core.database.dao.resolveExistingProfileId
import app.done.dynamic.core.database.entity.DownloadEntity
import app.done.dynamic.core.database.entity.EpisodeEntity
import app.done.dynamic.core.database.entity.FavoriteEntity
import app.done.dynamic.core.database.entity.PlaybackProgressEntity
import app.done.dynamic.core.database.entity.ContentOrderEntity
import app.done.dynamic.core.database.entity.SeriesEntity
import app.done.dynamic.core.database.entity.WatchHistoryEntity
import app.done.dynamic.core.launcher.LauncherIntegrationRepository
import app.done.dynamic.core.model.MediaType
import app.done.dynamic.core.util.throttleLatest
import app.done.dynamic.core.download.DownloadManager
import app.done.dynamic.core.repository.EpisodeLoad
import app.done.dynamic.core.repository.SeriesRepository
import app.done.dynamic.core.storage.StorageAccess
import app.done.dynamic.core.storage.MediaFolders
import app.done.dynamic.features.customize.MoveTarget
import app.done.dynamic.core.customize.CategoryRestorePlan
import app.done.dynamic.core.customize.planCategoryRestore
import app.done.dynamic.core.customize.restoreCategoryToDefault
import app.done.dynamic.core.database.entity.nameKeyOf
import app.done.dynamic.features.live.LiveRailItem
import app.done.dynamic.core.repository.activeProfileSources
import app.done.dynamic.core.settings.SettingsRepository
import app.done.dynamic.player.MediaMeta
import app.done.dynamic.player.DOnePlayer
import app.done.dynamic.player.PlaylistItem
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.core.live.LiveKey
import app.done.dynamic.core.live.parseLiveKey
import app.done.dynamic.core.live.serialize

class SeriesViewModel(
    private val seriesDao: SeriesDao,
    /** Lets the browse screen tell core's drain which category to fill first. */
    private val catalogPriority: app.done.dynamic.core.sync.CatalogPriority,
    private val categoryDao: CategoryDao,
    private val favoriteDao: FavoriteDao,
    private val historyDao: HistoryDao,
    private val userDataWriter: app.done.dynamic.core.backup.UserDataWriter,
    private val progressDao: ProgressDao,
    private val profileDao: ProfileDao,
    private val sourceDao: SourceDao,
    private val seriesRepository: SeriesRepository,
    private val settings: SettingsRepository,
    private val customize: CustomizationStore,
    private val player: DOnePlayer,
    private val downloadManager: DownloadManager,
    private val launcherIntegrationRepository: LauncherIntegrationRepository,
    private val contentOrderDao: ContentOrderDao,
    private val customCategoryDao: CustomCategoryDao,
    private val seriesSortOrderDao: SeriesSortOrderDao,
    private val metadata: app.done.dynamic.core.metadata.MetadataRepository,
    private val externalPlayerLauncher: app.done.dynamic.core.player.ExternalPlayerLauncher,
    private val streamUrlResolver: app.done.dynamic.core.stalker.StreamUrlResolver,
    private val subtitleController: app.done.dynamic.core.subtitles.SubtitleController,
    /** Leaving during the end credits saves the episode as finished. */
    private val skip: app.done.dynamic.player.SkipSegmentController,
) : ViewModel() {

    /** The categories' search text, held here so it survives the player (see LiveViewModel). */
    private val _categoryQuery = kotlinx.coroutines.flow.MutableStateFlow("")
    val categoryQuery: kotlinx.coroutines.flow.StateFlow<String> = _categoryQuery
    fun setCategoryQuery(query: String) { _categoryQuery.value = query }

    data class SeriesMoveState(val items: List<SeriesEntity>, val activeIndex: Int, val contextKey: String, val carried: Set<Long> = emptySet())
    private val _moveState = MutableStateFlow<SeriesMoveState?>(null)
    val moveState: StateFlow<SeriesMoveState?> = _moveState.asStateFlow()

    /** Hide and reorder a category from the rail — the same editor Settings → Customize writes through. */
    private val categoryEditor = CategoryRailEditor(customize, categoryDao, profileDao)

    private val _categoryMoveState = MutableStateFlow<CategoryMove?>(null)
    val categoryMoveState: StateFlow<CategoryMove?> = _categoryMoveState.asStateFlow()

    private data class Ctx(
        val profileId: Long,
        val sourceIds: List<Long>,
        val sourceNames: Map<Long, String>,
    )
    // Observe the active profile's sources reactively so adding/removing a playlist refreshes Series
    // immediately (was read once at startup, so a new playlist showed nothing until app restart).
    private val ctx: StateFlow<Ctx> = activeProfileSources(settings, sourceDao)
        .map { aps ->
            val ids = aps.seriesSourceIds
            Ctx(aps.profileId, ids, aps.sources.filter { it.id in ids }.associate { it.id to it.name })
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, Ctx(-1L, emptyList(), emptyMap()))

    private val folderContextKeys: StateFlow<Map<Long, String>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(emptyMap())
            else categoryDao.observe(c.sourceIds, MediaType.SERIES).map { cats ->
                cats.associateBy({ it.id }, { CustomizeKeys.category(it) })
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Contexts that actually have manual-order rows: only those folders pay the
     *  unindexable content_order join-sort; everything else stays on the plain indexed query. */
    private val orderedContexts: StateFlow<Set<String>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(emptySet())
            else contentOrderDao.observeContextKeys(c.profileId, MediaType.SERIES).map { it.toSet() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** This profile's customizations for Series, null until read: the item lists wait for them. */
    private val customOnceRead: StateFlow<SectionCustomizations?> = ctx
        .flatMapLatest { c -> customize.visibleOnceRead(c.profileId, MediaType.SERIES) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** This profile's hide/rename/reorder customizations for Series. */
    private val custom: StateFlow<SectionCustomizations> = customOnceRead.filterNotNull()
        .stateIn(viewModelScope, SharingStarted.Eagerly, SectionCustomizations())
    private val sealedCategoryIds: Flow<Set<Long>> = custom.map { it.sealedCategoryIds }.distinctUntilChanged()

    /** The user's custom combined categories with live member counts — the "Move to…" dialog's list. */
    val moveTargets: StateFlow<List<MoveTarget>> = combine(ctx, custom) { c, cust -> c to cust }
        .flatMapLatest { (c, cust) ->
            if (c.profileId < 0 || cust.customCategories.isEmpty()) flowOf(emptyList())
            else customCategoryDao.lockAwareCountsByContexts(
                c.profileId, MediaType.SERIES,
                cust.customCategories.map { it.id }, c.sourceIds.ifEmpty { listOf(-1L) }, cust.sealedCategoryIds,
            ).map { counts ->
                cust.customCategories.map { cc ->
                    MoveTarget(
                        id = cc.id,
                        displayName = cust.categoryNames[cc.id] ?: cc.name,
                        count = counts.firstOrNull { it.contextKey == cc.id }?.count ?: 0,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The stable key of a provider folder ([null] when the folder vanished) — the Move dialog's origin. */
    fun folderKey(id: Long): String? = folderContextKeys.value[id]

    /** Creates a custom category — the Move dialog's "＋ New category…" flow. */
    fun createCustomCategory(name: String) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            customize.createCustomCategory(pid, MediaType.SERIES, name)
        }
    }

    /**
     * Moves (or copies, [keepInOrigin]) one series into a custom category. The item is
     * appended at the category's tail (maxPosition + 1). Without [keepInOrigin] the item leaves its
     * origin: a favorite row is deleted, a custom-category membership row is deleted, and a provider
     * folder is marked in movedFromOrigin — the pager chain then drops it from that folder while
     * keeping it in All / search / recent.
     */
    fun moveToCategory(itemKey: String, itemId: Long, originKey: String, targetId: String, keepInOrigin: Boolean) {
        if (targetId == originKey) return
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            customCategoryDao.appendItem(pid, MediaType.SERIES, targetId, itemId)
            if (!keepInOrigin) {
                when {
                    originKey == ContentOrderEntity.FAV_CONTEXT -> userDataWriter.removeFavorite(pid, MediaType.SERIES, itemId)
                    CustomizeKeys.isCustom(originKey) -> userDataWriter.removeCustomCategoryMember(pid, MediaType.SERIES, originKey, itemId)
                    else -> customize.setItemMovedFromOrigin(pid, MediaType.SERIES, itemKey, originKey, moved = true)
                }
            }
        }
    }

    /**
     * Category DB ids of this profile's hidden Series categories — so hiding a category hides its
     * series everywhere (All, search, Home rails), not just the rail folder (mirrors Live TV).
     */
    private val hiddenCategoryIds: StateFlow<Set<Long>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) {
                flowOf(emptySet())
            } else {
                combine(categoryDao.observe(c.sourceIds, MediaType.SERIES), custom, profileDao.observeById(c.profileId)) { cats, cust, profile ->
                    app.done.dynamic.core.content.AdultCategoryClassifier.hiddenCategoryIds(
                        cats,
                        cust.hiddenCategories,
                        profile?.isKids == true,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val isKidsProfile: StateFlow<Boolean> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(false)
            else profileDao.observeById(c.profileId).map { it?.isKids == true }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val categoryNamesById: StateFlow<Map<Long, String>> = ctx
        .flatMapLatest { c ->
            if (c.sourceIds.isEmpty()) flowOf(emptyMap())
            else categoryDao.observe(c.sourceIds, MediaType.SERIES).map { cats -> cats.associate { it.id to it.name } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Customizations + resolved hidden-category ids + Kids state, bundled so the list pipeline takes one flow. */
    private data class CustState(val cust: SectionCustomizations, val hiddenCats: Set<Long>, val isKids: Boolean)
    private val custResolved: StateFlow<CustState?> = combine(customOnceRead, hiddenCategoryIds, isKidsProfile) { c, h, k ->
        c?.let { CustState(it, h, k) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** List ordering for this section (Provider order vs A–Z), persisted in DataStore. */
    val sortMode: StateFlow<SettingsRepository.SortMode> = settings.sortSeries
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.SortMode.DATE_ADDED)

    fun setSort(mode: SettingsRepository.SortMode) {
        viewModelScope.launch { settings.setSortSeries(mode) }
    }

    data class SeriesCatalogFilter(
        val year: Int? = null,
        val genre: String? = null,
        val person: String? = null,
    ) {
        val isEmpty: Boolean get() = year == null && genre.isNullOrBlank() && person.isNullOrBlank()
    }

    private val _catalogFilter = MutableStateFlow(SeriesCatalogFilter())
    val catalogFilter: StateFlow<SeriesCatalogFilter> = _catalogFilter.asStateFlow()

    fun setFilterYear(year: Int?) {
        _catalogFilter.value = _catalogFilter.value.copy(year = year)
        if (year != null) select(LiveKey.All)
    }

    fun setFilterGenre(genre: String?) {
        _catalogFilter.value = _catalogFilter.value.copy(genre = genre?.takeIf { it.isNotBlank() })
        if (!genre.isNullOrBlank()) select(LiveKey.All)
    }

    fun setFilterPerson(person: String?) {
        _catalogFilter.value = _catalogFilter.value.copy(person = person?.takeIf { it.isNotBlank() })
        if (!person.isNullOrBlank()) select(LiveKey.All)
    }

    fun clearCatalogFilter() {
        _catalogFilter.value = SeriesCatalogFilter()
    }

    fun markEpisodeWatchedById(episodeId: Long) {
        viewModelScope.launch {
            val ep = seriesDao.getEpisodeById(episodeId) ?: return@launch
            markEpisodeWatched(ep)
        }
    }

    fun selectRecentlyAdded() {
        if (recent14dCount.value == 0) select(LiveKey.All)
        else select(RECENT_14_DAYS_LIVE_KEY)
    }

    /** Recommends related series from the local catalog ("Más como esto") using OTV genres/director/title + category. */
    suspend fun relatedSeries(series: SeriesEntity, limit: Int = 10): List<SeriesEntity> {
        val ids = ctx.value.sourceIds
        if (ids.isEmpty()) return emptyList()
        val pool = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val byCat = series.categoryId?.let { cid ->
                runCatching {
                    val res = seriesDao.pagingByCategoryDateAdded(cid).load(
                        androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = 50, placeholdersEnabled = false),
                    )
                    (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
                }.getOrDefault(emptyList())
            }.orEmpty()
            val recent = runCatching {
                val res = seriesDao.pagingAllDateAdded(ids).load(
                    androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = 90, placeholdersEnabled = false),
                )
                (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
            }.getOrDefault(emptyList())
            (byCat + recent).distinctBy { it.id }
        }
        val seedMeta = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", series.name)
        val seedGenres = seedMeta?.genre.orEmpty().map { it.lowercase() }.toSet()
        val seedDirectors = seedMeta?.director.orEmpty().map { it.lowercase() }.toSet()
        val seedWords = series.name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 4 }.toSet()
        return pool.filter { it.id != series.id }.map { cand ->
            val cm = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", cand.name)
            var score = 0
            if (series.categoryId != null && cand.categoryId == series.categoryId) score += 2
            if (seedGenres.isNotEmpty() && cm != null) score += cm.genre.count { it.lowercase() in seedGenres } * 4
            if (seedDirectors.isNotEmpty() && cm != null) score += cm.director.count { it.lowercase() in seedDirectors } * 5
            if (seedWords.isNotEmpty()) score += cand.name.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).count { it in seedWords } * 3
            cand to score
        }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<SeriesEntity, Int>> { it.second }.thenByDescending { it.first.rating ?: 0.0 })
            .map { it.first }
            .take(limit)
            .ifEmpty { pool.filter { it.id != series.id }.take(limit) }
    }

    val viewMode: StateFlow<SettingsRepository.VodViewMode> = settings.vodViewMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.VodViewMode.GRID)

    fun toggleViewMode() {
        viewModelScope.launch {
            settings.setVodViewMode(
                if (viewMode.value == SettingsRepository.VodViewMode.GRID) SettingsRepository.VodViewMode.LIST
                else SettingsRepository.VodViewMode.GRID,
            )
        }
    }

    private val _selected = MutableStateFlow<LiveKey>(RECENT_14_DAYS_LIVE_KEY)
    val selectedKey: StateFlow<LiveKey> = _selected.asStateFlow()

    // A playlist switch can leave a category of the previous playlist selected. The rail no longer lists
    // it, so the heading fell back to the rail's first row while the titles kept coming from that old
    // category. Back to All whenever the selected folder is not on one of the playlists now shown.
    init {
        viewModelScope.launch {
            ctx.filter { it.profileId >= 0L }.map { it.sourceIds }.distinctUntilChanged().drop(1).collect { ids ->
                // The hero shows the focused title until another takes focus: not one the rail no longer has.
                if (_selectedSeries.value?.sourceId?.let { it !in ids } == true) _selectedSeries.value = null
                val key = _selected.value as? LiveKey.Folder ?: return@collect
                val sourceId = categoryDao.getById(key.id)?.sourceId
                if (sourceId == null || sourceId !in ids) _selected.value = LiveKey.All
            }
        }
    }

    // Bumped after a favourite/history mutation so the pager rebuilds its (manual, non-reactive)
    // PagingSource. Without this, unfavouriting on the Favorites category leaves the removed series in
    // the paged snapshot, which breaks focus restore (the stale row disposes under focus).
    private val _listRefresh = MutableStateFlow(0)
    private fun refreshList() { _listRefresh.value++ }
    fun refreshCatalog() { refreshList() }

    private val _search = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _search.asStateFlow()

    private val _selectedSeries = MutableStateFlow<SeriesEntity?>(null)
    val selectedSeries: StateFlow<SeriesEntity?> = _selectedSeries.asStateFlow()

    /** On-demand TMDB enrichment for the focused series (show-level), tagged with the series id to avoid
     *  stale meta during the debounce. Null when off or no confident match. */
    /** Bumped by [refetchSeriesMeta] to force the focused series' TMDB resolve to re-run after clearing its cache. */
    private val _seriesMetaTick = MutableStateFlow(0L)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    /** TMDB details already resolved this session, by title id: shown without the focus debounce. */
    private val resolvedMeta = java.util.concurrent.ConcurrentHashMap<Long, app.done.dynamic.core.database.entity.MetadataCacheEntity>()

    val selectedSeriesMeta: StateFlow<SeriesMeta?> = combine(_selectedSeries, _seriesMetaTick) { s, tick -> s to tick }
        .distinctUntilChanged { a, b -> a.first?.id == b.first?.id && a.second == b.second }
        // See MetadataRepository.FOCUS_DEBOUNCE_MS — 700 ms so scrolling past cards costs nothing.
        // A title resolved once this session shows at once; only an unseen one waits the focus debounce
        // (FOCUS_DEBOUNCE_MS: scrolling past cards must cost nothing), then reads the DB cache or TMDB.
        .transformLatest { (s, _) ->
            if (s == null) { emit(null); return@transformLatest }
            resolvedMeta[s.id]?.let { emit(SeriesMeta(s.id, it)); return@transformLatest }
            delay(app.done.dynamic.core.metadata.MetadataRepository.FOCUS_DEBOUNCE_MS)
            val cache = runCatching { metadata.resolveSeries(s) }.getOrNull()
            if (cache != null) {
                if (resolvedMeta.size > 500) resolvedMeta.clear()
                resolvedMeta[s.id] = cache
            }
            emit(SeriesMeta(s.id, cache))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    data class SeriesMeta(val seriesId: Long, val cache: app.done.dynamic.core.database.entity.MetadataCacheEntity?)

    /**
     * Poster fallback for tiles the provider gave no artwork for — see MovieViewModel.cachedPosters
     * for the reasoning. Cache-only: a DB read, never a TMDB call.
     */
    private val _posterProbe = MutableStateFlow<List<SeriesEntity>>(emptyList())
    private val _cachedPosters = MutableStateFlow<Map<Long, String>>(emptyMap())
    val cachedPosters: StateFlow<Map<Long, String>> = _cachedPosters.asStateFlow()

    fun onPosterlessVisible(series: List<SeriesEntity>) { _posterProbe.value = series }

    /** Source mode — the pane/details use it to flip provider/TMDB precedence. */
    val metadataMode: StateFlow<app.done.dynamic.core.metadata.MetadataMode> = settings.metadataMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), app.done.dynamic.core.metadata.MetadataMode.PROVIDER_PLUS_TMDB)

    private val _openedSeries = MutableStateFlow<SeriesEntity?>(null)
    val openedSeries: StateFlow<SeriesEntity?> = _openedSeries.asStateFlow()
    private val seriesBackStack = ArrayDeque<SeriesEntity>()

    // The series whose episode queue is currently playing — drives the player HUD's favorite toggle
    // (distinct from _openedSeries, which tracks the browse/detail selection).
    private val _playingSeries = MutableStateFlow<SeriesEntity?>(null)
    val playingSeries: StateFlow<SeriesEntity?> = _playingSeries.asStateFlow()

    private val _selectedSeason = MutableStateFlow(1)
    val selectedSeason: StateFlow<Int> = _selectedSeason.asStateFlow()

    private val _lastPlayedEpisodeId = MutableStateFlow<Long?>(null)
    val lastPlayedEpisodeId: StateFlow<Long?> = _lastPlayedEpisodeId.asStateFlow()

    private val _episodesLoading = MutableStateFlow(false)
    val episodesLoading: StateFlow<Boolean> = _episodesLoading.asStateFlow()

    /** Why the opened show has no episodes when the provider refused or failed the request; null otherwise. */
    private val _episodesFailure = MutableStateFlow<String?>(null)
    val episodesFailure: StateFlow<String?> = _episodesFailure.asStateFlow()

    /**
     * The queue item the player is actually on, pinned when it starts playing — the only thing a
     * resume position may be written against.
     *
     * Progress used to be matched by searching the *opened* series' episode list for the player's
     * current URL, and the profile was read at save time. Both were wrong: open a different series
     * while an episode plays and the match silently stopped saving, a Stalker episode URL is minted
     * per play and never matched at all, and switching profile mid-episode wrote the position into
     * the new profile's Continue Watching.
     */
    private data class PlayingEpisodeRef(val episode: EpisodeEntity, val profileId: Long, val contentKey: String?)

    private var playingEpisodeRef: PlayingEpisodeRef? = null

    /** The episode in the player, for the remote's Download shortcut. */
    fun playingEpisode(): EpisodeEntity? = playingEpisodeRef?.episode

    init {
        listOf(_selectedSeries, _openedSeries).forEach { viewModelScope.clearWhenSealed(it, sealedCategoryIds) { s -> s.categoryId } }
        // Periodically persist the playing episode's resume position (same cadence as movies).
        // Episodes were previously *read* on play but never saved — resume never actually worked.
        // This is the crash backstop; the real saves are on pause and on leaving the player.
        viewModelScope.launch {
            while (isActive) {
                delay(10_000)
                saveEpisodeProgressNow()
            }
        }
        // Save on pause too — pausing and walking away otherwise loses up to 10s, and everything
        // since the last tick if the app is killed while paused.
        viewModelScope.launch {
            var wasPlaying = false
            player.isPlaying.collect { playing ->
                if (wasPlaying && !playing) saveEpisodeProgressNow()
                wasPlaying = playing
            }
        }
        // Auto-play continuation across seasons: the player advances within a season itself, then signals
        // here when a season's last episode finishes so we can start the next season's first episode.
        viewModelScope.launch {
            player.queueEnded.collect { continueToNextSeason() }
        }
        // Resolve the poster fallback for what is on screen (mirrors MovieViewModel). Debounced so a
        // fast scroll issues one query when it settles, and re-run on the refresh tick so a
        // "Refetch TMDB details" re-reads the entry it dropped.
        viewModelScope.launch {
            combine(_posterProbe, _seriesMetaTick) { probe, _ -> probe }
                .debounce(250)
                .collectLatest { probe ->
                    val wanted = probe.filterNot { it.id in _cachedPosters.value }
                    if (wanted.isEmpty()) return@collectLatest
                    val found = runCatching { metadata.cachedSeriesPosters(wanted) }.getOrDefault(emptyMap())
                    if (found.isEmpty()) return@collectLatest
                    // Bounded: a long browse of a huge catalog would otherwise grow this forever.
                    val base = if (_cachedPosters.value.size > 500) emptyMap() else _cachedPosters.value
                    _cachedPosters.value = base + found
                }
        }
        // In-season advance (auto-next / HUD prev-next) happens inside the player — re-point the
        // subtitle context at the NEW episode, else a subtitle search or replay
        // restore mid-episode-2 would still target episode 1. Index into the queue this VM submitted.
        viewModelScope.launch {
            player.queueItemChanged.collect { index ->
                val q = playingQueue ?: return@collect
                val ep = q.episodes.getOrNull(index) ?: return@collect
                // The auto-advanced episode is now the one progress is saved against. No flush of the
                // outgoing one here: the player already loaded the new item, so its position has been
                // reset and saving now would overwrite a finished episode with ~0.
                playingEpisodeRef = PlayingEpisodeRef(
                    ep, q.profileId, app.done.dynamic.core.player.enginePinKey(q.show.sourceId, "EPISODE", ep.remoteId),
                )
                subtitleController.setEpisode(q.profileId, q.show, ep, q.parentTmdbId)
                // Anchor the newly-entered episode in progress immediately so exiting early keeps the series in "Seguir viendo".
                val estDur = ep.durationSecs?.takeIf { it > 0 }?.times(1000L) ?: 1_800_000L
                runCatching {
                    progressDao.save(
                        PlaybackProgressEntity(
                            profileId = q.profileId,
                            mediaType = MediaType.EPISODE,
                            itemId = ep.id,
                            positionMs = 1_000L,
                            durationMs = estDur,
                        ),
                    )
                }
            }
        }
    }

    /** The episode queue currently loaded into the player, for mapping its index signals back to
     *  episodes (subtitle context on auto-advance). Replaced on every [playEpisodeQueue]. */
    private data class PlayingQueue(
        val show: SeriesEntity,
        val episodes: List<EpisodeEntity>,
        val profileId: Long,
        val parentTmdbId: Long?,
    )

    private var playingQueue: PlayingQueue? = null

    /** A season's last episode finished with auto-play on — start the next season's first episode, if any.
     *  Matches the just-finished episode by its stream URL (robust to in-season auto-advance). The next
     *  season is the next in watching order: a gap in the numbering no longer ends the show, and the
     *  Specials follow the finale rather than leading into Season 1. */
    private fun continueToNextSeason() {
        val url = player.currentMediaUrl ?: return
        val all = episodes.value
        val finished = all.firstOrNull { it.streamUrl == url } ?: return // not one of this series' episodes
        val nextSeason = app.done.dynamic.core.content.EpisodeOrder.seasonAfter(all.map { it.seasonNumber }, finished.seasonNumber)
            ?: return // no next season — series finished
        val nextEpisode = all
            .filter { it.seasonNumber == nextSeason }
            .minByOrNull { it.episodeNumber } ?: return
        playEpisode(nextEpisode)
    }

    /**
     * True while the player still holds the episode [ref] was pinned for. Matches on the stable engine
     * pin key; rows with no `remoteId` have no such key and fall back to the stream URL, which for
     * those rows is exactly as stable as it always was (see `enginePinKey`).
     */
    private fun playerIsOn(ref: PlayingEpisodeRef): Boolean =
        if (ref.contentKey != null) player.currentMediaContentKey == ref.contentKey
        else player.currentMediaUrl != null && player.currentMediaUrl == ref.episode.streamUrl

    /** The category of the show whose episode the player is on now, if it is one of ours. */
    fun playingCategoryId(): Long? =
        _playingSeries.value?.categoryId?.takeIf { playingEpisodeRef?.let { !player.isLiveContent && playerIsOn(it) } == true }

    /** Saves the position of the episode the player is actually on — including one the player itself
     *  switched to via prev/next or auto-advance, which re-pins the ref in [init]. */
    fun saveEpisodeProgressNow() {
        val ref = playingEpisodeRef ?: return
        val ep = ref.episode
        if (player.isLiveContent || !playerIsOn(ref)) return
        val rawDur = player.duration.value
        val dur = if (rawDur > 0L) rawDur else (ep.durationSecs?.takeIf { it > 0 }?.times(1000L) ?: 1_800_000L)
        val rawPos = if (rawDur > 0L) skip.savedPosition(player.position.value, rawDur) else player.position.value
        val pos = if (rawPos > 0L) rawPos else if (ep.episodeNumber > 1 || ep.seasonNumber > 1) 1_000L else 0L
        if (pos > 0 && dur > 0) {
            viewModelScope.launch {
                // The position belongs to the profile that started playback. If the user switched
                // profiles mid-episode, drop it rather than writing it into the new profile's list.
                val pid = currentProfileId() ?: return@launch
                if (pid != ref.profileId) return@launch
                Log.d(TAG, "saveEpisodeProgressNow episodeId=${ep.id} profile=$pid positionMs=$pos durationMs=$dur")
                runCatching {
                    progressDao.save(
                        PlaybackProgressEntity(profileId = pid, mediaType = MediaType.EPISODE, itemId = ep.id, positionMs = pos, durationMs = dur),
                    )
                }.onFailure { t ->
                    Log.w(TAG, "saveEpisodeProgressNow progress save failed episodeId=${ep.id} profile=$pid", t)
                }
                launcherIntegrationRepository.publishEpisodeProgress(pid, ep.id, pos, dur)
            }
        }
    }

    /** Strict 14-day recent count (null while loading, 0 when empty so we hide Recent & jump to All). */
    private val recent14dCount: StateFlow<Int?> = combine(ctx, hiddenCategoryIds, isKidsProfile, _listRefresh) { c, hidden, kids, _ ->
        Triple(c, hidden, kids)
    }.flatMapLatest { (c, hidden, kids) ->
        flow {
            val ids = c.sourceIds
            if (c.profileId < 0 || ids.isEmpty()) {
                emit(0)
                return@flow
            }
            val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val catNames = categoryNamesById.value
                val res = runCatching {
                    seriesDao.pagingAllDateAdded(ids).load(
                        androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = if (kids) 300 else 120, placeholdersEnabled = false),
                    )
                }.getOrNull()
                val raw = (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
                val data = if (!kids) raw else raw.filter { s ->
                    if (s.categoryId != null && s.categoryId in hidden) return@filter false
                    val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
                    app.done.dynamic.core.content.AdultCategoryClassifier.isKidsAllowedTitle(
                        ageRating = otv?.ageRating,
                        adult = otv?.adult == true,
                        genres = otv?.genre.orEmpty(),
                        categoryName = s.categoryId?.let { catNames[it] },
                    )
                }
                val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
                data.count { s ->
                    val ts = s.addedAt ?: return@count false
                    if (ts <= 0L) return@count false
                    val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
                    sec >= cutoffSec
                }
            }
            emit(n)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val railItems: StateFlow<List<LiveRailItem>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(defaultRail)
            else combine(
                categoryDao.observe(c.sourceIds, MediaType.SERIES),
                customize.observeVisible(c.profileId, MediaType.SERIES),
                sortMode,
                profileDao.observeById(c.profileId),
                recent14dCount,
            ) { cats, cust, sort, profile, recentCount ->
                // The categories follow the sort chip too (A–Z by shown name, custom categories
                // included); a category the user moved keeps its place in either sort. Custom categories
                // ride the SAME customization keys, so renames/hides/reorders apply to them too.
                val folders = cats.railCategories(
                    cust,
                    kids = profile?.isKids == true,
                    alphabetical = true,
                )
                val multiSourceNames = c.sourceNames.takeIf { it.size > 1 }.orEmpty()
                val categoriesById = cats.associateBy { it.id }
                val baseRail = if (recentCount == 0) {
                    defaultRail.filterNot { it.key == RECENT_14_DAYS_LIVE_KEY }
                } else {
                    defaultRail
                }
                baseRail + folders.map { e ->
                    LiveRailItem(
                        key = e.categoryId?.let { LiveKey.Folder(it) } ?: LiveKey.Custom(e.customId!!),
                        title = e.displayName, locked = e.locked, sealed = e.sealed,
                        providerName = e.categoryId
                            ?.let(categoriesById::get)
                            ?.sourceId
                            ?.let(multiSourceNames::get),
                        sourceId = e.categoryId?.let(categoriesById::get)?.sourceId,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), defaultRail)

    val series: Flow<PagingData<SeriesEntity>> = combine(
        _selected, ctx, _search.map { it.trim() }.debounce(300).distinctUntilChanged(), sortMode, _listRefresh,
    ) { key, c, query, sort, _ -> Args(key, c, query, sort) }
        .combine(custResolved.filterNotNull()) { args, cs -> args to cs }
        // Rebuild the pager when a folder gains/loses manual order: the fast-path plain
        // PagingSource doesn't observe content_order, so the switch must recreate it.
        .combine(orderedContexts) { p, _ -> p }
        .combine(_catalogFilter) { (args, cs), catFilter -> Triple(args, cs, catFilter) }
        .flatMapLatest { (args, cs, catFilter) ->
            // Hidden items/categories are filtered on each fresh PagingData inside the pager chain —
            // a customization change re-creates the pager (same pattern as Live TV).
            Pager(PagingConfig(pageSize = 60, prefetchDistance = 30, initialLoadSize = 90, maxSize = 300)) {
                pagingSource(args.key, args.ctx, args.query, args.sort)
            }.flow.map { paging ->
                val cust = cs.cust
                val movedFrom = cust.movedFromOrigin
                val catNames = categoryNamesById.value
                val baseFiltered = if (!cs.isKids && cust.hiddenItems.isEmpty() && cust.itemNames.isEmpty() && cs.hiddenCats.isEmpty() && movedFrom.isEmpty() && cust.sealedCategories.isEmpty()) paging
                else paging.filter { s ->
                    val okCust = CustomizeKeys.series(s) !in cust.hiddenItems && !cust.seals(args.key) && !cust.sealsItemIn(s.categoryId) &&
                        (s.categoryId == null || s.categoryId !in cs.hiddenCats) &&
                        // Moved-out items leave ONLY their origin folder (they stay in All/search).
                        (movedFrom[CustomizeKeys.series(s)]?.let { origin ->
                            args.key !is LiveKey.Folder || origin != folderContextKeys.value[args.key.id]
                        } ?: true)
                    if (!okCust) return@filter false
                    if (!cs.isKids) return@filter true
                    val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
                    app.done.dynamic.core.content.AdultCategoryClassifier.isKidsAllowedTitle(
                        ageRating = otv?.ageRating,
                        adult = otv?.adult == true,
                        genres = otv?.genre.orEmpty(),
                        categoryName = s.categoryId?.let { catNames[it] },
                    )
                }.map { s ->
                    // Bulk-renamed titles (Customize items screen) show here like Live TV does.
                    cust.itemNames[CustomizeKeys.series(s)]?.let { s.copy(name = it) } ?: s
                }
                // RECENT_14_DAYS_LIVE_KEY is already bounded inside recentSeriesPagingSource().
                val recentFiltered = baseFiltered
                if (catFilter.isEmpty) recentFiltered
                else recentFiltered.filter { s ->
                    val okYear = catFilter.year == null || s.year == catFilter.year
                    if (!okYear) return@filter false
                    val needMeta = !catFilter.genre.isNullOrBlank() || !catFilter.person.isNullOrBlank()
                    if (!needMeta) return@filter true
                    val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
                    val okGenre = catFilter.genre.isNullOrBlank() ||
                        otv?.genre?.any { it.equals(catFilter.genre, ignoreCase = true) } == true
                    val okPerson = catFilter.person.isNullOrBlank() ||
                        otv?.cast?.any { it.contains(catFilter.person, ignoreCase = true) } == true ||
                        otv?.director?.any { it.contains(catFilter.person, ignoreCase = true) } == true
                    okGenre && okPerson
                }
            }
        }
        .cachedIn(viewModelScope)

    private data class Args(val key: LiveKey, val ctx: Ctx, val query: String, val sort: SettingsRepository.SortMode)

    val count: StateFlow<Int> = combine(_selected, ctx, hiddenCategoryIds, sealedCategoryIds) { key, c, hidden, sealed -> countFlow(key, c, hidden, sealed) }
        .flatMapLatest { it.throttleLatest() } // Cap live COUNT re-runs during bulk sync
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** The count beside every category (Stage sheet / column): one grouped query for the folders. */
    val railCounts: StateFlow<Map<LiveKey, Int>> = combine(ctx, hiddenCategoryIds, railItems, sealedCategoryIds) { c, hidden, items, sealed ->
            val single = items.filter { it.key !is LiveKey.Folder }.map { item -> countFlow(item.key, c, hidden, sealed).map { mapOf(item.key to it) } }
            val folders = seriesDao.observeCountsByCategory(c.sourceIds.ifEmpty { listOf(-1L) })
                .map { rows -> rows.associate { LiveKey.Folder(it.categoryId) as LiveKey to it.itemCount } }
            combine(single + folders) { parts -> parts.fold(emptyMap<LiveKey, Int>()) { acc, m -> acc + m } }.throttleLatest()
        }
        .flatMapLatest { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Which playlist a show or category comes from (GOLD / JR), only while more than one is shown. */
    val playlistMarks: StateFlow<Map<Long, app.done.dynamic.ui.stage.PlaylistMark>> = activeProfileSources(settings, sourceDao)
        .map { aps ->
            if (aps.seriesSourceIds.size < 2) emptyMap()
            else aps.sources.withIndex().associate { (i, s) -> s.id to app.done.dynamic.ui.stage.PlaylistMark.of(s.name, i) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Whether "Remove from history" has anything to remove for [series]. */
    suspend fun isInHistory(series: SeriesEntity): Boolean {
        val pid = currentProfileId() ?: return false
        return historyDao.exists(pid, MediaType.SERIES, series.id)
    }

    val favoriteIds: StateFlow<Set<Long>> = ctx
        .flatMapLatest { favoriteDao.observeFavoriteIds(it.profileId, MediaType.SERIES) }
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Per show, how far into its most recently watched episode this profile is — the bar on the
     *  show's poster and list row. A finished latest episode has no entry: nothing left to resume. */
    val seriesProgress: StateFlow<Map<Long, Float>> = ctx
        .flatMapLatest { c -> if (c.profileId < 0) flowOf(emptyList()) else progressDao.observeLatestEpisodeProgressPerSeries(c.profileId) }
        .map { rows ->
            rows.filter { it.durationMs > 0 && it.positionMs < (it.durationMs * 0.95f).toLong() }
                .associate { it.seriesId to it.positionMs.toFloat() / it.durationMs }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Series ids where every episode in the catalog has been watched to ≥95% — drives the ✓ badge on series posters. */
    val completedSeriesIds: StateFlow<Set<Long>> = ctx
        .flatMapLatest { c ->
            if (c.profileId < 0) flowOf(emptySet())
            else progressDao.observeLatestEpisodeProgressPerSeries(c.profileId).mapLatest { rows ->
                if (rows.isEmpty()) return@mapLatest emptySet()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val completedEpIds = runCatching {
                        progressDao.getForProfileType(c.profileId, MediaType.EPISODE)
                            .filter { isEpisodeCompleted(it) }
                            .mapTo(HashSet()) { it.itemId }
                    }.getOrDefault(emptySet())
                    if (completedEpIds.isEmpty()) return@withContext emptySet()
                    val done = HashSet<Long>()
                    for (row in rows) {
                        val eps = runCatching { seriesDao.episodesBySeriesOnce(row.seriesId) }.getOrDefault(emptyList())
                        if (eps.isNotEmpty() && eps.all { it.id in completedEpIds }) done.add(row.seriesId)
                    }
                    done
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val episodes: StateFlow<List<EpisodeEntity>> = _openedSeries
        .flatMapLatest { s -> if (s == null) flowOf(emptyList()) else seriesDao.episodesBySeries(s.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Per-episode resume progress for the open series (keyed by episode id). Reactive so the UI's watched
     *  indicators, season counts, "Hide watched" filter, and "Next up" card update the instant a position
     *  is saved — no manual refresh needed. Re-seeds when the profile or open series changes. */
    val episodeProgress: StateFlow<Map<Long, PlaybackProgressEntity>> =
        combine(ctx, _openedSeries) { c, s -> c to s }
            .flatMapLatest { (c, s) ->
                if (c.profileId < 0 || s == null) flowOf(emptyList())
                else progressDao.observeSeriesEpisodeProgress(c.profileId, s.id)
            }
            .map { list -> list.associateBy { it.itemId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Episode ids in the open series that have been watched to ≥95% — drives ✓ marks, season "x/y" counts,
     *  and the "Hide watched" filter. */
    val completedEpisodeIds: StateFlow<Set<Long>> = episodeProgress
        .map { prog -> prog.values.filter { isEpisodeCompleted(it) }.map { it.itemId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Episodes of the currently playing series (or opened series fallback) for the in-player episode strip. */
    val playingEpisodes: StateFlow<List<EpisodeEntity>> =
        combine(_playingSeries, _openedSeries) { playing, opened -> playing ?: opened }
            .flatMapLatest { s -> if (s == null) flowOf(emptyList()) else seriesDao.episodesBySeries(s.id) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Live per-episode progress fraction (0..1) for the series currently playing in the HUD strip. */
    val playingEpisodeProgress: StateFlow<Map<Long, Float>> =
        combine(ctx, _playingSeries, _openedSeries) { c, playing, opened -> c to (playing ?: opened) }
            .flatMapLatest { (c, s) ->
                if (c.profileId < 0 || s == null) flowOf(emptyList())
                else progressDao.observeSeriesEpisodeProgress(c.profileId, s.id)
            }
            .map { list ->
                list.mapNotNull { p ->
                    val frac = if (p.durationMs > 0L) (p.positionMs.toFloat() / p.durationMs.toFloat()).coerceIn(0f, 1f) else null
                    frac?.let { p.itemId to it }
                }.toMap()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Episode ids already watched (≥95%) in the currently playing series for ✓ badges in the HUD strip. */
    val playingCompletedEpisodeIds: StateFlow<Set<Long>> =
        combine(ctx, _playingSeries, _openedSeries) { c, playing, opened -> c to (playing ?: opened) }
            .flatMapLatest { (c, s) ->
                if (c.profileId < 0 || s == null) flowOf(emptyList())
                else progressDao.observeSeriesEpisodeProgress(c.profileId, s.id)
            }
            .map { list -> list.filter { isEpisodeCompleted(it) }.map { it.itemId }.toSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** The episode to surface as the "Next up" Play card: the last-watched one if still in progress (resume),
     *  the first episode after a completed one, the first episode when nothing's been watched yet, or null
     *  once the whole series is finished (card hides). Mirrors LauncherRecommendationPlanner's CONTINUE/NEXT
     *  logic (threshold 0.95). */
    val nextUpEpisodeId: StateFlow<Long?> = combine(episodes, episodeProgress) { eps, prog ->
        if (eps.isEmpty()) null
        else {
            val ordered = eps.sortedWith(app.done.dynamic.core.content.EpisodeOrder.episodes)
            val lastWatched = prog.values.maxByOrNull { it.updatedAt }
            when {
                lastWatched == null -> ordered.first().id
                isEpisodeCompleted(lastWatched) -> {
                    val idx = ordered.indexOfFirst { it.id == lastWatched.itemId }
                    if (idx in 0 until ordered.size - 1) ordered[idx + 1].id else null
                }
                else -> ordered.firstOrNull { it.id == lastWatched.itemId }?.id
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** "Hide watched" toggle for the episode list (off by default). */
    private val _hideWatched = MutableStateFlow(false)
    val hideWatched: StateFlow<Boolean> = _hideWatched.asStateFlow()
    fun setHideWatched(value: Boolean) { _hideWatched.value = value }

    /** ≥95% of duration watched = completed (mirrors LauncherRecommendationPlanner.isCompleted). */
    private fun isEpisodeCompleted(p: PlaybackProgressEntity): Boolean =
        p.durationMs > 0 && p.positionMs >= (p.durationMs * 0.95f).toLong()

    /** Mark an episode as watched (shows ✓) without playing it. A 1ms/1ms sentinel satisfies the ≥95%
     *  completed rule while keeping Play restarting from ~0 (NOT the end) — a real positionMs=durationMs
     *  would make AUTO/ASK resume jump to the credits. Replaces any existing resume position; the fresh
     *  updatedAt also re-orders "next up" past it. Reactive, so the ✓ appears immediately. */
    fun markEpisodeWatched(episode: EpisodeEntity) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            progressDao.save(
                PlaybackProgressEntity(profileId = pid, mediaType = MediaType.EPISODE, itemId = episode.id, positionMs = 1L, durationMs = 1L),
            )
        }
    }

    /** Mark an episode as unwatched — clears its resume position (removes the ✓ and any progress bar). */
    fun markEpisodeUnwatched(episode: EpisodeEntity) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            userDataWriter.clearProgress(pid, MediaType.EPISODE, episode.id)
        }
    }

    /**
     * Set while this view model is serving More -> Favourites or More -> History rather than the
     * browse section. Those screens are one folder each: the selection is theirs to fix, and it must
     * not be persisted as the remembered category.
     */
    private var lockedKey: LiveKey? = null

    /** What the browse section was showing before the pin, so [unlock] can put it back. */
    private var previousKey: LiveKey? = null

    fun lock(key: LiveKey) {
        if (lockedKey == null) previousKey = _selected.value
        lockedKey = key
        _selected.value = key
    }

    /**
     * Release the pin and put the browse section back where it was.
     *
     * **This is not optional bookkeeping.** On the television this view model is a single instance
     * shared between the browse section and the More screens, so a pin that outlived the screen that
     * took it froze the section's category rail — focusable, but every click a no-op. The screen that
     * locks therefore unlocks on dispose.
     */
    fun unlock() {
        val previous = previousKey ?: return
        lockedKey = null
        previousKey = null
        _selected.value = previous
    }

    fun select(key: LiveKey) {
        if (lockedKey != null) return
        categoryMemory.picked(key)
        _selected.value = key
        // Core's lazy-catalogue drain fills categories in the provider's order; tell it the user is
        // here so this one is served next. A no-op for every playlist that was not
        // lazily added, and for a category that is already complete.
        if (key is LiveKey.Folder) {
            viewModelScope.launch { runCatching { catalogPriority.requestFirst(key.id) } }
        } else {
            catalogPriority.clear()
        }
    }
    fun setSearchQuery(query: String) { _search.value = query }
    fun onSeriesFocused(s: SeriesEntity) { _selectedSeries.value = s }

    /**
     * Manual "Refetch TMDB details": clear this series' cached match/details (incl. a 7-day
     * negative cache) and re-trigger [metadata.resolveSeries] for the focused series via the series meta tick.
     */
    fun refetchSeriesMeta(series: SeriesEntity) {
        viewModelScope.launch {
            runCatching { metadata.clearSeries(series) }
            resolvedMeta.remove(series.id)
            _cachedPosters.value = _cachedPosters.value - series.id
            _seriesMetaTick.value++
        }
    }

    /**
     * Prefill for the "Set TMDB name" dialog: the saved override if any, else the cleaned
     * provider title. [hasOverride] drives the dialog's Clear button. Episodes inherit the series match, so
     * the override lives at the series level (no separate episode override).
     */
    data class TmdbNamePrefill(val title: String, val year: Int?, val hasOverride: Boolean)

    suspend fun seriesTmdbNamePrefill(series: SeriesEntity): TmdbNamePrefill {
        metadata.seriesOverride(series)?.let { return TmdbNamePrefill(it.title, it.year, hasOverride = true) }
        val norm = app.done.dynamic.core.metadata.TitleNormalizer.normalize(series.name)
        return TmdbNamePrefill(norm.query, series.year ?: norm.year, hasOverride = false)
    }

    /** Save the hand-typed override and force a re-resolve under the new query. */
    fun setSeriesTmdbName(series: SeriesEntity, title: String, year: Int?) {
        viewModelScope.launch {
            runCatching { metadata.setSeriesOverride(series, title, year) }
            resolvedMeta.remove(series.id)
            _seriesMetaTick.value++
        }
    }

    /** Remove the override and re-resolve with the cleaned provider title. */
    fun clearSeriesTmdbName(series: SeriesEntity) {
        viewModelScope.launch {
            runCatching { metadata.clearSeriesOverride(series) }
            resolvedMeta.remove(series.id)
            _seriesMetaTick.value++
        }
    }

    /**
     * Season/episode order for the OPEN series (the "Sorting" popup). Per profile and per series,
     * backed by [SeriesSortOrderDao]; a show the user never changed reports [SeriesOrder.DEFAULT].
     *
     * PRESENTATION ONLY — playback (autoplay next episode) always runs in episode-number order.
     */
    data class SeriesOrder(val seasonsDescending: Boolean = false, val episodesDescending: Boolean = false) {
        companion object { val DEFAULT = SeriesOrder() }
    }

    val seriesOrder: StateFlow<SeriesOrder> = combine(ctx, _openedSeries) { c, s -> c.profileId to s }
        .flatMapLatest { (profileId, show) ->
            if (show == null || profileId < 0) flowOf(SeriesOrder.DEFAULT)
            else seriesSortOrderDao.observe(profileId, show.id).map { row ->
                if (row == null) SeriesOrder.DEFAULT
                else SeriesOrder(row.seasonsDescending, row.episodesDescending)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SeriesOrder.DEFAULT)

    /** Applied immediately from the popup; writes one upserted row for the open series. */
    fun setSeriesOrder(seasonsDescending: Boolean, episodesDescending: Boolean) {
        val show = _openedSeries.value ?: return
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            seriesSortOrderDao.setOrder(pid, show.id, seasonsDescending, episodesDescending)
        }
    }

    fun selectSeason(season: Int) { _selectedSeason.value = season }

    // --- Episode enrichment: the focused episode's TMDB still/plot/rating for the right detail pane ---
    private val _selectedEpisode = MutableStateFlow<EpisodeEntity?>(null)
    val selectedEpisode: StateFlow<EpisodeEntity?> = _selectedEpisode.asStateFlow()
    fun onEpisodeFocused(ep: EpisodeEntity) { _selectedEpisode.value = ep }

    /**
     * Manual "Refetch TMDB details": clear this episode's cache AND its show's match (so an
     * episode whose show was negative-cached also recovers), then re-trigger [metadata.resolveEpisode] for the
     * focused episode via the episode meta tick.
     */
    fun refetchEpisodeMeta(series: SeriesEntity, episode: EpisodeEntity) {
        viewModelScope.launch {
            runCatching { metadata.clearEpisode(series, episode) }
            _episodeMetaTick.value++
        }
    }

    /** TMDB metadata for the focused episode, tagged with its id to avoid stale meta during the debounce.
     *  Resolved lazily against the currently opened show. */
    /** Bumped by [refetchEpisodeMeta] to force the focused episode's TMDB resolve to re-run after clearing its cache. */
    private val _episodeMetaTick = MutableStateFlow(0L)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedEpisodeMeta: StateFlow<EpisodeMeta?> = combine(_selectedEpisode, _episodeMetaTick) { ep, tick -> ep to tick }
        .distinctUntilChanged { a, b -> a.first?.id == b.first?.id && a.second == b.second }
        // See MetadataRepository.FOCUS_DEBOUNCE_MS — episode lists are the fastest thing to scroll.
        .debounce(app.done.dynamic.core.metadata.MetadataRepository.FOCUS_DEBOUNCE_MS)
        .mapLatest { (ep, _) ->
            val show = _openedSeries.value
            if (ep == null || show == null) null
            else EpisodeMeta(ep.id, runCatching { metadata.resolveEpisode(show, ep) }.getOrNull())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    data class EpisodeMeta(val episodeId: Long, val cache: app.done.dynamic.core.database.entity.MetadataCacheEntity?)

    /** Whether the episode area draws as text rows or a wall of stills. Global, see SettingsRepository. */
    val episodeViewMode: StateFlow<SettingsRepository.VodViewMode> = settings.episodeViewMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.VodViewMode.LIST)

    fun setEpisodeViewMode(mode: SettingsRepository.VodViewMode) {
        viewModelScope.launch { settings.setEpisodeViewMode(mode) }
    }

    /**
     * TMDB rows for EVERY episode of the active season, keyed by local episode id — the grid and the
     * list both show every episode's still at once.
     *
     * Only fetched after [GRID_DWELL_MS]: opening a show and immediately
     * pressing Back should cost nothing, and leaving cancels the fetch outright because `mapLatest`
     * tears down the previous coroutine. One request covers the whole season (see
     * `MetadataRepository.resolveSeasonEpisodes`).
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val seasonEpisodeMeta: StateFlow<Map<Long, app.done.dynamic.core.database.entity.MetadataCacheEntity>> =
        // Both layouts show each episode's still, date and plot, so both need the season's details.
        combine(_openedSeries, _selectedSeason, episodes, _episodeMetaTick) { show, season, eps, _ ->
            if (show == null) {
                null
            } else {
                // Mirror the screen's own fallback: a show whose seasons start at 0 or 2 displays its
                // first season, and fetching the requested-but-absent season would leave the grid blank.
                val available = eps.map { it.seasonNumber }.distinct()
                val active = if (available.contains(season)) season
                else app.done.dynamic.core.content.EpisodeOrder.openingSeason(available) ?: season
                show to eps.filter { it.seasonNumber == active }
            }
        }
            .distinctUntilChanged { a, b ->
                a?.first?.id == b?.first?.id && a?.second?.map { it.id } == b?.second?.map { it.id }
            }
            .flatMapLatest { pair ->
                kotlinx.coroutines.flow.flow {
                    if (pair == null || pair.second.isEmpty()) {
                        emit(emptyMap())
                        return@flow
                    }
                    // 1. Whatever is already cached, immediately. Coming back to a season you have
                    //    already opened must not blank the tiles while a timer runs — that reads as
                    //    the pictures reloading, which is what the dwell used to cause on EVERY switch.
                    val cached = runCatching { metadata.cachedSeasonEpisodes(pair.first, pair.second) }
                        .getOrDefault(emptyMap())
                    emit(cached)
                    // 2. Nothing more to do when the season is already complete — no timer, no request.
                    if (cached.size >= pair.second.size) return@flow
                    // 3. Only an INCOMPLETE season waits out the dwell before going to the network, so
                    //    a show opened by accident still costs nothing.
                    kotlinx.coroutines.delay(GRID_DWELL_MS)
                    emit(
                        runCatching { metadata.resolveSeasonEpisodes(pair.first, pair.second) }
                            .getOrDefault(cached),
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun openSeries(s: SeriesEntity, pushToBackStack: Boolean = false, clearStack: Boolean = !pushToBackStack) {
        val current = _openedSeries.value
        if (pushToBackStack && current != null && current.id != s.id) {
            if (seriesBackStack.size >= 5) seriesBackStack.removeFirst()
            seriesBackStack.addLast(current)
        } else if (clearStack) {
            seriesBackStack.clear()
        }
        _openedSeries.value = s
        _selectedSeason.value = 1 // reset season when opening a different show
        _lastPlayedEpisodeId.value = null
        Log.d(TAG, "openSeries seriesId=${s.id} profile=${ctx.value.profileId}")
        viewModelScope.launch {
            _episodesLoading.value = true
            _episodesFailure.value = null
            _episodesFailure.value = (seriesRepository.loadEpisodes(s) as? EpisodeLoad.Failed)?.reason
            runCatching { seriesDao.getSeriesById(s.id) }.getOrNull()?.let { refreshed ->
                if (_openedSeries.value?.id == s.id && refreshed != _openedSeries.value) {
                    _openedSeries.value = refreshed
                }
            }
            // Jump to where you left off: seed the last-watched episode (and its season) from saved progress
            // BEFORE clearing loading, so the screen's focus effect lands on it instead of episode 1.
            val eps = seriesDao.episodesBySeries(s.id).first()
            val lastEp = progressDao.lastWatchedEpisodeId(ctx.value.profileId, s.id)
                ?.let { id -> eps.firstOrNull { it.id == id } }
            if (lastEp != null) {
                _selectedSeason.value = lastEp.seasonNumber
                _lastPlayedEpisodeId.value = lastEp.id
            }
            _episodesLoading.value = false
        }
    }

    fun openSeriesById(seriesId: Long) {
        viewModelScope.launch {
            val show = seriesDao.getSeriesById(seriesId) ?: return@launch
            openSeries(show)
        }
    }

    /** Launch the first episode (S01E01) of a recommended series directly from the end-of-series card. */
    fun playFirstEpisode(show: SeriesEntity) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            if (!app.done.dynamic.core.content.AdultCategoryClassifier.allows(pid, show.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, show.categoryId)) return@launch
            seriesRepository.loadEpisodes(show)
            val queue = seriesDao.episodesBySeries(show.id).first()
                .sortedWith(app.done.dynamic.core.content.EpisodeOrder.episodes)
            val firstEp = queue.firstOrNull() ?: return@launch
            playEpisodeQueue(show, queue, firstEp, 0L)
        }
    }

    suspend fun playFromHomeAsync(seriesId: Long, episodeId: Long, startPositionMs: Long = 0): Boolean {
        val existingEp = if (episodeId > 0L) seriesDao.getEpisodeById(episodeId) else null
        val showId = if (seriesId > 0L) seriesId else (existingEp?.seriesId ?: return false)
        val show = seriesDao.getSeriesById(showId) ?: return false
        if (existingEp != null && existingEp.seriesId != show.id) return false
        val pid = currentProfileId() ?: return false
        if (!app.done.dynamic.core.content.AdultCategoryClassifier.allows(pid, show.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, show.categoryId)) return false
        seriesRepository.loadEpisodes(show)
        val queue = seriesDao.episodesBySeries(show.id).first().sortedWith(app.done.dynamic.core.content.EpisodeOrder.episodes)
        if (queue.isEmpty()) return false
        val targetEpisode = existingEp ?: queue.first()
        playEpisodeQueue(show, queue, targetEpisode, if (existingEp != null) startPositionMs else 0L)
        return true
    }

    fun closeSeries() {
        val prev = seriesBackStack.removeLastOrNull()
        if (prev != null) {
            openSeries(prev, pushToBackStack = false, clearStack = false)
        } else {
            _openedSeries.value = null
        }
    }

    fun closeSeriesAll() {
        seriesBackStack.clear()
        _openedSeries.value = null
    }

    fun clearForPlaylistSwitch() {
        closeSeriesAll()
        _selectedSeries.value = null
        _search.value = ""
        _selected.value = RECENT_14_DAYS_LIVE_KEY
        refreshList()
    }

    /** The user's resume preference (Always / Ask / Never) — the screen drives the prompt. */
    val resumeMode: StateFlow<SettingsRepository.ResumeMode> = settings.resumeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.ResumeMode.ASK)

    /** Saved resume position for [episode] (0 when none) — used by the screen to decide the prompt. */
    suspend fun savedPositionMs(episode: EpisodeEntity): Long =
        currentProfileId()?.let { progressDao.get(it, MediaType.EPISODE, episode.id)?.positionMs ?: 0 } ?: 0

    /** Global "External player" toggle — screens must NOT open the fullscreen in-app player when on
     *  (mounting it spins up an mpv instance even though playback branched to the external app). */
    val externalPlayerOn: StateFlow<Boolean> = settings.externalPlayerSeries
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Long-press "Play with external player" — always external, regardless of the global toggle. */
    /** Stalker episodes resolve to a real URL at play time (create_link, series=<ep>); anything else
     *  returns streamUrl as-is. Null = resolve failed — the caller should not start playback. */
    private suspend fun resolvedEpisodeUrlOrNull(episode: EpisodeEntity): String? {
        val show = seriesDao.getSeriesById(episode.seriesId)
        val source = show?.let { sourceDao.getById(it.sourceId) }
        if (!streamUrlResolver.needsResolve(source)) return episode.streamUrl
        return try {
            streamUrlResolver.resolve(source!!, episode.streamUrl, vod = true, episode = episode.episodeNumber)
        } catch (e: Exception) {
            Log.w(TAG, "stalker resolve failed episodeId=${episode.id}", e)
            null
        }
    }

    fun playEpisodeExternal(episode: EpisodeEntity) {
        _lastPlayedEpisodeId.value = episode.id
        viewModelScope.launch {
            val pid = currentProfileId()
            val show = seriesDao.getSeriesById(episode.seriesId) ?: return@launch
            if (pid != null && (!app.done.dynamic.core.content.AdultCategoryClassifier.allows(pid, show.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, show.categoryId))) return@launch
            Log.d(TAG, "playEpisodeExternal episodeId=${episode.id}")
            val url = resolvedEpisodeUrlOrNull(episode) ?: return@launch
            val source = sourceDao.getById(show.sourceId)
            externalPlayerLauncher.launch(
                url = url,
                title = episode.name.takeIf { it.isNotBlank() },
                subtitle = show.name,
                userAgent = source?.userAgent,
                httpHeaders = app.done.dynamic.core.settings.SourceOverrides.headersWithReferer(episode.httpHeaders, source),
                startPositionMs = savedPositionMs(episode),
            )
            if (pid != null && settings.savesHistory(pid, MediaType.EPISODE)) {
                runCatching {
                    historyDao.record(WatchHistoryEntity(profileId = pid, mediaType = MediaType.EPISODE, itemId = episode.id))
                }.onFailure { t -> Log.w(TAG, "external play episode history record failed episodeId=${episode.id} profile=$pid", t) }
                runCatching {
                    historyDao.record(WatchHistoryEntity(profileId = pid, mediaType = MediaType.SERIES, itemId = episode.seriesId))
                }.onFailure { t -> Log.w(TAG, "external play series history record failed seriesId=${episode.seriesId} profile=$pid", t) }
            }
        }
    }

    /** Switch the currently playing episode to another OTV server/quality variant keeping current position. */
    fun playEpisodeVariant(
        episode: EpisodeEntity,
        variant: app.done.dynamic.core.parser.OtvVideoVariant,
        startPositionMs: Long = player.position.value.coerceAtLeast(0L),
    ) {
        val show = _playingSeries.value ?: _openedSeries.value ?: return
        val encodedHeaders = if (variant.headers.isNotEmpty()) {
            app.done.dynamic.core.network.StreamHeaders.encode(variant.headers)
        } else {
            episode.httpHeaders
        }
        val encodedDrm = if (!variant.drmType.isNullOrBlank() && !variant.drmKey.isNullOrBlank()) {
            app.done.dynamic.core.drm.DrmConfig.encode(
                app.done.dynamic.core.drm.DrmConfig.fromKodiProps(
                    mapOf(
                        app.done.dynamic.core.drm.DrmConfig.PROP_LICENSE_TYPE to variant.drmType!!,
                        app.done.dynamic.core.drm.DrmConfig.PROP_LICENSE_KEY to variant.drmKey!!,
                    ),
                ),
            )
        } else {
            episode.drmConfig
        }
        val encodedManifest = variant.sourceFormat?.takeIf { it.isNotBlank() }?.let { fmt ->
            val mapped = when (fmt.trim().lowercase()) {
                "dash", "mpd" -> "mpd"
                "hls", "m3u8" -> "hls"
                "ss", "ism", "smoothstreaming" -> "ism"
                else -> fmt.trim().lowercase()
            }
            app.done.dynamic.core.player.ManifestType.encode(
                app.done.dynamic.core.player.ManifestType.fromKodiProps(mapOf("manifest_type" to mapped)),
            )
        } ?: episode.manifestType
        val swapped = episode.copy(
            streamUrl = variant.video,
            httpHeaders = encodedHeaders,
            drmConfig = encodedDrm,
            manifestType = encodedManifest,
        )
        val seasonEpisodes = episodes.value
            .filter { it.seasonNumber == episode.seasonNumber }
            .sortedBy { it.episodeNumber }
            .map { if (it.id == episode.id) swapped else it }
            .ifEmpty { listOf(swapped) }
        playEpisodeQueue(show, seasonEpisodes, swapped, startPositionMs)
    }

    fun playEpisode(episode: EpisodeEntity, startPositionMs: Long = 0) {
        val show = _openedSeries.value ?: return
        val seasonEpisodes = episodes.value
            .filter { it.seasonNumber == episode.seasonNumber }
            .sortedBy { it.episodeNumber }
        playEpisodeQueue(show, seasonEpisodes, episode, startPositionMs)
    }

    fun playEpisodeQueue(show: SeriesEntity, queue: List<EpisodeEntity>, episode: EpisodeEntity, startPositionMs: Long = 0) {
        _openedSeries.value = show
        _playingSeries.value = show
        _lastPlayedEpisodeId.value = episode.id
        viewModelScope.launch {
            val pid = currentProfileId()
            if (pid != null && (!app.done.dynamic.core.content.AdultCategoryClassifier.allows(pid, show.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, show.categoryId))) return@launch
            // External player (global toggle): launch only the selected episode (external players are
            // single-item — no prev/next queue). History is still recorded; resume position and the
            // in-app HUD/progress tick are not, since OwnTV can't observe the external app.
            // A protected item cannot go to an external player: no standard intent extra
            // carries a licence URL, so the other app would open it and fail on the first segment.
            // Play it here instead, where the licence request can actually be made.
            if (settings.externalPlayerSeries.first() && episode.drmConfig == null) {
                Log.d(TAG, "playEpisodeQueue seriesId=${show.id} episodeId=${episode.id} -> external player")
                val url = resolvedEpisodeUrlOrNull(episode) ?: return@launch
                val source = sourceDao.getById(show.sourceId)
                externalPlayerLauncher.launch(
                    url = url,
                    title = episode.name.takeIf { it.isNotBlank() },
                    subtitle = show.name,
                    userAgent = source?.userAgent,
                    httpHeaders = app.done.dynamic.core.settings.SourceOverrides.headersWithReferer(episode.httpHeaders, source),
                    startPositionMs = startPositionMs, // the screen's Resume / Start over answer
                )
                if (pid != null && settings.savesHistory(pid, MediaType.EPISODE)) {
                    runCatching {
                        historyDao.record(WatchHistoryEntity(profileId = pid, mediaType = MediaType.EPISODE, itemId = episode.id))
                    }.onFailure { t -> Log.w(TAG, "external play episode history record failed episodeId=${episode.id} profile=$pid", t) }
                    runCatching {
                        historyDao.record(WatchHistoryEntity(profileId = pid, mediaType = MediaType.SERIES, itemId = episode.seriesId))
                    }.onFailure { t -> Log.w(TAG, "external play series history record failed seriesId=${episode.seriesId} profile=$pid", t) }
                }
                return@launch
            }
            val startIndex = queue.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
            Log.d(TAG, "playEpisodeQueue seriesId=${show.id} episodeId=${episode.id} profile=$pid queue=${queue.size} startIndex=$startIndex startPositionMs=$startPositionMs")
            val source = sourceDao.getById(show.sourceId)
            val sourceUa = source?.userAgent
            // Stalker (D-2): every queue item resolves its playable URL right before IT loads — the
            // stored streamUrl is the season cmd (shared by the whole season), and the per-episode
            // create_link URL is short-lived, so next/prev/autoplay must each mint a fresh one.
            val needsResolve = streamUrlResolver.needsResolve(source)
            playingEpisodeRef = pid?.let {
                PlayingEpisodeRef(
                    episode, it, app.done.dynamic.core.player.enginePinKey(show.sourceId, "EPISODE", episode.remoteId),
                )
            }
            if (pid != null) {
                // Register the queue BEFORE playEpisodes/metadata so immediate exits or next-episode jumps never miss it.
                playingQueue = PlayingQueue(show, queue, pid, null)
                if (settings.savesHistory(pid, MediaType.EPISODE)) {
                    val existing = runCatching { progressDao.get(pid, MediaType.EPISODE, episode.id) }.getOrNull()
                    val estDur = episode.durationSecs?.takeIf { it > 0 }?.times(1000L)
                        ?: existing?.durationMs?.takeIf { it > 0L }
                        ?: 1_800_000L
                    val anchored = when {
                        existing == null || existing.positionMs <= 0L || isEpisodeCompleted(existing) ->
                            PlaybackProgressEntity(
                                profileId = pid,
                                mediaType = MediaType.EPISODE,
                                itemId = episode.id,
                                positionMs = startPositionMs.coerceAtLeast(1_000L),
                                durationMs = estDur,
                            )
                        else -> existing.copy(updatedAt = System.currentTimeMillis())
                    }
                    runCatching { progressDao.save(anchored) }
                }
            }
            val showKey = app.done.dynamic.core.player.enginePinKey(show.sourceId, "SERIES", show.remoteId)
            val showOtv = app.done.dynamic.core.parser.OtvMetadataStore.findByTitle("series", show.name)
            val showZoomOverride = showOtv?.aspectOverride
                ?.let { name -> runCatching { app.done.dynamic.player.ZoomMode.valueOf(name) }.getOrNull() }
            val showPillarboxScale = showOtv?.aspectScale
            player.playEpisodes(
                items = queue.map { ep ->
                    val epOtv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(ep.streamUrl, ep.name, "episode")
                    val epZoomOverride = epOtv?.aspectOverride?.let { name ->
                        runCatching { app.done.dynamic.player.ZoomMode.valueOf(name) }.getOrNull()
                    } ?: showZoomOverride
                    val epPillarboxScale = epOtv?.aspectScale ?: showPillarboxScale
                    PlaylistItem(
                        url = ep.streamUrl,
                        meta = MediaMeta(
                            title = ep.name.takeIf { it.isNotBlank() },
                            subtitle = show.name,
                            seasonNumber = ep.seasonNumber,
                            episodeNumber = ep.episodeNumber,
                            // Engine pins key on this, not on the URL: for Stalker the queue's
                            // stored URL is the shared season cmd and the played URL is minted per item.
                            contentKey = app.done.dynamic.core.player.enginePinKey(show.sourceId, "EPISODE", ep.remoteId),
                            // v44 — audio/subtitle choices are remembered per series.
                            trackKey = showKey,
                        ),
                        resolveUrl = if (needsResolve && source != null) {
                            { streamUrlResolver.resolve(source, ep.streamUrl, vod = true, episode = ep.episodeNumber) }
                        } else null,
                        httpHeaders = app.done.dynamic.core.settings.SourceOverrides.headersWithReferer(ep.httpHeaders, source),
                        drmConfig = ep.drmConfig,
                        manifestType = ep.manifestType,
                        externalSubs = epOtv
                            ?.subtitles.orEmpty().mapIndexedNotNull { idx, sub ->
                                val u = sub.url.trim().takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
                                val label = listOfNotNull(
                                    sub.lang?.takeIf { it.isNotBlank() },
                                    sub.name?.takeIf { it.isNotBlank() },
                                ).distinct().joinToString(" - ").ifBlank { "Subtítulo ${idx + 1}" }
                                DOnePlayer.ExternalSub(
                                    path = u,
                                    title = label,
                                    lang = sub.lang,
                                    source = app.done.dynamic.player.ExternalSubtitleSource.LOCAL,
                                )
                            },
                        zoomOverride = epZoomOverride,
                        pillarboxScale = epPillarboxScale,
                    )
                },
                startIndex = startIndex,
                startPositionMs = startPositionMs,
                userAgent = sourceUa,
                vodEngineOverride = app.done.dynamic.core.settings.SourceOverrides.vodEngineOf(source),
            )
            // The show's TMDB details, looked up after playback has started: its title art for the
            // player bar (keyed on the show, so it stays for the whole queue), and its TMDB id, which
            // gives the OpenSubtitles search its strongest episode match.
            val localLogo = app.done.dynamic.core.parser.OtvMetadataStore
                .findByTitle("series", show.name)?.titleLogoUrl?.takeIf { it.isNotBlank() }
            if (localLogo != null) player.setTitleLogo(showKey, localLogo)
            val showDetails = runCatching { metadata.resolveSeries(show) }.getOrNull()
            val resolvedLogo = localLogo ?: app.done.dynamic.core.metadata.MetadataImages.logo(showDetails?.logoPath)
            if (resolvedLogo != null && resolvedLogo != localLogo) player.setTitleLogo(showKey, resolvedLogo)

            if (pid != null) {
                val parentTmdbId = showOtv?.tmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                    ?: showDetails?.tmdbId?.toLong()
                    ?: runCatching { metadata.resolveSeriesTmdbIdForSkip(show) }.getOrNull()
                subtitleController.setEpisode(pid, show, episode, parentTmdbId)
                // Remember the queue so player-driven advances re-point the context.
                playingQueue = PlayingQueue(show, queue, pid, parentTmdbId)
            }
            if (pid != null && settings.savesHistory(pid, MediaType.EPISODE)) {
                runCatching {
                    historyDao.record(WatchHistoryEntity(profileId = pid, mediaType = MediaType.EPISODE, itemId = episode.id))
                }.onFailure { t ->
                    Log.w(TAG, "playEpisodeQueue episode history record failed episodeId=${episode.id} profile=$pid", t)
                }
                runCatching {
                    historyDao.record(WatchHistoryEntity(profileId = pid, mediaType = MediaType.SERIES, itemId = episode.seriesId))
                }.onFailure { t ->
                    Log.w(TAG, "playEpisodeQueue series history record failed seriesId=${episode.seriesId} profile=$pid", t)
                }
            }
        }
    }

    /** Downloaded OpenSubtitles subtitles for an episode (long-press "Delete subtitles" popup).
     *  Uses the currently open series as the parent show for the content key. */
    suspend fun downloadedSubtitles(episode: EpisodeEntity): List<app.done.dynamic.core.database.dao.LinkedSubtitle> {
        val show = _openedSeries.value ?: return emptyList()
        return subtitleController.downloadsForEpisode(show, episode)
    }

    fun deleteSubtitle(cacheId: Long) {
        viewModelScope.launch { subtitleController.deleteCached(cacheId) }
    }

    private suspend fun currentProfileId(): Long? {
        val preferred = settings.activeProfileId.first()
        return if (preferred >= 0) profileDao.resolveExistingProfileId(preferred) else null
    }

    /** Download states for the open show's episodes, keyed by episode id. */
    val episodeDownloads: StateFlow<Map<Long, DownloadEntity>> = ctx
        .flatMapLatest { c -> if (c.profileId < 0) flowOf(emptyList()) else downloadManager.observe(c.profileId) }
        .map { list -> list.filter { it.mediaType == MediaType.EPISODE }.associateBy { it.itemId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun downloadEpisode(episode: EpisodeEntity) {
        val show = _openedSeries.value
        val showDir = StorageAccess.sanitize(show?.name ?: "Series")
        val ext = episode.containerExt ?: StorageAccess.extOf(episode.streamUrl)
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            val actualShow = show ?: seriesDao.getSeriesById(episode.seriesId)
            if (!app.done.dynamic.core.content.AdultCategoryClassifier.allows(pid, actualShow?.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, actualShow?.categoryId)) return@launch
            downloadManager.enqueue(
                profileId = pid,
                mediaType = MediaType.EPISODE,
                itemId = episode.id,
                title = episode.name.takeIf { it.isNotBlank() } ?: show?.name.orEmpty(),
                posterUrl = show?.posterUrl,
                streamUrl = episode.streamUrl,
                relativeDir = MediaFolders.seasonDir(showDir, episode.seasonNumber),
                fileName = "${StorageAccess.sanitize(episode.name.ifBlank { "episode-${episode.episodeNumber}" })}.$ext",
            )
        }
    }

    /** Whether the profile in use may download; every Download button follows it. */
    val downloadsAllowed: StateFlow<Boolean> =
        settings.activeDownloadsAllowed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** A whole show or season waiting for the user to confirm it, with how many episodes that is. */
    data class BulkDownloadAsk(val series: SeriesEntity, val season: Int?, val episodes: Int)

    private val _bulkDownloadAsk = MutableStateFlow<BulkDownloadAsk?>(null)
    val bulkDownloadAsk: StateFlow<BulkDownloadAsk?> = _bulkDownloadAsk.asStateFlow()

    /**
     * "Download all episodes" ([season] null) or "Download season" (only [season]'s episodes). Asks
     * first, saying how many, because one press queues every file of the show and can fill the box.
     */
    fun askBulkDownload(series: SeriesEntity, season: Int?) {
        viewModelScope.launch {
            val episodes = seriesDao.episodesBySeries(series.id).first().count { season == null || it.seasonNumber == season }
            if (episodes > 0) _bulkDownloadAsk.value = BulkDownloadAsk(series, season, episodes)
        }
    }

    fun answerBulkDownload(confirmed: Boolean) {
        val ask = _bulkDownloadAsk.value ?: return
        _bulkDownloadAsk.value = null
        if (confirmed) downloadEpisodes(ask.series, ask.season)
    }

    private fun downloadEpisodes(series: SeriesEntity, season: Int?) {
        val showDir = StorageAccess.sanitize(series.name)
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            if (!app.done.dynamic.core.content.AdultCategoryClassifier.allows(pid, series.categoryId, profileDao, categoryDao) || customize.sealsCategory(pid, series.categoryId)) return@launch
            seriesDao.episodesBySeries(series.id).first().filter { season == null || it.seasonNumber == season }.forEach { ep ->
                val ext = ep.containerExt ?: StorageAccess.extOf(ep.streamUrl)
                downloadManager.enqueue(
                    profileId = pid,
                    mediaType = MediaType.EPISODE,
                    itemId = ep.id,
                    title = ep.name.takeIf { it.isNotBlank() } ?: series.name,
                    posterUrl = series.posterUrl,
                    streamUrl = ep.streamUrl,
                    relativeDir = MediaFolders.seasonDir(showDir, ep.seasonNumber),
                    fileName = "${StorageAccess.sanitize(ep.name.ifBlank { "episode-${ep.episodeNumber}" })}.$ext",
                )
            }
        }
    }

    fun toggleFavorite(s: SeriesEntity) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            if (favoriteIds.value.contains(s.id)) userDataWriter.removeFavorite(pid, MediaType.SERIES, s.id)
            else favoriteDao.add(FavoriteEntity(profileId = pid, mediaType = MediaType.SERIES, itemId = s.id))
            refreshList() // the Favorites category uses a manual PagingSource — force a rebuild
        }
    }

    /** Hide a category by its rail key (undo via Settings → Customize). */
    fun hideCategory(key: LiveKey) {
        viewModelScope.launch {
            categoryEditor.hide(currentProfileId() ?: return@launch, MediaType.SERIES, key)
        }
    }

    /** The content_order / movedFromOrigin context behind a rail key, or null for All / Favorites / History. */
    private fun categoryContextKey(key: LiveKey): String? = when (key) {
        is LiveKey.Folder -> folderContextKeys.value[key.id]
        is LiveKey.Custom -> key.id
        else -> null
    }

    /** What restoring [key]'s category to the playlist default would undo (empty when nothing). */
    suspend fun categoryRestorePlan(key: LiveKey): CategoryRestorePlan {
        val contextKey = categoryContextKey(key) ?: return CategoryRestorePlan()
        val pid = currentProfileId() ?: return CategoryRestorePlan()
        return planCategoryRestore(customize, contentOrderDao, pid, MediaType.SERIES, contextKey, customCategoryDao) {
            when (key) {
                is LiveKey.Folder -> seriesDao.snapshotByCategoryManual(key.id, pid, contextKey, false, Int.MAX_VALUE)
                    .mapTo(HashSet()) { CustomizeKeys.series(it) }
                else -> customCategoryDao.stableItemKeys(pid, contextKey).toSet()
            }
        }
    }

    /** Back to the playlist's order and contents (see [restoreCategoryToDefault]). */
    fun restoreCategory(key: LiveKey) {
        val contextKey = categoryContextKey(key) ?: return
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            restoreCategoryToDefault(customize, contentOrderDao, pid, MediaType.SERIES, contextKey, categoryRestorePlan(key))
        }
    }

    fun enterCategoryMoveMode(key: LiveKey) {
        if (key !is LiveKey.Folder && key !is LiveKey.Custom) return
        viewModelScope.launch {
            val c = ctx.first { it.profileId >= 0 }
            _categoryMoveState.value = categoryEditor.beginMove(
                profileId = c.profileId,
                sourceIds = c.sourceIds,
                type = MediaType.SERIES,
                alphabetical = sortMode.value == SettingsRepository.SortMode.ALPHA,
                key = key,
            )
        }
    }

    fun moveCategory(from: Int, to: Int) {
        val s = _categoryMoveState.value ?: return
        if (from !in s.rows.indices || to !in s.rows.indices || from == to) return
        val rows = s.rows.toMutableList().apply { add(to, removeAt(from)) }
        _categoryMoveState.value = s.copy(rows = rows, activeIndex = to, targetKey = rows[to].key, carried = s.carried + s.rows[from].key)
    }

    fun commitCategoryMove() {
        val s = _categoryMoveState.value ?: return
        _categoryMoveState.value = null
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            customize.saveCategoryMove(pid, MediaType.SERIES, s.keys, s.carried)
        }
    }

    fun cancelCategoryMove() {
        _categoryMoveState.value = null
    }

    fun enterMoveMode(series: SeriesEntity, key: LiveKey) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            val contextKey = when (key) {
                is LiveKey.Folder -> folderContextKeys.value[key.id] ?: return@launch
                is LiveKey.Custom -> key.id
                LiveKey.Favorites -> ContentOrderEntity.FAV_CONTEXT
                else -> return@launch
            }
            val alpha = sortMode.value == SettingsRepository.SortMode.ALPHA
            val items = when (key) {
                is LiveKey.Folder -> seriesDao.snapshotByCategoryManual(key.id, pid, contextKey, alpha, 5000)
                is LiveKey.Custom -> customCategoryDao.snapshotSeries(pid, key.id, ctx.value.sourceIds.ifEmpty { listOf(-1L) }, alpha, 5000)
                LiveKey.Favorites -> seriesDao.snapshotFavoritesManual(pid, contextKey, ctx.value.sourceIds.ifEmpty { listOf(-1L) }, 5000)
                LiveKey.History, LiveKey.All -> return@launch
            }
            val idx = items.indexOfFirst { it.id == series.id }
            if (idx < 0) return@launch
            _moveState.value = SeriesMoveState(items, idx, contextKey)
        }
    }

    /** Takes the item being moved out and puts it back at [target]; the rest close up around it. */
    /** Takes the item at [from] out and puts it back at [to]; the rest close up around it. */
    fun move(from: Int, to: Int) {
        val s = _moveState.value ?: return
        if (from !in s.items.indices || to !in s.items.indices || from == to) return
        val list = s.items.toMutableList().apply { add(to, removeAt(from)) }
        _moveState.value = s.copy(items = list, activeIndex = to, carried = s.carried + s.items[from].id)
    }

    fun commitMove() {
        val s = _moveState.value ?: return
        _moveState.value = null
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            contentOrderDao.saveMove(pid, MediaType.SERIES, s.contextKey, s.items.map { it.id }, s.carried)
        }
    }

    fun cancelMove() {
        _moveState.value = null
    }

    /** Hide the series from all lists (undo via Settings → Customize → Hidden items). */
    fun hideSeries(series: SeriesEntity) {
        if (_selectedSeries.value?.id == series.id) _selectedSeries.value = null
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            customize.setItemHidden(pid, MediaType.SERIES, CustomizeKeys.series(series), series.name, true)
        }
    }

    fun removeFromHistory(seriesId: Long) {
        viewModelScope.launch {
            val pid = currentProfileId() ?: return@launch
            // A show is watched one episode at a time, so its trace lives in the EPISODE rows too:
            // the resume positions Home's Continue watching row is built from, and the episode
            // history the Continue chip reads. Without those the removed show came straight back —
            // which is why removeSeriesHistory clears all three together.
            userDataWriter.removeSeriesHistory(pid, seriesId)
            refreshList() // the History category uses a manual PagingSource — force a rebuild
        }
    }

    private fun pagingSource(key: LiveKey, c: Ctx, query: String, sort: SettingsRepository.SortMode): PagingSource<Int, SeriesEntity> {
        val ids = c.sourceIds.ifEmpty { listOf(-1L) }
        val playlist = sort == SettingsRepository.SortMode.PLAYLIST
        val rating = sort == SettingsRepository.SortMode.RATING
        val dateAdded = sort == SettingsRepository.SortMode.DATE_ADDED
        return if (query.isBlank()) when (key) {
            // Catch-up is a Live TV-only rail (channels have archives, series don't), but the rail model
            // is shared across all three sections — so it degrades to All here rather than existing.
            LiveKey.All, LiveKey.Catchup -> when {
                rating -> seriesDao.pagingAllRating(ids)
                playlist -> seriesDao.pagingAllOriginal(ids)
                dateAdded -> seriesDao.pagingAllDateAdded(ids)
                else -> seriesDao.pagingAll(ids)
            }
            LiveKey.Favorites -> seriesDao.pagingFavoritesManual(c.profileId, ContentOrderEntity.FAV_CONTEXT, ids)
            LiveKey.History -> seriesDao.pagingHistory(c.profileId, ids)
            is LiveKey.Custom -> if (key == RECENT_14_DAYS_LIVE_KEY) recentSeriesPagingSource(ids) else customCategoryDao.pagingSeries(c.profileId, key.id, ids, alpha = !playlist)
            is LiveKey.Folder -> {
                val ctxKey = folderContextKeys.value[key.id] ?: ""
                when {
                    rating -> seriesDao.pagingByCategoryRating(key.id)
                    dateAdded -> seriesDao.pagingByCategoryDateAdded(key.id)
                    // Fast path: no manual order in this folder → the plain indexed query has
                    // the identical order without the join-sort.
                    ctxKey !in orderedContexts.value -> if (playlist) seriesDao.pagingByCategory(key.id) else seriesDao.pagingByCategoryAlpha(key.id)
                    else -> seriesDao.pagingByCategoryManual(key.id, c.profileId, ctxKey, alpha = !playlist)
                }
            }
        } else when (key) {
            LiveKey.All, LiveKey.Catchup ->
                if (dateAdded) seriesDao.searchAllDateAdded(nameKeyOf(query), ids)
                else seriesDao.searchAll(nameKeyOf(query), ids)
            LiveKey.Favorites -> seriesDao.searchFavorites(nameKeyOf(query), c.profileId, ids)
            LiveKey.History -> seriesDao.searchHistory(nameKeyOf(query), c.profileId, ids)
            is LiveKey.Custom -> if (key == RECENT_14_DAYS_LIVE_KEY) seriesDao.searchAllDateAdded(nameKeyOf(query), ids) else customCategoryDao.searchSeries(nameKeyOf(query), c.profileId, key.id, ids)
            is LiveKey.Folder ->
                if (dateAdded) seriesDao.searchInCategoryDateAdded(nameKeyOf(query), key.id)
                else seriesDao.searchInCategory(nameKeyOf(query), key.id)
        }
    }

    /** Bounded single-page source for "Agregados recientemente" so Paging 3 never evicts page 1. */
    private fun recentSeriesPagingSource(ids: List<Long>): PagingSource<Int, SeriesEntity> =
        object : PagingSource<Int, SeriesEntity>() {
            override fun getRefreshKey(state: androidx.paging.PagingState<Int, SeriesEntity>): Int? = null
            override suspend fun load(params: LoadParams<Int>): LoadResult<Int, SeriesEntity> {
                if (params.key != null) return LoadResult.Page(emptyList(), prevKey = null, nextKey = null)
                val recent = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val kids = isKidsProfile.value
                    val hiddenCats = hiddenCategoryIds.value
                    val catNames = categoryNamesById.value
                    val res = runCatching {
                        seriesDao.pagingAllDateAdded(ids).load(
                            LoadParams.Refresh(key = null, loadSize = if (kids) 300 else 120, placeholdersEnabled = false),
                        )
                    }.getOrNull()
                    val raw = (res as? LoadResult.Page)?.data.orEmpty()
                    val data = if (!kids) raw else raw.filter { s ->
                        if (s.categoryId != null && s.categoryId in hiddenCats) return@filter false
                        val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
                        app.done.dynamic.core.content.AdultCategoryClassifier.isKidsAllowedTitle(
                            ageRating = otv?.ageRating,
                            adult = otv?.adult == true,
                            genres = otv?.genre.orEmpty(),
                            categoryName = s.categoryId?.let { catNames[it] },
                        )
                    }
                    val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
                    val within14d = data.filter { s ->
                        val ts = s.addedAt ?: return@filter false
                        if (ts <= 0L) return@filter false
                        val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
                        sec >= cutoffSec
                    }.sortedWith(
                        compareByDescending<SeriesEntity> { s ->
                            val ts = s.addedAt ?: 0L
                            if (ts > 10_000_000_000L) ts / 1000L else ts
                        }.thenBy { it.sortOrder }.thenBy { it.id },
                    )
                    if (within14d.isEmpty() && _selected.value == RECENT_14_DAYS_LIVE_KEY) {
                        _selected.value = LiveKey.All
                    }
                    within14d
                }
                return LoadResult.Page(data = recent, prevKey = null, nextKey = null)
            }
        }

    private fun countFlow(key: LiveKey, c: Ctx, hiddenCats: Set<Long>, sealedCats: Set<Long>): Flow<Int> =
        if (key == RECENT_14_DAYS_LIVE_KEY) {
            flow {
                val ids = c.sourceIds
                if (ids.isEmpty()) {
                    emit(0)
                    return@flow
                }
                val recentCount = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val kids = isKidsProfile.value
                    val catNames = categoryNamesById.value
                    val res = runCatching {
                        seriesDao.pagingAllDateAdded(ids).load(
                            androidx.paging.PagingSource.LoadParams.Refresh(key = null, loadSize = if (kids) 300 else 120, placeholdersEnabled = false),
                        )
                    }.getOrNull()
                    val raw = (res as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
                    val data = if (!kids) raw else raw.filter { s ->
                        if (s.categoryId != null && s.categoryId in hiddenCats) return@filter false
                        val otv = app.done.dynamic.core.parser.OtvMetadataStore.findForItem(null, s.name, "series")
                        app.done.dynamic.core.content.AdultCategoryClassifier.isKidsAllowedTitle(
                            ageRating = otv?.ageRating,
                            adult = otv?.adult == true,
                            genres = otv?.genre.orEmpty(),
                            categoryName = s.categoryId?.let { catNames[it] },
                        )
                    }
                    val cutoffSec = System.currentTimeMillis() / 1000L - 14L * 86_400L
                    val within14d = data.count { s ->
                        val ts = s.addedAt ?: return@count false
                        if (ts <= 0L) return@count false
                        val sec = if (ts > 10_000_000_000L) ts / 1000L else ts
                        sec >= cutoffSec
                    }
                    within14d
                }
                emit(recentCount)
            }
        } else {
            seriesCountFlow(key, c.profileId, c.sourceIds, hiddenCats, seriesDao, customCategoryDao, sealedCats)
        }

    // "Remember last category — Series" (Settings → Browsing & lists, on by default), each profile its own.
    // Only a category the user picks is saved; the restore runs at start and again after each profile or
    // playlist switch, as this view model outlives both. Declared LAST so railItems is already assigned.
    private val categoryMemory = app.done.dynamic.features.live.LiveCategoryMemory(viewModelScope) {
        settings.setLastSeriesCategory(it.serialize())
    }

    init {
        // v153: if no series were added in the last 14 days, automatically switch to Todas las series.
        viewModelScope.launch {
            combine(_selected, recent14dCount) { sel, n -> sel to n }.collect { (sel, n) ->
                if (n == 0) {
                    if (sel == RECENT_14_DAYS_LIVE_KEY) _selected.value = LiveKey.All
                    if (previousKey == RECENT_14_DAYS_LIVE_KEY) previousKey = LiveKey.All
                }
            }
        }
        viewModelScope.launch {
            ctx.filter { it.profileId >= 0 }
                .distinctUntilChanged { a, b -> a.profileId == b.profileId && a.sourceIds == b.sourceIds }
                .collect {
                    var hadSavedCategory = false
                    categoryMemory.restore(
                        stored = {
                            val saved = if (settings.rememberCategorySeries.first()) settings.lastSeriesCategory.first() else null
                            hadSavedCategory = !saved.isNullOrBlank()
                            val recentCount = kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                                recent14dCount.filterNotNull().first()
                            }
                            if (recentCount == 0 && (saved.isNullOrBlank() || parseLiveKey(saved) == RECENT_14_DAYS_LIVE_KEY)) {
                                LiveKey.All.serialize()
                            } else {
                                saved
                            }
                        },
                        // A folder of the new profile's playlists may take a moment to reach the rail.
                        rail = {
                            val wanted = parseLiveKey(settings.lastSeriesCategory.first())
                            val waitTarget = if (wanted == RECENT_14_DAYS_LIVE_KEY && recent14dCount.value == 0) LiveKey.All else wanted
                            kotlinx.coroutines.withTimeoutOrNull(RESTORE_WAIT_MS) {
                                railItems.first { list -> waitTarget == null || list.any { it.key == waitTarget } }
                            } ?: railItems.value
                        },
                        show = { key ->
                            val resolved = if (key == RECENT_14_DAYS_LIVE_KEY && recent14dCount.value == 0) LiveKey.All else key
                            if (lockedKey != null) previousKey = resolved else _selected.value = resolved
                        },
                    )
                }
        }
    }

    companion object {
        const val RECENT_14_DAYS_KEY = "__recent_14d__"
        val RECENT_14_DAYS_LIVE_KEY: LiveKey = LiveKey.Custom(RECENT_14_DAYS_KEY)
        private const val RESTORE_WAIT_MS = 5_000L
        private const val TAG = "OwnTVHome"
        private const val GRID_DWELL_MS = 1_000L
        private val defaultRail = listOf(
            LiveRailItem(LiveKey.All),
            LiveRailItem(RECENT_14_DAYS_LIVE_KEY, title = "Agregados recientemente", icon = DOneIcon.SPARKLE),
            LiveRailItem(LiveKey.Favorites, icon = DOneIcon.FAVORITE),
        )
    }
}
