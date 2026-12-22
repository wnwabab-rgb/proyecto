package app.done.dynamic.features.settings

import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.input.KeyboardType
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
    // v156: acordeon desplegable hacia abajo (expandedSourceId + subPanel: "edit" | "resync" | "delete" | null)
    var expandedSourceId by remember { mutableStateOf<Long?>(null) }
    var expandedSubPanel by remember { mutableStateOf<String?>(null) }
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
    LaunchedEffect(showAdd, editingSource, confirmDelete, resyncChoice) {
        if (showAdd || editingSource != null || confirmDelete != null || resyncChoice != null || expandedSourceId != null) return@LaunchedEffect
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
            expandedSubPanel != null -> { expandedSubPanel = null }
            expandedSourceId != null -> { expandedSourceId = null }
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
                        val isExpanded = expandedSourceId == source.id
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
                            isExpanded = isExpanded,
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
                                    if (isExpanded) {
                                        expandedSubPanel = null
                                        expandedSourceId = null
                                    } else {
                                        expandedSubPanel = null
                                        expandedSourceId = source.id
                                    }
                                }
                            },
                        )
                        if (isExpanded && source.id !in deletingIds) {
                            SourceAccordionPanel(
                                source = source,
                                isDefault = isDefault,
                                canActivate = !isDefault && sources.size > 1 && !syncState.isActive,
                                syncActive = syncState.isActive,
                                autoRefresh = playlistAutoRefresh[source.id] ?: PlaylistRefresh.OFF,
                                hasEpg = epgSources.isNotEmpty(),
                                epgSyncing = activeEpgSyncs.isNotEmpty(),
                                subPanel = expandedSubPanel,
                                onSetSubPanel = { expandedSubPanel = it },
                                onActivate = {
                                    expandedSubPanel = null
                                    expandedSourceId = null
                                    vm.setDefaultSource(source.id)
                                },
                                onResyncNormal = {
                                    expandedSubPanel = null
                                    expandedSourceId = null
                                    vm.resync(source, clean = false)
                                },
                                onResyncClean = {
                                    expandedSubPanel = null
                                    expandedSourceId = null
                                    vm.resync(source, clean = true)
                                },
                                onCancelSync = {
                                    expandedSubPanel = null
                                    expandedSourceId = null
                                    vm.cancelResync(source)
                                },
                                onResyncEpg = {
                                    expandedSubPanel = null
                                    epgSourcesVm.resyncAll()
                                    app.done.dynamic.features.diagnostics.UserActionTracker.record("CFG", "RESYNC_ALL_EPG count=${epgSources.size}")
                                },
                                onSaveEdit = { newName, newUrl, newUser, newPass, newMac, newEpg ->
                                    val curRefresh = playlistAutoRefresh[source.id] ?: PlaylistRefresh.OFF
                                    vm.updateSource(
                                        id = source.id,
                                        name = newName.ifBlank { source.name },
                                        urlOrServer = newUrl.ifBlank { source.url },
                                        user = newUser,
                                        pass = newPass,
                                        userAgent = source.userAgent.orEmpty(),
                                        epgUrl = newEpg,
                                        autoRefresh = curRefresh,
                                        isDefault = isDefault,
                                        mac = newMac,
                                        stalkerSerialNumber = source.stalkerSerialNumber.orEmpty(),
                                        stalkerDeviceId = source.stalkerDeviceId.orEmpty(),
                                        stalkerDeviceId2 = source.stalkerDeviceId2.orEmpty(),
                                        stalkerSignature = source.stalkerSignature.orEmpty(),
                                        syncLive = source.syncLive,
                                        syncMovies = source.syncMovies,
                                        syncSeries = source.syncSeries,
                                        preferHls = source.preferHls,
                                        catchupPreferHls = source.catchupPreferHls,
                                        httpReferer = source.httpReferer.orEmpty(),
                                    )
                                    expandedSubPanel = null
                                    expandedSourceId = null
                                },
                                onConfirmDelete = {
                                    expandedSubPanel = null
                                    expandedSourceId = null
                                    vm.delete(source)
                                },
                            )
                        }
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
    isExpanded: Boolean,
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
    val xtreamVer by app.done.dynamic.core.parser.XtreamAccountCache.version.collectAsStateWithLifecycle()
    val xtreamInfo = remember(source.id, source.type, xtreamVer) {
        if (source.type == SourceType.XTREAM) app.done.dynamic.core.parser.XtreamAccountCache.get(source.id) else null
    }
    val connectionsText = xtreamInfo?.let { info ->
        when {
            info.maxConnections > 0 && info.activeConnections >= 0 -> "Conexiones: ${info.activeConnections}/${info.maxConnections}"
            info.maxConnections > 0 -> "Máx. ${info.maxConnections} conexiones"
            else -> null
        }
    }
    val visibleCounts = if (activeSync == null) counts?.breakdownText() else activeCounts?.displayText()
    val sep = stringResource(R.string.settings_sources_details_separator)
    val subtitle = buildList {
        if (!visibleCounts.isNullOrBlank()) add(visibleCounts)
        else if (activeSync != null) add(stringResource(R.string.settings_sources_preparing_detail))
        if (!connectionsText.isNullOrBlank()) add(connectionsText)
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
            DOneIcon(if (isExpanded) DOneIcon.CHEVRON_DOWN else DOneIcon.CHEVRON, if (focused || isExpanded) accent else StageColors.Dim, Modifier.size(18.mpx))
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
private fun AccordionActionRow(
    icon: DOneIcon,
    label: String,
    subtitle: String? = null,
    danger: Boolean = false,
    expanded: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = stageAccent.accent
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = modifier.fillMaxWidth().height(if (subtitle != null) 66.mpx else 56.mpx),
    ) { focused ->
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.mpx),
        ) {
            DOneIcon(
                icon = icon,
                tint = when {
                    focused -> Color.White
                    danger -> StageColors.Danger
                    else -> accent
                },
                modifier = Modifier.size(20.mpx),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = stageText(19, 700),
                    color = when {
                        focused -> Color.White
                        danger -> StageColors.Danger
                        expanded -> accent
                        else -> StageColors.Text
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = stageText(14, 400),
                        color = if (focused) Color.White.copy(alpha = 0.78f) else StageColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (expanded) {
                DOneIcon(DOneIcon.CHEVRON_DOWN, if (focused) Color.White else accent, Modifier.size(16.mpx))
            }
        }
    }
}

