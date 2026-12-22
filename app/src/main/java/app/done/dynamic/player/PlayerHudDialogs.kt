package app.done.dynamic.player

import app.done.dynamic.ui.theme.mpxSp
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import app.done.dynamic.ui.components.longPressMenuGuard
import app.done.dynamic.R
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageText
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.displayLabel
import app.done.dynamic.ui.components.disambiguatedTrackLabels
import app.done.dynamic.ui.format.localizedDecimal

private val SPEEDS = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0)
private const val AV_SYNC_STEP_MS = 25
private const val SUB_DELAY_STEP_MS = 100
private const val SUB_DELAY_MAX_MS = 60_000

/**
 * Unified Audio & Subtitles dialog: two clean side-by-side columns so users pick audio and
 * subtitles in a single visit without exiting and reopening separate menus.
 */
@Composable
internal fun AudioSubtitleDialog(
    audioTracks: List<TrackOption>,
    subTracks: List<TrackOption>,
    initialFocusSubs: Boolean = false,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSub: (TrackOption) -> Unit,
    onSubOff: () -> Unit,
    onDismiss: () -> Unit,
    audioDelayMs: Int? = null,
    onAdjustAudioDelay: ((Int) -> Unit)? = null,
    audioDelayRemembered: Boolean = false,
    onToggleRememberAudioDelay: (() -> Unit)? = null,
    onSearchSubtitles: (() -> Unit)? = null,
    onSelectLocalSubtitle: (() -> Unit)? = null,
    onFindSubtitleInFolder: (() -> Unit)? = null,
    subDelayMs: Int = 0,
    onAdjustSubDelay: ((Int) -> Unit)? = null,
    onResetSubDelay: () -> Unit = {},
) {
    val audioFocus = remember { FocusRequester() }
    val audioFirstFocus = remember { FocusRequester() }
    val subFocus = remember { FocusRequester() }
    val subFirstFocus = remember { FocusRequester() }
    val audioListState = rememberLazyListState()
    val subListState = rememberLazyListState()
    var didInitialFocus by remember { mutableStateOf(false) }
    BackHandler { onDismiss() }

    val audioLabels = disambiguatedTrackLabels(audioTracks)
    val subLabels = disambiguatedTrackLabels(subTracks)
    val selectedAudioIdx = audioTracks.indexOfFirst { it.selected }
    val selectedSubIdx = subTracks.indexOfFirst { it.selected }

    fun jumpToSubs(): Boolean =
        runCatching { subFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { subFirstFocus.requestFocus() }.getOrDefault(false)

    fun jumpToAudio(): Boolean =
        runCatching { audioFocus.requestFocus() }.getOrDefault(false) ||
            runCatching { audioFirstFocus.requestFocus() }.getOrDefault(false)

    val rightToSubs = Modifier.onPreviewKeyEvent { e ->
        if (e.key == Key.DirectionRight) {
            if (e.type == KeyEventType.KeyDown) jumpToSubs()
            true
        } else {
            false
        }
    }
    val leftToAudio = Modifier.onPreviewKeyEvent { e ->
        if (e.key == Key.DirectionLeft) {
            if (e.type == KeyEventType.KeyDown) jumpToAudio()
            true
        } else {
            false
        }
    }

    LaunchedEffect(audioTracks.isNotEmpty(), subTracks.isNotEmpty(), initialFocusSubs) {
        if (didInitialFocus) return@LaunchedEffect
        repeat(10) {
            androidx.compose.runtime.withFrameNanos { }
            if (selectedAudioIdx >= 0) runCatching { audioListState.scrollToItem(selectedAudioIdx) }
            if (selectedSubIdx >= 0) runCatching { subListState.scrollToItem(selectedSubIdx + 1) }
            val focused = if (initialFocusSubs) {
                jumpToSubs() || jumpToAudio()
            } else {
                jumpToAudio() || jumpToSubs()
            }
            if (focused) {
                didInitialFocus = true
                return@LaunchedEffect
            }
            delay(50)
        }
    }

    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = PlayerStyleCopy.audioSubsDialogTitle,
        eyebrow = null,
        width = 1080.mpx,
        scroll = false,
        transparent = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.mpx),
            horizontalArrangement = Arrangement.spacedBy(20.mpx),
        ) {
            // Left column: Audio
            Column(Modifier.weight(1f)) {
                app.done.dynamic.ui.stage.StagePopupLabel(
                    PlayerStyleCopy.audioColumnTitle.uppercase(),
                    Modifier.padding(bottom = 8.mpx),
                )
                LazyColumn(
                    state = audioListState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.mpx),
                ) {
                    if (audioTracks.isEmpty()) {
                        item(key = "audio_empty") {
                            Text(
                                stringResource(R.string.player_no_tracks),
                                style = stageText(18, 400),
                                color = StageColors.Muted,
                                modifier = Modifier.padding(vertical = 10.mpx),
                            )
                        }
                    }
                    items(audioTracks.size, key = { idx -> "audio_${idx}_${audioTracks[idx].mpvId}" }) { index ->
                        val track = audioTracks[index]
                        val isTarget = index == selectedAudioIdx || (selectedAudioIdx < 0 && index == 0)
                        OptionRow(
                            label = audioLabels[index],
                            selected = track.selected,
                            modifier = rightToSubs
                                .then(if (index == 0) Modifier.focusRequester(audioFirstFocus) else Modifier)
                                .then(if (isTarget) Modifier.focusRequester(audioFocus) else Modifier),
                            onClick = { onSelectAudio(track) },
                        )
                    }
                    if (onAdjustAudioDelay != null) {
                        item(key = "audio_adjust_hdr") {
                            app.done.dynamic.ui.stage.StagePopupLabel(
                                stringResource(R.string.player_adjust),
                                Modifier.padding(top = 12.mpx),
                            )
                        }
                        item(key = "audio_av_sync") {
                            StepperRow(
                                title = stringResource(R.string.player_av_sync),
                                value = formatDelay(audioDelayMs ?: 0),
                                step = AV_SYNC_STEP_MS,
                                canStep = { it in -5_000..5_000 },
                                current = audioDelayMs ?: 0,
                                onStep = onAdjustAudioDelay,
                            )
                        }
                        if (onToggleRememberAudioDelay != null) {
                            item(key = "audio_av_sync_remember") {
                                app.done.dynamic.ui.stage.StagePopupOption(
                                    title = stringResource(R.string.player_av_sync_remember),
                                    onClick = onToggleRememberAudioDelay,
                                    modifier = rightToSubs,
                                    leading = { f -> app.done.dynamic.ui.stage.StagePopupCheck(audioDelayRemembered, f) },
                                )
                            }
                        }
                    }
                }
            }

            Box(
                Modifier
                    .width(1.mpx)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.10f)),
            )

            // Right column: Subtitles
            Column(Modifier.weight(1f)) {
                app.done.dynamic.ui.stage.StagePopupLabel(
                    PlayerStyleCopy.subsColumnTitle.uppercase(),
                    Modifier.padding(bottom = 8.mpx),
                )
                LazyColumn(
                    state = subListState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.mpx),
                ) {
                    item(key = "sub_off") {
                        OptionRow(
                            label = stringResource(R.string.common_off),
                            selected = selectedSubIdx < 0,
                            modifier = leftToAudio
                                .focusRequester(subFirstFocus)
                                .then(if (selectedSubIdx < 0) Modifier.focusRequester(subFocus) else Modifier),
                            onClick = onSubOff,
                        )
                    }
                    items(subTracks.size, key = { idx -> "sub_${idx}_${subTracks[idx].mpvId}" }) { index ->
                        val track = subTracks[index]
                        OptionRow(
                            label = subLabels[index],
                            selected = track.selected,
                            modifier = leftToAudio
                                .then(if (index == selectedSubIdx) Modifier.focusRequester(subFocus) else Modifier),
                            onClick = { onSelectSub(track) },
                        )
                    }
                    if (onSearchSubtitles != null || onSelectLocalSubtitle != null || onFindSubtitleInFolder != null) {
                        item(key = "sub_add_hdr") {
                            app.done.dynamic.ui.stage.StagePopupLabel(
                                stringResource(R.string.player_add_subtitles),
                                Modifier.padding(top = 12.mpx),
                            )
                        }
                        if (onSearchSubtitles != null) {
                            item(key = "sub_search") { ActionRow(stringResource(R.string.player_search_subtitles), DOneIcon.SEARCH, onSearchSubtitles, modifier = leftToAudio) }
                        }
                        if (onSelectLocalSubtitle != null) {
                            item(key = "sub_local") { ActionRow(stringResource(R.string.player_select_local_subtitle), DOneIcon.FOLDER, onSelectLocalSubtitle, modifier = leftToAudio) }
                        }
                        if (onFindSubtitleInFolder != null) {
                            item(key = "sub_folder") { ActionRow(stringResource(R.string.player_subtitle_find_in_folder), DOneIcon.FOLDER, onFindSubtitleInFolder, modifier = leftToAudio) }
                        }
                    }
                    if (onAdjustSubDelay != null) {
                        item(key = "sub_delay_hdr") {
                            app.done.dynamic.ui.stage.StagePopupLabel(
                                stringResource(R.string.player_adjust),
                                Modifier.padding(top = 12.mpx),
                            )
                        }
                        item(key = "sub_delay") {
                            StepperRow(
                                title = stringResource(R.string.player_subtitle_timing),
                                value = formatSubDelay(subDelayMs),
                                step = SUB_DELAY_STEP_MS,
                                canStep = { it in -SUB_DELAY_MAX_MS..SUB_DELAY_MAX_MS },
                                current = subDelayMs,
                                onStep = onAdjustSubDelay,
                                onClick = onResetSubDelay,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified Parameters menu: groups secondary controls (Decoder Hardware/Software, Quality, Speed,
 * Sleep Timer, Mini Player, Audio Only, Multiview, Record, Technical Info) so the main player bar
 * stays clean and intuitive for everyday users.
 */
@Composable
internal fun PlayerParamsDialog(
    isLive: Boolean,
    decoderLabel: String?,
    onToggleDecoder: (() -> Unit)?,
    audioDecoderValue: String? = null,
    onCycleAudioDecoder: (() -> Unit)? = null,
    preferSdrOn: Boolean? = null,
    onTogglePreferSdr: (() -> Unit)? = null,
    vodSourcesCount: Int = 0,
    onOpenVodSources: (() -> Unit)? = null,
    hasQuality: Boolean,
    qualityValue: String,
    onOpenQuality: () -> Unit,
    speedValue: String,
    onOpenSpeed: () -> Unit,
    zoomValue: String,
    onOpenZoom: () -> Unit,
    styleValue: String,
    onOpenStyle: () -> Unit,
    barPositionValue: String? = null,
    onToggleBarPosition: (() -> Unit)? = null,
    hasSources: Boolean,
    onOpenSources: () -> Unit,
    sleepRunning: Boolean,
    onOpenSleepTimer: () -> Unit,
    onPip: (() -> Unit)?,
    onAudioMode: (() -> Unit)?,
    onMultiview: (() -> Unit)?,
    onRecordThis: (() -> Unit)?,
    recordingThis: Boolean,
    infoOn: Boolean,
    onToggleInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }

    val advancedMode by PlaybackUiPrefs.advancedSettingsMode.collectAsStateWithLifecycle()
    DialogScaffold(title = PlayerStyleCopy.paramsDialogTitle, onDismiss = onDismiss) {
        var firstFocused = false
        fun firstMod(): Modifier {
            if (!firstFocused) {
                firstFocused = true
                return Modifier.focusRequester(focus)
            }
            return Modifier
        }
        // Clean ParamsDialog (includes Calidad for multi-bitrate DASH/HLS + Formato for Live TV & VODs):
        if (hasQuality) {
            item {
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_quality),
                    value = qualityValue,
                    leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.VIDEO) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenQuality() },
                )
            }
        }
        item {
            app.done.dynamic.ui.stage.StagePopupOption(
                title = "Formato",
                value = zoomValue,
                leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.ASPECT) },
                modifier = firstMod(),
                onClick = { onDismiss(); onOpenZoom() },
            )
        }
        if (onToggleDecoder != null && decoderLabel != null) {
            item {
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.decoderLabel,
                    value = decoderLabel,
                    leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.SWAP) },
                    modifier = firstMod(),
                    onClick = { onToggleDecoder(); onDismiss() },
                )
            }
        }
        if (onCycleAudioDecoder != null && audioDecoderValue != null) {
            item {
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.audioDecoderLabel,
                    value = audioDecoderValue,
                    leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.HEADPHONES) },
                    modifier = firstMod(),
                    onClick = { onCycleAudioDecoder(); onDismiss() },
                )
            }
        }
        if (isLive) {
            if (advancedMode && hasSources) {
                item {
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = stringResource(R.string.player_tool_sources),
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.PLAYLIST) },
                        modifier = firstMod(),
                        onClick = { onDismiss(); onOpenSources() },
                    )
                }
            }
            if (barPositionValue != null && onToggleBarPosition != null) {
                item {
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = PlayerStyleCopy.barPositionLabel,
                        value = barPositionValue,
                        leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.MOVE) },
                        modifier = firstMod(),
                        onClick = { onToggleBarPosition(); onDismiss() },
                    )
                }
            }
        } else {
            item {
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_speed),
                    value = speedValue,
                    leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.FORWARD) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenSpeed() },
                )
            }
        }
        item {
            app.done.dynamic.ui.stage.StagePopupOption(
                title = stringResource(R.string.player_sleep_timer),
                value = if (sleepRunning) stringResource(R.string.common_on) else null,
                leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.BEDTIME) },
                modifier = firstMod(),
                onClick = { onDismiss(); onOpenSleepTimer() },
            )
        }
        if (onPip != null) {
            item {
                app.done.dynamic.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_mini),
                    leading = { app.done.dynamic.ui.stage.StagePopupIcon(DOneIcon.PIP) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onPip() },
                )
            }
        }
    }
}

