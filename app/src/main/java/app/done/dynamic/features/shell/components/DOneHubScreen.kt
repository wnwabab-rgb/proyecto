package app.done.dynamic.features.shell.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.style.TextAlign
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
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HubCardFill = Color(0xFF0B0E13)
private val HubCardBorder = Color(0xFF1F2530)

@Composable
fun DOneHubScreen(
    profileName: String,
    avatarId: Int = -1,
    avatarPath: String = "",
    isKidsProfile: Boolean,
    playlists: List<SourceEntity>,
    showLiveTv: Boolean,
    showLibrary: Boolean = true,
    showGuide: Boolean,
    showSports: Boolean,
    showRadio: Boolean,
    vodSyncing: Boolean,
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

    val quickActions = buildList {
        if (showGuide) add(HubQuickAction(DOneIcon.EPG, "Guía TV", onOpenGuide))
        if (showRadio) add(HubQuickAction(DOneIcon.HEADPHONES, "Radio", onOpenRadio))
        add(HubQuickAction(DOneIcon.FAVORITE, "Mi lista", onOpenMyList))
        add(HubQuickAction(DOneIcon.SEARCH, "Buscar", onOpenSearch))
    }

    val topActionsFocus = remember { FocusRequester() }
    val liveFocus = remember { FocusRequester() }
    val libraryFocus = remember { FocusRequester() }
    val quickRequesters = remember { List(4) { FocusRequester() } }
    val firstQuickFocus = quickRequesters[0]

    val initialTarget = when {
        showLiveTv -> liveFocus
        showLibrary -> libraryFocus
        else -> firstQuickFocus
    }

    LaunchedEffect(showLiveTv, showLibrary, quickActions.size) {
        withFrameNanos { }
        if (!runCatching { initialTarget.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            runCatching { initialTarget.requestFocus() }
        }
    }

    val expiryLabel = formatHubExpiry(cachedAccount)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 64.mpx, vertical = 42.mpx),
    ) {
        // Header: official ▶ ON≡ isotipo on the left; clock, Settings and Exit on the right.
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                horizontalArrangement = Arrangement.spacedBy(14.mpx),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .focusProperties { down = initialTarget }
                    .focusGroup(),
            ) {
                StageClock(clockColors)
                Spacer(Modifier.width(4.mpx))
                HubTopIconBtn(
                    icon = DOneIcon.GEAR,
                    onClick = onOpenSettings,
                    modifier = Modifier.focusRequester(topActionsFocus),
                )
                HubTopIconBtn(
                    icon = DOneIcon.POWER,
                    onClick = onExitApp,
                )
            }
        }

        // Main asymmetrical Bento grid (pure flat surfaces, 0% extra GPU/VRAM).
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 32.mpx),
            contentAlignment = Alignment.Center,
        ) {
            val bentoModifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 650.mpx)
                .fillMaxHeight()

            when {
                showLiveTv && showLibrary -> {
                    Row(
                        modifier = bentoModifier,
                        horizontalArrangement = Arrangement.spacedBy(24.mpx),
                    ) {
                        HubLiveHeroCard(
                            icon = DOneIcon.LIVE_TV,
                            title = "Emisiones en directo",
                            accent = accent,
                            onClick = onOpenLiveTv,
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight()
                                .focusRequester(liveFocus)
                                .focusProperties {
                                    up = topActionsFocus
                                    right = libraryFocus
                                },
                        )

                        Column(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(22.mpx),
                        ) {
                            HubLibraryWideCard(
                                icon = DOneIcon.MOVIES,
                                title = "Biblioteca",
                                accent = accent,
                                onClick = onOpenLibrary,
                                modifier = Modifier
                                    .weight(0.46f)
                                    .fillMaxWidth()
                                    .focusRequester(libraryFocus)
                                    .focusProperties {
                                        up = topActionsFocus
                                        left = liveFocus
                                        down = firstQuickFocus
                                    },
                            )

                            HubQuickActionsBlock(
                                actions = quickActions,
                                requesters = quickRequesters,
                                accent = accent,
                                upTarget = libraryFocus,
                                leftTarget = liveFocus,
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }

                showLiveTv -> {
                    Row(
                        modifier = bentoModifier,
                        horizontalArrangement = Arrangement.spacedBy(24.mpx),
                    ) {
                        HubLiveHeroCard(
                            icon = DOneIcon.LIVE_TV,
                            title = "Emisiones en directo",
                            accent = accent,
                            onClick = onOpenLiveTv,
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight()
                                .focusRequester(liveFocus)
                                .focusProperties {
                                    up = topActionsFocus
                                    right = firstQuickFocus
                                },
                        )

                        HubQuickActionsBlock(
                            actions = quickActions,
                            requesters = quickRequesters,
                            accent = accent,
                            upTarget = topActionsFocus,
                            leftTarget = liveFocus,
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight(),
                        )
                    }
                }

                showLibrary -> {
                    Column(
                        modifier = bentoModifier,
                        verticalArrangement = Arrangement.spacedBy(22.mpx),
                    ) {
                        HubLibraryWideCard(
                            icon = DOneIcon.MOVIES,
                            title = "Biblioteca",
                            accent = accent,
                            onClick = onOpenLibrary,
                            modifier = Modifier
                                .weight(0.50f)
                                .fillMaxWidth()
                                .focusRequester(libraryFocus)
                                .focusProperties {
                                    up = topActionsFocus
                                    down = firstQuickFocus
                                },
                        )

                        HubQuickActionsRow(
                            actions = quickActions,
                            requesters = quickRequesters,
                            accent = accent,
                            upTarget = libraryFocus,
                            leftTarget = null,
                            modifier = Modifier
                                .weight(0.50f)
                                .fillMaxWidth(),
                        )
                    }
                }

                else -> {
                    HubQuickActionsRow(
                        actions = quickActions,
                        requesters = quickRequesters,
                        accent = accent,
                        upTarget = topActionsFocus,
                        leftTarget = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.mpx),
                    )
                }
            }
        }

        // Minimal footer: Xtream expiry (when applicable) and background sync notice only.
        Row(
            modifier = Modifier.fillMaxWidth(),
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
    val icon: DOneIcon,
    val label: String,
    val onClick: () -> Unit,
)

@Composable
private fun HubQuickActionsBlock(
    actions: List<HubQuickAction>,
    requesters: List<FocusRequester>,
    accent: Color,
    upTarget: FocusRequester,
    leftTarget: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    if (actions.size == 4) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(22.mpx),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.mpx),
            ) {
                HubSecondaryTile(
                    icon = actions[0].icon,
                    label = actions[0].label,
                    accent = accent,
                    onClick = actions[0].onClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(requesters[0])
                        .focusProperties {
                            up = upTarget
                            down = requesters[2]
                            right = requesters[1]
                            if (leftTarget != null) left = leftTarget
                        },
                )
                HubSecondaryTile(
                    icon = actions[1].icon,
                    label = actions[1].label,
                    accent = accent,
                    onClick = actions[1].onClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(requesters[1])
                        .focusProperties {
                            up = upTarget
                            down = requesters[3]
                            left = requesters[0]
                        },
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.mpx),
            ) {
                HubSecondaryTile(
                    icon = actions[2].icon,
                    label = actions[2].label,
                    accent = accent,
                    onClick = actions[2].onClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(requesters[2])
                        .focusProperties {
                            up = requesters[0]
                            right = requesters[3]
                            if (leftTarget != null) left = leftTarget
                        },
                )
                HubSecondaryTile(
                    icon = actions[3].icon,
                    label = actions[3].label,
                    accent = accent,
                    onClick = actions[3].onClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(requesters[3])
                        .focusProperties {
                            up = requesters[1]
                            left = requesters[2]
                        },
                )
            }
        }
    } else {
        HubQuickActionsRow(
            actions = actions,
            requesters = requesters,
            accent = accent,
            upTarget = upTarget,
            leftTarget = leftTarget,
            modifier = modifier,
        )
    }
}

