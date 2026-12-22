package app.done.dynamic.features.settings

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.widthIn
import app.done.dynamic.ui.stage.stageGlass
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import app.done.dynamic.ui.theme.StageColors
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import androidx.tv.material3.Text
import app.done.dynamic.R
import androidx.compose.ui.focus.focusProperties
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.theme.mpx
import androidx.compose.ui.focus.onFocusChanged
import app.done.dynamic.core.database.entity.SourceEntity
import app.done.dynamic.core.model.SourceType
import app.done.dynamic.core.sync.SyncCounts
import app.done.dynamic.core.sync.SyncProgressCounts
import app.done.dynamic.core.sync.importProgressDisplay
import app.done.dynamic.core.sync.resyncProgressPercent
import app.done.dynamic.core.sync.work.CatalogSyncState
import app.done.dynamic.ui.components.breakdownText
import app.done.dynamic.ui.components.summaryText
import app.done.dynamic.ui.components.displayText
import app.done.dynamic.ui.components.detailText
import app.done.dynamic.ui.components.primaryText
import app.done.dynamic.ui.components.remainderText
import app.done.dynamic.ui.components.warningText
import app.done.dynamic.core.repository.SourceTestResult
import app.done.dynamic.core.setup.detailLines
import app.done.dynamic.core.setup.headline
import app.done.dynamic.core.settings.PlaylistAutoRefresh
import app.done.dynamic.core.settings.PlaylistRefresh
import app.done.dynamic.features.setup.playlistAutoRefreshLabel
import app.done.dynamic.features.setup.AddSourceChooserScreen
import app.done.dynamic.features.setup.AddSourceScreen
import app.done.dynamic.features.setup.RemoteSetupScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import app.done.dynamic.features.setup.ModernCatalogImportScreen
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.components.DOneSpinner