@Composable
internal fun TrackDialog(
    title: String,
    tracks: List<TrackOption>,
    onSelect: (TrackOption) -> Unit,
    onOff: (() -> Unit)?,
    onDismiss: () -> Unit,
    audioDelayMs: Int? = null,
    onAdjustAudioDelay: ((Int) -> Unit)? = null,
    audioDelayRemembered: Boolean = false,
    onToggleRememberAudioDelay: (() -> Unit)? = null,
    onSearchSubtitles: (() -> Unit)? = null,
    onSelectLocalSubtitle: (() -> Unit)? = null,
    onFindSubtitleInFolder: (() -> Unit)? = null,
    subDelayMs: Int = 0,
    onAdjustSubDelay: ((Int) -> Unit)? = null,
    onResetSubDelay: () -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    BackHandler { onDismiss() }
    val selectedIndex = tracks.indexOfFirst { it.selected }
    val focusOff = onOff != null && selectedIndex < 0
    val listState = rememberLazyListState()
    LaunchedEffect(tracks.size, focusOff) {
        val target = if (selectedIndex >= 0) selectedIndex + (if (onOff != null) 1 else 0) else 0
        repeat(10) {
            androidx.compose.runtime.withFrameNanos { }
            if (selectedIndex >= 0) runCatching { listState.scrollToItem(target) }
            if (runCatching { focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(50)
        }
    }
    DialogScaffold(title = title, onDismiss = onDismiss, state = listState) {
        if (tracks.isEmpty() && onOff == null) {
            item { Text(stringResource(R.string.player_no_tracks), style = stageText(18, 400), color = StageColors.Muted, modifier = Modifier.padding(vertical = 10.mpx)) }
        }
        if (onOff != null) {
            item {
                if (focusOff) LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos {}; runCatching { focus.requestFocus() } }
                OptionRow(label = stringResource(R.string.common_off), selected = selectedIndex < 0, modifier = if (focusOff) Modifier.focusRequester(focus) else Modifier, onClick = onOff)
            }
        }
        items(tracks.size) { index ->
            val track = tracks[index]
            val focusThis = index == selectedIndex || (selectedIndex < 0 && onOff == null && index == 0)
            if (focusThis) LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos {}; runCatching { focus.requestFocus() } }
            OptionRow(
                label = track.displayLabel(),
                selected = track.selected,
                modifier = if (focusThis) Modifier.focusRequester(focus) else Modifier,
                onClick = { onSelect(track) },
            )
        }
        if (onSearchSubtitles != null || onSelectLocalSubtitle != null || onFindSubtitleInFolder != null) {
            item { app.done.dynamic.ui.stage.StagePopupLabel(stringResource(R.string.player_add_subtitles), Modifier.padding(top = 12.mpx)) }
            if (onSearchSubtitles != null) {
                item { ActionRow(stringResource(R.string.player_search_subtitles), DOneIcon.SEARCH, onSearchSubtitles) }
            }
            if (onSelectLocalSubtitle != null) {
                item { ActionRow(stringResource(R.string.player_select_local_subtitle), DOneIcon.FOLDER, onSelectLocalSubtitle) }
            }
            if (onFindSubtitleInFolder != null) {
                item { ActionRow(stringResource(R.string.player_subtitle_find_in_folder), DOneIcon.FOLDER, onFindSubtitleInFolder) }
            }
        }
        if (onAdjustSubDelay != null) {
            item { app.done.dynamic.ui.stage.StagePopupLabel(stringResource(R.string.player_adjust), Modifier.padding(top = 12.mpx)) }
            item {
                StepperRow(
                    title = stringResource(R.string.player_subtitle_timing),
                    value = formatSubDelay(subDelayMs),
                    step = SUB_DELAY_STEP_MS,
                    canStep = { it in -SUB_DELAY_MAX_MS..SUB_DELAY_MAX_MS },
                    current = subDelayMs,
                    onStep = onAdjustSubDelay,
                    onClick = onResetSubDelay,
                )
            }
        }
        if (onAdjustAudioDelay != null) {
            item {
                StepperRow(
                    title = stringResource(R.string.player_av_sync),
                    value = formatDelay(audioDelayMs ?: 0),
                    step = AV_SYNC_STEP_MS,
                    canStep = { it in -5_000..5_000 },
                    current = audioDelayMs ?: 0,
                    onStep = onAdjustAudioDelay,
                )
            }
            if (onToggleRememberAudioDelay != null) {
                item {
                    app.done.dynamic.ui.stage.StagePopupOption(
                        title = stringResource(R.string.player_av_sync_remember),
                        onClick = onToggleRememberAudioDelay,
                        leading = { f -> app.done.dynamic.ui.stage.StagePopupCheck(audioDelayRemembered, f) },
                    )
                }
            }
        }
    }
}

