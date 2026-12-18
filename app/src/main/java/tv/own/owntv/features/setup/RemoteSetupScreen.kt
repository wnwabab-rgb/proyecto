package tv.own.owntv.features.setup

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.tv.material3.Text
import kotlinx.coroutines.flow.Flow
import tv.own.owntv.R
import tv.own.owntv.core.companion.CompanionLink
import tv.own.owntv.core.companion.CompanionPayload
import tv.own.owntv.core.companion.CompanionServerState
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.companionLockedText
import tv.own.owntv.ui.components.displayText
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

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
    val onAccent = stageAccent.onAccent

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        if (state == CompanionServerState.Idle) onStartListener(CompanionLink.DEFAULT_PORT)
        runCatching { refreshFocus.requestFocus() }
    }
    LaunchedEffect(payloads) { payloads.collect(onPayloadReceived) }
    DisposableEffect(Unit) { onDispose { onStopListener() } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 72.mpx, vertical = 48.mpx),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.mpx),
        ) {
            Text(
                text = "Cargar proveedor desde el celular o PC",
                style = stageText(34, 800),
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
                            .background(Color(0xFF111318), RoundedCornerShape(20.mpx))
                            .border(1.mpx, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.mpx))
                            .padding(32.mpx),
                    ) {
                        state.qr?.let { qr ->
                            Box(
                                Modifier
                                    .size(220.mpx)
                                    .clip(RoundedCornerShape(16.mpx))
                                    .background(Color.White)
                                    .padding(12.mpx),
                            ) {
                                Image(
                                    bitmap = qr.asImageBitmap(),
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
                    radius = 12.mpx,
                    focusStyle = StageFocus.FILLED,
                    idle = Modifier
                        .background(Color(0xFF111318), RoundedCornerShape(12.mpx))
                        .border(1.mpx, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.mpx)),
                    modifier = Modifier.focusRequester(refreshFocus),
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Row(
                        modifier = Modifier.padding(horizontal = 24.mpx, vertical = 14.mpx),
                        horizontalArrangement = Arrangement.spacedBy(10.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OwnTVIcon(OwnTVIcon.REFRESH, if (focused) onAccent else accent, Modifier.size(20.mpx))
                        Text(
                            text = "Nuevo PIN",
                            style = stageText(18, 700),
                            color = if (focused) onAccent else Color.White,
                        )
                    }
                }
                StageSurface(
                    onClick = onBack,
                    radius = 12.mpx,
                    focusStyle = StageFocus.FILLED,
                    idle = Modifier
                        .background(Color(0xFF111318), RoundedCornerShape(12.mpx))
                        .border(1.mpx, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.mpx)),
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Text(
                        text = "Volver",
                        style = stageText(18, 700),
                        color = if (focused) onAccent else StageColors.Muted,
                        modifier = Modifier.padding(horizontal = 24.mpx, vertical = 14.mpx),
                    )
                }
            }
        }
    }
}
