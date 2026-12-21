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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.ui.components.OwnTVPopup
import app.done.dynamic.ui.components.longPressMenuGuard
import app.done.dynamic.ui.components.trapAllFocusExit
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

/**
 * Minimal floating pure-black exit confirmation popup (no full-screen translucent scrim,
 * zero grey glass fills, emerald-outline pill buttons). Cancel takes initial focus.
 */
@Composable
fun ExitDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (!runCatching { cancelFocus.requestFocus() }.getOrDefault(false)) {
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        }
    }
    val cardShape = RoundedCornerShape(22.mpx)
    val pillShape = RoundedCornerShape(999.mpx)
    val accent = stageAccent.accent

    OwnTVPopup(onDismissRequest = onDismiss, dismissOnBackPress = true, stageLayout = true) {
        Box(
            Modifier
                .fillMaxSize()
                .longPressMenuGuard()
                .trapAllFocusExit()
                .focusGroup(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .width(460.mpx)
                    .background(Color.Black, cardShape)
                    .border(1.mpx, Color.White.copy(alpha = 0.16f), cardShape)
                    .padding(horizontal = 36.mpx, vertical = 32.mpx),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "¿Salir de la app?",
                    style = stageText(28, 800),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(26.mpx))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.mpx, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StageSurface(
                        onClick = onDismiss,
                        radius = 999.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.18f), pillShape),
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(50.mpx)
                            .focusRequester(cancelFocus),
                    ) { focused ->
                        Text(
                            text = stringResource(R.string.common_cancel),
                            style = stageText(18, 700),
                            color = if (focused) Color.White else StageColors.Muted,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 26.mpx),
                        )
                    }
                    StageSurface(
                        onClick = onConfirm,
                        radius = 999.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier.border(1.mpx, Color.White.copy(alpha = 0.24f), pillShape),
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.height(50.mpx),
                    ) { focused ->
                        Text(
                            text = stringResource(R.string.common_exit),
                            style = stageText(18, 700),
                            color = if (focused) Color.White else accent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 30.mpx),
                        )
                    }
                }
            }
        }
    }
}
