package app.done.dynamic

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.room.useWriterConnection
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.android.ext.android.get
import org.koin.android.ext.android.inject
import org.koin.androidx.compose.koinViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import app.done.dynamic.core.database.DatabaseUpgrade
import app.done.dynamic.core.util.Perf
import app.done.dynamic.features.profiles.ProfileGate
import app.done.dynamic.features.profiles.ProfileGateSessionViewModel
import app.done.dynamic.features.profiles.ProfilesViewModel
import app.done.dynamic.features.shell.DOneShell
import app.done.dynamic.features.shell.ShellViewModel
import app.done.dynamic.ui.theme.BlurredBackdrop
import app.done.dynamic.ui.theme.LocalBackground
import app.done.dynamic.ui.theme.LocalBlurredBackdrop
import app.done.dynamic.ui.theme.LocalGlass
import app.done.dynamic.ui.theme.LocalUiFontScaleFactor
import app.done.dynamic.ui.theme.DOneTheme
import app.done.dynamic.core.theme.UiFontScale
import app.done.dynamic.core.theme.UiZoom

open class MainActivity : ComponentActivity() {
    companion object {
        private const val TAG = "OwnTVHome"

        /** Bounded wait for the startup database probe (see [probeDatabase]). */
        private const val DB_PROBE_TIMEOUT_MS = 5_000L

        /**
         * Hard ceiling on the splash. A stuck DataStore/profile read must never leave the user
         * staring at a static logo — past this the splash dismisses whatever the state is.
         *
         * Kept short deliberately: the old build drew its (blank) first frame at ~1.1s, so anything
         * beyond ~2s of splash is a perceived-responsiveness regression even though the app is doing
         * strictly less work than before.
         */
        private const val SPLASH_TIMEOUT_MS = 2_000L

        /**
         * How much longer, once the profile is known, the splash waits for the start-up screen. Home settles
         * at once, so only a start on the last channel ever waits; on a 55k-channel playlist on the TCL that
         * took 2.2–3.3 s from launch, and a shorter wait showed Home for a moment before Live TV or the Guide.
         */
        private const val STARTUP_SETTLE_TIMEOUT_MS = 3_000L
    }

    /**
     * False while the app has no destination to draw yet (active profile id unknown, or the
     * profile query has not returned on a cold start) — exactly the two `when` branches that used to
     * render a blank window. Latched true and never cleared, so a mid-session empty-profile window
     * during backup restore cannot bring the splash back; the foreground gate still refuses to
     * compose the shell until the loaded list and active-id check are valid.
     */
    @Volatile
    private var contentReady = false

    /**
     * Whether the shell has opened where the profile's start-up choice says (the TV Guide, Live TV, the
     * player...). The shell first composes on Home and applies that choice a moment later, so the splash
     * stays up until then and Home never flashes on the way. Owned by this activity, so a relaunch in a
     * process that is still alive waits again.
     */
    @Volatile
    private var startupSettled = false

    private val player: app.done.dynamic.player.DOnePlayer by inject()
    private val engines: app.done.dynamic.player.PlaybackEngines by inject()
    private val visibility: app.done.dynamic.core.player.PlaybackVisibilityWatch by inject()
    // Activity-scoped: the same instance Compose retrieves via koinViewModel() inside setContent.
    private val shellViewModel: ShellViewModel by viewModel()
    // The sole locale authority (SharedPreferences-backed; see docs/internationalization.md 0b).
    private val localeStore: app.done.dynamic.core.i18n.LocaleStore by inject()
    private val portalClient: app.done.dynamic.core.portal.PortalClient by inject()
    private val deviceModelLabel: String by lazy {
        listOfNotNull(
            android.os.Build.MANUFACTURER?.trim()?.takeIf { it.isNotBlank() },
            android.os.Build.MODEL?.trim()?.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" ")
    }

    /**
     * Wrap the Activity base with the selected locale so its own `Resources` resolve correctly —
     * Application wrapping alone leaves the Activity wrong, because
     * `ActivityThread.createBaseContextForActivity` never derives from the Application object
     * (see docs/internationalization.md 0b, "Both Application and Activity must wrap").
     */
    override fun attachBaseContext(newBase: android.content.Context) {
        val tag = app.done.dynamic.core.i18n.LocaleStore.from(newBase).readBlocking()
        super.attachBaseContext(app.done.dynamic.core.i18n.AppLocale.wrap(newBase, tag))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

    }

