package tv.own.owntv.features.shell.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.R
import tv.own.owntv.core.theme.BackgroundConfig
import tv.own.owntv.features.home.HomeViewModel
import tv.own.owntv.features.live.LivePlate
import tv.own.owntv.features.settings.SettingHelp
import tv.own.owntv.features.settings.SettingValue
import tv.own.owntv.features.settings.StageFullPage
import tv.own.owntv.features.settings.StageSettingRow
import tv.own.owntv.features.settings.StageSettingsHeading
import tv.own.owntv.features.settings.backdropOf
import tv.own.owntv.features.settings.dotSeparator
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.stage.drawInnerRing
import tv.own.owntv.ui.stage.drawOuterRing
import tv.own.owntv.ui.stage.stageBackground
import tv.own.owntv.ui.stage.stageGlass
import tv.own.owntv.ui.theme.LocalStagePalette
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import tv.own.owntv.ui.theme.stageTone

/**
 * Settings › Appearance › Glass & background (D ONE Plain-only mode):
 * Accent light, Glass switch, Glass opacity, and Reset (Plain, accent light off, glass on 50%).
 */
@Composable
internal fun GlassBackgroundPage(
    background: BackgroundConfig,
    glassOn: Boolean,
    alphaPercent: Int,
    onSetAccentLight: (Boolean) -> Unit,
    onToggleGlass: () -> Unit,
    onSetAlpha: (Int) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowsFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rowsFocus.requestFocus() } }
    val preview: @Composable () -> Unit = { GlassBackgroundPreview() }
    val change = stringResource(R.string.settings_key_change)
    val back = stringResource(R.string.common_back) to stringResource(R.string.settings_group_appearance)
    val stepHints = listOf("◀ ▶" to change, back)
    val okHints = listOf(stringResource(R.string.common_ok) to change, back)
    val previewTitle = stringResource(R.string.settings_glass_live_preview)
    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_appearance)),
        title = stringResource(R.string.settings_glass_bg_title),
        count = pluralStringResource(R.plurals.settings_setting_count, 4, 4),
        onBack = onBack,
        modifier = modifier,
        rowsFocus = rowsFocus,
    ) {
        StageSettingsHeading(stringResource(R.string.settings_glass_section), 4, first = true)

        val accentTitle = stringResource(R.string.settings_bg_accent_light)
        val accentLine = stringResource(R.string.settings_line_bg_accent_light)
        StageSettingRow(
            icon = OwnTVIcon.SUN,
            title = accentTitle,
            desc = accentLine,
            value = SettingValue.Switch(background.accentLight),
            onClick = { onSetAccentLight(!background.accentLight) },
            help = SettingHelp(accentTitle + dotSeparator() + previewTitle, accentLine, hints = okHints, extra = preview),
        )

        val glassTitle = stringResource(R.string.settings_glass_section)
        val glassHelp = stringResource(R.string.settings_help_glass_chrome)
        StageSettingRow(
            icon = OwnTVIcon.LAYERS,
            title = glassTitle,
            desc = stringResource(R.string.settings_line_glass_switch),
            value = SettingValue.Switch(glassOn),
            onClick = onToggleGlass,
            help = SettingHelp(glassTitle + dotSeparator() + previewTitle, glassHelp, hints = okHints, extra = preview),
        )

        val opacityTitle = stringResource(R.string.settings_glass_opacity)
        StageSettingRow(
            icon = OwnTVIcon.LAYERS,
            title = opacityTitle,
            desc = stringResource(R.string.settings_line_glass_opacity),
            value = if (glassOn) SettingValue.Stepper(stringResource(R.string.settings_surface_transparency, alphaPercent)) else dimValue("—"),
            enabled = glassOn,
            onClick = { onSetAlpha((alphaPercent + 5).let { if (it > 100) 20 else it }) },
            onStep = { d -> onSetAlpha((alphaPercent + d * 5).coerceIn(20, 100)) },
            help = SettingHelp(opacityTitle + dotSeparator() + previewTitle, glassHelp, hints = stepHints, extra = preview),
        )

        val resetTitle = stringResource(tv.own.owntv.R.string.common_reset)
        val defaultPct = tv.own.owntv.core.settings.SettingsRepository.GLASS_ALPHA_DEFAULT_PCT
        val resetLine = "Fondo liso, luz de acento desactivada, cristal activado al $defaultPct%"
        StageSettingRow(
            icon = OwnTVIcon.REFRESH,
            title = resetTitle,
            desc = resetLine,
            value = null,
            onClick = onReset,
            help = SettingHelp(resetTitle, resetLine, hints = okHints, extra = preview),
        )
    }
}

