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
)

private val TopNavSecondary = listOf(
    MainSection.SPORTS,
    MainSection.DOWNLOADS,
)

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
) {
    val scope = rememberCoroutineScope()
    var hasFocus by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    val advancedMode by tv.own.owntv.player.PlaybackUiPrefs.advancedSettingsMode.collectAsStateWithLifecycle()
    val primaryItems = TopNavPrimary.filter { it in visibleSections }
    val secondaryItems = if (advancedMode) TopNavSecondary.filter { it in visibleSections } else emptyList()
    val focusSection = when {
        extraTab != null -> null
        selected == MainSection.SETTINGS || selected == MainSection.MORE -> MainSection.SETTINGS
        selected == MainSection.SEARCH || selected in visibleSections -> selected
        else -> primaryItems.firstOrNull() ?: MainSection.HOME
    }
    val icon = rememberAppliedIcon()

    val railScroll = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // At 100% UI zoom on 1080p TVs, keep pills compact enough so clock & weather never clip on the right
        // and focused pills have clean vertical room inside the top bar.
        val compactBar = maxWidth < 1480.mpx
        val pillH = if (compactBar) 44.mpx else 48.mpx
        val pillFont = if (compactBar) 16 else 17
        val pillIcon = if (compactBar) 18.mpx else 20.mpx
        val pillPadH = if (compactBar) 10.mpx else 12.mpx
        val iconOnlyPadH = if (compactBar) 9.mpx else 11.mpx
        val useSpatialDown = extraTab == null && (selected == MainSection.MOVIES || selected == MainSection.SERIES || selected == MainSection.EPG)
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(if (compactBar) 54.mpx else 58.mpx)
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
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactBar) 6.mpx else 10.mpx),
        ) {
          Row(
              modifier = Modifier.weight(1f).horizontalScroll(railScroll),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(if (compactBar) 4.mpx else 7.mpx),
          ) {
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
                    modifier = if (section == focusSection) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
                )
            }

            // Dedicated Mi Lista tab (Favorites for TV, Movies and Series)
            TopNavPill(
                icon = OwnTVIcon.FAVORITE,
                label = "Mi Lista",
                active = extraTab == ShellExtraTab.MY_LIST,
                onClick = { onSelectExtraTab(ShellExtraTab.MY_LIST) },
                pillHeight = pillH,
                fontSize = pillFont,
                iconSize = pillIcon,
                padH = pillPadH,
                modifier = if (extraTab == ShellExtraTab.MY_LIST) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
            )

            // Dedicated Radio tab (automatically visible when M3U contains radio stations)
            if (hasRadio) {
                TopNavPill(
                    icon = OwnTVIcon.HEADPHONES,
                    label = "Radio",
                    active = extraTab == ShellExtraTab.RADIO,
                    onClick = { onSelectExtraTab(ShellExtraTab.RADIO) },
                    pillHeight = pillH,
                    fontSize = pillFont,
                    iconSize = pillIcon,
                    padH = pillPadH,
                    modifier = if (extraTab == ShellExtraTab.RADIO) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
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
                    modifier = if (section == focusSection) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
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
                modifier = if (focusSection == MainSection.SEARCH) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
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
                modifier = if (focusSection == MainSection.SETTINGS) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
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
                onClick = { showProfileMenu = true },
                onLongClick = onPickAvatar,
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

    if (showProfileMenu) {
        ProfileHeaderMenu(
            profileName = profileName,
            onEditAvatar = { showProfileMenu = false; onPickAvatar() },
            onSwitchProfile = { showProfileMenu = false; onSwitchProfile() },
            onDismiss = { showProfileMenu = false },
        )
    }
}

@Composable
private fun ProfileHeaderMenu(
    profileName: String,
    onEditAvatar: () -> Unit,
    onSwitchProfile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    BackHandler { onDismiss() }
    OwnTVPopup(onDismissRequest = onDismiss, stageLayout = true) {
        Box(
            Modifier.fillMaxSize().background(StageColors.Scrim).padding(top = 80.mpx, end = 48.mpx),
            contentAlignment = Alignment.TopEnd,
        ) {
            StageMenu(Modifier.width(440.mpx).trapAllFocusExit().focusGroup()) {
                StageMenuHeader(title = profileName, subtitle = null)
                StageMenuItem(
                    text = "Editar foto de perfil",
                    icon = OwnTVIcon.IMAGE,
                    onClick = onEditAvatar,
                    modifier = Modifier.focusRequester(firstFocus),
                )
                StageMenuItem(
                    text = "Cambiar o gestionar perfil",
                    icon = OwnTVIcon.PERSON,
                    onClick = onSwitchProfile,
                )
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
