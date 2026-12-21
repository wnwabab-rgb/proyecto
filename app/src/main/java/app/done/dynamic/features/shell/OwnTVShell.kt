package app.done.dynamic.features.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.done.dynamic.core.epg.displayLogoUrl
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.launcher.LauncherDeepLink
import app.done.dynamic.core.nav.MainSection
import app.done.dynamic.core.launcher.LauncherIntegrationRepository
import app.done.dynamic.core.launcher.LauncherLaunch
import app.done.dynamic.features.categorylock.rememberDueReminder
import app.done.dynamic.features.epg.EpgScreen
import app.done.dynamic.features.home.HomeScreen
import app.done.dynamic.features.home.HomeViewModel
import app.done.dynamic.features.live.LiveScreen
import app.done.dynamic.features.live.LiveViewModel
import app.done.dynamic.features.movies.MoviesScreen
import app.done.dynamic.features.movies.MovieViewModel
import app.done.dynamic.features.search.SearchScreen
import app.done.dynamic.features.search.SearchViewModel
import app.done.dynamic.core.home.TrendingHomeItem
import app.done.dynamic.features.series.SeriesScreen
import app.done.dynamic.features.series.SeriesViewModel
import app.done.dynamic.core.settings.RemoteShortcutAction
import app.done.dynamic.core.settings.RemoteShortcutBindings
import app.done.dynamic.player.MiniPlayer
import app.done.dynamic.player.MpvVideoSurface
import app.done.dynamic.player.OwnTVPlayer
import app.done.dynamic.player.PlayerHud
import app.done.dynamic.features.shell.components.AvatarPickerDialog
import app.done.dynamic.features.shell.components.ExitDialog
import app.done.dynamic.features.shell.components.IncompleteRestoreDialog
import app.done.dynamic.features.shell.components.SettingsScreen
import app.done.dynamic.features.shell.components.SolidAmbientBackdrop
import androidx.compose.ui.res.stringResource
import app.done.dynamic.player.alignment
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.stage.stageBackground
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.components.LocalRemoteShortcuts
import app.done.dynamic.ui.components.RemoteShortcutEnvironment
import app.done.dynamic.ui.theme.LocalGlass
import app.done.dynamic.core.theme.ThemeMode
import app.done.dynamic.core.live.LiveKey
import app.done.dynamic.core.live.displayText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Which layer currently holds focus (drives Back navigation). */
private enum class ShellLayer { SIDEBAR, CONTENT }

/** Player presentation: hidden, fullscreen, docked mini-player, or audio-only now-playing bar. */
internal enum class PlayerMode { NONE, FULLSCREEN, MINI, AUDIO }

/**
 * The MD3 shell: a fixed navigation panel (Layer 1) plus the active destination. Settings is a
 * single-pane sectioned screen; browse sections keep the Folder Rail → Content → Preview layout.
 */