private suspend fun requestFocusRetrying(focus: FocusRequester) {
    repeat(10) {
        androidx.compose.runtime.withFrameNanos {}
        if (runCatching { focus.requestFocus() }.getOrDefault(false)) return
        delay(50)
    }
}

@Composable
private fun formatDelay(ms: Int): String = when {
    ms == 0 -> stringResource(R.string.player_delay_zero)
    ms > 0 -> stringResource(R.string.player_delay_positive, ms)
    else -> stringResource(R.string.player_delay_negative, ms)
}

@Composable
internal fun SpeedDialog(current: Double, onSelect: (Double) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }
    val selectedIndex = SPEEDS.indexOfFirst { kotlin.math.abs(it - current) < 0.01 }.coerceAtLeast(0)
    DialogScaffold(title = stringResource(R.string.settings_playback_speed), onDismiss = onDismiss) {
        items(SPEEDS.size) { index ->
            val speed = SPEEDS[index]
            OptionRow(
                label = if (speed == 1.0) stringResource(R.string.player_speed_normal) else stringResource(R.string.player_speed, localizedDecimal(speed)),
                selected = kotlin.math.abs(speed - current) < 0.01,
                modifier = if (index == selectedIndex) Modifier.focusRequester(focus) else Modifier,
                onClick = { onSelect(speed) },
            )
        }
    }
}