@Composable
private fun SourceAccordionPanel(
    source: SourceEntity,
    isDefault: Boolean,
    canActivate: Boolean,
    syncActive: Boolean,
    autoRefresh: PlaylistRefresh,
    hasEpg: Boolean,
    epgSyncing: Boolean,
    subPanel: String?,
    onSetSubPanel: (String?) -> Unit,
    onActivate: () -> Unit,
    onResyncNormal: () -> Unit,
    onResyncClean: () -> Unit,
    onCancelSync: () -> Unit,
    onResyncEpg: () -> Unit,
    onSaveEdit: (name: String, url: String, user: String, pass: String, mac: String, epgUrl: String) -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val accent = stageAccent.accent
    val firstActionFocus = remember(source.id) { FocusRequester() }
    LaunchedEffect(source.id) {
        kotlinx.coroutines.delay(40)
        runCatching { firstActionFocus.requestFocus() }
    }
    var assignedFirst = false
    fun maybeFirst(): Modifier = if (!assignedFirst) {
        assignedFirst = true
        Modifier.focusRequester(firstActionFocus)
    } else Modifier

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 36.mpx, top = 6.mpx, bottom = 14.mpx)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(2.mpx),
    ) {
        if (canActivate) {
            AccordionActionRow(
                icon = DOneIcon.CHECK,
                label = "Activar lista",
                modifier = maybeFirst(),
                onClick = onActivate,
            )
        }
        AccordionActionRow(
            icon = DOneIcon.REFRESH,
            label = stringResource(if (syncActive) R.string.settings_sources_cancel else R.string.settings_sources_resync),
            expanded = subPanel == "resync",
            modifier = maybeFirst(),
            onClick = {
                if (syncActive) onCancelSync()
                else onSetSubPanel(if (subPanel == "resync") null else "resync")
            },
        )
        if (subPanel == "resync" && !syncActive) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 30.mpx, top = 4.mpx, bottom = 8.mpx),
                verticalArrangement = Arrangement.spacedBy(2.mpx),
            ) {
                AccordionActionRow(
                    icon = DOneIcon.REFRESH,
                    label = "Sincronización normal",
                    subtitle = "Actualiza el catálogo conservando tus favoritos y progreso",
                    onClick = onResyncNormal,
                )
                AccordionActionRow(
                    icon = DOneIcon.REFRESH,
                    label = "Sincronización limpia",
                    subtitle = "Vuelve a descargar canales, películas y series desde cero",
                    onClick = onResyncClean,
                )
            }
        }
        if (hasEpg) {
            AccordionActionRow(
                icon = DOneIcon.EPG,
                label = if (epgSyncing) "Sincronizando EPG…" else "Volver a sincronizar EPG",
                modifier = maybeFirst(),
                onClick = onResyncEpg,
            )
        }
        AccordionActionRow(
            icon = DOneIcon.PENCIL,
            label = stringResource(R.string.settings_sources_edit),
            expanded = subPanel == "edit",
            modifier = maybeFirst(),
            onClick = { onSetSubPanel(if (subPanel == "edit") null else "edit") },
        )
        if (subPanel == "edit") {
            InlineSourceEditPanel(
                source = source,
                onSave = onSaveEdit,
                onCancel = { onSetSubPanel(null) },
            )
        }
        AccordionActionRow(
            icon = DOneIcon.TRASH,
            label = stringResource(R.string.settings_sources_delete),
            danger = true,
            expanded = subPanel == "delete",
            modifier = maybeFirst(),
            onClick = { onSetSubPanel(if (subPanel == "delete") null else "delete") },
        )
        if (subPanel == "delete") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 30.mpx, top = 4.mpx, bottom = 8.mpx),
                verticalArrangement = Arrangement.spacedBy(2.mpx),
            ) {
                AccordionActionRow(
                    icon = DOneIcon.TRASH,
                    label = "Confirmar eliminación de ${source.name}",
                    danger = true,
                    onClick = onConfirmDelete,
                )
                AccordionActionRow(
                    icon = DOneIcon.CLOSE,
                    label = stringResource(R.string.common_cancel),
                    onClick = { onSetSubPanel(null) },
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.mpx)
                .height(1.mpx)
                .background(Color.White.copy(alpha = 0.10f)),
        )
    }
}

