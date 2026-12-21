package app.done.dynamic.features.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.tv.material3.Text
import kotlinx.coroutines.flow.Flow
import app.done.dynamic.R
import app.done.dynamic.core.companion.CompanionLink
import app.done.dynamic.core.companion.CompanionPayload
import app.done.dynamic.core.companion.CompanionServerState
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.components.companionLockedText
import app.done.dynamic.ui.components.displayText
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

@Composable
fun RemoteSetupScreen(
    state: CompanionServerState,
    payloads: Flow<CompanionPayload>,
    onStartListener: (port: Int) -> Unit,
    onStopListener: () -> Unit,
    onPayloadReceived: (CompanionPayload) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    parents: List<String> = listOf(stringResource(R.string.setup_add_source)),
    note: String = stringResource(R.string.settings_remote_details_note),
) {
    val refreshFocus = remember { FocusRequester() }
    val accent = stageAccent.accent
    val cardShape = RoundedCornerShape(22.mpx)
    val qrShape = RoundedCornerShape(16.mpx)
    val pillShape = RoundedCornerShape(999.mpx)

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        if (state == CompanionServerState.Idle) onStartListener(CompanionLink.DEFAULT_PORT)
        withFrameNanos { }
        if (!runCatching { refreshFocus.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            runCatching { refreshFocus.requestFocus() }
        }
    }
    LaunchedEffect(payloads) { payloads.collect(onPayloadReceived) }
    DisposableEffect(Unit) { onDispose { onStopListener() } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 72.mpx, vertical = 40.mpx),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.mpx),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.d_one_play_mark),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(accent),
                    modifier = Modifier.size(34.mpx),
                )
                Image(
                    painter = painterResource(R.drawable.d_one_wordmark),
                    contentDescription = "ONE",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.height(25.mpx),
                )
            }

            Text(
                text = "Cargar proveedor desde el celular o PC",
                style = stageText(32, 800),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Escaneá el QR o abrí la dirección en tu navegador (misma red Wi-Fi) e ingresá el PIN.",
                style = stageText(18, 500),
                color = StageColors.Muted,
                textAlign = TextAlign.Center,
            )

            when (state) {
                CompanionServerState.Idle, CompanionServerState.Starting -> {
                    Text(
                        text = stringResource(R.string.setup_opening),
                        style = stageText(20, 600),
                        color = accent,
                    )
                }
                is CompanionServerState.Failed -> {
                    Text(
                        text = state.failure.displayText(),
                        style = stageText(20, 600),
                        color = StageColors.Danger,
                        textAlign = TextAlign.Center,
                    )
                }
                CompanionServerState.Locked -> {
                    Text(
                        text = companionLockedText(),
                        style = stageText(20, 600),
                        color = StageColors.Danger,
                        textAlign = TextAlign.Center,
                    )
                }
                is CompanionServerState.Listening -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(36.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .border(1.mpx, Color.White.copy(alpha = 0.14f), cardShape)
                            .padding(30.mpx),
                    ) {
                        state.qr?.let { qr ->
                            val qrBitmap = remember(qr) { qr.asImageBitmap() }
                            Box(
                                Modifier
                                    .size(220.mpx)
                                    .background(Color.White, qrShape)
                                    .padding(12.mpx),
                            ) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = stringResource(R.string.common_qr_code_companion_url),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.mpx)) {
                            Text(
                                text = "Dirección local",
                                style = stageText(15, 600),
                                color = StageColors.Muted,
                            )
                            state.urls.forEach { url ->
                                Text(
                                    text = url,
                                    style = stageText(24, 800),
                                    color = Color.White,
                                )
                            }
                            Spacer(Modifier.height(6.mpx))
                            Text(
                                text = "PIN de acceso",
                                style = stageText(15, 600),
                                color = StageColors.Muted,
                            )
                            Text(
                                text = state.pin,
                                style = stageText(38, 800, 0.35.em),
                                color = accent,
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.mpx)) {
                StageSurface(
                    onClick = { onStopListener(); onStartListener(CompanionLink.DEFAULT_PORT) },
                    radius = 999.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.18f), pillShape),
                    modifier = Modifier.focusRequester(refreshFocus),
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Row(
                        modifier = Modifier.padding(horizontal = 24.mpx, vertical = 12.mpx),
                        horizontalArrangement = Arrangement.spacedBy(10.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OwnTVIcon(OwnTVIcon.REFRESH, if (focused) Color.White else accent, Modifier.size(20.mpx))
                        Text(
                            text = "Nuevo PIN",
                            style = stageText(18, 700),
                            color = Color.White,
                        )
                    }
                }
                StageSurface(
                    onClick = onBack,
                    radius = 999.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.16f), pillShape),
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Text(
                        text = "Volver",
                        style = stageText(18, 700),
                        color = if (focused) Color.White else StageColors.Muted,
                        modifier = Modifier.padding(horizontal = 26.mpx, vertical = 12.mpx),
                    )
                }
            }
        }
    }
}