@Composable
internal fun SleepTimerDialog(
    timer: SleepTimer,
    programmeEndMs: Long?,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }
    val remaining by timer.remainingMs.collectAsStateWithLifecycle()
    val title = remaining?.let {
        stringResource(R.string.player_sleep_timer_remaining, stringResource(R.string.player_duration_minutes, SleepTimer.minutesLeft(it)))
    } ?: stringResource(R.string.player_sleep_timer)
    val running = remember { remaining != null }
    val endKind = remember { timer.itemEndKind() }
    DialogScaffold(title = title, onDismiss = onDismiss) {
        if (running) {
            item {
                OptionRow(
                    label = stringResource(R.string.common_off),
                    selected = false,
                    modifier = Modifier.focusRequester(focus),
                    onClick = { timer.cancel(); onDismiss() },
                )
            }
        }
        items(SleepTimer.CHOICES_MINUTES.size) { index ->
            val minutes = SleepTimer.CHOICES_MINUTES[index]
            OptionRow(
                label = stringResource(R.string.player_duration_minutes, minutes),
                selected = false,
                modifier = if (!running && index == 0) Modifier.focusRequester(focus) else Modifier,
                onClick = { timer.start(minutes * 60_000L); onDismiss() },
            )
        }
        programmeEndMs?.takeIf { it > System.currentTimeMillis() }?.let { endMs ->
            item {
                OptionRow(
                    label = stringResource(R.string.player_sleep_timer_end_of_programme),
                    selected = false,
                    onClick = { timer.start(endMs - System.currentTimeMillis()); onDismiss() },
                )
            }
        }
        endKind?.let { kind ->
            item {
                OptionRow(
                    label = stringResource(if (kind == SleepTimer.EndKind.EPISODE) R.string.player_sleep_timer_end_of_episode else R.string.player_sleep_timer_end_of_movie),
                    selected = false,
                    onClick = { timer.startUntilItemEnd(); onDismiss() },
                )
            }
        }
        item { ScreenOffRow() }
    }
}

