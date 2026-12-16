package tv.own.owntv.features.shell.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import tv.own.owntv.core.nav.MainSection
import tv.own.owntv.core.settings.SettingsRepository.NavLength
import tv.own.owntv.core.settings.SettingsRepository.NavSize
import tv.own.owntv.ui.components.BrandMark
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.OwnTVPopup
import tv.own.owntv.ui.components.rememberAppliedIcon
import tv.own.owntv.ui.components.trapAllFocusExit
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageMenu
import tv.own.owntv.ui.stage.StageMenuHeader
import tv.own.owntv.ui.stage.StageMenuItem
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

data class NowPlayingRail(val logoUrl: String?, val audioMode: Boolean, val playing: Boolean)

private val TopNavPrimary = listOf(
    MainSection.HOME,
    MainSection.LIVE_TV,
    MainSection.EPG,
    MainSection.MOVIES,
    MainSection.SERIES,
    MainSection.SPORTS,
)

private val TopNavSecondary = emptyList<MainSection>()

/** Top floating navigation bar uses zero horizontal side reserve so every screen gets full widescreen width. */
fun railDockedReserve(size: NavSize) = 0.dp

/** Compact top offset for sub-screens when OwnTVShell already offsets below the floating top bar. */
val StageContentTop = 18.mpx

