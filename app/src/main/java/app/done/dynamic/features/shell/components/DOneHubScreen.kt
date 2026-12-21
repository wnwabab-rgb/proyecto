package app.done.dynamic.features.shell.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import app.done.dynamic.core.database.entity.SourceEntity
import app.done.dynamic.core.model.SourceType
import app.done.dynamic.core.parser.XtreamAccountCache
import app.done.dynamic.core.parser.XtreamClient
import app.done.dynamic.core.settings.ClockColors
import app.done.dynamic.core.weather.WeatherInfo
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DOneHubScreen(
    profileName: String,
    avatarId: Int,
    avatarPath: String,
    isKidsProfile: Boolean,
    playlists: List<SourceEntity>,
    showLiveTv: Boolean,
    showLibrary: Boolean = true,
    showGuide: Boolean,
    showSports: Boolean,
    showRadio: Boolean,
    vodSyncing: Boolean,
    weatherInfo: WeatherInfo?,
    weatherFahrenheit: Boolean,
    clockColors: ClockColors,
    onOpenLiveTv: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenMyList: () -> Unit,
    onOpenSports: () -> Unit,
    onOpenRadio: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchProfile: () -> Unit,
    onExitApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val xtreamClient: XtreamClient = koinInject()
    val cacheVersion by XtreamAccountCache.version.collectAsStateWithLifecycle()

    val primaryXtream = remember(playlists) { playlists.firstOrNull { it.type == SourceType.XTREAM } }
    val cachedAccount = remember(primaryXtream?.id, cacheVersion) {
        primaryXtream?.let { XtreamAccountCache.get(it.id) }
    }

    LaunchedEffect(primaryXtream?.id) {
        val src = primaryXtream ?: return@LaunchedEffect
        if (XtreamAccountCache.get(src.id) == null) {
            withContext(Dispatchers.IO) {
                runCatching { xtreamClient.fetchAccountDetails(src) }
            }
        }
    }

    val topActionsFocus = remember { FocusRequester() }
    val primaryFocus = remember { FocusRequester() }
    val secondaryFocus = remember { FocusRequester() }

    val hasPrimaryCard = showLiveTv || showLibrary
    LaunchedEffect(showLiveTv, showLibrary) {
        val target = if (hasPrimaryCard) primaryFocus else secondaryFocus
        withFrameNanos { }
        if (!runCatching { target.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            runCatching { target.requestFocus() }
        }
    }

    val expiryLabel = formatHubExpiry(cachedAccount)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 64.mpx, vertical = 44.mpx),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(app.done.dynamic.R.drawable.d_one_play_mark),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent),
                    modifier = Modifier.size(40.mpx),
                )
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(app.done.dynamic.R.drawable.d_one_wordmark),
                    contentDescription = "ONE",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
                    modifier = Modifier.height(31.mpx),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.mpx),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .focusProperties { down = if (hasPrimaryCard) primaryFocus else secondaryFocus }
                    .focusGroup(),
            ) {
                StageClock(null, false, clockColors)
                HubTopIconBtn(
                    icon = OwnTVIcon.SETTINGS,
                    onClick = onOpenSettings,
                    modifier = Modifier.focusRequester(topActionsFocus),
                )
                HubTopIconBtn(
                    icon = OwnTVIcon.POWER,
                    onClick = onExitApp,
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(24.mpx),
        ) {
            if (hasPrimaryCard) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusProperties {
                            up = topActionsFocus
                            down = secondaryFocus
                        }
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(24.mpx),
                ) {
                    if (showLiveTv) {
                        HubPrimaryCard(
                            icon = OwnTVIcon.LIVE_TV,
                            title = "Emisiones en directo",
                            subtitle = "Canales en vivo",
                            accent = accent,
                            onClick = onOpenLiveTv,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(primaryFocus),
                        )
                    }
                    if (showLibrary) {
                        HubPrimaryCard(
                            icon = OwnTVIcon.MOVIES,
                            title = "Biblioteca",
                            subtitle = if (vodSyncing) "Actualizando catálogo…" else "Películas, series y continuar viendo",
                            accent = accent,
                            onClick = onOpenLibrary,
                            modifier = Modifier
                                .weight(1f)
                                .then(if (!showLiveTv) Modifier.focusRequester(primaryFocus) else Modifier),
                        )
                    }
                }
            }

            val quickActions = buildList {
                if (showGuide) add(HubQuickAction(OwnTVIcon.EPG, "Guía TV", onOpenGuide))
                if (showRadio) add(HubQuickAction(OwnTVIcon.HEADPHONES, "Radio", onOpenRadio))
                add(HubQuickAction(OwnTVIcon.FAVORITE, "Mi lista", onOpenMyList))
                add(HubQuickAction(OwnTVIcon.SEARCH, "Buscar", onOpenSearch))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties { up = if (hasPrimaryCard) primaryFocus else topActionsFocus }
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(22.mpx),
            ) {
                quickActions.forEachIndexed { idx, action ->
                    HubSecondaryTile(
                        icon = action.icon,
                        label = action.label,
                        accent = accent,
                        onClick = action.onClick,
                        modifier = Modifier
                            .weight(1f)
                            .then(if (idx == 0) Modifier.focusRequester(secondaryFocus) else Modifier),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (expiryLabel != null) {
                Text(
                    text = expiryLabel.first,
                    style = stageText(16, 600),
                    color = expiryLabel.second,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.width(1.mpx))
            }

            if (vodSyncing) {
                Text(
                    text = "Actualizando catálogo en segundo plano…",
                    style = stageText(14, 600),
                    color = accent,
                    maxLines = 1,
                )
            }
        }
    }
}

