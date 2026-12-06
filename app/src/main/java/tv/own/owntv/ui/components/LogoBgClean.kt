package tv.own.owntv.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation

/**
 * Strips solid white / near-white rectangular backgrounds baked into IPTV channel logos
 * by running a fast border-connected BFS flood-fill ONLY when at least 3 of the 4 corners
 * are opaque near-white. Logos with transparent or dark backgrounds pass through untouched.
 */
object WhiteBgStripTransformation : Transformation() {
    override val cacheKey: String = "owntv_white_bg_strip_v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 6 || h < 6 || w * h > 1_200_000) return input

        val src = if (input.config == Bitmap.Config.ARGB_8888 && input.isMutable) {
            input
        } else {
            runCatching { input.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return input
        }

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val corners = intArrayOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[(h - 1) * w + (w - 1)],
        )
        var whiteCorners = 0
        for (c in corners) {
            if (isNearWhite(c, 232)) whiteCorners++
        }
        if (whiteCorners < 3) return src

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun enqueueIfWhite(idx: Int) {
            if (!visited[idx] && isNearWhite(pixels[idx], 222)) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            enqueueIfWhite(x)
            enqueueIfWhite((h - 1) * w + x)
        }
        for (y in 0 until h) {
            enqueueIfWhite(y * w)
            enqueueIfWhite(y * w + (w - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            pixels[idx] = Color.TRANSPARENT
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueueIfWhite(idx - 1)
            if (x + 1 < w) enqueueIfWhite(idx + 1)
            if (y > 0) enqueueIfWhite(idx - w)
            if (y + 1 < h) enqueueIfWhite(idx + w)
        }

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = pixels[idx]
                if (c == Color.TRANSPARENT) continue
                if (visited[idx - 1] || visited[idx + 1] || visited[idx - w] || visited[idx + w]) {
                    val a = Color.alpha(c)
                    val r = Color.red(c)
                    val g = Color.green(c)
                    val b = Color.blue(c)
                    val luma = (r * 3 + g * 6 + b) / 10
                    if (a > 120 && luma > 205) {
                        val newAlpha = ((255 - luma) * 5).coerceIn(0, a)
                        pixels[idx] = Color.argb(newAlpha, r, g, b)
                    }
                }
            }
        }

        src.setPixels(pixels, 0, w, 0, 0, w, h)
        return src
    }

    private fun isNearWhite(color: Int, threshold: Int): Boolean {
        val a = Color.alpha(color)
        if (a < 210) return false
        return Color.red(color) >= threshold &&
            Color.green(color) >= threshold &&
            Color.blue(color) >= threshold
    }
}

@Composable
fun rememberCleanLogoModel(logoUrl: String?): Any? {
    val context = LocalContext.current
    return remember(logoUrl, context) {
        val clean = logoUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
        ImageRequest.Builder(context)
            .data(clean)
            .allowHardware(false)
            .transformations(WhiteBgStripTransformation)
            .build()
    }
}
