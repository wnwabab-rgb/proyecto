package app.done.dynamic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageText

/**
 * Centered minimal "Resume playback?" prompt in pure black D ONE style.
 * Resume is pre-focused; Back dismisses without starting playback.
 */
@Composable
fun ResumeDialog(
    positionMs: Long,
    onResume: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit,
) {
    val resumeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(50)
        runCatching { resumeFocus.requestFocus() }
    }
    DOnePopup(onDismissRequest = onDismiss, dismissOnBackPress = true, stageLayout = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .longPressMenuGuard()
                .trapAllFocusExit()
                .focusGroup(),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(18.mpx)
            Column(
                modifier = Modifier
                    .widthIn(min = 500.mpx, max = 660.mpx)
                    .background(Color(0xF5000000), shape)
                    .border(1.mpx, Color.White.copy(alpha = 0.14f), shape)
                    .padding(horizontal = 36.mpx, vertical = 32.mpx),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.common_resume_prompt),
                    style = stageText(30, 800),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.mpx))
                Text(
                    text = stringResource(R.string.common_resume_position, formatTimestamp(positionMs)),
                    style = stageText(19, 500),
                    color = StageColors.Muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.mpx))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.mpx, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StageButton(
                        label = stringResource(R.string.common_resume),
                        onClick = onResume,
                        height = 54.mpx,
                        textSize = 19,
                        tinted = true,
                        modifier = Modifier.focusRequester(resumeFocus),
                    )
                    StageButton(
                        label = stringResource(R.string.common_start_over),
                        onClick = onStartOver,
                        height = 54.mpx,
                        textSize = 19,
                    )
                }
            }
        }
    }
}

/**
 * 0:42 / 23:45 / 1:23:45 style timestamp — the app's one duration format.
 */
@Composable
fun formatTimestamp(ms: Long): String = formatTimestamp(LocalResources.current, ms)

/** The same format outside composition — a value read at a button press rather than on every tick. */
fun formatTimestamp(res: android.content.res.Resources, ms: Long): String {
    val totalSec = ms.coerceAtLeast(0L) / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        res.getString(R.string.common_timestamp_hours, h, m, s)
    } else {
        res.getString(R.string.common_timestamp_minutes, m, s)
    }
}
