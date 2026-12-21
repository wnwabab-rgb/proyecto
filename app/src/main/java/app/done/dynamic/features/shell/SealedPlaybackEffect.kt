package app.done.dynamic.features.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import org.koin.compose.koinInject
import app.done.dynamic.core.categorylock.PlayingCategories
import app.done.dynamic.core.categorylock.PlayingFileCategory
import app.done.dynamic.core.categorylock.SealedPlaybackGuard
import app.done.dynamic.features.live.LiveViewModel
import app.done.dynamic.features.movies.MovieViewModel
import app.done.dynamic.features.series.SeriesViewModel
import app.done.dynamic.player.OwnTVPlayer

@Composable
internal fun SealedPlaybackEffect(
    shellVm: ShellViewModel,
    liveVm: LiveViewModel,
    movieVm: MovieViewModel,
    seriesVm: SeriesViewModel,
    player: OwnTVPlayer,
    exitPlayer: () -> Unit,
) {
    val exit by rememberUpdatedState(exitPlayer)
    val files = koinInject<PlayingFileCategory>()
    DisposableEffect(shellVm, liveVm, movieVm, seriesVm, player, files) {
        val inPlayer = { shellVm.playerMode.value != PlayerMode.NONE }
        shellVm.sealedPlayback = SealedPlaybackGuard(
            playing = {
                val vod = movieVm.playingCategoryId() ?: seriesVm.playingCategoryId() ?: files.categoryOf(player.currentMediaUrl)
                PlayingCategories(
                    live = liveVm.previewChannel.value?.categoryId,
                    liveInPlayer = inPlayer() && (liveVm.liveOnExo.value || (player.isLiveContent && player.currentMediaUrl != null)),
                    vod = vod,
                    liveArchive = vod == null && inPlayer() && !player.isLiveContent &&
                        (liveVm.catchupActive.value || liveVm.timeshiftOffsetSec.value != null),
                    tiles = emptyList(),
                )
            },
            stopLive = { shown, archive ->
                if ((shown || archive) && inPlayer()) exit()
                if (archive) player.discardBackgroundRestore()
                liveVm.stopPreview()
                liveVm.previewEngine.discardBackgroundRestore()
            },
            stopVod = {
                if (inPlayer()) exit()
                player.discardBackgroundRestore()
            },
            stopTiles = {},
        )
        onDispose { shellVm.sealedPlayback = null }
    }
}
