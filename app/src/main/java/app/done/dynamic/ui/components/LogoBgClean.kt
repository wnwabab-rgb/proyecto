package app.done.dynamic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale

@Composable
fun rememberCleanLogoModel(logoUrl: String?): Any? = rememberSizedLogoModel(logoUrl)

/**
 * Fast hardware-decoded bounded logo request (112x76 max, single shared VRAM cache key across
 * Live TV, EPG, Radio, Home, and Player HUD).
 */
@Composable
fun rememberSizedLogoModel(logoUrl: String?): Any? {
    val context = LocalContext.current
    return remember(logoUrl, context) {
        val clean = logoUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
        ImageRequest.Builder(context)
            .data(clean)
            .size(112, 76)
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .memoryCacheKey("logo_hw_112_$clean")
            .allowHardware(true)
            .build()
    }
}
