package tv.own.owntv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import tv.own.owntv.R
import tv.own.owntv.player.TrackLabelKind
import tv.own.owntv.player.TrackOption
import java.util.Locale

/**
 * Formats audio & subtitle tracks clearly as "Idioma - Nombre" (e.g., "Español - Español Latino")
 * whenever both language and track title are available, avoiding ambiguous labels without language.
 */
@Composable
fun TrackOption.displayLabel(): String {
    val configuration = LocalResources.current.configuration
    val locale = if (configuration.locales.isEmpty) Locale.ENGLISH else configuration.locales[0]
    val raw = label.trim().takeIf { it.isNotEmpty() }
    val language = lang
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) && !it.equals("unk", ignoreCase = true) }
        ?.let { code ->
            val normalized = code.replace('_', '-')
            runCatching { Locale.forLanguageTag(normalized).getDisplayLanguage(locale) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && !it.equals(normalized, ignoreCase = true) }
                ?.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
                ?: runCatching { Locale(normalized).getDisplayLanguage(locale) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
                ?: code.uppercase(locale)
        }
    val fallback = when (labelKind) {
        TrackLabelKind.AUDIO -> stringResource(R.string.player_audio_track_number, displayNumber())
        TrackLabelKind.SUBTITLE -> stringResource(R.string.player_subtitle_track_number, displayNumber())
    }
    return when {
        language != null && raw != null -> {
            if (raw.equals(language, ignoreCase = true) || raw.startsWith("$language -", ignoreCase = true)) {
                raw
            } else {
                "$language - $raw"
            }
        }
        language != null -> language
        raw != null -> raw
        else -> fallback
    }
}

private fun TrackOption.displayNumber(): Int = (typeIndex.takeIf { it >= 0 } ?: mpvId) + 1
