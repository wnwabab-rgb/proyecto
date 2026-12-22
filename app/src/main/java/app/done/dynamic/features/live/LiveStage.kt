package app.done.dynamic.features.live

import app.done.dynamic.ui.theme.stageTone
import app.done.dynamic.ui.theme.stageShadow
import androidx.compose.foundation.background
import app.done.dynamic.ui.stage.StageFocus
import coil3.compose.AsyncImage
import coil3.request.allowHardware
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ChannelEntity
import app.done.dynamic.core.epg.displayLogoUrl
import app.done.dynamic.core.live.EpgNowNext
import app.done.dynamic.core.live.ProviderName
import app.done.dynamic.core.live.ProviderTags
import app.done.dynamic.core.parser.EpgDetails
import app.done.dynamic.core.parser.XtEpgEntry
import app.done.dynamic.features.home.timeLeftText
import app.done.dynamic.ui.components.ChannelLogoTile
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.DOneSpinner
import app.done.dynamic.ui.components.trapVerticalFocusExit
import app.done.dynamic.ui.format.rememberSystemTimeFormatter
import app.done.dynamic.ui.stage.shownColor
import app.done.dynamic.ui.stage.PlaylistMark
import app.done.dynamic.ui.stage.StageGroupLabel
import app.done.dynamic.ui.stage.StageLiveBadge
import app.done.dynamic.ui.stage.StagePlaylistMark
import app.done.dynamic.ui.stage.StageProgress
import app.done.dynamic.ui.stage.StageRow
import app.done.dynamic.ui.stage.StageSearchField
import app.done.dynamic.ui.stage.StageSheetItem
import app.done.dynamic.ui.stage.StageSpecChip
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.stage.StageTag
import app.done.dynamic.ui.stage.drawInnerRing
import app.done.dynamic.ui.stage.stageGlass
import app.done.dynamic.ui.stage.stageSelectedBar
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.StageRadii
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.mpxSp
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

/*
 * Live TV in the Stage design: the header, the channel rows, the stage on the right,
 * and the category list as a sheet (Stage layout) or a column (Separate panels). LiveScreen owns the
 * state and the focus plumbing; these only draw.
 */

private val Tabular = "tnum"

