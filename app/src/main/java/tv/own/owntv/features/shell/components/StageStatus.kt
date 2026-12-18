package tv.own.owntv.features.shell.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.own.owntv.R
import tv.own.owntv.core.settings.ClockColors
import tv.own.owntv.core.weather.WeatherInfo
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.theme.LocalStagePalette
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.mpxSp
import tv.own.owntv.ui.theme.parseAccentHex
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText
import java.util.Date

data class ContinuePill(val icon: OwnTVIcon, val iconFilled: Boolean, val action: String, val title: String, val onClick: () -> Unit)

/**
 * Clean top-right header cluster: shows ONLY the time, date and weather (plus the audio now-playing
 * bar when audio mode is active). Fixed playlist name and last-channel pills are intentionally omitted.
 */
@Composable
fun StageStatusCluster(
    continuePill: ContinuePill?,
    audioBar: (@Composable () -> Unit)?,
    playlistLabel: String,
    playlistInteractive: Boolean,
    onPlaylistClick: () -> Unit,
    pillsFocusable: Boolean,
    weatherInfo: WeatherInfo?,
    weatherFahrenheit: Boolean,
    clockColors: ClockColors,
    modifier: Modifier = Modifier,
    playlistDownFocusRequester: FocusRequester? = null,
    onPlaylistPillBounds: (Rect) -> Unit = {},
) {
    Row(
        modifier.padding(end = 10.mpx),
        horizontalArrangement = Arrangement.spacedBy(12.mpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (audioBar != null) {
            audioBar()
        }
        StageClock(weatherInfo, weatherFahrenheit, clockColors)
    }
}

val LocalClockWeather = staticCompositionLocalOf<Pair<WeatherInfo?, Boolean>> { null to false }

@Composable
fun clockColor(stored: String, default: Color): Color = when (stored) {
    "" -> default
    ClockColors.ACCENT -> stageAccent.accent
    else -> parseAccentHex(stored) ?: default
}

@Composable
fun StageClock(weatherInfo: WeatherInfo?, fahrenheit: Boolean, colors: ClockColors) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis() } }
    val time = remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) }
    val date = remember(now, locale) {
        DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), now).toString()
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(
            time,
            style = stageText(26, 700, (-0.3).mpxSp).copy(fontFeatureSettings = "tnum", lineHeight = 26.mpxSp),
            color = StageColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            date,
            style = stageText(13.5f, 500),
            color = StageColors.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.mpx),
        )
    }
}