private data class HubQuickAction(
    val icon: OwnTVIcon,
    val label: String,
    val onClick: () -> Unit,
)

@Composable
private fun HubTopIconBtn(
    icon: OwnTVIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val shape = RoundedCornerShape(12.mpx)
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.14f), shape),
        modifier = modifier.size(54.mpx),
        contentAlignment = Alignment.Center,
    ) { focused ->
        OwnTVIcon(
            icon = icon,
            tint = if (focused) accent else StageColors.Muted,
            modifier = Modifier.size(28.mpx),
        )
    }
}

@Composable
private fun HubPrimaryCard(
    icon: OwnTVIcon,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.mpx)
    StageSurface(
        onClick = onClick,
        radius = 18.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.14f), shape),
        modifier = modifier.height(276.mpx),
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.mpx, vertical = 32.mpx),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            OwnTVIcon(
                icon = icon,
                tint = accent,
                modifier = Modifier.size(74.mpx),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.mpx)) {
                Text(
                    text = title,
                    style = stageText(34, 800),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = stageText(18, 500),
                    color = if (focused) Color.White.copy(alpha = 0.85f) else StageColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HubSecondaryTile(
    icon: OwnTVIcon,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.mpx)
    StageSurface(
        onClick = onClick,
        radius = 16.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.14f), shape),
        modifier = modifier.height(176.mpx),
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.mpx, vertical = 24.mpx),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            OwnTVIcon(
                icon = icon,
                tint = accent,
                modifier = Modifier.size(52.mpx),
            )
            Text(
                text = label,
                style = stageText(24, if (focused) 800 else 700),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun formatHubExpiry(entry: XtreamAccountCache.Entry?): Pair<String, Color>? {
    if (entry == null) return null
    val expMs = entry.expiryMs
    if (expMs == null || expMs <= 0L) {
        return "Caducidad: Sin vencimiento" to StageColors.Muted
    }
    val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(expMs))
    val expired = expMs <= System.currentTimeMillis() || !entry.authOk
    val soon = !expired && (expMs - System.currentTimeMillis()) <= 7L * 86_400_000L
    val color = when {
        expired -> StageColors.Danger
        soon -> StageColors.Warn
        else -> StageColors.Muted
    }
    val text = if (expired) "Caducidad: $fmt (Vencida)" else "Caducidad: $fmt"
    return text to color
}