/**
 * Modern Floating Top Navigation Bar:
 * Brand · Inicio · TV · Guía · Películas · Series · Mi Lista · Radio (if present) · Buscar · Ajustes · Avatar.
 */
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
    libraryMode: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var hasFocus by remember { mutableStateOf(false) }
    val advancedMode by tv.own.owntv.player.PlaybackUiPrefs.advancedSettingsMode.collectAsStateWithLifecycle()
    val librarySections = listOf(MainSection.HOME, MainSection.MOVIES, MainSection.SERIES)
    val liveSections = listOf(MainSection.LIVE_TV, MainSection.EPG, MainSection.SPORTS)
    val primaryItems = if (onOpenHub != null) {
        if (libraryMode) librarySections.filter { it == MainSection.HOME || it in visibleSections }
        else liveSections.filter { it in visibleSections }
    } else {
        TopNavPrimary.filter { it in visibleSections }
    }
    val secondaryItems = if (onOpenHub == null && advancedMode) TopNavSecondary.filter { it in visibleSections } else emptyList()
    val focusSection = when {
        extraTab != null -> null
        selected == MainSection.SETTINGS || selected == MainSection.MORE -> MainSection.SETTINGS
        selected == MainSection.SEARCH -> MainSection.SEARCH
        selected in primaryItems -> selected
        else -> primaryItems.firstOrNull()
    }
    val icon = rememberAppliedIcon()

    val railScroll = rememberScrollState()
    val menuRequester = remember { FocusRequester() }
    val sectionRequesters = remember { MainSection.entries.associateWith { FocusRequester() } }
    val myListRequester = remember { FocusRequester() }
    val radioRequester = remember { FocusRequester() }
    val activePillRequester: FocusRequester = when {
        extraTab == ShellExtraTab.MY_LIST -> myListRequester
        extraTab == ShellExtraTab.RADIO && hasRadio -> radioRequester
        focusSection != null -> sectionRequesters.getValue(focusSection)
        onOpenHub != null -> menuRequester
        else -> sectionRequesters.getValue(MainSection.HOME)
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Generous, legible top navigation pills using the ample center room on 1080p TVs without clipping the clock.
        val compactBar = maxWidth < 1180.mpx
        val pillH = if (compactBar) 46.mpx else 54.mpx
        val pillFont = if (compactBar) 16 else 19
        val pillIcon = if (compactBar) 19.mpx else 22.mpx
        val pillPadH = if (compactBar) 11.mpx else 15.mpx
        val iconOnlyPadH = if (compactBar) 10.mpx else 13.mpx
        val useSpatialDown = !preferEntryHookOnDown && extraTab == null && (selected == MainSection.MOVIES || selected == MainSection.SERIES || selected == MainSection.EPG)
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(if (compactBar) 56.mpx else 66.mpx)
                .padding(horizontal = 4.mpx, vertical = 4.mpx)
                .onFocusChanged {
                    hasFocus = it.hasFocus
                    if (it.hasFocus) onFocused()
                }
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
                            runCatching { activePillRequester.requestFocus() }
                        }
                    }
                }
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactBar) 6.mpx else 10.mpx),
        ) {
          Row(
              modifier = Modifier
                  .weight(1f)
                  .horizontalScroll(railScroll)
                  .padding(start = 26.mpx, end = 14.mpx),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (compactBar) 4.mpx else 7.mpx),
          ) {
            if (onOpenHub != null) {
                TopNavPill(
                    icon = OwnTVIcon.GRID,
                    label = "Menú",
                    active = false,
                    onClick = onOpenHub,
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = pillPadH,
                    modifier = Modifier.focusRequester(menuRequester),
                )
            }

            primaryItems.forEach { section ->
                val active = extraTab == null && section == selected
                val compactLabel = when (section) {
                    MainSection.LIVE_TV -> "TV"
                    MainSection.EPG -> "Guía"
                    else -> stringResource(section.labelRes)
                }
                TopNavPill(
                    icon = section.stageIcon,
                    label = compactLabel,
                    active = active,
                    onClick = { onSelect(section) },
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = pillPadH,
                    modifier = Modifier.focusRequester(sectionRequesters.getValue(section)),
                )
            }

            // Mi Lista now lives in the main Hub (it includes Live TV, Movies & Series); show pill
            // in the header only when Mi Lista itself is active or in legacy non-Hub mode.
            if (onOpenHub == null || extraTab == ShellExtraTab.MY_LIST) {
                TopNavPill(
                    icon = OwnTVIcon.FAVORITE,
                    label = "Mi Lista",
                    active = extraTab == ShellExtraTab.MY_LIST,
                    onClick = { onSelectExtraTab(ShellExtraTab.MY_LIST) },
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = pillPadH,
                    modifier = Modifier.focusRequester(myListRequester),
                )
            }

            // Live/Other mode: show Radio (if present) + quick "Biblioteca" jump pill
            if (hasRadio && (onOpenHub == null || !libraryMode)) {
                TopNavPill(
                    icon = OwnTVIcon.HEADPHONES,
                    label = "Radio",
                    active = extraTab == ShellExtraTab.RADIO,
                    onClick = { onSelectExtraTab(ShellExtraTab.RADIO) },
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = pillPadH,
                    modifier = Modifier.focusRequester(radioRequester),
                )
            }

            if (onOpenHub != null && !libraryMode) {
                TopNavPill(
                    icon = OwnTVIcon.MOVIES,
                    label = "Biblioteca",
                    active = false,
                    onClick = { onSelect(MainSection.HOME) },
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = pillPadH,
                    modifier = Modifier.focusRequester(sectionRequesters.getValue(MainSection.HOME)),
                )
            }

            secondaryItems.forEach { section ->
                val active = extraTab == null && section == selected
                TopNavPill(
                    icon = section.stageIcon,
                    label = if (compactBar) null else stringResource(section.labelRes),
                    active = active,
                    onClick = { onSelect(section) },
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = if (compactBar) iconOnlyPadH else pillPadH,
                    modifier = Modifier.focusRequester(sectionRequesters.getValue(section)),
                )
            }

          }

          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (compactBar) 4.mpx else 7.mpx),
          ) {
            // Compact Search icon
            TopNavPill(
                icon = OwnTVIcon.SEARCH,
                label = null,
                active = extraTab == null && selected == MainSection.SEARCH,
                onClick = { onSelect(MainSection.SEARCH) },
                pillHeight = pillH,
                fontSize = pillFont,
                iconSize = pillIcon,
                padH = iconOnlyPadH,
                modifier = Modifier.focusRequester(sectionRequesters.getValue(MainSection.SEARCH)),
            )

            // Direct Settings gear icon (skips legacy More sidebar!)
            TopNavPill(
                icon = OwnTVIcon.SETTINGS,
                label = null,
                active = extraTab == null && (selected == MainSection.SETTINGS || selected == MainSection.MORE),
                onClick = { onOpenSettingsDirect?.invoke() ?: onSelect(MainSection.SETTINGS) },
                pillHeight = pillH,
                fontSize = pillFont,
                iconSize = pillIcon,
                padH = iconOnlyPadH,
                modifier = Modifier.focusRequester(sectionRequesters.getValue(MainSection.SETTINGS)),
            )

            if (nowPlaying != null) {
                Box(
                    Modifier
                        .padding(horizontal = 3.mpx)
                        .width(1.mpx)
                        .height(30.mpx)
                        .background(Color.White.copy(alpha = 0.14f)),
                )
                TopNavPill(
                    icon = if (nowPlaying.audioMode) OwnTVIcon.EQ else OwnTVIcon.PLAY,
                    label = null,
                    active = true,
                    onClick = onNowPlaying,
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = iconOnlyPadH,
                )
            }

            Box(
                Modifier
                    .padding(horizontal = 3.mpx)
                    .width(1.mpx)
                    .height(30.mpx)
                    .background(Color.White.copy(alpha = 0.14f)),
            )

            val initial = profileName.trim().take(1).uppercase().ifEmpty { "?" }
            StageSurface(
                onClick = onSwitchProfile,
                radius = pillH / 2f,
                modifier = Modifier.padding(2.mpx).size(pillH),
                focusStyle = StageFocus.FILLED,
                contentAlignment = Alignment.Center,
            ) {
                RailAvatar(initial, size = if (compactBar) 38 else 46, textSize = if (compactBar) 17 else 20, avatarId = avatarId, imagePath = avatarPath)
            }
          }
        }
    }

}

