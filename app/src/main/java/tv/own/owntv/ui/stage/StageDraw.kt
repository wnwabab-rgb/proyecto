package tv.own.owntv.ui.stage

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.remember
import tv.own.owntv.ui.theme.drawBackdropSlice
import tv.own.owntv.ui.theme.LocalStagePalette
import tv.own.owntv.ui.theme.drawEllipticalGlow
import tv.own.owntv.ui.theme.gradientWash
import tv.own.owntv.ui.theme.mpx

/*
 * The CSS effects the Stage design uses, drawn the same way: `box-shadow` glows and outer rings,
 * the page background, and the glass panel.
 */

private fun roundRect(bounds: Rect, inflate: Float, radius: Float, dy: Float = 0f) = RoundRect(
    left = bounds.left - inflate, top = bounds.top - inflate + dy,
    right = bounds.right + inflate, bottom = bounds.bottom + inflate + dy,
    cornerRadius = CornerRadius((radius + inflate).coerceAtLeast(0f)),
)

private fun roundRectPath(rect: RoundRect) = Path().apply { addRoundRect(rect) }

/**
 * CSS `box-shadow: 0 <dy> <blur> <spread> <color>` outside this element's rounded box. Like the browser,
 * nothing is drawn under the element itself, so a translucent fill never shows the glow through it.
 *
 * A browser blurs with sigma = blur / 2; Android's shadow layer takes a radius that Skia turns into
 * sigma = 0.57735 × radius + 0.5, hence the conversion. Hardware shadow layers need API 28, which every
 * TV this app supports has. [bounds] is the box, when it is not the element itself.
 */
private val boxShadowPaint = object : ThreadLocal<android.graphics.Paint>() {
    override fun initialValue(): android.graphics.Paint =
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
}

fun DrawScope.drawBoxShadow(
    color: Color,
    blur: Float,
    radius: Float,
    dy: Float = 0f,
    spread: Float = 0f,
    bounds: Rect = size.toRect(),
) {
    if (color.alpha <= 0f) return
    val shadowRadius = ((blur / 2f - 0.5f) / 0.57735f).coerceAtLeast(0.1f)
    val box = roundRect(bounds, spread, radius, dy)
    clipPath(roundRectPath(roundRect(bounds, 0f, radius)), ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            // The box itself must not show where spread or dy moves it past the element, so it is
            // painted at alpha 1/255. Reusing the thread-local Paint avoids per-frame allocations
            // while keeping the exact soft blurred glow.
            val paint = boxShadowPaint.get()!!
            paint.color = color.copy(alpha = 1f / 255f).toArgb()
            paint.setShadowLayer(shadowRadius, 0f, 0f, color.toArgb())
            canvas.nativeCanvas.drawRoundRect(
                box.left, box.top, box.right, box.bottom, box.topLeftCornerRadius.x, box.topLeftCornerRadius.y, paint,
            )
        }
    }
}

/** CSS `box-shadow: 0 0 0 <width> <color>`: a solid ring just outside the element, starting at [inset] out. */
fun DrawScope.drawOuterRing(color: Color, width: Float, radius: Float, inset: Float = 0f) {
    val half = width / 2f
    val r = roundRect(size.toRect(), inset + half, radius)
    drawRoundRect(
        color = color,
        topLeft = Offset(r.left, r.top),
        size = Size(r.width, r.height),
        cornerRadius = r.topLeftCornerRadius,
        style = Stroke(width),
    )
}

/** CSS `box-shadow: inset 0 0 0 <width> <color>`: a ring inside the element's edge. */
fun DrawScope.drawInnerRing(color: Color, width: Float, radius: Float) {
    val half = width / 2f
    val r = roundRect(size.toRect(), -half, radius)
    drawRoundRect(
        color = color,
        topLeft = Offset(r.left, r.top),
        size = Size(r.width, r.height),
        cornerRadius = r.topLeftCornerRadius,
        style = Stroke(width),
    )
}

/**
 * The page behind a Stage screen (`.mine .bg`), following Glass & background:
 * - Stage colours: three soft lights over a dark 160° wash (the accent light is the switchable one);
 * - Plain: #070B0A, with Accent light a faint 7% accent light (today's Glass-off page);
 * - Picture: nothing here — MainActivity draws the picture under the whole app — except the Accent
 *   light, drawn over the picture (`wp-soft`).
 * Each light is a cached texture (see GradientTextures), never a brush. The 160° wash runs between
 * three near-black stops that differ by at most 5 per channel, so it is drawn as a vertical fade.
 */
@Composable
fun Modifier.stageBackground(accent: Color): Modifier {
    val isLight = LocalStagePalette.current.isLight
    // D ONE uses a pure solid Plain background with zero glow layers for maximum GPU speed.
    return this.drawBehind { drawRect(if (isLight) Color(0xFFF4F7F5) else Color(0xFF070B0A)) }
}

private fun Modifier.drawBehindLights(lights: DrawScope.(Float, Float) -> Unit) = drawWithCache {
    onDrawBehind { lights(size.width, size.height) }
}

private fun DrawScope.light(color: Color, alpha: Float, center: Offset, rx: Float, ry: Float, end: Float) =
    drawEllipticalGlow(
        colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
        positions = listOf(0f, end),
        center = center,
        radiusX = rx,
        radiusY = ry,
    )

/**
 * The Stage glass panel (`.mine .glass`), for chrome only: rail, sheets, menus, pills, cards.
 *
 * Glass on: the #121A1E tint at the user's Glass opacity (56% by default), a 1 px top highlight
 * (white 10%), a 1 px rim (white 7%) and the drop shadow `0 24 60` black 45%. Over a picture the panel
 * first draws the matching slice of the blurred picture — a `backdrop-filter`, without a live
 * blur pass (the G10 cannot afford one): the picture is blurred once when it is chosen.
 * Glass off: solid #121A1C, rim white 5%, shadow black 50%.
 *
 * [overContent] chrome — the rail, menus and popups, which float over text — keeps at least 80% so the
 * words behind it are never readable through it; above that the user's opacity applies.
 */
@Composable
fun Modifier.stageGlass(radius: Dp, overContent: Boolean = false): Modifier {
    val palette = LocalStagePalette.current
    // D ONE solid opaque surfaces: zero translucency blending or frost-pyramid passes.
    val fill = palette.glassOff
    val shadow = if (palette.isLight) Color(20, 40, 32).copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.45f)
    val rim = palette.ink.copy(alpha = if (palette.isLight) 0.08f else 0.07f)
    return drawWithCache {
        val r = radius.toPx()
        val px = 1.mpx.toPx()
        val shape = roundRectPath(roundRect(size.toRect(), 0f, r))
        onDrawBehind {
            drawBoxShadow(shadow, 36.mpx.toPx(), r, dy = 14.mpx.toPx())
            drawPath(shape, fill)
            drawInnerRing(rim, px, r)
        }
    }
}


/**
 * The left wash a backdrop photo fades into the page with, at the dark theme's [darkStops] (position to
 * alpha). Light fades into the paper sooner (`.mine.light .fadeimg`: 0 → 25% at 30% → 100% at 62%), so a
 * dark title never sits on the middle of a photo.
 */
@Composable
fun Modifier.backdropLeftWash(vararg darkStops: Pair<Float, Float>): Modifier {
    val palette = LocalStagePalette.current
    val stops = if (palette.isLight) arrayOf(0f to 1f, 0.30f to 0.75f, 0.62f to 0f, 1f to 0f) else darkStops
    return gradientWash(false, *stops.map { (x, alpha) -> x to palette.wash.copy(alpha = alpha) }.toTypedArray())
}
