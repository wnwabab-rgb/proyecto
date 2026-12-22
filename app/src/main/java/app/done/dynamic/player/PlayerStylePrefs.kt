package app.done.dynamic.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlayerHudStyle(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val tagline: String,
) {
    UNIFIED_BAR(
        key = "unified_bar",
        displayName = "Barra Unificada",
        shortLabel = "Unificada",
        tagline = "Canal, EPG, hora y controles integrados abajo",
    ),
    SEPARATED_EPG(
        key = "separated_epg",
        displayName = "EPG Separada",
        shortLabel = "Separada",
        tagline = "Tarjeta EPG independiente sobre la botonera",
    ),
    CINEMA_GLASS(
        key = "cinema_glass",
        displayName = "Cine Moderno",
        shortLabel = "Cine",
        tagline = "Diseño translúcido de perfil limpio",
    ),
    MINIMAL_COMPACT(
        key = "minimal_compact",
        displayName = "Compacto",
        shortLabel = "Compacto",
        tagline = "Barra centrada minimalista sobre el borde",
    );

    fun next(): PlayerHudStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): PlayerHudStyle =
            entries.firstOrNull { it.key == raw } ?: UNIFIED_BAR
    }
}

enum class EpgHeaderStyle(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val tagline: String,
) {
    UNIFIED(
        key = "unified",
        displayName = "Cabecera unificada",
        shortLabel = "Unificada",
        tagline = "Vista previa y ficha en una barra compacta",
    ),
    SEPARATED(
        key = "separated",
        displayName = "Cabecera separada",
        shortLabel = "Separada",
        tagline = "Video y sinopsis en bloques independientes",
    ),
    PANORAMIC(
        key = "panoramic",
        displayName = "Panorámica",
        shortLabel = "Panorámica",
        tagline = "Cabecera baja para ver más canales en guía",
    );

    fun next(): EpgHeaderStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): EpgHeaderStyle =
            entries.firstOrNull { it.key == raw } ?: SEPARATED
    }
}

enum class DecoderChoice(val displayName: String, val subtitle: String) {
    AUTO("Automático", "Elige el mejor modo según el video"),
    HARDWARE("Hardware", "Aceleración del televisor (más fluido)"),
    SOFTWARE("Software", "Máxima compatibilidad de audio y video"),
}

internal object PlayerStyleCopy {
    val styleToolLabel: String = "Estilo"
    val barPositionLabel: String = "Posición de barra"
    val epgPositionLabel: String = "Posición"
    val dialogTitle: String = "Diseño del reproductor"
    val dialogSubtitle: String = "Elegí cómo se muestran la EPG y los controles"
    val epgHeaderToolLabel: String = "Cabecera"
    val epgHeaderDialogTitle: String = "Diseño de cabecera"
    val epgHeaderDialogSubtitle: String = "Elegí el formato superior de la guía"
    val audioSubsToolLabel: String = "Audio y subtítulos"
    val infoToolLabel: String = "Información"
    val infoDialogTitle: String = "Información"
    val audioSubsDialogTitle: String = "Audio y subtítulos"
    val audioColumnTitle: String = "Audio"
    val subsColumnTitle: String = "Subtítulos"
    val guideToolLabel: String = "Guía de TV"
    val channelsToolLabel: String = "Canales"
    val recentToolLabel: String = "Recientes"
    val recentStripTitle: String = "Canales recientes"
    val episodesToolLabel: String = "Episodios"
    val episodesStripTitle: String = "Episodios"
    val paramsToolLabel: String = "Parámetros"
    val paramsDialogTitle: String = "Parámetros de reproducción"
    val paramsDialogSubtitle: String = "Ajustes rápidos del reproductor"
    val decoderLabel: String = "Decodificador"
    val audioDecoderLabel: String = "Decodificador de audio"
    val preferSdrLabel: String = "Forzar SDR (HDR → SDR)"
    val vodSourcesLabel: String = "Servidores y calidades"
    val radioStationsTitle: String = "Emisoras de radio"
    val specialsSeasonShort: String = "Esp."
    val decoderAuto: String = "Automático"
    val decoderHardware: String = "Hardware"
    val decoderSoftware: String = "Software"
    val decoderSwitchedHardware: String = "Decodificador: Hardware"
    val decoderSwitchedSoftware: String = "Decodificador: Software"
    val endsAtPrefix: String = "Termina"
    val pausedLabel: String = "En pausa"
    val playingLabel: String = "Reproduciendo"
    val seasonShortPrefix: String = "T"
    val episodeShortPrefix: String = "E"
}

object PlayerStylePrefs {
    private const val PREFS_NAME = "owntv_custom_ui_prefs"
    private const val KEY_PLAYER_STYLE = "player_hud_style_v2"
    private const val KEY_EPG_HEADER_STYLE = "epg_header_style_v2"

    @Volatile
    private var loaded = false

    private val _playerStyle = MutableStateFlow(PlayerHudStyle.UNIFIED_BAR)
    val playerStyle: StateFlow<PlayerHudStyle> = _playerStyle.asStateFlow()

    private val _epgHeaderStyle = MutableStateFlow(EpgHeaderStyle.SEPARATED)
    val epgHeaderStyle: StateFlow<EpgHeaderStyle> = _epgHeaderStyle.asStateFlow()

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _playerStyle.value = PlayerHudStyle.fromKey(prefs.getString(KEY_PLAYER_STYLE, null))
            _epgHeaderStyle.value = EpgHeaderStyle.fromKey(prefs.getString(KEY_EPG_HEADER_STYLE, null))
            loaded = true
        }
    }

    fun setPlayerStyle(context: Context, style: PlayerHudStyle) {
        init(context)
        _playerStyle.value = style
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYER_STYLE, style.key)
            .apply()
    }

    fun setEpgHeaderStyle(context: Context, style: EpgHeaderStyle) {
        init(context)
        _epgHeaderStyle.value = style
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EPG_HEADER_STYLE, style.key)
            .apply()
    }
}
