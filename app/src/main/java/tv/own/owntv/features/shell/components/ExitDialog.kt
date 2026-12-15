package tv.own.owntv.features.shell.components

import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.tv.material3.Text
import tv.own.owntv.R
import tv.own.owntv.ui.components.OwnTVPopup
import tv.own.owntv.ui.components.longPressMenuGuard
import tv.own.owntv.ui.components.trapAllFocusExit
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.stageGlass
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageText

/**
 * Centered exit confirmation popup: balanced title and centered Cancel / Exit buttons.
 * Cancel takes initial focus so an accidental second Back doesn't quit the app.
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
    OwnTVPopup(onDismissRequest = onDismiss, dismissOnBackPress = true, stageLayout = true) {
        Box(
            Modifier
                .fillMaxSize()
                .background(StageColors.Scrim)
                .longPressMenuGuard()
                .trapAllFocusExit()
                .focusGroup(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .width(480.mpx)
                    .stageGlass(28.mpx, overContent = true)
                    .padding(horizontal = 36.mpx, vertical = 34.mpx),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "¿Salir de la app?",
                    style = stageText(30, 800),
                    color = StageColors.Text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(28.mpx))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.mpx, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StageButton(
                        text = stringResource(R.string.common_cancel),
                        onClick = onDismiss,
                        height = 54.mpx,
                        textSize = 19,
                        modifier = Modifier.focusRequester(cancelFocus),
                    )
                    StageButton(
                        text = stringResource(R.string.common_exit),
                        onClick = onConfirm,
                        height = 54.mpx,
                        textSize = 19,
                        tinted = true,
                    )
                }
            }
        }
    }
}
