package app.done.dynamic.ui.stage

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.done.dynamic.ui.theme.LocalStagePalette
import app.done.dynamic.ui.theme.StageColors

/**
 * TMDB / local title art (a film's or show's transparent logo).
 * - Automatically trims empty transparent margins around the lettering so compact/square PNG logos
 *   fill their container with strong visual presence alongside wide landscape logos.
 * - On the light theme, white/near-white lettering on a transparent background is redrawn in the
 *   text colour while coloured accents keep their original tint.
 * - [onFailed] lets the caller fall back to the text title.
 */
@Composable
fun StageTitleArt(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.CenterStart,
    onFailed: () -> Unit,
) {
    val light = LocalStagePalette.current.isLight
    val ink = StageColors.Text.toArgb()
    val cacheKey = remember(url, light, ink) { if (light) "L:$ink:$url" else "D:$url" }
    var processed by remember(cacheKey) { mutableStateOf(TitleArtProcessor.get(cacheKey)) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val model = remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .size(500, 160)
            .allowHardware(false)
            .build()
    }
    val shown = processed
    if (shown != null) {
        Image(shown, contentDescription, modifier, alignment = alignment, contentScale = ContentScale.Fit)
        return
    }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        alignment = alignment,
        onState = { state ->
            when (state) {
                is AsyncImagePainter.State.Error -> onFailed()
                is AsyncImagePainter.State.Success -> {
                    val source = runCatching { state.result.image.toBitmap() }.getOrNull() ?: return@AsyncImage
                    scope.launch {
                        val result = withContext(Dispatchers.Default) {
                            TitleArtProcessor.process(source, light = light, ink = ink)
                        }
                        if (result != null) {
                            TitleArtProcessor.put(cacheKey, result)
                            processed = result
                        }
                    }
                }
                else -> Unit
            }
        },
        modifier = modifier,
    )
}

/** Drops the trimmed VOD title-logo cache under OS memory pressure (called from OwnTVApp.onTrimMemory). */
internal fun clearStageTitleArtCache() {
    TitleArtProcessor.clear()
}

private object TitleArtProcessor {
    // Bounded LRU cache (36 trimmed logos ≈ 8–10 MB max) so massive VOD title_logo catalogs never bloat RAM.
    private val cache = android.util.LruCache<String, ImageBitmap>(36)

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }

    fun clear() {
        cache.evictAll()
    }

    fun process(rawSource: Bitmap, light: Boolean, ink: Int): ImageBitmap? {
        val source = if (rawSource.config == Bitmap.Config.HARDWARE) {
            runCatching { rawSource.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return null
        } else rawSource
        val w = source.width
        val h = source.height
        if (w <= 4 || h <= 4 || w * h > 4_000_000) return null
        val px = IntArray(w * h)
        runCatching { source.getPixels(px, 0, w, 0, 0, w, h) }.getOrElse { return null }

        // 1. Find tight bounding box of non-transparent pixels (alpha >= 16)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        var clearCount = 0
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val a = px[rowOff + x] ushr 24
                if (a < 26) clearCount++
                if (a >= 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val hasBounds = maxX >= minX && maxY >= minY
        val cropX = if (hasBounds) (minX - 2).coerceAtLeast(0) else 0
        val cropY = if (hasBounds) (minY - 2).coerceAtLeast(0) else 0
        val cropW = if (hasBounds) (maxX - minX + 5).coerceAtMost(w - cropX) else w
        val cropH = if (hasBounds) (maxY - minY + 5).coerceAtMost(h - cropY) else h
        val trimmedMeaningfully = hasBounds && (cropW < (w * 0.94f) || cropH < (h * 0.94f))

        // 2. Optional light-theme re-inking for white lettering on transparent background
        var changedInk = false
        if (light && clearCount >= px.size / 4) {
            val inkRgb = ink and 0xFFFFFF
            for (i in px.indices) {
                val p = px[i]
                val a = p ushr 24
                if (a < 8) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val luma = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                val chroma = (maxOf(r, g, b) - minOf(r, g, b)) / 255.0
                if (luma >= 0.6 && chroma < 0.25) {
                    px[i] = (a shl 24) or inkRgb
                    changedInk = true
                }
            }
        }

        if (!trimmedMeaningfully && !changedInk) return null

        val outW = if (trimmedMeaningfully) cropW else w
        val outH = if (trimmedMeaningfully) cropH else h
        val outPx = if (trimmedMeaningfully) {
            IntArray(outW * outH).also { dst ->
                for (row in 0 until outH) {
                    System.arraycopy(px, (cropY + row) * w + cropX, dst, row * outW, outW)
                }
            }
        } else {
            px
        }
        return runCatching {
            Bitmap.createBitmap(outPx, outW, outH, Bitmap.Config.ARGB_8888).asImageBitmap()
        }.getOrNull()
    }
}