@Composable
fun OwnTVShell(
    selectedSection: MainSection,
    visibleSections: Set<MainSection>,
    onSelectSection: (MainSection) -> Unit,
    themeMode: ThemeMode,
    uiZoomPercent: Int,
    onSetZoom: (Int) -> Unit,
    fontCustomization: app.done.dynamic.core.theme.FontCustomization,
    onSetFontCustomization: (app.done.dynamic.core.theme.FontCustomization) -> Unit,
    avatarId: Int,
    onSetAvatar: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // The active profile's own picture, and the two things that can be done to it. Blank = none.
    avatarPath: String = "",
    onSetCustomAvatar: (java.io.File) -> Unit = {},
    onClearCustomAvatar: () -> Unit = {},
    profileName: String,
    isKidsProfile: Boolean = false,
    sourceSummary: String?,
    playlists: List<app.done.dynamic.core.database.entity.SourceEntity> = emptyList(),
    activePlaylistId: Long = -1L,
    onSelectPlaylist: (Long) -> Unit = {},
    weatherInfo: app.done.dynamic.core.weather.WeatherInfo? = null,
    weatherFahrenheit: Boolean = false,
    activeProfileId: Long?,
    pendingDeepLink: LauncherDeepLink?,
    onDeepLinkConsumed: () -> Unit,
    isOffline: Boolean = false,
    onExitApp: () -> Unit,
    onSwitchProfile: () -> Unit,
    // Called once the profile's start-up choice has been applied; the splash waits for it.
    onStartupSettled: () -> Unit = {},
) {
    val noSourceLabel = stringResource(R.string.shell_no_source)
    val subtitleLoadFailed = stringResource(R.string.content_subtitle_load_failed)

    val scope = rememberCoroutineScope()
    val shellAppContext = androidx.compose.ui.platform.LocalContext.current
    remember(shellAppContext) {
        app.done.dynamic.core.parser.OtvMetadataStore.init(shellAppContext)
        app.done.dynamic.core.parser.XtreamAccountCache.init(shellAppContext)
        app.done.dynamic.core.metadata.TmdbExtraStore.init(shellAppContext)
        app.done.dynamic.player.PlaybackUiPrefs.init(shellAppContext)
        app.done.dynamic.features.diagnostics.UserActionTracker.init(shellAppContext)
    }
    val tvSafeAreaPct by app.done.dynamic.player.PlaybackUiPrefs.tvSafeAreaPct.collectAsStateWithLifecycle()
    val silentSyncMode by app.done.dynamic.player.PlaybackUiPrefs.silentSyncMode.collectAsStateWithLifecycle()
    val sidebarFocus = remember { FocusRequester() }
    var sideMenuOpen by remember { mutableStateOf(false) }
    var sideMenuStartInSettings by remember { mutableStateOf(false) }
    var lastSettingsGroup by remember { mutableStateOf<Int?>(null) }
    var hideTopHeader by remember { mutableStateOf(false) }
    val focusRail = {
        hideTopHeader = false
        scope.launch {
            withFrameNanos { }
            runCatching { sidebarFocus.requestFocus() }
        }
        Unit
    }
    val homeFirstRowFocus = remember { FocusRequester() }
    var focusedLayer by remember { mutableStateOf(ShellLayer.SIDEBAR) }
    var inHub by remember(activeProfileId) { mutableStateOf(true) }
    var settingsOpenedFromHub by remember { mutableStateOf(false) }
    var sectionAutoFocusToken by remember { mutableIntStateOf(1) }
    val syncTracker = koinInject<app.done.dynamic.core.sync.SyncActivityTracker>()
    val activeSyncsNow by syncTracker.active.collectAsStateWithLifecycle()
    val categoryDao = koinInject<app.done.dynamic.core.database.dao.CategoryDao>()
    val activePlaylist = remember(playlists, activePlaylistId) {
        when {
            playlists.isEmpty() -> null
            activePlaylistId > 0L -> playlists.firstOrNull { it.id == activePlaylistId } ?: playlists.first()
            else -> playlists.first()
        }
    }
    val activeLiveSourceIds = remember(activePlaylist) {
        listOfNotNull(activePlaylist?.takeIf { it.syncLive }?.id)
    }
    val liveCategories by remember(activeLiveSourceIds) {
        if (activeLiveSourceIds.isEmpty()) flowOf(emptyList())
        else categoryDao.observe(activeLiveSourceIds, app.done.dynamic.core.model.MediaType.LIVE)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val hasKidsLiveTv = remember(liveCategories) {
        app.done.dynamic.core.content.AdultCategoryClassifier.hasExplicitKidsCategories(liveCategories)
    }
    val hideLiveInKids = isKidsProfile && !hasKidsLiveTv
    val effectiveVisibleSections = remember(visibleSections, isKidsProfile, hideLiveInKids) {
        var s = visibleSections - MainSection.SPORTS - MainSection.DOWNLOADS
        if (hideLiveInKids) s = s - MainSection.LIVE_TV - MainSection.EPG
        s
    }
    var showExit by remember { mutableStateOf(false) }
    var showAvatarPicker by remember { mutableStateOf(false) }
    var showAvatarChooser by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    // Held by the Activity-scoped ShellViewModel, so a recreation (a script-family language switch)
    // does not close a film that is playing.
    val shellVm = org.koin.androidx.compose.koinViewModel<ShellViewModel>()
    var playerMode by shellVm.playerMode
    // Deep-link: the Guide's "Add EPG" button switches to Settings and opens EPG Sources → add.
    var openEpgAdd by remember { mutableStateOf(false) }
    // Setup's "Add a TV guide" lands on the same page once the shell is up.
    LaunchedEffect(Unit) {
        if (PendingShellRequest.addEpg) {
            PendingShellRequest.addEpg = false
            openEpgAdd = true
            inHub = false
            onSelectSection(MainSection.SETTINGS)
        }
    }
    // One-shot: set when leaving the player so the returning browse screen re-focuses the item you played.
    var restoreFocus by remember { mutableStateOf(false) }
    var searchReturn by remember { mutableStateOf<MainSection?>(null) }
    var myListReturn by remember { mutableStateOf<MainSection?>(null) }
    var myListDetailSeen by remember { mutableStateOf(false) }
    var restoreTrendingSearchFocus by remember { mutableStateOf(false) }
    var trendingSearchActive by remember { mutableStateOf(false) }
    val player = koinInject<OwnTVPlayer>()
    val channelVersions = koinInject<app.done.dynamic.core.live.ChannelVersions>()
    // Docked mini-player size (% of screen width) + position, configurable in Settings and from the
    // mini-player's own controls. Read straight from settings so both entry points stay in sync.
    val settingsRepo = koinInject<app.done.dynamic.core.settings.SettingsRepository>()
    val remoteShortcutsEnabled by settingsRepo.chNavEnabled.collectAsStateWithLifecycle(initialValue = true)
    val clockColors by settingsRepo.clockColors.collectAsStateWithLifecycle(initialValue = app.done.dynamic.core.settings.ClockColors())
    val remoteShortcutBindings by settingsRepo.remoteShortcutBindings.collectAsStateWithLifecycle(
        initialValue = RemoteShortcutBindings.defaults,
    )
    val miniSizePct by settingsRepo.miniPlayerSizePct.collectAsStateWithLifecycle(initialValue = app.done.dynamic.core.player.MiniPlayerSize.DEFAULT)
    val miniPosName by settingsRepo.miniPlayerPosition.collectAsStateWithLifecycle(initialValue = app.done.dynamic.core.player.MiniPlayerPosition.DEFAULT.name)
    // Solid UI + Animations OFF + Auto-navigation enforced by D ONE.
    val miniPos = app.done.dynamic.core.player.MiniPlayerPosition.fromName(miniPosName)
    // Reaching the mini player: the mini window floats above the content panel, so D-pad focus
    // search has no spatial path into it from most screens. These are the three deliberate ways in:
    // the rail's Now Playing item, long-press Back, and the media keys.
    val miniEntryFocus = remember { FocusRequester() }
    val audioEntryFocus = remember { FocusRequester() }
    // The browse UI is one focus group with a restorer, so handing focus back to it after the mini
    // player returns to the exact control the user left rather than to the top of the screen.
    val shellContentFocus = remember { FocusRequester() }
    val railVm = org.koin.androidx.compose.koinViewModel<RailCountsViewModel>()
    val railCounts by railVm.counts.collectAsStateWithLifecycle()
    val railDetails by railVm.details.collectAsStateWithLifecycle()
    // Where ▶ out of the Stage rail returns to: the content, exactly as it was left.
    val contentAreaFocus = remember { FocusRequester() }
    var homeEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    // The guide's entry hook: the TV Guide, or Live TV in Guide view (null while Live TV shows its list).
    var guideEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var vodEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var downloadsEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var searchEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    // Search opened from the rail leaves focus there, like every section; the remote's Search key,
    // Home's trending search and the way back from a "Go to" go straight into it.
    var searchTakesFocus by remember { mutableStateOf(true) }
    var moreEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var extraTab by remember { mutableStateOf<app.done.dynamic.features.shell.components.ShellExtraTab?>(null) }
    LaunchedEffect(selectedSection, extraTab, inHub) {
        hideTopHeader = false
    }
    LaunchedEffect(hideLiveInKids, selectedSection) {
        if (hideLiveInKids && (selectedSection == MainSection.LIVE_TV || selectedSection == MainSection.EPG)) {
            extraTab = null
            inHub = true
            onSelectSection(MainSection.HOME)
        }
    }
    LaunchedEffect(inHub, selectedSection, extraTab) {
        app.done.dynamic.features.diagnostics.UserActionTracker.record(
            "NAV",
            if (inHub) "SECTION=HUB" else "SECTION=${extraTab?.name ?: selectedSection.name}",
        )
    }
    var settingsReturnSection by remember { mutableStateOf(MainSection.HOME) }
    val exitSettingsToMenu: () -> Unit = {
        if (settingsOpenedFromHub) {
            inHub = true
            sideMenuStartInSettings = true
            sideMenuOpen = true
        } else {
            restoreFocus = false
            onSelectSection(settingsReturnSection)
            sideMenuStartInSettings = true
            sideMenuOpen = true
        }
    }
    var myListEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var radioEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var sportsEntry by remember { mutableStateOf<(() -> Boolean)?>(null) }
    // Home's Live sports row opens a match page through the same request the player's Match button uses.
    // More › Settings opens Settings at a group, or with its search open.
    var settingsStart by remember { mutableStateOf<app.done.dynamic.features.shell.components.SettingsStart?>(null) }
    // The playlist pill's place on screen, where the playlist menu redraws it above its scrim.
    var playlistPillBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var miniHasFocus by remember { mutableStateOf(false) }
    val subtitleController = koinInject<app.done.dynamic.core.subtitles.SubtitleController>()
    val subtitleContext by subtitleController.current.collectAsStateWithLifecycle()
    val subtitleFolder by settingsRepo.subtitleFolder.collectAsStateWithLifecycle(null)
    var showSubtitleSearch by remember { mutableStateOf(false) }
    // Local subtitle-file picker — the same TV-safe in-app browser local M3U import uses.
    var showLocalSubPicker by remember { mutableStateOf(false) }
    // "Find in folder": the folder's subtitle list, and the folder browser that chooses it (first use, or
    // "Change folder"). Two separate windows — a popup opened inside another loses the popup theme.
    var showFolderSubs by remember { mutableStateOf(false) }
    var showSubFolderPicker by remember { mutableStateOf(false) }
    val localSubToast = app.done.dynamic.ui.components.rememberInAppToast()
    // Metadata allowance: tell the user ONCE per app start that their daily share of the shared
    // metadata service is gone, rather than letting posters and plots quietly stop appearing. Lives in
    // the shell because it can happen on any screen, and the shell is the one toast that is always
    // composed. `remember` (not rememberSaveable) is the once-per-launch scope we want.
    val metadataBudget = koinInject<app.done.dynamic.core.metadata.MetadataBudget>()
    val budgetRefusedAt by metadataBudget.refusedAt.collectAsStateWithLifecycle()
    var budgetNoticeShown by remember { mutableStateOf(false) }
    val budgetNotice = androidx.compose.ui.res.stringResource(app.done.dynamic.R.string.settings_metadata_limit_reached)
    LaunchedEffect(budgetRefusedAt) {
        if (budgetRefusedAt > 0L && !budgetNoticeShown) {
            budgetNoticeShown = true
            localSubToast.show(budgetNotice)
        }
    }
    val mpvEngine = remember(player) { app.done.dynamic.player.MpvPlaybackEngine(player) }
    // Audio focus + MediaSession. This is the only place that knows which engine currently owns
    // the speaker, so it hands that engine over and takes it back when the player closes.
    val playbackSession = koinInject<app.done.dynamic.player.PlaybackSession>()
    val launcherIntegrationRepository = koinInject<LauncherIntegrationRepository>()
    val homeVm = org.koin.androidx.compose.koinViewModel<HomeViewModel>()
    val movieVm = org.koin.androidx.compose.koinViewModel<MovieViewModel>()
    val seriesVm = org.koin.androidx.compose.koinViewModel<SeriesViewModel>()
    val searchVm = org.koin.androidx.compose.koinViewModel<SearchViewModel>()
    val shellSettingsVm = org.koin.androidx.compose.koinViewModel<app.done.dynamic.features.settings.SettingsViewModel>()
    val shellPreferSdr by shellSettingsVm.preferSdr.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        // Enforce D ONE lean defaults: automatic navigation (hides empty Live/VOD sections),
        // Stage live layout, List view in Live TV (Guide stays on its own EPG tab), Animations OFF.
        shellSettingsVm.setNavMenuMode(app.done.dynamic.core.settings.SettingsRepository.NavMenuMode.DYNAMIC)
        shellSettingsVm.setLiveLayout(app.done.dynamic.core.settings.SettingsRepository.LiveLayout.STAGE)
        shellSettingsVm.setLiveView(app.done.dynamic.core.settings.SettingsRepository.LiveView.LIST)
        shellSettingsVm.setAnimationLevel(app.done.dynamic.core.theme.AnimationLevel.OFF)
        shellSettingsVm.setAmbientGlowEnabled(false)
    }
    // Same activity-scoped instances the Live/Guide screens use — lets the fullscreen HUD zap channels
    // up/down (CH+/CH-). Guide tunes start through LiveViewModel too (they set zapSource = LIVE_TV), so
    // there is exactly ONE zap path: liveVm's. The Guide keeps its own EpgViewModel only for the grid.
    val liveVm = org.koin.androidx.compose.koinViewModel<LiveViewModel>()
    val radioChannels by liveVm.radioChannels.collectAsStateWithLifecycle()
    // "Previous" from the system media controls on a live channel goes back a channel.
    DisposableEffect(playbackSession, liveVm) {
        playbackSession.livePrevious = { liveVm.previousChannel() }
        onDispose { playbackSession.livePrevious = null }
    }
    val epgVm = org.koin.androidx.compose.koinViewModel<app.done.dynamic.features.epg.EpgViewModel>()
    val liveCanZap by liveVm.canZap.collectAsStateWithLifecycle()
    // Full-screen is running on the ExoPlayer engine (a promoted Live preview) rather than mpv.
    val liveOnExo by liveVm.liveOnExo.collectAsStateWithLifecycle()
    val previousLiveChannel by liveVm.previousChannelTarget.collectAsStateWithLifecycle()
    // A catch-up archive programme is playing (Guide "Watch from start" or the Live TV catch-up picker)
    // rather than the live stream — the HUD swaps live-only controls for the VOD ones.
    val catchupActive by liveVm.catchupActive.collectAsStateWithLifecycle()
    val vodExoActive by player.exoActiveState.collectAsStateWithLifecycle()
    // Auto frame rate: only ever applied to the FULL-SCREEN surface (never the mini-player or the
    // in-pane Live preview) — see FrameRateController.
    val autoFrameRateFilms by settingsRepo.autoFrameRateFilms.collectAsStateWithLifecycle(initialValue = false)
    val autoFrameRateLive by settingsRepo.autoFrameRateLive.collectAsStateWithLifecycle(initialValue = false)
    val afrMatchResolution by settingsRepo.afrMatchResolution.collectAsStateWithLifecycle(initialValue = false)
    val afrPauseSecs by settingsRepo.afrPauseSecs.collectAsStateWithLifecycle(initialValue = 0)
    // ...and the one-time suggestion to turn it on, for the 25-fps-on-60-Hz judder the direct render path
    // cannot fix by itself. `true` until the flag is read, so it can never flash on first frame.
    val afrPrompted by settingsRepo.autoFrameRatePrompted.collectAsStateWithLifecycle(initialValue = true)
    // Direct tune (type a channel number on the remote). Settings › Live TV › Channel numbers; default on.
    val directTuneEnabled by settingsRepo.directTune.collectAsStateWithLifecycle(initialValue = true)
    val playerRemoteOptions by settingsRepo.playerRemoteOptions.collectAsStateWithLifecycle(initialValue = app.done.dynamic.core.settings.PlayerRemoteOptions())
    // "Prefer EPG logos": start following the setting once, here rather than in Application.onCreate —
    // the store queries nothing at all while the toggle is off, so cold start stays free of EPG reads.
    val epgDaoForLogos = koinInject<app.done.dynamic.core.database.dao.EpgDao>()
    val customizeForLogos = koinInject<app.done.dynamic.core.customize.CustomizationStore>()
    val logoScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        app.done.dynamic.core.epg.EpgLogoStore.start(logoScope, settingsRepo, epgDaoForLogos, customizeForLogos)
    }
    // Live rewind / timeshift: whether the live channel supports catch-up, and how far behind live we are.
    val canRewindLive by liveVm.canRewindLive.collectAsStateWithLifecycle()
    // The offset itself ticks once a second while an archive plays. Held as State and deliberately NOT
    // read here — reading it in the shell's own scope invalidated the whole shell body every second.
    // It is handed to the HUD as a lambda, so only the HUD reads the ticking value; the shell needs
    // just the on/off fact, which changes when the user enters or leaves the rewind and no oftener.
    val timeshiftOffsetState = liveVm.timeshiftOffsetSec.collectAsStateWithLifecycle()
    val watchingWallState = liveVm.watchingWallMs.collectAsStateWithLifecycle()
    val onLocalCopy by liveVm.onLocalCopy.collectAsStateWithLifecycle()
    val timeshifted by remember(liveVm) {
        liveVm.timeshiftOffsetSec.map { it != null }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(false)
    // Which section armed the current fullscreen stream — picks whose channel list CH+/CH- step through.
    var zapSource by shellVm.zapSource
    // The multi-day guide for the rewind timeline is read only while it can be shown (the same test
    // the HUD applies below); otherwise its query would re-run on every channel-list focus step.
    val wantTimeline = playerMode == PlayerMode.FULLSCREEN && zapSource == MainSection.LIVE_TV && !catchupActive && canRewindLive
    val timelineProgrammes by remember(liveVm, wantTimeline) {
        if (wantTimeline) liveVm.timelineProgrammes else flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())
    // In-player channel-list overlay (Left while controls hidden, live only).
    var showChannelList by remember { mutableStateOf(false) }
    var lastChannelListFocusId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(showChannelList) { if (!showChannelList) lastChannelListFocusId = null }
    var showTransparentGuide by remember { mutableStateOf(false) }
    // In-player watch-history list (Right while controls hidden, live only).
    var showHistoryList by remember { mutableStateOf(false) }
    val liveLeftRightRewinds by settingsRepo.liveLeftRightRewinds.collectAsStateWithLifecycle(false)
    LaunchedEffect(liveOnExo, playerMode) {
        playbackSession.attach(
            when {
                playerMode == PlayerMode.NONE -> null
                liveOnExo -> liveVm.previewEngine
                else -> mpvEngine
            },
        )
    }
    val zapChannels by liveVm.zapChannels.collectAsStateWithLifecycle()
    val zapListTitle by liveVm.zapListTitle.collectAsStateWithLifecycle()
    val zapListKey by liveVm.zapListKey.collectAsStateWithLifecycle()
    // Favorites and History have no provider name to show — their labels are UI strings, so the overlay
    // used to head both of them "All channels".
    // Read unconditionally and chosen by a plain function: a composable call skipped on one side of `?:`
    // changed this screen's group structure, and the player below — video surface and HUD — was rebuilt
    // whenever the channel browser's heading switched between a built-in rail and a named category.
    val favoritesTitle = stringResource(R.string.content_category_favorites)
    val historyTitle = stringResource(R.string.content_category_history)
    val catchupTitle = stringResource(R.string.content_catchup)
    val allChannelsTitle = stringResource(R.string.content_category_all_channels)
    fun builtInListTitle(key: LiveKey?): String = when (key) {
        LiveKey.Favorites -> favoritesTitle
        LiveKey.History -> historyTitle
        LiveKey.Catchup -> catchupTitle
        else -> allChannelsTitle
    }
    val zapOverlayTitle = zapListTitle ?: builtInListTitle(zapListKey)
    val showCategoryBrowser by liveVm.showCategoryBrowser.collectAsStateWithLifecycle()
    val browserRailItems = liveVm.railItems.collectAsStateWithLifecycle().value.let { all -> remember(all) { all.filterNot { it.sealed } } }
    // The channel browser's right-hand list (◀◀ in the player) and its heading.
    val peekChannels by liveVm.peekChannels.collectAsStateWithLifecycle()
    val peekKey by liveVm.peekKey.collectAsStateWithLifecycle()
    val peekTitle = browserRailItems.firstOrNull { it.key == peekKey }?.title?.takeIf { it.isNotBlank() }
        ?: if (peekChannels == zapChannels) zapOverlayTitle else builtInListTitle(peekKey)
    val browserRailCounts by liveVm.railCounts.collectAsStateWithLifecycle()
    val previewChannel by liveVm.previewChannel.collectAsStateWithLifecycle()
    val hasRadioStations = !isKidsProfile && radioChannels.isNotEmpty()
    LaunchedEffect(hasRadioStations, extraTab) {
        if (!hasRadioStations && extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.RADIO) {
            extraTab = null
        }
    }
    val playerRecording by liveVm.playerRecording.collectAsStateWithLifecycle()
    val overlayProgrammes by liveVm.nowProgrammes.collectAsStateWithLifecycle()
    val overlayFavoriteIds by liveVm.favoriteIds.collectAsStateWithLifecycle()
    val overlayPlaylistMarks by liveVm.playlistMarks.collectAsStateWithLifecycle()
    // Favorite state for the player HUD's in-stream favorite toggle (live channel / movie / series).
    val liveFavoriteIds by liveVm.favoriteIds.collectAsStateWithLifecycle()
    val playingMovie by movieVm.playingMovie.collectAsStateWithLifecycle()
    val movieFavoriteIds by movieVm.favoriteIds.collectAsStateWithLifecycle()
    val playingSeries by seriesVm.playingSeries.collectAsStateWithLifecycle()
    val seriesFavoriteIds by seriesVm.favoriteIds.collectAsStateWithLifecycle()
    // Favorite toggle for whatever is playing: the live channel, the movie, or the series (episodes
    // favorite their parent series). Picked by the section that armed the stream. Hoisted here because
    // the audio capsule in the top bar carries the same control as the fullscreen HUD.
    val favToggle: (() -> Unit)? = when (zapSource) {
        MainSection.LIVE_TV -> previewChannel?.let { ch -> { liveVm.toggleFavorite(ch) } }
        MainSection.MOVIES -> playingMovie?.let { m -> { movieVm.toggleFavorite(m) } }
        MainSection.SERIES -> playingSeries?.let { s -> { seriesVm.toggleFavorite(s) } }
        else -> null
    }
    val favActive = when (zapSource) {
        MainSection.LIVE_TV -> previewChannel?.let { liveFavoriteIds.contains(it.id) } ?: false
        MainSection.MOVIES -> playingMovie?.let { movieFavoriteIds.contains(it.id) } ?: false
        MainSection.SERIES -> playingSeries?.let { seriesFavoriteIds.contains(it.id) } ?: false
        else -> false
    }
    // Tell core which playlist is on screen, so its background catalogue drain steps aside while the
    // user is watching. Core cannot work this out alone: the player engines are handed
    // a URL and have no notion of a sourceId, and fullscreen playback deliberately never claims a
    // connection in OpenStreamRegistry — that register is the Multiview/recording budget. This screen
    // holds the row, so this is the only place the answer exists.
    val watchSession = koinInject<app.done.dynamic.core.live.WatchSession>()
    val watchingSourceId = if (playerMode == PlayerMode.NONE) {
        null
    } else {
        when (zapSource) {
            MainSection.LIVE_TV -> previewChannel?.sourceId
            MainSection.MOVIES -> playingMovie?.sourceId
            MainSection.SERIES -> playingSeries?.sourceId
            else -> null
        }
    }
    // DisposableEffect, not LaunchedEffect: zapping to another playlist has to close the old session
    // before opening the new one, and leaving the shell has to close the last one — a leaked session
    // would hold the drain off for good.
    DisposableEffect(watchingSourceId) {
        watchingSourceId?.let { watchSession.open(it) }
        onDispose { watchingSourceId?.let { watchSession.close(it) } }
    }
    // Current programme per channel for the in-player channel list overlay (small subtitle under each row).
    // Only resolved while the overlay is actually open. Keyed on the channel set so a zap-list change re-resolves.
    // Shares the Live list's resolved titles, so opening the overlay over a list already on screen
    // asks for nothing, and only genuinely new channels cost a query.
    val overlayNowPlaying by liveVm.nowPlaying.collectAsStateWithLifecycle()
    LaunchedEffect(showChannelList, zapChannels) {
        if (showChannelList && zapChannels.size > 1) liveVm.ensureNowPlaying(zapChannels)
    }
    LaunchedEffect(showChannelList, showCategoryBrowser, peekChannels) {
        if (showChannelList && showCategoryBrowser && peekChannels.isNotEmpty()) liveVm.ensureNowPlaying(peekChannels)
    }
    // Recently-watched channels for the right-hand history overlay — re-read each time it opens (and
    // after a zap, since tuning writes a new history row) so the newest channel is always on top.
    val historyEntries by produceState(emptyList<app.done.dynamic.core.database.dao.ChannelWithWatchedAt>(), showHistoryList, playerMode == PlayerMode.FULLSCREEN, previewChannel?.id) {
        if (!showHistoryList && playerMode != PlayerMode.FULLSCREEN) { value = emptyList(); return@produceState }
        value = runCatching { liveVm.historyChannels() }.getOrDefault(emptyList())
    }
    val historyChannels = remember(historyEntries) { historyEntries.map { it.channel } }
    val historyWatchedAt = remember(historyEntries) { historyEntries.associate { it.channel.id to it.watchedAt } }
    val historyNowPlaying = overlayNowPlaying // one shared map; the history rail adds to it below
    LaunchedEffect(historyChannels) { liveVm.ensureNowPlaying(historyChannels) }
    // The single most-recent resumable item, surfaced as a shared top-bar "Continue" chip.
    val continueTarget by homeVm.continueTarget.collectAsStateWithLifecycle()

    // Per-profile startup action runs once when the authenticated shell first appears. With one unlocked
    // profile that is immediately; profile/PIN gates keep the shell out of composition until authorized.
    val resumeSettings = koinInject<app.done.dynamic.core.settings.SettingsRepository>()
    val startupChannelUnavailable = androidx.compose.ui.res.stringResource(app.done.dynamic.R.string.settings_startup_channel_unavailable)
    LaunchedEffect(Unit) {
        if (playerMode != PlayerMode.NONE) { onStartupSettled(); return@LaunchedEffect }
        val pid = resumeSettings.activeProfileId.first()
        when (val startupMode = resumeSettings.startupMode(pid).first()) {
            app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL -> {
                val ch = liveVm.lastWatchedLiveChannel()
                if (ch != null && playerMode == PlayerMode.NONE) {
                    zapSource = MainSection.LIVE_TV
                    // There is no caller-owned browse rail here. Let LiveViewModel build the channel's
                    // provider context instead of permanently arming a one-item list that disables CH+/CH-.
                    liveVm.watchFullscreen(ch, emptyList())
                    playerMode = PlayerMode.FULLSCREEN
                }
            }
            // The TV Guide or Live TV on the last channel's category, the channel focused and in the preview,
            // as TiviMate opens. Live TV's list scrolls to it (revealChannel); a guide focuses its row on load.
            // The category is shown for this run, not saved as the user's pick — but a list the user has
            // already chosen is kept when it holds the channel, so a restart no longer replaces Favorites
            // with the channel's provider folder.
            app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL_GUIDE,
            app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL_LIVE -> {
                val ch = liveVm.lastWatchedLiveChannel()?.takeIf { liveVm.isVisibleToActiveProfile(it) }
                val toGuide = startupMode == app.done.dynamic.core.settings.StartupMode.LAST_CHANNEL_GUIDE
                if (ch != null && playerMode == PlayerMode.NONE) {
                    if (!toGuide && resumeSettings.liveView.first() == app.done.dynamic.core.settings.SettingsRepository.LiveView.LIST) {
                        liveVm.revealChannel(ch, preferRemembered = true)
                    } else {
                        if (toGuide) {
                            // The Guide's own remembered list — Live TV's when it follows it — and the
                            // channel's folder only when there is nothing to restore.
                            val placed = epgVm.placeOpeningCategory({ liveVm.guideOpeningKey() }, { liveVm.completeRail() })
                            if (!placed) epgVm.placeCategoryFilter(liveVm.railKeyOf(ch))
                        } else {
                            liveVm.show(liveVm.startupKeyOf(ch))
                        }
                        epgVm.noteChannelTuned(ch)
                        liveVm.onChannelFocused(ch)
                        restoreFocus = true
                        // The list just placed may be a remembered one that does not hold this channel;
                        // the Guide then opens its own category and focuses it, exactly as on a return
                        // from the player.
                        if (toGuide) epgVm.focusPlayingOnLoad = true
                    }
                    inHub = false
                    onSelectSection(if (toGuide) MainSection.EPG else MainSection.LIVE_TV)
                }
            }
            // Open straight to Live TV on the Favorites folder, with focus landing inside the channel list
            // (restoreFocus drives LiveScreen to focus the first/last channel, not the nav panel). Favorites
            // is this startup's choice, not the user's pick: the remembered category stays as it was.
            app.done.dynamic.core.settings.StartupMode.FAVORITES -> {
                onSelectSection(MainSection.LIVE_TV)
                liveVm.show(app.done.dynamic.core.live.LiveKey.Favorites)
                restoreFocus = true
            }
            app.done.dynamic.core.settings.StartupMode.SPECIFIC_CHANNEL -> {
                val ref = resumeSettings.startupChannel(pid).first()
                var launch: LauncherLaunch? = null
                if (ref != null) {
                    if (!ref.remoteId.isNullOrBlank()) {
                        launch = launcherIntegrationRepository.resolveLaunch(
                            pid,
                            LauncherDeepLink.Live(sourceId = ref.sourceId, remoteId = ref.remoteId),
                        )
                    }
                    if (launch == null) {
                        launch = launcherIntegrationRepository.resolveLaunch(
                            pid,
                            LauncherDeepLink.Live(sourceId = ref.sourceId, name = ref.name),
                        )
                    }
                    if (launch == null && ref.itemId > 0L) {
                        launch = launcherIntegrationRepository.resolveLaunch(
                            pid,
                            LauncherDeepLink.Live(sourceId = ref.sourceId, itemId = ref.itemId),
                        )
                    }
                }
                val channel = (launch as? LauncherLaunch.Live)?.channel
                if (channel != null && liveVm.isVisibleToActiveProfile(channel) && playerMode == PlayerMode.NONE) {
                    zapSource = MainSection.LIVE_TV
                    liveVm.watchFullscreen(channel, emptyList())
                    playerMode = PlayerMode.FULLSCREEN
                } else {
                    onSelectSection(MainSection.HOME)
                    localSubToast.show(startupChannelUnavailable)
                }
            }
            app.done.dynamic.core.settings.StartupMode.HOME -> Unit
        }
        app.done.dynamic.core.util.Perf.stamp("startup-settled")
        onStartupSettled()
    }

    // Movies/Series/Live load on first open via their reactive Paging flows — their indexed first page is
    // cheap, so they need NO preloading (a Live-TV-only user pays nothing for them). The TV Guide is the ONE
    // exception: load() pulls every guide channel + a programme window, which is heavy enough that doing it on
    // open felt slow. So warm EPG in the background shortly after the shell renders — opening the Guide is then
    // instant, matching how it behaved before. (EpgScreen also calls load() on mount, so this is a pure pre-warm
    // and is skipped if the user is already on EPG.)
    // Gentle delayed EPG warm-up after startup settles, plus auto-load when entering Live TV.
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(8_000)
        if (selectedSection != MainSection.EPG) epgVm.loadIfStale()
    }
    LaunchedEffect(selectedSection) {
        if (selectedSection == MainSection.LIVE_TV) epgVm.loadIfStale()
    }

    // Opening content from a browse screen goes fullscreen — UNLESS the player is already docked as a
    // mini-player, in which case it stays docked and just swaps to the newly-selected stream (the VM
    // already started it), so picking a channel updates the PiP window in place (#6).
    fun openFullscreen(source: MainSection = selectedSection) {
        restoreFocus = false
        zapSource = source
        homeVm.stopPreview()
        // Only Live TV promotes a channel to the ExoPlayer engine. Movies/Series/Search/EPG/Downloads all
        // play on mpv — clear any stale live-on-ExoPlayer flag so the shell renders mpv, not the old channel.
        if (source != MainSection.LIVE_TV) liveVm.clearLiveOnExo()
        // Only Movies/Series/Downloads carry an external-subtitle item context (set by their play
        // paths). Anything else (Live/EPG/Search-channel) clears it so ADD SUBTITLES never shows stale.
        if (source != MainSection.MOVIES && source != MainSection.SERIES && source != MainSection.DOWNLOADS) {
            subtitleController.clear()
        }
        // A new stream is opening — make sure any Audio Mode video-off state is cleared, else mpv keeps
        // `vid=no` and the new item would play with no picture.
        player.exitAudioOnly(); runCatching { liveVm.previewEngine.exitAudioOnly() }
        if (playerMode != PlayerMode.MINI) playerMode = PlayerMode.FULLSCREEN
    }
    // Restore video output on both engines (no-op unless we were in Audio Mode). mpv `vid=auto` /
    // ExoPlayer surface is re-attached by the surface remount right after.
    val resumeVideo = {
        player.exitAudioOnly()
        runCatching { liveVm.previewEngine.exitAudioOnly() }
    }
    // The mini-player's own expand button always maximizes.
    val expandPlayer = {
        // Before the mode flips, so the HUD's first frame already shows the channel playing, not the
        // row last highlighted behind the mini player.
        liveVm.onPlayerMode(mini = false, open = true)
        resumeVideo(); restoreFocus = false; playerMode = PlayerMode.FULLSCREEN
    }
    // Every other mode change (the mini player opening, the player closing) reaches Live TV here.
    LaunchedEffect(playerMode) { liveVm.onPlayerMode(mini = playerMode == PlayerMode.MINI, open = playerMode != PlayerMode.NONE) }
    val exitPlayer = {
        // Flush the resume position BEFORE the stream is torn down — stop() drops the loaded item's
        // identity, after which neither view model can tell the position was theirs. Both calls are
        // no-ops unless the player is on that section's item.
        val exitedVod = zapSource == MainSection.MOVIES || zapSource == MainSection.SERIES
        movieVm.saveProgressNow()
        seriesVm.saveEpisodeProgressNow()
        if (exitedVod) {
            scope.launch {
                kotlinx.coroutines.delay(350)
                homeVm.refresh(activeProfileId)
            }
        }
        resumeVideo() // restore mpv `vid=auto` before stop so the next played item isn't left video-less
        playerMode = PlayerMode.NONE
        showChannelList = false
        showTransparentGuide = false
        showHistoryList = false
        liveVm.hideCategoryBrowser()
        liveVm.onFullscreenExited()
        // Stop video engine cleanly, but preserve selected Live TV channel when returning to Live TV so focus lands back on it!
        if (selectedSection == MainSection.LIVE_TV) liveVm.stopPreviewKeepSelection() else liveVm.stopPreview()
        player.stop()
        subtitleController.clear() // leaving the player drops the OpenSubtitles item context
        if (selectedSection != MainSection.LIVE_TV) liveVm.clearLiveOnExo()
        // Closing back into a guide: it focuses the channel that was playing (zapped-to included).
        epgVm.focusPlayingOnLoad = selectedSection == MainSection.EPG ||
            (selectedSection == MainSection.LIVE_TV && liveVm.liveView.value == app.done.dynamic.core.settings.SettingsRepository.LiveView.GUIDE)
        val handlesRestoreFocus = extraTab == null && (
            selectedSection == MainSection.HOME ||
            selectedSection == MainSection.LIVE_TV ||
            selectedSection == MainSection.EPG ||
            selectedSection == MainSection.MOVIES ||
            selectedSection == MainSection.SERIES ||
            selectedSection == MainSection.MORE
        )
        if (handlesRestoreFocus) {
            restoreFocus = true
        } else {
            restoreFocus = false
            scope.launch {
                withFrameNanos { }
                val entered = when {
                    extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.MY_LIST -> myListEntry?.invoke() == true
                    extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.RADIO -> radioEntry?.invoke() == true
                    selectedSection == MainSection.SPORTS -> sportsEntry?.invoke() == true
                    selectedSection == MainSection.SEARCH -> searchEntry?.invoke() == true
                    else -> false
                }
                if (!entered) focusRail()
            }
        }
        Unit
    }
    SealedPlaybackEffect(shellVm, liveVm, movieVm, seriesVm, player, exitPlayer)
    val sleepTimer = koinInject<app.done.dynamic.player.SleepTimer>()
    val stopForSleep by rememberUpdatedState {
        if (playerMode != PlayerMode.NONE) exitPlayer()
        liveVm.stopPreview()
    }
    DisposableEffect(sleepTimer) {
        sleepTimer.stopPlayback = { stopForSleep() }
        onDispose { sleepTimer.stopPlayback = null }
    }
    DisposableEffect(shellVm) {
        shellVm.leavePlayback = { stopForSleep() }
        onDispose { shellVm.leavePlayback = null }
    }

    val restoreFocusAfterModeChange = {
        val handlesRestoreFocus = extraTab == null && (
            selectedSection == MainSection.HOME ||
            selectedSection == MainSection.LIVE_TV ||
            selectedSection == MainSection.EPG ||
            selectedSection == MainSection.MOVIES ||
            selectedSection == MainSection.SERIES ||
            selectedSection == MainSection.MORE
        )
        if (handlesRestoreFocus) {
            restoreFocus = true
        } else {
            restoreFocus = false
            scope.launch {
                withFrameNanos { }
                val entered = when {
                    extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.MY_LIST -> myListEntry?.invoke() == true
                    extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.RADIO -> radioEntry?.invoke() == true
                    selectedSection == MainSection.SPORTS -> sportsEntry?.invoke() == true
                    selectedSection == MainSection.SEARCH -> searchEntry?.invoke() == true
                    else -> false
                }
                if (!entered) focusRail()
            }
        }
    }

    val dockPlayer = {
        resumeVideo()
        playerMode = PlayerMode.MINI
        restoreFocusAfterModeChange()
        Unit
    }
    // Switch the current stream to audio-only and surface the now-playing bar in the top bar. Stop the
    // video decoder FIRST, then drop the video surface by leaving FULLSCREEN/MINI.
    val toAudioMode = {
        (if (liveOnExo) liveVm.previewEngine else mpvEngine).enterAudioOnly()
        playerMode = PlayerMode.AUDIO
        restoreFocusAfterModeChange()
        Unit
    }

    // Whichever engine is on the speaker right now — what the rail item pictures and what the media
    // keys act on while the window is docked.
    val dockedEngine = if (liveOnExo) liveVm.previewEngine else mpvEngine
    val dockedPlaying by dockedEngine.isPlaying.collectAsStateWithLifecycle()
    // Leaving the app while video plays can keep it going in a picture-in-picture window, which shows
    // the video alone. Coming back from the window always lands on full screen.
    val (inPip, pipSource) = app.done.dynamic.features.pip.rememberShellPictureInPicture(
        playerShown = playerMode == PlayerMode.FULLSCREEN || playerMode == PlayerMode.MINI,
        multiview = false,
        engine = dockedEngine,
        videoAspect = if (liveOnExo) liveVm.previewEngine.videoAspect else player.videoAspect,
        onReturnToApp = { if (playerMode == PlayerMode.MINI) expandPlayer() },
    )
    val nowPlayingRail = when (playerMode) {
        PlayerMode.MINI, PlayerMode.AUDIO -> app.done.dynamic.features.shell.components.NowPlayingRail(
            // Only a live channel has a logo to show; a movie or an episode falls back to the play mark.
            logoUrl = if (zapSource == MainSection.LIVE_TV) previewChannel?.displayLogoUrl else null,
            audioMode = playerMode == PlayerMode.AUDIO,
            playing = dockedPlaying,
        )
        else -> null
    }
    var clusterFocused by remember { mutableStateOf(false) }
    val railSize = app.done.dynamic.core.settings.SettingsRepository.NavSize.COMPACT
    val railState = app.done.dynamic.features.shell.components.RailState.PINNED
    // The playlist chip reflects the active filter: "All playlists" when none is chosen (id <= 0), the
    // chosen playlist's name otherwise. With a single playlist there's nothing to switch, so just its name.
    val playlistLabel = activePlaylist?.name ?: (sourceSummary ?: noSourceLabel)
    // OK on the rail item moves focus INTO the window (it is not a section and navigates nowhere).
    val enterNowPlaying = {
        when (playerMode) {
            PlayerMode.MINI -> runCatching { miniEntryFocus.requestFocus() }
            PlayerMode.AUDIO -> runCatching { audioEntryFocus.requestFocus() }
            else -> Unit
        }
        Unit
    }
    // Long-press Back toggles: into the window, and back out to the control you came from.
    val toggleNowPlayingFocus = {
        if (miniHasFocus) runCatching { shellContentFocus.requestFocus() } else enterNowPlaying()
        Unit
    }

    val continueLastWatched = {
        continueTarget?.let { target ->
            scope.launch {
                when (target.kind) {
                    app.done.dynamic.features.home.ContinueKind.LIVE ->
                        if (liveVm.ensurePlayingByIdAsync(target.channelId)) openFullscreen(MainSection.LIVE_TV)
                    app.done.dynamic.features.home.ContinueKind.MOVIE ->
                        if (movieVm.playByIdAsync(target.movieId, target.positionMs) && !movieVm.externalPlayerOn.value) openFullscreen(MainSection.MOVIES)
                    app.done.dynamic.features.home.ContinueKind.EPISODE ->
                        if (seriesVm.playFromHomeAsync(target.seriesId, target.episodeId, target.positionMs) && !seriesVm.externalPlayerOn.value) openFullscreen(MainSection.SERIES)
                }
            }
        }
        Unit
    }
    val openShortcutSection: (MainSection) -> Unit = { section ->
        inHub = false
        if (playerMode == PlayerMode.FULLSCREEN) dockPlayer()
        if (section == MainSection.SEARCH) {
            searchVm.setQuery("")
            trendingSearchActive = false
            restoreTrendingSearchFocus = false
            searchTakesFocus = true
        }
        onSelectSection(section)
        // A shortcut may be fired by a control inside the destination being replaced (most notably
        // Settings). Once that screen leaves composition its focused node disappears, so hand focus
        // to the persistent sidebar after the new destination has rendered. Search takes it itself.
        if (section != MainSection.SEARCH) scope.launch {
            withFrameNanos { }
            focusRail()
        }
    }
    // The remote's Favorite and Record keys act on what the user is looking at: the picture when the
    // player is full screen, else the row under the cursor (the Live list's preview follows it, and the
    // film and show lists keep theirs). Each says what it did, since a key press has no menu to show it.
    val shortcutRes = androidx.compose.ui.platform.LocalContext.current.resources
    val shortcutSection = if (playerMode == PlayerMode.FULLSCREEN) zapSource else selectedSection
    val favoriteByShortcut: () -> Unit = {
        val full = playerMode == PlayerMode.FULLSCREEN
        val target: Triple<String, Boolean, () -> Unit>? = when (shortcutSection) {
            MainSection.LIVE_TV -> previewChannel?.let { ch -> Triple(ch.name, ch.id in liveFavoriteIds) { liveVm.toggleFavorite(ch) } }
            MainSection.MOVIES -> (if (full) playingMovie else movieVm.selectedMovie.value)
                ?.let { m -> Triple(m.name, m.id in movieFavoriteIds) { movieVm.toggleFavorite(m) } }
            MainSection.SERIES -> (if (full) playingSeries else seriesVm.selectedSeries.value)
                ?.let { s -> Triple(s.name, s.id in seriesFavoriteIds) { seriesVm.toggleFavorite(s) } }
            else -> null
        }
        target?.let { (name, wasFavorite, toggle) ->
            toggle()
            val said = if (wasFavorite) R.string.content_favourite_removed_named else R.string.content_favourite_added_named
            localSubToast.show(shortcutRes.getString(said, app.done.dynamic.core.live.ProviderTags.parse(name).name))
        }
    }
    val recordOrDownloadByShortcut: () -> Unit = {
        val full = playerMode == PlayerMode.FULLSCREEN
        when (shortcutSection) {
            MainSection.LIVE_TV -> previewChannel?.let { ch ->
                scope.launch {
                    val name = app.done.dynamic.core.live.ProviderTags.parse(ch.name).name
                    when (val r = liveVm.toggleRecordingNow(ch)) {
                        app.done.dynamic.features.live.LiveViewModel.RecordToggle.Started ->
                            localSubToast.show(shortcutRes.getString(R.string.recording_pill_line, name))
                        app.done.dynamic.features.live.LiveViewModel.RecordToggle.Stopped ->
                            localSubToast.show(shortcutRes.getString(R.string.recording_stopped_named, name))
                        is app.done.dynamic.features.live.LiveViewModel.RecordToggle.Refused ->
                            localSubToast.show(r.grant.displayText(shortcutRes))
                        app.done.dynamic.features.live.LiveViewModel.RecordToggle.Failed -> Unit
                    }
                }
            }
            MainSection.MOVIES -> (if (full) playingMovie else movieVm.selectedMovie.value)?.let { m ->
                scope.launch {
                    if (!resumeSettings.activeDownloadsAllowed.first()) return@launch
                    movieVm.download(m)
                    localSubToast.show(shortcutRes.getString(R.string.sync_status_download, m.name))
                }
            }
            // In the player, the episode on screen; in the list, the show — which asks first, saying how
            // many files that is, as its own Download all does.
            MainSection.SERIES -> scope.launch {
                if (!resumeSettings.activeDownloadsAllowed.first()) return@launch
                if (full) {
                    seriesVm.playingEpisode()?.let { ep ->
                        seriesVm.downloadEpisode(ep)
                        localSubToast.show(shortcutRes.getString(R.string.sync_status_download, ep.name.ifBlank { playingSeries?.name.orEmpty() }))
                    }
                } else {
                    seriesVm.selectedSeries.value?.let { seriesVm.askBulkDownload(it, null) }
                }
            }
            else -> Unit
        }
    }
    val dispatchRemoteShortcut: (RemoteShortcutAction) -> Unit = { action ->
        when (action) {
            RemoteShortcutAction.OPEN_HOME -> openShortcutSection(MainSection.HOME)
            RemoteShortcutAction.OPEN_LIVE_TV -> openShortcutSection(MainSection.LIVE_TV)
            RemoteShortcutAction.OPEN_MOVIES -> openShortcutSection(MainSection.MOVIES)
            RemoteShortcutAction.OPEN_SERIES -> openShortcutSection(MainSection.SERIES)
            RemoteShortcutAction.OPEN_DOWNLOADS -> openShortcutSection(MainSection.DOWNLOADS)
            RemoteShortcutAction.OPEN_GUIDE -> openShortcutSection(MainSection.EPG)
            RemoteShortcutAction.OPEN_SEARCH -> openShortcutSection(MainSection.SEARCH)
            RemoteShortcutAction.OPEN_SETTINGS -> {
                if (playerMode == PlayerMode.FULLSCREEN) exitPlayer()
                sideMenuStartInSettings = true
                sideMenuOpen = true
            }
            RemoteShortcutAction.OPEN_PROFILE_SWITCHER -> {
                if (playerMode == PlayerMode.FULLSCREEN) dockPlayer()
                onSwitchProfile()
            }
            RemoteShortcutAction.OPEN_PLAYLIST_SWITCHER -> {
                if (playerMode == PlayerMode.FULLSCREEN) dockPlayer()
                if (playlists.size > 1) showPlaylistPicker = true
            }
            RemoteShortcutAction.CONTINUE_LAST_WATCHED -> continueLastWatched()
            RemoteShortcutAction.FOCUS_NOW_PLAYING -> enterNowPlaying()
            RemoteShortcutAction.EXPAND_NOW_PLAYING -> if (playerMode == PlayerMode.MINI || playerMode == PlayerMode.AUDIO) expandPlayer()
            RemoteShortcutAction.ENTER_MINI_PLAYER -> if (playerMode == PlayerMode.FULLSCREEN) dockPlayer()
            RemoteShortcutAction.ENTER_AUDIO_MODE -> if (playerMode == PlayerMode.FULLSCREEN || playerMode == PlayerMode.MINI) toAudioMode()
            RemoteShortcutAction.PLAY_PAUSE -> if (playerMode != PlayerMode.NONE) dockedEngine.togglePlayPause()
            RemoteShortcutAction.RETURN_TO_LIVE -> if (playerMode != PlayerMode.NONE && zapSource == MainSection.LIVE_TV && timeshifted) liveVm.goToLive()
            RemoteShortcutAction.PREVIOUS_CHANNEL -> if (playerMode != PlayerMode.NONE && zapSource == MainSection.LIVE_TV) liveVm.previousChannel()
            RemoteShortcutAction.TOGGLE_FAVORITE -> favoriteByShortcut()
            RemoteShortcutAction.RECORD_OR_DOWNLOAD -> recordOrDownloadByShortcut()
            RemoteShortcutAction.PAGE_TOWARD_FIRST,
            RemoteShortcutAction.PAGE_TOWARD_LAST,
            RemoteShortcutAction.JUMP_TO_FIRST,
            RemoteShortcutAction.JUMP_TO_LAST,
            RemoteShortcutAction.OPEN_SUBTITLE_CONTROLS,
            RemoteShortcutAction.OPEN_AUDIO_CONTROLS,
            RemoteShortcutAction.OPEN_ASPECT_CONTROLS,
            RemoteShortcutAction.TOGGLE_PLAYBACK_INFO,
            -> Unit
        }
    }
    val latestRemoteShortcutDispatch by rememberUpdatedState(dispatchRemoteShortcut)
    val remoteShortcutEnvironment = remember(remoteShortcutsEnabled, remoteShortcutBindings) {
        RemoteShortcutEnvironment(
            enabled = remoteShortcutsEnabled,
            bindings = remoteShortcutBindings,
            dispatch = { action -> latestRemoteShortcutDispatch(action) },
        )
    }

    LaunchedEffect(sidebarFocus) {
        app.done.dynamic.core.util.Perf.stamp("shell-composed")
        withFrameNanos { }
        if (!inHub) focusRail()
    }

    LaunchedEffect(pendingDeepLink, activeProfileId) {
        val deepLink = pendingDeepLink ?: return@LaunchedEffect
        val pid = activeProfileId ?: return@LaunchedEffect
        if (pid < 0) return@LaunchedEffect
        inHub = false
        when (deepLink) {
            LauncherDeepLink.OpenLiveSection -> {
                onSelectSection(MainSection.LIVE_TV)
                onDeepLinkConsumed()
            }
            else -> when (val launch = launcherIntegrationRepository.resolveLaunch(pid, deepLink)) {
                is LauncherLaunch.Movie -> {
                    onSelectSection(MainSection.MOVIES)
                    movieVm.play(launch.movie, launch.startPositionMs)
                    openFullscreen(MainSection.MOVIES)
                    onDeepLinkConsumed()
                }
                is LauncherLaunch.Episode -> {
                    onSelectSection(MainSection.SERIES)
                    seriesVm.playEpisodeQueue(launch.show, launch.queue, launch.episode, launch.startPositionMs)
                    openFullscreen(MainSection.SERIES)
                    onDeepLinkConsumed()
                }
                is LauncherLaunch.Live -> {
                    onSelectSection(MainSection.LIVE_TV)
                    // A launcher tile has no browse rail, so arm the channel's provider context before
                    // opening the player. A bare ensurePlaying() leaves CH+/CH- with no list to step through.
                    liveVm.watchFullscreen(launch.channel, emptyList())
                    openFullscreen(MainSection.LIVE_TV)
                    onDeepLinkConsumed()
                }
                is LauncherLaunch.Series -> {
                    onSelectSection(MainSection.SERIES)
                    seriesVm.openSeries(launch.show)
                    onDeepLinkConsumed()
                }
                null -> {
                    onDeepLinkConsumed()
                }
            }
        }
    }

    // Stop a leftover live preview when you leave the Live section or the Guide, which previews through it
    // too (but never while fullscreen/mini plays).
    // The preview runs on the ExoPlayer live engine, not mpv: stopping only mpv here (as when the preview
    // was mpv) left it decoding and holding a provider connection after a shortcut or deep link out.
    LaunchedEffect(inHub, selectedSection, extraTab, playerMode) {
        val inRadio = !inHub && extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.RADIO
        if (!inRadio && playerMode == PlayerMode.NONE) liveVm.clearRadioPreviewIfActive()
        if ((inHub || (selectedSection != MainSection.LIVE_TV && selectedSection != MainSection.EPG)) && !inRadio && playerMode == PlayerMode.NONE) liveVm.stopPreview()
        if (inHub || selectedSection != MainSection.HOME || playerMode != PlayerMode.NONE) homeVm.stopPreview()
    }

    var lastAppliedPlaylistId by remember { mutableLongStateOf(activePlaylistId) }
    val shellContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(activePlaylistId) {
        val prev = lastAppliedPlaylistId
        lastAppliedPlaylistId = activePlaylistId
        if (prev > 0L && activePlaylistId > 0L && prev != activePlaylistId) {
            homeVm.clearForPlaylistSwitch()
            liveVm.clearForPlaylistSwitch()
            epgVm.clearForPlaylistSwitch()
            movieVm.clearForPlaylistSwitch()
            seriesVm.clearForPlaylistSwitch()
            runCatching { coil3.SingletonImageLoader.get(shellContext).memoryCache?.clear() }
            runCatching { app.done.dynamic.ui.stage.clearStageTitleArtCache() }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { coil3.SingletonImageLoader.get(shellContext).diskCache?.clear() }
            }
            if (activeProfileId != null && activeProfileId >= 0L) {
                homeVm.refresh(activeProfileId)
            }
        }
    }

    val playlistsSyncKey = remember(playlists) { playlists.map { "${it.id}:${it.lastSyncAt}" } }
    LaunchedEffect(inHub, selectedSection, playerMode, activeProfileId, activePlaylistId, playlistsSyncKey) {
        if (!inHub && selectedSection == MainSection.HOME && playerMode == PlayerMode.NONE && (activeProfileId?.let { it >= 0 } == true)) {
            homeVm.refresh(activeProfileId)
        }
    }

    // The section a Search result opened ("Go to"), so the first Back there returns to Search. Leaving
    // that section any other way forgets it. The series page closes itself on Back (its own handler),
    // so for a series the return follows the show closing.
    fun returnToSearch() {
        searchReturn = null
        searchTakesFocus = true
        onSelectSection(MainSection.SEARCH)
    }
    fun returnToMyList() {
        myListReturn = null
        myListDetailSeen = false
        restoreFocus = false
        extraTab = app.done.dynamic.features.shell.components.ShellExtraTab.MY_LIST
    }
    LaunchedEffect(selectedSection, extraTab, inHub) {
        if (selectedSection != MainSection.SEARCH && selectedSection != searchReturn) searchReturn = null
        if (inHub || extraTab != null || (myListReturn != null && selectedSection != myListReturn)) {
            myListReturn = null
            myListDetailSeen = false
        }
    }
    val openedSeries by seriesVm.openedSeries.collectAsStateWithLifecycle()
    val openedMovie by movieVm.openedMovie.collectAsStateWithLifecycle()
    LaunchedEffect(openedSeries == null) {
        if (openedSeries == null && searchReturn == MainSection.SERIES && selectedSection == MainSection.SERIES) returnToSearch()
    }
    LaunchedEffect(openedMovie == null) {
        if (openedMovie == null && searchReturn == MainSection.MOVIES && selectedSection == MainSection.MOVIES) returnToSearch()
    }
    LaunchedEffect(openedSeries?.id, myListReturn, selectedSection) {
        if (myListReturn == MainSection.SERIES && selectedSection == MainSection.SERIES) {
            if (openedSeries != null) myListDetailSeen = true
            else if (myListDetailSeen) returnToMyList()
        }
    }
    LaunchedEffect(openedMovie?.id, myListReturn, selectedSection) {
        if (myListReturn == MainSection.MOVIES && selectedSection == MainSection.MOVIES) {
            if (openedMovie != null) myListDetailSeen = true
            else if (myListDetailSeen) returnToMyList()
        }
    }

    BackHandler {
        when {
            playerMode == PlayerMode.FULLSCREEN -> exitPlayer()
            showAvatarPicker -> showAvatarPicker = false
            showPlaylistPicker -> showPlaylistPicker = false
            showExit -> showExit = false
            // Settings is reached through More now, so Back out of its root goes back there — one
            // level out, not two. `SettingsScreen` passes its own `onBack` for the same purpose, but
            // its root handler does not always win against this one, which left Back looking dead on
            // the first press: the fallback below simply moved focus to the rail and nothing else
            // happened. Handled here as well so the answer is the same whichever handler fires; a
            // sub-screen of Settings still wins, because its handler is composed deeper than this.
            inHub -> showExit = true
            extraTab != null && focusedLayer != ShellLayer.SIDEBAR -> focusRail()
            selectedSection == MainSection.SETTINGS -> exitSettingsToMenu()
            selectedSection == MainSection.MORE -> {
                settingsOpenedFromHub = false
                inHub = true
            }
            // Reached from Mi lista: Back returns directly to Mi lista.
            myListReturn == selectedSection && focusedLayer != ShellLayer.SIDEBAR -> returnToMyList()
            // Reached from a Search result: Back returns to Search once, its query, tab and row kept.
            searchReturn == selectedSection && focusedLayer != ShellLayer.SIDEBAR -> returnToSearch()
            focusedLayer == ShellLayer.SIDEBAR -> {
                extraTab = null
                inHub = true
            }
            else -> focusRail()
        }
    }

    // With Glass on, the shell's own base paints must be transparent so the background (rendered in
    // MainActivity behind this shell) shows through the gaps between and around panels. Solid otherwise.
    val shellBase = if (LocalGlass.current.enabled) Color.Transparent else app.done.dynamic.ui.theme.LocalStagePalette.current.page

    // Long-press Back (the second way in). Deliberately timed from the FIRST KeyDown rather than counted from
    // key repeats: several TVs re-fire KeyDown while a key is held, so a repeat-counting version fires
    // the long-press the instant Back is touched. Short Back is never consumed, so every existing Back
    // handler — HUD hide, search clear, dialog dismiss, direct-tune cancel — behaves exactly as before.
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    var backHoldJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var backLongFired by remember { mutableStateOf(false) }
    var shortcutKeyCode by remember { mutableStateOf(android.view.KeyEvent.KEYCODE_UNKNOWN) }
    var shortcutLongFired by remember { mutableStateOf(false) }
    var shortcutHoldJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val longPressBackArmed = playerMode == PlayerMode.MINI && !showExit && !showAvatarPicker && !showPlaylistPicker
    // Media keys (the third way in) act on the docked window wherever focus is — but only if nothing nearer
    // claimed them first, which is why this is a bubbling handler: a focused browse list still gets its
    // CH+/CH− paging, and the full-screen HUD still owns zapping.
    val dockedZap: ((Int) -> Unit)? = when {
        playerMode != PlayerMode.MINI -> null
        zapSource == MainSection.LIVE_TV && liveCanZap && (liveOnExo || player.isLiveContent) -> liveVm::zap
        else -> null
    }

    CompositionLocalProvider(
        LocalRemoteShortcuts provides remoteShortcutEnvironment,
        app.done.dynamic.features.shell.components.LocalClockWeather provides (null to false),
    ) {
    Box(
        modifier = modifier.fillMaxSize().background(shellBase)
            .onPreviewKeyEvent { e ->
                if (e.key != Key.Back) return@onPreviewKeyEvent false
                when (e.type) {
                    KeyEventType.KeyDown -> {
                        if (longPressBackArmed && backHoldJob == null) {
                            backLongFired = false
                            backHoldJob = scope.launch {
                                kotlinx.coroutines.delay(600)
                                backLongFired = true
                                toggleNowPlayingFocus()
                            }
                        }
                        false
                    }
                    KeyEventType.KeyUp -> {
                        backHoldJob?.cancel()
                        backHoldJob = null
                        val fired = backLongFired
                        backLongFired = false
                        fired // consume ONLY when the long-press already acted, so Back isn't run twice
                    }
                    else -> false
                }
            }
            .onKeyEvent { e ->
                // Safety net: if a Live fullscreen channel is playing and no overlay is open, never let CH±/Page± die.
                if (playerMode == PlayerMode.FULLSCREEN && zapSource == MainSection.LIVE_TV &&
                    !showChannelList && !showTransparentGuide && !showHistoryList && !showCategoryBrowser
                ) {
                    val isChUp = e.key == Key.ChannelUp || e.key == Key.PageUp
                    val isChDown = e.key == Key.ChannelDown || e.key == Key.PageDown
                    if (isChUp || isChDown) {
                        if (e.type == KeyEventType.KeyDown) {
                            liveVm.zap(app.done.dynamic.player.zapDirection(up = isChUp, playerRemoteOptions))
                        }
                        return@onKeyEvent true
                    }
                }
                val shortcutKey = e.nativeKeyEvent.keyCode
                val shellBindings = remoteShortcutBindings.filter {
                    it.keyCode == shortcutKey &&
                        it.action != RemoteShortcutAction.PAGE_TOWARD_FIRST &&
                        it.action != RemoteShortcutAction.PAGE_TOWARD_LAST &&
                        it.action != RemoteShortcutAction.JUMP_TO_FIRST &&
                        it.action != RemoteShortcutAction.JUMP_TO_LAST
                }
                if (remoteShortcutsEnabled && shellBindings.isNotEmpty()) {
                    when (e.type) {
                        KeyEventType.KeyDown -> {
                            if (shortcutKeyCode != shortcutKey) {
                                shortcutHoldJob?.cancel()
                                shortcutKeyCode = shortcutKey
                                shortcutLongFired = false
                                shellBindings.firstOrNull { it.press == app.done.dynamic.core.settings.RemoteShortcutPress.LONG }
                                    ?.let { binding ->
                                        shortcutHoldJob = scope.launch {
                                            kotlinx.coroutines.delay(600)
                                            if (shortcutKeyCode == shortcutKey) {
                                                shortcutLongFired = true
                                                dispatchRemoteShortcut(binding.action)
                                            }
                                        }
                                    }
                            }
                            return@onKeyEvent true
                        }
                        KeyEventType.KeyUp -> if (shortcutKeyCode == shortcutKey) {
                            shortcutHoldJob?.cancel()
                            shortcutHoldJob = null
                            if (!shortcutLongFired) {
                                shellBindings.firstOrNull { it.press == app.done.dynamic.core.settings.RemoteShortcutPress.SHORT }
                                    ?.let { dispatchRemoteShortcut(it.action) }
                            }
                            shortcutKeyCode = android.view.KeyEvent.KEYCODE_UNKNOWN
                            shortcutLongFired = false
                            return@onKeyEvent true
                        }
                    }
                }
                // Back that bubbled all the way up here is a Back nothing nearer wanted as a key, so it
                // is ours to turn into a back-press. Compose would otherwise map it to
                // FocusDirection.Exit and spend it moving focus one level out of whatever focus target
                // holds it — silently, because the highlight usually does not visibly move. That
                // consumed the KeyDown before Activity.onKeyDown could startTracking(), so the KeyUp
                // was discarded as untracked and NO BackHandler ran: Back out of Settings looked dead
                // until a second press, by which time the exit had nowhere left to go. Running the
                // dispatcher here keeps the answer the same on the first press, everywhere.
                // Deeper key handlers (a text field's Back-to-close, the direct-tune cancel) still win,
                // because this is a bubbling handler and they have already declined by the time it runs.
                if (e.key == Key.Back) {
                    if (e.type == KeyEventType.KeyUp && !e.nativeKeyEvent.isCanceled) backDispatcher?.onBackPressed()
                    return@onKeyEvent backDispatcher != null
                }
                if (e.type != KeyEventType.KeyDown || playerMode != PlayerMode.MINI) return@onKeyEvent false
                when (e.key) {
                    Key.MediaPlayPause -> { dockedEngine.togglePlayPause(); true }
                    // PLAY and PAUSE say which one: a toggle turned a PLAY sent while already playing (a
                    // remote, or the system after the television comes back) into a pause.
                    Key.MediaPlay -> { if (!dockedEngine.isPlaying.value) dockedEngine.togglePlayPause(); true }
                    Key.MediaPause -> { if (dockedEngine.isPlaying.value) dockedEngine.togglePlayPause(); true }
                    Key.ChannelUp -> dockedZap?.let { it(app.done.dynamic.player.zapDirection(up = true, playerRemoteOptions)); true } ?: false
                    Key.ChannelDown -> dockedZap?.let { it(app.done.dynamic.player.zapDirection(up = false, playerRemoteOptions)); true } ?: false
                    else -> false
                }
            },
    ) {
      // Browse UI — hidden while the player is fullscreen (stays visible behind the docked mini-player).
      val safeH = (tvSafeAreaPct * 10).mpx
      val safeV = (tvSafeAreaPct * 6).mpx
      val selectFromNav: (MainSection) -> Unit = { section ->
          if (trendingSearchActive || section == MainSection.SEARCH) {
              searchVm.setQuery("")
              trendingSearchActive = false
              restoreTrendingSearchFocus = false
          }
          if (section == MainSection.SEARCH) searchTakesFocus = false
          if (section == MainSection.MOVIES) {
              movieVm.closeMovieAll()
              movieVm.select(app.done.dynamic.features.movies.MovieViewModel.RECENT_14_DAYS_LIVE_KEY, remember = false)
          } else if (section == MainSection.SERIES) {
              seriesVm.closeSeriesAll()
              seriesVm.select(app.done.dynamic.features.series.SeriesViewModel.RECENT_14_DAYS_LIVE_KEY)
          } else if (section == MainSection.LIVE_TV || section == MainSection.EPG) {
              liveVm.clearRadioPreviewIfActive()
              if (section == MainSection.LIVE_TV) liveVm.showCategoryFolders()
              if (section == MainSection.EPG) epgVm.showCategoryFolders()
          }
          extraTab = null
          if (section == MainSection.HOME || section == MainSection.MOVIES || section == MainSection.SERIES) {
              sectionAutoFocusToken++
          }
          onSelectSection(section)
      }
      val openSettingsGroupFromMenu: (Int?, Boolean) -> Unit = { group, search ->
          if (inHub) {
              settingsOpenedFromHub = true
          } else if (selectedSection != MainSection.SETTINGS && selectedSection != MainSection.MORE) {
              settingsOpenedFromHub = false
              settingsReturnSection = selectedSection
          }
          if (group != null) lastSettingsGroup = group
          extraTab = null
          sideMenuOpen = false
          sideMenuStartInSettings = false
          inHub = false
          settingsStart = app.done.dynamic.features.shell.components.SettingsStart(group, search)
          onSelectSection(MainSection.SETTINGS)
      }
      if (playerMode != PlayerMode.FULLSCREEN) {
        if (inHub && playerMode == PlayerMode.NONE) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = safeH, vertical = safeV)
                    .focusRequester(shellContentFocus)
                    .focusGroup(),
            ) {
                if (isOffline) OfflineBanner()
                app.done.dynamic.features.shell.components.DOneHubScreen(
                    profileName = profileName.ifBlank { stringResource(R.string.common_own_tv_user) },
                    avatarId = avatarId,
                    avatarPath = avatarPath,
                    isKidsProfile = isKidsProfile,
                    playlists = listOfNotNull(activePlaylist),
                    showLiveTv = MainSection.LIVE_TV in effectiveVisibleSections,
                    showLibrary = MainSection.MOVIES in effectiveVisibleSections ||
                        MainSection.SERIES in effectiveVisibleSections ||
                        (MainSection.LIVE_TV !in effectiveVisibleSections && (activeSyncsNow.isNotEmpty() || playlists.isEmpty())),
                    showGuide = MainSection.EPG in effectiveVisibleSections,
                    showSports = false,
                    showRadio = hasRadioStations,
                    vodSyncing = activeSyncsNow.isNotEmpty(),
                    weatherInfo = null,
                    weatherFahrenheit = weatherFahrenheit,
                    clockColors = clockColors,
                    onOpenLiveTv = {
                        extraTab = null
                        settingsOpenedFromHub = false
                        inHub = false
                        liveVm.showCategoryFolders()
                        onSelectSection(MainSection.LIVE_TV)
                    },
                    onOpenLibrary = {
                        extraTab = null
                        settingsOpenedFromHub = false
                        inHub = false
                        sectionAutoFocusToken++
                        onSelectSection(MainSection.HOME)
                    },
                    onOpenGuide = {
                        extraTab = null
                        settingsOpenedFromHub = false
                        inHub = false
                        epgVm.showCategoryFolders()
                        onSelectSection(MainSection.EPG)
                    },
                    onOpenMyList = {
                        settingsOpenedFromHub = false
                        extraTab = app.done.dynamic.features.shell.components.ShellExtraTab.MY_LIST
                        inHub = false
                    },
                    onOpenSports = {
                        extraTab = null
                        settingsOpenedFromHub = false
                        inHub = false
                        onSelectSection(MainSection.SPORTS)
                    },
                    onOpenRadio = {
                        settingsOpenedFromHub = false
                        extraTab = app.done.dynamic.features.shell.components.ShellExtraTab.RADIO
                        inHub = false
                    },
                    onOpenSearch = {
                        extraTab = null
                        settingsOpenedFromHub = false
                        searchVm.setQuery("")
                        searchTakesFocus = true
                        inHub = false
                        onSelectSection(MainSection.SEARCH)
                    },
                    onOpenSettings = {
                        settingsOpenedFromHub = true
                        sideMenuStartInSettings = true
                        sideMenuOpen = true
                    },
                    onSwitchProfile = onSwitchProfile,
                    onExitApp = { showExit = true },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        } else {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = safeH, vertical = safeV)) {
        Column(
            modifier = Modifier.fillMaxSize()
                // One group with a restorer: leaving for the mini player and coming back lands on the
                // exact control that was focused, without every screen having to remember its own.
                .focusRequester(shellContentFocus)
                .focusRestorer()
                .focusGroup(),
        ) {
          if (isOffline) OfflineBanner()
          // Audio Mode: the now-playing bar — in the top bar left of the weather chip, or in the Stage
          // cluster in the Continue pill's place. Present only while PlayerMode.AUDIO.
          val audioBarContent: (@Composable () -> Unit)? = if (playerMode == PlayerMode.AUDIO) {
              {
                  val isLiveStream = liveOnExo || player.isLiveContent
                  val zapFn: ((Int) -> Unit)? = when {
                      !isLiveStream -> null
                      zapSource == MainSection.LIVE_TV && liveCanZap -> liveVm::zap
                      else -> null
                  }
                  val audioEngine = if (liveOnExo) liveVm.previewEngine else mpvEngine
                  val vodNav by audioEngine.nav.collectAsStateWithLifecycle()
                  app.done.dynamic.player.AudioNowPlayingBar(
                      player = audioEngine,
                      isLive = isLiveStream,
                      canPrev = if (isLiveStream) zapFn != null else vodNav.hasPrev,
                      canNext = if (isLiveStream) zapFn != null else vodNav.hasNext,
                      onPrev = { if (isLiveStream) zapFn?.invoke(-1) else mpvEngine.previous() },
                      onNext = { if (isLiveStream) zapFn?.invoke(1) else mpvEngine.next() },
                      onExpand = expandPlayer,
                      onClose = exitPlayer,
                      // Always reachable while Audio Mode is active (from the Search/Continue
                      // pills on the left or the playlist chip on the right) — not gated on the
                      // nav panel like the other chips, because its own D-pad trap keeps focus
                      // inside once entered and Back is the only way out.
                      focusable = true,
                      entryFocusRequester = audioEntryFocus,
                      favorite = favActive,
                      onToggleFavorite = favToggle,
                  )
              }
          } else null
          val isLibrarySection = extraTab == null && (
              selectedSection == MainSection.HOME ||
              selectedSection == MainSection.MOVIES ||
              selectedSection == MainSection.SERIES
          )
          val detailOverlayOpen = extraTab == null && (
              (selectedSection == MainSection.MOVIES && openedMovie != null) ||
              (selectedSection == MainSection.SERIES && openedSeries != null)
          )
          val overlayHeaderOverContent = isLibrarySection
          val showHeaderNow = !detailOverlayOpen && (!isLibrarySection || !hideTopHeader || focusedLayer == ShellLayer.SIDEBAR || sideMenuOpen)
          val transparentHeaderBar: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.mpx, end = 36.mpx, top = 10.mpx, bottom = 6.mpx),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.mpx),
            ) {
                app.done.dynamic.features.shell.components.StageRail(
                    state = railState,
                    size = railSize,
                    length = app.done.dynamic.core.settings.SettingsRepository.NavLength.FIT,
                    selected = selectedSection,
                    visibleSections = effectiveVisibleSections,
                    onSelect = selectFromNav,
                    count = { section -> railCounts[section]?.takeIf { it > 0 } },
                    detail = { section -> railDetail(section, railDetails) },
                    profileName = profileName.ifBlank { stringResource(R.string.common_own_tv_user) },
                    profileLine = stringResource(R.string.shell_rail_profile_line, playlistLabel),
                    onSwitchProfile = onSwitchProfile,
                    onPickAvatar = { showAvatarPicker = true },
                    avatarId = avatarId,
                    avatarPath = avatarPath,
                    selectedItemFocusRequester = sidebarFocus,
                    contentFocusRequester = contentAreaFocus,
                    enterContent = when {
                        extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.MY_LIST -> myListEntry
                        extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.RADIO -> radioEntry
                        else -> when (selectedSection) {
                            MainSection.HOME -> homeEntry
                            MainSection.EPG, MainSection.LIVE_TV -> guideEntry
                            MainSection.MOVIES, MainSection.SERIES -> vodEntry
                            MainSection.DOWNLOADS -> downloadsEntry
                            MainSection.SEARCH -> searchEntry
                            MainSection.MORE -> moreEntry
                            MainSection.SPORTS -> sportsEntry
                            else -> null
                        }
                    },
                    onFocused = { focusedLayer = ShellLayer.SIDEBAR; hideTopHeader = false },
                    nowPlaying = nowPlayingRail,
                    onNowPlaying = enterNowPlaying,
                    extraTab = extraTab,
                    hasRadio = hasRadioStations,
                    onSelectExtraTab = { tab -> extraTab = tab },
                    modifier = Modifier.weight(1f),
                    onOpenSettingsDirect = {
                        sideMenuStartInSettings = true
                        sideMenuOpen = true
                    },
                    preferEntryHookOnDown = (selectedSection == MainSection.MOVIES && openedMovie != null) ||
                        (selectedSection == MainSection.SERIES && openedSeries != null),
                    onOpenHub = {
                        extraTab = null
                        settingsOpenedFromHub = false
                        sideMenuOpen = false
                        sideMenuStartInSettings = false
                        inHub = true
                    },
                    onOpenSideMenu = {
                        sideMenuStartInSettings = false
                        sideMenuOpen = true
                    },
                    libraryMode = isLibrarySection,
                )

                app.done.dynamic.features.shell.components.StageStatusCluster(
                    continuePill = null,
                    audioBar = audioBarContent,
                    playlistLabel = playlistLabel,
                    playlistInteractive = playlists.size > 1,
                    onPlaylistClick = { showPlaylistPicker = true },
                    pillsFocusable = false,
                    weatherInfo = null,
                    weatherFahrenheit = false,
                    clockColors = clockColors,
                    playlistDownFocusRequester = homeFirstRowFocus.takeIf { selectedSection == MainSection.HOME },
                    onPlaylistPillBounds = { playlistPillBounds = it },
                    modifier = Modifier.onFocusChanged { clusterFocused = it.hasFocus }.focusGroup(),
                )
            }
          }
          if (!overlayHeaderOverContent && showHeaderNow) {
              transparentHeaderBar()
          }
          Box(Modifier.weight(1f).fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    // Transparent while Glass is on, so the picture or the Stage page shows through the gaps
                    // between the panels; the page colour otherwise.
                    .background(shellBase)
                    // The Stage page, across the whole width — under a docked rail's reserve too.
                    // Over a picture it draws only the Accent light; the picture shows through.
                    .stageBackground(app.done.dynamic.ui.theme.stageAccent.accent),
            ) {
                // Live TV's view (List / Guide), and how a guide — the TV Guide or Live TV's Guide view —
                // starts a channel or an archive programme: through LiveViewModel, the one live path.
                val liveView by liveVm.liveView.collectAsStateWithLifecycle()
                val guidePlayChannel: (ChannelEntity, List<ChannelEntity>, app.done.dynamic.core.live.LiveKey) -> Unit = { ch, channels, key ->
                    restoreFocus = false
                    liveVm.watchFromGuide(ch, channels, key)
                    zapSource = MainSection.LIVE_TV
                    homeVm.stopPreview()
                    // Live TV set to play externally → the channel went to another app;
                    // don't mount the fullscreen player over it.
                    if (playerMode != PlayerMode.MINI && !liveVm.externalPlayerOn.value) playerMode = PlayerMode.FULLSCREEN
                }
                val guidePlayCatchup: (ChannelEntity, app.done.dynamic.core.database.entity.EpgProgrammeEntity) -> Unit = { ch, prog ->
                    restoreFocus = false
                    liveVm.playCatchupProgramme(ch, prog)
                    zapSource = MainSection.LIVE_TV
                    homeVm.stopPreview()
                    if (playerMode != PlayerMode.MINI) playerMode = PlayerMode.FULLSCREEN
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .then(
                            Modifier
                                .padding(top = 0.dp)
                                .focusRequester(contentAreaFocus)
                                .focusRestorer()
                                .focusGroup(),
                        ),
                ) {
                    when {
                        extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.MY_LIST -> {
                            val myListVm: app.done.dynamic.features.more.MoreCountsViewModel = org.koin.androidx.compose.koinViewModel()
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color.Black)
                                    .padding(horizontal = 56.mpx, vertical = 14.mpx)
                                    .onFocusChanged { if (it.hasFocus) focusedLayer = ShellLayer.CONTENT }
                                    .focusGroup(),
                            ) {
                                app.done.dynamic.features.more.FavouritesPage(
                                    vm = myListVm,
                                    setEntry = { myListEntry = it },
                                    onPlayChannel = { id -> scope.launch { if (liveVm.ensurePlayingByIdAsync(id)) openFullscreen(MainSection.LIVE_TV) } },
                                    onPlayMovie = { id ->
                                        myListReturn = MainSection.MOVIES
                                        myListDetailSeen = false
                                        extraTab = null
                                        restoreFocus = false
                                        movieVm.openMovieById(id)
                                        onSelectSection(MainSection.MOVIES)
                                    },
                                    onOpenSeries = { id ->
                                        myListReturn = MainSection.SERIES
                                        myListDetailSeen = false
                                        extraTab = null
                                        restoreFocus = false
                                        seriesVm.openSeriesById(id)
                                        onSelectSection(MainSection.SERIES)
                                    },
                                )
                            }
                        }

                        extraTab == app.done.dynamic.features.shell.components.ShellExtraTab.RADIO -> app.done.dynamic.features.live.RadioScreen(
                            vm = liveVm,
                            onPlayStation = { station, _ ->
                                liveVm.playRadioInPlace(station)
                            },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            onEntryHook = { radioEntry = it },
                            modifier = Modifier.fillMaxSize(),
                        )

                        // More — the hub the rail's last item opens. Settings is a row in it.
                        selectedSection == MainSection.MORE -> app.done.dynamic.features.more.MoreScreen(
                            profileName = profileName.ifBlank { stringResource(R.string.common_own_tv_user) },
                            playlistLabel = playlistLabel,
                            avatarId = avatarId,
                            avatarPath = avatarPath,
                            onSwitchProfile = onSwitchProfile,
                            onPickAvatar = { showAvatarPicker = true },
                            onOpenSettings = { group, search ->
                                settingsReturnSection = MainSection.MORE
                                settingsStart = app.done.dynamic.features.shell.components.SettingsStart(group, search)
                                onSelectSection(MainSection.SETTINGS)
                            },
                            // The same paths Home uses, so the engine ladder, resume and Continue all apply.
                            onPlayChannel = { id -> scope.launch { if (liveVm.ensurePlayingByIdAsync(id)) openFullscreen(MainSection.LIVE_TV) } },
                            onPlayMovie = { id, pos -> scope.launch { if (movieVm.playByIdAsync(id, pos) && !movieVm.externalPlayerOn.value) openFullscreen(MainSection.MOVIES) } },
                            onPlayEpisode = { seriesId, epId, pos -> scope.launch { if (seriesVm.playFromHomeAsync(seriesId, epId, pos) && !seriesVm.externalPlayerOn.value) openFullscreen(MainSection.SERIES) } },
                            onOpenSeries = { id -> seriesVm.openSeriesById(id); restoreFocus = true; onSelectSection(MainSection.SERIES) },
                            onPlayRadio = { st -> extraTab = app.done.dynamic.features.shell.components.ShellExtraTab.RADIO; liveVm.playRadioInPlace(st) },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            onEntryHook = { moreEntry = it },
                            restoreFocus = restoreFocus,
                            onRestored = { restoreFocus = false },
                            modifier = Modifier
                                .fillMaxSize()
                                .onFocusChanged { if (it.hasFocus) focusedLayer = ShellLayer.CONTENT }
                                .focusGroup(),
                        )

                        selectedSection == MainSection.SETTINGS -> app.done.dynamic.features.settings.lock.SettingsPinGate(onDismiss = { settingsStart = null; openEpgAdd = false; restoreFocus = true; onSelectSection(shellVm.sectionToLeaveLockedSettings()) }) { SettingsScreen(
                            themeMode = themeMode,
                            uiZoomPercent = uiZoomPercent,
                            onSetZoom = onSetZoom,
                            fontCustomization = fontCustomization,
                            onSetFontCustomization = onSetFontCustomization,
                            onOpenPlaylist = {},
                            // Back from Settings root returns cleanly to the unified Settings submenu.
                            onBack = exitSettingsToMenu,
                            openEpgAdd = openEpgAdd,
                            onEpgAddConsumed = { openEpgAdd = false },
                            start = settingsStart,
                            onStartConsumed = { settingsStart = null },
                            onOpenSportsTeam = {},
                            modifier = Modifier
                                .fillMaxSize()
                                .onFocusChanged { if (it.hasFocus) focusedLayer = ShellLayer.CONTENT }
                                .focusGroup(),
                        ) }

                        selectedSection == MainSection.HOME -> HomeScreen(
                            vm = homeVm,
                            movieVm = movieVm,
                            seriesVm = seriesVm,
                            // Skip the fullscreen player when the global external-player toggle is on
                            // (mounting it spins up mpv even though playback went to the external app).
                            onPlayMovie = { id, pos -> scope.launch { if (movieVm.playByIdAsync(id, pos) && !movieVm.externalPlayerOn.value) openFullscreen(MainSection.MOVIES) } },
                            onPlayEpisode = { seriesId, epId, pos -> scope.launch { if (seriesVm.playFromHomeAsync(seriesId, epId, pos) && !seriesVm.externalPlayerOn.value) openFullscreen(MainSection.SERIES) } },
                            onPlayChannel = { id, zap -> scope.launch { if (liveVm.ensurePlayingByIdAsync(id, zap)) openFullscreen(MainSection.LIVE_TV) } },
                            onActivateTrending = { selected, onUnavailable ->
                                scope.launch {
                                    when (val current = homeVm.revalidateTrendingItem(selected)) {
                                        is TrendingHomeItem.Movie -> {
                                            val played = movieVm.playByIdAsync(current.movie.id)
                                            if (!played) onUnavailable()
                                            else if (!movieVm.externalPlayerOn.value) openFullscreen(MainSection.MOVIES)
                                        }
                                        is TrendingHomeItem.Series -> {
                                            seriesVm.openSeries(current.series)
                                            restoreFocus = true
                                            onSelectSection(MainSection.SERIES)
                                        }
                                        null -> onUnavailable()
                                    }
                                }
                            },
                            onOpenMovie = { movie ->
                                restoreFocus = false
                                movieVm.openMovie(movie)
                                onSelectSection(MainSection.MOVIES)
                            },
                            onOpenSeries = { series ->
                                seriesVm.openSeries(series)
                                restoreFocus = true
                                onSelectSection(MainSection.SERIES)
                            },
                            onOpenTrendingSearch = { query ->
                                searchVm.setQuery(query)
                                trendingSearchActive = true
                                restoreTrendingSearchFocus = false
                                searchTakesFocus = true
                                onSelectSection(MainSection.SEARCH)
                            },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            restoreFocus = restoreFocus,
                            restoreTrendingSearchFocus = restoreTrendingSearchFocus,
                            onRestored = {
                                restoreFocus = false
                                restoreTrendingSearchFocus = false
                            },
                            previewEnabled = playerMode == PlayerMode.NONE,
                            firstRowFocusRequester = homeFirstRowFocus,
                            // Beside the resting capsule; a docked rail already reserves its own width.
                            onEntryHook = { homeEntry = it },
                            onOpenMatch = {},
                            contentStart = 64.mpx,
                            autoFocusToken = sectionAutoFocusToken,
                            onHeaderVisibleChange = { visible -> hideTopHeader = !visible },
                            modifier = Modifier.fillMaxSize(),
                        )

                        selectedSection == MainSection.SEARCH -> SearchScreen(
                            vm = searchVm,
                            liveVm = liveVm,
                            previewEnabled = playerMode == PlayerMode.NONE,
                            // OK on a result goes to it and Back comes back here once
                            // (searchReturn). The series page is the same SeriesViewModel the Series
                            // section shows; a channel or movie is revealed in its own category.
                            onOpenSeries = { series ->
                                seriesVm.openSeries(series)
                                searchReturn = MainSection.SERIES
                                onSelectSection(MainSection.SERIES)
                            },
                            onGoToChannel = { ch ->
                                restoreFocus = false
                                if (liveView == app.done.dynamic.core.settings.SettingsRepository.LiveView.GUIDE) {
                                    liveVm.setLiveView(app.done.dynamic.core.settings.SettingsRepository.LiveView.LIST)
                                }
                                liveVm.revealChannel(ch)
                                searchReturn = MainSection.LIVE_TV
                                onSelectSection(MainSection.LIVE_TV)
                            },
                            onGoToMovie = { movie ->
                                restoreFocus = false
                                movieVm.openMovie(movie)
                                searchReturn = MainSection.MOVIES
                                onSelectSection(MainSection.MOVIES)
                            },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            returnToHomeOnBack = trendingSearchActive,
                            onReturnToHome = {
                                trendingSearchActive = false
                                restoreTrendingSearchFocus = true
                                restoreFocus = false
                                onSelectSection(MainSection.HOME)
                            },
                            focusOnOpen = searchTakesFocus,
                            onEntryHook = { searchEntry = it },
                            modifier = Modifier.fillMaxSize(),
                        )

                        selectedSection == MainSection.LIVE_TV -> LiveScreen(
                            onFullscreen = { openFullscreen() },
                            onOpenGuide = { onSelectSection(MainSection.EPG) },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            previewEnabled = playerMode == PlayerMode.NONE,
                            restoreFocus = restoreFocus,
                            onRestored = { restoreFocus = false },
                            onEntryHook = { guideEntry = it },
                            modifier = Modifier.fillMaxSize(),
                        )

                        selectedSection == MainSection.MOVIES -> MoviesScreen(
                            onFullscreen = { openFullscreen() },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            restoreFocus = restoreFocus,
                            onRestored = { restoreFocus = false },
                            onEntryHook = { vodEntry = it },
                            onFocusHeader = focusRail,
                            autoFocusToken = sectionAutoFocusToken,
                            onHeaderVisibleChange = { visible -> hideTopHeader = !visible },
                            modifier = Modifier.fillMaxSize(),
                        )

                        selectedSection == MainSection.SERIES -> SeriesScreen(
                            onFullscreen = { openFullscreen() },
                            onChildFocused = { focusedLayer = ShellLayer.CONTENT },
                            restoreFocus = restoreFocus,
                            onRestored = { restoreFocus = false },
                            onEntryHook = { vodEntry = it },
                            onFocusHeader = focusRail,
                            autoFocusToken = sectionAutoFocusToken,
                            onHeaderVisibleChange = { visible -> hideTopHeader = !visible },
                            modifier = Modifier.fillMaxSize(),
                        )

                        selectedSection == MainSection.DOWNLOADS || selectedSection == MainSection.SPORTS -> Unit

                        selectedSection == MainSection.EPG -> EpgScreen(
                            onFullscreen = { openFullscreen(MainSection.LIVE_TV) },
                            onPlayChannel = guidePlayChannel,
                            onPlayCatchup = guidePlayCatchup,
                            previewEnabled = playerMode == PlayerMode.NONE,
                            onEntryHook = { guideEntry = it },
                            onAddEpg = { openEpgAdd = true; onSelectSection(MainSection.SETTINGS) },
                            restoreFocus = restoreFocus,
                            onRestored = { restoreFocus = false },
                            modifier = Modifier
                                .fillMaxSize()
                                .onFocusChanged { if (it.hasFocus) focusedLayer = ShellLayer.CONTENT }
                                .focusGroup(),
                        )

                    }
                }
            }
          }
          if (overlayHeaderOverContent && showHeaderNow) {
              Box(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
                  transparentHeaderBar()
              }
          }
          }
        }
        }
        }
        if (sideMenuOpen && playerMode == PlayerMode.NONE) {
            app.done.dynamic.features.shell.components.DOneSideMenuDrawer(
                selected = selectedSection,
                extraTab = extraTab,
                visibleSections = effectiveVisibleSections,
                hasRadio = hasRadioStations,
                startInSettings = sideMenuStartInSettings,
                settingsOnly = inHub,
                activeSettingsGroup = lastSettingsGroup,
                onOpenHub = {
                    sideMenuOpen = false
                    sideMenuStartInSettings = false
                    extraTab = null
                    settingsOpenedFromHub = false
                    inHub = true
                },
                onSelectSection = { section ->
                    sideMenuOpen = false
                    sideMenuStartInSettings = false
                    extraTab = null
                    inHub = false
                    if (section == MainSection.SEARCH) {
                        searchVm.setQuery("")
                        searchTakesFocus = true
                    }
                    selectFromNav(section)
                },
                onSelectExtraTab = { tab ->
                    sideMenuOpen = false
                    sideMenuStartInSettings = false
                    inHub = false
                    extraTab = tab
                },
                onOpenSettingsGroup = openSettingsGroupFromMenu,
                onExitApp = { showExit = true },
                onDismiss = {
                    sideMenuOpen = false
                    sideMenuStartInSettings = false
                    if (inHub) {
                        scope.launch {
                            withFrameNanos { }
                            runCatching { shellContentFocus.requestFocus() }
                        }
                    } else {
                        focusRail()
                    }
                },
                modifier = Modifier.fillMaxSize().padding(horizontal = safeH, vertical = safeV),
            )
        }
        // Ambient glow aura removed in D ONE for cleaner rendering and lower GPU overdraw.
      }

      // Unobtrusive background-sync pill (bottom middle): visible while any catalog sync runs —
      // backgrounded first import, remainder worker, auto refresh — but never over fullscreen video.
      if (playerMode != PlayerMode.FULLSCREEN && !silentSyncMode) {
          app.done.dynamic.features.shell.components.SyncStatusPill(modifier = Modifier.align(Alignment.BottomCenter))
      }

      // Player surface — hoisted so it persists across fullscreen <-> mini (same call site = the
      // SurfaceView isn't recreated when docking/expanding, so playback never blips). NOT composed in
      // AUDIO mode: there's no video surface — audio plays and the top-bar now-playing bar drives it.
      if (playerMode == PlayerMode.FULLSCREEN || playerMode == PlayerMode.MINI) {
        val isFull = playerMode == PlayerMode.FULLSCREEN
        Box(
            modifier = (if (isFull || inPip) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                // Dynamic docked size/position: a screen-width fraction at the chosen corner/edge, so it
                // scales with the panel + UI zoom (never a fixed-size box).
                Modifier.align(miniPos.alignment).padding(24.dp)
                    .fillMaxWidth(app.done.dynamic.core.player.MiniPlayerSize.fraction(miniSizePct)).aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp)).background(Color.Black)
            }).then(pipSource),
        ) {
            // "Promote Preview": a Live channel playing on ExoPlayer renders the ExoPlayer surface — in BOTH
            // full-screen AND the docked mini-player (same call site = the surface persists across dock/
            // expand, so playback never blips). Everything else (mpv) renders mpv's surface.
            if (liveOnExo) {
                app.done.dynamic.player.ExoPreviewSurface(
                    engine = liveVm.previewEngine, modifier = Modifier.fillMaxSize(),
                    keepAwake = true, autoFrameRate = isFull && !inPip && autoFrameRateLive,
                )
            } else {
                MpvVideoSurface(
                    player = player, modifier = Modifier.fillMaxSize(),
                    autoFrameRateFilms = isFull && !inPip && autoFrameRateFilms,
                    autoFrameRateLive = isFull && !inPip && autoFrameRateLive,
                    afrMatchResolution = afrMatchResolution, afrHoldSecs = afrPauseSecs,
                )
            }
            // The item has no video track of its own (a radio channel, a music-only "movie"). Playing it is
            // correct — but a black screen with sound reads as a broken player, so name what is happening.
            // Read from whichever engine is on screen; only ever composed when there is no video to lose.
            val audioOnlyMedia by if (liveOnExo) {
                liveVm.previewEngine.audioOnlyMedia.collectAsStateWithLifecycle()
            } else {
                player.audioOnlyMedia.collectAsStateWithLifecycle()
            }
            val activeIcyTitle by if (liveOnExo) {
                liveVm.previewEngine.icyTitle.collectAsStateWithLifecycle()
            } else {
                player.icyTitle.collectAsStateWithLifecycle()
            }
            if (audioOnlyMedia && !inPip && !isFull) {
                app.done.dynamic.player.AudioOnlyBadge(modifier = Modifier.fillMaxSize(), compact = true)
            }
            // Direct render mode: mpv can't draw subtitles on the decoder-owned surface — the app does.
            // Also drawn docked: the mini-player is a real watching mode for a subtitled film, and
            // dropping the only line of dialogue there made subtitles look broken. Scaled to the box.
            if (!liveOnExo && !inPip) {
                app.done.dynamic.player.SubtitleOverlay(
                    player = player, modifier = Modifier.fillMaxSize(),
                    // Tied to the chosen mini size, but nudged up and floored: a strictly proportional
                    // line would be unreadable in the smallest box.
                    sizeScale = if (isFull) 1f else {
                        (app.done.dynamic.core.player.MiniPlayerSize.fraction(miniSizePct) * 1.5f).coerceIn(0.35f, 0.7f)
                    },
                )
            }
            // The switch for what is on screen: Live TV's for a channel, films and series' otherwise.
            val afrLive = liveOnExo || player.isLiveContent
            val autoFrameRate = if (afrLive) autoFrameRateLive else autoFrameRateFilms
            if (isFull && !inPip && !autoFrameRate && !afrPrompted) {
                // Frame rate of whichever engine is on screen. On the mpv side this is what the direct
                // path judders on; on Exo it now survives "Measured stream stats" being off.
                val activeFps by if (liveOnExo) {
                    liveVm.previewEngine.videoFps.collectAsStateWithLifecycle()
                } else {
                    player.videoFps.collectAsStateWithLifecycle()
                }
                app.done.dynamic.player.AutoFrameRatePrompt(
                    fps = activeFps,
                    afrEnabled = autoFrameRate,
                    alreadyPrompted = afrPrompted,
                    // Mark it answered on BOTH paths. Enabling only set the setting, so a user who later
                    // turned Auto frame rate back off was offered the "once ever" suggestion all over again.
                    onEnable = {
                        scope.launch {
                            if (afrLive) settingsRepo.setAutoFrameRateLive(true) else settingsRepo.setAutoFrameRateFilms(true)
                            settingsRepo.setAutoFrameRatePrompted()
                        }
                    },
                    onDismiss = { scope.launch { settingsRepo.setAutoFrameRatePrompted() } },
                )
            }
            if (isFull && !inPip) {
                // Engine state still distinguishes the live edge from catch-up/archive playback for
                // controls such as direct number tuning. It must not gate the physical CH keys below.
                val isLiveStream = liveOnExo || (zapSource == MainSection.LIVE_TV && !catchupActive) || player.isLiveContent
                // Dedicated CH+/CH- belong to a Live TV/catch-up player for its whole lifetime. Do not
                // derive this callback from the active engine or current list readiness: both legitimately
                // go through short false/empty windows during startup and ExoPlayer/mpv handoffs. Browse
                // panels keep their configurable paging because PlayerHud exists only in full-screen here.
                val zap: ((Int) -> Unit)? =
                    if (zapSource == MainSection.LIVE_TV) liveVm::zap else null
                // Live rewind controls apply to a Live-TV channel (live OR its timeshift archive).
                val isLiveChannel = zapSource == MainSection.LIVE_TV
                // ...but NOT to a catch-up archive programme. That's VOD-style playback of a past
                // programme, so it gets the VOD engine toggle (reloads the same archive URL at the same
                // position on the other engine) rather than Live TV's compatibility toggle, which would
                // re-tune the live stream and jump the user to the current programme.
                val isTunedLive = isLiveChannel && !catchupActive
                val showOtherChannels = false
                val archiveHasGuide by produceState(false, previewChannel?.id, catchupActive) {
                    value = catchupActive || previewChannel?.takeIf { it.catchup }?.let { liveVm.hasGuideData(it) } == true
                }
                var archiveFor by remember { mutableStateOf<app.done.dynamic.core.database.entity.ChannelEntity?>(null) }
                var archiveFocusMs by remember { mutableStateOf<Long?>(null) }
                val playingSeriesEpisodes by seriesVm.playingEpisodes.collectAsStateWithLifecycle()
                val playingSeriesEpProgress by seriesVm.playingEpisodeProgress.collectAsStateWithLifecycle()
                val playingSeriesCompletedIds by seriesVm.playingCompletedEpisodeIds.collectAsStateWithLifecycle()
                val activePlayerMeta by (if (liveOnExo) liveVm.previewEngine else mpvEngine).currentMeta.collectAsStateWithLifecycle()
                val currentPlayingEpisode = remember(activePlayerMeta, playingSeriesEpisodes, zapSource) {
                    if (zapSource != MainSection.SERIES) null
                    else seriesVm.playingEpisode()
                        ?: playingSeriesEpisodes.firstOrNull {
                            it.seasonNumber == activePlayerMeta.seasonNumber && it.episodeNumber == activePlayerMeta.episodeNumber
                        }
                }
                val hudVodPlot = when (zapSource) {
                    MainSection.MOVIES -> playingMovie?.plot?.takeIf { it.isNotBlank() }
                    MainSection.SERIES -> currentPlayingEpisode?.plot?.takeIf { it.isNotBlank() }
                        ?: playingSeries?.plot?.takeIf { it.isNotBlank() }
                    else -> null
                }
                val hudVodArtwork = when (zapSource) {
                    MainSection.MOVIES -> playingMovie?.posterUrl?.takeIf { it.isNotBlank() }
                        ?: playingMovie?.backdropUrl?.takeIf { it.isNotBlank() }
                    MainSection.SERIES -> currentPlayingEpisode?.imageUrl?.takeIf { it.isNotBlank() }
                        ?: currentPlayingEpisode?.let { app.done.dynamic.core.parser.OtvMetadataStore.findByStreamUrl(it.streamUrl)?.backdropUrl }
                        ?: playingSeries?.backdropUrl?.takeIf { it.isNotBlank() }
                        ?: playingSeries?.posterUrl?.takeIf { it.isNotBlank() }
                    else -> null
                }
                val hudVodLandscape = zapSource == MainSection.SERIES && (
                    !currentPlayingEpisode?.imageUrl.isNullOrBlank() ||
                        !playingSeries?.backdropUrl.isNullOrBlank()
                    )
                val hudVodYear = when (zapSource) {
                    MainSection.MOVIES -> playingMovie?.year
                    MainSection.SERIES -> playingSeries?.year
                    else -> null
                }
                val hudVodRating = when (zapSource) {
                    MainSection.MOVIES -> playingMovie?.rating
                    MainSection.SERIES -> playingSeries?.rating
                    else -> null
                }
                val exoSwVideo by liveVm.previewEngine.softwareVideoMode.collectAsStateWithLifecycle()
                val tvSeqNumbers by liveVm.tvDisplayNumbers.collectAsStateWithLifecycle()
                val nextSeriesEpisode = remember(zapSource, currentPlayingEpisode?.id, playingSeriesEpisodes) {
                    if (zapSource != MainSection.SERIES || currentPlayingEpisode == null) null
                    else {
                        val ordered = playingSeriesEpisodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                        val idx = ordered.indexOfFirst { it.id == currentPlayingEpisode.id }
                        if (idx >= 0) ordered.getOrNull(idx + 1) else null
                    }
                }
                val nextSeriesEpArtwork = remember(nextSeriesEpisode?.id, playingSeries?.id) {
                    nextSeriesEpisode?.let { ep ->
                        ep.imageUrl?.takeIf { it.isNotBlank() }
                            ?: app.done.dynamic.core.parser.OtvMetadataStore.findByStreamUrl(ep.streamUrl)?.backdropUrl
                            ?: playingSeries?.backdropUrl
                    }
                }
                val nextSeriesEpTitle = remember(nextSeriesEpisode?.id) {
                    nextSeriesEpisode?.let { ep ->
                        "T${ep.seasonNumber} · E${ep.episodeNumber} — ${ep.name}"
                    }
                }
                val recommendedNextMovie by produceState<app.done.dynamic.core.database.entity.MovieEntity?>(
                    initialValue = null,
                    zapSource,
                    playingMovie?.id,
                ) {
                    val currentMovie = playingMovie
                    value = if (zapSource == MainSection.MOVIES && currentMovie != null) {
                        runCatching { movieVm.relatedMovies(currentMovie, limit = 6).firstOrNull() }.getOrNull()
                    } else null
                }
                val recommendedNextSeries by produceState<app.done.dynamic.core.database.entity.SeriesEntity?>(
                    initialValue = null,
                    zapSource,
                    playingSeries?.id,
                ) {
                    val currentSeries = playingSeries
                    value = if (zapSource == MainSection.SERIES && currentSeries != null) {
                        runCatching { seriesVm.relatedSeries(currentSeries, limit = 6).firstOrNull() }.getOrNull()
                    } else null
                }
                PlayerHud(
                    player = if (liveOnExo || isTunedLive) liveVm.previewEngine else mpvEngine, // HUD drives the active engine without VOD flash
                    onBack = exitPlayer,
                    onPip = dockPlayer, // PiP/dock works for live on either engine now
                    onAudioMode = toAudioMode,
                    // The channel-list overlay draws ABOVE the HUD; while it's open the HUD goes inert so
                    // its hide/error focus grabs can't yank D-pad focus off the overlay.
                    inert = showChannelList || showTransparentGuide || showHistoryList || showCategoryBrowser || showSubtitleSearch || showLocalSubPicker || showFolderSubs || showSubFolderPicker || showOtherChannels || archiveFor != null,
                    onChannelUp = zap?.let { z -> { z(-1) } },
                    onChannelDown = zap?.let { z -> { z(1) } },
                    onOpenChannelList = if (isTunedLive && liveCanZap) { { showTransparentGuide = false; showChannelList = true } } else null,
                    // Live channels only, and only once Multiview is switched on: the channel on screen
                    // becomes tile 1 and the grid takes over. Everything it needs is already tuned.
                    onMultiview = null,
                    onRecordThis = null,
                    recordingThis = playerRecording != null,
                    onOpenHistoryList = if (isTunedLive) { { showHistoryList = true } } else null,
                    onRewindLive = if (isTunedLive && canRewindLive) liveVm::rewindLive else null,
                    onForwardLive = if (isTunedLive) liveVm::forwardLive else null,
                    onGoToLive = if (isTunedLive) liveVm::goToLive else null,
                    onScrubLive = if (isTunedLive && canRewindLive) liveVm::scrubLive else null,
                    // Only collected where there is a timeline to draw them on.
                    liveProgrammes = if (isTunedLive && canRewindLive) timelineProgrammes else emptyList(),
                    liveGaps = liveVm::timeshiftGaps,
                    // "Go back to…" is the provider archive's: a copy saved on this device rewinds with the
                    // bar and the buttons, and must not show a catch-up control on a channel without catch-up.
                    jumpBackOptions = if (isTunedLive && previewChannel?.catchup == true) liveVm::currentJumpOptions else null,
                    onJumpBack = if (isTunedLive && previewChannel?.catchup == true) liveVm::jumpBackTo else null,
                    // False when the channel has no guide: the HUD then opens "Go back to…" as before.
                    onOpenArchive = if ((isTunedLive || catchupActive) && previewChannel?.catchup == true) {
                        {
                            val ch = previewChannel
                            if (ch != null && (catchupActive || liveVm.hasGuideData(ch))) {
                                archiveFocusMs = liveVm.currentCatchupProgrammeStartMs(); archiveFor = ch; true
                            } else false
                        }
                    } else null,
                    catchupOpensArchive = archiveHasGuide,
                    onPreviousChannel = if (isTunedLive && previousLiveChannel != null) liveVm::previousChannel else null,
                    jumpBackWindowSec = if (isTunedLive && previewChannel?.catchup == true) liveVm::currentCatchupWindowSec else null,
                    jumpBackProgrammeStart = if (isTunedLive && previewChannel?.catchup == true) liveVm::currentProgrammeStart else null,
                    // Non-null only while an archive is on screen, so movies, episodes and live TV get
                    // the single real clock and catch-up gets the pair.
                    watchingWallMs = { watchingWallState.value },
                    // "End of programme" only at the live edge: rewound, the programme on air is not the one being watched.
                    sleepProgrammeEndMs = if (isTunedLive && !timeshifted) { { liveVm.nowNext.value?.now?.stopMs } } else null,
                    liveLeftRightRewinds = liveLeftRightRewinds,
                    timeshiftOffsetSec = if (isTunedLive) { { timeshiftOffsetState.value } } else null,
                    onTuneToNumber = if (app.done.dynamic.player.numberKeysTune(directTuneEnabled, playerRemoteOptions) && isTunedLive && isLiveStream && !timeshifted && previewChannel != null) liveVm::tuneByNumber else null,
                    directTuneContextKey = previewChannel?.id ?: 0L,
                    remoteOptions = playerRemoteOptions,
                    // Video decoder toggle (Hardware / Software): on DRM channels switches ExoPlayer's own
                    // HW/SW video decoder; on non-DRM live channels toggles ExoPlayer HW <-> compat mode.
                    compatMode = if (isTunedLive) {
                        if (previewChannel?.drmConfig != null) exoSwVideo else (!liveOnExo || exoSwVideo)
                    } else null,
                    onToggleCompatMode = if (isTunedLive && (!timeshifted || onLocalCopy)) {
                        if (previewChannel?.drmConfig != null) liveVm.previewEngine::toggleVideoDecoderMode
                        else liveVm::toggleForceMpv
                    } else null,
                    // VOD engine toggle (movies/series only — live and catch-up channels keep their own
                    // engine handling above): flip the current item between mpv and ExoPlayer.
                    vodOnExo = if (!isLiveStream && !isTunedLive) vodExoActive else null,
                    onToggleVodEngine = if (!isLiveStream && !isTunedLive) player::toggleVodEngine else null,
                    // ADD SUBTITLES entry: movies/episodes only, and only when the play path set an
                    // item context. Opens the OpenSubtitles search overlay below.
                    onSearchSubtitles = if (!isLiveStream && !isLiveChannel && subtitleContext != null) {
                        { showSubtitleSearch = true }
                    } else null,
                    // Local subtitle file: same movie/episode gating, no account needed.
                    onSelectLocalSubtitle = if (!isLiveStream && !isLiveChannel && subtitleContext != null) {
                        { showLocalSubPicker = true }
                    } else null,
                    // Subtitles from the chosen folder: the folder browser first while none is chosen.
                    onFindSubtitleInFolder = if (!isLiveStream && !isLiveChannel && subtitleContext != null) {
                        { if (subtitleFolder == null) showSubFolderPicker = true else showFolderSubs = true }
                    } else null,
                    // In-stream favorite toggle for the current channel/movie/series.
                    favorite = favActive,
                    onToggleFavorite = favToggle,
                    // Radio stations never show EPG cards or zapping guides
                    zapGuide = if (isLiveChannel && !(previewChannel != null && (radioChannels.any { it.id == previewChannel?.id } || previewChannel?.name?.contains("radio", ignoreCase = true) == true || previewChannel?.name?.contains("fm ", ignoreCase = true) == true || previewChannel?.name?.contains("am ", ignoreCase = true) == true))) {
                        {
                            val guide by liveVm.zapGuide.collectAsStateWithLifecycle()
                            app.done.dynamic.features.shell.components.ZapGuideLines(guide)
                        }
                    } else null,
                    zapChannel = if (isLiveChannel) {
                        previewChannel?.let { ch ->
                            val seqNum = tvSeqNumbers[ch.id] ?: ch.number
                            app.done.dynamic.player.DirectTuneChannelInfo(seqNum.takeIf { directTuneEnabled }, ch.name, ch.logoUrl)
                        }
                    } else null,
                    liveEpgNowNext = if (isLiveChannel && !(previewChannel != null && (radioChannels.any { it.id == previewChannel?.id } || previewChannel?.name?.contains("radio", ignoreCase = true) == true || previewChannel?.name?.contains("fm ", ignoreCase = true) == true || previewChannel?.name?.contains("am ", ignoreCase = true) == true))) {
                        val liveEpgSnap by liveVm.nowNext.collectAsStateWithLifecycle()
                        liveEpgSnap
                    } else null,
                    // Guide card for the playing channel (never for Radio stations).
                    liveEpgCard = if (isLiveChannel && !(previewChannel != null && (radioChannels.any { it.id == previewChannel?.id } || previewChannel?.name?.contains("radio", ignoreCase = true) == true || previewChannel?.name?.contains("fm ", ignoreCase = true) == true || previewChannel?.name?.contains("am ", ignoreCase = true) == true))) {
                        {
                            val epg by liveVm.nowNext.collectAsStateWithLifecycle()
                            val archiveEpg by liveVm.archiveNowNext.collectAsStateWithLifecycle()
                            val watching by liveVm.watchingWallMs.collectAsStateWithLifecycle()
                            // Stacked: what was on air at the replayed moment, then what is on air now.
                            // The live row is dimmed while an archive plays — it is context, not the
                            // thing being watched — and returns to full strength back at the live edge.
                            androidx.compose.foundation.layout.Column(
                                horizontalAlignment = androidx.compose.ui.Alignment.End,
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp),
                            ) {
                                if (watching != null) {
                                    app.done.dynamic.features.shell.components.LiveEpgCard(
                                        epg = archiveEpg,
                                        variant = app.done.dynamic.features.shell.components.EpgCardVariant.ARCHIVE,
                                        atMs = watching,
                                    )
                                }
                                app.done.dynamic.features.shell.components.LiveEpgCard(
                                    epg = epg,
                                    modifier = if (watching == null) Modifier else Modifier.alpha(0.55f),
                                )
                            }
                        }
                    } else null,
                    matchLine = null,
                    onOtherChannels = null,
                    otherChannelsCount = 0,
                    onToastOk = null,
                    // The channel's other versions, read when the button is pressed; a pick is an
                    // ordinary tune, the same as picking it in the channel list.
                    sources = previewChannel?.takeIf { isTunedLive }?.let { ch ->
                        app.done.dynamic.player.HudSources(load = { channelVersions.of(ch) }, playingId = ch.id, onPick = liveVm::ensurePlaying)
                    },
                    onOpenGuide = null,
                    recentChannels = if (isTunedLive) historyChannels else emptyList(),
                    recentNowPlaying = historyNowPlaying,
                    recentProgrammes = if (isTunedLive) overlayProgrammes else emptyMap(),
                    onSelectRecentChannel = if (isTunedLive) { { ch -> liveVm.ensurePlaying(ch) } } else null,
                    nextEpisodeArtworkUrl = nextSeriesEpArtwork,
                    nextEpisodeTitleOverride = nextSeriesEpTitle,
                    recommendedMovie = recommendedNextMovie,
                    onPlayRecommendedMovie = if (zapSource == MainSection.MOVIES) {
                        { rec -> movieVm.play(rec, 0L) }
                    } else null,
                    recommendedSeries = recommendedNextSeries,
                    onPlayRecommendedSeries = if (zapSource == MainSection.SERIES) {
                        { rec -> seriesVm.playFirstEpisode(rec) }
                    } else null,
                    vodPlot = hudVodPlot,
                    vodArtworkUrl = hudVodArtwork,
                    vodArtworkLandscape = hudVodLandscape,
                    vodYear = hudVodYear,
                    vodRating = hudVodRating,
                    vodEpisodes = if (zapSource == MainSection.SERIES) playingSeriesEpisodes else emptyList(),
                    vodEpisodeProgress = if (zapSource == MainSection.SERIES) playingSeriesEpProgress else emptyMap(),
                    vodCompletedEpisodeIds = if (zapSource == MainSection.SERIES) playingSeriesCompletedIds else emptySet(),
                    currentEpisodeId = currentPlayingEpisode?.id,
                    onSelectEpisode = if (zapSource == MainSection.SERIES) { { ep -> seriesVm.playEpisode(ep, 0) } } else null,
                    icyTitleOverride = activeIcyTitle,
                    vodSources = when (zapSource) {
                        MainSection.MOVIES -> playingMovie?.let { m ->
                            app.done.dynamic.core.parser.OtvMetadataStore.findForItem(m.streamUrl, m.name, "movie")?.videos.orEmpty()
                        }.orEmpty()
                        MainSection.SERIES -> currentPlayingEpisode?.let { ep ->
                            app.done.dynamic.core.parser.OtvMetadataStore.findForItem(ep.streamUrl, ep.name, "episode")?.videos.orEmpty()
                        }.orEmpty()
                        else -> emptyList()
                    },
                    currentVodUrl = player.currentMediaUrl,
                    onSelectVodSource = when (zapSource) {
                        MainSection.MOVIES -> playingMovie?.let { m -> { v -> movieVm.playVariant(m, v) } }
                        MainSection.SERIES -> currentPlayingEpisode?.let { ep -> { v -> seriesVm.playEpisodeVariant(ep, v) } }
                        else -> null
                    },
                    preferSdr = shellPreferSdr,
                    onTogglePreferSdr = { shellSettingsVm.setPreferSdr(!shellPreferSdr) },
                    forceRadioMode = isLiveChannel && previewChannel != null && (
                        radioChannels.any { it.id == previewChannel?.id } ||
                            app.done.dynamic.core.parser.OtvMetadataStore.isRadio(
                                previewChannel!!.sourceId,
                                previewChannel!!.remoteId,
                                previewChannel!!.streamUrl,
                            )
                        ),
                    radioStations = radioChannels,
                    radioFavoriteIds = liveFavoriteIds,
                    onSelectRadioStation = if (radioChannels.size > 1) { { st -> liveVm.watchFullscreen(st, radioChannels) } } else null,
                    modifier = Modifier.fillMaxSize().padding(horizontal = safeH, vertical = safeV),
                )

                archiveFor?.let { ch ->
                    app.done.dynamic.features.epg.ProgrammeDayPage(
                        vm = epgVm,
                        channel = ch,
                        focusStartMs = archiveFocusMs,
                        startDay = -1,
                        onWatch = { if (timeshifted || catchupActive) liveVm.goToLive() },
                        onPlayFromStart = { p -> liveVm.playCatchupProgramme(ch, p) },
                        onDismiss = { archiveFor = null },
                    )
                }

                // OpenSubtitles search overlay (movies/episodes) — drawn above the HUD; the HUD is inert
                // while it's open so the D-pad stays on the overlay.
                if (showSubtitleSearch) {
                    app.done.dynamic.features.subtitles.SubtitleSearchScreen(
                        onDismiss = { showSubtitleSearch = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Local subtitle-file picker — hosted in a Dialog window, so D-pad focus
                // can't fall through to the HUD behind; picking imports a managed UTF-8 copy and
                // attaches it live to whichever engine is playing.
                if (showLocalSubPicker) {
                    app.done.dynamic.ui.components.StorageBrowser(
                        title = stringResource(R.string.content_subtitle_select_file),
                        mode = app.done.dynamic.ui.components.BrowseMode.FILE,
                        fileExtensions = setOf("srt", "ass", "ssa", "vtt", "webvtt"),
                        onPick = { file ->
                            showLocalSubPicker = false
                            scope.launch {
                                runCatching { subtitleController.applyLocal(file) }
                                    .onFailure { e ->
                                        localSubToast.show(e.message ?: subtitleLoadFailed)
                                    }
                            }
                        },
                        onDismiss = { showLocalSubPicker = false },
                    )
                }
                if (showFolderSubs) {
                    app.done.dynamic.features.subtitles.FolderSubtitleScreen(
                        onChangeFolder = { showFolderSubs = false; showSubFolderPicker = true },
                        onFailed = { localSubToast.show(subtitleLoadFailed) },
                        onDismiss = { showFolderSubs = false },
                    )
                }
                if (showSubFolderPicker) {
                    app.done.dynamic.ui.components.StorageBrowser(
                        title = stringResource(R.string.player_subtitle_folder_choose),
                        mode = app.done.dynamic.ui.components.BrowseMode.FOLDER,
                        onPick = { dir ->
                            showSubFolderPicker = false
                            scope.launch {
                                settingsRepo.setSubtitleFolder(dir.absolutePath)
                                showFolderSubs = true
                            }
                        },
                        onDismiss = { showSubFolderPicker = false },
                    )
                }
                // Programme reminders: when one comes up, ask to switch, switch, or only say so (the
                // Programme reminders setting) — over whatever is on screen, the player included.
                val reminderManager = koinInject<app.done.dynamic.core.reminder.ReminderManager>()
                val reminderMode by settingsRepo.reminderMode.collectAsStateWithLifecycle(app.done.dynamic.core.settings.SettingsRepository.ReminderMode.ASK)
                val dueReminder = rememberDueReminder(activeProfileId)
                val watchReminder: (app.done.dynamic.core.database.entity.ReminderEntity) -> Unit = { r ->
                    scope.launch {
                        reminderManager.dismiss(r.id)
                        if (liveVm.ensurePlayingByIdAsync(r.channelId)) openFullscreen(MainSection.LIVE_TV)
                    }
                }
                val reminderText = dueReminder?.let { listOf(it.title, app.done.dynamic.features.epg.reminderEyebrow(it)).joinToString(" · ") }
                LaunchedEffect(dueReminder?.id, reminderMode) {
                    val r = dueReminder ?: return@LaunchedEffect
                    when (reminderMode) {
                        app.done.dynamic.core.settings.SettingsRepository.ReminderMode.SWITCH -> watchReminder(r)
                        app.done.dynamic.core.settings.SettingsRepository.ReminderMode.NOTIFY -> {
                            reminderText?.let(localSubToast::show)
                            reminderManager.dismiss(r.id)
                        }
                        app.done.dynamic.core.settings.SettingsRepository.ReminderMode.ASK -> Unit
                    }
                }
                if (dueReminder != null && reminderMode == app.done.dynamic.core.settings.SettingsRepository.ReminderMode.ASK) {
                    app.done.dynamic.features.epg.ReminderPrompt(
                        reminder = dueReminder,
                        onWatch = { watchReminder(dueReminder) },
                        onDismiss = { scope.launch { reminderManager.dismiss(dueReminder.id) } },
                    )
                }
                // Back on a channel whose saved copy was kept: continue from there, or stay live.
                val timeshiftResumeAt by liveVm.timeshiftResumeAt.collectAsStateWithLifecycle()
                if (isFull && timeshiftResumeAt != null) {
                    app.done.dynamic.ui.components.TimeshiftResumeDialog(
                        onResume = liveVm::resumeTimeshift,
                        onGoLive = liveVm::dismissTimeshiftResume,
                    )
                }
                // Left — channel list + optional Categories browser (ONLY when real group-title/Xtream categories exist,
                // excluding radios). Picking a channel closes both overlays and syncs the category for list & transparent guide!
                if (showChannelList && isLiveChannel) {
                    val hasRealTvCategories = remember(browserRailItems) {
                        browserRailItems.any { it.key is LiveKey.Folder || it.key is LiveKey.Custom }
                    }
                    if (showCategoryBrowser && hasRealTvCategories) {
                        app.done.dynamic.features.shell.components.ChannelBrowserOverlay(
                            railItems = browserRailItems,
                            railCounts = browserRailCounts,
                            shownKey = peekKey,
                            channels = peekChannels,
                            channelsTitle = peekTitle,
                            playingId = previewChannel?.id,
                            entryChannelId = liveVm::peekEntryChannel,
                            onPickCategory = liveVm::peekCategory,
                            onFocusChannel = { liveVm.rememberPeekFocus(it.id) },
                            onWatch = { ch ->
                                lastChannelListFocusId = ch.id
                                liveVm.watchFromPeek(ch)
                                showChannelList = false
                            },
                            onDismiss = { liveVm.hideCategoryBrowser(); showChannelList = false },
                            onBackToList = { liveVm.hideCategoryBrowser() },
                            nowPlaying = overlayNowPlaying,
                            nowProgrammes = overlayProgrammes,
                            onMinute = liveVm::refreshNowPlaying,
                            favoriteIds = overlayFavoriteIds,
                            playlistMarks = overlayPlaylistMarks,
                            showNumbers = directTuneEnabled,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (zapChannels.isNotEmpty()) {
                        app.done.dynamic.features.shell.components.ChannelListOverlay(
                            channels = zapChannels,
                            currentId = previewChannel?.id,
                            initialFocusId = lastChannelListFocusId,
                            onFocusChannelChanged = { lastChannelListFocusId = it.id },
                            nowPlaying = overlayNowPlaying,
                            nowProgrammes = overlayProgrammes,
                            onMinute = liveVm::refreshNowPlaying,
                            favoriteIds = overlayFavoriteIds,
                            playlistMarks = overlayPlaylistMarks,
                            title = zapOverlayTitle,
                            showNumbers = directTuneEnabled,
                            onSelect = { liveVm.ensurePlaying(it); showChannelList = false },
                            onDismiss = { showChannelList = false },
                            onOpenCategories = if (hasRealTvCategories) { { liveVm.openChannelBrowser() } } else null,
                            onToggleFavorite = { liveVm.toggleFavorite(it) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                // Legacy duplicate in-player EPG overlay removed — unified into ChannelListOverlay.
                // Right — recently watched, to hop straight back to the previous channel.
                if (showHistoryList && isLiveChannel && historyChannels.isNotEmpty()) {
                    app.done.dynamic.features.shell.components.ChannelListOverlay(
                        channels = historyChannels,
                        currentId = previewChannel?.id,
                        nowPlaying = historyNowPlaying,
                        nowProgrammes = overlayProgrammes,
                        onMinute = liveVm::refreshNowPlaying,
                        favoriteIds = overlayFavoriteIds,
                        playlistMarks = overlayPlaylistMarks,
                        watchedAt = historyWatchedAt,
                        title = stringResource(R.string.content_category_recently_watched),
                        showNumbers = directTuneEnabled,
                        alignEnd = true,
                        onSelect = { liveVm.ensurePlaying(it); showHistoryList = false },
                        onDismiss = { showHistoryList = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (!inPip) {
                MiniPlayer(
                    player = if (liveOnExo) liveVm.previewEngine else mpvEngine,
                    onExpand = expandPlayer,
                    onClose = exitPlayer,
                    onCycleSize = { scope.launch { settingsRepo.setMiniPlayerSizePct(app.done.dynamic.core.player.MiniPlayerSize.next(miniSizePct)) } },
                    onCyclePosition = { scope.launch { settingsRepo.setMiniPlayerPosition(miniPos.next().name) } },
                    onAudioMode = toAudioMode,
                    entryFocusRequester = miniEntryFocus,
                    onBack = { runCatching { shellContentFocus.requestFocus() } },
                    modifier = Modifier.fillMaxSize().onFocusChanged { miniHasFocus = it.hasFocus },
                )
            }
        }
      }

    // The Settings PIN before a long-press change, when the Settings lock asks for it.
    app.done.dynamic.features.settings.lock.MenuChangeGateHost()
    if (showExit) {
        ExitDialog(onConfirm = onExitApp, onDismiss = { showExit = false })
    }
    if (showAvatarPicker) {
        AvatarPickerDialog(
                selectedId = avatarId,
                onSelect = onSetAvatar,
                customPath = avatarPath,
                onPickCustom = { showAvatarPicker = false; showAvatarChooser = true },
                onClearCustom = { onClearCustomAvatar(); showAvatarPicker = false },
                onDismiss = { showAvatarPicker = false },
        )
    }
    if (showAvatarChooser) {
        app.done.dynamic.features.profiles.ProfilePictureChooser(
                hasImage = avatarPath.isNotBlank(),
                onPicked = { file -> onSetCustomAvatar(file); showAvatarChooser = false },
                onClear = { onClearCustomAvatar(); showAvatarChooser = false },
                onDismiss = { showAvatarChooser = false },
            )
    }
    if (showPlaylistPicker) {
        app.done.dynamic.ui.components.OwnTVPopup(onDismissRequest = { showPlaylistPicker = false }, stageLayout = true) {
            app.done.dynamic.features.shell.components.StagePlaylistMenu(
                playlists = playlists,
                activeId = activePlaylistId,
                pillLabel = playlistLabel,
                pillBounds = playlistPillBounds,
                onSelect = onSelectPlaylist,
                onResync = { activePlaylist?.let { shellVm.resync(listOf(it)) } },
                onDismiss = { showPlaylistPicker = false },
            )
        }
    }

    // A Guide auto-match keeps running when the Guide is left, and its review waits there for the
    // Guide to come back — but finishing off the Guide said nothing at all. Say how it went, here
    // because this layer is on screen everywhere, the player included. Not on the Guide itself:
    // there the line beside the button, or the review window, already says it.
    val epgMatchToast = app.done.dynamic.ui.components.rememberInAppToast()
    val shellLiveView by liveVm.liveView.collectAsStateWithLifecycle()
    val guideOnScreen = playerMode != PlayerMode.FULLSCREEN &&
        (selectedSection == MainSection.EPG ||
            (selectedSection == MainSection.LIVE_TV && shellLiveView == app.done.dynamic.core.settings.SettingsRepository.LiveView.GUIDE))
    val currentGuideOnScreen by rememberUpdatedState(guideOnScreen)
    var finishedMatch by remember { mutableStateOf<app.done.dynamic.features.epg.EpgMatchSummary?>(null) }
    LaunchedEffect(epgVm) {
        epgVm.matchFinished.collect { if (!currentGuideOnScreen) finishedMatch = it }
    }
    finishedMatch?.let { summary ->
        val text = app.done.dynamic.features.epg.epgMatchSummaryText(summary)
        LaunchedEffect(summary) {
            epgMatchToast.show(text, durationMs = EPG_MATCH_TOAST_MS)
            finishedMatch = null
        }
    }
    app.done.dynamic.ui.components.InAppToast(epgMatchToast)

    // The shell's own notices — subtitle loads, a refused recording, the remote's Favorite and Record
    // keys, a film or catch-up that could not be opened — on this layer, which is on screen everywhere,
    // the player included. Drawn inside the full-screen player, they were lost on every other screen.
    // A catch-up pick that could not be resolved. Raised from Live TV wherever an archive URL comes
    // back null — "Watch from start", "Go back to…" and the external hand-off.
    val catchupUnavailable = stringResource(R.string.content_epg_catchup_unavailable)
    LaunchedEffect(liveVm) {
        liveVm.catchupUnavailable.collect { localSubToast.show(catchupUnavailable) }
    }
    // A film whose playable link the portal would not give: said, not a silent no-op. The full-screen
    // player was opened before the link was asked for and was never handed the film, so it still shows
    // the previous film's title, length and error — and Retry would play that film. Close it.
    val filmOpenFailed = stringResource(R.string.player_external_could_not_open)
    LaunchedEffect(movieVm) {
        movieVm.openFailed.collect {
            if (playerMode == PlayerMode.FULLSCREEN) exitPlayer()
            localSubToast.show(filmOpenFailed)
        }
    }
    val syncNotice by app.done.dynamic.core.parser.OtvMetadataStore.lastSyncNotice.collectAsStateWithLifecycle()
    LaunchedEffect(syncNotice) {
        val n = syncNotice ?: return@LaunchedEffect
        val parts = buildList {
            if (n.addedMovies > 0) add("+${n.addedMovies} películas")
            if (n.addedSeries > 0) add("+${n.addedSeries} series")
            if (n.addedChannels > 0) add("+${n.addedChannels} canales")
        }
        if (parts.isNotEmpty()) {
            localSubToast.show("Actualizado (${n.sourceName}): ${parts.joinToString(", ")}")
        }
        app.done.dynamic.core.parser.OtvMetadataStore.clearSyncNotice()
    }
    app.done.dynamic.ui.components.InAppToast(localSubToast)

        // Interrupted restore: the marker outlives the process, so if it's still set at launch
        // the last restore didn't complete. Acknowledging clears it.
        val restoreSettings = koinInject<app.done.dynamic.core.settings.SettingsRepository>()
    // The marker as this launch found it, not live: every local auto-sync import sets and clears it too.
    val incompleteRestore by produceState<String?>(null) { value = restoreSettings.restoreMarkerAtLaunch() }
    var restoreNoticeDismissed by remember { mutableStateOf(false) }
    incompleteRestore?.takeIf { !restoreNoticeDismissed }?.let { description ->
        val dismissRestoreNotice: () -> Unit = {
            restoreNoticeDismissed = true
            scope.launch { restoreSettings.dismissLaunchRestoreMarker() }
        }
        IncompleteRestoreDialog(
                description = description,
                onDismiss = dismissRestoreNotice,
            )
    }

        // Silently refresh Home once background catalog/EPG sync finishes (only when Library is open).
        val epgTracker = koinInject<app.done.dynamic.core.sync.EpgActivityTracker>()
        val activeEpgsNow by epgTracker.active.collectAsStateWithLifecycle()
        var hadBackgroundSync by remember { mutableStateOf(false) }
        LaunchedEffect(activeSyncsNow.isEmpty(), activeEpgsNow.isEmpty()) {
            if (activeSyncsNow.isNotEmpty() || activeEpgsNow.isNotEmpty()) {
                hadBackgroundSync = true
            } else if (hadBackgroundSync) {
                hadBackgroundSync = false
                movieVm.refreshCatalog()
                seriesVm.refreshCatalog()
                if (!inHub && selectedSection == MainSection.HOME) {
                    homeVm.refresh(activeProfileId)
                }
            }
        }

    }
    }
}

/** A goal toast stays this long. */
private const val GOAL_TOAST_MS = 8_000L

/** Long enough to read "Auto-matched 12 channels. 40 channels need review." from the sofa. */
private const val EPG_MATCH_TOAST_MS = 6_000L

/** The line under a rail item at Size = Extra wide; real data only, so most items can have none. */
@Composable
private fun railDetail(section: MainSection, d: RailDetails): String? = when (section) {
    MainSection.LIVE_TV -> d.lastChannel?.let { stringResource(R.string.shell_rail_detail_last, it) }
    MainSection.MOVIES -> d.resumeMovie?.let { stringResource(R.string.shell_rail_detail_resume, it) }
    MainSection.SERIES -> d.episode?.let { e ->
        val title = stringResource(R.string.shell_rail_detail_episode, e.series, stringResource(R.string.content_season_episode, e.season, e.episode))
        stringResource(if (e.resume) R.string.shell_rail_detail_resume else R.string.shell_rail_detail_next, title)
    }
    MainSection.DOWNLOADS -> if (d.downloading == 0) null else {
        val progress = d.downloadProgress?.let {
            java.text.NumberFormat.getPercentInstance(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).format(it)
        }
        if (progress == null) null
        else androidx.compose.ui.res.pluralStringResource(R.plurals.shell_rail_detail_downloads, d.downloading, d.downloading, progress)
    }
    MainSection.MORE -> stringResource(R.string.shell_rail_detail_more)
    else -> null
}



