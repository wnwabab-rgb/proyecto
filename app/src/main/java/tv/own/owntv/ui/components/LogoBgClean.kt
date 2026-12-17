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
 * Ultra-fast white-background stripper for IPTV channel logos:
 * 1. Downsamples large logos at decode time (max 220x140) so scrolling stays instant.
 * 2. Checks ONLY the 4 corner pixels first — logos with transparent or dark backgrounds
 *    return immediately in <0.05 ms with ZERO bitmap copy and ZERO heap allocation.
 */
object WhiteBgStripTransformation : Transformation() {
    override val cacheKey: String = "owntv_white_bg_strip_v2"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap = runCatching {
        val w = input.width
        val h = input.height
        if (w < 6 || h < 6 || w * h > 360_000) return@runCatching input

        // Fast-path: check the 4 corners directly before copying or allocating IntArray
        val c0 = input.getPixel(0, 0)
        val c1 = input.getPixel(w - 1, 0)
        val c2 = input.getPixel(0, h - 1)
        val c3 = input.getPixel(w - 1, h - 1)
        var whiteCorners = 0
        if (isNearWhite(c0, 232)) whiteCorners++
        if (isNearWhite(c1, 232)) whiteCorners++
        if (isNearWhite(c2, 232)) whiteCorners++
        if (isNearWhite(c3, 232)) whiteCorners++
        if (whiteCorners < 3) return@runCatching input

        val src = if (input.config == Bitmap.Config.ARGB_8888 && input.isMutable) {
            input
        } else {
            runCatching { input.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return@runCatching input
        }

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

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
        src
    }.getOrDefault(input)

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
            .size(160, 110)
            .memoryCacheKey("logo_clean_$clean")
            .allowHardware(false)
            .transformations(WhiteBgStripTransformation)
            .build()
    }
}

/** Bounded-decode logo request without white-bg stripping (used on fallback attempts). */
@Composable
fun rememberSizedLogoModel(logoUrl: String?): Any? {
    val context = LocalContext.current
    return remember(logoUrl, context) {
        val clean = logoUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
        ImageRequest.Builder(context)
            .data(clean)
            .size(160, 110)
            .memoryCacheKey("logo_raw_$clean")
            .build()
    }
}