/** "Live TV" 46/800, then the crumb: "‹ **Sky Cinema** · 9 channels" (no ‹ when the column is on screen). */
@Composable
internal fun LiveHeader(category: String, count: Int?, showChevron: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(22.mpx), verticalAlignment = Alignment.Bottom) {
        Text(stringResource(R.string.common_nav_live_tv), style = stageText(46, 800, (-1).mpxSp), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(
            Modifier.padding(bottom = 3.mpx),
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showChevron) DOneIcon(DOneIcon.CHEVRON_LEFT, StageColors.Muted, Modifier.size(20.mpx))
            Text(
                category, style = stageText(20, 700), color = stageAccent.accent,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (count != null) Text(
                "· " + pluralStringResource(R.plurals.content_live_channel_count, count, count),
                style = stageText(20, 500), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * `.chrow`: 84 high, 20 padding, 18 gap — number (50, right-aligned, 20/600 dim), white logo plate
 * 76×54, name 22/700, "programme · time left" 17 muted (the time part at 60%), a 300×4 progress line;
 * then the provider tags, ↺ for catch-up, ♥ when a favourite, and the playlist mark. Focused = FX.
 * [trailing] replaces that end group (the player's History sheet shows when each was watched).
 */
@Composable
internal fun LiveStageRow(
    channel: ChannelEntity,
    name: ProviderName,
    now: XtEpgEntry?,
    nowTitle: String?,
    isFavorite: Boolean,
    showNumber: Boolean,
    mark: PlaylistMark?,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    nowMs: Long = System.currentTimeMillis(),
    trailing: (@Composable () -> Unit)? = null,
    showBottomDivider: Boolean = true,
) {
    val formatTime = rememberSystemTimeFormatter()
    Column(Modifier.fillMaxWidth()) {
    StageSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = modifier
            .fillMaxWidth()
            .height(104.mpx)
            .onFocusChanged { if (it.hasFocus) onFocus() },
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.mpx),
            horizontalArrangement = Arrangement.spacedBy(16.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showNumber) {
                Text(
                    channel.number?.toString().orEmpty(),
                    style = stageText(18, 600).copy(textAlign = TextAlign.End, fontFeatureSettings = Tabular),
                    color = if (focused) Color.White else StageColors.Dim,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(44.mpx),
                )
            }
            LivePlate(channel.displayLogoUrl, 86.mpx, 56.mpx, fallbackLogoUrl = channel.logoUrl)
            Column(Modifier.weight(1f)) {
                Text(
                    name.name,
                    style = stageText(21, 700),
                    color = if (focused) Color.White else StageColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val title = now?.title ?: nowTitle
                if (!title.isNullOrBlank()) {
                    Spacer(Modifier.height(3.mpx))
                    Text(
                        title,
                        style = stageText(24, 700),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (now != null) {
                    Spacer(Modifier.height(6.mpx))
                    StageProgress(progressOf(now, nowMs), Modifier.width(260.mpx), flat = true)
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.mpx),
                ) {
                    if (now != null) {
                        Text(
                            text = "${formatTime(now.startMs)}-${formatTime(now.stopMs)}",
                            style = stageText(18, 600).copy(fontFeatureSettings = Tabular),
                            color = if (focused) Color.White else StageColors.Muted,
                            maxLines = 1,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.mpx), verticalAlignment = Alignment.CenterVertically) {
                        if (channel.catchup) DOneIcon(DOneIcon.REWIND, StageColors.Dim, Modifier.size(18.mpx))
                        if (isFavorite) DOneIcon(DOneIcon.FAVORITE, stageAccent.accent, Modifier.size(18.mpx), filled = true)
                        mark?.let { StagePlaylistMark(it) }
                    }
                }
            }
        }
    }
    if (showBottomDivider) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.mpx)
                .height(1.mpx)
                .background(Color.White.copy(alpha = 0.10f)),
        )
    }
    }
}

/**
 * Frameless channel logo stripped of baked white rectangular backgrounds via [rememberCleanLogoModel].
 * No container plate box behind logos; falls back cleanly to a subtle TV icon when no logo is present.
 */
@Composable
internal fun LivePlate(
    logoUrl: String?,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    radius: androidx.compose.ui.unit.Dp = StageRadii.Plate,
    fallbackLogoUrl: String? = null,
) {
    val primaryUrl = logoUrl?.trim()?.takeIf { it.isNotEmpty() }
    val secondaryUrl = fallbackLogoUrl?.trim()?.takeIf { it.isNotEmpty() && it != primaryUrl }
    // 0 = primary URL, 1 = secondary playlist URL, 2 = TV icon fallback (single shared 112x76 cache)
    var attempt by remember(primaryUrl, secondaryUrl) {
        mutableIntStateOf(if (primaryUrl != null) 0 else if (secondaryUrl != null) 1 else 2)
    }
    val activeUrl = when (attempt) {
        0 -> primaryUrl
        1 -> secondaryUrl
        else -> null
    }
    val model = app.done.dynamic.ui.components.rememberSizedLogoModel(activeUrl)
    Box(
        modifier = Modifier.size(width, height),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null && attempt < 2) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = {
                    attempt = if (attempt == 0 && secondaryUrl != null) 1 else 2
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            DOneIcon(DOneIcon.LIVE_TV, tint = StageColors.Dim, modifier = Modifier.size(height * 0.52f))
        }
    }
}

internal fun minutesLeft(p: XtEpgEntry, nowMs: Long = System.currentTimeMillis()): Long =
    ((p.stopMs - nowMs).coerceAtLeast(0) + 59_999) / 60_000

internal fun progressOf(p: XtEpgEntry, nowMs: Long = System.currentTimeMillis()): Float {
    val span = (p.stopMs - p.startMs).coerceAtLeast(1)
    return ((nowMs - p.startMs).toFloat() / span).coerceIn(0f, 1f)
}

/**
 * The wall clock, ticking on each minute boundary. A row's time left and progress read the clock only
 * when it recomposes, and a row whose programme has not changed is skipped — so without a ticking
 * input they freeze at the moment the list was drawn.
 */
@Composable
internal fun rememberMinuteClock(): Long {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000 - (System.currentTimeMillis() % 60_000))
            nowMs = System.currentTimeMillis()
        }
    }
    return nowMs
}

