package tv.own.owntv.features.shell.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import tv.own.owntv.R
import tv.own.owntv.core.database.entity.SourceEntity
import tv.own.owntv.core.model.SourceType
import tv.own.owntv.core.parser.XtreamAccountCache
import tv.own.owntv.core.parser.XtreamClient
import tv.own.owntv.core.settings.ClockColors
import tv.own.owntv.core.weather.WeatherInfo
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.stage.StageTag
import tv.own.owntv.ui.stage.stageBackground
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ultra-lightweight D ONE Hub screen (OTT Navigator speed + D ONE visual design):
 * avoids loading heavy Home rails and poster bitmaps at cold start, prioritizes Live TV entry,
 * unifies Inicio + Películas + Series + Mi Lista under "Biblioteca multimedia", and displays
 * cached Xtream account expiry in the bottom-left footer without blocking startup.
 */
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

    // Populate cache once in background if this Xtream source was added before XtreamAccountCache existed.
    LaunchedEffect(primaryXtream?.id) {
        val src = primaryXtream ?: return@LaunchedEffect
        if (XtreamAccountCache.get(src.id) == null) {
            withContext(Dispatchers.IO) {
                runCatching { xtreamClient.fetchAccountDetails(src) }
            }
        }
    }

    val primaryFocus = remember { FocusRequester() }
    val secondaryFocus = remember { FocusRequester() }
    val avatarFocus = remember { FocusRequester() }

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
            .stageBackground(accent)
            .padding(horizontal = 56.mpx, vertical = 38.mpx),
    ) {
        // Top Header: [D] ONE emblem on the left, Profile Avatar + Clock/Weather on the right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.d_one_mark),
                    contentDescription = null,
                    modifier = Modifier.size(52.mpx),
                )
                Image(
                    painter = painterResource(R.drawable.d_one_wordmark),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(StageColors.Text),
                    modifier = Modifier.height(26.mpx),
                )
                if (isKidsProfile) {
                    Spacer(Modifier.width(6.mpx))
                    StageTag("INFANTIL", tint = accent)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(18.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val initial = profileName.trim().take(1).uppercase().ifEmpty { "?" }
                StageSurface(
                    onClick = onSwitchProfile,
                    radius = 27.mpx,
                    focusStyle = StageFocus.FILLED,
                    idle = Modifier
                        .background(StageColors.Ink.copy(alpha = 0.06f), CircleShape)
                        .border(1.mpx, StageColors.Ink.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.mpx)
                        .focusRequester(avatarFocus)
                        .focusProperties { down = if (hasPrimaryCard) primaryFocus else secondaryFocus },
                ) {
                    RailAvatar(
                        initial = initial,
                        size = 44,
                        textSize = 18,
                        avatarId = avatarId,
                        imagePath = avatarPath,
                    )
                }
                StageClock(weatherInfo, weatherFahrenheit, clockColors)
            }
        }

        // Center Hub: 2 Primary Cards + Secondary Quick Actions Row
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(34.mpx, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .focusProperties {
                        up = avatarFocus
                        down = secondaryFocus
                    }
                    .focusGroup(),
            ) {
                if (showLiveTv) {
                    HubPrimaryCard(
                        icon = OwnTVIcon.LIVE_TV,
                        title = "Emisión en directo",
                        badge = null,
                        accent = accent,
                        onClick = onOpenLiveTv,
                        modifier = Modifier.focusRequester(primaryFocus),
                    )
                }
                if (showLibrary) {
                    HubPrimaryCard(
                        icon = OwnTVIcon.MOVIES,
                        title = "Biblioteca multimedia",
                        badge = if (vodSyncing) "Actualizando catálogo…" else null,
                        accent = accent,
                        onClick = onOpenLibrary,
                        modifier = if (!showLiveTv) Modifier.focusRequester(primaryFocus) else Modifier,
                    )
                }
            }

            Spacer(Modifier.height(48.mpx))

            val quickActions = buildList {
                if (showGuide) add(HubQuickAction(OwnTVIcon.EPG, "Guía TV", onOpenGuide))
                add(HubQuickAction(OwnTVIcon.FAVORITE, "Mi Lista", onOpenMyList))
                if (showSports) add(HubQuickAction(OwnTVIcon.SPORTS, "Deportes", onOpenSports))
                if (showRadio) add(HubQuickAction(OwnTVIcon.HEADPHONES, "Radio", onOpenRadio))
                add(HubQuickAction(OwnTVIcon.SEARCH, "Buscar", onOpenSearch))
                add(HubQuickAction(OwnTVIcon.SETTINGS, "Ajustes", onOpenSettings))
                add(HubQuickAction(OwnTVIcon.POWER, "Salir", onExitApp))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.mpx, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .focusProperties { up = if (hasPrimaryCard) primaryFocus else avatarFocus }
                    .focusGroup(),
            ) {
                quickActions.forEachIndexed { idx, action ->
                    HubSecondaryTile(
                        icon = action.icon,
                        label = action.label,
                        onClick = action.onClick,
                        modifier = if (idx == 0) Modifier.focusRequester(secondaryFocus) else Modifier,
                    )
                }
            }
        }

        // Bottom Footer: Xtream Account Expiry on the left, subtle background sync status on the right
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
                    style = stageText(17, 600),
                    color = expiryLabel.second,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.width(1.mpx))
            }

            if (vodSyncing) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(999.mpx))
                        .border(1.mpx, accent.copy(alpha = 0.34f), RoundedCornerShape(999.mpx))
                        .padding(horizontal = 14.mpx, vertical = 6.mpx),
                ) {
                    OwnTVIcon(OwnTVIcon.SPARKLE, accent, Modifier.size(16.mpx))
                    Text(
                        text = "Cargando películas y series en segundo plano…",
                        style = stageText(14, 600),
                        color = StageColors.Text,
                        maxLines = 1,
                    )
                }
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
private fun HubPrimaryCard(
    icon: OwnTVIcon,
    title: String,
    badge: String?,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(30.mpx)
    StageSurface(
        onClick = onClick,
        radius = 30.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier
            .background(Color(0xCC101520), shape)
            .border(1.2.mpx, Color.White.copy(alpha = 0.12f), shape),
        modifier = modifier
            .width(460.mpx)
            .height(276.mpx),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.mpx, vertical = 26.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(92.mpx)
                    .background(
                        if (focused) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(24.mpx),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                OwnTVIcon(
                    icon = icon,
                    tint = if (focused) accent else StageColors.Text,
                    modifier = Modifier.size(48.mpx),
                )
            }
            Spacer(Modifier.height(22.mpx))
            Text(
                text = title,
                style = stageText(30, 800),
                color = if (focused) StageColors.FxText else StageColors.Text,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null) {
                Spacer(Modifier.height(10.mpx))
                Text(
                    text = badge,
                    style = stageText(16, 700),
                    color = accent,
                    textAlign = TextAlign.Center,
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val shape = RoundedCornerShape(22.mpx)
    StageSurface(
        onClick = onClick,
        radius = 22.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier
            .background(Color(0xB8121621), shape)
            .border(1.mpx, Color.White.copy(alpha = 0.10f), shape),
        modifier = modifier
            .width(184.mpx)
            .height(126.mpx),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Column(
            modifier = Modifier.padding(horizontal = 14.mpx, vertical = 14.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            OwnTVIcon(
                icon = icon,
                tint = if (focused) accent else StageColors.Text,
                modifier = Modifier.size(36.mpx),
            )
            Spacer(Modifier.height(12.mpx))
            Text(
                text = label,
                style = stageText(18, if (focused) 800 else 600),
                color = if (focused) StageColors.FxText else StageColors.Text,
                textAlign = TextAlign.Center,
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
