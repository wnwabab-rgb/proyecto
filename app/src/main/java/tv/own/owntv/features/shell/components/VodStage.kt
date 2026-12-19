package tv.own.owntv.features.shell.components

import tv.own.owntv.ui.theme.stageTone
import tv.own.owntv.ui.stage.StageTitleArt
import tv.own.owntv.ui.stage.backdropLeftWash
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import tv.own.owntv.R
import tv.own.owntv.core.live.LiveKey
import tv.own.owntv.core.metadata.CastMember
import tv.own.owntv.core.metadata.HeadlineTitle
import tv.own.owntv.core.metadata.MetadataImages
import tv.own.owntv.core.model.ContentMenu
import tv.own.owntv.core.settings.SettingsRepository.SortMode
import tv.own.owntv.features.epg.GuideMenuHost
import tv.own.owntv.features.live.LiveCategoryEntry
import tv.own.owntv.features.live.LiveRailItem
import tv.own.owntv.core.live.ProviderTags
import tv.own.owntv.features.live.displayLabel
import tv.own.owntv.ui.components.MenuAction
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.arranged
import tv.own.owntv.ui.stage.PlaylistMark
import tv.own.owntv.ui.stage.StageGroupLabel
import tv.own.owntv.ui.stage.StageKeyHints
import tv.own.owntv.ui.stage.StageMenuHeader
import tv.own.owntv.ui.stage.StageMenuItem
import tv.own.owntv.ui.stage.StagePlaylistMark
import tv.own.owntv.ui.stage.StageProgress
import tv.own.owntv.ui.stage.StageRow
import tv.own.owntv.ui.stage.StageTag
import tv.own.owntv.ui.stage.drawInnerRing
import tv.own.owntv.ui.stage.stageGlass
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.format.localizedInteger
import tv.own.owntv.ui.theme.dissolveEdges
import tv.own.owntv.ui.theme.gradientWash
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.mpxSp
import tv.own.owntv.ui.theme.ownTvTween
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

/*
 * Movies & Series in the Stage design: the header, the Cinematic backdrop and hero,
 * the Separate details card, the list row, the sort and options menus, and the category list's
 * entries. MoviesScreen and SeriesScreen own the state and the focus plumbing; these only draw.
 */

/** What a title shows in the hero (Cinematic) and the details card (Separate); every part is optional. */
internal data class VodTitleInfo(
    val title: String,
    val logoUrl: String?,
    /** The Cinematic backdrop; never a poster stretched to 1400 wide. */
    val backdropUrl: String?,
    val posterUrl: String?,
    val year: Int?,
    val genres: List<String>,
    val runtimeSecs: Int?,
    val rating: Double?,
    val tags: List<String>,
    val plot: String?,
    val cast: List<CastMember>,
)

/** A rating as the design writes it: one decimal, in the user's number format ("8.4", "8,4"). */
internal fun vodRating(rating: Double): String = String.format(Locale.getDefault(), "%.1f", rating)

/** "1 h 42 min", or "48 min" under an hour. */
@Composable
internal fun vodRuntime(secs: Int): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    return if (h > 0) stringResource(R.string.home_duration_hours_minutes, h, m) else stringResource(R.string.player_duration_minutes, m)
}

/**
 * The outlined quality badges for a title — "4K", "HDR10", "5.1" and the like.
 *
 * Both halves come from what the provider advertised in the item's own name, parsed at sync time:
 * [qualityRank] is the resolution ladder core assigns, and [advertisedCapabilities] is its
 * "•"-joined list of HDR and audio markers. They are technical tokens, not prose — "4K" is "4K" in
 * every language — so nothing here is translated.
 */
fun cinematicQualityBadges(qualityRank: Int, advertisedCapabilities: String?): List<String> = buildList {
    when (qualityRank) {
        5 -> add("8K")
        4 -> add("4K")
        3 -> add("1080p")
        2 -> add("720p")
        1 -> add("SD")
    }
    advertisedCapabilities?.split("•")?.forEach { it.trim().takeIf(String::isNotEmpty)?.let(::add) }
}

