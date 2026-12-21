package app.done.dynamic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.done.dynamic.R
import app.done.dynamic.core.brand.AppIcon
import app.done.dynamic.core.brand.AppIconSwitcher
import app.done.dynamic.core.brand.PixelMark as CorePixelMark
import app.done.dynamic.ui.theme.stageAccent

@Composable
fun rememberAppliedIcon(): AppIcon {
    val context = LocalContext.current
    return remember(context) { AppIconSwitcher.applied(context) }
}

/** Emerald Play mark (replaces the letter D). */
@Composable
fun BrandMark(icon: AppIcon, size: Dp, modifier: Modifier = Modifier, followAccent: Boolean = true) {
    Image(
        painter = painterResource(R.drawable.d_one_play_mark),
        contentDescription = "ONE",
        contentScale = ContentScale.Fit,
        colorFilter = if (followAccent) ColorFilter.tint(stageAccent.accent) else null,
        modifier = modifier.size(size),
    )
}

@Composable
fun PixelMark(modifier: Modifier = Modifier, triangle: Color = stageAccent.accent) {
    Canvas(modifier) {
        val u = size.minDimension / 100f
        CorePixelMark.dots.forEach { d ->
            val color = when (d.kind) {
                CorePixelMark.Kind.BODY -> PixelBody
                CorePixelMark.Kind.TRIANGLE -> triangle
                CorePixelMark.Kind.SIDE -> PixelSide
            }
            drawCircle(color, CorePixelMark.DOT_RADIUS * u, Offset(d.x * u, d.y * u))
        }
        drawCircle(PixelPower, CorePixelMark.POWER_RADIUS * u, Offset(CorePixelMark.POWER_X * u, CorePixelMark.POWER_Y * u))
    }
}

private val PixelBody = Color(CorePixelMark.BODY)
private val PixelSide = Color(CorePixelMark.SIDE)
private val PixelPower = Color(CorePixelMark.POWER)

val WordmarkCream = Color(0xFFFFF6EE)

/** Clean white ON≡ wordmark (3-bar horizontal E, no D). */
@Composable
fun Wordmark(width: Dp, modifier: Modifier = Modifier, tv: Color = stageAccent.accent, own: Color = WordmarkCream) {
    Image(
        painter = painterResource(R.drawable.d_one_wordmark),
        contentDescription = "ONE",
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(own),
        modifier = modifier
            .width(width)
            .height(width * (44f / 140f)),
    )
}

@Composable
fun BrandLockup(
    modifier: Modifier = Modifier,
    markSize: Int = 36,
    stacked: Boolean = false,
) {
    val icon = rememberAppliedIcon()
    val parts = @Composable {
        BrandMark(icon, markSize.dp)
        Wordmark(
            (markSize * 2.35f).dp,
            own = if (app.done.dynamic.ui.theme.LocalStagePalette.current.isLight) app.done.dynamic.ui.theme.StageColors.Text else Color.White,
        )
    }
    if (stacked) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((markSize * 0.2f).dp),
        ) { parts() }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((markSize * 0.24f).dp),
        ) { parts() }
    }
}