/** "18:45 – 20:30 · Horror · 2026 · FSK 16": the time range, then only the details the feed carries. */
@Composable
private fun detailsLine(now: XtEpgEntry, details: EpgDetails?): String {
    val formatTime = rememberSystemTimeFormatter()
    val length = details?.lengthMin?.let { stringResource(R.string.player_duration_minutes, it) }
    return (
        listOf(stringResource(R.string.content_live_time_range_plain, formatTime(now.startMs), formatTime(now.stopMs))) +
            details?.categoryList.orEmpty() +
            listOfNotNull(details?.year?.toString(), details?.rating, length)
        ).joinToString(" · ")
}

/**
 * The stage (`cLiveStage`): the preview video (16:9, radius 28) with the LIVE badge, the stream facts
 * and the channel in the lower corner; below it the programme title 42/800, the details line, the
 * progress and time left, the synopsis, and what is on next (accent time) and later. It is for reading
 * only: the whole schedule, with what each programme can do, is the Program details page.
 */
@Composable
internal fun LiveStagePane(
    channel: ChannelEntity?,
    channelName: String?,
    nowNext: EpgNowNext?,
    previewEngine: app.done.dynamic.player.LivePreviewEngine,
    showVideo: Boolean,
    singleSessionBlocked: Boolean,
    showNumber: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val now = nowNext?.now
    val clockMs = rememberMinuteClock()
    val accent = stageAccent.accent
    val formatTime = rememberSystemTimeFormatter()
    val panelShape = RoundedCornerShape(16.mpx)
    val progImageUrl = remember(channel?.epgChannelId, now?.startMs, now?.title) {
        if (now == null) null
        else app.done.dynamic.core.epg.EpgProgrammeIcons.find(channel?.epgChannelId, now.startMs, now.title)
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.mpx),
    ) {
        // Borderless programme info on pure black (separated from upcoming list by a 1.mpx hairline)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.mpx, vertical = 14.mpx),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.mpx),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    if (!channelName.isNullOrBlank()) {
                        val numPrefix = if (showNumber && channel?.number != null) "CH ${channel.number} · " else ""
                        Text(
                            text = "$numPrefix$channelName",
                            style = stageText(19, 700),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.mpx))
                    }
                    if (now != null) {
                        val durMin = ((now.stopMs - now.startMs) / 60_000L).coerceAtLeast(1L)
                        val durLabel = if (durMin >= 60L) "${durMin / 60}h ${(durMin % 60).toString().padStart(2, '0')}m" else "${durMin}m"
                        Text(
                            text = now.title,
                            style = stageText(32, 800),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.mpx))
                        Text(
                            text = "${formatTime(now.startMs)} - ${formatTime(now.stopMs)}  ·  $durLabel",
                            style = stageText(18, 600).copy(fontFeatureSettings = Tabular),
                            color = StageColors.Muted,
                            maxLines = 1,
                        )
                    }
                }
                if (!progImageUrl.isNullOrBlank()) {
                    val imgCtx = coil3.compose.LocalPlatformContext.current
                    val imgReq = remember(progImageUrl, imgCtx) {
                        coil3.request.ImageRequest.Builder(imgCtx)
                            .data(progImageUrl)
                            .size(288, 162)
                            .scale(coil3.size.Scale.FIT)
                            .precision(coil3.size.Precision.INEXACT)
                            .allowHardware(true)
                            .build()
                    }
                    AsyncImage(
                        model = imgReq,
                        contentDescription = now?.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(288.mpx, 162.mpx)
                            .clip(RoundedCornerShape(10.mpx)),
                    )
                }
            }
            if (now != null) {
                val cats = nowNext.nowDetails?.categoryList?.takeIf { it.isNotEmpty() }?.joinToString(" · ")
                if (!cats.isNullOrBlank()) {
                    Spacer(Modifier.height(10.mpx))
                    Text(
                        text = cats,
                        style = stageText(20, 700),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                now.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Spacer(Modifier.height(10.mpx))
                    Text(
                        text = desc,
                        style = stageText(19, 400).copy(lineHeight = 27.mpxSp),
                        color = Color(0xFFD6DFDC),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(16.mpx))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.mpx)) {
                    StageProgress(progressOf(now, clockMs), Modifier.weight(1f), flat = true)
                    Text(
                        text = timeLeftText(minutesLeft(now, clockMs)),
                        style = stageText(17, 600).copy(fontFeatureSettings = Tabular),
                        color = StageColors.Muted,
                        maxLines = 1,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.content_epg_no_programme),
                    style = stageText(18, 400),
                    color = StageColors.Muted,
                )
            }
        }

        // Bottom schedule: up to 7 upcoming programmes grouped by HOY / MANANA (same typography).
        val upcomingList = buildList {
            nowNext?.next?.let(::add)
            nowNext?.upcoming?.forEach { if (size < 7) add(it) }
        }
        if (upcomingList.isNotEmpty()) {
            val todayKey = remember(clockMs) {
                val c = java.util.Calendar.getInstance().apply { timeInMillis = clockMs }
                c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
            }
            fun dayKeyOf(ms: Long): Int {
                val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
                return c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
            }
            val todayItems = upcomingList.filter { dayKeyOf(it.startMs) <= todayKey }
            val tomorrowItems = upcomingList.filter { dayKeyOf(it.startMs) > todayKey }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.12f)),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.mpx, vertical = 12.mpx),
                verticalArrangement = Arrangement.spacedBy(10.mpx),
            ) {
                @Composable
                fun renderProgRow(prog: app.done.dynamic.core.parser.XtEpgEntry) {
                    val inMin = ((prog.startMs - clockMs) / 60_000L).coerceAtLeast(1L)
                    val inLabel = if (inMin >= 60L) "en ${inMin / 60}h ${inMin % 60} min" else "en $inMin min"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatTime(prog.startMs),
                            style = stageText(23, 700).copy(fontFeatureSettings = Tabular),
                            color = accent,
                            maxLines = 1,
                        )
                        Text(
                            text = prog.title,
                            style = stageText(25, 700),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = inLabel,
                            style = stageText(19, 500),
                            color = StageColors.Muted,
                            maxLines = 1,
                        )
                    }
                }
                if (todayItems.isNotEmpty()) {
                    Text(
                        text = "HOY",
                        style = stageText(13, 800, 0.12.em),
                        color = StageColors.Dim,
                        maxLines = 1,
                    )
                    todayItems.forEach { renderProgRow(it) }
                }
                if (tomorrowItems.isNotEmpty()) {
                    if (todayItems.isNotEmpty()) Spacer(Modifier.height(4.mpx))
                    Text(
                        text = "MAÑANA",
                        style = stageText(13, 800, 0.12.em),
                        color = StageColors.Dim,
                        maxLines = 1,
                    )
                    tomorrowItems.forEach { renderProgRow(it) }
                }
            }
        }
    }
}

