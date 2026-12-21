package app.done.dynamic.features.shell.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import app.done.dynamic.core.nav.MainSection
import app.done.dynamic.core.settings.SettingsRepository.NavLength
import app.done.dynamic.core.settings.SettingsRepository.NavSize
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.components.trapAllFocusExit
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

enum class RailState {
    HIDDEN,
    CAPSULE,
    OPEN,
    PINNED,
}

enum class ShellExtraTab {
    MY_LIST,
    RADIO,
}

data class NowPlayingRail(
    val logoUrl: String?,
    val audioMode: Boolean,
    val playing: Boolean,
)

fun railDockedReserve(size: NavSize) = 0.dp

val StageContentTop = 18.mpx

@Composable
fun StageRail(
    state: RailState,
    size: NavSize,
    length: NavLength,
    selected: MainSection,
    visibleSections: Set<MainSection>,
    onSelect: (MainSection) -> Unit,
    count: (MainSection) -> Int?,
    detail: @Composable (MainSection) -> String?,
    profileName: String,
    profileLine: String,
    onSwitchProfile: () -> Unit,
    onPickAvatar: () -> Unit,
    modifier: Modifier = Modifier,
    avatarId: Int = -1,
    avatarPath: String = "",
    selectedItemFocusRequester: FocusRequester,
    contentFocusRequester: FocusRequester,
    enterContent: (() -> Boolean)? = null,
    onFocused: () -> Unit,
    nowPlaying: NowPlayingRail?,
    onNowPlaying: () -> Unit,
    extraTab: ShellExtraTab? = null,
    hasRadio: Boolean = false,
    onSelectExtraTab: (ShellExtraTab) -> Unit = {},
    onOpenSettingsDirect: (() -> Unit)? = null,
    preferEntryHookOnDown: Boolean = false,
    onOpenHub: (() -> Unit)? = null,
    onOpenSideMenu: (() -> Unit)? = null,
    libraryMode: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val accent = stageAccent.accent
    val onAccent = stageAccent.onAccent

    val libraryTabs = remember(visibleSections) {
        listOf(MainSection.HOME, MainSection.MOVIES, MainSection.SERIES)
            .filter { it == MainSection.HOME || it in visibleSections }
    }
    val menuRequester = remember { FocusRequester() }
    val sectionRequesters = remember { MainSection.entries.associateWith { FocusRequester() } }
    val activeRequester = when {
        libraryMode && selected in libraryTabs -> sectionRequesters.getValue(selected)
        else -> menuRequester
    }

    // Overlaid transparent header sits in a sibling Box layer above HOME/MOVIES/SERIES, so
    // spatial Down cannot cross layers — always hand focus explicitly via enterContent (vodEntry/homeEntry).
    val useSpatialDown = false

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.mpx)
            .padding(start = 36.mpx, end = 12.mpx)
            .onFocusChanged { if (it.hasFocus) onFocused() }
            .onPreviewKeyEvent { e ->
                if (!useSpatialDown && e.key == Key.DirectionDown && e.type == KeyEventType.KeyDown) {
                    scope.launch {
                        withFrameNanos { }
                        val entered = runCatching { enterContent?.invoke() == true }.getOrDefault(false)
                        if (!entered) {
                            runCatching { contentFocusRequester.requestFocus() }
                        }
                    }
                    true
                } else false
            }
            .focusRequester(selectedItemFocusRequester)
            .focusProperties {
                onEnter = {
                    if (requestedFocusDirection != FocusDirection.Left &&
                        requestedFocusDirection != FocusDirection.Right
                    ) {
                        runCatching { activeRequester.requestFocus() }
                    }
                }
            }
            .focusGroup(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.mpx),
    ) {
        val openMenu = onOpenSideMenu ?: onOpenHub ?: {}
        StageSurface(
            onClick = openMenu,
            radius = 12.mpx,
            focusStyle = StageFocus.FX,
            idle = Modifier,
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.mpx)
                .focusRequester(menuRequester),
        ) { focused ->
            OwnTVIcon(
                icon = OwnTVIcon.MENU,
                tint = if (focused) accent else Color.White,
                modifier = Modifier.size(26.mpx),
            )
        }

        if (libraryMode && extraTab == null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                libraryTabs.forEach { section ->
                    val active = section == selected
                    val label = stringResource(section.labelRes)
                    StageSurface(
                        onClick = { onSelect(section) },
                        radius = 10.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier,
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.focusRequester(sectionRequesters.getValue(section)),
                    ) { focused ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.mpx),
                            modifier = Modifier.padding(horizontal = 10.mpx, vertical = 6.mpx),
                        ) {
                            Text(
                                text = label,
                                style = stageText(21, if (active || focused) 800 else 500),
                                color = when {
                                    focused -> accent
                                    active -> Color.White
                                    else -> StageColors.Muted
                                },
                                maxLines = 1,
                            )
                            Box(
                                Modifier
                                    .size(5.mpx)
                                    .background(
                                        if (active) (if (focused) accent else Color.White) else Color.Transparent,
                                        CircleShape,
                                    ),
                            )
                        }
                    }
                }
            }
        } else {
            val title = when {
                extraTab == ShellExtraTab.RADIO -> "Radio"
                extraTab == ShellExtraTab.MY_LIST -> "Mi lista"
                selected == MainSection.LIVE_TV -> "Emisiones en directo"
                selected == MainSection.EPG -> "Guía TV"
                selected == MainSection.SEARCH -> "Buscar"
                selected == MainSection.MORE || selected == MainSection.SETTINGS -> "Configuración"
                else -> stringResource(selected.labelRes)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.mpx),
            ) {
                Text(
                    text = title,
                    style = stageText(28, 800),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.size(8.mpx).background(accent, CircleShape))
            }
        }

        Spacer(Modifier.weight(1f))

        if (nowPlaying != null) {
            StageSurface(
                onClick = onNowPlaying,
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(44.mpx),
            ) { focused ->
                OwnTVIcon(
                    icon = if (nowPlaying.audioMode) OwnTVIcon.EQ else OwnTVIcon.PLAY,
                    tint = if (focused) Color.White else accent,
                    modifier = Modifier.size(22.mpx),
                )
            }
        }
    }
}

