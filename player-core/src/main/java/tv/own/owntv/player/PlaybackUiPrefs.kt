package tv.own.owntv.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LiveBarPosition(val key: String, val displayName: String) {
    BOTTOM("bottom", "Abajo"),
    TOP("top", "Arriba");

    fun next(): LiveBarPosition = if (this == BOTTOM) TOP else BOTTOM

    companion object {
        fun fromKey(raw: String?): LiveBarPosition =
            entries.firstOrNull { it.key == raw } ?: TOP
    }
}

enum class AudioDecoderMode(val key: String, val displayName: String) {
    AUTO("auto", "Automático"),
    FFMPEG("ffmpeg", "Proveedor"),
    NATIVE("native", "Nativo");

    fun next(): AudioDecoderMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): AudioDecoderMode =
            entries.firstOrNull { it.key == raw } ?: FFMPEG
    }
}

enum class EpgViewMode(val key: String, val displayName: String) {
    AGENDA("agenda", "Agenda"),
    GRID("grid", "Grilla");

    fun next(): EpgViewMode = if (this == AGENDA) GRID else AGENDA

    companion object {
        fun fromKey(raw: String?): EpgViewMode =
            entries.firstOrNull { it.key == raw } ?: GRID
    }
}

enum class EpisodeLayoutMode(val key: String, val displayName: String) {
    LIST("list", "Lista"),
    GRID("grid", "Grilla"),
    CAROUSEL("carousel", "Carrusel");

    fun next(): EpisodeLayoutMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromKey(raw: String?): EpisodeLayoutMode =
            entries.firstOrNull { it.key == raw } ?: LIST
    }
}

/**
 * Shared playback & EPG UI preferences accessible from both player-core engines and the TV UI:
 * - Independent default aspect ratio for Live TV (default STRETCH) vs. VOD (default FIT).
 * - Position of the Live TV player HUD & EPG header (BOTTOM or TOP).
 * - Manual audio decoder preference (AUTO / FFMPEG / NATIVE).
 * - Smart es-419 Latin Spanish audio + subtitle priority rule (enabled by default).
 * - EPG layout mode (AGENDA 2-column vs classic horizontal GRID).
 */
object PlaybackUiPrefs {
    private const val PREFS_NAME = "owntv_playback_ui_prefs_v1"
    private const val KEY_LIVE_ZOOM = "live_default_zoom"
    private const val KEY_VOD_ZOOM = "vod_default_zoom"
    private const val KEY_SERIES_ZOOM = "series_default_zoom"
    private const val KEY_LIVE_BAR_POS = "live_bar_position"
    private const val KEY_AUDIO_DECODER = "audio_decoder_mode"
    private const val KEY_SMART_LATAM = "smart_latam_audio_subs"
    private const val KEY_EPG_VIEW_MODE = "epg_view_mode"
    private const val KEY_TV_SAFE_AREA_PCT = "tv_safe_area_pct"
    private const val KEY_ADVANCED_SETTINGS = "advanced_settings_mode"
    private const val KEY_SILENT_SYNC = "silent_sync_mode"
    private const val KEY_VOD_INSTANT_SWITCH = "vod_instant_track_switch"
    private const val KEY_APPLIED_STAGE_LIVE = "applied_stage_live_layout_v1"
    private const val KEY_SHOW_POSTER_TITLES = "show_poster_titles"
    private const val KEY_EPISODE_LAYOUT_MODE = "episode_layout_mode"
    private const val KEY_POSTER_TITLES_DEFAULT_OFF_V1 = "poster_titles_default_off_v1"
    private const val KEY_AMLOGIC_FIX = "ott_amlogic_resolution_fix"
    private const val KEY_OTT_ENGINE_MIGRATED = "ott_engine_v1_migrated"
    private const val KEY_AMLOGIC_FIX_DEFAULT_OFF_V2 = "ott_amlogic_fix_default_off_v2"
    private const val KEY_INITIAL_LOAD_DONE = "initial_load_done_v1"
    private const val KEY_SHOW_LIVE_RECENT = "show_live_recent_carousel_v1"
    private const val KEY_END_CARD_ENABLED = "vod_end_card_enabled_v1"
    private const val KEY_END_CARD_SECONDS = "vod_end_card_seconds_v1"