/**
 * One "20:30  Kingdom of the Planet of the Apes" entry under the stage, 18 px. Next has the accent
 * time and full-colour title, later is muted. Display only.
 */
@Composable
private fun LiveScheduleItem(p: XtEpgEntry, accentTime: Boolean) {
    val formatTime = rememberSystemTimeFormatter()
    val a = stageAccent
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontFeatureSettings = Tabular, color = if (accentTime) a.accent else StageColors.Muted)) {
                append(formatTime(p.startMs))
            }
            append("  ")
            append(p.title)
        },
        style = stageText(18, 400), color = if (accentTime) StageColors.Text else StageColors.Muted,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.mpx, vertical = 6.mpx),
    )
}

/** Scroll only as far as the focused item, plus one row of room, needs (the TV default pins it a third down). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal val edgeScrollSpec = object : androidx.compose.foundation.gestures.BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // One row of room kept ahead of the highlight, so the next row is already laid out: a held
        // ▲/▼ otherwise outran the list at the edge and stopped.
        val room = size.coerceAtMost((containerSize - size).coerceAtLeast(0f) / 2f)
        val lead = offset - room
        val trailing = offset + size + room - containerSize
        return when {
            lead >= 0f && trailing <= 0f -> 0f
            lead < 0f || size > containerSize -> lead
            else -> trailing
        }
    }
}

/** A category as the Stage sheet / column shows it: the rail item, its parsed name and its count. */
internal data class LiveCategoryEntry(
    val item: LiveRailItem,
    val label: String,
    val name: ProviderName?,
    val icon: DOneIcon?,
    val count: Int?,
    val mark: PlaylistMark?,
)

/**
 * Live TV's category list as the sheet and column draw it — the fixed entries with their icons, the
 * provider groups parsed into name and tags — and the "GROUPS · DE" heading above the groups. The TV
 * Guide's category sheet is this same list.
 */