/** List / add / re-sync / delete the active profile's IPTV sources. */
@Composable
fun ManageSourcesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SettingsViewModel = koinViewModel()
    val epgSourcesVm: EpgSourcesViewModel = koinViewModel()
    val epgTracker = org.koin.compose.koinInject<app.done.dynamic.core.sync.EpgActivityTracker>()
    val activeEpgSyncs by epgTracker.active.collectAsStateWithLifecycle()
    val epgSources by epgSourcesVm.sources.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val playlistAutoRefresh by vm.playlistAutoRefresh.collectAsStateWithLifecycle()
    val defaultId by vm.defaultSourceId.collectAsStateWithLifecycle()
    val sourceExpiry by vm.sourceExpiry.collectAsStateWithLifecycle()
    val sourceTest by vm.sourceTest.collectAsStateWithLifecycle()
    val deletingIds by vm.deletingSourceIds.collectAsStateWithLifecycle()
    val epgSync by vm.epgSync.collectAsStateWithLifecycle()
    val defaultIptvName = stringResource(R.string.setup_default_iptv)
    val defaultPlaylistName = stringResource(R.string.setup_name_default_playlist)
    val defaultPortalName = stringResource(R.string.setup_default_portal)

    var showAdd by remember { mutableStateOf(false) }
    // Within "Add source": null = the Remote|Manual chooser, else the chosen path.
    var addMode by remember { mutableStateOf<AddMode?>(null) }
    var editingSource by remember { mutableStateOf<SourceEntity?>(null) }
    // Within "Edit source": the Remote page that edits it from a browser on another device.
    var editRemote by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<SourceEntity?>(null) }
    var resyncChoice by remember { mutableStateOf<SourceEntity?>(null) }
    var actionMenuSource by remember { mutableStateOf<SourceEntity?>(null) }
    var nameCleanup by remember { mutableStateOf<SourceEntity?>(null) }
    // Set while the "this will stop playback and take a while" confirmation is on screen.
    var confirmRetest by remember { mutableStateOf<SourceEntity?>(null) }
    val addFocus = remember { FocusRequester() }
    val errorFocus = remember { FocusRequester() }

    // Per-row focus restore (mirrors MoviesScreen): track the row the user is acting on so, when
    // edit/re-sync/delete closes, focus lands back inside the list — on the same row if it survived,
    // else the nearest neighbour that slid into its slot, else the first row, else "Add Source".
    var contextId by remember { mutableStateOf<Long?>(null) }
    var contextIndex by remember { mutableStateOf(-1) }
    val contextFocus = remember { FocusRequester() }
    val firstRowFocus = remember { FocusRequester() }

    // Whenever the list view is showing (no add form / edit form / delete dialog on top), restore
    // focus inside the list — not on "Add Source" as before, which is what pushed focus out of the
    // menu. contextId/contextFocus decide the specific row; firstRowFocus is the empty-list fallback.
    LaunchedEffect(showAdd, editingSource, confirmDelete, actionMenuSource, resyncChoice) {
        if (showAdd || editingSource != null || confirmDelete != null || actionMenuSource != null || resyncChoice != null) return@LaunchedEffect
        kotlinx.coroutines.delay(120)
        val targetId = contextId
        if (targetId != null && sources.any { it.id == targetId }) {
            runCatching { contextFocus.requestFocus() }
        } else if (sources.isNotEmpty()) {
            runCatching { firstRowFocus.requestFocus() }
        } else {
            runCatching { addFocus.requestFocus() }
        }
    }

    // When the row a delete landed on disappears from `sources`, move focus to the nearest surviving
    // neighbour (same index slot, else new last row, else first row) instead of letting focus escape
    // outside the menu.
    LaunchedEffect(sources) {
        val targetId = contextId ?: return@LaunchedEffect
        if (sources.any { it.id == targetId }) return@LaunchedEffect
        withFrameNanos { }
        if (sources.isEmpty()) {
            contextId = null; contextIndex = -1
            runCatching { addFocus.requestFocus() }
            return@LaunchedEffect
        }
        val neighbor = sources.getOrNull(contextIndex.coerceAtLeast(0)) ?: sources.last()
        contextId = neighbor.id
        contextIndex = sources.indexOfFirst { it.id == neighbor.id }
        withFrameNanos { }
        runCatching { contextFocus.requestFocus() }
    }
    // Leaving "Add source" always returns to the Remote|Manual chooser next time (and drops any
    // running Remote listener), so a prior choice never skips the chooser.
    LaunchedEffect(showAdd) { if (!showAdd) { addMode = null; vm.stopRemoteListener() } }
    // A failed import/re-sync swaps the form for an error screen — move focus onto its action button.
    LaunchedEffect(importState) {
        if (importState is SettingsViewModel.ImportState.Failed) {
            kotlinx.coroutines.delay(50); runCatching { errorFocus.requestFocus() }
        }
    }

    BackHandler {
        when {
            actionMenuSource != null -> { actionMenuSource = null }
            showAdd -> { showAdd = false; addMode = null; vm.stopRemoteListener(); vm.cancelImport() }
            editingSource != null && editRemote -> { vm.stopRemoteListener(); editRemote = false }
            editingSource != null -> { editingSource = null; vm.consumeRemotePayload() }
            else -> onBack()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (editingSource != null && editRemote) {
            val src = editingSource!!
            RemoteSetupScreen(
                state = vm.remoteState.collectAsStateWithLifecycle().value,
                payloads = vm.remotePayloads,
                onStartListener = { port -> vm.startRemoteEditListener(port, src) },
                onStopListener = { vm.stopRemoteListener() },
                // Apply remote edits directly without requiring an extra manual Save click.
                onPayloadReceived = { payload ->
                    if (payload.type == src.type) {
                        val curRefresh = playlistAutoRefresh[src.id] ?: PlaylistRefresh.OFF
                        val curDefault = src.id == defaultId
                        when (src.type) {
                            SourceType.M3U -> if (payload.server.isNotBlank()) {
                                vm.updateSource(
                                    src.id, payload.name.ifBlank { src.name }, payload.server, "", "",
                                    payload.userAgent, payload.epgUrl, curRefresh, curDefault,
                                    catchupPreferHls = src.catchupPreferHls, httpReferer = src.httpReferer.orEmpty(),
                                )
                                vm.consumeRemotePayload()
                                vm.stopRemoteListener()
                                editRemote = false
                                editingSource = null
                            } else {
                                editRemote = false
                            }
                            SourceType.STALKER -> if (
                                app.done.dynamic.core.stalker.StalkerClient.isValidPortalUrl(payload.portalUrl) &&
                                app.done.dynamic.core.stalker.StalkerClient.canonicalizeMac(payload.mac) != null
                            ) {
                                vm.updateSource(
                                    src.id, payload.name.ifBlank { src.name }, payload.portalUrl,
                                    payload.user, payload.pass, payload.userAgent, "", curRefresh, curDefault,
                                    mac = payload.mac, httpReferer = src.httpReferer.orEmpty(),
                                    stalkerSerialNumber = payload.serialNumber, stalkerDeviceId = payload.deviceId,
                                    stalkerDeviceId2 = payload.deviceId2, stalkerSignature = payload.signature,
                                    syncLive = src.syncLive, syncMovies = src.syncMovies, syncSeries = src.syncSeries,
                                )
                                vm.consumeRemotePayload()
                                vm.stopRemoteListener()
                                editRemote = false
                                editingSource = null
                            } else {
                                editRemote = false
                            }
                            else -> if (payload.server.isNotBlank() && payload.user.isNotBlank()) {
                                vm.updateSource(
                                    src.id, payload.name.ifBlank { src.name }, payload.server,
                                    payload.user, payload.pass.ifEmpty { src.password.orEmpty() },
                                    payload.userAgent, payload.epgUrl, curRefresh, curDefault,
                                    httpReferer = src.httpReferer.orEmpty(),
                                    syncLive = src.syncLive, syncMovies = src.syncMovies, syncSeries = src.syncSeries,
                                    preferHls = src.preferHls, catchupPreferHls = src.catchupPreferHls,
                                )
                                vm.consumeRemotePayload()
                                vm.stopRemoteListener()
                                editRemote = false
                                editingSource = null
                            } else {
                                editRemote = false
                            }
                        }
                    } else {
                        editRemote = false
                    }
                },
                onBack = { vm.stopRemoteListener(); editRemote = false },
                modifier = Modifier,
                parents = listOf(stringResource(R.string.settings_playlists), stringResource(R.string.setup_edit_source)),
                note = stringResource(R.string.settings_remote_edit_note),
            )
        } else if (editingSource != null) {
            val src = editingSource!!
            AddSourceScreen(
                initial = src,
                initialAutoRefresh = playlistAutoRefresh[src.id] ?: PlaylistRefresh.OFF,
                initialIsDefault = src.id == defaultId,
                onStartXtream = { n, server, u, p, ua, ref, epg, autoRefresh, live, movies, series, isDefault, preferHls, catchupPreferHls ->
                    vm.updateSource(
                        src.id, n, server, u, p, ua, epg, autoRefresh, isDefault, httpReferer = ref,
                        syncLive = live != app.done.dynamic.core.sync.SyncScopeChoice.Off,
                        syncMovies = movies != app.done.dynamic.core.sync.SyncScopeChoice.Off,
                        syncSeries = series != app.done.dynamic.core.sync.SyncScopeChoice.Off,
                        preferHls = preferHls,
                        catchupPreferHls = catchupPreferHls,
                    )
                    editingSource = null
                },
                onStartM3u = { n, url, ua, ref, epg, autoRefresh, isDefault, catchupPreferHls -> vm.updateSource(src.id, n, url, "", "", ua, epg, autoRefresh, isDefault, catchupPreferHls = catchupPreferHls, httpReferer = ref); editingSource = null },
                onStartStalker = { n, url, mac, serialNumber, deviceId, deviceId2, signature, ua, ref, autoRefresh, isDefault, live, movies, series, login, password ->
                    vm.updateSource(
                        src.id, n, url, login, password, ua, "", autoRefresh, isDefault, mac = mac, httpReferer = ref,
                        stalkerSerialNumber = serialNumber, stalkerDeviceId = deviceId,
                        stalkerDeviceId2 = deviceId2, stalkerSignature = signature,
                        syncLive = live != app.done.dynamic.core.sync.SyncScopeChoice.Off,
                        syncMovies = movies != app.done.dynamic.core.sync.SyncScopeChoice.Off,
                        syncSeries = series != app.done.dynamic.core.sync.SyncScopeChoice.Off,
                    )
                    editingSource = null
                },
                remotePayload = vm.remotePayload,
                onRemotePayloadConsumed = { vm.consumeRemotePayload() },
                onEditFromPhone = { editRemote = true },
                onBack = { editingSource = null; vm.consumeRemotePayload() },
                modifier = Modifier,
            )
        } else if (showAdd) {
            when (val s = importState) {
                SettingsViewModel.ImportState.Idle -> when (addMode) {
                    null -> AddSourceChooserScreen(
                        onRemote = { addMode = AddMode.REMOTE },
                        onManual = { addMode = AddMode.MANUAL },
                        onBack = { showAdd = false },
                        modifier = Modifier,
                    )
                    AddMode.REMOTE -> RemoteSetupScreen(
                        state = vm.remoteState.collectAsStateWithLifecycle().value,
                        payloads = vm.remotePayloads,
                        onStartListener = { port -> vm.startRemoteListener(port) },
                        onStopListener = { vm.stopRemoteListener() },
                        // Auto-import directly as soon as credentials/URL arrive from phone or PC browser.
                        onPayloadReceived = { payload ->
                            val refresh = PlaylistRefresh.parse(payload.autoRefresh)
                            val makeDefault = sources.isNotEmpty() && payload.isDefault
                            val started = when (payload.type) {
                                SourceType.M3U -> if (payload.server.isNotBlank()) {
                                    vm.addM3u(
                                        payload.name.ifBlank { defaultPlaylistName },
                                        payload.server, payload.userAgent, payload.epgUrl, refresh, makeDefault,
                                    )
                                    true
                                } else false
                                SourceType.STALKER -> if (
                                    app.done.dynamic.core.stalker.StalkerClient.isValidPortalUrl(payload.portalUrl) &&
                                    app.done.dynamic.core.stalker.StalkerClient.canonicalizeMac(payload.mac) != null
                                ) {
                                    vm.addStalker(
                                        payload.name.ifBlank { defaultPortalName },
                                        payload.portalUrl, payload.mac, payload.serialNumber,
                                        payload.deviceId, payload.deviceId2, payload.signature,
                                        payload.userAgent, refresh, makeDefault,
                                        payload.syncLive, payload.syncMovies, payload.syncSeries,
                                        login = payload.user, password = payload.pass,
                                    )
                                    true
                                } else false
                                else -> if (payload.server.isNotBlank() && payload.user.isNotBlank() && payload.pass.isNotBlank()) {
                                    vm.addXtream(
                                        payload.name.ifBlank { defaultIptvName },
                                        payload.server, payload.user, payload.pass,
                                        payload.userAgent, payload.epgUrl, refresh,
                                        payload.syncLive, payload.syncMovies, payload.syncSeries,
                                        makeDefault, false, false,
                                    )
                                    true
                                } else false
                            }
                            if (started) {
                                vm.consumeRemotePayload()
                                vm.stopRemoteListener()
                            } else {
                                addMode = AddMode.MANUAL
                            }
                        },
                        onBack = { vm.stopRemoteListener(); addMode = null },
                        modifier = Modifier,
                    )
                    AddMode.MANUAL -> AddSourceScreen(
                        onStartXtream = { n, server, u, p, ua, ref, epg, autoRefresh, live, movies, series, isDefault, preferHls, catchupPreferHls ->
                            vm.addXtream(n.ifBlank { defaultIptvName }, server, u, p, ua, epg, autoRefresh, live, movies, series, isDefault, preferHls, catchupPreferHls, httpReferer = ref)
                        },
                        onStartM3u = { n, url, ua, ref, epg, autoRefresh, isDefault, catchupPreferHls -> vm.addM3u(n.ifBlank { defaultPlaylistName }, url, ua, epg, autoRefresh, isDefault, httpReferer = ref, catchupPreferHls = catchupPreferHls) },
                        onStartStalker = { n, url, mac, serialNumber, deviceId, deviceId2, signature, ua, ref, autoRefresh, isDefault, live, movies, series, login, password ->
                            vm.addStalker(
                                n.ifBlank { defaultPortalName }, url, mac, serialNumber, deviceId,
                                deviceId2, signature, ua, autoRefresh, isDefault, live, movies, series, httpReferer = ref,
                                login = login, password = password,
                            )
                        },
                        // Submissions from the Remote screen land here pre-filled (type + fields).
                        remotePayload = vm.remotePayload,
                        onRemotePayloadConsumed = { vm.consumeRemotePayload() },
                        // A newly-added playlist can be made default only when others already exist.
                        showDefaultToggle = sources.isNotEmpty(),
                        onBack = { addMode = null },
                        modifier = Modifier,
                        initial = vm.lastFailedSource, // pre-fill on retry — no re-typing after a typo
                    )
                }
                SettingsViewModel.ImportState.Running -> {
                    val display = progress?.importProgressDisplay()
                    val detailLine = display?.detailText()?.takeIf { it.isNotBlank() }
                        ?: display?.primaryText()?.takeIf { it.isNotBlank() }
                    ModernCatalogImportScreen(
                        playlistName = null,
                        progress = progress,
                        completed = false,
                        detail = detailLine,
                        onCancel = { showAdd = false; vm.cancelImport() },
                        sessionKey = showAdd,
                    )
                }
                is SettingsViewModel.ImportState.Success -> {
                    // Silent completion: trigger EPG sync in the background if available and return straight to the list.
                    LaunchedEffect(s) {
                        if (epgSync !is EpgSyncUi.Hidden) vm.syncPendingEpg()
                        showAdd = false
                        vm.resetImport()
                    }
                }
                is SettingsViewModel.ImportState.Failed -> CenterStatus {
                    Text(stringResource(R.string.settings_sources_import_failed), style = stageText(34, 800), color = Color.White)
                    Spacer(Modifier.height(12.mpx))
                    Text(s.failure.displayText(), style = stageText(18, 400), color = StageColors.Muted)
                    Spacer(Modifier.height(30.mpx))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.mpx)) {
                        StageSurface(
                            onClick = { showAdd = false; vm.resetImport() },
                            radius = 12.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier,
                            contentAlignment = Alignment.Center,
                        ) { focused ->
                            Text(
                                stringResource(R.string.common_back),
                                style = stageText(18, 700),
                                color = if (focused) Color.White else StageColors.Muted,
                                modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                            )
                        }
                        StageSurface(
                            onClick = { vm.resetImport() },
                            radius = 12.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier,
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.focusRequester(errorFocus),
                        ) { focused ->
                            Text(
                                stringResource(R.string.settings_sources_try_again),
                                style = stageText(18, 700),
                                color = if (focused) Color.White else stageAccent.accent,
                                modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                            )
                        }
                    }
                }
            }
        } else {
            // v155: Fuentes y guias directo, liviano y sin panel lateral que recomponga anchos.
            val effectiveActiveId = if (defaultId > 0L && sources.any { it.id == defaultId }) {
                defaultId
            } else {
                sources.firstOrNull()?.id ?: -1L
            }
            val listScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(horizontal = 64.mpx)
                    .focusGroup(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.mpx, bottom = 18.mpx)
                        .height(56.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.mpx),
                ) {
                    Text(
                        text = stringResource(R.string.settings_group_sources),
                        style = stageText(30, 800),
                        color = StageColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (sources.isNotEmpty()) {
                        Text(
                            text = pluralStringResource(R.plurals.more_playlist_count, sources.size, sources.size),
                            style = stageText(16, 600),
                            color = StageColors.Dim,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    app.done.dynamic.ui.stage.StageTool(
                        text = stringResource(R.string.settings_sources_add),
                        onClick = { showAdd = true },
                        icon = DOneIcon.ADD,
                        boxed = false,
                        modifier = Modifier.focusRequester(addFocus),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(listScroll)
                        .padding(bottom = 40.mpx),
                    verticalArrangement = Arrangement.spacedBy(0.mpx),
                ) {
                    if (sources.isEmpty()) {
                        StageSettingsNote(stringResource(R.string.settings_sources_empty), null)
                    }
                    sources.forEachIndexed { index, source ->
                        val isDefault = source.id == effectiveActiveId
                        val counts by remember(source.id) { vm.contentCounts(source.id) }.collectAsStateWithLifecycle(null)
                        val syncState by remember(source.id) { vm.syncState(source.id) }.collectAsStateWithLifecycle(CatalogSyncState.Idle)
                        val rowFocus = when {
                            source.id == contextId -> contextFocus
                            index == 0 -> firstRowFocus
                            else -> null
                        }
                        FlatSourceRow(
                            source = source,
                            isDefault = isDefault,
                            expiry = sourceExpiry[source.id],
                            counts = counts,
                            syncState = syncState,
                            isDeleting = source.id in deletingIds,
                            rowFocus = rowFocus,
                            onFocused = { contextId = source.id; contextIndex = index },
                            onClick = {
                                if (source.id !in deletingIds) {
                                    contextId = source.id
                                    contextIndex = index
                                    actionMenuSource = source
                                }
                            },
                        )
                    }
                }
            }

            actionMenuSource?.let { src ->
                val isDefault = src.id == effectiveActiveId
                val syncState by remember(src.id) { vm.syncState(src.id) }.collectAsStateWithLifecycle(CatalogSyncState.Idle)
                val firstActionFocus = remember(src.id) { FocusRequester() }
                LaunchedEffect(src.id) {
                    kotlinx.coroutines.delay(50)
                    runCatching { firstActionFocus.requestFocus() }
                }
                val accent = stageAccent.accent
                val canActivate = !isDefault && sources.size > 1 && !syncState.isActive
                app.done.dynamic.ui.stage.StagePopup(
                    onDismiss = { actionMenuSource = null },
                    title = src.name,
                    eyebrow = if (isDefault) "LISTA ACTIVA" else "EN ESPERA",
                    eyebrowAccent = isDefault,
                    width = 560.mpx,
                ) {
                    var firstAssigned = false
                    fun nextFocusMod(): Modifier = if (!firstAssigned) {
                        firstAssigned = true
                        Modifier.focusRequester(firstActionFocus)
                    } else Modifier

                    Column(verticalArrangement = Arrangement.spacedBy(4.mpx)) {
                        if (canActivate) {
                            app.done.dynamic.ui.stage.StagePopupOption(
                                title = "Activar lista",
                                leading = { focused -> DOneIcon(DOneIcon.CHECK, if (focused) Color.White else accent, Modifier.size(21.mpx)) },
                                onClick = { actionMenuSource = null; vm.setDefaultSource(src.id) },
                                modifier = nextFocusMod(),
                            )
                        }
                        app.done.dynamic.ui.stage.StagePopupOption(
                            title = stringResource(if (syncState.isActive) R.string.settings_sources_cancel else R.string.settings_sources_resync),
                            leading = { focused -> DOneIcon(DOneIcon.REFRESH, if (focused) Color.White else accent, Modifier.size(21.mpx)) },
                            onClick = {
                                actionMenuSource = null
                                if (syncState.isActive) vm.cancelResync(src) else resyncChoice = src
                            },
                            modifier = nextFocusMod(),
                        )
                        if (epgSources.isNotEmpty()) {
                            app.done.dynamic.ui.stage.StagePopupOption(
                                title = if (activeEpgSyncs.isNotEmpty()) "Sincronizando EPG…" else "Volver a sincronizar EPG",
                                leading = { focused -> DOneIcon(DOneIcon.EPG, if (focused) Color.White else accent, Modifier.size(21.mpx)) },
                                onClick = {
                                    actionMenuSource = null
                                    epgSourcesVm.resyncAll()
                                    app.done.dynamic.features.diagnostics.UserActionTracker.record("CFG", "RESYNC_ALL_EPG count=${epgSources.size}")
                                },
                                modifier = nextFocusMod(),
                            )
                        }
                        app.done.dynamic.ui.stage.StagePopupOption(
                            title = stringResource(R.string.settings_sources_edit),
                            leading = { focused -> DOneIcon(DOneIcon.PENCIL, if (focused) Color.White else StageColors.Muted, Modifier.size(21.mpx)) },
                            onClick = { actionMenuSource = null; editingSource = src },
                            modifier = nextFocusMod(),
                        )
                        app.done.dynamic.ui.stage.StagePopupOption(
                            title = stringResource(R.string.settings_sources_delete),
                            danger = true,
                            leading = { focused -> DOneIcon(DOneIcon.TRASH, if (focused) Color.White else StageColors.Danger, Modifier.size(21.mpx)) },
                            onClick = { actionMenuSource = null; confirmDelete = src },
                            modifier = nextFocusMod(),
                        )
                    }
                }
            }
        }

        nameCleanup?.let { src -> ChannelNameCleanupHost(src, onNeedsResync = { vm.resync(it) }, onDismiss = { nameCleanup = null }) }

        resyncChoice?.let { src ->
            ResyncChoiceDialog(
                sourceName = src.name,
                onNormal = { vm.resync(src); resyncChoice = null },
                onClean = { vm.resync(src, clean = true); resyncChoice = null },
                onDismiss = { resyncChoice = null },
            )
        }

        sourceTest?.let { state ->
            // Only for a playlist that exists; the measurement and the switch are stored against its row.
            val src = sources.firstOrNull { it.name == state.sourceName }
            SourceTestDialog(
                state = state,
                onDismiss = { vm.dismissSourceTest() },
                onRetest = src?.let { { confirmRetest = it } },
                onSkip = { vm.skipConnectionMeasurement() },
                ignoreLimit = src?.ignoreConnectionLimit,
                onToggleIgnoreLimit = { src?.let { vm.setIgnoreConnectionLimit(it, !it.ignoreConnectionLimit) } },
            )
        }

        // Measuring opens real streams, so the user is told plainly that playback stops and that it
        // is slow, and gets to say no. Same shape as the delete confirmation beneath it.
        confirmRetest?.let { src ->
            ConfirmDialog(
                title = stringResource(R.string.settings_sources_probe_title),
                message = stringResource(R.string.settings_sources_probe_warning),
                onConfirm = { confirmRetest = null; vm.retestSource(src) },
                onDismiss = { confirmRetest = null },
                confirmLabel = R.string.settings_sources_retest,
            )
        }

        confirmDelete?.let { src ->
            ConfirmDialog(
                title = stringResource(R.string.settings_sources_delete_title, src.name),
                message = stringResource(R.string.settings_sources_delete_message),
                onConfirm = { vm.delete(src); confirmDelete = null },
                onDismiss = { confirmDelete = null },
            )
        }
    }
}