    @Volatile
    private var loaded = false

    private val _liveZoomMode = MutableStateFlow(ZoomMode.STRETCH)
    val liveZoomMode: StateFlow<ZoomMode> = _liveZoomMode.asStateFlow()

    private val _vodZoomMode = MutableStateFlow(ZoomMode.FIT)
    val vodZoomMode: StateFlow<ZoomMode> = _vodZoomMode.asStateFlow()

    /** Default aspect ratio for Series episodes (default FORCE_16_9). */
    private val _seriesZoomMode = MutableStateFlow(ZoomMode.FORCE_16_9)
    val seriesZoomMode: StateFlow<ZoomMode> = _seriesZoomMode.asStateFlow()

    private val _liveBarPosition = MutableStateFlow(LiveBarPosition.TOP)
    val liveBarPosition: StateFlow<LiveBarPosition> = _liveBarPosition.asStateFlow()

    private val _audioDecoderMode = MutableStateFlow(AudioDecoderMode.FFMPEG)
    val audioDecoderMode: StateFlow<AudioDecoderMode> = _audioDecoderMode.asStateFlow()

    private val _smartLatamAudioSubs = MutableStateFlow(true)
    val smartLatamAudioSubs: StateFlow<Boolean> = _smartLatamAudioSubs.asStateFlow()

    private val _epgViewMode = MutableStateFlow(EpgViewMode.GRID)
    val epgViewMode: StateFlow<EpgViewMode> = _epgViewMode.asStateFlow()

    /** Overscan / TV Safe Area margin percentage (0..6, default 0%). */
    private val _tvSafeAreaPct = MutableStateFlow(0)
    val tvSafeAreaPct: StateFlow<Int> = _tvSafeAreaPct.asStateFlow()

    /** Estándar (false) vs Avanzado (true) Settings visibility mode. */
    private val _advancedSettingsMode = MutableStateFlow(false)
    val advancedSettingsMode: StateFlow<Boolean> = _advancedSettingsMode.asStateFlow()

    /** Silent background sync (hide SyncStatusPill during auto-sync; default true). */
    private val _silentSyncMode = MutableStateFlow(true)
    val silentSyncMode: StateFlow<Boolean> = _silentSyncMode.asStateFlow()

    /** OTT Navigator-style AmLogic resolution/surface reset fix (default false for fast zapping). */
    private val _amlogicResolutionFix = MutableStateFlow(false)
    val amlogicResolutionFix: StateFlow<Boolean> = _amlogicResolutionFix.asStateFlow()

    /** Show movie/series titles centered below all posters (default false = clean artwork, title shown on focus). */
    private val _showPosterTitles = MutableStateFlow(false)
    val showPosterTitles: StateFlow<Boolean> = _showPosterTitles.asStateFlow()

    /** Global episode presentation in Series detail screen (Lista / Grilla / Carrusel). */
    private val _episodeLayoutMode = MutableStateFlow(EpisodeLayoutMode.LIST)
    val episodeLayoutMode: StateFlow<EpisodeLayoutMode> = _episodeLayoutMode.asStateFlow()

    /** Instant audio/subtitle track switching on Movies & Series via ExoPlayer-first (default false). */
    private val _vodInstantTrackSwitch = MutableStateFlow(false)
    val vodInstantTrackSwitch: StateFlow<Boolean> = _vodInstantTrackSwitch.asStateFlow()

    /** True once the initial playlist/EPG load screen has completed (persisted so startup overlay only shows on first load). */
    private val _initialLoadDone = MutableStateFlow(false)
    val initialLoadDone: StateFlow<Boolean> = _initialLoadDone.asStateFlow()

    /** Show the compact "Seguir viendo" recent channels carousel at the top of Live TV (default true). */
    private val _showLiveRecentCarousel = MutableStateFlow(true)
    val showLiveRecentCarousel: StateFlow<Boolean> = _showLiveRecentCarousel.asStateFlow()

