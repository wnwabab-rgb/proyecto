package tv.own.owntv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import tv.own.owntv.R
import tv.own.owntv.player.TrackLabelKind
import tv.own.owntv.player.TrackOption
import java.util.Locale

/**
 * Formats audio & subtitle tracks cleanly without redundant language repeats
 * (e.g. "Español - Spanish [Forced]" -> "Español [Forzado]", "Inglés - English [SDH]" -> "Inglés [SDH]")
 * and appends codec/format tags when a track has no title or language metadata.
 */
@Composable
fun TrackOption.displayLabel(): String {
    val configuration = LocalResources.current.configuration
    val locale = if (configuration.locales.isEmpty) Locale("es", "419") else configuration.locales[0]
    val rawOriginal = label.trim().takeIf { it.isNotEmpty() }
    val normLangCode = lang
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) && !it.equals("unk", ignoreCase = true) }
        ?.replace('_', '-')

    val isLatam = normLangCode?.contains("419", ignoreCase = true) == true ||
        normLangCode.equals("es-mx", ignoreCase = true) ||
        normLangCode.equals("es-ar", ignoreCase = true) ||
        rawOriginal?.contains("latino", ignoreCase = true) == true ||
        rawOriginal?.contains("latin", ignoreCase = true) == true

    val language = normLangCode?.let { code ->
        val display = runCatching { Locale.forLanguageTag(code).getDisplayLanguage(locale) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
            ?.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
            ?: runCatching { Locale(code).getDisplayLanguage(locale) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
            ?: code.uppercase(locale)
        if (isLatam && display.equals("Español", ignoreCase = true)) "Español Latino" else display
    }

    val cleanedRaw = rawOriginal?.let { r ->
        var s = r
            .replace(Regex("""\[Forced\]|\(Forced\)|\bForced\b""", RegexOption.IGNORE_CASE), "[Forzado]")
            .replace(Regex("""\[Forzados?\]""", RegexOption.IGNORE_CASE), "[Forzado]")
            .replace(Regex("""\[SDH\]|\(SDH\)""", RegexOption.IGNORE_CASE), "[SDH]")
            .replace(Regex("""\s+"""), " ")
            .trim()
        // Strip redundant English/Spanish language word when we already resolved `language`
        if (language != null) {
            val langEnglish = normLangCode?.let { code ->
                runCatching { Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH) }.getOrNull()
            }.orEmpty()
            val redundantWords = listOfNotNull(
                language,
                language.removeSuffix(" Latino").takeIf { it.isNotBlank() },
                langEnglish.takeIf { it.isNotBlank() },
            ).distinct()
            for (w in redundantWords) {
                s = s.replace(Regex("""^${Regex.escape(w)}(?:\s*[-–·:]\s*|\s+)?""", RegexOption.IGNORE_CASE), "").trim()
            }
            if (isLatam) {
                s = s.replace(Regex("""^\(?(?:Latino|Latin\s*America(?:n)?|Latam)\)?(?:\s*[-–·:]\s*|\s+)?""", RegexOption.IGNORE_CASE), "").trim()
            }
        }
        s.takeIf { it.isNotBlank() }
    }

    val codecHint = codec
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { c ->
            when (c.lowercase(Locale.ROOT)) {
                "subrip", "srt" -> "SRT"
                "ass", "ssa" -> "ASS"
                "webvtt", "vtt" -> "VTT"
                "hdmv_pgs_subtitle", "pgssub", "pgs" -> "PGS"
                "dvd_subtitle", "vobsub" -> "VOBSUB"
                "dvb_subtitle", "dvbsub" -> "DVB"
                "eac3", "ec-3" -> "DD+"
                "ac3", "ac-3" -> "AC3"
                "aac" -> "AAC"
                "dts" -> "DTS"
                "opus" -> "OPUS"
                else -> c.uppercase(Locale.ROOT).take(6)
            }
        }

    val fallbackBase = when (labelKind) {
        TrackLabelKind.AUDIO -> stringResource(R.string.player_audio_track_number, displayNumber())
        TrackLabelKind.SUBTITLE -> stringResource(R.string.player_subtitle_track_number, displayNumber())
    }
    val fallback = if (codecHint != null) "$fallbackBase ($codecHint)" else fallbackBase

    return when {
        language != null && cleanedRaw != null -> {
            if (cleanedRaw.startsWith("[")) "$language $cleanedRaw" else "$language · $cleanedRaw"
        }
        language != null -> language
        cleanedRaw != null -> cleanedRaw
        else -> fallback
    }
}

private fun TrackOption.displayNumber(): Int = (typeIndex.takeIf { it >= 0 } ?: mpvId) + 1
