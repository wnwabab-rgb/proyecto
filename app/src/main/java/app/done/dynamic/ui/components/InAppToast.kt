package app.done.dynamic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

/**
 * Minimal pure-black in-app toast pill pinned to bottom-center with a thin emerald outline.
 * Emits nothing while idle and never intercepts D-pad focus.
 */
@Stable
class InAppToastState {
    internal var message by mutableStateOf<String?>(null)
        private set
    internal var tick by mutableStateOf(0L)
        private set
    internal var durationMs by mutableStateOf(DEFAULT_DURATION_MS)
        private set

    fun show(text: String, durationMs: Long = DEFAULT_DURATION_MS) {
        message = text
        this.durationMs = durationMs
        tick++
    }

    internal fun clear() {
        message = null
    }

    companion object {
        const val DEFAULT_DURATION_MS = 2_200L
    }
}

@Composable
fun rememberInAppToast(): InAppToastState = remember { InAppToastState() }

@Composable
fun InAppToast(state: InAppToastState) {
    val msg = state.message ?: return
    LaunchedEffect(state.tick) {
        delay(state.durationMs)
        state.clear()
    }
    val shape = RoundedCornerShape(999.mpx)
    val accent = stageAccent.accent
    Box(
        modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.BottomCenter).padding(bottom = 84.mpx),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = msg,
            modifier = Modifier
                .background(Color.Black, shape)
                .border(1.mpx, accent.copy(alpha = 0.65f), shape)
                .padding(horizontal = 26.mpx, vertical = 13.mpx),
            style = stageText(18, 700),
            color = Color.White,
        )
    }
}
