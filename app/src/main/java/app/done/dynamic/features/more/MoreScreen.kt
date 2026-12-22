package app.done.dynamic.features.more

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import app.done.dynamic.features.settings.SettingsViewModel
import app.done.dynamic.features.settings.lock.SettingsPinViewModel
import app.done.dynamic.ui.theme.mpx

/**
 * Direct full-width Settings hub — no redundant top tab strip (Favorites live in Mi Lista,
 * Backup lives inside Profile, Diagnostics QR lives inside App, History & Local Sync removed).
 */
@Composable
fun MoreScreen(
    profileName: String,
    playlistLabel: String,
    avatarId: Int = -1,
    avatarPath: String = "",
    onSwitchProfile: () -> Unit,
    onPickAvatar: () -> Unit,
    onOpenSettings: (group: Int?, search: Boolean) -> Unit,
    onPlayChannel: (Long) -> Unit,
    onPlayMovie: (Long, Long) -> Unit,
    onPlayEpisode: (seriesId: Long, episodeId: Long, positionMs: Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
    onChildFocused: () -> Unit,
    onPlayRadio: ((app.done.dynamic.core.database.entity.ChannelEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    restoreFocus: Boolean = false,
    onRestored: () -> Unit = {},
    vm: MoreCountsViewModel = koinViewModel(),
    settingsVm: SettingsViewModel = koinViewModel(),
    pinVm: SettingsPinViewModel = koinViewModel(),
) {
    val pageTarget = remember { FocusRequester() }
    val pinned by settingsVm.quickPinnedKeys.collectAsStateWithLifecycle()

    DisposableEffect(onEntryHook) {
        onEntryHook?.invoke { runCatching { pageTarget.requestFocus() }.getOrDefault(false) }
        onDispose { onEntryHook?.invoke(null) }
    }
    LaunchedEffect(restoreFocus) {
        if (!restoreFocus) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        runCatching { pageTarget.requestFocus() }
        onRestored()
    }

    Box(
        modifier
            .fillMaxSize()
            .padding(horizontal = 64.mpx, vertical = 14.mpx)
            .onFocusChanged { if (it.hasFocus) onChildFocused() }
            .focusGroup(),
    ) {
        SettingsPage(
            entry = pageTarget,
            pinned = pinned.size,
            onOpenGroup = { onOpenSettings(it, false) },
            onSearch = { onOpenSettings(null, true) },
        )
    }
}