@Composable
private fun FlatSourceRow(
    source: SourceEntity,
    isDefault: Boolean,
    expiry: String?,
    counts: SyncCounts?,
    syncState: CatalogSyncState,
    isDeleting: Boolean,
    rowFocus: FocusRequester?,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val accent = stageAccent.accent
    val activeSync = syncState as? CatalogSyncState.Syncing
    val activeCounts = activeSync?.countsLabel(source.type, counts)
    val visibleCounts = if (activeSync == null) counts?.breakdownText() else activeCounts?.displayText()
    val sep = stringResource(R.string.settings_sources_details_separator)
    val subtitle = buildList {
        if (!visibleCounts.isNullOrBlank()) add(visibleCounts)
        else if (activeSync != null) add(stringResource(R.string.settings_sources_preparing_detail))
        if (!expiry.isNullOrBlank()) add(stringResource(R.string.settings_sources_expiry, expiry))
    }.joinToString(sep)
    val status = when {
        isDeleting -> stringResource(R.string.settings_sources_deleting)
        activeSync != null -> resyncProgressPercent(activeSync.baseItemCount, activeSync.totalProcessed)
            ?.let { stringResource(R.string.sync_progress_percent, it) } ?: stringResource(R.string.sync_progress_syncing)
        isDefault -> "Activa"
        else -> "En espera"
    }
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = Modifier
            .fillMaxWidth()
            .height(82.mpx)
            .then(if (rowFocus != null) Modifier.focusRequester(rowFocus) else Modifier)
            .onFocusChanged { if (it.isFocused) onFocused() },
    ) { focused ->
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.mpx),
        ) {
            DOneIcon(
                DOneIcon.PLAYLIST,
                tint = when {
                    focused -> Color.White
                    isDefault -> accent
                    else -> StageColors.Muted
                },
                modifier = Modifier.size(25.mpx),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.mpx)) {
                Text(
                    text = source.name,
                    style = stageText(21, 800),
                    color = if (focused) Color.White else StageColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = stageText(15.5f, 400),
                        color = if (focused) Color.White.copy(alpha = 0.80f) else StageColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = status,
                style = stageText(16.5f, 700),
                color = when {
                    focused -> Color.White
                    isDeleting -> StageColors.Danger
                    isDefault || activeSync != null -> accent
                    else -> StageColors.Dim
                },
                maxLines = 1,
            )
            DOneIcon(DOneIcon.CHEVRON, if (focused) Color.White else StageColors.Dim, Modifier.size(18.mpx))
        }
        if (!focused) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
    }
}