/**
 * The Appearance row's value: Plain background + glass opacity, e.g. "Liso · 50%" or "Liso · Desactivado".
 */
@Composable
internal fun glassBackgroundSummary(background: BackgroundConfig, glass: tv.own.owntv.core.theme.GlassConfig): String {
    val bg = stringResource(R.string.settings_bg_plain)
    val g = if (glass.enabled) stringResource(R.string.common_percent, (glass.alpha * 100).roundToInt()) else stringResource(R.string.common_off)
    return bg + dotSeparator() + g
}

/** The value a row shows when it does not apply right now: dim text, no chevron. */
private fun dimValue(text: String) = SettingValue.Custom {
    Text(text, style = stageText(18, 700), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * The panel's live preview: Live TV at a third of the screen's size, on the Plain background with
 * optional Accent light and current Glass opacity.
 */
@Composable
private fun GlassBackgroundPreview() {
    val home: HomeViewModel = koinViewModel()
    val state by home.uiState.collectAsStateWithLifecycle()
    val channels = remember(state.recentLive, state.favoriteLive) { (state.recentLive + state.favoriteLive).distinctBy { it.id }.take(8) }
    val still = state.trendingItems.firstOrNull()
    val a = stageAccent
    val previewRim = StageColors.Ink.copy(alpha = 0.1f)
    Column(Modifier.padding(top = 16.mpx)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(18.mpx))
                .background(stageTone(Color(0xFF05080A), LocalStagePalette.current.page))
                .drawBehind { drawInnerRing(previewRim, 1.mpx.toPx(), 18.mpx.toPx()) },
        ) {
            val scale = maxWidth / 1920.mpx
            Box(
                Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(1920.mpx, 1080.mpx)
                    .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) },
            ) {
                Box(Modifier.fillMaxSize().stageBackground(a.accent))
                Column(
                    Modifier.padding(start = 26.mpx, top = 230.mpx).width(60.mpx).stageGlass(30.mpx).padding(vertical = 18.mpx),
                    verticalArrangement = Arrangement.spacedBy(22.mpx),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    listOf(OwnTVIcon.SEARCH, OwnTVIcon.HOME, OwnTVIcon.LIVE_TV, OwnTVIcon.EPG, OwnTVIcon.MOVIES, OwnTVIcon.SERIES, OwnTVIcon.DOWNLOADS).forEachIndexed { i, icon ->
                        OwnTVIcon(icon, if (i == 2) a.accent else StageColors.Muted, Modifier.size(26.mpx))
                    }
                }
                Text(stringResource(R.string.common_nav_live_tv), style = stageText(46, 800, (-1f / 46f).em), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 128.mpx, top = 54.mpx))
                Column(Modifier.padding(start = 112.mpx, top = 170.mpx).width(800.mpx), verticalArrangement = Arrangement.spacedBy(8.mpx)) {
                    channels.forEachIndexed { i, ch ->
                        val focused = i == 1
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(92.mpx)
                                .then(
                                    if (focused) Modifier
                                        .drawBehind { drawOuterRing(a.focus, 2.mpx.toPx(), 20.mpx.toPx(), inset = -2.mpx.toPx()) }
                                        .background(Brush.horizontalGradient(listOf(a.accent.copy(alpha = 0.34f), a.accent.copy(alpha = 0.14f))), RoundedCornerShape(20.mpx))
                                    else Modifier,
                                )
                                .padding(horizontal = 22.mpx),
                            horizontalArrangement = Arrangement.spacedBy(18.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text((ch.number ?: (i + 1)).toString(), style = stageText(21, 700), color = StageColors.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(52.mpx))
                            LivePlate(ch.logoUrl, 78.mpx, 54.mpx)
                            Text(ch.name, style = stageText(22, 700), color = StageColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Box(
                    Modifier
                        .padding(start = 940.mpx, top = 120.mpx)
                        .size(916.mpx, 516.mpx)
                        .clip(RoundedCornerShape(28.mpx))
                        .background(Color.Black),
                ) {
                    if (still != null) AsyncImage(model = backdropOf(still), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Text(
            stringResource(R.string.settings_bg_preview_note),
            style = stageText(15, 500), color = StageColors.Muted,
            modifier = Modifier.padding(top = 10.mpx),
        )
    }
}