@Composable
private fun InlineSourceEditPanel(
    source: SourceEntity,
    onSave: (name: String, url: String, user: String, pass: String, mac: String, epgUrl: String) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember(source.id) { mutableStateOf(source.name) }
    var url by remember(source.id) { mutableStateOf(source.url) }
    var user by remember(source.id) { mutableStateOf(source.username.orEmpty()) }
    var pass by remember(source.id) { mutableStateOf(source.password.orEmpty()) }
    var mac by remember(source.id) { mutableStateOf(source.mac.orEmpty()) }
    var epgUrl by remember(source.id) { mutableStateOf(source.epgUrl.orEmpty()) }
    val initialRefresh = remember(source.id) { app.done.dynamic.core.sync.SourceRefreshStore.get(source.id) }
    var individualRefresh by remember(source.id) { mutableStateOf(initialRefresh.individual) }
    var allHours by remember(source.id) { mutableStateOf(initialRefresh.allHours) }
    var tvHours by remember(source.id) { mutableStateOf(initialRefresh.tvHours) }
    var epgHours by remember(source.id) { mutableStateOf(initialRefresh.epgHours) }
    var vodHours by remember(source.id) { mutableStateOf(initialRefresh.vodHours) }
    val firstFieldFocus = remember(source.id) { FocusRequester() }
    LaunchedEffect(source.id) {
        kotlinx.coroutines.delay(40)
        runCatching { firstFieldFocus.requestFocus() }
    }
    val accent = stageAccent.accent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 30.mpx, top = 6.mpx, bottom = 10.mpx)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(2.mpx),
    ) {
        StageFieldRow(
            icon = DOneIcon.PENCIL,
            label = stringResource(R.string.common_name),
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth().focusRequester(firstFieldFocus),
        )
        val urlLabel = when (source.type) {
            SourceType.XTREAM -> "Servidor"
            SourceType.STALKER -> "URL del portal"
            else -> "URL de la lista"
        }
        StageFieldRow(
            icon = DOneIcon.PLAYLIST,
            label = urlLabel,
            value = url,
            onValueChange = { url = it },
            keyboardType = KeyboardType.Uri,
            modifier = Modifier.fillMaxWidth(),
        )
        if (source.type == SourceType.XTREAM) {
            StageFieldRow(
                icon = DOneIcon.PERSON,
                label = "Usuario",
                value = user,
                onValueChange = { user = it },
                modifier = Modifier.fillMaxWidth(),
            )
            StageFieldRow(
                icon = DOneIcon.LOCK,
                label = "Contraseña",
                value = pass,
                onValueChange = { pass = it },
                password = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (source.type == SourceType.STALKER) {
            StageFieldRow(
                icon = DOneIcon.INFO,
                label = "MAC",
                value = mac,
                onValueChange = { mac = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        StageFieldRow(
            icon = DOneIcon.EPG,
            label = "URL de EPG (opcional)",
            value = epgUrl,
            onValueChange = { epgUrl = it },
            keyboardType = KeyboardType.Uri,
            modifier = Modifier.fillMaxWidth(),
        )
        HourlyRefreshModeRow(
            individual = individualRefresh,
            onToggle = { individualRefresh = !individualRefresh },
        )
        if (!individualRefresh) {
            HourlyRefreshStepperRow(
                icon = DOneIcon.REFRESH,
                label = "Actualizar todo",
                subtitle = "TV, Radio, Guía EPG y Biblioteca juntos",
                hours = allHours,
                onChange = { allHours = it },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.mpx, top = 2.mpx, bottom = 4.mpx),
                verticalArrangement = Arrangement.spacedBy(2.mpx),
            ) {
                HourlyRefreshStepperRow(
                    icon = DOneIcon.LIVE_TV,
                    label = "TV y Radio",
                    subtitle = "Lista de canales en vivo y emisoras de radio",
                    hours = tvHours,
                    onChange = { tvHours = it },
                )
                HourlyRefreshStepperRow(
                    icon = DOneIcon.EPG,
                    label = "Guía EPG",
                    subtitle = "Programación de canales",
                    hours = epgHours,
                    onChange = { epgHours = it },
                )
                HourlyRefreshStepperRow(
                    icon = DOneIcon.MOVIES,
                    label = "Biblioteca VOD",
                    subtitle = "Películas y series",
                    hours = vodHours,
                    onChange = { vodHours = it },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.mpx),
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StageSurface(
                onClick = {
                    app.done.dynamic.core.sync.SourceRefreshStore.saveUserConfig(
                        sourceId = source.id,
                        individual = individualRefresh,
                        allHours = allHours,
                        tvHours = tvHours,
                        epgHours = epgHours,
                        vodHours = vodHours,
                    )
                    onSave(name.trim(), url.trim(), user.trim(), pass.trim(), mac.trim(), epgUrl.trim())
                },
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Row(
                    modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DOneIcon(DOneIcon.CHECK, if (focused) Color.White else accent, Modifier.size(18.mpx))
                    Text(
                        text = stringResource(R.string.common_save),
                        style = stageText(18, 700),
                        color = if (focused) Color.White else accent,
                        maxLines = 1,
                    )
                }
            }
            StageSurface(
                onClick = onCancel,
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Row(
                    modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DOneIcon(DOneIcon.CLOSE, if (focused) Color.White else StageColors.Muted, Modifier.size(18.mpx))
                    Text(
                        text = stringResource(R.string.common_cancel),
                        style = stageText(18, 700),
                        color = if (focused) Color.White else StageColors.Muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}


@Composable
private fun HourlyRefreshModeRow(
    individual: Boolean,
    onToggle: () -> Unit,
) {
    val accent = stageAccent.accent
    StageSurface(
        onClick = onToggle,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.mpx)
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) {
                    onToggle()
                    true
                } else false
            },
    ) { focused ->
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.mpx),
        ) {
            DOneIcon(DOneIcon.CLOCK, if (focused) Color.White else accent, Modifier.size(20.mpx))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Actualización automática",
                    style = stageText(18, 700),
                    color = if (focused) Color.White else StageColors.Text,
                    maxLines = 1,
                )
                Text(
                    text = "Elegí actualizar todo junto o cada sección por separado (1 a 24 h)",
                    style = stageText(13.5f, 400),
                    color = if (focused) Color.White.copy(alpha = 0.78f) else StageColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = if (individual) "Individual" else "Actualizar todo",
                style = stageText(17, 700),
                color = if (focused) Color.White else accent,
                maxLines = 1,
            )
            DOneIcon(if (individual) DOneIcon.CHEVRON_DOWN else DOneIcon.CHEVRON, if (focused) Color.White else StageColors.Dim, Modifier.size(16.mpx))
        }
    }
}

@Composable
private fun HourlyRefreshStepperRow(
    icon: DOneIcon,
    label: String,
    subtitle: String,
    hours: Int,
    onChange: (Int) -> Unit,
) {
    val accent = stageAccent.accent
    fun step(delta: Int) {
        val next = (hours + delta + 25) % 25
        onChange(next)
    }
    val valueText = if (hours <= 0) "Desactivado" else if (hours == 1) "Cada 1 h" else "Cada $hours h"
    StageSurface(
        onClick = { step(1) },
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = Modifier
            .fillMaxWidth()
            .height(62.mpx)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { step(-1); true }
                    Key.DirectionRight -> { step(1); true }
                    else -> false
                }
            },
    ) { focused ->
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.mpx),
        ) {
            DOneIcon(icon, if (focused) Color.White else accent, Modifier.size(20.mpx))
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = stageText(18, 700),
                    color = if (focused) Color.White else StageColors.Text,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = stageText(13.5f, 400),
                    color = if (focused) Color.White.copy(alpha = 0.78f) else StageColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "◀  $valueText  ▶",
                style = stageText(16.5f, 700),
                color = if (focused) Color.White else if (hours > 0) accent else StageColors.Dim,
                maxLines = 1,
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