@Composable
private fun SourceRow(
    source: SourceEntity,
    autoRefresh: PlaylistRefresh,
    isDefault: Boolean,
    expiry: String?,
    counts: SyncCounts?,
    syncState: CatalogSyncState,
    isDeleting: Boolean,
    rowFocus: FocusRequester?,
    actionsFocus: FocusRequester,
    keepPanel: Boolean,
    onFocused: () -> Unit,
    onActivate: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onResync: () -> Unit,
    epgSyncing: Boolean = false,
    epgCount: Int = 0,
    onResyncAllEpg: (() -> Unit)? = null,
    onCleanNames: () -> Unit,
    onCancelSync: () -> Unit,
    onDelete: () -> Unit,
) {
    val activeSync = syncState as? CatalogSyncState.Syncing
    val activeCounts = activeSync?.countsLabel(source.type, counts)
    val typeName = stringResource(
        when (source.type) {
            SourceType.XTREAM -> R.string.settings_sources_type_xtream
            SourceType.M3U -> R.string.settings_sources_type_m3u
            SourceType.STALKER -> R.string.settings_sources_type_stalker
            SourceType.LOCAL_BACKUP -> R.string.settings_sources_backup
        },
        source.url,
    )
    val visibleCounts = if (activeSync == null) counts?.breakdownText() else activeCounts?.displayText()
    val sep = stringResource(R.string.settings_sources_details_separator)
    // The row's line: counts, refresh and expiry; the URL itself goes to the panel.
    val line = buildList {
        if (!visibleCounts.isNullOrBlank()) add(visibleCounts)
        else if (activeSync != null) add(stringResource(R.string.settings_sources_preparing_detail))
        if (autoRefresh.mode != PlaylistAutoRefresh.OFF) add(stringResource(R.string.settings_sources_auto_refresh, playlistAutoRefreshLabel(autoRefresh)))
        if (!expiry.isNullOrBlank()) add(stringResource(R.string.settings_sources_expiry, expiry))
    }.joinToString(sep)
    val status = when {
        isDeleting -> stringResource(R.string.settings_sources_deleting)
        activeSync != null -> resyncProgressPercent(activeSync.baseItemCount, activeSync.totalProcessed)
            ?.let { stringResource(R.string.sync_progress_percent, it) } ?: stringResource(R.string.sync_progress_syncing)
        isDefault -> "Activa"
        else -> "En espera"
    }
    val back = rowFocus ?: remember { FocusRequester() }
    val actions = if (isDeleting) emptyList() else listOfNotNull(
        if (onActivate != null && !syncState.isActive) StageAction(
            DOneIcon.CHECK,
            "Activar lista",
            onActivate,
        ) else null,
        // Re-sync first for the active playlist; a stray press only opens its choice dialog.
        StageAction(
            DOneIcon.REFRESH,
            stringResource(if (syncState.isActive) R.string.settings_sources_cancel else R.string.settings_sources_resync),
            if (syncState.isActive) onCancelSync else onResync,
        ),
        if (onResyncAllEpg != null && epgCount > 0) StageAction(
            DOneIcon.EPG,
            if (epgSyncing) "Sincronizando EPG…" else "Volver a sincronizar EPG",
            onResyncAllEpg,
        ) else null,
        StageAction(DOneIcon.PENCIL, stringResource(R.string.settings_sources_edit), onEdit),
        StageAction(DOneIcon.TRASH, stringResource(R.string.settings_sources_delete), onDelete, danger = true),
    )
    StageSettingRow(
        icon = DOneIcon.PLAYLIST,
        title = source.name,
        desc = line.ifBlank { typeName },
        value = status?.let { SettingValue.Action(it) },
        onClick = { runCatching { actionsFocus.requestFocus() } },
        keepPanel = keepPanel,
        help = SettingHelp(
            title = source.name,
            // The address on one line, the counts on the next.
            text = listOfNotNull(typeName, visibleCounts).joinToString("\n"),
            hints = listOf(
                "▶" to stringResource(R.string.settings_key_actions),
                stringResource(R.string.common_back) to stringResource(R.string.common_nav_settings),
            ),
            extra = {
                if (isDeleting) {
                    Text(
                        stringResource(R.string.settings_sources_removing_detail),
                        style = app.done.dynamic.ui.theme.stageText(16, 500), color = app.done.dynamic.ui.theme.StageColors.Muted,
                        modifier = Modifier.padding(top = 14.mpx),
                    )
                } else {
                    StageActionColumn(actions, back, actionsFocus)
                }
            },
        ),
        modifier = Modifier
            .focusRequester(back)
            .focusProperties { right = actionsFocus }
            .onFocusChanged { if (it.isFocused) onFocused() },
    )
}

