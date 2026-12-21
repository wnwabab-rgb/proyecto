package app.done.dynamic.player

import app.done.dynamic.ui.theme.hudAccent
import app.done.dynamic.ui.theme.hudInk
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import app.done.dynamic.ui.format.rememberSystemTimeFormatter

@Composable
internal fun PlayerClock(
    watchingMs: Long? = null,
    endsAtMs: Long? = null,
    remainingMs: (() -> Long)? = null,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberSystemTimeFormatter()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dynamicEndsAt by remember(remainingMs) {
        val rem = remainingMs?.invoke()?.coerceAtLeast(0L) ?: 0L
        mutableLongStateOf(if (rem > 0L) System.currentTimeMillis() + rem else 0L)
    }
    LaunchedEffect(remainingMs) {
        while (true) {
            val now = System.currentTimeMillis()
            nowMs = now
            if (remainingMs != null) {
                val rem = remainingMs().coerceAtLeast(0L)
                dynamicEndsAt = if (rem > 0L) now + rem else 0L
            }
            delay(10_000)
        }
    }
    val effectiveEndsAt = endsAtMs ?: dynamicEndsAt.takeIf { it > 0L }
    val textShadow = remember { Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 4f) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (watchingMs != null) {
            Text(
                formatTime(watchingMs),
                style = app.done.dynamic.ui.theme.stageText(26, 700).copy(shadow = textShadow),
                color = hudAccent,
                fontWeight = FontWeight.Bold,
            )
            Box(Modifier.height(18.dp).width(1.dp).background(hudInk.copy(alpha = 0.30f)))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatTime(nowMs),
                style = app.done.dynamic.ui.theme.stageText(28, 700).copy(shadow = textShadow),
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            if (effectiveEndsAt != null && effectiveEndsAt > nowMs) {
                Text(
                    "${PlayerStyleCopy.endsAtPrefix} ${formatTime(effectiveEndsAt)}",
                    style = app.done.dynamic.ui.theme.stageText(15, 600).copy(shadow = textShadow),
                    color = Color.White.copy(alpha = 0.80f),
                )
            }
        }
    }
}
