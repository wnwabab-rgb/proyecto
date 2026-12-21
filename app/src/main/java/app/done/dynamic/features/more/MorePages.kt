@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.done.dynamic.features.more

import app.done.dynamic.ui.theme.stageTone
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import app.done.dynamic.features.live.edgeScrollSpec
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.done.dynamic.BuildConfig
import app.done.dynamic.R
import app.done.dynamic.core.i18n.SupportedLocales
import app.done.dynamic.core.model.MediaType
import app.done.dynamic.ui.format.formatRelativeWhen as recordingWhen
import app.done.dynamic.features.home.ChannelPlate
import app.done.dynamic.features.home.timeLeftText
import app.done.dynamic.features.shell.components.ClearHistoryDialog
import app.done.dynamic.features.shell.components.GITHUB_REPO
import app.done.dynamic.features.shell.components.TELEGRAM_LINK
import app.done.dynamic.features.shell.components.playbackDisplayName
import app.done.dynamic.player.PlaybackErrorLog
import app.done.dynamic.player.displayText
import app.done.dynamic.ui.components.BrandMark
import app.done.dynamic.ui.components.MoveOrderOverlay
import app.done.dynamic.ui.components.Wordmark
import app.done.dynamic.ui.components.rememberAppliedIcon
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.DOnePopup
import app.done.dynamic.ui.components.displayText
import app.done.dynamic.ui.components.longPressMenuGuard
import app.done.dynamic.ui.components.trapAllFocusExit
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageMenu
import app.done.dynamic.ui.stage.StageMenuHeader
import app.done.dynamic.ui.stage.StageMenuItem
import app.done.dynamic.ui.stage.StagePoster
import app.done.dynamic.ui.stage.StageProgress
import app.done.dynamic.ui.stage.StageSegmented
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.stage.StageTile
import app.done.dynamic.ui.stage.StageTool
import app.done.dynamic.ui.stage.stageFocusLook
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.mpxSp
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import app.done.dynamic.ui.format.formatBestDateTime
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.done.dynamic.features.home.durationText

// ---------------------------------------------------------------------------------------------
// Shared parts
// ---------------------------------------------------------------------------------------------

/** "Favourites" 42/800 −1, then whatever sits beside it (the segmented control, a count, tools). */
@Composable
private fun PageHead(title: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.mpx), horizontalArrangement = Arrangement.spacedBy(22.mpx), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = stageText(42, 800, (-1).mpxSp), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/** `.tool.box` on a focused row ("▶ Resume", "✕ Remove"): 44 high, 16/700. */
data class RowAction(val text: String, val icon: DOneIcon, val onClick: () -> Unit)

/**
 * A `.dl` row (History, paired devices, the error log): radius 24, padding 22, gap 24. The row itself
 * holds focus and takes OK; its [actions] show only while it is focused, to its right, so ▶ reaches them
 * and ▲ ▼ move between rows. [extra] draws under the line (a progress bar, the raw error).
 */
