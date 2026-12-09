package tv.own.owntv.features.live

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.epg.displayLogoUrl
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.features.epg.GuideFramelessLogo
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.OwnTVSpinner
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSearchField
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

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
    var drawerOpen by remember { mutableStateOf(activeStation == null) }
    var query by remember { mutableStateOf("") }
    var searchEditing by remember { mutableStateOf(false) }

    val filtered = remember(stations, query, favoriteIds) {
        val q = query.trim()
        val base = if (q.isEmpty()) stations else stations.filter { it.name.contains(q, ignoreCase = true) }
        base.sortedByDescending { it.id in favoriteIds }
    }

    val drawerListState = rememberLazyListState()
    val drawerFirstFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val accent = stageAccent.accent

    // Ambient animated background glow
    val pulseTransition = rememberInfiniteTransition(label = "radioAmbient")
    val glowShift by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowShift",
    )
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowAlpha",
    )

    fun tuneStation(station: ChannelEntity) {
        onPlayStation(station, filtered)
        drawerOpen = false
    }

    fun stepStation(delta: Int) {
        if (stations.isEmpty()) return
        val curIdx = stations.indexOfFirst { it.id == activeStation?.id }
        val nextIdx = if (curIdx < 0) 0 else (curIdx + delta).mod(stations.size)
        tuneStation(stations[nextIdx])
    }

    BackHandler(enabled = drawerOpen && activeStation != null) {
        drawerOpen = false
    }

    LaunchedEffect(drawerOpen) {
        withFrameNanos { }
        if (drawerOpen) {
            runCatching { drawerFirstFocus.requestFocus() }
        } else {
            runCatching { playPauseFocus.requestFocus() }
        }
    }

    DisposableEffect(onEntryHook, drawerOpen, filtered.size) {
        onEntryHook?.invoke {
            if (drawerOpen) {
                runCatching { drawerFirstFocus.requestFocus() }.getOrDefault(false)
            } else {
                runCatching { playPauseFocus.requestFocus() }.getOrDefault(false)
            }
        }
        onDispose { onEntryHook?.invoke(null) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onFocusChanged { if (it.hasFocus) onChildFocused() }
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0xFF0A0E17),
                        0.55f to Color(0xFF070A12),
                        1f to Color(0xFF05070C),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to accent.copy(alpha = if (isPlaying) glowAlpha else 0.12f),
                        0.55f to accent.copy(alpha = if (isPlaying) glowAlpha * 0.32f else 0.04f),
                        1f to Color.Transparent,
                        center = Offset(size.width * (0.35f + glowShift * 0.35f), size.height * 0.42f),
                        radius = size.maxDimension * 0.56f,
                    ),
                    radius = size.maxDimension * 0.56f,
                    center = Offset(size.width * (0.35f + glowShift * 0.35f), size.height * 0.42f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color(0xFF3E6BFF).copy(alpha = if (isPlaying) 0.16f else 0.07f),
                        0.6f to Color.Transparent,
                        center = Offset(size.width * (0.82f - glowShift * 0.25f), size.height * 0.72f),
                        radius = size.maxDimension * 0.44f,
                    ),
                    radius = size.maxDimension * 0.44f,
                    center = Offset(size.width * (0.82f - glowShift * 0.25f), size.height * 0.72f),
                )
            }
            .onPreviewKeyEvent { e ->
                if (!drawerOpen && e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
                    drawerOpen = true
                    true
                } else false
            },
    ) {
        if (stations.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.mpx)) {
                    OwnTVIcon(OwnTVIcon.HEADPHONES, accent, Modifier.size(56.mpx))
                    Text(
                        "No se detectaron emisoras de radio en tus listas.",
                        style = stageText(22, 500),
                        color = StageColors.Muted,
                    )
                }
            }
        } else {
            // Centered ambient Now Playing stage (audio-only, zero fullscreen video player)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = if (drawerOpen) 480.mpx else 64.mpx, end = 64.mpx, top = 24.mpx, bottom = 32.mpx),
                contentAlignment = Alignment.Center,
            ) {
                val shown = activeStation ?: filtered.firstOrNull()
                if (shown != null) {
                    val cleanName = remember(shown.name) { ProviderTags.parse(shown.name).name.ifBlank { shown.name } }
                    val isFav = shown.id in favoriteIds
                    val isThisActive = activeStation?.id == shown.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.mpx),
                        modifier = Modifier
                            .widthIn(max = 820.mpx)
                            .focusGroup(),
                    ) {
                        // Station emblem with subtle glowing halo
                        Box(
                            modifier = Modifier
                                .size(190.mpx)
                                .clip(CircleShape)
                                .background(Color(0xCC111725))
                                .border(
                                    width = 2.mpx,
                                    color = if (isThisActive && isPlaying) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            GuideFramelessLogo(
                                logoUrl = shown.displayLogoUrl,
                                title = cleanName,
                                height = 104.mpx,
                                maxWidth = 148.mpx,
                            )
                        }

                        // Status pill + live metadata
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.mpx))
                                .background(accent.copy(alpha = 0.18f))
                                .border(1.mpx, accent.copy(alpha = 0.45f), RoundedCornerShape(999.mpx))
                                .padding(horizontal = 16.mpx, vertical = 6.mpx),
                        ) {
                            if (isThisActive && isBuffering) {
                                OwnTVSpinner(sizeDp = 16)
                                Text("Conectando emisora…", style = stageText(15, 700), color = Color.White)
                            } else if (isThisActive && isPlaying) {
                                RadioEqualizerBars(accent)
                                Text("EN VIVO · RADIO", style = stageText(14, 800), color = accent)
                            } else {
                                OwnTVIcon(OwnTVIcon.HEADPHONES, accent, Modifier.size(16.mpx))
                                Text("RADIO", style = stageText(14, 800), color = accent)
                            }
                        }

                        Text(
                            text = cleanName,
                            style = stageText(44, 800),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )

                        val metaLine = if (isThisActive && !nowIcy.isNullOrBlank()) {
                            nowIcy
                        } else if (isThisActive && isPlaying) {
                            "Reproduciendo audio en directo"
                        } else {
                            "Presioná OK para escuchar · ◀ Emisoras"
                        }
                        Text(
                            text = metaLine,
                            style = stageText(22, 500),
                            color = if (isThisActive && !nowIcy.isNullOrBlank()) Color.White.copy(alpha = 0.92f) else StageColors.Muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 740.mpx),
                        )

                        Spacer(Modifier.height(6.mpx))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.focusGroup(),
                        ) {
                            StageButton(
                                text = "Emisoras",
                                icon = OwnTVIcon.LIST,
                                onClick = { drawerOpen = !drawerOpen },
                                height = 52.mpx,
                                textSize = 17,
                            )
                            StageButton(
                                text = null,
                                icon = OwnTVIcon.SKIP_PREVIOUS,
                                onClick = { stepStation(-1) },
                                height = 52.mpx,
                            )
                            StageButton(
                                text = if (isThisActive && isPlaying) "Pausar" else "Escuchar",
                                icon = if (isThisActive && isPlaying) OwnTVIcon.PAUSE else OwnTVIcon.PLAY,
                                iconFilled = true,
                                tinted = true,
                                onClick = {
                                    if (isThisActive) {
                                        vm.previewEngine.togglePlayPause()
                                    } else {
                                        tuneStation(shown)
                                    }
                                },
                                height = 52.mpx,
                                textSize = 18,
                                modifier = Modifier.focusRequester(playPauseFocus),
                            )
                            StageButton(
                                text = null,
                                icon = OwnTVIcon.SKIP_NEXT,
                                onClick = { stepStation(1) },
                                height = 52.mpx,
                            )
                            StageButton(
                                text = if (isFav) "Favorita" else "Favorito",
                                icon = OwnTVIcon.FAVORITE,
                                iconFilled = isFav,
                                onClick = { vm.toggleFavorite(shown) },
                                height = 52.mpx,
                                textSize = 17,
                            )
                        }

                        Text(
                            text = "◀ Emisoras y búsqueda  ·  Audio en segundo plano limpio sin reproductor de video",
                            style = stageText(14.5f, 500),
                            color = StageColors.Muted.copy(alpha = 0.72f),
                            modifier = Modifier.padding(top = 8.mpx),
                        )
                    }
                }
            }

            // Sleek left side drawer for station switching & search (summoned with ◀ Left)
            AnimatedVisibility(
                visible = drawerOpen,
                enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 24.mpx, top = 16.mpx, bottom = 24.mpx)
                        .width(440.mpx)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.mpx))
                        .background(Color(0xEB0E1320))
                        .border(1.mpx, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.mpx))
                        .padding(horizontal = 18.mpx, vertical = 20.mpx)
                        .onPreviewKeyEvent { e ->
                            if (!searchEditing && activeStation != null && e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) {
                                drawerOpen = false
                                true
                            } else false
                        }
                        .focusGroup(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.mpx, vertical = 4.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.mpx)) {
                            OwnTVIcon(OwnTVIcon.HEADPHONES, accent, Modifier.size(22.mpx))
                            Text("Emisoras", style = stageText(24, 800), color = Color.White)
                        }
                        Text("${filtered.size}", style = stageText(16, 700), color = StageColors.Muted)
                    }
                    Spacer(Modifier.height(12.mpx))
                    StageSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onEditingChange = { searchEditing = it },
                        placeholder = "Buscar emisora",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.mpx))
                    LazyColumn(
                        state = drawerListState,
                        verticalArrangement = Arrangement.spacedBy(8.mpx),
                        contentPadding = PaddingValues(top = 4.mpx, bottom = 12.mpx),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) {
                        itemsIndexed(filtered, key = { _, ch -> ch.id }) { idx, station ->
                            val cleanName = remember(station.name) { ProviderTags.parse(station.name).name.ifBlank { station.name } }
                            val isFav = station.id in favoriteIds
                            val isActive = station.id == activeStation?.id
                            StageSurface(
                                onClick = { tuneStation(station) },
                                onLongClick = { vm.toggleFavorite(station) },
                                radius = 16.mpx,
                                focusStyle = StageFocus.FX,
                                idle = Modifier
                                    .background(
                                        if (isActive) accent.copy(alpha = 0.20f) else Color(0x99161C2C),
                                        RoundedCornerShape(16.mpx),
                                    )
                                    .border(
                                        1.mpx,
                                        if (isActive) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                        RoundedCornerShape(16.mpx),
                                    ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.mpx)
                                    .then(
                                        if ((isActive && activeStation != null) || (activeStation == null && idx == 0)) {
                                            Modifier.focusRequester(drawerFirstFocus)
                                        } else Modifier,
                                    ),
                            ) { focused ->
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.mpx),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.mpx),
                                ) {
                                    GuideFramelessLogo(
                                        logoUrl = station.displayLogoUrl,
                                        title = cleanName,
                                        height = 42.mpx,
                                        maxWidth = 72.mpx,
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            cleanName,
                                            style = stageText(18, 700),
                                            color = if (focused) StageColors.FxText else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isActive && isPlaying) {
                                            Text(
                                                nowIcy ?: "Sonando ahora",
                                                style = stageText(13.5f, 500),
                                                color = if (focused) StageColors.FxText.copy(alpha = 0.85f) else accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (isActive && isPlaying) {
                                        RadioEqualizerBars(if (focused) StageColors.FxText else accent)
                                    } else if (isFav) {
                                        OwnTVIcon(OwnTVIcon.FAVORITE, if (focused) StageColors.FxText else accent, Modifier.size(16.mpx), filled = true)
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

@Composable
private fun RadioEqualizerBars(tint: Color) {
    val transition = rememberInfiniteTransition(label = "radioEq")
    val b1 by transition.animateFloat(0.28f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "b1")
    val b2 by transition.animateFloat(1f, 0.32f, infiniteRepeatable(tween(540), RepeatMode.Reverse), label = "b2")
    val b3 by transition.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(360), RepeatMode.Reverse), label = "b3")
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.mpx),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(16.mpx),
    ) {
        listOf(b1, b2, b3).forEach { frac ->
            Box(
                Modifier
                    .width(3.5.mpx)
                    .fillMaxHeight(frac)
                    .clip(RoundedCornerShape(2.mpx))
                    .background(tint),
            )
        }
    }
}
