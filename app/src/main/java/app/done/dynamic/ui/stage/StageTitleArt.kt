package app.done.dynamic.ui.stage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision

/**
 * Hardware-accelerated VOD title logo (from M3U/OTV or optional web-panel TMDB URLs).
 * Zero CPU bitmap copies, zero parallel LRU cache; falls back cleanly to typography on error.
 */
@Composable
fun StageTitleArt(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.CenterStart,
    onFailed: () -> Unit,
) {
    val ctx = LocalPlatformContext.current
    val model = remember(url, ctx) {
        ImageRequest.Builder(ctx)
            .data(url)
            .size(420, 140)
            .precision(Precision.INEXACT)
            .memoryCacheKey("title_logo_hw_$url")
            .allowHardware(true)
            .build()
    }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        alignment = alignment,
        onState = { state ->
            if (state is AsyncImagePainter.State.Error) onFailed()
        },
        modifier = modifier,
    )
}

internal fun clearStageTitleArtCache() = Unit