private data class SideSettingsMenuEntry(
    val groupOrdinal: Int,
    val icon: OwnTVIcon,
    val titleRes: Int,
    val advancedOnly: Boolean = false,
)

private val SideSettingsEntries = listOf(
    SideSettingsMenuEntry(SettingsGroup.SOURCES.ordinal, OwnTVIcon.LIST, app.done.dynamic.R.string.settings_group_sources),
    SideSettingsMenuEntry(SettingsGroup.APPEARANCE.ordinal, OwnTVIcon.PALETTE, app.done.dynamic.R.string.settings_group_appearance),
    SideSettingsMenuEntry(SettingsGroup.LAYOUT.ordinal, OwnTVIcon.GRID, app.done.dynamic.R.string.settings_group_layout),
    SideSettingsMenuEntry(SettingsGroup.CONTENT.ordinal, OwnTVIcon.MOVIES, app.done.dynamic.R.string.settings_group_content_metadata),
    SideSettingsMenuEntry(SettingsGroup.PLAYER.ordinal, OwnTVIcon.PLAY_CIRCLE, app.done.dynamic.R.string.settings_vp_cat_player),
    SideSettingsMenuEntry(SettingsGroup.PICTURE.ordinal, OwnTVIcon.EXPAND, app.done.dynamic.R.string.settings_vp_cat_picture, advancedOnly = true),
    SideSettingsMenuEntry(SettingsGroup.SOUND.ordinal, OwnTVIcon.HEADPHONES, app.done.dynamic.R.string.settings_group_sound_subtitles),
    SideSettingsMenuEntry(SettingsGroup.LIVE.ordinal, OwnTVIcon.LIVE_TV, app.done.dynamic.R.string.settings_live_tv),
    SideSettingsMenuEntry(SettingsGroup.APP.ordinal, OwnTVIcon.INFO, app.done.dynamic.R.string.settings_group_app),
)