    /**
     * Left the app — Home, another app, exited, logged out, the picture-in-picture window closed, or the
     * television switched off while this activity kept running: stop playback and free the demuxer cache +
     * decoder buffers — holding them while invisible got the process LMK-killed on real TVs. Every engine:
     * mpv, the Live engine (its audio must stop too), each Multiview tile and the hero. The relock first: it
     * reads what is playing before the engines free it.
     *
     * Back: bring back what was freed — a VOD restored paused at its position, a live channel re-tuned to
     * the live edge — so Play resumes instead of sitting on a dead stream. No-op on a fresh launch. Not
     * before the relock check is done: what it found sealed must not come back first.
     */
    private val onVisibility: (Boolean) -> Unit = { visible ->
        if (visible) shellViewModel.afterSealCheck { engines.onAppForegrounded() }
        else { shellViewModel.relockCategories(); engines.onAppBackgrounded() }
    }

    override fun onStop() {
        super.onStop()
        // A picture-in-picture window only pauses the activity, so playback there never reaches this.
        if (!isChangingConfigurations) {
            visibility.activityStopped()
            if (app.done.dynamic.core.portal.PortalStore.isLinked) {
                app.done.dynamic.core.portal.PortalActivityState.markSuspended()
                portalClient.sendSuspendedAsync(BuildConfig.VERSION_NAME, deviceModelLabel)
            }
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroy() {
        visibility.removeListener(onVisibility)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
    }

    override fun onStart() {
        super.onStart()
        // Paired with onStop (see [onVisibility]); notably the TV screensaver, which kicks in during a long pause.
        visibility.activityStarted()
        app.done.dynamic.core.portal.PortalActivityState.notifyResumed()
        // Staleness-based auto refresh on resume (interval modes only — STARTUP is cold-start only). The
        // ViewModel throttles this internally so a quick toggle doesn't re-run the check.
        shellViewModel.checkAutoRefresh(includeStartup = false)
    }

    /**
     * Probe the database before anything touches it. Room opens lazily, so a failed migration would
     * otherwise surface as a random crash inside whichever coroutine queried first — and with the
     * destructive fallback gone that crash would repeat on every launch. Opening it here, on a
     * worker thread with a bounded wait, turns that into a deterministic recovery screen.
     *
     * On a healthy install this is a version check on an already-migrated file: milliseconds, and it
     * is work the first query would have done anyway. A timeout is treated as "healthy" so a slow
     * device never sits on a blank window.
     */
    private fun probeDatabase(): String? {
        var error: String? = null
        val worker = Thread {
            // Core configures a SQLiteDriver, and `openHelper` throws outright
            // once one is set. Opening a connection is what this probe was always really doing —
            // forcing Room to run the migration chain now rather than inside the first query.
            runCatching {
                kotlinx.coroutines.runBlocking {
                    get<app.done.dynamic.core.database.DOneDatabase>().useWriterConnection { }
                }
            }.onFailure { error = it.message ?: it.javaClass.simpleName }
        }
        worker.start()
        worker.join(DB_PROBE_TIMEOUT_MS)
        if (error != null) Log.e(TAG, "database probe failed: $error")
        return error
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be installed BEFORE super.onCreate() per the library's contract. It also applies
        // postSplashScreenTheme (Theme.DOne), so the activity ends up in the same theme as before.
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        app.done.dynamic.player.PlaybackUiPrefs.init(this)
        // v159: Picture-in-Picture eliminado.
        visibility.addListener(onVisibility)
        val splashDeadline = SystemClock.uptimeMillis() + SPLASH_TIMEOUT_MS
        var readyAt = 0L
        splash.setKeepOnScreenCondition {
            val now = SystemClock.uptimeMillis()
            // A database migration can run for a minute or more; its own screen explains the wait.
            if (DatabaseUpgrade.running.value) return@setKeepOnScreenCondition false
            if (!contentReady) return@setKeepOnScreenCondition now < splashDeadline
            if (readyAt == 0L) readyAt = now
            // Then until the shell is on the start-up screen, so Home does not flash first.
            !startupSettled && now < readyAt + STARTUP_SETTLE_TIMEOUT_MS
        }

        val dbError = probeDatabase()
        if (dbError != null) {
            contentReady = true // the recovery screen IS the destination — don't hold the splash over it
            startupSettled = true
            setContent {
                app.done.dynamic.features.recovery.DatabaseRecoveryScreen(
                    message = dbError,
                    onRetry = { recreate() },
                    onResetData = {
                        // Explicit, twice-confirmed user choice — the only thing that clears a
                        // database SQLite refuses to open. Never automatic: automatic deletion was a real bug once.
                        runCatching { deleteDatabase(app.done.dynamic.core.database.DOneDatabase.NAME) }
                        finishAffinity()
                    },
                )
            }
            return
        }
        Perf.stamp("db-probed") // main thread was blocked here: everything above is pre-composition
        setContent {
            // First composition pass — splits "process start → Compose is running" from
            // "Compose is running → the destination's data arrived".
            // Deliberately a Unit-returning remember: the point is the side effect happening DURING
            // the first composition pass. LaunchedEffect/SideEffect would run after it and measure
            // something else.
            @Suppress("RememberReturnType")
            remember { Perf.stamp("first-composition"); Unit }

            // Only a migration still running after a second gets the screen, so a quick one does not flash it.
            val migrating by DatabaseUpgrade.running.collectAsState()
            val showMigration by produceState(false, migrating) { value = false; if (migrating) { kotlinx.coroutines.delay(1_000); value = true } }
            if (migrating && showMigration) {
                app.done.dynamic.features.recovery.DatabaseMigrationScreen()
                return@setContent
            }

            // Hold the screen on while video is actually playing, so the TV screensaver doesn't
            // start mid-channel/episode; released when paused/stopped (then the screensaver is fine).
            // Buffering counts as playing: the screensaver timer runs from the last remote press, so
            // releasing for a one-second rebuffer deep into a film started the screensaver at once.
            val playing by player.isPlaying.collectAsStateWithLifecycle()
            val buffering by player.buffering.collectAsStateWithLifecycle()
            val failed by player.error.collectAsStateWithLifecycle()
            val keepAwake = (playing || buffering) && failed == null
            LaunchedEffect(keepAwake) {
                if (keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            val viewModel: ShellViewModel = koinViewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accent by viewModel.accent.collectAsStateWithLifecycle()
            val customAccent by viewModel.customAccent.collectAsStateWithLifecycle()
            val focusHighlight by viewModel.focusHighlight.collectAsStateWithLifecycle()
            val focusHighlightWidth by viewModel.focusHighlightWidth.collectAsStateWithLifecycle()
            val uiZoomPercent by viewModel.uiZoomPercent.collectAsStateWithLifecycle()
            val fontCustomization by viewModel.fontCustomization.collectAsStateWithLifecycle()
            val animationLevel = app.done.dynamic.core.theme.AnimationLevel.OFF
            // Always still the launch screen on Android 13+ (D ONE runs with global animations OFF).
            LaunchedEffect(Unit) {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    splashScreen.setSplashScreenTheme(R.style.Theme_DOne_Starting_Still)
                }
            }
            val glassConfig = app.done.dynamic.core.theme.GlassConfig(enabled = false)
            val background = app.done.dynamic.core.theme.BackgroundConfig(
                style = app.done.dynamic.core.theme.BackgroundStyle.PLAIN,
                accentLight = false,
            )
            val profileName by viewModel.profileName.collectAsStateWithLifecycle()
            val isKidsProfile by viewModel.isKidsProfile.collectAsStateWithLifecycle()
            val sourceSummary by viewModel.sourceSummary.collectAsStateWithLifecycle()
            val playlists by viewModel.playlists.collectAsStateWithLifecycle()
            val activePlaylistId by viewModel.activePlaylistId.collectAsStateWithLifecycle()

            val selectedSection by viewModel.selectedSection.collectAsStateWithLifecycle()
            val visibleSections by viewModel.visibleSections.collectAsStateWithLifecycle()
            val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
            val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

            val profilesVm: ProfilesViewModel = koinViewModel()
            val profileState by profilesVm.profileState.collectAsStateWithLifecycle()
            val profiles = (profileState as? app.done.dynamic.features.profiles.ProfileLoadState.Loaded)?.profiles.orEmpty()
            val profilesLoaded = profileState is app.done.dynamic.features.profiles.ProfileLoadState.Loaded
            // Activity-scoped gate/session state: configuration-only retention through the Activity's
            // ViewModelStore. Survives recreation (font scale, dark mode, a script-family language
            // switch) but is cleared on process death — an authentication result must never be restored
            // after a kill-and-restore, so there is deliberately no SavedStateHandle / rememberSaveable
            // (see docs/internationalization.md, "The profile gate: configuration-only retention").
            val gateSession: ProfileGateSessionViewModel = koinViewModel()
            val authenticatedProfileId = gateSession.authenticatedProfileId
            val addingProfile = gateSession.addingProfile
            val switchProfileRequested = gateSession.switchProfileRequested
            // The active id and the Room list are separate asynchronous streams. Neither one is a
            // launch decision by itself: an id >= 0 can point at a locked profile that Room has not
            // emitted yet, and a loaded empty list can be a restore/recovery window. The shell stays
            // out of the composition until the list is Loaded and the gate decision is complete.
            val loadedProfileId = activeProfileId
            val activeProfileKnown = loadedProfileId != null &&
                (loadedProfileId < 0L || profiles.any { it.id == loadedProfileId })
            // Authentication is profile-bound. Invalidate the old session before a changed active id
            // can become a shell destination (profile deletion, backup restore, or another writer).
            LaunchedEffect(loadedProfileId) {
                gateSession.invalidateIfNotProfile(loadedProfileId)
            }
            LaunchedEffect(loadedProfileId != null) {
                if (loadedProfileId != null) Perf.stamp("profile-id-loaded")
            }
            val shouldShowProfileGate = false
            // Keep the pure launch policy in the actual composition path as well as in its unit
            // tests. The policy checks the Room list, active-id membership, and authentication as
            // one decision; a future branch must not accidentally make the shell depend on only
            // one of the asynchronous inputs again.
            val gateRequired = false
            val authenticatedForActiveProfile = loadedProfileId != null &&
                authenticatedProfileId == loadedProfileId
            val shellReady = app.done.dynamic.features.profiles.shellMayCompose(
                profileState = profileState,
                activeProfileId = loadedProfileId,
                authenticatedProfileId = authenticatedProfileId,
                gateRequired = gateRequired,
            )
            // Back from a user-requested switch returns to the shell (the cold-start gate exits the app).
            BackHandler(enabled = switchProfileRequested && !addingProfile) {
                gateSession.cancelSwitchProfileRequest(loadedProfileId)
            }
            LaunchedEffect(profilesLoaded) {
                if (profilesLoaded) Perf.stamp("profiles-loaded")
            }
            val portalState by app.done.dynamic.core.portal.PortalStore.state.collectAsStateWithLifecycle()
            val onboardingSyncing by app.done.dynamic.core.portal.PortalStore.onboardingSyncing.collectAsStateWithLifecycle()
            val isPortalLinked = portalState.linked
            val showPortalWait = !isPortalLinked || onboardingSyncing
            val portalSyncManager = remember { org.koin.core.context.GlobalContext.get().get<app.done.dynamic.core.portal.PortalSyncManager>() }
            val portalScope = androidx.compose.runtime.rememberCoroutineScope()
            var lastResumePortalCheckMs by remember { mutableStateOf(0L) }
            var completedOnboardingThisSession by remember { mutableStateOf(false) }

            val destinationReady = showPortalWait || (loadedProfileId != null && profilesLoaded)
            LaunchedEffect(destinationReady, shellReady, showPortalWait) {
                if (showPortalWait || (destinationReady && !shellReady)) startupSettled = true
            }
            LaunchedEffect(destinationReady) {
                if (destinationReady && !contentReady) {
                    contentReady = true
                    Perf.stamp("destination-ready")
                }
            }

            // Track if onboarding just ran so we never double-sync right when entering the Hub.
            LaunchedEffect(onboardingSyncing) {
                if (onboardingSyncing) {
                    completedOnboardingThisSession = true
                    lastResumePortalCheckMs = SystemClock.elapsedRealtime()
                }
            }

            // Portal ETag sync on cold launch only (304 = 0 KB; skipped if onboarding just synced).
            LaunchedEffect(isPortalLinked, onboardingSyncing) {
                if (isPortalLinked && !onboardingSyncing) {
                    lastResumePortalCheckMs = SystemClock.elapsedRealtime()
                    if (completedOnboardingThisSession) {
                        completedOnboardingThisSession = false
                    } else {
                        val res = portalSyncManager.syncFromPortal(force = false)
                        if (res == app.done.dynamic.core.portal.PortalSyncManager.SyncOutcome.Revoked) {
                            app.done.dynamic.features.profiles.stopPlaybackForProfileGate(shellViewModel, engines)
                        }
                    }
                }
            }

            // Lightweight ETag check when returning to the app (60s throttle; picks up web "Sincronizar").
            androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (isPortalLinked && !onboardingSyncing) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastResumePortalCheckMs >= 60_000L) {
                        lastResumePortalCheckMs = now
                        portalScope.launch {
                            val res = portalSyncManager.syncFromPortal(force = false)
                            if (res == app.done.dynamic.core.portal.PortalSyncManager.SyncOutcome.Revoked) {
                                app.done.dynamic.features.profiles.stopPlaybackForProfileGate(shellViewModel, engines)
                            }
                        }
                    }
                }
            }

            // Live activity heartbeat (20s) + real 5s quiet debounce on zapping + remote unlink (Dispatchers.IO, 0 GPU/VRAM).
            LaunchedEffect(isPortalLinked, onboardingSyncing) {
                if (!isPortalLinked || onboardingSyncing) return@LaunchedEffect
                var lastSentVer = -1L
                var lastSentAtMs = 0L
                var lastSeenVer = -1L
                var lastChangeAtMs = 0L
                while (app.done.dynamic.core.portal.PortalStore.isLinked) {
                    if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                        val ver = app.done.dynamic.core.portal.PortalActivityState.version.value
                        val nowMs = SystemClock.elapsedRealtime()
                        if (ver != lastSeenVer) {
                            lastSeenVer = ver
                            lastChangeAtMs = nowMs
                        }
                        val changed = ver != lastSentVer
                        val settled = !changed || lastSentVer == -1L || (nowMs - lastChangeAtMs) >= 5_000L
                        val due = (nowMs - lastSentAtMs) >= 20_000L
                        if ((changed && settled) || due) {
                            if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                                kotlinx.coroutines.delay(1_000L)
                                continue
                            }
                            val snapVer = app.done.dynamic.core.portal.PortalActivityState.version.value
                            val snap = app.done.dynamic.core.portal.PortalActivityState.snapshot()
                            val statusRes = portalClient.sendDeviceStatus(
                                snapshot = snap,
                                appVersion = BuildConfig.VERSION_NAME,
                                model = deviceModelLabel,
                            )
                            lastSentVer = snapVer
                            lastSentAtMs = SystemClock.elapsedRealtime()
                            if (statusRes == app.done.dynamic.core.portal.PortalClient.StatusResult.Revoked) {
                                app.done.dynamic.features.profiles.stopPlaybackForProfileGate(shellViewModel, engines)
                                portalSyncManager.unlinkDevice()
                                break
                            }
                        }
                    }
                    kotlinx.coroutines.delay(1_000L)
                }
            }

