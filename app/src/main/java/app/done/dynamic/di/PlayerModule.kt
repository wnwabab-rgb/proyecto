package app.done.dynamic.di

import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import app.done.dynamic.player.DOnePlayer
import app.done.dynamic.player.livePreviewEngine
import app.done.dynamic.player.dOnePlayer

/** App-wide playback engines (v159: single libmpv + single ExoPlayer, no HeroPreview/Pool/PiP/Subtitles/Skip). */
val playerModule = module {
    single { app.done.dynamic.player.PlayerDiagnostics() }
    single { dOnePlayer() }
    single { livePreviewEngine() }
    single {
        app.done.dynamic.player.PlaybackEngines(
            player = get(),
            livePreview = get(),
        )
    }
    single { app.done.dynamic.core.player.PlaybackVisibilityWatch(androidContext()) }
    single { app.done.dynamic.player.PlaybackSession(androidContext()) }
    single { app.done.dynamic.player.ScreenOff(androidContext()) }
    single {
        app.done.dynamic.player.SleepTimer(
            active = get<app.done.dynamic.player.PlaybackSession>().active,
            screenOff = get(),
            itemEnd = get<DOnePlayer>(),
        )
    }
}