@Composable
private fun ScreenOffRow(screenOff: ScreenOff = koinInject()) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(screenOff.isAllowed()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allowed = screenOff.isAllowed() }
    app.done.dynamic.ui.stage.StagePopupOption(
        title = stringResource(R.string.player_sleep_timer_screen_off),
        leading = { f -> app.done.dynamic.ui.stage.StagePopupCheck(allowed, f) },
        onClick = {
            if (allowed) {
                screenOff.revoke()
                allowed = false
            } else {
                runCatching { app.done.dynamic.features.pip.startAsHandOff(screenOff.requestIntent()) { ask.launch(it) } }.onFailure {
                    android.widget.Toast.makeText(context, R.string.player_sleep_timer_screen_off_unavailable, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        },
    )
}

@Composable
internal fun ZoomDialog(current: ZoomMode, onSelect: (ZoomMode) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }
    val selectedIndex = ZoomMode.entries.indexOf(current).coerceAtLeast(0)
    DialogScaffold(
        title = stringResource(R.string.settings_player_zoom),
        onDismiss = onDismiss,
        modifier = Modifier.longPressMenuGuard(),
    ) {
        items(ZoomMode.entries.size) { index ->
            val mode = ZoomMode.entries[index]
            OptionRow(label = stringResource(mode.labelRes), selected = mode == current, modifier = if (index == selectedIndex) Modifier.focusRequester(focus) else Modifier, onClick = { onSelect(mode) })
        }
    }
}

@Composable
internal fun SourcesDialog(sources: HudSources, onDismiss: () -> Unit) {
    val versions by produceState<List<app.done.dynamic.core.live.ChannelVersion>?>(null) { value = sources.load() }
    val list = versions ?: return
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }
    val separator = stringResource(R.string.content_epg_bits_separator)
    val focusIndex = list.indexOfFirst { it.channel.id == sources.playingId }.coerceAtLeast(0)
    DialogScaffold(title = stringResource(R.string.player_tool_sources), onDismiss = onDismiss) {
        items(list.size) { index ->
            val v = list[index]
            val playing = v.channel.id == sources.playingId
            app.done.dynamic.ui.stage.StagePopupOption(
                title = v.name,
                subtitle = listOfNotNull(v.categoryName, v.playlistName).filter { it.isNotBlank() }.distinct().joinToString(separator).ifEmpty { null },
                value = v.tags.joinToString(" ").ifEmpty { null },
                chosen = playing,
                modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
                leading = { f -> app.done.dynamic.ui.stage.StagePopupRadio(playing, f) },
                onClick = { onDismiss(); if (!playing) sources.onPick(v.channel) },
            )
        }
        if (list.size <= 1) item {
            app.done.dynamic.ui.stage.StagePopupOption(title = stringResource(R.string.player_sources_none), onClick = onDismiss, enabled = false)
        }
    }
}

