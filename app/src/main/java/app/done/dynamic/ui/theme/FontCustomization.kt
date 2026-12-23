package app.done.dynamic.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.done.dynamic.R
import app.done.dynamic.core.theme.AppFontFamily

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variableFont(resourceId: Int, weight: FontWeight, style: FontStyle = FontStyle.Normal) =
    Font(
        resourceId,
        weight = weight,
        style = style,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
    )

// Sole D ONE typeface: Plus Jakarta Sans (400–800) from one variable file.
private val PlusJakartaSansFamily = FontFamily(
    variableFont(R.font.plus_jakarta_sans_variable, FontWeight.Normal),
    variableFont(R.font.plus_jakarta_sans_variable, FontWeight.Medium),
    variableFont(R.font.plus_jakarta_sans_variable, FontWeight.SemiBold),
    variableFont(R.font.plus_jakarta_sans_variable, FontWeight.Bold),
    variableFont(R.font.plus_jakarta_sans_variable, FontWeight.ExtraBold),
)

fun AppFontFamily.asComposeFamily(): FontFamily = when (this) {
    AppFontFamily.SYSTEM_SANS -> FontFamily.SansSerif
    AppFontFamily.MONOSPACE -> FontFamily.Monospace
    else -> PlusJakartaSansFamily
}

/** Android/mpv equivalents used by subtitle renderers outside Compose typography. */
fun AppFontFamily.asAndroidTypeface(context: android.content.Context): android.graphics.Typeface = when (this) {
    AppFontFamily.SYSTEM_SANS -> android.graphics.Typeface.SANS_SERIF
    AppFontFamily.MONOSPACE -> android.graphics.Typeface.MONOSPACE
    else -> androidx.core.content.res.ResourcesCompat.getFont(context, R.font.plus_jakarta_sans_variable)
        ?: android.graphics.Typeface.SANS_SERIF
}

val AppFontFamily.subtitleFontResource: Int
    get() = when (this) {
        AppFontFamily.SYSTEM_SANS,
        AppFontFamily.MONOSPACE,
        -> 0
        else -> R.font.plus_jakarta_sans_variable
    }

val LocalMainFontFamily = staticCompositionLocalOf<FontFamily> { PlusJakartaSansFamily }
val LocalPopupFontFamily = staticCompositionLocalOf<FontFamily> { PlusJakartaSansFamily }
val LocalUiFontScaleFactor = staticCompositionLocalOf { 1f }
val LocalPopupFontScaleFactor = staticCompositionLocalOf { 1f }
val LocalPopupSizeScaleFactor = staticCompositionLocalOf { 1f }
