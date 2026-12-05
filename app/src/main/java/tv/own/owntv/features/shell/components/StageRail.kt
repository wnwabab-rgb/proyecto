package tv.own.owntv.features.shell.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

data class NowPlayingRail(val logoUrl: String?, val audioMode: Boolean, val playing: Boolean)

private val TopNavOrder = listOf(
    MainSection.HOME,
    MainSection.LIVE_TV,
    MainSection.EPG,
    MainSection.MOVIES,
    MainSection.SERIES,
    MainSection.SPORTS,
    MainSection.DOWNLOADS,
    MainSection.SEARCH,
)

/** Top floating navigation bar uses zero horizontal side reserve so every screen gets full widescreen width. */
fun railDockedReserve(size: NavSize) = 0.dp

/** Compact top offset for sub-screens when OwnTVShell already offsets below the floating top bar. */
val StageContentTop = 18.mpx

/**
 * Modern Floating Top Navigation Bar (streaming-platform style):
 * replaces the old left sidebar with a clean translucent top pill bar containing Brand, primary
 * sections, Now Playing chip (when active) and a clickable Profile Avatar (opens Edit Avatar / Switch Profile).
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
) {
    val scope = rememberCoroutineScope()
    var hasFocus by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    val focusSection = when {
        selected == MainSection.SETTINGS || selected == MainSection.MORE -> MainSection.MORE
        selected == MainSection.SEARCH || selected in visibleSections -> selected
        else -> TopNavOrder.firstOrNull { it in visibleSections } ?: MainSection.HOME
    }
    val items = TopNavOrder.filter { it == MainSection.SEARCH || it in visibleSections } + MainSection.MORE
    val icon = rememberAppliedIcon()

    Box(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 36.mpx, top = 16.mpx, end = 240.mpx)
                .height(60.mpx)
                .clip(RoundedCornerShape(30.mpx))
                .background(Color(0xD410131A))
                .border(1.mpx, Color.White.copy(alpha = 0.10f), RoundedCornerShape(30.mpx))
                .padding(horizontal = 12.mpx, vertical = 6.mpx)
                .onFocusChanged {
                    val entered = it.hasFocus && !hasFocus
                    hasFocus = it.hasFocus
                    if (it.hasFocus) onFocused()
                    if (entered) scope.launch { runCatching { selectedItemFocusRequester.requestFocus() } }
                }
                .focusProperties {
                    onExit = {
                        if (requestedFocusDirection == FocusDirection.Down) {
                            if (enterContent != null) {
                                cancelFocusChange()
                                scope.launch {
                                    withFrameNanos { }
                                    if (!enterContent()) runCatching { contentFocusRequester.requestFocus() }
                                }
                            } else if (runCatching { contentFocusRequester.requestFocus() }.getOrDefault(false)) {
                                cancelFocusChange()
                            }
                        }
                    }
                }
                .onKeyEvent { e ->
                    if (e.key == Key.DirectionDown && e.type == KeyEventType.KeyDown) {
                        scope.launch {
                            if (enterContent?.invoke() != true) runCatching { contentFocusRequester.requestFocus() }
                        }
                        true
                    } else false
                }
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.mpx),
        ) {
            BrandMark(icon, 36.mpx, Modifier.padding(start = 4.mpx, end = 6.mpx))

            items.forEach { section ->
                val isSearchOrMore = section == MainSection.SEARCH || section == MainSection.MORE
                val active = section == selected || (section == MainSection.MORE && selected == MainSection.SETTINGS)
                TopNavPill(
                    icon = section.stageIcon,
                    label = if (isSearchOrMore) null else stringResource(section.labelRes),
                    active = active,
                    onClick = { onSelect(section) },
                    modifier = if (section == focusSection) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
                )
            }

            if (nowPlaying != null) {
                Box(
                    Modifier
                        .padding(horizontal = 4.mpx)
                        .width(1.mpx)
                        .height(24.mpx)
                        .background(Color.White.copy(alpha = 0.14f)),
                )
                TopNavPill(
                    icon = if (nowPlaying.audioMode) OwnTVIcon.EQ else OwnTVIcon.PLAY,
                    label = null,
                    active = true,
                    onClick = onNowPlaying,
                )
            }

            Box(
                Modifier
                    .padding(horizontal = 4.mpx)
                    .width(1.mpx)
                    .height(24.mpx)
                    .background(Color.White.copy(alpha = 0.14f)),
            )

            // Clickable profile avatar in the header: opens quick Profile actions (Edit Avatar / Switch Profile)
            val initial = profileName.trim().take(1).uppercase().ifEmpty { "?" }
            StageSurface(
                onClick = { showProfileMenu = true },
                onLongClick = onPickAvatar,
                radius = 22.mpx,
                modifier = Modifier.size(44.mpx),
                focusStyle = StageFocus.POSTER,
                contentAlignment = Alignment.Center,
            ) {
                RailAvatar(initial, size = 40, textSize = 18, avatarId = avatarId, imagePath = avatarPath)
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
            Modifier.fillMaxSize().background(StageColors.Scrim).padding(top = 84.mpx, end = 48.mpx),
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
) {
    val a = stageAccent
    val r = 22.mpx
    StageSurface(
        onClick = onClick,
        radius = r,
        modifier = modifier.height(44.mpx),
        idle = if (active) Modifier.background(a.accent.copy(alpha = 0.18f), RoundedCornerShape(r)) else Modifier,
        contentAlignment = Alignment.Center,
    ) { focused ->
        val tint = when {
            focused -> a.onAccent
            active -> a.accent
            else -> StageColors.NavText
        }
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 16.mpx else 12.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.mpx),
        ) {
            OwnTVIcon(icon, tint, Modifier.size(20.mpx))
            if (label != null) {
                Text(
                    label,
                    style = stageText(18, if (active || focused) 700 else 600),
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
        MainSection.MORE, MainSection.SETTINGS -> OwnTVIcon.TILES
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