@Composable
private fun TopNavPill(
    icon: OwnTVIcon,
    label: String?,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pillHeight: androidx.compose.ui.unit.Dp = 54.mpx,
    fontSize: Int = 20,
    iconSize: androidx.compose.ui.unit.Dp = 24.mpx,
    padH: androidx.compose.ui.unit.Dp = 14.mpx,
) {
    val a = stageAccent
    val r = pillHeight / 2f
    StageSurface(
        onClick = onClick,
        radius = r,
        modifier = modifier.height(pillHeight),
        idle = if (active) {
            Modifier
                .background(a.accent.copy(alpha = 0.22f), RoundedCornerShape(r))
                .border(1.2.mpx, a.accent.copy(alpha = 0.55f), RoundedCornerShape(r))
        } else {
            Modifier
                .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(r))
                .border(1.mpx, Color.White.copy(alpha = 0.10f), RoundedCornerShape(r))
        },
        contentAlignment = Alignment.Center,
    ) { focused ->
        val tint = when {
            focused -> a.onAccent
            active -> a.accent
            else -> StageColors.NavText
        }
        Row(
            modifier = Modifier.padding(horizontal = padH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.mpx),
        ) {
            OwnTVIcon(icon, tint, Modifier.size(iconSize))
            if (label != null) {
                Text(
                    label,
                    style = stageText(fontSize, if (active || focused) 800 else 600),
                    color = if (focused) a.onAccent else if (active) a.accent else StageColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val MainSection.stageIcon: OwnTVIcon
    get() = when (this) {
        MainSection.SEARCH -> OwnTVIcon.SEARCH
        MainSection.HOME -> OwnTVIcon.HOME
        MainSection.LIVE_TV -> OwnTVIcon.LIVE_TV
        MainSection.EPG -> OwnTVIcon.EPG
        MainSection.SPORTS -> OwnTVIcon.SPORTS
        MainSection.MOVIES -> OwnTVIcon.MOVIES
        MainSection.SERIES -> OwnTVIcon.SERIES
        MainSection.DOWNLOADS -> OwnTVIcon.DOWNLOADS
        MainSection.MORE, MainSection.SETTINGS -> OwnTVIcon.SETTINGS
    }

@Composable
internal fun RailAvatar(initial: String, size: Int = 46, textSize: Int = 20, avatarId: Int = -1, imagePath: String = "") {
    if (avatarId != -1 || imagePath.isNotBlank()) {
        tv.own.owntv.ui.components.OwnTVAvatar(avatarId = avatarId, imagePath = imagePath, modifier = Modifier.size(size.mpx).clip(CircleShape))
        return
    }
    Box(
        Modifier
            .size(size.mpx)
            .background(Brush.linearGradient(listOf(Color(0xFFFFB35C), Color(0xFFFF5F7A))), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initial, style = stageText(textSize, 800), color = Color(0xFF2A0D12), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