@Composable
internal fun liveCategoryEntries(railItems: List<LiveRailItem>, railCounts: Map<app.done.dynamic.core.live.LiveKey, Int>): Pair<List<LiveCategoryEntry>, String> {
    val entries = railItems.map { item ->
        val label = if (item.key == app.done.dynamic.core.live.LiveKey.History) "Seguir viendo" else item.displayLabel()
        val parsed = if (item.key is app.done.dynamic.core.live.LiveKey.Folder || item.key is app.done.dynamic.core.live.LiveKey.Custom) ProviderTags.parse(label) else null
        LiveCategoryEntry(
            item = item,
            label = parsed?.name ?: label,
            name = parsed,
            icon = when (item.key) {
                app.done.dynamic.core.live.LiveKey.Favorites -> DOneIcon.FAVORITE
                app.done.dynamic.core.live.LiveKey.History -> DOneIcon.HISTORY
                app.done.dynamic.core.live.LiveKey.Catchup -> DOneIcon.REWIND
                app.done.dynamic.core.live.LiveKey.All -> DOneIcon.LIVE_TV
                else -> if (item.locked) DOneIcon.LOCK else null
            },
            count = if (item.sealed) null else railCounts[item.key],
            mark = null,
        )
    }
    val groupCountry = ProviderTags.sharedCountry(entries.mapNotNull { it.name })
    // A group keeps its "UK|" unless the heading below says it for every group.
    val labelled = entries.map { e -> e.name?.let { e.copy(label = ProviderTags.groupLabel(it, groupCountry)) } ?: e }
    val heading = (if (groupCountry != null) stringResource(R.string.content_live_groups_country, groupCountry) else stringResource(R.string.content_live_groups))
        .uppercase(androidx.compose.ui.text.intl.Locale.current.platformLocale)
    return labelled to heading
}

