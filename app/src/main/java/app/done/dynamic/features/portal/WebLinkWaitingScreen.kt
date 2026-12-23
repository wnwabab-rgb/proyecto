package app.done.dynamic.features.portal

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import org.koin.core.context.GlobalContext
import app.done.dynamic.BuildConfig
import app.done.dynamic.R
import app.done.dynamic.core.portal.PortalClient
import app.done.dynamic.core.portal.PortalStore
import app.done.dynamic.core.portal.PortalSyncManager
import app.done.dynamic.core.sync.SyncActivityTracker
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

private sealed interface PairUiState {
    data object Requesting : PairUiState
    data class Waiting(val code: String, val remainingSec: Int) : PairUiState
    data class LinkedBuffer(val progress: Float) : PairUiState
    data class Error(val message: String) : PairUiState
}

@Composable
internal fun WebLinkWaitingScreen(modifier: Modifier = Modifier) {
    val portalClient = remember { GlobalContext.get().get<PortalClient>() }
    val portalSync = remember { GlobalContext.get().get<PortalSyncManager>() }
    val syncTracker = remember { GlobalContext.get().get<SyncActivityTracker>() }
    var attempt by remember { mutableIntStateOf(0) }
    var uiState by remember { mutableStateOf<PairUiState>(PairUiState.Requesting) }
    val emerald = stageAccent.accent
    val emeraldBright = stageAccent.focus

    LaunchedEffect(attempt) {
        if (PortalStore.isLinked && PortalStore.onboardingSyncing.value) {
            return@LaunchedEffect
        }
        uiState = PairUiState.Requesting
        val deviceName = Build.MODEL?.trim().orEmpty().ifBlank { "D ONE TV" }
        val model = listOfNotNull(
            Build.MANUFACTURER?.trim()?.takeIf { it.isNotBlank() },
            Build.MODEL?.trim()?.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" ")

        val started = portalClient.startPairing(
            deviceName = deviceName,
            model = model,
            appVersion = BuildConfig.VERSION_NAME,
        )
        val startData = started.getOrElse { err ->
            uiState = PairUiState.Error(err.message ?: "No se pudo conectar con el portal")
            return@LaunchedEffect
        }

        var remaining = startData.expiresInSec.coerceAtLeast(60)
        uiState = PairUiState.Waiting(code = startData.code, remainingSec = remaining)
        var ticksSincePoll = 0

        while (true) {
            delay(1_000L)
            remaining = (remaining - 1).coerceAtLeast(0)
            ticksSincePoll++
            if (uiState is PairUiState.Waiting) {
                uiState = PairUiState.Waiting(code = startData.code, remainingSec = remaining)
            }
            if (remaining == 0) {
                attempt++
                return@LaunchedEffect
            }
            if (ticksSincePoll >= 4) {
                ticksSincePoll = 0
                when (val poll = portalClient.pollPairing(startData.code, startData.pollSecret)) {
                    is PortalClient.PairPollResult.Pending -> {
                        if (poll.remainingSec > 0) remaining = poll.remainingSec
                        uiState = PairUiState.Waiting(code = startData.code, remainingSec = remaining)
                    }
                    is PortalClient.PairPollResult.Linked -> {
                        PortalStore.setOnboardingSyncing(true)
                        var lastPct = 15
                        uiState = PairUiState.LinkedBuffer(progress = lastPct / 100f)
                        val outcome = runCatching { portalSync.completePairingAndSync(poll) }.getOrNull()
                        val triggered = (outcome as? PortalSyncManager.SyncOutcome.Applied)?.triggeredSyncs ?: 0
                        if (triggered > 0) {
                            val startedAt = SystemClock.elapsedRealtime()
                            var sawActive = false
                            while (SystemClock.elapsedRealtime() - startedAt < 45_000L) {
                                val activeMap = syncTracker.active.value
                                if (activeMap.isNotEmpty()) {
                                    sawActive = true
                                    val rawPct = activeMap.values.first().stage?.progressPct ?: -1
                                    val nextPct = if (rawPct > 0) rawPct.coerceIn(lastPct, 95) else (lastPct + 6).coerceAtMost(85)
                                    if (nextPct != lastPct) {
                                        lastPct = nextPct
                                        uiState = PairUiState.LinkedBuffer(progress = lastPct / 100f)
                                    }
                                } else {
                                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                                    if (sawActive || elapsed >= 4_000L) break
                                }
                                delay(900L)
                            }
                        } else {
                            delay(800L)
                        }
                        PortalStore.setOnboardingSyncing(false)
                        return@LaunchedEffect
                    }
                    PortalClient.PairPollResult.Expired -> {
                        attempt++
                        return@LaunchedEffect
                    }
                    is PortalClient.PairPollResult.Error -> {
                        // Transient network glitch while polling — keep current code visible
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 48.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.d_one_play_mark),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(emerald),
                    modifier = Modifier.size(54.mpx),
                )
                Image(
                    painter = painterResource(R.drawable.d_one_wordmark),
                    contentDescription = "ONE",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.height(42.mpx),
                )
            }
            Spacer(Modifier.height(28.dp))

            when (val s = uiState) {
                PairUiState.Requesting -> {
                    Text(
                        text = "Ingresá este código en el portal web para vincular tu televisor",
                        style = stageText(19, 400),
                        color = StageColors.Muted,
                    )
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = "· · · · · ·",
                        style = stageText(56, 800, 0.20.em),
                        color = emerald.copy(alpha = 0.45f),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Generando código de vinculación...",
                        style = stageText(17, 400),
                        color = StageColors.Muted,
                    )
                }
                is PairUiState.Waiting -> {
                    Text(
                        text = "Ingresá este código en el portal web para vincular tu televisor",
                        style = stageText(19, 400),
                        color = StageColors.Muted,
                    )
                    Spacer(Modifier.height(32.dp))
                    val spacedCode = s.code.toCharArray().joinToString(" ")
                    Text(
                        text = spacedCode,
                        style = stageText(64, 800, 0.16.em),
                        color = emeraldBright,
                    )
                    Spacer(Modifier.height(18.dp))
                    val mm = s.remainingSec / 60
                    val ss = s.remainingSec % 60
                    val mmStr = mm.toString().padStart(2, '0')
                    val ssStr = ss.toString().padStart(2, '0')
                    Text(
                        text = "Válido por $mmStr:$ssStr · Esperando confirmación",
                        style = stageText(17, 400),
                        color = StageColors.Muted,
                    )
                    Spacer(Modifier.height(34.dp))
                    MinimalUnderlineButton(
                        label = "Generar nuevo código",
                        accent = emerald,
                        onClick = { attempt++ },
                    )
                }
                is PairUiState.LinkedBuffer -> {
                    Text(
                        text = "Vinculación exitosa",
                        style = stageText(32, 800),
                        color = emeraldBright,
                    )
                    Spacer(Modifier.height(26.dp))
                    Box(
                        modifier = Modifier
                            .width(320.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.14f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(s.progress.coerceIn(0.10f, 1f))
                                .clip(RoundedCornerShape(999.dp))
                                .background(emerald),
                        )
                    }
                }
                is PairUiState.Error -> {
                    Text(
                        text = "Sin conexión con el portal",
                        style = stageText(24, 700),
                        color = Color.White,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = s.message,
                        style = stageText(16, 400),
                        color = StageColors.Muted,
                    )
                    Spacer(Modifier.height(30.dp))
                    MinimalUnderlineButton(
                        label = "Reintentar",
                        accent = emerald,
                        onClick = { attempt++ },
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalUnderlineButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown &&
                    (e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onClick)
            .focusable()
            .background(if (focused) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = stageText(18, if (focused) 700 else 500),
            color = if (focused) Color.White else StageColors.Muted,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(if (focused) 140.dp else 44.dp)
                .height(2.dp)
                .background(if (focused) accent else Color.White.copy(alpha = 0.22f)),
        )
    }
}
