package app.done.dynamic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware

/**
 * A channel logo on its tile.
 *
 * Uses downsampled hardware bitmaps directly with a transparent background when loaded, avoiding
 * software pixel reads on hardware-backed bitmaps.
 */
@Composable
fun ChannelLogoTile(
    logoUrl: String?,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier.fillMaxSize(),
    fill: Color = app.done.dynamic.ui.theme.StageColors.Ink.copy(alpha = 0.04f),
    contentScale: ContentScale = ContentScale.Fit,
    fallback: @Composable () -> Unit,
) {
    var loaded by remember(logoUrl) { mutableStateOf<Boolean?>(null) }
    val showLogo = !logoUrl.isNullOrBlank() && loaded != false
    val background = if (!showLogo) fill else Color.Transparent

    val platformContext = LocalPlatformContext.current
    val request = remember(logoUrl, platformContext) {
        ImageRequest.Builder(platformContext)
            .data(logoUrl)
            .size(180, 110)
            .allowHardware(true)
            .build()
    }

    Box(modifier.background(background), contentAlignment = Alignment.Center) {
        if (showLogo) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = contentScale,
                modifier = imageModifier,
                onState = { state ->
                    when (state) {
                        is AsyncImagePainter.State.Success -> loaded = true
                        is AsyncImagePainter.State.Error -> loaded = false
                        else -> Unit
                    }
                },
            )
        } else {
            fallback()
        }
    }
}