@Composable
internal fun QualityDialog(heights: List<Int>, current: Int?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }
    val options: List<Int?> = listOf<Int?>(null) + heights
    val selectedIndex = options.indexOf(current).coerceAtLeast(0)
    DialogScaffold(title = stringResource(R.string.player_tool_quality), onDismiss = onDismiss) {
        items(options.size) { index ->
            val height = options[index]
            OptionRow(
                label = if (height == null) stringResource(R.string.settings_auto) else stringResource(R.string.settings_video_quality_lines, height),
                selected = height == current,
                modifier = if (index == selectedIndex) Modifier.focusRequester(focus) else Modifier,
                onClick = { onSelect(height) },
            )
        }
    }
}

@Composable
internal fun VolumeDialog(player: PlaybackEngine, onDismiss: () -> Unit) {
    val volume by player.volume.collectAsStateWithLifecycle()
    val steppers = app.done.dynamic.ui.components.rememberStepperFocus(
        plusEnabled = volume < 150,
        minusEnabled = volume > 0,
    )
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss, title = stringResource(R.string.player_volume), eyebrow = null, width = 640.mpx, transparent = true,
        buttons = {
            app.done.dynamic.ui.stage.StageButton(stringResource(if (volume == 0) R.string.player_unmute else R.string.player_mute), onClick = { player.toggleMute() }, height = 56.mpx, textSize = 19)
            app.done.dynamic.ui.stage.StageButton(stringResource(R.string.common_done), onClick = onDismiss, height = 56.mpx, textSize = 19, tinted = true)
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.mpx, Alignment.CenterHorizontally)) {
            StepButton(stringResource(R.string.common_minus), enabled = volume > 0, modifier = Modifier.focusRequester(steppers.minus)) { player.adjustVolumeByUser(-5) }
            Text(stringResource(R.string.player_percent, volume), style = stageText(44, 800), color = stageAccent.accent, modifier = Modifier.width(160.mpx), textAlign = TextAlign.Center)
            StepButton(stringResource(R.string.common_plus), enabled = volume < 150, modifier = Modifier.focusRequester(steppers.plus)) { player.adjustVolumeByUser(5) }
        }
    }
}