@Composable
internal fun StageActionRow(
    height: Dp,
    focus: FocusRequester?,
    onClick: () -> Unit,
    leading: @Composable (focused: Boolean) -> Unit,
    title: String,
    line: String?,
    modifier: Modifier = Modifier,
    actions: List<RowAction> = emptyList(),
    titleSize: Int = 24,
    trailing: (@Composable () -> Unit)? = null,
    extra: @Composable (focused: Boolean) -> Unit = {},
) {
    var hasFocus by remember { mutableStateOf(false) }
    Box(
        modifier
            .padding(bottom = 10.mpx)
            .fillMaxWidth()
            .heightIn(min = height)
            .onFocusChanged { hasFocus = it.hasFocus }
            .then(if (hasFocus) Modifier.stageFocusLook(StageFocus.FX, 24.mpx) else Modifier)
            .focusGroup()
            .padding(horizontal = 22.mpx, vertical = 10.mpx),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.mpx), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                    .clickable(interactionSource = null, indication = null, onClick = onClick),
                horizontalArrangement = Arrangement.spacedBy(24.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leading(hasFocus)
                Column(Modifier.weight(1f)) {
                    Text(title, style = stageText(titleSize, 700), color = if (hasFocus) StageColors.FxText else StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (line != null) Text(line, style = stageText(17, 400), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.mpx))
                    extra(hasFocus)
                }
                trailing?.invoke()
            }
            if (hasFocus) actions.forEach { a ->
                StageSurface(
                    onClick = a.onClick, radius = 15.mpx, modifier = Modifier.height(44.mpx),
                    idle = Modifier.background(StageColors.ControlFill, RoundedCornerShape(15.mpx)),
                ) { focused ->
                    val c = if (focused) stageAccent.onAccent else StageColors.Text
                    Row(Modifier.padding(horizontal = 16.mpx), horizontalArrangement = Arrangement.spacedBy(9.mpx), verticalAlignment = Alignment.CenterVertically) {
                        DOneIcon(a.icon, c, Modifier.size(18.mpx), filled = a.icon == DOneIcon.PLAY)
                        Text(a.text, style = stageText(16, 700), color = c, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** What a page says when its list is empty. */
@Composable
private fun EmptyNote(title: String, body: String? = null) {
    Column(Modifier.padding(top = 34.mpx)) {
        Text(title, style = stageText(24, 800), color = StageColors.Text)
        if (body != null) Text(body, style = stageText(18, 500), color = StageColors.Muted, modifier = Modifier.padding(top = 8.mpx))
    }
}

/** "Live TV 2" — a segment's name and its count. */
@Composable
private fun counted(nameRes: Int, n: Int) = stringResource(nameRes) + " " + n

// ---------------------------------------------------------------------------------------------
// Settings: Search and the twelve group cards
// ---------------------------------------------------------------------------------------------

/**
 * The twelve Settings groups, in the order of `SettingsGroup`: a card's index is the group it opens.
 */
private data class SettingsGroupCard(val icon: DOneIcon, val nameRes: Int, val summaryRes: Int, val count: Int?)

private val SettingsCards = listOf(
    SettingsGroupCard(DOneIcon.SPARKLE, R.string.settings_group_quick, R.string.settings_group_summary_quick, null),
    SettingsGroupCard(DOneIcon.PERSON, R.string.settings_group_profile, R.string.settings_card_profile, 3),
    SettingsGroupCard(DOneIcon.LIST, R.string.settings_group_sources, R.string.settings_card_sources, 3),
    SettingsGroupCard(DOneIcon.PALETTE, R.string.settings_group_appearance, R.string.settings_card_appearance, 0),
    SettingsGroupCard(DOneIcon.GRID, R.string.settings_group_layout, R.string.settings_card_layout, 0),
    SettingsGroupCard(DOneIcon.MOVIES, R.string.settings_group_content_metadata, R.string.settings_card_content, 0),
    SettingsGroupCard(DOneIcon.PLAY_CIRCLE, R.string.settings_vp_cat_player, R.string.settings_card_player, 8),
    SettingsGroupCard(DOneIcon.EXPAND, R.string.settings_vp_cat_picture, R.string.settings_card_picture, 0),
    SettingsGroupCard(DOneIcon.HEADPHONES, R.string.settings_group_sound_subtitles, R.string.settings_card_sound, 4),
    SettingsGroupCard(DOneIcon.LIVE_TV, R.string.settings_live_tv, R.string.settings_card_live, 0),
    SettingsGroupCard(DOneIcon.REC, R.string.settings_group_watching_recording, R.string.settings_card_watching, 0),
    SettingsGroupCard(DOneIcon.INFO, R.string.settings_group_app, R.string.settings_card_app, 7),
)

/** The card last opened, so Back from its group lands on it again rather than on the search field. */
private var lastOpenedCard: Int? = null

@Composable
internal fun SettingsPage(entry: FocusRequester, pinned: Int, onOpenGroup: (Int) -> Unit, onSearch: () -> Unit) {
    val back = lastOpenedCard
    val profiles = app.done.dynamic.features.settings.profileCount()
    val visibleEntries = remember {
        val activeIndices = setOf(2, 6, 8, 11)
        SettingsCards.mapIndexedNotNull { idx, card ->
            if (idx in activeIndices) idx to card else null
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black).focusGroup()) {
        PageHead(stringResource(R.string.common_nav_settings)) {
            Spacer(Modifier.weight(1f))
            StageTool(
                text = stringResource(R.string.common_search),
                icon = DOneIcon.SEARCH,
                boxed = false,
                onClick = { lastOpenedCard = null; onSearch() },
            )
        }
        LazyColumn(
            modifier = Modifier.padding(top = 18.mpx).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(0.mpx),
            contentPadding = PaddingValues(bottom = 40.mpx),
        ) {
            itemsIndexed(visibleEntries, key = { _, pair -> pair.first }) { pos, (index, card) ->
                val isEntry = (back == null && pos == 0) || index == back
                StageSurface(
                    onClick = { lastOpenedCard = index; onOpenGroup(index) },
                    radius = 12.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.mpx)
                        .then(if (isEntry) Modifier.focusRequester(entry) else Modifier),
                ) { focused ->
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 22.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.mpx),
                    ) {
                        DOneIcon(card.icon, if (focused) StageColors.FxText else stageAccent.accent, Modifier.size(26.mpx))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(card.nameRes),
                                style = stageText(21, 800),
                                color = if (focused) StageColors.FxText else StageColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(card.summaryRes),
                                style = stageText(15, 400),
                                color = if (focused) StageColors.FxText.copy(alpha = 0.78f) else StageColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            (if (index == 1) profiles else card.count ?: pinned).toString(),
                            style = stageText(17, 700),
                            color = if (focused) StageColors.FxText.copy(alpha = 0.8f) else StageColors.Dim,
                        )
                        DOneIcon(DOneIcon.CHEVRON, if (focused) StageColors.FxText else StageColors.Dim, Modifier.size(18.mpx))
                    }
                    if (!focused) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 14.mpx)
                                .height(1.mpx)
                                .background(Color.White.copy(alpha = 0.10f)),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Favourites
// ---------------------------------------------------------------------------------------------

private enum class FavFilter { LIVE, MOVIES, SERIES }

/** Remember the last opened Mi lista item so Back from its detail returns focus to the exact item. */
private var lastMyListFocus: Pair<MediaType, Long>? = null

@Composable
fun FavouritesPage(
    vm: MoreCountsViewModel,
    /** Hands shell what entering content does: focus the last/first item, or the active filter when empty. */
    setEntry: (() -> Boolean) -> Unit,
    onPlayChannel: (Long) -> Unit,
    onPlayMovie: (Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
    onPlayRadio: ((app.done.dynamic.core.database.entity.ChannelEntity) -> Unit)? = null,
    title: String? = null,
) {
    val lists by vm.favouriteLists.collectAsStateWithLifecycle()
    val move by vm.move.collectAsStateWithLifecycle()
    val initialTab = remember {
        when (lastMyListFocus?.first) {
            MediaType.MOVIE -> FavFilter.MOVIES
            MediaType.SERIES -> FavFilter.SERIES
            else -> FavFilter.LIVE
        }
    }
    var filter by rememberSaveable { mutableStateOf(initialTab) }
    var userPickedTab by rememberSaveable { mutableStateOf(lastMyListFocus != null) }

    val filterFocus = remember { FavFilter.entries.associateWith { FocusRequester() } }
    val activeFilterFocus = filterFocus.getValue(filter)

    // Hold OK: the item whose small menu is open, and the item to return to when it closes.
    var menu by remember { mutableStateOf<Triple<MediaType, Long, String>?>(null) }
    val itemFocus = remember { HashMap<Pair<MediaType, Long>, FocusRequester>() }
    fun focusOf(type: MediaType, id: Long) = itemFocus.getOrPut(type to id) { FocusRequester() }
    var returnTo by remember { mutableStateOf<FocusRequester?>(null) }
    LaunchedEffect(menu, move) {
        if (menu == null && move == null) returnTo?.let { withFrameNanos { }; runCatching { it.requestFocus() }; returnTo = null }
    }

    val liveCount = lists.live.size
    val moviesCount = lists.movies.size
    val seriesCount = lists.series.size
    val totalRealCount = liveCount + moviesCount + seriesCount

    // Smart initial tab: if the default tab is empty and the user hasn't picked one yet, jump to the first non-empty tab.
    LaunchedEffect(liveCount, moviesCount, seriesCount) {
        if (userPickedTab || totalRealCount == 0) return@LaunchedEffect
        val currentEmpty = when (filter) {
            FavFilter.LIVE -> liveCount == 0
            FavFilter.MOVIES -> moviesCount == 0
            FavFilter.SERIES -> seriesCount == 0
        }
        if (currentEmpty) {
            filter = when {
                liveCount > 0 -> FavFilter.LIVE
                moviesCount > 0 -> FavFilter.MOVIES
                else -> FavFilter.SERIES
            }
        }
    }

    // Track focused VOD item so the top bar displays "PELÍCULA · Título (Año)" or "SERIE · Título (Año)".
    var focusedVodLabel by remember(filter) { mutableStateOf<Pair<String, String>?>(null) }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    val savedFocusInfo: Triple<MediaType, Long, Int>? = lastMyListFocus?.let { (t, id) ->
        when {
            filter == FavFilter.LIVE && t == MediaType.LIVE -> {
                val idx = lists.live.indexOfFirst { it.id == id }
                if (idx >= 0) Triple(t, id, idx) else null
            }
            filter == FavFilter.MOVIES && t == MediaType.MOVIE -> {
                val idx = lists.movies.indexOfFirst { it.id == id }
                if (idx >= 0) Triple(t, id, idx) else null
            }
            filter == FavFilter.SERIES && t == MediaType.SERIES -> {
                val idx = lists.series.indexOfFirst { it.id == id }
                if (idx >= 0) Triple(t, id, idx) else null
            }
            else -> null
        }
    }

    val firstTarget = when {
        savedFocusInfo != null -> focusOf(savedFocusInfo.first, savedFocusInfo.second)
        filter == FavFilter.LIVE && lists.live.isNotEmpty() -> focusOf(MediaType.LIVE, lists.live.first().id)
        filter == FavFilter.MOVIES && lists.movies.isNotEmpty() -> focusOf(MediaType.MOVIE, lists.movies.first().id)
        filter == FavFilter.SERIES && lists.series.isNotEmpty() -> focusOf(MediaType.SERIES, lists.series.first().id)
        else -> activeFilterFocus
    }

    var initialFocused by remember { mutableStateOf(false) }
    LaunchedEffect(totalRealCount, filter) {
        if (initialFocused) return@LaunchedEffect
        savedFocusInfo?.let { (_, _, idx) ->
            if (filter == FavFilter.LIVE) runCatching { listState.scrollToItem(idx) }
            else runCatching { gridState.scrollToItem(idx) }
        }
        withFrameNanos { }
        if (runCatching { firstTarget.requestFocus() }.getOrDefault(false)) {
            initialFocused = true
            if (savedFocusInfo != null) lastMyListFocus = null
        } else {
            withFrameNanos { }
            if (runCatching { firstTarget.requestFocus() }.getOrDefault(false)) {
                initialFocused = true
                if (savedFocusInfo != null) lastMyListFocus = null
            }
        }
    }

    val accent = stageAccent.accent
    val filterOptions = listOf(
        FavFilter.LIVE to "${stringResource(R.string.common_nav_live_tv)} ($liveCount)",
        FavFilter.MOVIES to "${stringResource(R.string.common_nav_movies)} ($moviesCount)",
        FavFilter.SERIES to "${stringResource(R.string.common_nav_series)} ($seriesCount)",
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusGroup(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(26.mpx),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.mpx, top = 4.mpx, bottom = 12.mpx),
        ) {
            filterOptions.forEach { (fOption, label) ->
                val active = filter == fOption
                val interaction = remember(fOption) { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                val lineColor = when {
                    focused -> accent
                    active -> accent.copy(alpha = 0.55f)
                    else -> Color.Transparent
                }
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .focusRequester(filterFocus.getValue(fOption))
                        .onFocusChanged { if (it.isFocused) focusedVodLabel = null }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                userPickedTab = true
                                filter = fOption
                                focusedVodLabel = null
                            },
                        )
                        .padding(vertical = 6.mpx),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        style = stageText(19, if (active || focused) 700 else 500),
                        color = when {
                            focused -> Color.White
                            active -> accent
                            else -> StageColors.Muted
                        },
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.mpx))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.5.mpx)
                            .background(lineColor, RoundedCornerShape(999.mpx)),
                    )
                }
            }

            val vodBanner = focusedVodLabel
            if (vodBanner != null && (filter == FavFilter.MOVIES || filter == FavFilter.SERIES)) {
                Spacer(Modifier.width(14.mpx))
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                ) {
                    Text(
                        text = vodBanner.first,
                        style = stageText(15, 800, 0.08.em),
                        color = accent,
                        maxLines = 1,
                    )
                    Text(
                        text = "·",
                        style = stageText(18, 700),
                        color = StageColors.Dim,
                        maxLines = 1,
                    )
                    Text(
                        text = vodBanner.second,
                        style = stageText(19, 700),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        androidx.compose.runtime.SideEffect { setEntry { runCatching { firstTarget.requestFocus() }.getOrDefault(false) } }

        if (totalRealCount == 0) {
            EmptyNote(stringResource(R.string.more_fav_empty_title), stringResource(R.string.more_fav_empty_body))
            return@Column
        }

        when (filter) {
            FavFilter.LIVE -> {
                if (lists.live.isEmpty()) {
                    EmptyNote(stringResource(R.string.more_fav_empty_title), null)
                    return@Column
                }
                CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.mpx, bottom = 36.mpx),
                    ) {
                        itemsIndexed(lists.live, key = { _, ch -> ch.id }) { idx, ch ->
                            val f = focusOf(MediaType.LIVE, ch.id)
                            MyListLiveTextRow(
                                channel = ch,
                                programme = lists.onNow[ch.id]?.now,
                                now = lists.now,
                                showBottomDivider = idx < lists.live.lastIndex,
                                onClick = {
                                    lastMyListFocus = MediaType.LIVE to ch.id
                                    onPlayChannel(ch.id)
                                },
                                onLongClick = { returnTo = f; menu = Triple(MediaType.LIVE, ch.id, ch.name) },
                                modifier = Modifier.focusRequester(f),
                            )
                        }
                    }
                }
            }

            FavFilter.MOVIES -> {
                if (lists.movies.isEmpty()) {
                    EmptyNote(stringResource(R.string.more_fav_empty_title), null)
                    return@Column
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val gapH = 12.mpx
                    val columns = ((maxWidth + gapH) / (156.mpx + gapH)).toInt().coerceAtLeast(1)
                    val posterW = (maxWidth - gapH * (columns - 1)) / columns
                    val posterH = posterW * 1.5f
                    CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(gapH),
                            verticalArrangement = Arrangement.spacedBy(16.mpx),
                            contentPadding = PaddingValues(top = 8.mpx, bottom = 36.mpx),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(
                                count = lists.movies.size,
                                key = { i -> lists.movies[i].id },
                            ) { idx ->
                                val movie = lists.movies[idx]
                                val f = focusOf(MediaType.MOVIE, movie.id)
                                val label = if (movie.year != null && movie.year!! > 0) "${movie.name} (${movie.year})" else movie.name
                                StagePoster(
                                    title = movie.name,
                                    onClick = {
                                        lastMyListFocus = MediaType.MOVIE to movie.id
                                        onPlayMovie(movie.id)
                                    },
                                    onLongClick = { returnTo = f; menu = Triple(MediaType.MOVIE, movie.id, movie.name) },
                                    width = posterW,
                                    height = posterH,
                                    rating = null,
                                    watched = false,
                                    progress = null,
                                    modifier = Modifier
                                        .focusRequester(f)
                                        .onFocusChanged { if (it.isFocused) focusedVodLabel = "PELÍCULA" to label },
                                ) {
                                    MyListPosterArt(movie.posterUrl, DOneIcon.MOVIES)
                                }
                            }
                        }
                    }
                }
            }

            FavFilter.SERIES -> {
                if (lists.series.isEmpty()) {
                    EmptyNote(stringResource(R.string.more_fav_empty_title), null)
                    return@Column
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val gapH = 12.mpx
                    val columns = ((maxWidth + gapH) / (156.mpx + gapH)).toInt().coerceAtLeast(1)
                    val posterW = (maxWidth - gapH * (columns - 1)) / columns
                    val posterH = posterW * 1.5f
                    CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(gapH),
                            verticalArrangement = Arrangement.spacedBy(16.mpx),
                            contentPadding = PaddingValues(top = 8.mpx, bottom = 36.mpx),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(
                                count = lists.series.size,
                                key = { i -> lists.series[i].id },
                            ) { idx ->
                                val series = lists.series[idx]
                                val f = focusOf(MediaType.SERIES, series.id)
                                val label = if (series.year != null && series.year!! > 0) "${series.name} (${series.year})" else series.name
                                StagePoster(
                                    title = series.name,
                                    onClick = {
                                        lastMyListFocus = MediaType.SERIES to series.id
                                        onOpenSeries(series.id)
                                    },
                                    onLongClick = { returnTo = f; menu = Triple(MediaType.SERIES, series.id, series.name) },
                                    width = posterW,
                                    height = posterH,
                                    rating = null,
                                    watched = false,
                                    progress = null,
                                    modifier = Modifier
                                        .focusRequester(f)
                                        .onFocusChanged { if (it.isFocused) focusedVodLabel = "SERIE" to label },
                                ) {
                                    MyListPosterArt(series.posterUrl, DOneIcon.SERIES)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    menu?.let { (type, id, name) ->
        val close = { menu = null }
        DOnePopup(onDismissRequest = close, stageLayout = true) {
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
            BackHandler { close() }
            // Opened by a held OK: the guard keeps its repeats off the first item (Remove).
            Box(Modifier.fillMaxSize().background(stageTone(Color.Black.copy(alpha = 0.45f), StageColors.Scrim)).longPressMenuGuard().trapAllFocusExit().focusGroup(), contentAlignment = Alignment.Center) {
                StageMenu(Modifier.width(440.mpx)) {
                    StageMenuHeader(name, null)
                    StageMenuItem(stringResource(R.string.content_remove_favourite), onClick = { vm.removeFavourite(type, id); returnTo = activeFilterFocus; close() }, icon = DOneIcon.FAVORITE, modifier = Modifier.focusRequester(first))
                    StageMenuItem(stringResource(R.string.content_move), onClick = { close(); vm.startMove(type, id) }, icon = DOneIcon.MOVE)
                }
            }
        }
    }
    move?.let { m ->
        MoveOrderOverlay(
            title = stringResource(R.string.content_move),
            itemNames = m.names,
            activeIndex = m.index,
            onMove = vm::move,
            onCommit = vm::commitMove,
            onCancel = vm::cancelMove,
        )
    }
}

/**
 * Pure-text Live TV favourite row matching Search & EPG: zero logos, zero boxes in idle (only subtle
 * bottom hairline), emerald outline (`StageFocus.FX`) when focused, bold channel left, current EPG
 * programme center, and remaining time or "EN VIVO" in emerald right.
 */
@Composable
private fun MyListLiveTextRow(
    channel: app.done.dynamic.core.database.entity.ChannelEntity,
    programme: app.done.dynamic.core.database.entity.EpgProgrammeEntity?,
    now: Long,
    showBottomDivider: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val cleanName = remember(channel.name) {
        app.done.dynamic.core.live.ProviderTags.parse(channel.name).name.ifBlank { channel.name }
    }
    val statusText = if (programme != null) {
        timeLeftText(((programme.stopMs - now).coerceAtLeast(0L) + 59_999L) / 60_000L)
    } else {
        "EN VIVO"
    }
    Column(Modifier.fillMaxWidth()) {
        StageSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            radius = 12.mpx,
            focusStyle = StageFocus.FX,
            idle = Modifier,
            contentAlignment = Alignment.CenterStart,
            modifier = modifier
                .fillMaxWidth()
                .height(74.mpx),
        ) { focused ->
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.mpx),
                horizontalArrangement = Arrangement.spacedBy(24.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = cleanName.uppercase(),
                    style = stageText(19, 800),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(260.mpx),
                )
                Text(
                    text = programme?.title.orEmpty(),
                    style = stageText(18, 500),
                    color = if (focused) Color.White else Color(0xFFD5DFDB),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = statusText,
                    style = stageText(17, 700),
                    color = accent,
                    maxLines = 1,
                )
            }
        }
        if (showBottomDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
    }
}

/** Bounded 200x300 hardware-bitmap poster art matching Movies, Series and Search VOD caches. */
@Composable
private fun MyListPosterArt(url: String?, fallbackIcon: DOneIcon) {
    val ctx = LocalPlatformContext.current
    val req = remember(url, ctx) {
        url?.trim()?.takeIf { it.isNotEmpty() }?.let { clean ->
            ImageRequest.Builder(ctx)
                .data(clean)
                .size(200, 300)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .allowHardware(true)
                .build()
        }
    }
    if (req != null) {
        AsyncImage(model = req, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0C10)),
            contentAlignment = Alignment.Center,
        ) {
            DOneIcon(fallbackIcon, StageColors.Dim, Modifier.size(38.mpx))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// History
// ---------------------------------------------------------------------------------------------

@Composable
internal fun HistoryPage(
    vm: MoreCountsViewModel,
    setEntry: (() -> Boolean) -> Unit,
    onClearHistory: (MediaType?) -> Unit,
    onPlayChannel: (Long) -> Unit,
    onPlayMovie: (Long, Long) -> Unit,
    onPlayEpisode: (Long, Long, Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
) {
    val counts by vm.history.collectAsStateWithLifecycle()
    val lists by vm.historyLists.collectAsStateWithLifecycle()
    // Opens on the type watched most recently.
    val latest = listOfNotNull(
        lists.live.firstOrNull()?.let { MediaType.LIVE to it.watchedAt },
        lists.movies.firstOrNull()?.let { MediaType.MOVIE to it.watchedAt },
        lists.series.firstOrNull()?.let { MediaType.SERIES to it.watchedAt },
    ).maxByOrNull { it.second }?.first ?: MediaType.MOVIE
    var tab by rememberSaveable { mutableStateOf<MediaType?>(null) }
    val type = tab ?: latest
    val rows = when (type) { MediaType.LIVE -> lists.live; MediaType.MOVIE -> lists.movies; else -> lists.series }
    var showClear by remember { mutableStateOf(false) }
    val clearFocus = remember { FocusRequester() }
    val segFocus = remember { FocusRequester() }
    val rowFocus = remember { HashMap<Long, FocusRequester>() }
    fun focusOf(id: Long) = rowFocus.getOrPut(id) { FocusRequester() }
    var clearWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showClear) { if (showClear) clearWasOpen = true else if (clearWasOpen) { clearWasOpen = false; withFrameNanos { }; runCatching { clearFocus.requestFocus() } } }

    val sep = stringResource(R.string.content_epg_bits_separator)
    val play: (HistoryEntry) -> Unit = { e ->
        when (e.type) {
            MediaType.LIVE -> onPlayChannel(e.id)
            MediaType.MOVIE -> onPlayMovie(e.id, e.positionMs)
            else -> e.episode?.let { onPlayEpisode(e.id, it.id, e.positionMs) } ?: onOpenSeries(e.id)
        }
    }

    Column(Modifier.fillMaxSize().focusGroup()) {
        PageHead(stringResource(R.string.content_category_history)) {
            val order = listOf(MediaType.LIVE, MediaType.MOVIE, MediaType.SERIES)
            StageSegmented(
                options = listOf(counted(R.string.common_nav_live_tv, counts.live), counted(R.string.common_nav_movies, counts.movies), counted(R.string.common_nav_series, counts.series)),
                selected = order.indexOf(type),
                onSelect = { tab = order[it] },
                modifier = Modifier.focusRequester(segFocus),
            )
            Spacer(Modifier.weight(1f))
            if (counts.total > 0) StageTool(stringResource(R.string.settings_clear_history), onClick = { showClear = true }, icon = DOneIcon.TRASH, danger = true, modifier = Modifier.focusRequester(clearFocus))
        }
        androidx.compose.runtime.SideEffect { setEntry { runCatching { (rows.firstOrNull()?.let { r -> focusOf(r.id) } ?: segFocus).requestFocus() }.getOrDefault(false) } }
        if (rows.isEmpty()) {
            EmptyNote(stringResource(R.string.more_history_empty))
            return@Column
        }
        LazyColumn(Modifier.padding(top = 26.mpx).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.mpx)) {
            items(rows, key = { it.type.name + it.id }) { e ->
                val left = when {
                    e.durationMs > 0 && e.positionMs > 0 -> timeLeftText(((e.durationMs - e.positionMs).coerceAtLeast(0L) + 59_999L) / 60_000L)
                    // "0:14 watched": hours and minutes.
                    e.positionMs > 0 -> (e.positionMs / 60_000L).let { m -> stringResource(R.string.content_watched_duration, String.format(androidx.compose.ui.platform.LocalConfiguration.current.locales[0], "%d:%02d", m / 60, m % 60)) }
                    else -> null
                }
                val line = when (e.type) {
                    MediaType.LIVE -> listOf(stringResource(R.string.common_nav_live_tv), recordingWhen(e.watchedAt))
                    MediaType.MOVIE -> listOfNotNull(stringResource(R.string.search_movie), e.year?.toString(), recordingWhen(e.watchedAt), left)
                    else -> listOfNotNull(
                        e.episode?.let { ep -> stringResource(R.string.content_season_episode, ep.seasonNumber, ep.episodeNumber) + (ep.name.takeIf { it.isNotBlank() }?.let { " $it" } ?: "") },
                        recordingWhen(e.watchedAt), left,
                    )
                }.joinToString(sep)
                StageActionRow(
                    height = 118.mpx,
                    focus = focusOf(e.id),
                    onClick = { play(e) },
                    leading = {
                        Box(Modifier.size(176.mpx, 99.mpx).clip(RoundedCornerShape(14.mpx)).background(app.done.dynamic.ui.stage.stageStillBack), contentAlignment = Alignment.Center) {
                            when {
                                e.channel != null -> ChannelPlate(e.channel, Modifier.size(110.mpx, 70.mpx))
                                !e.art.isNullOrBlank() -> AsyncImage(model = e.art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                else -> DOneIcon(if (e.type == MediaType.MOVIE) DOneIcon.MOVIES else DOneIcon.SERIES, StageColors.Dim, Modifier.size(36.mpx))
                            }
                        }
                    },
                    title = e.title,
                    line = line,
                    extra = {
                        if (e.durationMs > 0 && e.positionMs > 0) {
                            StageProgress((e.positionMs.toFloat() / e.durationMs).coerceIn(0f, 1f), Modifier.padding(top = 10.mpx).width(280.mpx))
                        }
                    },
                    actions = listOf(
                        if (e.type == MediaType.LIVE) RowAction(stringResource(R.string.content_key_watch), DOneIcon.PLAY) { play(e) }
                        else RowAction(stringResource(R.string.common_resume), DOneIcon.PLAY) { play(e) },
                        RowAction(stringResource(R.string.settings_customize_remove), DOneIcon.CLOSE) {
                            // The removed row takes its focus with it: the next one takes over.
                            val i = rows.indexOf(e)
                            vm.removeHistory(e)
                            (rows.getOrNull(i + 1) ?: rows.getOrNull(i - 1))?.let { n -> runCatching { focusOf(n.id).requestFocus() } }
                        },
                    ),
                )
            }
        }
    }
    if (showClear) {
        ClearHistoryDialog(onClear = { t -> onClearHistory(t); showClear = false }, onDismiss = { showClear = false })
    }
}

// ---------------------------------------------------------------------------------------------
// Error log
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ErrorLogPage(setEntry: (() -> Boolean) -> Unit, onCountChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var exportPath by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }
    var showQrReport by remember { mutableStateOf(false) }
    val entries by produceState<List<PlaybackErrorLog.Entry>?>(initialValue = null, refresh) {
        value = withContext(Dispatchers.IO) { PlaybackErrorLog.read(context) }
    }
    val exportFocus = remember { FocusRequester() }
    val firstRow = remember { FocusRequester() }
    val sep = stringResource(R.string.content_epg_bits_separator)

    Column(Modifier.fillMaxSize().focusGroup()) {
        PageHead(stringResource(R.string.settings_playback_error_log)) {
            Text((entries?.size ?: 0).toString(), style = stageText(22, 700), color = StageColors.Muted)
            Spacer(Modifier.weight(1f))
            StageTool(
                text = "Reporte PC / QR",
                boxed = true,
                icon = DOneIcon.INFO,
                onClick = { showQrReport = true },
            )
            // Export also carries the live diagnostics ring, so it stays even when the list is empty.
            StageTool(stringResource(R.string.settings_export), boxed = true, icon = DOneIcon.DOWNLOADS, modifier = Modifier.focusRequester(exportFocus), onClick = {
                scope.launch {
                    val path = withContext(Dispatchers.IO) { PlaybackErrorLog.export(context) }
                    exportPath = path
                    exportFailed = path == null
                }
            })
            if (!entries.isNullOrEmpty()) StageTool(stringResource(R.string.settings_clear_log), icon = DOneIcon.TRASH, danger = true, onClick = {
                PlaybackErrorLog.clear(context)
                exportPath = null
                exportFailed = false
                refresh++
                onCountChanged()
                runCatching { exportFocus.requestFocus() }
            })
        }
        androidx.compose.runtime.SideEffect { setEntry { runCatching { (if (entries.isNullOrEmpty()) exportFocus else firstRow).requestFocus() }.getOrDefault(false) } }
        Text(stringResource(R.string.settings_playback_error_description_full), style = stageText(17, 500), color = StageColors.Muted, modifier = Modifier.padding(top = 10.mpx))
        exportPath?.let { Text(stringResource(R.string.settings_backup_saved_to, it), style = stageText(16, 500), color = stageAccent.accent, modifier = Modifier.padding(top = 8.mpx)) }
        if (exportFailed) Text(stringResource(R.string.settings_backup_export_error), style = stageText(16, 500), color = StageColors.Danger, modifier = Modifier.padding(top = 8.mpx))
        val list = entries
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyNote(stringResource(R.string.settings_no_playback_errors))
            else -> LazyColumn(Modifier.padding(top = 22.mpx).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.mpx)) {
                itemsIndexed(list) { i, e ->
                    val kind = when (e.kind) {
                        PlaybackErrorLog.Kind.ERROR -> stringResource(R.string.settings_playback_kind_error) to StageColors.Danger
                        PlaybackErrorLog.Kind.EVENT -> stringResource(R.string.settings_playback_kind_event) to StageColors.TagText
                        PlaybackErrorLog.Kind.REPORT -> stringResource(R.string.settings_playback_kind_report) to StageColors.Warn
                    }
                    StageActionRow(
                        height = 96.mpx,
                        focus = if (i == 0) firstRow else null,
                        onClick = {},
                        titleSize = 21,
                        leading = {
                            Text(
                                kind.first.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
                                style = stageText(13, 800, 0.05.em), color = kind.second, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(min = 72.mpx)
                                    .background(if (kind.second == StageColors.TagText) StageColors.Ink.copy(alpha = 0.08f) else kind.second.copy(alpha = 0.16f), RoundedCornerShape(6.mpx))
                                    .padding(horizontal = 7.mpx, vertical = 3.mpx),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        },
                        title = e.reason?.displayText() ?: e.legacyReason ?: e.engine.playbackDisplayName(),
                        line = listOfNotNull(
                            e.engine.playbackDisplayName(),
                            stringResource(if (e.live) R.string.settings_live else R.string.settings_vod),
                            e.mediaSpec()?.displayText() ?: e.spec,
                        ).joinToString(sep),
                        trailing = { Text(formatBestDateTime(context, "dMMM", e.atMs), style = stageText(17, 500), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        extra = { focused ->
                            if (focused) {
                                e.raw?.let { Text(it, style = stageText(15, 500), color = StageColors.Dim, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.mpx)) }
                                Text(stringResource(R.string.settings_device_details, e.model, e.android), style = stageText(15, 500), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.mpx))
                            }
                        },
                    )
                }
            }
        }
    }
    if (showQrReport) {
        app.done.dynamic.features.diagnostics.QrDiagnosticDialog(onDismiss = { showQrReport = false })
    }
}

// ---------------------------------------------------------------------------------------------
// About
// ---------------------------------------------------------------------------------------------

@Composable
internal fun AboutPage(vm: MoreCountsViewModel, entry: FocusRequester, onOpenLanguage: () -> Unit) {
    var showQrReport by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().focusGroup()) {
        PageHead("Información de la aplicación")
        Spacer(Modifier.height(18.mpx))
        Text(
            stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
            style = stageText(24, 800),
            color = StageColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 28.mpx), horizontalArrangement = Arrangement.spacedBy(12.mpx)) {
            val languages = SupportedLocales.all.count { it.packaged }
            StageTool(
                pluralStringResource(R.plurals.more_about_languages, languages, languages),
                onClick = onOpenLanguage,
                icon = DOneIcon.LIST,
                boxed = true,
                modifier = Modifier.focusRequester(entry),
            )
            StageTool(
                "Reporte PC / QR",
                onClick = { showQrReport = true },
                icon = DOneIcon.INFO,
                boxed = true,
            )
        }
    }
    if (showQrReport) {
        app.done.dynamic.features.diagnostics.QrDiagnosticDialog(onDismiss = { showQrReport = false })
    }
}
