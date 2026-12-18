package tv.own.owntv.features.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.epg.displayLogoUrl
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.rememberSizedLogoModel
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

private enum class RadioTab(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritas"),
    RECENTS("Recientes"),
}

/**
 * Clean 2-column Radio screen matching screenshot 2604:
 * - Pure #000000 black background with zero infinite animations or glow passes.
 * - Left: "Emisoras de radio", filter tabs (Todas / Favoritas / Recientes) and station list.
 * - Right: Large rounded logo, station name, current ICY track, playback controls and stream info.
 */
@Composable
fun RadioScreen(
    vm: LiveViewModel,
    onPlayStation: (ChannelEntity, List<ChannelEntity>) -> Unit,
    onChildFocused: () -> Unit,
    modifier: Modifier = Modifier,
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
) {
    val stations by vm.radioChannels.collectAsStateWithLifecycle()
    val recentStations by vm.recentRadioChannels.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val previewChannel by vm.previewChannel.collectAsStateWithLifecycle()
    val isPlaying by vm.previewEngine.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by vm.previewEngine.buffering.collectAsStateWithLifecycle()
    val icyExo by vm.previewEngine.icyTitle.collectAsStateWithLifecycle()
    val icyMpv by vm.player.icyTitle.collectAsStateWithLifecycle()
    val nowIcy = icyExo?.takeIf { it.isNotBlank() } ?: icyMpv?.takeIf { it.isNotBlank() }

    val activeStation = remember(stations, previewChannel) {
        stations.firstOrNull { it.id == previewChannel?.id }
    }

    var selectedTab by remember { mutableStateOf(RadioTab.ALL) }
    val visibleStations = remember(selectedTab, stations, recentStations, favoriteIds) {
        when (selectedTab) {
            RadioTab.ALL -> stations
            RadioTab.FAVORITES -> stations.filter { it.id in favoriteIds }
            RadioTab.RECENTS -> recentStations
        }
    }

    val listState = rememberLazyListState()
    val firstStationFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val accent = stageAccent.accent
    val onAccent = stageAccent.onAccent

    DisposableEffect(onEntryHook, visibleStations.isNotEmpty()) {
        onEntryHook?.invoke {
            runCatching {
                if (visibleStations.isNotEmpty()) firstStationFocus.requestFocus()
                else playPauseFocus.requestFocus()
            }.getOrDefault(false)
        }
        onDispose { onEntryHook?.invoke(null) }
    }

    LaunchedEffect(Unit) {
        runCatching {
            if (visibleStations.isNotEmpty()) firstStationFocus.requestFocus()
        }
    }

    fun tuneStation(station: ChannelEntity) {
        onPlayStation(station, visibleStations.ifEmpty { stations })
    }

    fun stepStation(delta: Int) {
        val pool = visibleStations.ifEmpty { stations }
        if (pool.isEmpty()) return
        val curIdx = pool.indexOfFirst { it.id == activeStation?.id }
        val nextIdx = if (curIdx < 0) 0 else (curIdx + delta).mod(pool.size)
        tuneStation(pool[nextIdx])
    }

    val shown = activeStation ?: visibleStations.firstOrNull()

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 56.mpx, vertical = 24.mpx)
            .onFocusChanged { if (it.hasFocus) onChildFocused() },
        horizontalArrangement = Arrangement.spacedBy(40.mpx),
    ) {
        // Left column: Title + filter tabs + station list
        Column(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight()
                .focusGroup(),
        ) {
            Text(
                text = "Emisoras de radio",
                style = stageText(30, 800),
                color = Color.White,
                maxLines = 1,
            )
            Spacer(Modifier.height(16.mpx))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioTab.entries.forEach { tab ->
                    val count = when (tab) {
                        RadioTab.ALL -> stations.size
                        RadioTab.FAVORITES -> stations.count { it.id in favoriteIds }
                        RadioTab.RECENTS -> recentStations.size
                    }
                    val active = selectedTab == tab
                    StageSurface(
                        onClick = { selectedTab = tab },
                        radius = 10.mpx,
                        focusStyle = StageFocus.FILLED,
                        idle = Modifier,
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        Text(
                            text = if (tab == RadioTab.ALL) "${tab.label} $count" else tab.label,
                            style = stageText(18, if (active || focused) 700 else 500),
                            color = when {
                                focused -> onAccent
                                active -> accent
                                else -> StageColors.Muted
                            },
                            modifier = Modifier.padding(horizontal = 14.mpx, vertical = 8.mpx),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.mpx))

            if (visibleStations.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text(
                        text = "No hay emisoras en esta lista.",
                        style = stageText(18, 500),
                        color = StageColors.Muted,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.mpx),
                    contentPadding = PaddingValues(bottom = 32.mpx),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(visibleStations, key = { _, ch -> ch.id }) { idx, st ->
                        val isCurrent = st.id == activeStation?.id
                        val isFav = st.id in favoriteIds
                        val shape = RoundedCornerShape(12.mpx)
                        StageSurface(
                            onClick = { tuneStation(st) },
                            onLongClick = { vm.toggleFavorite(st) },
                            radius = 12.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier.background(
                                if (isCurrent) Color(0xFF111318) else Color.Transparent,
                                shape,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.mpx)
                                .then(if (idx == 0) Modifier.focusRequester(firstStationFocus) else Modifier),
                            contentAlignment = Alignment.CenterStart,
                        ) { focused ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.mpx),
                                horizontalArrangement = Arrangement.spacedBy(16.mpx),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LivePlate(st.displayLogoUrl, 68.mpx, 52.mpx, fallbackLogoUrl = st.logoUrl)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = st.name,
                                        style = stageText(21, 700),
                                        color = if (isCurrent && !focused) accent else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = if (isCurrent && !nowIcy.isNullOrBlank()) nowIcy else "RADIO"
                                    Text(
                                        text = sub,
                                        style = stageText(15, 500),
                                        color = if (focused) Color.White.copy(alpha = 0.85f) else StageColors.Muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isCurrent) {
                                    OwnTVIcon(OwnTVIcon.EQ, accent, Modifier.size(22.mpx))
                                } else if (isFav) {
                                    OwnTVIcon(OwnTVIcon.FAVORITE, accent, Modifier.size(18.mpx), filled = true)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right column: Large rounded logo + Station Name + ICY track + Controls
        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight()
                .focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (shown != null) {
                val logoModel = rememberSizedLogoModel(shown.displayLogoUrl ?: shown.logoUrl)
                Box(
                    modifier = Modifier
                        .size(200.mpx)
                        .clip(RoundedCornerShape(28.mpx))
                        .background(Color(0xFF111318))
                        .border(1.mpx, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.mpx)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (logoModel != null) {
                        AsyncImage(
                            model = logoModel,
                            contentDescription = shown.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.mpx),
                        )
                    } else {
                        OwnTVIcon(OwnTVIcon.HEADPHONES, accent, Modifier.size(72.mpx))
                    }
                }

                Spacer(Modifier.height(26.mpx))

                Text(
                    text = shown.name,
                    style = stageText(30, 800),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(8.mpx))

                val trackLine = when {
                    isBuffering && shown.id == activeStation?.id -> "Conectando…"
                    shown.id == activeStation?.id && !nowIcy.isNullOrBlank() -> nowIcy
                    else -> "Presioná OK para escuchar"
                }
                Text(
                    text = trackLine,
                    style = stageText(20, 600),
                    color = accent,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(34.mpx))

                val isFav = shown.id in favoriteIds
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioControlBtn(OwnTVIcon.SKIP_PREVIOUS, onClick = { stepStation(-1) })
                    RadioControlBtn(
                        icon = if (isPlaying && shown.id == activeStation?.id) OwnTVIcon.PAUSE else OwnTVIcon.PLAY,
                        primary = true,
                        modifier = Modifier.focusRequester(playPauseFocus),
                        onClick = {
                            if (shown.id == activeStation?.id && isPlaying) vm.previewEngine.togglePlayPause()
                            else tuneStation(shown)
                        },
                    )
                    RadioControlBtn(OwnTVIcon.SKIP_NEXT, onClick = { stepStation(1) })
                    RadioControlBtn(
                        icon = OwnTVIcon.FAVORITE,
                        filled = isFav,
                        onClick = { vm.toggleFavorite(shown) },
                    )
                }

                Spacer(Modifier.height(28.mpx))

                val urlLow = shown.streamUrl.lowercase()
                val fmtLabel = when {
                    urlLow.contains(".aac") -> "AAC"
                    urlLow.contains(".m3u8") -> "HLS AUDIO"
                    urlLow.contains(".ogg") -> "OGG"
                    else -> "MP3"
                }
                Text(
                    text = "$fmtLabel · Audio en directo",
                    style = stageText(16, 500),
                    color = StageColors.Muted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RadioControlBtn(
    icon: OwnTVIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    filled: Boolean = false,
) {
    val accent = stageAccent.accent
    val onAccent = stageAccent.onAccent
    val size = if (primary) 64.mpx else 52.mpx
    StageSurface(
        onClick = onClick,
        radius = size / 2f,
        focusStyle = StageFocus.FILLED,
        idle = if (primary) Modifier.background(Color(0xFF171A21), RoundedCornerShape(size / 2f)) else Modifier,
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) { focused ->
        OwnTVIcon(
            icon = icon,
            tint = when {
                focused -> onAccent
                filled -> accent
                else -> Color.White
            },
            modifier = Modifier.size(if (primary) 30.mpx else 24.mpx),
            filled = filled,
        )
    }
}