/** "Movies" 46/800, then the crumb "‹ **Disney+ Kids Movies** · 136 titles" (no ‹ when the column is on screen). */
@Composable
internal fun VodHeader(section: String, category: String, count: String?, showChevron: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(22.mpx), verticalAlignment = Alignment.Bottom) {
        Text(section, style = stageText(46, 800, (-1).mpxSp), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(
            Modifier.padding(bottom = 3.mpx),
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showChevron) OwnTVIcon(OwnTVIcon.CHEVRON_LEFT, StageColors.Muted, Modifier.size(20.mpx))
            Text(
                category, style = stageText(20, 700), color = stageAccent.accent,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (count != null) Text("· $count", style = stageText(20, 500), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "136 titles" / "32 series" for the crumb. */
@Composable
internal fun vodCount(series: Boolean, count: Int): String =
    pluralStringResource(if (series) R.plurals.content_vod_series_count else R.plurals.content_vod_title_count, count, count)

/** How long the cursor must rest on a title before its artwork is fetched (holding ▶ past a row loads nothing). */
private const val BACKDROP_SETTLE_MS = 320L

/**
 * `.fadeimg` behind the Cinematic hero: 1400 of the 1920 width at 1400×720, top right, dissolving into
 * the page on its left (34%) and bottom (38%), under the left and bottom washes so the hero always reads.
 */
@Composable
internal fun VodCinematicBackdrop(url: String?, series: Boolean, modifier: Modifier = Modifier) {
    var settled by remember { mutableStateOf(url) }
    // Art already shown once is in the image cache: it swaps at once; only new art waits the settle.
    val seen = remember { HashSet<String>() }
    LaunchedEffect(url) {
        if (url != settled) {
            if (url == null || url !in seen) delay(BACKDROP_SETTLE_MS)
            settled = url
        }
        url?.let { if (seen.size > 300) seen.clear(); seen += it }
    }
    val wash = StageColors.Wash
    // Compact 16:9 top-right backdrop with natural brightness (zero stacked full-screen darkening layers).
    Box(modifier.fillMaxWidth(0.60f).aspectRatio(16f / 9f)) {
        val platformCtx = LocalPlatformContext.current
        Crossfade(targetState = settled, animationSpec = ownTvTween(120), label = "vodBackdrop") { u ->
            if (!u.isNullOrBlank()) {
                val req = remember(u, platformCtx) {
                    ImageRequest.Builder(platformCtx)
                        .data(u)
                        .size(720, 405)
                        .scale(coil3.size.Scale.FIT)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    alpha = 0.90f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(
            Modifier.fillMaxSize().gradientWash(
                vertical = false,
                0.00f to wash,
                0.24f to wash.copy(alpha = 0.68f),
                0.56f to Color.Transparent,
                1.00f to Color.Transparent,
            ),
        )
        Box(
            Modifier.fillMaxSize().gradientWash(
                vertical = true,
                0.00f to Color.Transparent,
                0.52f to Color.Transparent,
                0.84f to wash.copy(alpha = 0.72f),
                1.00f to wash,
            ),
        )
    }
}

/**
 * The Cinematic hero: title art 170 high (the name in 92/800 when there is none or it
 * fails to load), the meta line, a two-line synopsis and six cast photos. Display only — focus never
 * leaves the poster row.
 */
@Composable
internal fun VodHero(
    info: VodTitleInfo,
    modifier: Modifier = Modifier,
    onClickPlot: (() -> Unit)? = null,
    sectionLabel: String? = null,
    categoryLabel: String? = null,
    itemCount: Int? = null,
) {
    // Display-only hero bounded cleanly above the grid: shows section · category breadcrumb + ◀ Categorías hint.
    Column(modifier.clipToBounds()) {
        if (!sectionLabel.isNullOrBlank() || !categoryLabel.isNullOrBlank()) {
            val accentColor = stageAccent.accent
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.mpx),
                modifier = Modifier.padding(bottom = 6.mpx),
            ) {
                OwnTVIcon(OwnTVIcon.CHEVRON_LEFT, StageColors.Muted, Modifier.size(21.mpx))
                if (!sectionLabel.isNullOrBlank()) {
                    Text(
                        sectionLabel + if (!categoryLabel.isNullOrBlank()) " ·" else "",
                        style = stageText(21, 500),
                        color = StageColors.Muted,
                        maxLines = 1,
                    )
                }
                if (!categoryLabel.isNullOrBlank()) {
                    Text(
                        categoryLabel,
                        style = stageText(21, 700),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (itemCount != null && itemCount > 0) {
                    Text(
                        localizedInteger(itemCount, grouping = false),
                        style = stageText(15, 800),
                        color = StageColors.Text,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.mpx))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 10.mpx, vertical = 2.mpx),
                    )
                }
                Spacer(Modifier.width(8.mpx))
                tv.own.owntv.ui.stage.StageKeyHints(
                    listOf("◀" to "Categorías"),
                    textSize = 15,
                )
            }
        }
        var logoFailed by remember(info.logoUrl) { mutableStateOf(false) }
        val hasLogo = !info.logoUrl.isNullOrBlank() && !logoFailed
        if (hasLogo) {
            Box(Modifier.fillMaxWidth(0.76f).height(124.mpx), contentAlignment = Alignment.BottomStart) {
                StageTitleArt(
                    url = info.logoUrl,
                    contentDescription = null,
                    alignment = Alignment.BottomStart,
                    onFailed = { logoFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            VodHeroTitle(info.title, Modifier.padding(bottom = 4.mpx))
        }
        val runtimeLabel = info.runtimeSecs?.let { vodRuntime(it) }
        VodMeta(
            parts = listOfNotNull(info.year?.toString(), info.genres.takeIf { it.isNotEmpty() }?.joinToString(", "), runtimeLabel),
            rating = info.rating, tags = info.tags, size = 19,
            highlightParts = setOfNotNull(info.year?.toString(), runtimeLabel),
            modifier = Modifier.padding(top = 4.mpx, bottom = 8.mpx),
        )
        info.plot?.takeIf { it.isNotBlank() }?.let { rawPlot ->
            val cleanPlot = rawPlot.replace(Regex("""\s+"""), " ").trim()
            val shadow = androidx.compose.ui.graphics.Shadow(
                color = Color.Black.copy(alpha = 0.75f),
                offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
                blurRadius = 6f,
            )
            Text(
                cleanPlot,
                style = stageText(18.5f, 500).copy(lineHeight = 24.mpxSp, shadow = shadow),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 1080.mpx)
                    .padding(top = 2.mpx),
            )
        }
    }
}

/**
 * The hero's title when there is no title art: 92/800 at most, shrinking to 48 and wrapping to a second
 * line so a long name fits instead of running off as "Building the Ban…" (#7.3). Shared with the series
 * page's header. A leading provider tag ("|MULTI| ") is not part of a headline.
 */
@Composable
internal fun VodHeroTitle(title: String, modifier: Modifier = Modifier) {
    BasicText(
        HeadlineTitle.of(title),
        modifier,
        style = stageText(52, 800, (-1.2f / 52f).em).copy(lineHeight = 1.15.em, color = StageColors.Text),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 30.mpxSp, maxFontSize = 52.mpxSp, stepSize = 2.mpxSp),
    )
}

/** `metaHtml`: "2026 • Animation, Family • 1 h 42 min • ★ 8.4 [4K] [HDR]", 600 weight, dots at 40%. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VodMeta(
    parts: List<String>,
    rating: Double?,
    tags: List<String>,
    size: Int,
    modifier: Modifier = Modifier,
    highlightParts: Set<String> = emptySet(),
) {
    val text = stageTone(Color(0xFFD3DCD8), StageColors.Body)
    val items = parts + listOfNotNull(rating?.let { "★" })
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(14.mpx),
        verticalArrangement = Arrangement.spacedBy(6.mpx),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, part ->
            if (i > 0) Text("•", style = stageText(size, 600), color = text.copy(alpha = 0.4f))
            if (part == "★" && i == items.lastIndex && rating != null) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = StageColors.RatingStar)) { append("★") }
                        append(" " + vodRating(rating))
                    },
                    style = stageText(size, 600), color = text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else {
                val highlighted = part in highlightParts
                Text(
                    part,
                    style = stageText(size, if (highlighted) 700 else 600),
                    color = if (highlighted) StageColors.Text else text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        tags.forEach { StageTag(it) }
    }
}

/** `.cast`: photos 64 round with a 2 px white-14% ring, the initials on the mint→blue gradient when there is no photo. */
@Composable
internal fun VodCast(cast: List<CastMember>, count: Int, modifier: Modifier = Modifier) {
    val castRing = StageColors.Ink.copy(alpha = 0.14f)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(20.mpx)) {
        cast.take(count).forEach { member ->
            Column(Modifier.width(84.mpx), horizontalAlignment = Alignment.CenterHorizontally) {
                val photo = MetadataImages.profile(member.profilePath)
                Box(
                    Modifier
                        .size(64.mpx)
                        .drawBehind { drawInnerRing(castRing, 2.mpx.toPx(), size.minDimension / 2f) }
                        .padding(2.mpx)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFCFE9E3), Color(0xFF9FB8FF)))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo != null) {
                        val castCtx = LocalPlatformContext.current
                        val castReq = remember(photo, castCtx) { ImageRequest.Builder(castCtx).data(photo).size(140, 140).build() }
                        AsyncImage(
                            model = castReq, contentDescription = null, contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(0f, -0.6f), modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            member.name.split(' ').mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase(),
                            style = stageText(22, 800), color = Color(0xFF0B1512), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(8.mpx))
                Text(
                    member.name, style = stageText(14.5f, 600).copy(lineHeight = (14.5f * 1.25f).mpxSp), color = StageColors.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * The Separate layout's details card (the "Poster panel"): glass, radius 30, padding 20 — the
 * art 290 high with the title art or name over a bottom shade, the title 32/800, the short meta line,
 * the genres in accent, a five-line synopsis, five cast photos at 92%, and the key hints at the bottom.
 */
@Composable
internal fun VodDetailsCard(info: VodTitleInfo?, hints: List<Pair<String, String>>, series: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.stageGlass(30.mpx).padding(20.mpx)) {
        if (info != null) {
            Column(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.fillMaxWidth().height(290.mpx).clip(RoundedCornerShape(20.mpx)).background(Color.Black.copy(alpha = 0.3f))) {
                    val art = info.backdropUrl ?: info.posterUrl
                    if (!art.isNullOrBlank()) {
                        val artCtx = LocalPlatformContext.current
                        val artReq = remember(art, artCtx) { ImageRequest.Builder(artCtx).data(art).size(480, 270).build() }
                        AsyncImage(
                            model = artReq, contentDescription = null, contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(if (series) 1f else -0.4f, -0.2f), modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(Modifier.fillMaxSize().gradientWash(true, 0f to Color.Transparent, 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)))
                    var logoFailed by remember(info.logoUrl) { mutableStateOf(false) }
                    if (!info.logoUrl.isNullOrBlank() && !logoFailed) {
                        StageTitleArt(
                            url = info.logoUrl,
                            contentDescription = null,
                            alignment = Alignment.BottomStart,
                            onFailed = { logoFailed = true },
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.mpx, bottom = 14.mpx, end = 18.mpx).height(126.mpx).fillMaxWidth(),
                        )
                    }
                    // No name over the art without title art: the line under it already says it (#7.3).
                }
                Column(Modifier.padding(horizontal = 4.mpx)) {
                    Text(
                        HeadlineTitle.of(info.title), style = stageText(24, 800), color = StageColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 18.mpx, bottom = 8.mpx),
                    )
                    val cardRuntime = info.runtimeSecs?.let { vodRuntime(it) }
                    VodMeta(
                        listOfNotNull(info.year?.toString(), cardRuntime),
                        info.rating,
                        info.tags,
                        17,
                        highlightParts = setOfNotNull(info.year?.toString(), cardRuntime),
                    )
                    if (info.genres.isNotEmpty()) {
                        Text(
                            info.genres.joinToString(" · "), style = stageText(16, 700), color = stageAccent.accent,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.mpx),
                        )
                    }
                    info.plot?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it, style = stageText(17, 400).copy(lineHeight = (17 * 1.45f).mpxSp), color = StageColors.Body,
                            maxLines = 8, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.mpx, bottom = 14.mpx),
                        )
                    }
                    if (info.cast.isNotEmpty()) {
                        VodCast(info.cast, 5, Modifier.graphicsLayer { scaleX = 0.92f; scaleY = 0.92f; transformOrigin = TransformOrigin(0f, 0f) })
                    }
                }
            }
        }
        StageKeyHints(hints, Modifier.align(Alignment.BottomStart).padding(start = 4.mpx, bottom = 2.mpx))
    }
}