@Composable
private fun formatSubDelay(ms: Int): String = when {
    ms == 0 -> stringResource(R.string.player_subtitle_delay_zero)
    ms > 0 -> stringResource(R.string.player_subtitle_delay_positive, ms / 1000.0)
    else -> stringResource(R.string.player_subtitle_delay_negative, -ms / 1000.0)
}

@Composable
private fun StepperRow(title: String, value: String, step: Int, canStep: (Int) -> Boolean, current: Int, onStep: (Int) -> Unit, onClick: () -> Unit = {}) {
    app.done.dynamic.ui.stage.StagePopupOption(
        title = title,
        onClick = onClick,
        modifier = Modifier.onPreviewKeyEvent { e ->
            val delta = when (e.key) {
                Key.DirectionLeft -> -step
                Key.DirectionRight -> step
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown && canStep(current + delta)) onStep(delta)
            true
        },
        trailing = { app.done.dynamic.ui.stage.StageStepper(value) },
    )
}

@Composable
private fun StepButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    app.done.dynamic.ui.stage.StageButton(label, onClick = { if (enabled) onClick() }, round = true, height = 72.mpx, textSize = 30, modifier = modifier.alpha(if (enabled) 1f else 0.45f))
}

@Composable
private fun DialogScaffold(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    state: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    app.done.dynamic.ui.stage.StagePopup(onDismiss = onDismiss, title = title, eyebrow = null, width = 640.mpx, scroll = false, transparent = true) {
        LazyColumn(state = state, modifier = Modifier.weight(1f, fill = false).then(modifier), verticalArrangement = Arrangement.spacedBy(4.mpx), content = content)
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    app.done.dynamic.ui.stage.StagePopupOption(
        title = label, onClick = onClick, modifier = modifier, chosen = selected,
        leading = { f -> app.done.dynamic.ui.stage.StagePopupRadio(selected, f) },
    )
}

@Composable
private fun ActionRow(label: String, icon: DOneIcon, onClick: () -> Unit, modifier: Modifier = Modifier) {
    app.done.dynamic.ui.stage.StagePopupOption(title = label, onClick = onClick, modifier = modifier, leading = { app.done.dynamic.ui.stage.StagePopupIcon(icon) })
}


@Composable
internal fun VodSourcesDialog(
    variants: List<app.done.dynamic.core.parser.OtvVideoVariant>,
    currentUrl: String?,
    onSelect: (app.done.dynamic.core.parser.OtvVideoVariant) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusRetrying(focus) }
    BackHandler { onDismiss() }
    val focusIndex = variants.indexOfFirst { it.video == currentUrl }.coerceAtLeast(0)
    DialogScaffold(title = PlayerStyleCopy.vodSourcesLabel, onDismiss = onDismiss) {
        items(variants.size) { index ->
            val v = variants[index]
            val playing = v.video == currentUrl
            val label = v.name?.takeIf { it.isNotBlank() }
                ?: v.height?.let { "${it}p" }
                ?: "Servidor ${index + 1}"
            val badge = listOfNotNull(
                v.height?.let { "${it}p" }?.takeIf { !label.contains(it, ignoreCase = true) },
                v.sourceFormat?.uppercase(),
            ).joinToString(" · ").ifEmpty { null }
            app.done.dynamic.ui.stage.StagePopupOption(
                title = label,
                value = badge,
                chosen = playing,
                modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
                leading = { f -> app.done.dynamic.ui.stage.StagePopupRadio(playing, f) },
                onClick = { onDismiss(); if (!playing) onSelect(v) },
            )
        }
    }
}

