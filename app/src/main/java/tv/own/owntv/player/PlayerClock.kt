package tv.own.owntv.player

import tv.own.owntv.ui.theme.hudAccent
import tv.own.owntv.ui.theme.hudInk
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.own.owntv.ui.format.rememberSystemTimeFormatter

@Composable
internal fun PlayerClock(
    watchingMs: Long? = null,
    endsAtMs: Long? = null,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberSystemTimeFormatter()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            nowMs = System.currentTimeMillis()
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(hudInk.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (watchingMs != null) {
            Text(
                formatTime(watchingMs),
                style = tv.own.owntv.ui.theme.stageText(22, 700),
                color = hudAccent,
                fontWeight = FontWeight.Bold,
            )
            Box(Modifier.height(16.dp).width(1.dp).background(hudInk.copy(alpha = 0.22f)))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatTime(nowMs),
                style = tv.own.owntv.ui.theme.stageText(22, 700),
                color = hudInk,
                fontWeight = FontWeight.SemiBold,
            )
            if (endsAtMs != null && endsAtMs > nowMs) {
                Text(
                    "${PlayerStyleCopy.endsAtPrefix} ${formatTime(endsAtMs)}",
                    style = tv.own.owntv.ui.theme.stageText(16, 500),
                    color = hudInk.copy(alpha = 0.62f),
                )
            }
        }
    }
}
