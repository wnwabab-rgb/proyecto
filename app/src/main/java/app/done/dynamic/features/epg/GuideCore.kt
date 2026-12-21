package app.done.dynamic.features.epg

import app.done.dynamic.ui.theme.LocalStagePalette
import app.done.dynamic.ui.theme.stageText
import app.done.dynamic.ui.theme.StageColors
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusRequester
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.core.model.RecordingStatus
import app.done.dynamic.core.database.entity.RecordingEntity
import app.done.dynamic.core.database.entity.EpgProgrammeEntity
import app.done.dynamic.core.settings.SettingsRepository
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.components.longPressMenuGuard
import app.done.dynamic.ui.format.rememberSystemTimeFormatter
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.components.drawStageGlyph

internal object GuideGridDefaults {
    /** Channel column width share (slightly wider for frameless PNG logos + names). */
    const val ChannelColShare = 316f / 1920f
    val RowHeight = 84.mpx
    val RowGap = 8.mpx
    /** ~2.1 hours across 1512 px so short consecutive programmes remain legible. */
    val PxPerMin = 11.5.mpx
    const val SlotMin = 30
}

private data class FocusedGuideCell(
    val index: Int,
    val programme: EpgProgrammeEntity,
    val x: Float,
    val w: Float,
)

@Composable
internal fun ProgrammeStripCanvas(
    programmes: List<EpgProgrammeEntity>,
    windowStart: Long,
    windowEnd: Long,
    now: Long,
    focusTime: Long?,
    catchupIds: Set<Long>,
    recordingStarts: Set<Long>,
    reminderStarts: Set<Long>,
    scrollPx: () -> Int,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val a = app.done.dynamic.ui.theme.stageAccent
    val px = with(density) { 1.mpx.toPx() }
    val pxPerMin = with(density) { GuideGridDefaults.PxPerMin.toPx() }
    val titleStyle = stageText(22, 700).copy(textDirection = TextDirection.Content)
    val timeStyle = stageText(17, 500).copy(fontFeatureSettings = "tnum", textDirection = TextDirection.Content)
    val formatTime = rememberSystemTimeFormatter()
    val rangeTemplate = stringResource(R.string.content_live_time_range_plain)
    val labels = remember(programmes, formatTime, rangeTemplate) {
        programmes.map { String.format(java.util.Locale.ROOT, rangeTemplate, formatTime(it.startMs), formatTime(it.stopMs)) }
    }
    val recRed = Color(0xFFFF5B5B)
    val textColor = StageColors.Text
    val dimColor = StageColors.Dim
    val ink = StageColors.Ink
    val palette = LocalStagePalette.current
    val emptyText = stringResource(R.string.content_epg_no_programme)

    Canvas(Modifier.fillMaxSize()) {
        val scrollPx = scrollPx()
        clipRect(left = 0f, top = -4 * px, right = size.width, bottom = size.height + 4 * px) {
            fun focusRing(x0: Float, w: Float, h: Float, r: CornerRadius) {
                if (palette.isLight) {
                    for ((colour, out) in listOf(palette.page to 1.25f * px, a.accent to 3.75f * px)) {
                        drawRoundRect(colour, Offset(x0 - out, -out), Size(w + 2 * out, h + 2 * out), CornerRadius(r.x + out), style = Stroke(2.5f * px))
                    }
                } else {
                    drawRoundRect(a.focus, Offset(x0 - px, -px), Size(w + 2 * px, h + 2 * px), CornerRadius(r.x + px), style = Stroke(2 * px))
                }
            }

            val viewW = size.width
            val h = size.height
            val r = CornerRadius(14 * px)
            var shownUntil = windowStart
            var drawnAny = false
            var focusedCell: FocusedGuideCell? = null

            if (focusTime != null && programmes.none { focusTime in it.startMs until it.stopMs }) {
                val gapStart = (programmes.lastOrNull { it.stopMs <= focusTime }?.stopMs ?: windowStart).coerceAtLeast(windowStart)
                val gapEnd = (programmes.firstOrNull { it.startMs > focusTime }?.startMs ?: windowEnd).coerceAtMost(windowEnd)
                val gx0 = (((gapStart - windowStart) / 60_000f) * pxPerMin - scrollPx + 2.5f * px).coerceAtLeast(0f)
                val gx1 = (((gapEnd - windowStart) / 60_000f) * pxPerMin - scrollPx - 2.5f * px).coerceAtMost(viewW)
                if (gx1 > gx0) {
                    drawRoundRect(a.accent.copy(alpha = 0.22f), Offset(gx0, 0f), Size(gx1 - gx0, h), r)
                    focusRing(gx0, gx1 - gx0, h, r)
                    val label = measurer.measure(
                        emptyText,
                        timeStyle.copy(color = textColor),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints(maxWidth = (gx1 - gx0 - 24 * px).toInt().coerceAtLeast(8)),
                    )
                    drawText(label, topLeft = Offset(gx0 + 12 * px, (h - label.size.height) / 2f))
                    drawnAny = true
                }
            }

            // Pass 1: Draw all non-focused cells first (keeping exact chronological alignment)
            programmes.forEachIndexed { i, p ->
                val s0 = p.startMs.coerceIn(windowStart, windowEnd).coerceAtLeast(shownUntil)
                val e0 = p.stopMs.coerceIn(windowStart, windowEnd)
                if (e0 <= s0) return@forEachIndexed
                shownUntil = e0
                val rawX = ((s0 - windowStart) / 60_000f) * pxPerMin - scrollPx.toFloat()
                val rawW = ((e0 - s0) / 60_000f) * pxPerMin
                val gap = if (rawW > 18 * px) 2.5f * px else 1f * px
                val x = rawX + gap
                val w = (rawW - gap * 2f).coerceAtLeast(if (rawW > 2 * px) 2 * px else 0f)
                if (w <= 0f || x + w <= 0f || x >= viewW) return@forEachIndexed
                drawnAny = true

                val focused = focusTime != null && focusTime in p.startMs until p.stopMs
                if (focused) {
                    focusedCell = FocusedGuideCell(index = i, programme = p, x = x, w = w)
                    return@forEachIndexed
                }

                val isNow = now in p.startMs until p.stopMs
                val fade = if (p.stopMs <= now) 0.52f else 1f
                // 100% transparent cell with thin 1px border (zero fill overdraw on GPU)
                drawRoundRect(
                    color = Color.White.copy(alpha = (if (isNow) 0.20f else 0.11f) * fade),
                    topLeft = Offset(x, 0f),
                    size = Size(w, h),
                    cornerRadius = r,
                    style = Stroke(1f * px),
                )

                val tx = maxOf(x, 0f)
                val visibleW = x + w - tx
                val padX = if (visibleW < 110 * px) 7 * px else 13 * px
                val textW = (visibleW - padX * 2f).toInt()
                if (textW <= 8) return@forEachIndexed

                val titleColor = textColor.copy(alpha = fade)
                val smallColor = dimColor.copy(alpha = fade)
                val iconColor = a.accent.copy(alpha = fade)
                val title = measurer.measure(
                    p.title,
                    titleStyle.copy(color = titleColor),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints(maxWidth = textW),
                )
                val compactCell = visibleW < 130 * px
                val titleTop = if (compactCell) (h - title.size.height) / 2f else 12 * px
                drawText(title, topLeft = Offset(tx + padX, titleTop))

                if (!compactCell) {
                    var cx = tx + padX
                    val lineTop = 12 * px + title.size.height + 5 * px
                    val icon = 14 * px
                    fun glyph(g: OwnTVIcon, c: Color, filled: Boolean = false) {
                        if (cx + icon > x + w - padX) return
                        drawStageGlyph(g, c, Offset(cx, lineTop + 2 * px), icon, filled)
                        cx += icon + 7 * px
                    }
                    if (p.startMs in recordingStarts) glyph(OwnTVIcon.REC, recRed.copy(alpha = fade), filled = true)
                    if (p.startMs in reminderStarts) glyph(OwnTVIcon.BELL, iconColor)
                    if (p.id in catchupIds) glyph(OwnTVIcon.REWIND, iconColor)
                    val timeW = (x + w - padX - cx).toInt()
                    if (timeW > 8) {
                        val time = measurer.measure(
                            labels[i],
                            timeStyle.copy(color = smallColor),
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            softWrap = false,
                            constraints = Constraints(maxWidth = timeW),
                        )
                        drawText(time, topLeft = Offset(cx, lineTop))
                    }
                }
            }

            // Pass 2: Draw the focused cell on top.
            // - Long programmes that started off-screen left clip strictly to their real visible end
            //   (never stretching past their stop time).
            // - Short programmes expand cleanly to fit the full title (up to 480 px) without ellipsis.
            focusedCell?.let { fc ->
                val padX = 13 * px
                val focusedInk = Color.White
                val focusedSubInk = Color(0xFFA7B3AE)

                val visX = fc.x.coerceAtLeast(0f)
                val visEnd = (fc.x + fc.w).coerceAtMost(viewW)
                val visW = (visEnd - visX).coerceAtLeast(0f)

                val fullTitleW = measurer.measure(
                    fc.programme.title,
                    titleStyle.copy(color = focusedInk),
                    maxLines = 1,
                    softWrap = false,
                ).size.width.toFloat()
                val desiredW = (fullTitleW + padX * 2f + 8 * px).coerceIn(180 * px, 480 * px)
                val drawW = maxOf(visW, desiredW).coerceAtMost(viewW)
                val drawX = visX.coerceIn(0f, (viewW - drawW).coerceAtLeast(0f))

                // Solid pure black mask (prevents bleed when expanded) + crisp 2px emerald border
                drawRoundRect(Color.Black, Offset(drawX, 0f), Size(drawW, h), r)
                drawRoundRect(a.accent, Offset(drawX, 0f), Size(drawW, h), r, style = Stroke(2.2f * px))

                val textW = (drawW - padX * 2f).toInt().coerceAtLeast(8)
                val title = measurer.measure(
                    fc.programme.title,
                    titleStyle.copy(color = focusedInk),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints(maxWidth = textW),
                )
                drawText(title, topLeft = Offset(drawX + padX, 12 * px))
                var cx = drawX + padX
                val lineTop = 12 * px + title.size.height + 5 * px
                val icon = 14 * px
                fun glyph(g: OwnTVIcon, c: Color, filled: Boolean = false) {
                    if (cx + icon > drawX + drawW - padX) return
                    drawStageGlyph(g, c, Offset(cx, lineTop + 2 * px), icon, filled)
                    cx += icon + 7 * px
                }
                if (fc.programme.startMs in recordingStarts) glyph(OwnTVIcon.REC, focusedInk, filled = true)
                if (fc.programme.startMs in reminderStarts) glyph(OwnTVIcon.BELL, focusedInk)
                if (fc.programme.id in catchupIds) glyph(OwnTVIcon.REWIND, focusedInk)
                val timeW = (drawX + drawW - padX - cx).toInt()
                if (timeW > 8) {
                    val time = measurer.measure(
                        labels[fc.index],
                        timeStyle.copy(color = focusedSubInk),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints(maxWidth = timeW),
                    )
                    drawText(time, topLeft = Offset(cx, lineTop))
                }
            }

            if (!drawnAny) {
                drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(3 * px, 0f), Size(viewW - 6 * px, h), r, style = Stroke(1f * px))
                val label = measurer.measure(emptyText, timeStyle.copy(color = dimColor), maxLines = 1, softWrap = false)
                drawText(label, topLeft = Offset(17 * px, (h - label.size.height) / 2f))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ProgrammeDetailDialog(
    channelName: String,
    programme: EpgProgrammeEntity,
    loadDescription: suspend (Long) -> String?,
    canCatchup: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onWatch: () -> Unit,
    onPlayCatchup: () -> Unit,
    onDismiss: () -> Unit,
    catchupPlayer: SettingsRepository.CatchupPlayer = SettingsRepository.CatchupPlayer.INTERNAL,
    onPlayCatchupExternal: () -> Unit = {},
    compact: Boolean = false,
    canRecord: Boolean = false,
    recording: RecordingEntity? = null,
    clashWith: String? = null,
    onRecord: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onCancelRecording: () -> Unit = {},
    seriesRuleActive: Boolean = false,
    onRecordSeries: () -> Unit = {},
    onStopSeries: () -> Unit = {},
) {
    val formatTime = rememberSystemTimeFormatter()
    val description by produceState(programme.description, programme.id) {
        value = programme.description ?: loadDescription(programme.id)
    }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    var showPlayerChooser by remember { mutableStateOf(false) }
    if (showPlayerChooser) {
        CatchupPlayerChooser(
            onInternal = { showPlayerChooser = false; onPlayCatchup() },
            onExternal = { showPlayerChooser = false; onPlayCatchupExternal() },
            onDismiss = { showPlayerChooser = false },
        )
    }
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        eyebrow = channelName.uppercase(),
        eyebrowAccent = true,
        title = programme.title,
        body = stringResource(R.string.content_epg_time_range, formatTime(programme.startMs), formatTime(programme.stopMs)),
        width = 1008.mpx,
        modifier = Modifier.longPressMenuGuard(),
    ) {
        BackHandler { onDismiss() }
        if (!description.isNullOrBlank()) {
            Text(description.orEmpty(), style = stageText(18, 400), color = StageColors.Muted)
        }
        if (canRecord && clashWith != null && recording == null) {
            Spacer(Modifier.height(14.mpx))
            Text(
                stringResource(R.string.recording_clash_with, clashWith),
                style = if (compact) stageText(15, 500) else stageText(18, 400),
                color = StageColors.Danger,
            )
        }
        Spacer(Modifier.height(24.mpx))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.mpx, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(14.mpx),
        ) {
            if (canCatchup) {
                val startCatchup = {
                    when (catchupPlayer) {
                        SettingsRepository.CatchupPlayer.ASK -> showPlayerChooser = true
                        SettingsRepository.CatchupPlayer.INTERNAL -> onPlayCatchup()
                        SettingsRepository.CatchupPlayer.EXTERNAL -> onPlayCatchupExternal()
                    }
                }
                app.done.dynamic.ui.stage.StagePopupButton(stringResource(R.string.content_epg_watch_start), onClick = startCatchup, modifier = Modifier.focusRequester(fr), icon = OwnTVIcon.PLAY, compact = compact)
                app.done.dynamic.ui.stage.StagePopupButton(stringResource(R.string.content_epg_watch_channel), onClick = onWatch, primary = false, compact = compact)
            } else {
                app.done.dynamic.ui.stage.StagePopupButton(stringResource(R.string.content_epg_watch_channel), onClick = onWatch, modifier = Modifier.focusRequester(fr), icon = OwnTVIcon.PLAY, compact = compact)
            }
            if (canRecord) {
                when (recording?.status) {
                    RecordingStatus.RECORDING -> app.done.dynamic.ui.stage.StagePopupButton(
                        stringResource(R.string.recording_stop),
                        onClick = onStopRecording,
                        primary = false,
                        compact = compact,
                    )
                    RecordingStatus.SCHEDULED -> app.done.dynamic.ui.stage.StagePopupButton(
                        stringResource(R.string.common_cancel),
                        onClick = onCancelRecording,
                        primary = false,
                        compact = compact,
                    )
                    else -> app.done.dynamic.ui.stage.StagePopupButton(
                        stringResource(
                            if (programme.stopMs <= System.currentTimeMillis()) {
                                R.string.recording_from_archive
                            } else {
                                R.string.recording_record
                            },
                        ),
                        onClick = onRecord,
                        primary = false,
                        compact = compact,
                    )
                }
            }
            if (canRecord && programme.stopMs > System.currentTimeMillis()) {
                app.done.dynamic.ui.stage.StagePopupButton(
                    stringResource(
                        if (seriesRuleActive) R.string.recording_stop_series
                        else R.string.recording_record_series,
                    ),
                    onClick = if (seriesRuleActive) onStopSeries else onRecordSeries,
                    primary = false,
                    compact = compact,
                )
            }
            app.done.dynamic.ui.stage.StagePopupButton(
                stringResource(if (isFavorite) R.string.content_epg_unfavourite else R.string.content_epg_favourite),
                onClick = onToggleFavorite,
                primary = false,
                icon = OwnTVIcon.FAVORITE,
                compact = compact,
            )
            app.done.dynamic.ui.stage.StagePopupButton(stringResource(R.string.settings_close), onClick = onDismiss, primary = false, compact = compact)
        }
    }
}

@Composable
internal fun CatchupPlayerChooser(
    onInternal: () -> Unit,
    onExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.settings_catchup_player),
        body = stringResource(R.string.content_epg_player_choice_description),
        width = 700.mpx,
        buttons = { app.done.dynamic.ui.stage.StagePopupButton(stringResource(R.string.common_cancel), onClick = onDismiss, primary = false) },
    ) {
        BackHandler { onDismiss() }
        app.done.dynamic.ui.stage.StagePopupOption(
            title = stringResource(R.string.content_epg_own_player), onClick = onInternal,
            modifier = Modifier.focusRequester(fr), leading = { app.done.dynamic.ui.stage.StagePopupIcon(OwnTVIcon.PLAY) },
        )
        app.done.dynamic.ui.stage.StagePopupOption(
            title = stringResource(R.string.content_epg_external_player), onClick = onExternal,
            leading = { app.done.dynamic.ui.stage.StagePopupIcon(OwnTVIcon.EXTERNAL) },
        )
    }
}
