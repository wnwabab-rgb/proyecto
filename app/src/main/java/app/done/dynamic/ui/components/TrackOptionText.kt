package app.done.dynamic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import app.done.dynamic.player.TrackLabelKind
import app.done.dynamic.player.TrackOption
import java.util.Locale

/**
 * Formats audio & subtitle tracks cleanly for TV viewers:
 * - Distinguishes regional variants cleanly (Español Latino, Español (España), Inglés (EE. UU.), Inglés (Reino Unido)).
 * - Preserves meaningful variant tags ([Forzado], [CC], [SDH], [Audiodescripción], [Comentario]).
 * - Provides [disambiguatedTrackLabels] so duplicate language tracks show channels/codec (5.1, EAC3, 2.0) or · 1 / · 2.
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

    val isForced = forced || Regex("""\b(forced|forzado|forzados|signs|letreros|carteles)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)
    val isSdh = Regex("""\b(sdh|hearing\s*impaired|discapacidad\s*auditiva|sordos)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)
    val isCc = !isSdh && Regex("""\b(cc|closed\s*captions?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)
    val isAudioDesc = audioDescription || Regex("""(audiodescrip|audio\s*description|descriptive|\bad\b)""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)
    val isCommentary = commentary || Regex("""(commentary|comentario)""", RegexOption.IGNORE_CASE).containsMatchIn(rawLower)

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
            ?: runCatching { Locale.Builder().setLanguage(code.substringBefore('-')).build().getDisplayLanguage(locale) }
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
        if (isAudioDesc) add("[Audiodescripción]")
        if (isCommentary) add("[Comentario]")
    }.joinToString(" ")

    if (baseLanguage != null) {
        return if (tagSuffix.isNotEmpty()) "$baseLanguage $tagSuffix" else baseLanguage
    }

    val cleanedRaw = rawOriginal?.let { r ->
        r.replace(Regex("""\[(?:Forced|Forzados?|SDH|CC|DVB|PGS|SRT|ASS|VOBSUB|Imagen|Image|Audiodescripci[oó]n|Commentary|Comentario)\]""", RegexOption.IGNORE_CASE), "")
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

/**
 * Formats a full list of tracks and appends clear differentiators ONLY when two or more tracks share
 * the exact same base label (e.g. "5.1 · EAC3" vs "2.0 · AAC", or "· 1" / "· 2" when identical).
 */
@Composable
fun disambiguatedTrackLabels(tracks: List<TrackOption>): List<String> {
    val base = tracks.map { it.displayLabel() }
    val baseCounts = base.groupingBy { it }.eachCount()
    val enriched = tracks.mapIndexed { idx, t ->
        val b = base[idx]
        if ((baseCounts[b] ?: 0) <= 1) {
            b
        } else {
            val ch = when (t.channels) {
                1 -> "1.0"
                2 -> "2.0"
                6 -> "5.1"
                8 -> "7.1"
                in 3..16 -> "${t.channels}ch"
                else -> null
            }
            val tech = listOfNotNull(ch, t.codec?.takeIf { it.isNotBlank() }).joinToString(" ")
            if (tech.isNotBlank()) "$b · $tech" else b
        }
    }
    val enrichedCounts = enriched.groupingBy { it }.eachCount()
    val seen = HashMap<String, Int>()
    return enriched.map { label ->
        if ((enrichedCounts[label] ?: 0) <= 1) {
            label
        } else {
            val n = (seen[label] ?: 0) + 1
            seen[label] = n
            "$label · $n"
        }
    }
}

private fun TrackOption.displayNumber(): Int = (typeIndex.takeIf { it >= 0 } ?: mpvId) + 1
