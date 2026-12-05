package tv.own.owntv.player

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
    PREMIUM(
        key = "premium",
        displayName = "Premium Dark",
        shortLabel = "Premium",
        tagline = "Obsidiana con botones agrupados",
    ),
    OTT_BAR(
        key = "ott_bar",
        displayName = "OTT Unificado",
        shortLabel = "OTT",
        tagline = "Info del canal y controles abajo",
    ),
    CINEMA(
        key = "cinema",
        displayName = "Cinemático",
        shortLabel = "Cinema",
        tagline = "Flotante minimalista sin bordes",
    ),
    COMPACT(
        key = "compact",
        displayName = "Compacto",
        shortLabel = "Compacto",
        tagline = "Barra centrada de perfil bajo",
    );

    fun next(): PlayerHudStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): PlayerHudStyle =
            entries.firstOrNull { it.key == raw } ?: PREMIUM
    }
}

enum class EpgHeaderStyle(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val tagline: String,
) {
    SEPARATED(
        key = "separated",
        displayName = "Cabecera separada",
        shortLabel = "Separada",
        tagline = "Video y ficha en bloques independientes",
    ),
    UNIFIED(
        key = "unified",
        displayName = "Cabecera unificada",
        shortLabel = "Unificada",
        tagline = "Todo integrado en una barra compacta",
    );

    fun next(): EpgHeaderStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): EpgHeaderStyle =
            entries.firstOrNull { it.key == raw } ?: SEPARATED
    }
}

internal object PlayerStyleCopy {
    val styleToolLabel: String = "Estilo"
    val dialogTitle: String = "Estilo del reproductor"
    val dialogSubtitle: String = "Elegí el diseño de la interfaz"
    val epgHeaderToolLabel: String = "Cabecera"
    val epgHeaderDialogTitle: String = "Estilo de cabecera EPG"
    val epgHeaderDialogSubtitle: String = "Elegí cómo mostrar la parte superior"
}

object PlayerStylePrefs {
    private const val PREFS_NAME = "owntv_custom_ui_prefs"
    private const val KEY_PLAYER_STYLE = "player_hud_style"
    private const val KEY_EPG_HEADER_STYLE = "epg_header_style"

    @Volatile
    private var loaded = false

    private val _playerStyle = MutableStateFlow(PlayerHudStyle.PREMIUM)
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