@Composable
private fun HubQuickActionsRow(
    actions: List<HubQuickAction>,
    requesters: List<FocusRequester>,
    accent: Color,
    upTarget: FocusRequester,
    leftTarget: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(22.mpx),
    ) {
        actions.forEachIndexed { idx, action ->
            val req = requesters.getOrNull(idx)
            HubSecondaryTile(
                icon = action.icon,
                label = action.label,
                accent = accent,
                onClick = action.onClick,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (req != null) Modifier.focusRequester(req) else Modifier)
                    .focusProperties {
                        up = upTarget
                        if (idx == 0 && leftTarget != null) left = leftTarget
                        if (idx > 0) requesters.getOrNull(idx - 1)?.let { left = it }
                        if (idx + 1 < actions.size) requesters.getOrNull(idx + 1)?.let { right = it }
                    },
            )
        }
    }
}

@Composable
private fun HubTopIconBtn(
    icon: DOneIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    val shape = RoundedCornerShape(12.mpx)
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, HubCardBorder, shape),
        modifier = modifier
            .size(54.mpx)
            .background(HubCardFill, shape),
        contentAlignment = Alignment.Center,
    ) { focused ->
        DOneIcon(
            icon = icon,
            tint = if (focused) accent else StageColors.Muted,
            modifier = Modifier.size(26.mpx),
        )
    }
}

@Composable
private fun HubLiveHeroCard(
    icon: DOneIcon,
    title: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.mpx)
    StageSurface(
        onClick = onClick,
        radius = 20.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, HubCardBorder, shape),
        modifier = modifier.background(HubCardFill, shape),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.mpx, vertical = 32.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(26.mpx, Alignment.CenterVertically),
        ) {
            DOneIcon(
                icon = icon,
                tint = if (focused) accent else Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(92.mpx),
            )
            Text(
                text = title,
                style = stageText(38, 800),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HubLibraryWideCard(
    icon: DOneIcon,
    title: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.mpx)
    StageSurface(
        onClick = onClick,
        radius = 20.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, HubCardBorder, shape),
        modifier = modifier.background(HubCardFill, shape),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.mpx, vertical = 24.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.mpx, Alignment.CenterVertically),
        ) {
            DOneIcon(
                icon = icon,
                tint = if (focused) accent else Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(66.mpx),
            )
            Text(
                text = title,
                style = stageText(34, 800),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HubSecondaryTile(
    icon: DOneIcon,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.mpx)
    StageSurface(
        onClick = onClick,
        radius = 18.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier.border(1.mpx, HubCardBorder, shape),
        modifier = modifier.background(HubCardFill, shape),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.mpx, vertical = 18.mpx),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.mpx, Alignment.CenterVertically),
        ) {
            DOneIcon(
                icon = icon,
                tint = if (focused) accent else Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(46.mpx),
            )
            Text(
                text = label,
                style = stageText(24, if (focused) 800 else 700),
                color = Color.White,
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