@Composable
internal fun DOneSideMenuDrawer(
    selected: MainSection,
    extraTab: ShellExtraTab?,
    visibleSections: Set<MainSection>,
    hasRadio: Boolean,
    onOpenHub: () -> Unit,
    onSelectSection: (MainSection) -> Unit,
    onSelectExtraTab: (ShellExtraTab) -> Unit,
    onOpenSettingsGroup: (group: Int?, search: Boolean) -> Unit,
    onExitApp: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    startInSettings: Boolean = false,
    settingsOnly: Boolean = false,
    activeSettingsGroup: Int? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember(context) { app.done.dynamic.player.PlaybackUiPrefs.init(context) }
    val advancedMode by app.done.dynamic.player.PlaybackUiPrefs.advancedSettingsMode.collectAsStateWithLifecycle()

    var inSettingsSubmenu by remember(startInSettings, settingsOnly) { mutableStateOf(startInSettings || settingsOnly) }
    var returnToConfigItem by remember { mutableStateOf(false) }

    val firstFocus = remember { FocusRequester() }
    val configItemFocus = remember { FocusRequester() }
    val settingsFirstFocus = remember { FocusRequester() }
    val settingsActiveFocus = remember { FocusRequester() }
    val accent = stageAccent.accent

    val visibleSettingsEntries = remember(advancedMode) {
        SideSettingsEntries.filter { !it.advancedOnly || advancedMode }
    }

    BackHandler {
        if (inSettingsSubmenu && !settingsOnly) {
            returnToConfigItem = true
            inSettingsSubmenu = false
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(inSettingsSubmenu) {
        withFrameNanos { }
        if (inSettingsSubmenu) {
            val hasActive = activeSettingsGroup != null &&
                visibleSettingsEntries.any { it.groupOrdinal == activeSettingsGroup }
            val landed = hasActive && runCatching { settingsActiveFocus.requestFocus() }.getOrDefault(false)
            if (!landed) {
                if (!runCatching { settingsFirstFocus.requestFocus() }.getOrDefault(false)) {
                    withFrameNanos { }
                    runCatching { settingsFirstFocus.requestFocus() }
                }
            }
        } else if (returnToConfigItem) {
            returnToConfigItem = false
            if (!runCatching { configItemFocus.requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { firstFocus.requestFocus() }
            }
        } else {
            if (!runCatching { firstFocus.requestFocus() }.getOrDefault(false)) {
                withFrameNanos { }
                runCatching { firstFocus.requestFocus() }
            }
        }
    }

    val isLibrary = extraTab == null &&
        (selected == MainSection.HOME || selected == MainSection.MOVIES || selected == MainSection.SERIES)

    val drawerShape = RoundedCornerShape(20.mpx)
    Box(
        modifier = modifier
            .fillMaxSize()
            .trapAllFocusExit()
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) {
                    onDismiss()
                    true
                } else false
            },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.mpx, top = 18.mpx, bottom = 18.mpx)
                .width(340.mpx)
                .fillMaxHeight()
                .clip(drawerShape)
                .background(Color.Black, drawerShape)
                .border(1.mpx, Color.White.copy(alpha = 0.14f), drawerShape)
                .padding(horizontal = 22.mpx, vertical = 26.mpx)
                .focusGroup(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.mpx),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.mpx),
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(app.done.dynamic.R.drawable.d_one_play_mark),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent),
                    modifier = Modifier.size(30.mpx),
                )
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(app.done.dynamic.R.drawable.d_one_wordmark),
                    contentDescription = "ONE",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
                    modifier = Modifier.height(23.mpx),
                )
            }

            Spacer(Modifier.height(22.mpx))

            Text(
                text = if (inSettingsSubmenu) "CONFIGURACIÓN" else "MENÚ",
                style = stageText(13, 700),
                color = if (inSettingsSubmenu) accent else StageColors.Dim,
                modifier = Modifier.padding(horizontal = 12.mpx, vertical = 6.mpx),
            )

            Spacer(Modifier.height(6.mpx))

            if (inSettingsSubmenu) {
                if (!settingsOnly) {
                    SideMenuItem(
                        icon = OwnTVIcon.BACK,
                        label = "Volver al menú",
                        active = false,
                        onClick = {
                            returnToConfigItem = true
                            inSettingsSubmenu = false
                        },
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.mpx)
                            .height(1.mpx)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    itemsIndexed(visibleSettingsEntries, key = { _, e -> e.groupOrdinal }) { idx, entry ->
                        val isActiveGroup = activeSettingsGroup == entry.groupOrdinal
                        SideMenuItem(
                            icon = entry.icon,
                            label = stringResource(entry.titleRes),
                            active = isActiveGroup,
                            onClick = { onOpenSettingsGroup(entry.groupOrdinal, false) },
                            modifier = Modifier
                                .then(if (idx == 0) Modifier.focusRequester(settingsFirstFocus) else Modifier)
                                .then(if (isActiveGroup) Modifier.focusRequester(settingsActiveFocus) else Modifier),
                        )
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.mpx)
                        .height(1.mpx)
                        .background(Color.White.copy(alpha = 0.10f)),
                )

                SideMenuItem(
                    icon = OwnTVIcon.SEARCH,
                    label = stringResource(app.done.dynamic.R.string.common_search),
                    active = false,
                    onClick = { onOpenSettingsGroup(null, true) },
                )
                SideMenuItem(
                    icon = OwnTVIcon.SPARKLE,
                    label = if (advancedMode) "Modo: Avanzado" else "Modo: Estándar",
                    active = advancedMode,
                    onClick = {
                        val next = !advancedMode
                        app.done.dynamic.player.PlaybackUiPrefs.setAdvancedSettingsMode(context, next)
                        app.done.dynamic.features.diagnostics.UserActionTracker.record(
                            "CFG",
                            "USER_MODE=${if (next) "AVANZADO" else "ESTANDAR"}",
                        )
                    },
                )
            } else {
                var assignedFirst = false
                fun maybeFirst(): Modifier = if (!assignedFirst) {
                    assignedFirst = true
                    Modifier.focusRequester(firstFocus)
                } else Modifier

                SideMenuItem(
                    icon = OwnTVIcon.HOME,
                    label = "Inicio general",
                    active = false,
                    onClick = onOpenHub,
                    modifier = maybeFirst(),
                )
                if (MainSection.LIVE_TV in visibleSections) {
                    SideMenuItem(
                        icon = OwnTVIcon.LIVE_TV,
                        label = "Emisiones en directo",
                        active = extraTab == null && selected == MainSection.LIVE_TV,
                        onClick = { onSelectSection(MainSection.LIVE_TV) },
                        modifier = maybeFirst(),
                    )
                }
                SideMenuItem(
                    icon = OwnTVIcon.MOVIES,
                    label = "Biblioteca",
                    active = isLibrary,
                    onClick = { onSelectSection(MainSection.HOME) },
                    modifier = maybeFirst(),
                )
                if (MainSection.EPG in visibleSections) {
                    SideMenuItem(
                        icon = OwnTVIcon.EPG,
                        label = "Guía TV",
                        active = extraTab == null && selected == MainSection.EPG,
                        onClick = { onSelectSection(MainSection.EPG) },
                        modifier = maybeFirst(),
                    )
                }
                if (hasRadio) {
                    SideMenuItem(
                        icon = OwnTVIcon.HEADPHONES,
                        label = "Radio",
                        active = extraTab == ShellExtraTab.RADIO,
                        onClick = { onSelectExtraTab(ShellExtraTab.RADIO) },
                        modifier = maybeFirst(),
                    )
                }
                SideMenuItem(
                    icon = OwnTVIcon.FAVORITE,
                    label = "Mi lista",
                    active = extraTab == ShellExtraTab.MY_LIST,
                    onClick = { onSelectExtraTab(ShellExtraTab.MY_LIST) },
                    modifier = maybeFirst(),
                )
                SideMenuItem(
                    icon = OwnTVIcon.SEARCH,
                    label = "Buscar",
                    active = extraTab == null && selected == MainSection.SEARCH,
                    onClick = { onSelectSection(MainSection.SEARCH) },
                    modifier = maybeFirst(),
                )

                Spacer(Modifier.weight(1f))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.mpx)
                        .height(1.mpx)
                        .background(Color.White.copy(alpha = 0.10f)),
                )

                SideMenuItem(
                    icon = OwnTVIcon.SETTINGS,
                    label = "Configuración",
                    active = extraTab == null && (selected == MainSection.SETTINGS || selected == MainSection.MORE),
                    onClick = { inSettingsSubmenu = true },
                    modifier = Modifier.focusRequester(configItemFocus),
                )
                SideMenuItem(
                    icon = OwnTVIcon.POWER,
                    label = "Cerrar",
                    active = false,
                    onClick = { onDismiss(); onExitApp() },
                )
            }
        }
    }
}

@Composable
private fun SideMenuItem(
    icon: OwnTVIcon,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    StageSurface(
        onClick = onClick,
        radius = 14.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.mpx),
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.mpx, vertical = 12.mpx),
            horizontalArrangement = Arrangement.spacedBy(14.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OwnTVIcon(
                icon = icon,
                tint = when {
                    focused -> Color.White
                    active -> accent
                    else -> StageColors.Muted
                },
                modifier = Modifier.size(22.mpx),
            )
            Text(
                text = label,
                style = stageText(19, if (focused || active) 700 else 500),
                color = when {
                    focused -> Color.White
                    active -> accent
                    else -> Color.White.copy(alpha = 0.88f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun RailAvatar(initial: String, size: Int = 46, textSize: Int = 20, avatarId: Int = -1, imagePath: String = "") {
    val a = stageAccent
    Box(
        Modifier
            .size(size.mpx)
            .clip(CircleShape)
            .background(a.accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(initial, style = stageText(textSize, 800), color = a.onAccent, maxLines = 1)
    }
}