@Composable
internal fun ProgramInfoDialog(
    isLive: Boolean,
    title: String,
    eyebrow: String?,
    timeLine: String?,
    categoryLine: String?,
    description: String?,
    nextProgrammeLine: String?,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }
    val accent = app.done.dynamic.ui.theme.stageAccent.accent
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = title.ifBlank { PlayerStyleCopy.infoDialogTitle },
        eyebrow = eyebrow,
        eyebrowAccent = true,
        width = 780.mpx,
        transparent = true,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.mpx)) {
            if (!timeLine.isNullOrBlank() || !categoryLine.isNullOrBlank()) {
                Text(
                    text = listOfNotNull(timeLine?.takeIf { it.isNotBlank() }, categoryLine?.takeIf { it.isNotBlank() }).joinToString("  ·  "),
                    style = app.done.dynamic.ui.theme.stageText(17, 600),
                    color = app.done.dynamic.ui.theme.StageColors.Muted,
                )
            }
            if (!description.isNullOrBlank()) {
                Text(
                    text = description.replace(Regex("\\s+"), " ").trim(),
                    style = app.done.dynamic.ui.theme.stageText(20, 400).copy(lineHeight = 29.mpxSp),
                    color = Color.White.copy(alpha = 0.92f),
                )
            } else {
                Text(
                    text = if (isLive) stringResource(R.string.content_epg_no_programme) else "Sin descripción disponible.",
                    style = app.done.dynamic.ui.theme.stageText(18, 400),
                    color = app.done.dynamic.ui.theme.StageColors.Muted,
                )
            }
            if (!nextProgrammeLine.isNullOrBlank()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.mpx)
                        .background(Color.White.copy(alpha = 0.10f)),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.mpx)) {
                    Text(
                        text = "A CONTINUACIÓN",
                        style = app.done.dynamic.ui.theme.stageText(13, 800),
                        color = accent,
                    )
                    Text(
                        text = nextProgrammeLine,
                        style = app.done.dynamic.ui.theme.stageText(19, 600),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
