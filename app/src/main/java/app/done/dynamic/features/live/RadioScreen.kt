package app.done.dynamic.features.live

import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.epg.displayLogoUrl
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.components.rememberSizedLogoModel
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

private enum class RadioTab(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritas"),
}

/**
 * Minimal pure-black Radio screen unified with D ONE borderless design & low VRAM footprint:
 * - Pure #000000 background, zero idle boxes/borders on tabs, station rows, logo, or controls.
 * - Borderless `Todas` / `Favoritas` tabs marked solely with a thin emerald underline.
 * - Emerald outline (`StageFocus.FX`) appears only on the focused station row or control button.
 * - Shares a single 140x96 hardware bitmap cache (`rememberSizedLogoModel`) across both columns.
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
    var focusedStationId by remember { mutableStateOf<Long?>(null) }
    val visibleStations = remember(selectedTab, stations, favoriteIds) {
        when (selectedTab) {
            RadioTab.ALL -> stations
            RadioTab.FAVORITES -> stations.filter { it.id in favoriteIds }
        }
    }

    val listState = rememberLazyListState()
    val tabFocus = remember { RadioTab.entries.associateWith { FocusRequester() } }
    val firstStationFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val accent = stageAccent.accent

    DisposableEffect(onEntryHook, visibleStations.isNotEmpty(), selectedTab) {
        onEntryHook?.invoke {
            runCatching {
                when {
                    visibleStations.isNotEmpty() -> firstStationFocus.requestFocus()
                    else -> tabFocus.getValue(selectedTab).requestFocus()
                }
            }.getOrDefault(false)
        }
        onDispose { onEntryHook?.invoke(null) }
    }

    var initialFocused by remember { mutableStateOf(false) }
    LaunchedEffect(visibleStations.isNotEmpty()) {
        if (initialFocused || visibleStations.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        if (runCatching { firstStationFocus.requestFocus() }.getOrDefault(false)) {
            initialFocused = true
        } else {
            withFrameNanos { }
            if (runCatching { firstStationFocus.requestFocus() }.getOrDefault(false)) {
                initialFocused = true
            }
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

    val shown = activeStation
        ?: visibleStations.firstOrNull { it.id == focusedStationId }
        ?: visibleStations.firstOrNull()

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 56.mpx, vertical = 20.mpx)
            .onFocusChanged { if (it.hasFocus) onChildFocused() },
        horizontalArrangement = Arrangement.spacedBy(40.mpx),
    ) {
        // Left column: borderless underlined tabs + borderless station list with subtle hairlines
        Column(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight()
                .focusGroup(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.mpx),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 6.mpx),
            ) {
                RadioTab.entries.forEach { tab ->
                    val count = when (tab) {
                        RadioTab.ALL -> stations.size
                        RadioTab.FAVORITES -> stations.count { it.id in favoriteIds }
                    }
                    RadioUnderlineTab(
                        label = "${tab.label} ($count)",
                        active = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        modifier = Modifier
                            .focusRequester(tabFocus.getValue(tab))
                            .focusProperties {
                                if (visibleStations.isNotEmpty()) down = firstStationFocus
                            },
                    )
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
                    contentPadding = PaddingValues(bottom = 32.mpx),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(visibleStations, key = { _, ch -> ch.id }) { idx, st ->
                        val isCurrent = st.id == activeStation?.id
                        val isFav = st.id in favoriteIds
                        val trackSub = if (isCurrent && !nowIcy.isNullOrBlank()) nowIcy else null
                        Column(Modifier.fillMaxWidth()) {
                            StageSurface(
                                onClick = { tuneStation(st) },
                                onLongClick = { vm.toggleFavorite(st) },
                                radius = 12.mpx,
                                focusStyle = StageFocus.FX,
                                idle = Modifier,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.mpx)
                                    .then(
                                        if (idx == 0) {
                                            Modifier
                                                .focusRequester(firstStationFocus)
                                                .focusProperties { up = tabFocus.getValue(selectedTab) }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .onFocusChanged { if (it.isFocused) focusedStationId = st.id },
                                contentAlignment = Alignment.CenterStart,
                            ) { focused ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.mpx),
                                    horizontalArrangement = Arrangement.spacedBy(16.mpx),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioLogo(
                                        primaryUrl = st.displayLogoUrl,
                                        fallbackUrl = st.logoUrl,
                                        width = 64.mpx,
                                        height = 46.mpx,
                                        fallbackIconSize = 24.mpx,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = st.name,
                                            style = stageText(21, 700),
                                            color = if (isCurrent && !focused) accent else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (trackSub != null) {
                                            Spacer(Modifier.height(2.mpx))
                                            Text(
                                                text = trackSub,
                                                style = stageText(15, 500),
                                                color = if (focused) Color.White.copy(alpha = 0.85f) else StageColors.Muted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (isCurrent) {
                                        OwnTVIcon(OwnTVIcon.EQ, accent, Modifier.size(22.mpx))
                                    } else if (isFav) {
                                        OwnTVIcon(OwnTVIcon.FAVORITE, accent, Modifier.size(18.mpx), filled = true)
                                    }
                                }
                            }
                            if (idx < visibleStations.lastIndex) {
                                Box(
                                    Modifier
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

        // Right column: Frameless shared-cache logo + Station Name + ICY track + borderless controls
        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight()
                .focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (shown != null) {
                RadioLogo(
                    primaryUrl = shown.displayLogoUrl,
                    fallbackUrl = shown.logoUrl,
                    width = 140.mpx,
                    height = 140.mpx,
                    fallbackIconSize = 60.mpx,
                )

                Spacer(Modifier.height(26.mpx))

                Text(
                    text = shown.name,
                    style = stageText(30, 800),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val trackLine = when {
                    isBuffering && shown.id == activeStation?.id -> "Conectando…"
                    shown.id == activeStation?.id && !nowIcy.isNullOrBlank() -> nowIcy
                    else -> null
                }
                if (trackLine != null) {
                    Spacer(Modifier.height(8.mpx))
                    Text(
                        text = trackLine,
                        style = stageText(20, 600),
                        color = accent,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(30.mpx))

                val isFav = shown.id in favoriteIds
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.mpx),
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
            }
        }
    }
}

/** Borderless tab marked purely by a thin bottom emerald underline (bright on focus, soft when active). */
@Composable
private fun RadioUnderlineTab(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val accent = stageAccent.accent
    val lineColor = when {
        focused -> accent
        active -> accent.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    Column(
        modifier = modifier
            .width(IntrinsicSize.Max)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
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

@Composable
private fun RadioLogo(
    primaryUrl: String?,
    fallbackUrl: String?,
    width: Dp,
    height: Dp,
    fallbackIconSize: Dp,
) {
    val primary = primaryUrl?.trim()?.takeIf { it.isNotEmpty() }
    val secondary = fallbackUrl?.trim()?.takeIf { it.isNotEmpty() && it != primary }
    var attempt by remember(primary, secondary) {
        mutableIntStateOf(if (primary != null) 0 else if (secondary != null) 1 else 2)
    }
    val activeUrl = when (attempt) {
        0 -> primary
        1 -> secondary
        else -> null
    }
    val model = rememberSizedLogoModel(activeUrl)
    Box(
        modifier = Modifier.size(width, height),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null && attempt < 2) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = {
                    attempt = if (attempt == 0 && secondary != null) 1 else 2
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            OwnTVIcon(OwnTVIcon.HEADPHONES, tint = StageColors.Dim, modifier = Modifier.size(fallbackIconSize))
        }
    }
}

/** Borderless circular control button: clean icon at rest, emerald circle outline on focus only. */
@Composable
private fun RadioControlBtn(
    icon: OwnTVIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    filled: Boolean = false,
) {
    val accent = stageAccent.accent
    val size = if (primary) 64.mpx else 52.mpx
    val radius = size / 2f
    StageSurface(
        onClick = onClick,
        radius = radius,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) { focused ->
        OwnTVIcon(
            icon = icon,
            tint = when {
                filled -> accent
                focused -> Color.White
                else -> Color.White.copy(alpha = 0.88f)
            },
            modifier = Modifier.size(if (primary) 28.mpx else 22.mpx),
            filled = filled,
        )
    }
}