/** "2026 · ★ 8.4 · 1 h 30 min" under a list row's title: only the parts the title has. */
@Composable
internal fun vodLine(year: Int?, rating: Double?, runtimeSecs: Int?): AnnotatedString {
    val runtime = runtimeSecs?.takeIf { it > 0 }?.let { vodRuntime(it) }
    return buildAnnotatedString {
        val parts = mutableListOf<() -> Unit>()
        year?.let { y -> parts += { append(y.toString()) } }
        rating?.takeIf { it > 0 }?.let { r -> parts += { withStyle(SpanStyle(color = StageColors.RatingStar)) { append("★") }; append(" " + vodRating(r)) } }
        runtime?.let { t -> parts += { append(t) } }
        parts.forEachIndexed { i, part -> if (i > 0) append(" · "); part() }
    }
}

/**
 * `.vrow` (List view): 118 high, radius 20, padding 16, gap 20 — the poster 66×99 radius
 * 10, the title 21/700, the line 16 muted, the resume progress (260 wide) when started, the playlist mark.
 */
@Composable
internal fun VodListRow(
    title: String,
    line: AnnotatedString,
    posterUrl: String?,
    placeholder: OwnTVIcon,
    progress: Float?,
    mark: PlaylistMark?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StageRow(onClick = onClick, onLongClick = onLongClick, height = 118.mpx, horizontalPadding = 16.mpx, gap = 20.mpx, modifier = modifier.fillMaxWidth()) { focused ->
        Box(Modifier.size(66.mpx, 99.mpx).clip(RoundedCornerShape(10.mpx)).background(StageColors.Ink.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
            if (!posterUrl.isNullOrBlank()) {
                val rowCtx = LocalPlatformContext.current
                val rowReq = remember(posterUrl, rowCtx) { ImageRequest.Builder(rowCtx).data(posterUrl).size(140, 210).build() }
                AsyncImage(model = rowReq, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                OwnTVIcon(placeholder, StageColors.Dim, Modifier.size(28.mpx))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = stageText(21, 700), color = if (focused) StageColors.FxText else StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) {
                Text(line, style = stageText(16, 400), color = StageColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.mpx))
            }
            if (progress != null && progress > 0f) StageProgress(progress, Modifier.padding(top = 10.mpx).width(260.mpx))
        }
        mark?.let { StagePlaylistMark(it) }
    }
}

/** Poster art for a grid / row card: the artwork, or the section's glyph on a quiet plate. */
@Composable
internal fun VodPosterArt(url: String?, placeholder: OwnTVIcon, fallbackTitle: String = "") {
    val platformCtx = LocalPlatformContext.current
    var retryAttempt by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url, failed, retryAttempt) {
        if (failed && retryAttempt < 1) {
            delay(750L)
            failed = false
            retryAttempt++
        }
    }
    val hasUrl = !url.isNullOrBlank() && (!failed || retryAttempt < 1)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D11)),
        contentAlignment = Alignment.Center,
    ) {
        if (hasUrl) {
            val req = remember(url, retryAttempt, platformCtx) {
                ImageRequest.Builder(platformCtx)
                    .data(url)
                    .size(180, 270)
                    .apply {
                        if (retryAttempt > 0) memoryCacheKey("${url}_r$retryAttempt")
                    }
                    .build()
            }
            AsyncImage(
                model = req,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { st ->
                    if (st is AsyncImagePainter.State.Error) failed = true
                    else if (st is AsyncImagePainter.State.Success) failed = false
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (fallbackTitle.isNotBlank()) {
            Text(
                text = fallbackTitle,
                style = stageText(15, 700),
                color = StageColors.Muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.mpx),
            )
        } else {
            OwnTVIcon(placeholder, StageColors.Dim, Modifier.size(40.mpx))
        }
    }
}

/** The four sort orders, in order, with the line each shows when it is not the current one. */
private val VodSorts = listOf(
    Triple(SortMode.PLAYLIST, R.string.content_sort_provider_order, R.string.content_sort_provider_order_hint),
    Triple(SortMode.ALPHA, R.string.settings_sort_alpha, null),
    Triple(SortMode.RATING, R.string.settings_sort_rating, R.string.content_sort_rating_hint),
    Triple(SortMode.DATE_ADDED, R.string.settings_sort_date_added, R.string.content_sort_date_added_hint),
)

/** The current order's name, for "Sort: **Date added** ▾". */
@Composable
internal fun vodSortLabel(mode: SortMode): String = stringResource(VodSorts.first { it.first == mode }.second)

/**
 * Cinematic's "Sort: **Date added** ▾" (the label from "Sort: %1$s", the order in full colour). With
 * [fixedOrder] (Favorites, History) it reads "Newest first", dim and out of D-pad reach.
 */
@Composable
internal fun VodSortTool(mode: SortMode, fixedOrder: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (fixedOrder) {
        VodFixedSortTool(modifier)
        return
    }
    val label = vodSortLabel(mode)
    val full = stringResource(R.string.content_epg_sort_button, label)
    // Bold only the order when the language puts it last ("Sort: A–Z"); otherwise the whole phrase.
    val prefix = full.removeSuffix(label).trimEnd().takeIf { full.endsWith(label) && it.isNotBlank() }
    tv.own.owntv.ui.stage.StageTool(
        text = prefix, icon = OwnTVIcon.SORT, value = if (prefix != null) label else full,
        trailingIcon = OwnTVIcon.CHEVRON_DOWN, onClick = onClick, modifier = modifier,
    )
}

/** The sort tool on Favorites and History, whose order is their own: "Newest first", dim, not focusable. */
@Composable
internal fun VodFixedSortTool(modifier: Modifier = Modifier) {
    tv.own.owntv.ui.stage.StageTool(
        text = null, icon = OwnTVIcon.SORT, value = stringResource(R.string.content_newest_first),
        onClick = {}, modifier = modifier, enabled = false,
    )
}

/** Sort: "Sort movies · Applies to every category in this section", 560 wide; ✓ on the current order. */
@Composable
internal fun VodSortMenu(series: Boolean, current: SortMode, x: Float, top: Dp, onPick: (SortMode) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    GuideMenuHost(x = x, top = top, width = 560.mpx, onDismiss = onDismiss) {
        StageMenuHeader(
            title = stringResource(if (series) R.string.content_sort_series_title else R.string.content_sort_movies_title),
            subtitle = stringResource(R.string.content_sort_applies_hint),
        )
        VodSorts.forEach { (mode, label, hint) ->
            val on = mode == current
            StageMenuItem(
                text = stringResource(label), icon = OwnTVIcon.SORT,
                value = if (on) null else hint?.let { stringResource(it) }, checked = on,
                onClick = { onPick(mode); onDismiss() },
                modifier = if (on) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
}

/** Group ids of a title's options menu, in order: WATCH, LIBRARY, ORGANISE, DETAILS. */
internal const val VodGroupWatch = 0
internal const val VodGroupLibrary = 1
internal const val VodGroupOrganise = 2
internal const val VodGroupDetails = 3

/**
 * ☰ Title options, 540 wide at the right: the poster 52×78, the title and "2026 ·
 * Disney+ Kids Movies", then the actions in the order the user set in Settings › Long-press menus —
 * under their group labels while that is the shipped order. Keys in [disabled] are drawn at 45% and do nothing ("Remove from history"
 * for a title never watched); [values] are the dim right-hand values. Focus starts on the favourite.
 */
@Composable
internal fun VodOptionsMenu(
    title: String,
    subtitle: String?,
    posterUrl: String?,
    x: Float,
    menu: ContentMenu,
    actions: List<MenuAction>,
    disabled: Set<String>,
    onDismiss: () -> Unit,
    values: Map<String, String> = emptyMap(),
    /** For an episode: 250 down, a 112×63 still, focus starting on Download. */
    top: Dp = 60.mpx,
    artWidth: Dp = 52.mpx,
    artHeight: Dp = 78.mpx,
    firstFocusKey: String = "favourite",
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val locale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val labels = listOf(
        R.string.content_menu_group_watch, R.string.content_menu_group_library,
        R.string.content_menu_group_organise, R.string.content_menu_group_details,
    ).map { stringResource(it).uppercase(locale) }
    val arrangedMenu = arranged(menu, actions)
    val ordered = arrangedMenu.actions
    val focusKey = ordered.firstOrNull { it.key == firstFocusKey && it.key !in disabled }?.key ?: ordered.firstOrNull { it.key !in disabled }?.key
    GuideMenuHost(x = x, top = top, width = 540.mpx, onDismiss = onDismiss) {
        StageMenuHeader(
            title = title, subtitle = subtitle,
            leading = {
                Box(Modifier.size(artWidth, artHeight).clip(RoundedCornerShape(9.mpx)).background(StageColors.Ink.copy(alpha = 0.06f))) {
                    if (!posterUrl.isNullOrBlank()) {
                        val mCtx = LocalPlatformContext.current
                        val mReq = remember(posterUrl, mCtx) { ImageRequest.Builder(mCtx).data(posterUrl).size(140, 210).build() }
                        AsyncImage(model = mReq, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            },
        )
        var previousGroup: Int? = null
        ordered.forEach { action ->
            if (arrangedMenu.headings && action.group != previousGroup) StageGroupLabel(labels[action.group])
            previousGroup = action.group
            StageMenuItem(
                text = action.label, icon = action.icon, value = values[action.key],
                enabled = action.key !in disabled, onClick = action.onClick,
                modifier = if (action.key == focusKey) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
}

/**
 * The Movies / Series category list as the Stage sheet and column draw it: Favourites,
 * History and All movies / series with their icons, then the provider categories parsed into name and
 * tags, each with its count and playlist mark. Returns the entries and the "PROVIDERS" heading.
 */
@Composable
internal fun vodCategoryEntries(
    railItems: List<LiveRailItem>,
    counts: Map<LiveKey, Int>,
    marks: Map<Long, PlaylistMark>,
    series: Boolean,
): Pair<List<LiveCategoryEntry>, String> {
    val allLabel = if (series) R.string.content_category_all_series else R.string.content_category_all_movies
    val entries = railItems.map { item ->
        val label = item.displayLabel(allLabel)
        val parsed = if (item.key is LiveKey.Folder || item.key is LiveKey.Custom) ProviderTags.parse(label) else null
        LiveCategoryEntry(
            item = item,
            // No country heading here, so a group keeps its "UK|".
            label = parsed?.let { ProviderTags.groupLabel(it, headingCountry = null) } ?: label,
            name = parsed,
            icon = when (item.key) {
                LiveKey.Favorites -> OwnTVIcon.FAVORITE
                LiveKey.History -> OwnTVIcon.HISTORY
                LiveKey.All -> if (series) OwnTVIcon.SERIES else OwnTVIcon.MOVIES
                else -> if (item.locked) OwnTVIcon.LOCK else null
            },
            count = if (item.sealed) null else counts[item.key],
            mark = item.sourceId?.let(marks::get),
        )
    }
    return entries to "CATEGORÍAS"
}

/**
 * Moves the List view (▲▼) and the Cinematic poster row (◀▶) by item number, as Live TV's channel list
 * does (fix playbook 2): a held key outruns focus search on a paged list and stops at the edge. Scrolls
 * just enough to show item [i] with one item of room, waits a frame, focuses it. A burst of presses
 * counts from [target], and the newest press cancels the step still in flight.
 */
internal class VodStepper(private val scope: CoroutineScope, private val state: () -> LazyListState) {
    private val requesters = HashMap<Int, FocusRequester>()
    fun focus(i: Int): FocusRequester = requesters.getOrPut(i) { FocusRequester() }
    var target: Int? = null
        private set
    private var job: Job? = null

    fun stepTo(i: Int) {
        target = i
        job?.cancel()
        job = scope.launch {
            val list = state()
            val info = list.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == i }
            val step = ((info.visibleItemsInfo.firstOrNull()?.size ?: 0) + info.mainAxisItemSpacing).toFloat()
            val delta = when {
                item == null -> if (i > (info.visibleItemsInfo.lastOrNull()?.index ?: 0)) step else -step
                item.offset - step < info.viewportStartOffset -> item.offset - step - info.viewportStartOffset
                item.offset + item.size + step > info.viewportEndOffset -> item.offset + item.size + step - info.viewportEndOffset
                else -> 0f
            }
            if (delta != 0f) runCatching { list.scrollBy(delta) }
            if (list.layoutInfo.visibleItemsInfo.none { it.index == i }) runCatching { list.scrollToItem(i) }
            withFrameNanos { }
            runCatching { focus(i).requestFocus() }
            target = null
        }
    }
}


/**
 * Docked left GÉNEROS column for Movies & Series (replaces the floating overlay sheet):
 * - Zero animations, zero offscreen graphicsLayer, zero vector icons.
 * - Pure black (#000000) surface with subtle right divider; active item shows a thin left emerald bar;
 *   focused item shows ONLY an emerald rounded outline (StageFocus.FX, zero solid fill).
 */
@Composable
internal fun VodGenresSidebar(
    entries: List<tv.own.owntv.features.live.LiveCategoryEntry>,
    selectedIndex: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    focusRequester: FocusRequester,
    focusRowIndex: Int?,
    onRowFocused: () -> Unit,
    onRowFocus: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onLongSelect: (Int) -> Unit,
    onNavigateRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val rowFocusers = remember(entries.size) { List(entries.size) { FocusRequester() } }
    val safeSelected = selectedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))

    LaunchedEffect(Unit) {
        if (entries.isNotEmpty()) {
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == safeSelected }
            if (!visible) runCatching { listState.scrollToItem(safeSelected) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { rowFocusers[safeSelected].requestFocus() }
        }
    }
    LaunchedEffect(focusRowIndex) {
        val target = focusRowIndex ?: return@LaunchedEffect
        if (target in entries.indices) {
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == target }
            if (!visible) runCatching { listState.scrollToItem(target) }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { rowFocusers[target].requestFocus() }
            onRowFocused()
        }
    }

    Row(
        modifier = modifier
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusProperties {
                onEnter = {
                    val target = safeSelected
                    if (target in rowFocusers.indices) {
                        runCatching { rowFocusers[target].requestFocus() }
                    }
                }
            }
            .focusGroup(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(top = 80.mpx),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Text(
                text = "GÉNEROS",
                style = stageText(14, 700, 0.12.em),
                color = StageColors.Dim,
                maxLines = 1,
                modifier = Modifier.padding(start = 24.mpx, end = 16.mpx, top = 20.mpx, bottom = 12.mpx),
            )
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 12.mpx,
                    end = 12.mpx,
                    top = 4.mpx,
                    bottom = 28.mpx,
                ),
                verticalArrangement = Arrangement.spacedBy(4.mpx),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(entries.size, key = { i -> entries[i].item.key.toString() }) { idx ->
                    val entry = entries[idx]
                    val isSelected = idx == selectedIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            Modifier
                                .width(4.mpx)
                                .height(30.mpx)
                                .background(
                                    color = if (isSelected) accent else Color.Transparent,
                                    shape = RoundedCornerShape(topEnd = 3.mpx, bottomEnd = 3.mpx),
                                ),
                        )
                        Spacer(Modifier.width(6.mpx))
                        StageSurface(
                            onClick = { onSelect(idx) },
                            onLongClick = { onLongSelect(idx) },
                            radius = 10.mpx,
                            focusStyle = StageFocus.FX,
                            idle = Modifier,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.mpx)
                                .focusRequester(rowFocusers[idx])
                                .onFocusChanged { if (it.hasFocus) onRowFocus(idx) }
                                .onPreviewKeyEvent { e ->
                                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        androidx.compose.ui.input.key.Key.DirectionRight -> {
                                            onNavigateRight()
                                            true
                                        }
                                        androidx.compose.ui.input.key.Key.DirectionLeft -> true
                                        androidx.compose.ui.input.key.Key.Menu -> {
                                            onLongSelect(idx)
                                            true
                                        }
                                        else -> false
                                    }
                                },
                            contentAlignment = Alignment.CenterStart,
                        ) { focused ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.mpx),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            ) {
                                Text(
                                    text = entry.label,
                                    style = stageText(20, if (isSelected || focused) 700 else 500),
                                    color = when {
                                        focused -> Color.White
                                        isSelected -> accent
                                        else -> Color(0xFFD0D8D5)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (entry.item.sealed) {
                                    Text(
                                        text = "PIN",
                                        style = stageText(13, 700),
                                        color = if (focused) accent else StageColors.Dim,
                                        maxLines = 1,
                                    )
                                }
                            }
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
    }
}
