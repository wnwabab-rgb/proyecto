package tv.own.owntv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import tv.own.owntv.R
import tv.own.owntv.player.TrackLabelKind
import tv.own.owntv.player.TrackOption
import java.util.Locale

/**
 * Formats audio & subtitle tracks cleanly for TV viewers:
 * - Distinguishes regional variants cleanly (Español Latino, Español (España), Inglés (EE. UU.), Inglés (Reino Unido)).
 * - Strips technical/redundant noise ("imagen", "DVB", "PGS", "EIA_60", "Normal", "Default", "(Original)", repeated language names).
 * - Keeps only meaningful accessibility/forced tags ([Forzado], [CC], [SDH]) when present; normal tracks stay completely clean.
 */
@Composable
fun TrackOption.displayLabel(): String {
    val configuration = LocalResources.current.configuration
    val locale = if (configuration.locales.isEmpty) Locale("es", "419") else configuration.locales[0]
    val rawOriginal = label.trim().takeIf { it.isNotEmpty() }
    val rawLower = rawOriginal?.lowercase(Locale.ROOT).orEmpty()
    val normLangCode = lang
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) && !it.equals("unk", ignoreCase = true) }
        ?.replace('_', '-')
    val codeLower = normLangCode?.lowercase(Locale.ROOT).orEmpty()

    val isForced = Regex("""\b(forced|forzado|forzados|signs)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)
    val isSdh = Regex("""\b(sdh|hearing\s*impaired|discapacidad\s*auditiva|sordos)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)
    val isCc = !isSdh && Regex("""\b(cc|closed\s*captions?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)

    val isLatam = "419" in codeLower || codeLower in setOf("es-mx", "es-ar", "es-cl", "es-co", "es-pe", "es-ve") ||
        "latino" in rawLower || "latam" in rawLower || "latin america" in rawLower || "hispanoam" in rawLower
    val isSpain = codeLower == "es-es" || "castellano" in rawLower || "españa" in rawLower ||
        "espana" in rawLower || "spain" in rawLower || "iberia" in rawLower || "european spanish" in rawLower
    val isUsEnglish = codeLower == "en-us" || "ee. uu." in rawLower || "ee.uu." in rawLower ||
        "estados unidos" in rawLower || "american" in rawLower || Regex("""\b(us|u\.s\.)\b""").containsMatchIn(rawLower)
    val isUkEnglish = codeLower in setOf("en-gb", "en-uk") || "reino unido" in rawLower ||
        "británico" in rawLower || "britanico" in rawLower || "british" in rawLower || Regex("""\b(uk|gb)\b""").containsMatchIn(rawLower)

    val baseLanguage: String? = normLangCode?.let { code ->
        val display = runCatching { Locale.forLanguageTag(code).getDisplayLanguage(locale) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
            ?.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
            ?: runCatching { Locale(code).getDisplayLanguage(locale) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
                ?.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString() }
            ?: code.uppercase(locale)
        when {
            display.equals("Español", ignoreCase = true) && isLatam -> "Español Latino"
            display.equals("Español", ignoreCase = true) && isSpain -> "Español (España)"
            display.equals("Inglés", ignoreCase = true) && isUsEnglish -> "Inglés (EE. UU.)"
            display.equals("Inglés", ignoreCase = true) && isUkEnglish -> "Inglés (Reino Unido)"
            else -> display
        }
    } ?: when {
        isLatam -> "Español Latino"
        isSpain -> "Español (España)"
        "español" in rawLower || "espanol" in rawLower || "spanish" in rawLower -> "Español"
        isUsEnglish && ("ingl" in rawLower || "english" in rawLower) -> "Inglés (EE. UU.)"
        isUkEnglish && ("ingl" in rawLower || "english" in rawLower) -> "Inglés (Reino Unido)"
        "inglés" in rawLower || "ingles" in rawLower || "english" in rawLower -> "Inglés"
        else -> null
    }

    val tagSuffix = buildList {
        if (isForced) add("[Forzado]")
        if (isSdh) add("[SDH]")
        if (isCc) add("[CC]")
    }.joinToString(" ")

    if (baseLanguage != null) {
        return if (tagSuffix.isNotEmpty()) "$baseLanguage $tagSuffix" else baseLanguage
    }

    // If no language metadata exists at all, strip technical noise from raw title or use clean fallback
    val cleanedRaw = rawOriginal?.let { r ->
        r.replace(Regex("""\[(?:Forced|Forzados?|SDH|CC|DVB|PGS|SRT|ASS|VOBSUB|Imagen|Image)\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\((?:Original|Forced|Forzados?|SDH|CC|Imagen|Image|Default|Normal|EIA_?\d+)\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(?:imagen|image|dvb|pgs|vobsub|eia_?\d+|default|normal)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[-–·:]\s*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    val fallback = when (labelKind) {
        TrackLabelKind.AUDIO -> stringResource(R.string.player_audio_track_number, displayNumber())
        TrackLabelKind.SUBTITLE -> stringResource(R.string.player_subtitle_track_number, displayNumber())
    }

    val finalBase = cleanedRaw ?: fallback
    return if (tagSuffix.isNotEmpty()) "$finalBase $tagSuffix" else finalBase
}

private fun TrackOption.displayNumber(): Int = (typeIndex.takeIf { it >= 0 } ?: mpvId) + 1
