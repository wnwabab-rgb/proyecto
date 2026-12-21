package app.done.dynamic.features.profiles

import app.done.dynamic.features.shell.ShellViewModel
import app.done.dynamic.player.PlaybackEngines

/**
 * Stops what plays and forgets what Home would bring back, before the profile gate takes the screen:
 * the gate is a new authentication boundary, and nothing of the session before it may play on — in
 * any engine, Multiview's tiles included. The shell leaves the player first, so the profile comes back
 * to the screen it was browsing, not to a player whose stream is gone.
 */
internal fun stopPlaybackForProfileGate(shell: ShellViewModel, engines: PlaybackEngines) {
    shell.leavePlayback?.invoke()
    engines.onAppBackgrounded()
    engines.discardBackgroundRestore()
}