/**
 * The categories: the glass sheet (450 wide, radius 32, "Categories · Live TV") or the flat
 * column (the Movies column). Search, the fixed entries with icons and counts, then
 * "GROUPS · DE" and the provider groups with their tags, counts and playlist marks. The selected
 * category is accent text plus the dot (sheet) or the 4 px bar (column).
 *
 * Focus rules: entering lands on the open category, never a row only browsed;
 * vertical exits are trapped; Right hands focus to the channel list ([onNavigateRight]).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun LiveCategories(
    entries: List<LiveCategoryEntry>,
    selectedIndex: Int,
    groupsHeading: String,
    sheet: Boolean,
    listState: LazyListState,
    onSelect: (Int) -> Unit,
    onLongSelect: (Int) -> Unit,
    onNavigateRight: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    focusRowIndex: Int? = null,
    onRowFocused: () -> Unit = {},
    /** Which row has focus as the user moves (Movies / Series: CH± steps from it without selecting). */
    onRowFocus: (Int) -> Unit = {},
    /** The sheet's heading and the line beside it; the TV Guide says "Guide category · Same list as Live TV". */
    sheetTitle: String = stringResource(R.string.content_category_browser_title),
    sheetHint: String = stringResource(R.string.common_nav_live_tv),
    /** The category search, held by the screen's view model so it survives the player (issue: a
     *  search for one of 100 categories was gone on return). Null = kept here, for this composition. */
    searchQuery: String? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    onContentSearchChange: ((String) -> Unit)? = null,
    onSubmitContentSearch: ((String) -> Unit)? = null,
    contentSearchActionLabel: String? = null,
    contentSearchHint: String? = null,
    /** The category search is being typed in (the player's sheet then leaves ◀ to the text cursor). */
    onSearchEditingChange: (Boolean) -> Unit = {},
) {
    var localQuery by remember { mutableStateOf("") }
    val query = searchQuery ?: localQuery
    val setQuery: (String) -> Unit = onSearchQueryChange ?: { localQuery = it }
    val visible = remember(entries, query) {
        val q = query.trim()
        if (q.isEmpty()) entries.indices.toList() else entries.indices.filter { entries[it].label.contains(q, ignoreCase = true) }
    }
    val rowFocusers = remember(visible.size) { List(visible.size) { FocusRequester() } }
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // CH+/− in the categories changes the selection; the highlight follows it there.
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIndex) {
        val pos = visible.indexOf(selectedIndex)
        if (!hasFocus || pos < 0) return@LaunchedEffect
        runCatching { listState.scrollToItem(pos + 1) } // +1: the search field is item 0
        withFrameNanos { }
        runCatching { rowFocusers[pos].requestFocus() }
    }
    LaunchedEffect(focusRowIndex, visible) {
        val target = focusRowIndex ?: return@LaunchedEffect
        visible.indexOf(target).takeIf { it >= 0 }?.let { pos ->
            // A row further than the screen (a CH± jump) is not composed yet: scroll to it first.
            if (!runCatching { rowFocusers[pos].requestFocus() }.getOrDefault(false)) {
                runCatching { listState.scrollToItem(pos + 1) } // +1: the search field is item 0
                withFrameNanos { }
                runCatching { rowFocusers[pos].requestFocus() }
            }
        }
        onRowFocused()
    }
    // The search stays until it is cleared: Back inside the list clears it and returns to the field,
    // so a long filtered list is one press from the top. With no search, Back does what it always did.
    androidx.activity.compose.BackHandler(enabled = hasFocus && query.isNotEmpty()) {
        setQuery("")
        onContentSearchChange?.invoke("")
        scope.launch {
            runCatching { listState.scrollToItem(0) }
            withFrameNanos { }
            runCatching { searchFocus.requestFocus() }
        }
    }
    // Where the fixed entries end and the provider groups begin (the "GROUPS · DE" heading).
    val firstGroup = entries.indexOfFirst {
        val k = it.item.key
        k is app.done.dynamic.core.live.LiveKey.Folder || (k is app.done.dynamic.core.live.LiveKey.Custom && k.id != "__recent_14d__")
    }
    val rightKey = Modifier.onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) { onNavigateRight(); true } else false
    }
    val a = stageAccent
    Column(
        modifier
            .then(if (sheet) Modifier.background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(16.mpx)).border(1.mpx, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.mpx)).padding(horizontal = 16.mpx, vertical = 22.mpx) else Modifier),
    ) {
        if (sheet) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.mpx, end = 14.mpx, bottom = 16.mpx),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sheetTitle, style = stageText(26, 800), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(sheetHint, style = stageText(17, 400), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.mpx))
            }
        }
        // Edge-only scrolling, as the channel list (no double step on ▼).
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides edgeScrollSpec) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { hasFocus = it.hasFocus }
                .focusProperties {
                    onEnter = {
                        val pos = visible.indexOf(selectedIndex)
                        val target = if (pos in rowFocusers.indices) rowFocusers[pos] else searchFocus
                        if (!runCatching { target.requestFocus() }.getOrDefault(false)) {
                            scope.launch {
                                runCatching { listState.scrollToItem(if (pos >= 0) pos + 1 else 0) }
                                withFrameNanos { }
                                runCatching { target.requestFocus() }
                            }
                        }
                    }
                }
                .trapVerticalFocusExit()
                .focusGroup(),
            // Room for the 2 px outer focus ring, which the list would otherwise clip.
            contentPadding = PaddingValues(start = 4.mpx, end = 4.mpx, top = 4.mpx, bottom = 8.mpx),
        ) {
            item(key = "__search__") {
                StageSearchField(
                    query = query,
                    onQueryChange = { q ->
                        setQuery(q)
                        onContentSearchChange?.invoke(q)
                    },
                    placeholder = contentSearchHint ?: stringResource(R.string.content_search_categories).trimEnd('…'),
                    onEditingChange = onSearchEditingChange,
                    onSearchSubmitted = {
                        if (onSubmitContentSearch != null) onSubmitContentSearch(query.trim())
                        else onNavigateRight()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (sheet) 8.mpx else 0.mpx, end = if (sheet) 8.mpx else 0.mpx, bottom = if (sheet) 14.mpx else 16.mpx)
                        .focusRequester(searchFocus)
                        .then(if (query.isEmpty() || onContentSearchChange != null || onSubmitContentSearch != null) rightKey else Modifier),
                    height = if (sheet) 54.mpx else 48.mpx,
                    radius = if (sheet) 16.mpx else 15.mpx,
                    horizontalPadding = if (sheet) 16.mpx else 18.mpx,
                )
            }
            val hasContentAction = onSubmitContentSearch != null && query.isNotBlank()
            if (hasContentAction) {
                val actionText = contentSearchActionLabel?.let { "$it: \"$query\"" } ?: "Ver resultados: \"$query\""
                item(key = "__search_results_jump__") {
                    StageSurface(
                        onClick = {
                            if (onSubmitContentSearch != null) onSubmitContentSearch(query.trim())
                            else onNavigateRight()
                        },
                        radius = 14.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier
                            .background(stageAccent.accent.copy(alpha = 0.16f), RoundedCornerShape(14.mpx)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (sheet) 8.mpx else 0.mpx, vertical = 4.mpx)
                            .height(50.mpx)
                            .then(rightKey),
                        contentAlignment = Alignment.CenterStart,
                    ) { focused ->
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.mpx),
                        ) {
                            DOneIcon(DOneIcon.SEARCH, if (focused) StageColors.FxText else stageAccent.accent, Modifier.size(18.mpx))
                            Text(
                                text = actionText,
                                style = stageText(16, 700),
                                color = if (focused) StageColors.FxText else StageColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            DOneIcon(DOneIcon.CHEVRON, if (focused) StageColors.FxText else StageColors.Muted, Modifier.size(16.mpx))
                        }
                    }
                }
            }
            visible.forEachIndexed { pos, index ->
                val entry = entries[index]
                if (index == firstGroup && query.isBlank()) {
                    item(key = "__groups__") {
                        if (sheet) StageGroupLabel(groupsHeading, sheet = true)
                        else Text(
                            groupsHeading, style = stageText(15f, 800, 0.10.em), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 14.mpx, top = 8.mpx, bottom = 8.mpx),
                        )
                    }
                }
                item(key = entry.item.key.toString()) {
                    val rowModifier = Modifier.focusRequester(rowFocusers[pos]).then(rightKey)
                        .onFocusChanged { if (it.hasFocus) onRowFocus(index) }
                    val selected = index == selectedIndex
                    if (sheet) {
                        StageSheetItem(
                            text = entry.label,
                            onClick = { onSelect(index) },
                            icon = entry.icon,
                            count = entry.count?.let { app.done.dynamic.ui.components.formatCount(it) },
                            selected = selected,
                            maxLines = 2,
                            tags = if (entry.name?.tags.isNullOrEmpty()) null else { focused ->
                                entry.name.tags.forEach { StageTag(it, onAccent = if (focused) a.onAccent else null) }
                            },
                            trailing = entry.mark?.let { m -> { _ -> StagePlaylistMark(m) } },
                            onLongClick = { onLongSelect(index) },
                            modifier = rowModifier,
                        )
                    } else {
                        LiveColumnItem(entry, selected, onClick = { onSelect(index) }, onLongClick = { onLongSelect(index) }, modifier = rowModifier)
                    }
                }
            }
        }
        }
    }
}