private fun CatalogSyncState.Syncing.countsLabel(sourceType: SourceType, stored: SyncCounts?): app.done.dynamic.core.sync.SyncProgressCounts? {
    fun visibleCount(active: Boolean, processed: Int, storedCount: Int): Int =
        if (active) processed else storedCount

    val live = visibleCount(liveActive, liveProcessed, stored?.channels ?: 0)
    val movies = visibleCount(moviesActive, moviesProcessed, stored?.movies ?: 0)
    val series = visibleCount(seriesActive, seriesProcessed, stored?.series ?: 0)
    val counts = when (sourceType) {
        SourceType.M3U -> SyncProgressCounts(
            live = live,
            movies = 0,
            series = 0,
            liveActive = true,
            moviesActive = false,
            seriesActive = false,
        )
        SourceType.XTREAM -> SyncProgressCounts(
            live = live,
            movies = movies,
            series = series,
            liveActive = liveActive || live > 0,
            moviesActive = moviesActive || movies > 0,
            seriesActive = seriesActive || series > 0,
        )
        SourceType.LOCAL_BACKUP -> SyncProgressCounts(
            live = 0,
            movies = 0,
            series = 0,
            liveActive = false,
            moviesActive = false,
            seriesActive = false,
        )
        // Stalker: LIVE + VOD/series all populate.
        SourceType.STALKER -> SyncProgressCounts(
            live = live,
            movies = movies,
            series = series,
            liveActive = liveActive || live > 0,
            moviesActive = moviesActive || movies > 0,
            seriesActive = seriesActive || series > 0,
        )
    }
    return counts.takeIf { it.hasItems }
}