            // "Refresh on startup" — re-sync sources once linked and the active profile is known.
            LaunchedEffect(activeProfileId, isPortalLinked, onboardingSyncing) {
                if (isPortalLinked && !onboardingSyncing && (activeProfileId ?: -1L) >= 0L) {
                    viewModel.checkAutoRefresh(includeStartup = true)
                }
            }

            DOneTheme(
                themeMode = themeMode,
                accent = accent,
                systemInDarkTheme = androidx.compose.foundation.isSystemInDarkTheme(),
                customAccent = customAccent,
                focusHighlight = focusHighlight,
                focusBorderWidthDp = focusHighlightWidth,
                animationLevel = animationLevel,
                mainFontFamily = fontCustomization.mainFamily,
                popupFontFamily = fontCustomization.popupFamily,
                popupFontSizePercent = fontCustomization.popupFontSizePercent,
                popupSizePercent = app.done.dynamic.core.theme.PopupSizeScale.DEFAULT,
            ) {
                val base = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        base.density * UiZoom.factor(uiZoomPercent),
                        base.fontScale * UiFontScale.factor(fontCustomization.sizePercent),
                    ),
                    LocalUiFontScaleFactor provides UiFontScale.factor(fontCustomization.sizePercent),
                    LocalGlass provides glassConfig,
                    LocalBlurredBackdrop provides null,
                    LocalBackground provides background,
                ) {
                    // Wrap the shell in the locale locals (LocalResources/LocalContext/
                    // LocalConfiguration/LocalLayoutDirection) for the currently selected locale, and
                    // trigger the single documented Activity.recreate() across a script-family switch.
                    // Same-script switches apply instantly here. See docs/internationalization.md 0b.
                    app.done.dynamic.core.i18n.LocalizedContent(localeStore) {
                    Box(
                        modifier = Modifier.fillMaxSize()
                            // Solid base color first (fallback if no image / image fails to load).
                            .background(app.done.dynamic.ui.theme.LocalStagePalette.current.page)
                            ,
                    ) {
                        // Background image sits behind everything when a path is set; otherwise the solid
                        // base color shows through and glass renders over that instead.
                        // Plain-only background: no full-screen picture layer.

                        Box(modifier = Modifier.fillMaxSize()) {
                        val profile = activeProfileId
                        when {
                            showPortalWait -> app.done.dynamic.features.portal.WebLinkWaitingScreen(
                                modifier = Modifier.fillMaxSize(),
                            )
                            profile == null || !profilesLoaded -> Unit // active id / Room list loading
                            addingProfile || profile < 0L || !activeProfileKnown -> app.done.dynamic.features.portal.WebLinkWaitingScreen(
                                modifier = Modifier.fillMaxSize(),
                            )
                            // Run 2+ (or a single locked profile): "Who's watching?" — choose a profile or add one.
                            // Also opens when the sidebar avatar is single-clicked (switchProfileRequested),
                            // which is the only way to switch when there's a single unpinned profile.
                            gateRequired && !authenticatedForActiveProfile -> ProfileGate(
                                onEnter = { profileId -> gateSession.authenticateProfile(profileId) },
                                onAddProfile = { gateSession.startAddingProfile() },
                                modifier = Modifier.fillMaxSize(),
                            )
                            shellReady -> DOneShell(
                                selectedSection = selectedSection,
                                visibleSections = visibleSections,
                                onSelectSection = viewModel::selectSection,
                                themeMode = themeMode,
                                uiZoomPercent = uiZoomPercent,
                                onSetZoom = viewModel::setUiZoom,
                                fontCustomization = fontCustomization,
                                onSetFontCustomization = viewModel::setFontCustomization,
                                profileName = profileName,
                                isKidsProfile = isKidsProfile,
                                sourceSummary = sourceSummary,
                                playlists = playlists,
                                activePlaylistId = activePlaylistId,
                                onSelectPlaylist = viewModel::setActivePlaylist,
                                activeProfileId = activeProfileId,
                                isOffline = !isOnline,
                                onExitApp = { finish() },
                                onStartupSettled = { startupSettled = true },
                                onSwitchProfile = {
                                    // Stop playback and return to the "Who's watching?" gate — no app restart.
                                    app.done.dynamic.features.profiles.stopPlaybackForProfileGate(shellViewModel, engines)
                                    // Force the gate open even with a single unpinned profile (cold-start gate would
                                    // skip it). requestSwitchProfile() clears the active profile
                                    // authentication and raises the request.
                                    gateSession.requestSwitchProfile()
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            // No unexpected combination of asynchronous state may fall through to
                            // the shell. The known loading/onboarding/gate cases are above; a blank
                            // frame is safer than rendering protected content if a new state is added.
                            else -> Unit
                        }
                        } // end foreground Box (above the background layer)
                    }
                    } // end LocalizedContent
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            app.done.dynamic.features.diagnostics.UserActionTracker.recordKey(event.keyCode, event.repeatCount)
        }
        return super.dispatchKeyEvent(event)
    }
}

/** The user's picture behind the entire shell (Glass & background). Callers check [BackgroundConfig.showsPicture]. */
@androidx.compose.runtime.Composable
private fun BackgroundLayer(background: app.done.dynamic.core.theme.BackgroundConfig, blurred: BlurredBackdrop?) {
    // BackgroundPicture removed in D ONE pure-black flat mode.
}
