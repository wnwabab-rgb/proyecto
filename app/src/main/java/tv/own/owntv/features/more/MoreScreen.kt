package tv.own.owntv.features.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.BuildConfig
import tv.own.owntv.R
import tv.own.owntv.core.settings.guardsPage
import tv.own.owntv.features.profiles.PinPrompt
import tv.own.owntv.features.settings.BackupScreen
import tv.own.owntv.features.settings.DeveloperScreen
import tv.own.owntv.features.settings.LocalSyncScreen
import tv.own.owntv.features.settings.SettingsViewModel
import tv.own.owntv.features.settings.lock.SettingsPinViewModel
import tv.own.owntv.player.PlaybackErrorLog
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.stage.StageTool
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageText
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.stage.StageFocus
import androidx.tv.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.border
import androidx.compose.foundation.background

private enum class MoreItem { SETTINGS, FAVORITES, HISTORY, BACKUP, LOCAL_SYNC, ERROR_LOG, DEVELOPER }

private val PIN_PAGES = setOf(MoreItem.BACKUP, MoreItem.LOCAL_SYNC, MoreItem.DEVELOPER)

/**
 * Clean full-width Settings & Utilities hub (no redundant left profile sidebar;
 * profile actions live directly on the top header avatar).
 */
@Composable
fun MoreScreen(
    profileName: String,
    playlistLabel: String,
    avatarId: Int,
    avatarPath: String,
    onSwitchProfile: () -> Unit,
    onPickAvatar: () -> Unit,
    onOpenSettings: (group: Int?, search: Boolean) -> Unit,
    onPlayChannel: (Long) -> Unit,
    onPlayMovie: (Long, Long) -> Unit,
    onPlayEpisode: (seriesId: Long, episodeId: Long, positionMs: Long) -> Unit,
    onOpenSeries: (Long) -> Unit,
    onChildFocused: () -> Unit,
    onPlayRadio: ((tv.own.owntv.core.database.entity.ChannelEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onEntryHook: (((() -> Boolean)?) -> Unit)? = null,
    restoreFocus: Boolean = false,
    onRestored: () -> Unit = {},
    vm: MoreCountsViewModel = koinViewModel(),
    settingsVm: SettingsViewModel = koinViewModel(),
    pinVm: SettingsPinViewModel = koinViewModel(),
) {
    val pinLock by pinVm.lock.collectAsStateWithLifecycle()
    var pinPagesUnlocked by remember(pinLock.profileId) { mutableStateOf(false) }
    var askPinFor by remember { mutableStateOf<MoreItem?>(null) }
    val pinShut: (MoreItem) -> Boolean = { it in PIN_PAGES && pinLock.guardsPage(pinPagesUnlocked) }
    var chosen by rememberSaveable { mutableStateOf(MoreItem.SETTINGS) }
    val selected by rememberUpdatedState(if (pinShut(chosen)) MoreItem.SETTINGS else chosen)
    val itemFocus = remember { MoreItem.entries.associateWith { FocusRequester() } }
    val pageTarget = remember { FocusRequester() }
    var pageEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var pageFocused by remember { mutableStateOf(false) }
    val enterPage: () -> Boolean = { pageEntry?.invoke() ?: runCatching { pageTarget.requestFocus() }.getOrDefault(false) }
    val backToTabs: () -> Unit = { runCatching { itemFocus.getValue(selected).requestFocus() } }

    val choose: (MoreItem) -> Unit = { item ->
        when {
            !pinShut(item) -> if (item != selected) { chosen = item; pageEntry = null }
            pinLock.loaded -> askPinFor = item
        }
    }

    DisposableEffect(onEntryHook) {
        onEntryHook?.invoke { enterPage() || runCatching { itemFocus.getValue(selected).requestFocus() }.getOrDefault(false) }
        onDispose { onEntryHook?.invoke(null) }
    }
    LaunchedEffect(restoreFocus) {
        if (!restoreFocus) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        if (!enterPage()) runCatching { itemFocus.getValue(selected).requestFocus() }
        onRestored()
    }
    BackHandler(enabled = pageFocused) { backToTabs() }

    val pinned by settingsVm.quickPinnedKeys.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var logVersion by remember { mutableIntStateOf(0) }
    val logCount by produceState(0, logVersion) { value = withContext(Dispatchers.IO) { PlaybackErrorLog.read(context).size } }

    val tabs = remember {
        buildList {
            add(Triple(MoreItem.SETTINGS, OwnTVIcon.SETTINGS, R.string.common_nav_settings))
            add(Triple(MoreItem.FAVORITES, OwnTVIcon.FAVORITE, R.string.content_category_favorites))
            add(Triple(MoreItem.HISTORY, OwnTVIcon.HISTORY, R.string.content_category_history))
            add(Triple(MoreItem.BACKUP, OwnTVIcon.DOWNLOADS, R.string.settings_backup_restore))
            add(Triple(MoreItem.LOCAL_SYNC, OwnTVIcon.PHONE, R.string.local_sync_title))
            add(Triple(MoreItem.ERROR_LOG, OwnTVIcon.WARNING, R.string.settings_playback_error_log))
            if (BuildConfig.DEV_TOOLS) add(Triple(MoreItem.DEVELOPER, OwnTVIcon.GEAR, R.string.common_nav_settings))
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 64.mpx, vertical = 14.mpx)
            .onFocusChanged { if (it.hasFocus) onChildFocused() },
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.mpx).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.mpx),
            contentPadding = PaddingValues(end = 24.mpx),
        ) {
            items(tabs, key = { it.first.name }) { (item, icon, labelRes) ->
                val isSelected = selected == item
                val label = if (item == MoreItem.DEVELOPER) "Developer" else stringResource(labelRes)
                MoreOutlinedTab(
                    text = if (item == MoreItem.ERROR_LOG && logCount > 0) "$label ($logCount)" else label,
                    icon = icon,
                    active = isSelected,
                    onClick = { choose(item) },
                    modifier = Modifier.focusRequester(itemFocus.getValue(item)),
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .onFocusChanged { pageFocused = it.hasFocus },
        ) {
            val setEntry: (() -> Boolean) -> Unit = { pageEntry = it }
            when (selected) {
                MoreItem.SETTINGS -> SettingsPage(
                    entry = pageTarget, pinned = pinned.size,
                    onOpenGroup = { onOpenSettings(it, false) },
                    onSearch = { onOpenSettings(null, true) },
                )
                MoreItem.FAVORITES -> FavouritesPage(
                    vm = vm, setEntry = setEntry,
                    onPlayChannel = onPlayChannel, onPlayMovie = { onPlayMovie(it, 0L) }, onOpenSeries = onOpenSeries,
                    onPlayRadio = onPlayRadio,
                )
                MoreItem.HISTORY -> HistoryPage(
                    vm = vm, setEntry = setEntry,
                    onClearHistory = { settingsVm.clearWatchHistory(it) },
                    onPlayChannel = onPlayChannel, onPlayMovie = onPlayMovie, onPlayEpisode = onPlayEpisode, onOpenSeries = onOpenSeries,
                )
                MoreItem.BACKUP -> BackupScreen(entry = pageTarget, modifier = Modifier.fillMaxSize())
                MoreItem.LOCAL_SYNC -> LocalSyncScreen(entry = pageTarget, modifier = Modifier.fillMaxSize())
                MoreItem.ERROR_LOG -> ErrorLogPage(setEntry = setEntry, onCountChanged = { logVersion++ })
                MoreItem.DEVELOPER -> Box(Modifier.focusRequester(pageTarget).focusGroup()) { DeveloperScreen(onBack = backToTabs) }
            }
        }
    }

    val pinItem = askPinFor
    val pin = pinLock.pin
    if (pinItem != null && pin != null) {
        PinPrompt(
            pin = pin,
            door = tv.own.owntv.core.categorylock.PinDoor.SETTINGS,
            onUnlock = { pinPagesUnlocked = true; askPinFor = null; chosen = pinItem; pageEntry = null },
            onDismiss = { askPinFor = null },
        )
    }
}


@Composable
private fun MoreOutlinedTab(
    text: String,
    icon: OwnTVIcon,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val shape = RoundedCornerShape(14.mpx)
    StageSurface(
        onClick = onClick,
        radius = 14.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier
            .background(if (active) accent.copy(alpha = 0.22f) else Color(0xCC141923), shape)
            .border(
                1.2.mpx,
                if (active) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f),
                shape,
            ),
        modifier = modifier.height(46.mpx),
        contentAlignment = Alignment.Center,
    ) { focused ->
        val fg = when {
            focused -> StageColors.FxText
            active -> accent
            else -> StageColors.Text
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.mpx),
            horizontalArrangement = Arrangement.spacedBy(8.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OwnTVIcon(icon, fg, Modifier.size(18.mpx))
            Text(
                text = text,
                style = stageText(17, 700),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
