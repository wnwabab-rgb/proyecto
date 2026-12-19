package tv.own.owntv.features.shell.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import tv.own.owntv.core.nav.MainSection
import tv.own.owntv.core.settings.SettingsRepository.NavLength
import tv.own.owntv.core.settings.SettingsRepository.NavSize
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.trapAllFocusExit
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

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
                focusStyle = StageFocus.FILLED,
                idle = Modifier,
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(44.mpx),
            ) { focused ->
                OwnTVIcon(
                    icon = if (nowPlaying.audioMode) OwnTVIcon.EQ else OwnTVIcon.PLAY,
                    tint = if (focused) onAccent else accent,
                    modifier = Modifier.size(22.mpx),
                )
            }
        }
    }
}

@Composable
internal fun DOneSideMenuDrawer(
    selected: MainSection,
    extraTab: ShellExtraTab?,
    visibleSections: Set<MainSection>,
    hasRadio: Boolean,
    onOpenHub: () -> Unit,
    onSelectSection: (MainSection) -> Unit,
    onSelectExtraTab: (ShellExtraTab) -> Unit,
    onOpenSettings: () -> Unit,
    onExitApp: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocus = remember { FocusRequester() }
    val accent = stageAccent.accent

    BackHandler(onBack = onDismiss)

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }

    val isLibrary = extraTab == null &&
        (selected == MainSection.HOME || selected == MainSection.MOVIES || selected == MainSection.SERIES)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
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
                .width(340.mpx)
                .fillMaxHeight()
                .background(Color.Black)
                .padding(horizontal = 24.mpx, vertical = 34.mpx)
                .focusGroup(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.mpx),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.mpx),
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(tv.own.owntv.R.drawable.d_one_play_mark),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent),
                    modifier = Modifier.size(30.mpx),
                )
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(tv.own.owntv.R.drawable.d_one_wordmark),
                    contentDescription = "ONE",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
                    modifier = Modifier.height(23.mpx),
                )
            }

            Spacer(Modifier.height(26.mpx))

            Text(
                text = "MENÚ",
                style = stageText(13, 700),
                color = StageColors.Dim,
                modifier = Modifier.padding(horizontal = 12.mpx, vertical = 6.mpx),
            )

            Spacer(Modifier.height(6.mpx))

            var assignedFirst = false
            fun maybeFirst(): Modifier = if (!assignedFirst) {
                assignedFirst = true
                Modifier.focusRequester(firstFocus)
            } else Modifier

            SideMenuItem(
                icon = OwnTVIcon.HOME,
                label = "Inicio general",
                active = false,
                onClick = { onDismiss(); onOpenHub() },
                modifier = maybeFirst(),
            )
            if (MainSection.LIVE_TV in visibleSections) {
                SideMenuItem(
                    icon = OwnTVIcon.LIVE_TV,
                    label = "Emisiones en directo",
                    active = extraTab == null && selected == MainSection.LIVE_TV,
                    onClick = { onDismiss(); onSelectSection(MainSection.LIVE_TV) },
                    modifier = maybeFirst(),
                )
            }
            SideMenuItem(
                icon = OwnTVIcon.MOVIES,
                label = "Biblioteca",
                active = isLibrary,
                onClick = { onDismiss(); onSelectSection(MainSection.HOME) },
                modifier = maybeFirst(),
            )
            if (MainSection.EPG in visibleSections) {
                SideMenuItem(
                    icon = OwnTVIcon.EPG,
                    label = "Guía TV",
                    active = extraTab == null && selected == MainSection.EPG,
                    onClick = { onDismiss(); onSelectSection(MainSection.EPG) },
                    modifier = maybeFirst(),
                )
            }
            if (hasRadio) {
                SideMenuItem(
                    icon = OwnTVIcon.HEADPHONES,
                    label = "Radio",
                    active = extraTab == ShellExtraTab.RADIO,
                    onClick = { onDismiss(); onSelectExtraTab(ShellExtraTab.RADIO) },
                    modifier = maybeFirst(),
                )
            }
            SideMenuItem(
                icon = OwnTVIcon.FAVORITE,
                label = "Mi lista",
                active = extraTab == ShellExtraTab.MY_LIST,
                onClick = { onDismiss(); onSelectExtraTab(ShellExtraTab.MY_LIST) },
                modifier = maybeFirst(),
            )
            SideMenuItem(
                icon = OwnTVIcon.SEARCH,
                label = "Buscar",
                active = extraTab == null && selected == MainSection.SEARCH,
                onClick = { onDismiss(); onSelectSection(MainSection.SEARCH) },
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
                onClick = { onDismiss(); onOpenSettings() },
            )
            SideMenuItem(
                icon = OwnTVIcon.POWER,
                label = "Cerrar",
                active = false,
                onClick = { onDismiss(); onExitApp() },
            )
        }
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 340.mpx)
                .width(1.mpx)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.12f)),
        )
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
    val onAccent = stageAccent.onAccent
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FILLED,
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
                    focused -> onAccent
                    active -> accent
                    else -> StageColors.Muted
                },
                modifier = Modifier.size(22.mpx),
            )
            Text(
                text = label,
                style = stageText(19, if (focused || active) 700 else 500),
                color = when {
                    focused -> onAccent
                    active -> accent
                    else -> Color.White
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
