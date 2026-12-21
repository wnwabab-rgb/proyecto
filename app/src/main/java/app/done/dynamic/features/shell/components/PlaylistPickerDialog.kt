package app.done.dynamic.features.shell.components

import app.done.dynamic.ui.theme.StageColors
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import app.done.dynamic.ui.theme.mpx
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.SourceEntity
import app.done.dynamic.ui.components.trapAllFocusExit

/**
 * The Stage playlist switcher: the options-menu style, 520 wide under the playlist pill, over
 * the Stage scrim with the pill itself redrawn above it, lit, at [pillBounds]. Rows: "All playlists"
 * with the layers icon, then each playlist with its mark and channel count; a ✓ marks the current one.
 * Under the list, outside its scroll, "Resync now" for the current choice (one playlist, or all).
 */
@Composable
fun StagePlaylistMenu(
    playlists: List<SourceEntity>,
    activeId: Long,
    pillLabel: String,
    pillBounds: androidx.compose.ui.geometry.Rect?,
    onSelect: (Long) -> Unit,
    onResync: () -> Unit,
    onDismiss: () -> Unit,
) {
    val channelDao = org.koin.compose.koinInject<app.done.dynamic.core.database.dao.ChannelDao>()
    val counts by androidx.compose.runtime.produceState(emptyMap<Long, Int>(), playlists) {
        value = playlists.associate { it.id to runCatching { channelDao.countForSourceOnce(it.id) }.getOrDefault(0) }
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val numbers = remember(locale) { java.text.NumberFormat.getIntegerInstance(locale) }
    val selectedFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { selectedFocus.requestFocus() } }
    BackHandler { onDismiss() }

    Box(Modifier.fillMaxSize().background(StageColors.Scrim)) {
        if (pillBounds != null) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            with(density) {
                app.done.dynamic.ui.stage.StagePill(
                    text = pillLabel,
                    icon = app.done.dynamic.ui.components.OwnTVIcon.LAYERS,
                    trailingIcon = app.done.dynamic.ui.components.OwnTVIcon.CHEVRON_DOWN,
                    onClick = {},
                    enabled = false,
                    highlighted = true,
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(pillBounds.left.toInt(), pillBounds.top.toInt()) }
                        .width(pillBounds.width.toDp()),
                )
            }
        }
        app.done.dynamic.ui.stage.StageMenu(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 104.mpx, end = 100.mpx, bottom = 24.mpx)
                .width(520.mpx)
                .trapAllFocusExit()
                .focusGroup(),
        ) {
            app.done.dynamic.ui.stage.StageMenuHeader(
                title = stringResource(R.string.content_playlist_picker_title),
                subtitle = stringResource(R.string.content_playlist_picker_subtitle),
            )
            // The list scrolls under a fixed heading: without it the menu ran off the bottom of the screen
            // at about 17 playlists, and the rest could not be reached (#6).
            val effectiveActiveId = if (activeId > 0L && playlists.any { it.id == activeId }) {
                activeId
            } else {
                playlists.firstOrNull()?.id ?: -1L
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                playlists.forEachIndexed { index, source ->
                    val current = source.id == effectiveActiveId
                    val count = counts[source.id] ?: 0
                    app.done.dynamic.ui.stage.StageMenuItem(
                        text = source.name,
                        leading = { app.done.dynamic.ui.stage.StagePlaylistMark(app.done.dynamic.ui.stage.PlaylistMark.of(source.name, index)) },
                        value = when {
                            current -> "Activa"
                            count > 0 -> numbers.format(count)
                            else -> "En espera"
                        },
                        checked = current,
                        onClick = {
                            if (!current) onSelect(source.id)
                            onDismiss()
                        },
                        modifier = if (current) Modifier.focusRequester(selectedFocus) else Modifier,
                    )
                }
            }
            val activeSourceName = playlists.firstOrNull { it.id == effectiveActiveId }?.name
                ?: playlists.firstOrNull()?.name.orEmpty()
            app.done.dynamic.ui.stage.StageMenuItem(
                text = stringResource(R.string.settings_sources_resync_now_full),
                icon = app.done.dynamic.ui.components.OwnTVIcon.REFRESH,
                value = activeSourceName,
                onClick = { onResync(); onDismiss() },
            )
        }
    }
}