/**
 * `.fcat` (the Separate column): 52 high, radius 15, 18.5/600, gap 12, 2 px between rows; the
 * selected one is accent text with the 4 px glowing bar at its left edge; one tag, the count 15/700
 * dim, and the playlist's 7 px dot. Focused = FILLED.
 */
@Composable
private fun LiveColumnItem(
    entry: LiveCategoryEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val a = stageAccent
    StageSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        radius = 15.mpx,
        modifier = modifier.fillMaxWidth().padding(bottom = 3.mpx).heightIn(min = 60.mpx)
            .then(if (selected) Modifier.stageSelectedBar(a.accent, 14.mpx) else Modifier),
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.mpx, vertical = 7.mpx),
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val on = if (focused) a.onAccent else null
            entry.icon?.let { DOneIcon(it, on ?: StageColors.Muted, Modifier.size(20.mpx)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.mpx)) {
                Text(
                    entry.label, style = stageText(22.5f, 700),
                    color = on ?: if (selected) a.accent else stageTone(Color(0xFFCDD7D3), StageColors.ItemText),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                // Tags on their own line, so a long name is never cut for them.
                val tags = entry.name?.tags.orEmpty()
                if (tags.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.mpx)) { tags.forEach { StageTag(it, onAccent = on) } }
            }
            entry.count?.let { Text(app.done.dynamic.ui.components.formatCount(it), style = stageText(17.5f, 700), color = on ?: StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            entry.mark?.let { m -> Box(Modifier.size(7.mpx).background(m.shownColor, RoundedCornerShape(50))) }
        }
    }
}
