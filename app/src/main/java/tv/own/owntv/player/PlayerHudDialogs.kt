package tv.own.owntv.player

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
import tv.own.owntv.ui.components.longPressMenuGuard
import tv.own.owntv.R
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageText
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.displayLabel
import tv.own.owntv.ui.format.localizedDecimal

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
    val subFocus = remember { FocusRequester() }
    val audioListState = rememberLazyListState()
    val subListState = rememberLazyListState()
    BackHandler { onDismiss() }

    val selectedAudioIdx = audioTracks.indexOfFirst { it.selected }
    val selectedSubIdx = subTracks.indexOfFirst { it.selected }

    LaunchedEffect(audioTracks.size, subTracks.size, initialFocusSubs) {
        val targetRequester = if (initialFocusSubs) subFocus else audioFocus
        repeat(10) {
            androidx.compose.runtime.withFrameNanos { }
            if (selectedAudioIdx >= 0) runCatching { audioListState.scrollToItem(selectedAudioIdx) }
            if (selectedSubIdx >= 0) runCatching { subListState.scrollToItem(selectedSubIdx + 1) }
            if (runCatching { targetRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            if (runCatching { (if (initialFocusSubs) audioFocus else subFocus).requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(50)
        }
    }

    tv.own.owntv.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = PlayerStyleCopy.audioSubsDialogTitle,
        eyebrow = null,
        width = 1080.mpx,
        scroll = false,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.mpx),
            horizontalArrangement = Arrangement.spacedBy(20.mpx),
        ) {
            // Left column: Audio
            Column(Modifier.weight(1f)) {
                tv.own.owntv.ui.stage.StagePopupLabel(
                    PlayerStyleCopy.audioColumnTitle.uppercase(),
                    Modifier.padding(bottom = 8.mpx),
                )
                LazyColumn(
                    state = audioListState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.mpx),
                ) {
                    if (audioTracks.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.player_no_tracks),
                                style = stageText(18, 400),
                                color = StageColors.Muted,
                                modifier = Modifier.padding(vertical = 10.mpx),
                            )
                        }
                    }
                    items(audioTracks.size) { index ->
                        val track = audioTracks[index]
                        val isTarget = index == selectedAudioIdx || (selectedAudioIdx < 0 && index == 0)
                        OptionRow(
                            label = track.displayLabel(),
                            selected = track.selected,
                            modifier = if (isTarget) Modifier.focusRequester(audioFocus) else Modifier,
                            onClick = { onSelectAudio(track) },
                        )
                    }
                    if (onAdjustAudioDelay != null) {
                        item {
                            tv.own.owntv.ui.stage.StagePopupLabel(
                                stringResource(R.string.player_adjust),
                                Modifier.padding(top = 12.mpx),
                            )
                        }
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
                                tv.own.owntv.ui.stage.StagePopupOption(
                                    title = stringResource(R.string.player_av_sync_remember),
                                    onClick = onToggleRememberAudioDelay,
                                    leading = { f -> tv.own.owntv.ui.stage.StagePopupCheck(audioDelayRemembered, f) },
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
                tv.own.owntv.ui.stage.StagePopupLabel(
                    PlayerStyleCopy.subsColumnTitle.uppercase(),
                    Modifier.padding(bottom = 8.mpx),
                )
                LazyColumn(
                    state = subListState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.mpx),
                ) {
                    item {
                        OptionRow(
                            label = stringResource(R.string.common_off),
                            selected = selectedSubIdx < 0,
                            modifier = if (selectedSubIdx < 0) Modifier.focusRequester(subFocus) else Modifier,
                            onClick = onSubOff,
                        )
                    }
                    items(subTracks.size) { index ->
                        val track = subTracks[index]
                        OptionRow(
                            label = if (!track.image) track.displayLabel() else stringResource(R.string.player_image_track, track.displayLabel()),
                            selected = track.selected,
                            modifier = if (index == selectedSubIdx) Modifier.focusRequester(subFocus) else Modifier,
                            onClick = { onSelectSub(track) },
                        )
                    }
                    if (onSearchSubtitles != null || onSelectLocalSubtitle != null || onFindSubtitleInFolder != null) {
                        item {
                            tv.own.owntv.ui.stage.StagePopupLabel(
                                stringResource(R.string.player_add_subtitles),
                                Modifier.padding(top = 12.mpx),
                            )
                        }
                        if (onSearchSubtitles != null) {
                            item { ActionRow(stringResource(R.string.player_search_subtitles), OwnTVIcon.SEARCH, onSearchSubtitles) }
                        }
                        if (onSelectLocalSubtitle != null) {
                            item { ActionRow(stringResource(R.string.player_select_local_subtitle), OwnTVIcon.FOLDER, onSelectLocalSubtitle) }
                        }
                        if (onFindSubtitleInFolder != null) {
                            item { ActionRow(stringResource(R.string.player_subtitle_find_in_folder), OwnTVIcon.FOLDER, onFindSubtitleInFolder) }
                        }
                    }
                    if (onAdjustSubDelay != null) {
                        item {
                            tv.own.owntv.ui.stage.StagePopupLabel(
                                stringResource(R.string.player_adjust),
                                Modifier.padding(top = 12.mpx),
                            )
                        }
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

    DialogScaffold(title = PlayerStyleCopy.paramsDialogTitle, onDismiss = onDismiss) {
        var firstFocused = false
        fun firstMod(): Modifier {
            if (!firstFocused) {
                firstFocused = true
                return Modifier.focusRequester(focus)
            }
            return Modifier
        }
        if (!isLive && vodSourcesCount > 1 && onOpenVodSources != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.vodSourcesLabel,
                    value = "$vodSourcesCount fuentes",
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.LAYERS) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenVodSources() },
                )
            }
        }
        if (onToggleDecoder != null && decoderLabel != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.decoderLabel,
                    value = decoderLabel,
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.SWAP) },
                    modifier = firstMod(),
                    onClick = { onToggleDecoder(); onDismiss() },
                )
            }
        }
        if (onCycleAudioDecoder != null && audioDecoderValue != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.audioDecoderLabel,
                    value = audioDecoderValue,
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.HEADPHONES) },
                    modifier = firstMod(),
                    onClick = { onCycleAudioDecoder(); onDismiss() },
                )
            }
        }
        if (onTogglePreferSdr != null && preferSdrOn != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.preferSdrLabel,
                    value = stringResource(if (preferSdrOn) R.string.common_on else R.string.common_off),
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.VIDEO) },
                    modifier = firstMod(),
                    onClick = { onTogglePreferSdr(); onDismiss() },
                )
            }
        }
        if (hasQuality) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_quality),
                    value = qualityValue,
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.VIDEO) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenQuality() },
                )
            }
        }
        item {
            tv.own.owntv.ui.stage.StagePopupOption(
                title = stringResource(R.string.player_tool_aspect),
                value = zoomValue,
                leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.ASPECT) },
                modifier = firstMod(),
                onClick = { onDismiss(); onOpenZoom() },
            )
        }
        if (!isLive) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_speed),
                    value = speedValue,
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.FORWARD) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenSpeed() },
                )
            }
        }
        if (hasSources) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_sources),
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.PLAYLIST) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenSources() },
                )
            }
        }
        if (isLive) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = PlayerStyleCopy.dialogTitle,
                    value = styleValue,
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.SPARKLE) },
                    modifier = firstMod(),
                    onClick = { onDismiss(); onOpenStyle() },
                )
            }
            if (barPositionValue != null && onToggleBarPosition != null) {
                item {
                    tv.own.owntv.ui.stage.StagePopupOption(
                        title = PlayerStyleCopy.barPositionLabel,
                        value = barPositionValue,
                        leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.MOVE) },
                        modifier = firstMod(),
                        onClick = { onToggleBarPosition(); onDismiss() },
                    )
                }
            }
        }
        item {
            tv.own.owntv.ui.stage.StagePopupOption(
                title = stringResource(R.string.player_sleep_timer),
                value = if (sleepRunning) stringResource(R.string.common_on) else null,
                leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.BEDTIME) },
                modifier = firstMod(),
                onClick = { onDismiss(); onOpenSleepTimer() },
            )
        }
        if (onPip != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_mini),
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.PIP) },
                    onClick = { onDismiss(); onPip() },
                )
            }
        }
        if (onAudioMode != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(R.string.player_tool_audio_only),
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.HEADPHONES) },
                    onClick = { onDismiss(); onAudioMode() },
                )
            }
        }
        if (onMultiview != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(R.string.multiview_button),
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.LIST_GRID) },
                    onClick = { onDismiss(); onMultiview() },
                )
            }
        }
        if (onRecordThis != null) {
            item {
                tv.own.owntv.ui.stage.StagePopupOption(
                    title = stringResource(if (recordingThis) R.string.recording_stop else R.string.recording_record),
                    leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.REC) },
                    onClick = { onDismiss(); onRecordThis() },
                )
            }
        }
        item {
            tv.own.owntv.ui.stage.StagePopupOption(
                title = stringResource(R.string.player_tool_info),
                value = stringResource(if (infoOn) R.string.common_on else R.string.common_off),
                leading = { tv.own.owntv.ui.stage.StagePopupIcon(OwnTVIcon.INFO) },
                onClick = { onToggleInfo(); onDismiss() },
            )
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
                label = if (!track.image) track.displayLabel() else stringResource(R.string.player_image_track, track.displayLabel()),
                selected = track.selected,
                modifier = if (focusThis) Modifier.focusRequester(focus) else Modifier,
                onClick = { onSelect(track) },
            )
        }
        if (onSearchSubtitles != null || onSelectLocalSubtitle != null || onFindSubtitleInFolder != null) {
            item { tv.own.owntv.ui.stage.StagePopupLabel(stringResource(R.string.player_add_subtitles), Modifier.padding(top = 12.mpx)) }
            if (onSearchSubtitles != null) {
                item { ActionRow(stringResource(R.string.player_search_subtitles), OwnTVIcon.SEARCH, onSearchSubtitles) }
            }
            if (onSelectLocalSubtitle != null) {
                item { ActionRow(stringResource(R.string.player_select_local_subtitle), OwnTVIcon.FOLDER, onSelectLocalSubtitle) }
            }
            if (onFindSubtitleInFolder != null) {
                item { ActionRow(stringResource(R.string.player_subtitle_find_in_folder), OwnTVIcon.FOLDER, onFindSubtitleInFolder) }
            }
        }
        if (onAdjustSubDelay != null) {
            item { tv.own.owntv.ui.stage.StagePopupLabel(stringResource(R.string.player_adjust), Modifier.padding(top = 12.mpx)) }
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
                    tv.own.owntv.ui.stage.StagePopupOption(
                        title = stringResource(R.string.player_av_sync_remember),
                        onClick = onToggleRememberAudioDelay,
                        leading = { f -> tv.own.owntv.ui.stage.StagePopupCheck(audioDelayRemembered, f) },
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
    tv.own.owntv.ui.stage.StagePopupOption(
        title = stringResource(R.string.player_sleep_timer_screen_off),
        leading = { f -> tv.own.owntv.ui.stage.StagePopupCheck(allowed, f) },
        onClick = {
            if (allowed) {
                screenOff.revoke()
                allowed = false
            } else {
                runCatching { tv.own.owntv.features.pip.startAsHandOff(screenOff.requestIntent()) { ask.launch(it) } }.onFailure {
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
    val versions by produceState<List<tv.own.owntv.core.live.ChannelVersion>?>(null) { value = sources.load() }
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
            tv.own.owntv.ui.stage.StagePopupOption(
                title = v.name,
                subtitle = listOfNotNull(v.categoryName, v.playlistName).filter { it.isNotBlank() }.distinct().joinToString(separator).ifEmpty { null },
                value = v.tags.joinToString(" ").ifEmpty { null },
                chosen = playing,
                modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
                leading = { f -> tv.own.owntv.ui.stage.StagePopupRadio(playing, f) },
                onClick = { onDismiss(); if (!playing) sources.onPick(v.channel) },
            )
        }
        if (list.size <= 1) item {
            tv.own.owntv.ui.stage.StagePopupOption(title = stringResource(R.string.player_sources_none), onClick = onDismiss, enabled = false)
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
    val steppers = tv.own.owntv.ui.components.rememberStepperFocus(
        plusEnabled = volume < 150,
        minusEnabled = volume > 0,
    )
    tv.own.owntv.ui.stage.StagePopup(
        onDismiss = onDismiss, title = stringResource(R.string.player_volume), eyebrow = null, width = 640.mpx,
        buttons = {
            tv.own.owntv.ui.stage.StageButton(stringResource(if (volume == 0) R.string.player_unmute else R.string.player_mute), onClick = { player.toggleMute() }, height = 56.mpx, textSize = 19)
            tv.own.owntv.ui.stage.StageButton(stringResource(R.string.common_done), onClick = onDismiss, height = 56.mpx, textSize = 19, tinted = true)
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
    tv.own.owntv.ui.stage.StagePopupOption(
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
        trailing = { tv.own.owntv.ui.stage.StageStepper(value) },
    )
}

@Composable
private fun StepButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    tv.own.owntv.ui.stage.StageButton(label, onClick = { if (enabled) onClick() }, round = true, height = 72.mpx, textSize = 30, modifier = modifier.alpha(if (enabled) 1f else 0.45f))
}

@Composable
private fun DialogScaffold(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    state: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    tv.own.owntv.ui.stage.StagePopup(onDismiss = onDismiss, title = title, eyebrow = null, width = 640.mpx, scroll = false) {
        LazyColumn(state = state, modifier = Modifier.weight(1f, fill = false).then(modifier), verticalArrangement = Arrangement.spacedBy(4.mpx), content = content)
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    tv.own.owntv.ui.stage.StagePopupOption(
        title = label, onClick = onClick, modifier = modifier, chosen = selected,
        leading = { f -> tv.own.owntv.ui.stage.StagePopupRadio(selected, f) },
    )
}

@Composable
private fun ActionRow(label: String, icon: OwnTVIcon, onClick: () -> Unit) {
    tv.own.owntv.ui.stage.StagePopupOption(title = label, onClick = onClick, leading = { tv.own.owntv.ui.stage.StagePopupIcon(icon) })
}


@Composable
internal fun VodSourcesDialog(
    variants: List<tv.own.owntv.core.parser.OtvVideoVariant>,
    currentUrl: String?,
    onSelect: (tv.own.owntv.core.parser.OtvVideoVariant) -> Unit,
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
            tv.own.owntv.ui.stage.StagePopupOption(
                title = label,
                value = badge,
                chosen = playing,
                modifier = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier,
                leading = { f -> tv.own.owntv.ui.stage.StagePopupRadio(playing, f) },
                onClick = { onDismiss(); if (!playing) onSelect(v) },
            )
        }
    }
}
