@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.done.dynamic.features.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.database.entity.MovieEntity
import app.done.dynamic.core.database.entity.SeriesEntity
import app.done.dynamic.core.live.ProviderTags
import app.done.dynamic.features.live.LiveViewModel
import app.done.dynamic.features.live.edgeScrollSpec
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.format.rememberSystemTimeFormatter
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StagePoster
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

private data class TvHit(
    val key: String,
    val channel: ChannelEntity,
    val channelName: String,
    val programmeTitle: String,
    val statusText: String,
)

private sealed interface VodHit {
    val key: String
    val title: String
    val year: Int?
    val posterUrl: String?
    val isSeries: Boolean

    data class Movie(val movie: MovieEntity) : VodHit {
        override val key: String = "m${movie.id}"
        override val title: String = movie.name
        override val year: Int? = movie.year
        override val posterUrl: String? = movie.posterUrl
        override val isSeries: Boolean = false
    }

    data class Series(val series: SeriesEntity) : VodHit {
        override val key: String = "s${series.id}"
        override val title: String = series.name
        override val year: Int? = series.year
        override val posterUrl: String? = series.posterUrl
        override val isSeries: Boolean = true
    }
}

private const val MAX_COLLAPSED_CHANNELS = 4

private val ALPHA_ROW_1 = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
private val ALPHA_ROW_2 = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "Ñ")
private val ALPHA_ROW_3 = listOf("Z", "X", "C", "V", "B", "N", "M")

private val NUM_ROW_1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val NUM_ROW_2 = listOf("-", ".", ":", "/", "'", "&", "+", "!", "?", "#")
private val NUM_ROW_3 = listOf("Á", "É", "Í", "Ó", "Ú", "Ü", "Ñ")

/**
 * Minimal pure-black TV Search screen:
 * - Left: Fixed emerald-underlined search bar + circular voice button + borderless QWERTY keyboard
 *   (emerald outline `StageFocus.FX` on focus only; zero native IME popup).
 * - Right: Pure-text `CANALES` list (zero channel logos, zero boxes when idle) above a single
 *   `PELÍCULAS Y SERIES` VOD-sized poster grid (`200x300` hardware bitmaps, zero text under posters),
 *   with a dynamic header showing `PELÍCULA · Título (Año)` / `SERIE · Título (Año)` on focus.
 */