@Composable
private fun CenterStatus(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 920.mpx)
                .padding(horizontal = 52.mpx, vertical = 42.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * What the confirming button says. Defaults to Delete because every caller was a deletion when
     * this was written — which is exactly how the connection-measurement confirmation ended up
     * offering "Delete", a word with nothing to do with what it would have done.
     */
    @StringRes confirmLabel: Int = R.string.common_delete,
) {
    // Focus starts on Cancel: a mis-press must not delete anything.
    app.done.dynamic.ui.stage.StageConfirm(
        title = title, body = message, confirm = stringResource(confirmLabel),
        onConfirm = onConfirm, onCancel = onDismiss, focusCancel = true, modifier = modifier,
    )
}

/** How the user chose to add a source: fill it from another device (Remote) or type it here (Manual). */
private enum class AddMode { REMOTE, MANUAL }

/**
 * Result of the row's "Test" button: is the server reachable, is the subscription still good, and how
 * many of the account's connections are in use right now.
 *
 * The provider's own status word is shown verbatim rather than translated — panels invent their own
 * vocabulary there, and a wrong translation of "Banned" would be worse than the English original.
 */
@Composable
internal fun SourceTestDialog(
    state: SourceTestUi,
    onDismiss: () -> Unit,
    /** Null hides Re-test — the add form has no saved playlist to measure yet. */
    onRetest: (() -> Unit)? = null,
    /** Abandon a measurement in progress. Falls back to simply closing when not supplied. */
    onSkip: (() -> Unit)? = null,
    /** The playlist's "Ignore connection limit"; null hides the button (no saved playlist). */
    ignoreLimit: Boolean? = null,
    onToggleIgnoreLimit: () -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    // Keyed on *which* button carries the requester, not on first composition: while measuring it is
    // Skip, then OK replaces it — a one-shot request left focus on a node that no longer existed, so
    // the finished dialog could not be dismissed. A frame is waited for so the replacement exists.
    val measuring = state is SourceTestUi.Measuring
    LaunchedEffect(measuring) {
        withFrameNanos { }
        kotlinx.coroutines.delay(60)
        runCatching { focus.requestFocus() }
    }
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.settings_sources_test_title),
        body = state.sourceName,
        buttons = {
            // Only once the quick check has finished: a measurement on top of a running request would
            // race it for the same connection.
            if (onRetest != null && state is SourceTestUi.Done) {
                app.done.dynamic.ui.stage.StageButton(stringResource(R.string.settings_sources_retest), onClick = onRetest, height = 56.mpx, textSize = 19)
            }
            // Beside Re-test: for a provider that allows more than it says, when measuring cannot show it.
            if (ignoreLimit != null && state is SourceTestUi.Done) {
                app.done.dynamic.ui.stage.StageButton(
                    stringResource(R.string.settings_sources_ignore_limit),
                    onClick = onToggleIgnoreLimit,
                    trailing = stringResource(if (ignoreLimit) R.string.common_on else R.string.common_off),
                    height = 56.mpx, textSize = 19,
                )
            }
            // While measuring, the only honest button abandons it: OK would suggest the answer is in.
            if (state is SourceTestUi.Measuring) {
                app.done.dynamic.ui.stage.StageButton(stringResource(R.string.settings_sources_probe_skip), onClick = onSkip ?: onDismiss, height = 56.mpx, textSize = 19, tinted = true, modifier = Modifier.focusRequester(focus))
            } else {
                app.done.dynamic.ui.stage.StageButton(stringResource(R.string.common_ok), onClick = onDismiss, height = 56.mpx, textSize = 19, tinted = true, modifier = Modifier.focusRequester(focus))
            }
        },
    ) {
        val line = app.done.dynamic.ui.theme.stageText(18, 500)
        when (state) {
            is SourceTestUi.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                DOneSpinner(sizeDp = 22)
                Spacer(Modifier.width(16.mpx))
                Text(stringResource(R.string.setup_testing), style = line, color = app.done.dynamic.ui.theme.StageColors.Muted)
            }
            // Slow by nature, so it says which stream it is on rather than looking like a hang.
            is SourceTestUi.Measuring -> Row(verticalAlignment = Alignment.CenterVertically) {
                DOneSpinner(sizeDp = 22)
                Spacer(Modifier.width(16.mpx))
                Text(stringResource(R.string.settings_sources_probe_running, state.progress.stream, state.progress.maxStreams), style = line, color = app.done.dynamic.ui.theme.StageColors.Muted)
            }
            is SourceTestUi.Done -> Column(verticalArrangement = Arrangement.spacedBy(8.mpx)) {
                SourceTestReport(state.result, state.limit)
                if (ignoreLimit == true) {
                    Text(stringResource(R.string.settings_sources_ignore_limit_on), style = app.done.dynamic.ui.theme.stageText(17, 500), color = app.done.dynamic.ui.theme.StageColors.Muted)
                }
            }
        }
    }
}

@Composable
private fun SourceTestReport(result: SourceTestResult, limit: app.done.dynamic.core.live.ConnectionLimit?) {
    val res = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(8.mpx)) {
        Text(
            result.headline(res), style = app.done.dynamic.ui.theme.stageText(20, 700),
            color = if (result is SourceTestResult.Ok) app.done.dynamic.ui.theme.StageColors.Ok else app.done.dynamic.ui.theme.StageColors.Danger,
        )
        result.detailLines(res, limit).forEach {
            Text(it, style = app.done.dynamic.ui.theme.stageText(17, 500), color = app.done.dynamic.ui.theme.StageColors.Muted)
        }
    }
}
