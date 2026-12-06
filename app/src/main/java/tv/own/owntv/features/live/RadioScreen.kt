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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.epg.displayLogoUrl
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.features.epg.GuideFramelessLogo
import tv.own.owntv.ui.components.OwnTVIcon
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
    val icyExo by vm.previewEngine.icyTitle.collectAsStateWithLifecycle()
    val icyMpv by vm.player.icyTitle.collectAsStateWithLifecycle()
    val nowIcy = icyExo?.takeIf { it.isNotBlank() } ?: icyMpv?.takeIf { it.isNotBlank() }

    var query by remember { mutableStateOf("") }
    val filtered = remember(stations, query) {
        val q = query.trim()
        if (q.isEmpty()) stations else stations.filter { it.name.contains(q, ignoreCase = true) }
    }
    val firstFocus = remember { FocusRequester() }
    val accent = stageAccent.accent

    DisposableEffect(onEntryHook, filtered.size) {
        onEntryHook?.invoke { runCatching { firstFocus.requestFocus() }.getOrDefault(false) }
        onDispose { onEntryHook?.invoke(null) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 64.mpx, vertical = 18.mpx)
            .onFocusChanged { if (it.hasFocus) onChildFocused() }
            .focusGroup(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.mpx),
        ) {
            OwnTVIcon(OwnTVIcon.HEADPHONES, accent, Modifier.size(30.mpx))
            Text(
                "Radio",
                style = stageText(36, 800),
                color = StageColors.Text,
                maxLines = 1,
            )
            Text(
                "· ${filtered.size}",
                style = stageText(22, 600),
                color = StageColors.Muted,
                maxLines = 1,
            )
            if (!nowIcy.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.mpx))
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.mpx, accent.copy(alpha = 0.42f), RoundedCornerShape(999.mpx))
                        .padding(horizontal = 16.mpx, vertical = 7.mpx),
                ) {
                    OwnTVIcon(OwnTVIcon.EQ, accent, Modifier.size(16.mpx))
                    Text(
                        nowIcy,
                        style = stageText(15, 600),
                        color = StageColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            StageSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Buscar emisora",
                modifier = Modifier.width(340.mpx),
            )
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (stations.isEmpty()) "No se detectaron emisoras de radio en tus listas." else "Sin resultados para \"$query\"",
                    style = stageText(22, 500),
                    color = StageColors.Muted,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 310.mpx),
                horizontalArrangement = Arrangement.spacedBy(18.mpx),
                verticalArrangement = Arrangement.spacedBy(18.mpx),
                contentPadding = PaddingValues(top = 8.mpx, bottom = 36.mpx),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(filtered, key = { _, ch -> ch.id }) { idx, station ->
                    val cleanName = remember(station.name) { ProviderTags.parse(station.name).name.ifBlank { station.name } }
                    val isFav = station.id in favoriteIds
                    StageSurface(
                        onClick = { onPlayStation(station, filtered) },
                        onLongClick = { vm.toggleFavorite(station) },
                        radius = 18.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier
                            .background(Color(0xC012151E), RoundedCornerShape(18.mpx))
                            .border(1.mpx, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.mpx)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.mpx)
                            .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier),
                    ) { focused ->
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 18.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.mpx),
                        ) {
                            GuideFramelessLogo(
                                logoUrl = station.displayLogoUrl,
                                title = cleanName,
                                height = 58.mpx,
                                maxWidth = 104.mpx,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    cleanName,
                                    style = stageText(20, 800),
                                    color = if (focused) StageColors.FxText else StageColors.Text,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                station.number?.let { num ->
                                    Text(
                                        "#$num",
                                        style = stageText(14, 600),
                                        color = if (focused) StageColors.FxText.copy(alpha = 0.72f) else StageColors.Muted,
                                        modifier = Modifier.padding(top = 2.mpx),
                                    )
                                }
                            }
                            if (isFav) {
                                OwnTVIcon(OwnTVIcon.FAVORITE, accent, Modifier.size(18.mpx), filled = true)
                            }
                        }
                    }
                }
            }
        }
    }
}