@Composable
fun SearchScreen(
    onGoToChannel: (ChannelEntity) -> Unit,
    onGoToMovie: (MovieEntity) -> Unit,
    onOpenSeries: (SeriesEntity) -> Unit,
    onChildFocused: () -> Unit,
    liveVm: LiveViewModel,
    previewEnabled: Boolean,
    modifier: Modifier = Modifier,
    vm: SearchViewModel = koinViewModel(),
    returnToHomeOnBack: Boolean = false,
    onReturnToHome: () -> Unit = {},
    focusOnOpen: Boolean = true,
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
) {
    val context = LocalContext.current
    var voiceAvailable by remember(context) { mutableStateOf(VoiceSearch.isAvailable(context)) }
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val nowPlaying by liveVm.nowPlaying.collectAsStateWithLifecycle()
    val formatTime = rememberSystemTimeFormatter()

    var numericMode by remember { mutableStateOf(false) }
    var showAllChannels by remember(query) { mutableStateOf(false) }
    var focusExpandedChannelKey by remember(query) { mutableStateOf<String?>(null) }
    var resultsHasFocus by remember { mutableStateOf(false) }
    var focusedVod by remember { mutableStateOf<VodHit?>(null) }
    var lastFocusedResultKey by remember(query) { mutableStateOf<String?>(null) }
    var lastGridQuery by remember { mutableStateOf(query.trim()) }

    val scope = rememberCoroutineScope()
    val firstKeyFocus = remember { FocusRequester() }
    val voiceFocus = remember { FocusRequester() }
    var lastKeyboardFocus by remember { mutableStateOf(firstKeyFocus) }
    val resultRequesters = remember { HashMap<String, FocusRequester>() }
    fun requesterFor(key: String) = resultRequesters.getOrPut(key) { FocusRequester() }

    val searching = query.trim().length >= 2

    // Stop any lingering background preview video upon entering Search.
    LaunchedEffect(Unit) {
        liveVm.stopPreview()
    }

    val channelRows = remember(results.channels) { results.channels.map { it.channel } }
    LaunchedEffect(channelRows.map { it.id }) {
        if (channelRows.isNotEmpty()) liveVm.ensureNowPlaying(channelRows)
    }

    val tvHits = remember(searching, results.channels, results.programmes, nowPlaying, formatTime) {
        if (!searching) {
            emptyList()
        } else {
            val now = System.currentTimeMillis()
            buildList {
                val seenProgPairs = HashSet<String>()
                results.programmes.forEach { hit ->
                    val ch = hit.channel
                    val p = hit.programme
                    val cleanCh = ProviderTags.parse(ch.name).name.ifBlank { ch.name }
                    val airingNow = now in p.startMs until p.stopMs
                    val status = if (airingNow) "EN VIVO" else formatTime(p.startMs)
                    seenProgPairs.add("${ch.id}|${p.title.lowercase()}")
                    add(
                        TvHit(
                            key = "p${p.id}-${ch.id}",
                            channel = ch,
                            channelName = cleanCh,
                            programmeTitle = p.title,
                            statusText = status,
                        ),
                    )
                }
                results.channels.forEach { row ->
                    val ch = row.channel
                    val cleanCh = ProviderTags.parse(ch.name).name.ifBlank { ch.name }
                    val nowTitle = nowPlaying[ch.id]?.takeIf { it.isNotBlank() }
                    if (nowTitle != null && "${ch.id}|${nowTitle.lowercase()}" in seenProgPairs) return@forEach
                    val subtitle = nowTitle
                        ?: row.categoryName?.takeIf { it.isNotBlank() }?.let { ProviderTags.parse(it).name }
                        ?: ""
                    add(
                        TvHit(
                            key = "c${ch.id}",
                            channel = ch,
                            channelName = cleanCh,
                            programmeTitle = subtitle,
                            statusText = "EN VIVO",
                        ),
                    )
                }
            }
        }
    }

    val vodHits = remember(searching, results.movies, results.series) {
        if (!searching) {
            emptyList()
        } else {
            results.movies.map { VodHit.Movie(it) } + results.series.map { VodHit.Series(it) }
        }
    }

    val capChannels = vodHits.isNotEmpty() && !showAllChannels && tvHits.size > MAX_COLLAPSED_CHANNELS
    val shownTvHits = remember(tvHits, capChannels) {
        if (capChannels) tvHits.take(MAX_COLLAPSED_CHANNELS) else tvHits
    }

    val firstResultKey = shownTvHits.firstOrNull()?.key ?: vodHits.firstOrNull()?.key
    val hasResults = searching && (shownTvHits.isNotEmpty() || vodHits.isNotEmpty())
    val gridState = rememberLazyGridState()

    // Compute exact LazyVerticalGrid flat index for a result key so Back from Detail scrolls & focuses it.
    fun flatGridIndexOf(key: String): Int {
        var idx = 0
        if (shownTvHits.isNotEmpty()) {
            idx += 1 // CANALES heading
            val tvIdx = shownTvHits.indexOfFirst { it.key == key }
            if (tvIdx >= 0) return idx + tvIdx
            idx += shownTvHits.size
            if (capChannels) {
                if (key == "all_channels_btn") return idx
                idx += 1 // "Ver todos" row
            }
        }
        if (vodHits.isNotEmpty()) {
            idx += 1 // PELÍCULAS Y SERIES heading
            val vodIdx = vodHits.indexOfFirst { it.key == key }
            if (vodIdx >= 0) return idx + vodIdx
        }
        return -1
    }

    // Reset scroll position to the top whenever the user changes or clears the search query
    // (preserves scroll when re-entering from Detail with the same query).
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed != lastGridQuery) {
            lastGridQuery = trimmed
            focusedVod = null
            lastFocusedResultKey = null
            runCatching { gridState.scrollToItem(0) }
        }
    }

    // Clear focused VOD header when the active query changes or results disappear.
    LaunchedEffect(query, vodHits.size) {
        if (focusedVod != null && vodHits.none { it.key == focusedVod?.key }) {
            focusedVod = null
        }
    }

    // Keep focus inside CANALES when "Ver todos los canales" unmounts itself on click.
    LaunchedEffect(showAllChannels, focusExpandedChannelKey, shownTvHits.size) {
        val targetKey = focusExpandedChannelKey ?: return@LaunchedEffect
        if (!showAllChannels) return@LaunchedEffect
        val targetIdx = flatGridIndexOf(targetKey)
        if (targetIdx >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.key == targetKey }) {
            runCatching { gridState.scrollToItem(targetIdx) }
        }
        repeat(3) {
            withFrameNanos { }
            if (runCatching { requesterFor(targetKey).requestFocus() }.getOrDefault(false)) {
                focusExpandedChannelKey = null
                return@LaunchedEffect
            }
        }
        focusExpandedChannelKey = null
    }

    fun returnToKeyboard(): Boolean {
        focusedVod = null
        if (!runCatching { lastKeyboardFocus.requestFocus() }.getOrDefault(false)) {
            runCatching { firstKeyFocus.requestFocus() }
        }
        return true
    }

    // Enter results deterministically from the keyboard right edge: NEVER depends on item 0
    // staying mounted in LazyVerticalGrid (which caused lockout after scrolling down).
    fun enterResultsFromKeyboard(): Boolean {
        if (!hasResults) return true
        val visibleFocusableKeys = gridState.layoutInfo.visibleItemsInfo
            .mapNotNull { it.key as? String }
            .filter { it != "hdr_canales" && it != "hdr_vod" }

        // 1. Prefer the last focused result if it is still visible on screen.
        val lastKey = lastFocusedResultKey
        if (lastKey != null && lastKey in visibleFocusableKeys) {
            if (runCatching { requesterFor(lastKey).requestFocus() }.getOrDefault(false)) return true
        }
        // 2. Otherwise land on the first currently mounted & visible channel or poster.
        for (visKey in visibleFocusableKeys) {
            if (runCatching { requesterFor(visKey).requestFocus() }.getOrDefault(false)) return true
        }
        // 3. Ultimate fallback: scroll back to top and focus the first result once laid out.
        val firstKey = firstResultKey ?: return true
        scope.launch {
            runCatching { gridState.scrollToItem(0) }
            repeat(3) {
                withFrameNanos { }
                if (runCatching { requesterFor(firstKey).requestFocus() }.getOrDefault(false)) return@launch
            }
        }
        return true
    }

    // Back: from results -> back to QWERTY; from QWERTY with text -> clear query; else leave screen.
    BackHandler(enabled = resultsHasFocus || query.isNotBlank() || returnToHomeOnBack) {
        when {
            resultsHasFocus -> {
                returnToKeyboard()
            }
            query.isNotBlank() -> {
                focusedVod = null
                vm.setQuery("")
                if (returnToHomeOnBack) onReturnToHome()
                else runCatching { firstKeyFocus.requestFocus() }
            }
            returnToHomeOnBack -> onReturnToHome()
        }
    }

    DisposableEffect(onEntryHook) {
        onEntryHook?.invoke { runCatching { firstKeyFocus.requestFocus() }.getOrDefault(false) }
        onDispose { onEntryHook?.invoke(null) }
    }

    LaunchedEffect(Unit) {
        if (!focusOnOpen) return@LaunchedEffect
        val back = vm.lastFocusKey
        if (back != null) {
            repeat(25) {
                val idx = flatGridIndexOf(back)
                if (idx >= 0) {
                    runCatching { gridState.scrollToItem(idx) }
                    withFrameNanos { }
                    if (runCatching { requesterFor(back).requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                }
                delay(80)
            }
        }
        withFrameNanos { }
        if (!runCatching { firstKeyFocus.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            runCatching { firstKeyFocus.requestFocus() }
        }
    }

    fun appendChar(ch: String) {
        val formatted = if (query.isEmpty() || query.endsWith(' ')) ch.uppercase() else ch.lowercase()
        vm.setQuery(query + formatted)
    }

    fun backspace() {
        if (query.isNotEmpty()) vm.setQuery(query.dropLast(1))
    }

    fun clearQuery() {
        focusedVod = null
        vm.setQuery("")
    }

    val accent = stageAccent.accent

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .onFocusChanged { if (it.hasFocus) onChildFocused() },
    ) {
        val screenW = maxWidth
        fun fx(px: Int) = screenW * (px / 1920f)
        val sideStart = fx(64)
        val sideEnd = fx(56)
        val colGap = fx(64)
        val leftW = fx(740)
        val rightW = (screenW - sideStart - sideEnd - leftW - colGap).coerceAtLeast(fx(640))

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sideStart, end = sideEnd, top = 16.mpx, bottom = 16.mpx),
            horizontalArrangement = Arrangement.spacedBy(colGap),
        ) {
            // LEFT BLOCK: Fixed underline search bar + circular voice mic + borderless QWERTY
            Column(
                modifier = Modifier
                    .width(leftW)
                    .fillMaxHeight()
                    .onFocusChanged { if (it.hasFocus) focusedVod = null }
                    .focusGroup(),
                verticalArrangement = Arrangement.Center,
            ) {
                SearchUnderlineBar(
                    query = query,
                    voiceAvailable = voiceAvailable,
                    onVoiceUnavailable = { voiceAvailable = false },
                    onVoiceQuery = { spoken -> vm.setQuery(spoken) },
                    voiceFocus = voiceFocus,
                    focusDown = firstKeyFocus,
                    onMoveRight = ::enterResultsFromKeyboard,
                    onVoiceFocused = {
                        focusedVod = null
                        lastKeyboardFocus = voiceFocus
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(44.mpx))

                SearchQwertyKeyboard(
                    numericMode = numericMode,
                    firstKeyFocus = firstKeyFocus,
                    voiceFocus = if (voiceAvailable) voiceFocus else null,
                    onMoveRight = ::enterResultsFromKeyboard,
                    onKeyFocusChanged = { req ->
                        focusedVod = null
                        lastKeyboardFocus = req
                    },
                    onType = ::appendChar,
                    onBackspace = ::backspace,
                    onClear = ::clearQuery,
                    onSpace = {
                        if (query.isNotEmpty() && !query.endsWith(' ')) vm.setQuery("$query ")
                    },
                    onToggleNumeric = { numericMode = !numericMode },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // RIGHT BLOCK: Pure-text CANALES list + unified VOD-sized PELÍCULAS Y SERIES poster grid
            Box(
                modifier = Modifier
                    .width(rightW)
                    .fillMaxHeight()
                    .onFocusChanged { resultsHasFocus = it.hasFocus },
            ) {
                if (searching && shownTvHits.isEmpty() && vodHits.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 48.mpx),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Text(
                            text = stringResource(R.string.search_nothing_found, query.trim()),
                            style = stageText(24, 700),
                            color = StageColors.Muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else if (searching) {
                    // Exact same physical poster width & 2:3 height as MoviesScreen / SeriesScreen VOD grids.
                    val gapH = 12.mpx
                    val gapV = 16.mpx
                    val vodRowW = screenW - fx(64) * 2
                    val vodCols = ((vodRowW + gapH) / (156.mpx + gapH)).toInt().coerceAtLeast(1)
                    val posterW = (vodRowW - gapH * (vodCols - 1)) / vodCols
                    val posterH = posterW * 1.5f
                    val columns = ((rightW + gapH) / (posterW + gapH)).toInt().coerceAtLeast(3)
                    val gridW = (posterW * columns + gapH * (columns - 1)).coerceAtMost(rightW)

                    CompositionLocalProvider(LocalBringIntoViewSpec provides edgeScrollSpec) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(gapH),
                            verticalArrangement = Arrangement.spacedBy(gapV),
                            contentPadding = PaddingValues(top = 8.mpx, bottom = 36.mpx),
                            modifier = Modifier
                                .width(gridW)
                                .fillMaxHeight()
                                .focusGroup(),
                        ) {
                            if (shownTvHits.isNotEmpty()) {
                                item(key = "hdr_canales", span = { GridItemSpan(columns) }) {
                                    Text(
                                        text = "CANALES",
                                        style = stageText(16, 800, 0.08.em),
                                        color = accent,
                                        maxLines = 1,
                                        modifier = Modifier.padding(bottom = 2.mpx),
                                    )
                                }

                                itemsIndexed(
                                    items = shownTvHits,
                                    key = { _, hit -> hit.key },
                                    span = { _, _ -> GridItemSpan(columns) },
                                ) { idx, hit ->
                                    SearchChannelTextRow(
                                        hit = hit,
                                        showBottomDivider = idx < shownTvHits.lastIndex,
                                        onClick = {
                                            vm.lastFocusKey = hit.key
                                            vm.rememberCurrentQuery()
                                            onGoToChannel(hit.channel)
                                        },
                                        onFocused = {
                                            focusedVod = null
                                            lastFocusedResultKey = hit.key
                                        },
                                        modifier = Modifier
                                            .focusRequester(requesterFor(hit.key))
                                            .onPreviewKeyEvent { e ->
                                                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) returnToKeyboard() else false
                                            },
                                    )
                                }

                                if (capChannels) {
                                    item(key = "all_channels_btn", span = { GridItemSpan(columns) }) {
                                        StageSurface(
                                            onClick = {
                                                // Park focus on the last visible channel BEFORE this button unmounts so Compose never escapes to the top bar.
                                                shownTvHits.lastOrNull()?.key?.let { anchor ->
                                                    runCatching { requesterFor(anchor).requestFocus() }
                                                }
                                                focusExpandedChannelKey = tvHits.getOrNull(MAX_COLLAPSED_CHANNELS)?.key
                                                    ?: tvHits.firstOrNull()?.key
                                                showAllChannels = true
                                            },
                                            radius = 12.mpx,
                                            focusStyle = StageFocus.FX,
                                            idle = Modifier,
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.mpx)
                                                .focusRequester(requesterFor("all_channels_btn"))
                                                .onFocusChanged {
                                                    if (it.isFocused) {
                                                        focusedVod = null
                                                        lastFocusedResultKey = "all_channels_btn"
                                                    }
                                                }
                                                .onPreviewKeyEvent { e ->
                                                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) returnToKeyboard() else false
                                                },
                                        ) { focused ->
                                            Text(
                                                text = "Ver todos los canales (${tvHits.size})",
                                                style = stageText(16, 700),
                                                color = if (focused) Color.White else accent,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 16.mpx),
                                            )
                                        }
                                    }
                                }
                            }

                            if (vodHits.isNotEmpty()) {
                                item(key = "hdr_vod", span = { GridItemSpan(columns) }) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = if (shownTvHits.isNotEmpty()) 14.mpx else 0.mpx)
                                            .height(32.mpx),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.mpx),
                                    ) {
                                        val activeVod = focusedVod
                                        if (activeVod != null) {
                                            Text(
                                                text = if (activeVod.isSeries) "SERIE" else "PELÍCULA",
                                                style = stageText(16, 800, 0.08.em),
                                                color = accent,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "·",
                                                style = stageText(18, 700),
                                                color = StageColors.Dim,
                                                maxLines = 1,
                                            )
                                            val titleLabel = if (activeVod.year != null && activeVod.year!! > 0) {
                                                "${activeVod.title} (${activeVod.year})"
                                            } else {
                                                activeVod.title
                                            }
                                            Text(
                                                text = titleLabel,
                                                style = stageText(19, 700),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else {
                                            Text(
                                                text = "PELÍCULAS Y SERIES",
                                                style = stageText(16, 800, 0.08.em),
                                                color = accent,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }

                                itemsIndexed(
                                    items = vodHits,
                                    key = { _, hit -> hit.key },
                                ) { idx, hit ->
                                    val isLeftCol = idx % columns == 0
                                    StagePoster(
                                        title = hit.title,
                                        onClick = {
                                            vm.lastFocusKey = hit.key
                                            vm.rememberCurrentQuery()
                                            when (hit) {
                                                is VodHit.Movie -> onGoToMovie(hit.movie)
                                                is VodHit.Series -> onOpenSeries(hit.series)
                                            }
                                        },
                                        width = posterW,
                                        height = posterH,
                                        rating = null,
                                        watched = false,
                                        progress = null,
                                        modifier = Modifier
                                            .focusRequester(requesterFor(hit.key))
                                            .onFocusChanged {
                                                if (it.isFocused) {
                                                    focusedVod = hit
                                                    lastFocusedResultKey = hit.key
                                                }
                                            }
                                            .then(
                                                if (isLeftCol) {
                                                    Modifier.onPreviewKeyEvent { e ->
                                                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) returnToKeyboard() else false
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    ) {
                                        SearchVodPosterArt(
                                            url = hit.posterUrl,
                                            isSeries = hit.isSeries,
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

/**
 * Pure-text channel / EPG hit row: zero logos, zero boxes in idle (only subtle bottom hairline),
 * emerald outline (`StageFocus.FX`) when focused, bold channel name left, programme middle, status/time right.
 */
@Composable
private fun SearchChannelTextRow(
    hit: TvHit,
    showBottomDivider: Boolean,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    Column(Modifier.fillMaxWidth()) {
        StageSurface(
            onClick = onClick,
            radius = 12.mpx,
            focusStyle = StageFocus.FX,
            idle = Modifier,
            contentAlignment = Alignment.CenterStart,
            modifier = modifier
                .fillMaxWidth()
                .height(74.mpx)
                .onFocusChanged { if (it.isFocused) onFocused() },
        ) { focused ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.mpx),
                horizontalArrangement = Arrangement.spacedBy(20.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = hit.channelName.uppercase(),
                    style = stageText(18, 800),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(156.mpx),
                )
                Text(
                    text = hit.programmeTitle,
                    style = stageText(18, 500),
                    color = if (focused) Color.White else Color(0xFFD5DFDB),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = hit.statusText,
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

/** Bounded 200x300 hardware-bitmap poster art matching Movies/Series VOD cache resolution. */
@Composable
private fun SearchVodPosterArt(url: String?, isSeries: Boolean) {
    val ctx = LocalPlatformContext.current
    val req = remember(url, ctx) {
        url?.trim()?.takeIf { it.isNotEmpty() }?.let { clean ->
            ImageRequest.Builder(ctx)
                .data(clean)
                .size(180, 270)
                .precision(Precision.INEXACT)
                .memoryCacheKey("poster_hw_180_$clean")
                .allowHardware(true)
                .build()
        }
    }
    if (req != null) {
        AsyncImage(
            model = req,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0C10)),
            contentAlignment = Alignment.Center,
        ) {
            DOneIcon(
                icon = if (isSeries) DOneIcon.SERIES else DOneIcon.MOVIES,
                tint = StageColors.Dim,
                modifier = Modifier.size(38.mpx),
            )
        }
    }
}

/**
 * Borderless fixed QWERTY keyboard on pure #000000: zero idle borders/fills, emerald outline on focus.
 * Row 1: Q..P (or 1..0)
 * Row 2: A..Ñ (or symbols)
 * Row 3: Z..M + Backspace (vector glyph, long-press clears)
 * Row 4: 1 2 3 / A B C · ESPACIO · LIMPIAR
 */
@Composable
private fun SearchQwertyKeyboard(
    numericMode: Boolean,
    firstKeyFocus: FocusRequester,
    voiceFocus: FocusRequester?,
    onMoveRight: () -> Boolean,
    onKeyFocusChanged: (FocusRequester) -> Unit,
    onType: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSpace: () -> Unit,
    onToggleNumeric: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val row1 = if (numericMode) NUM_ROW_1 else ALPHA_ROW_1
    val row2 = if (numericMode) NUM_ROW_2 else ALPHA_ROW_2
    val row3 = if (numericMode) NUM_ROW_3 else ALPHA_ROW_3

    val row1Reqs = remember { List(10) { i -> if (i == 0) firstKeyFocus else FocusRequester() } }
    val row2Reqs = remember { List(10) { FocusRequester() } }
    val row3Reqs = remember { List(7) { FocusRequester() } }
    val backspaceReq = remember { FocusRequester() }
    val numToggleReq = remember { FocusRequester() }
    val spaceReq = remember { FocusRequester() }
    val clearReq = remember { FocusRequester() }

    val keyH = 62.mpx
    val keyGap = 6.mpx

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.mpx),
    ) {
        // Row 1 (10 keys)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(keyGap),
        ) {
            row1.forEachIndexed { idx, ch ->
                val req = row1Reqs[idx]
                QwertyKey(
                    label = ch,
                    onClick = { onType(ch) },
                    modifier = Modifier
                        .weight(1f)
                        .height(keyH)
                        .focusRequester(req)
                        .onFocusChanged { if (it.isFocused) onKeyFocusChanged(req) }
                        .focusProperties {
                            if (idx >= 8 && voiceFocus != null) up = voiceFocus
                        }
                        .then(
                            if (idx == row1.lastIndex) {
                                Modifier.onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) onMoveRight() else false
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }

        // Row 2 (10 keys)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(keyGap),
        ) {
            row2.forEachIndexed { idx, ch ->
                val req = row2Reqs[idx]
                QwertyKey(
                    label = ch,
                    onClick = { onType(ch) },
                    modifier = Modifier
                        .weight(1f)
                        .height(keyH)
                        .focusRequester(req)
                        .onFocusChanged { if (it.isFocused) onKeyFocusChanged(req) }
                        .then(
                            if (idx == row2.lastIndex) {
                                Modifier.onPreviewKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) onMoveRight() else false
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }

        // Row 3 (Z..M + Backspace aligned neatly within the 10-column grid)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(keyGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            row3.forEachIndexed { idx, ch ->
                val req = row3Reqs[idx]
                QwertyKey(
                    label = ch,
                    onClick = { onType(ch) },
                    modifier = Modifier
                        .weight(1f)
                        .height(keyH)
                        .focusRequester(req)
                        .onFocusChanged { if (it.isFocused) onKeyFocusChanged(req) },
                )
            }
            StageSurface(
                onClick = onBackspace,
                onLongClick = onClear,
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(3f)
                    .height(keyH)
                    .focusRequester(backspaceReq)
                    .onFocusChanged { if (it.isFocused) onKeyFocusChanged(backspaceReq) }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) onMoveRight() else false
                    },
            ) { focused ->
                BackspaceGlyph(
                    color = if (focused) stageAccent.accent else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(30.mpx, 22.mpx),
                )
            }
        }

        // Row 4: 1 2 3  |  ESPACIO  |  LIMPIAR
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QwertyActionKey(
                label = if (numericMode) "A B C" else "1  2  3",
                onClick = onToggleNumeric,
                modifier = Modifier
                    .weight(2.6f)
                    .height(keyH)
                    .focusRequester(numToggleReq)
                    .onFocusChanged { if (it.isFocused) onKeyFocusChanged(numToggleReq) },
            )
            QwertyActionKey(
                label = "ESPACIO",
                onClick = onSpace,
                modifier = Modifier
                    .weight(4.4f)
                    .height(keyH)
                    .focusRequester(spaceReq)
                    .onFocusChanged { if (it.isFocused) onKeyFocusChanged(spaceReq) },
            )
            QwertyActionKey(
                label = "LIMPIAR",
                onClick = onClear,
                modifier = Modifier
                    .weight(3.0f)
                    .height(keyH)
                    .focusRequester(clearReq)
                    .onFocusChanged { if (it.isFocused) onKeyFocusChanged(clearReq) }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) onMoveRight() else false
                    },
            )
        }
    }
}

@Composable
private fun QwertyKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) { focused ->
        Text(
            text = label,
            style = stageText(25, if (focused) 700 else 500),
            color = if (focused) accent else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun QwertyActionKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) { focused ->
        Text(
            text = label,
            style = stageText(20, if (focused) 700 else 500, 0.04.em),
            color = if (focused) accent else Color(0xFFD5DFDB),
            maxLines = 1,
        )
    }
}

/** Crisp vector backspace glyph (pentagon + X) immune to missing system font glyphs on TV boxes. */
@Composable
private fun BackspaceGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = h * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outline = Path().apply {
            moveTo(w * 0.30f, h * 0.12f)
            lineTo(w * 0.92f, h * 0.12f)
            lineTo(w * 0.92f, h * 0.88f)
            lineTo(w * 0.30f, h * 0.88f)
            lineTo(w * 0.06f, h * 0.50f)
            close()
        }
        drawPath(outline, color = color, style = stroke)
        drawLine(color, Offset(w * 0.48f, h * 0.34f), Offset(w * 0.74f, h * 0.66f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.74f, h * 0.34f), Offset(w * 0.48f, h * 0.66f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}