    /** Show the end-of-playback next-episode / movie-recommendation card with countdown (default true). */
    private val _endCardEnabled = MutableStateFlow(true)
    val endCardEnabled: StateFlow<Boolean> = _endCardEnabled.asStateFlow()

    /** Countdown duration in seconds before auto-playing next episode / recommended movie (default 15s). */
    private val _endCardSeconds = MutableStateFlow(15)
    val endCardSeconds: StateFlow<Int> = _endCardSeconds.asStateFlow()

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _liveZoomMode.value = runCatching {
                ZoomMode.valueOf(prefs.getString(KEY_LIVE_ZOOM, ZoomMode.STRETCH.name) ?: ZoomMode.STRETCH.name)
            }.getOrDefault(ZoomMode.STRETCH)
            _vodZoomMode.value = runCatching {
                ZoomMode.valueOf(prefs.getString(KEY_VOD_ZOOM, ZoomMode.FIT.name) ?: ZoomMode.FIT.name)
            }.getOrDefault(ZoomMode.FIT)
            _seriesZoomMode.value = runCatching {
                ZoomMode.valueOf(prefs.getString(KEY_SERIES_ZOOM, ZoomMode.FORCE_16_9.name) ?: ZoomMode.FORCE_16_9.name)
            }.getOrDefault(ZoomMode.FORCE_16_9)
            _liveBarPosition.value = LiveBarPosition.fromKey(prefs.getString(KEY_LIVE_BAR_POS, null))
            if (!prefs.getBoolean(KEY_OTT_ENGINE_MIGRATED, false)) {
                prefs.edit()
                    .putString(KEY_AUDIO_DECODER, AudioDecoderMode.FFMPEG.key)
                    .putBoolean(KEY_AMLOGIC_FIX, false)
                    .putBoolean(KEY_OTT_ENGINE_MIGRATED, true)
                    .putBoolean(KEY_AMLOGIC_FIX_DEFAULT_OFF_V2, true)
                    .apply()
            } else if (!prefs.getBoolean(KEY_AMLOGIC_FIX_DEFAULT_OFF_V2, false)) {
                prefs.edit()
                    .putBoolean(KEY_AMLOGIC_FIX, false)
                    .putBoolean(KEY_AMLOGIC_FIX_DEFAULT_OFF_V2, true)
                    .apply()
            }
            _audioDecoderMode.value = AudioDecoderMode.fromKey(prefs.getString(KEY_AUDIO_DECODER, null))
            _amlogicResolutionFix.value = prefs.getBoolean(KEY_AMLOGIC_FIX, false)
            _smartLatamAudioSubs.value = prefs.getBoolean(KEY_SMART_LATAM, true)
            _epgViewMode.value = EpgViewMode.fromKey(prefs.getString(KEY_EPG_VIEW_MODE, null))
            _tvSafeAreaPct.value = prefs.getInt(KEY_TV_SAFE_AREA_PCT, 0).coerceIn(0, 6)
            _advancedSettingsMode.value = prefs.getBoolean(KEY_ADVANCED_SETTINGS, false)
            _silentSyncMode.value = prefs.getBoolean(KEY_SILENT_SYNC, true)
            _vodInstantTrackSwitch.value = prefs.getBoolean(KEY_VOD_INSTANT_SWITCH, false)
            if (!prefs.getBoolean(KEY_POSTER_TITLES_DEFAULT_OFF_V1, false)) {
                prefs.edit()
                    .putBoolean(KEY_SHOW_POSTER_TITLES, false)
                    .putBoolean(KEY_POSTER_TITLES_DEFAULT_OFF_V1, true)
                    .apply()
            }
            _showPosterTitles.value = prefs.getBoolean(KEY_SHOW_POSTER_TITLES, false)
            _episodeLayoutMode.value = EpisodeLayoutMode.fromKey(prefs.getString(KEY_EPISODE_LAYOUT_MODE, null))
            _initialLoadDone.value = prefs.getBoolean(KEY_INITIAL_LOAD_DONE, false)
            _showLiveRecentCarousel.value = prefs.getBoolean(KEY_SHOW_LIVE_RECENT, true)
            _endCardEnabled.value = prefs.getBoolean(KEY_END_CARD_ENABLED, true)
            _endCardSeconds.value = prefs.getInt(KEY_END_CARD_SECONDS, 15).coerceIn(5, 30)
            loaded = true
        }
    }

    fun setLiveZoomMode(context: Context, mode: ZoomMode) {
        init(context)
        _liveZoomMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LIVE_ZOOM, mode.name).apply()
    }

    fun setVodZoomMode(context: Context, mode: ZoomMode) {
        init(context)
        _vodZoomMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_VOD_ZOOM, mode.name).apply()
    }

    fun setSeriesZoomMode(context: Context, mode: ZoomMode) {
        init(context)
        _seriesZoomMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SERIES_ZOOM, mode.name).apply()
    }

    fun setLiveBarPosition(context: Context, pos: LiveBarPosition) {
        init(context)
        _liveBarPosition.value = pos
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LIVE_BAR_POS, pos.key).apply()
    }

    fun setAudioDecoderMode(context: Context, mode: AudioDecoderMode) {
        init(context)
        _audioDecoderMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_AUDIO_DECODER, mode.key).apply()
    }

    fun setSmartLatamAudioSubs(context: Context, enabled: Boolean) {
        init(context)
        _smartLatamAudioSubs.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SMART_LATAM, enabled).apply()
    }

    fun setEpgViewMode(context: Context, mode: EpgViewMode) {
        init(context)
        _epgViewMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_EPG_VIEW_MODE, mode.key).apply()
    }

    fun setTvSafeAreaPct(context: Context, pct: Int) {
        init(context)
        val clamped = pct.coerceIn(0, 6)
        _tvSafeAreaPct.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_TV_SAFE_AREA_PCT, clamped).apply()
    }

    fun setAdvancedSettingsMode(context: Context, enabled: Boolean) {
        init(context)
        _advancedSettingsMode.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ADVANCED_SETTINGS, enabled).apply()
    }

    fun setSilentSyncMode(context: Context, enabled: Boolean) {
        init(context)
        _silentSyncMode.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SILENT_SYNC, enabled).apply()
    }

    fun setAmlogicResolutionFix(context: Context, enabled: Boolean) {
        init(context)
        _amlogicResolutionFix.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AMLOGIC_FIX, enabled).apply()
    }

    fun setShowPosterTitles(context: Context, enabled: Boolean) {
        init(context)
        _showPosterTitles.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_POSTER_TITLES, enabled).apply()
    }

    fun setEpisodeLayoutMode(context: Context, mode: EpisodeLayoutMode) {
        init(context)
        _episodeLayoutMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_EPISODE_LAYOUT_MODE, mode.key).apply()
    }

    fun setVodInstantTrackSwitch(context: Context, enabled: Boolean) {
        init(context)
        _vodInstantTrackSwitch.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_VOD_INSTANT_SWITCH, enabled).apply()
    }

    fun setInitialLoadDone(context: Context, done: Boolean) {
        init(context)
        _initialLoadDone.value = done
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_INITIAL_LOAD_DONE, done).apply()
    }

    fun setShowLiveRecentCarousel(context: Context, enabled: Boolean) {
        init(context)
        _showLiveRecentCarousel.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_LIVE_RECENT, enabled).apply()
    }

    fun setEndCardEnabled(context: Context, enabled: Boolean) {
        init(context)
        _endCardEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_END_CARD_ENABLED, enabled).apply()
    }

    fun setEndCardSeconds(context: Context, seconds: Int) {
        init(context)
        val clamped = seconds.coerceIn(5, 30)
        _endCardSeconds.value = clamped
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_END_CARD_SECONDS, clamped).apply()
    }

    fun consumeDefaultStageLiveMigration(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_APPLIED_STAGE_LIVE, false)) return false
        prefs.edit().putBoolean(KEY_APPLIED_STAGE_LIVE, true).apply()
        return true
    }
}
