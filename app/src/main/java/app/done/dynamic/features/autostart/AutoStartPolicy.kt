package app.done.dynamic.features.autostart

internal enum class AutoStartTrigger { BOOT }

internal object AutoStartPolicy {
    const val BACKGROUND_START_LIMIT_SDK = 29
    const val LAUNCH_MARK_MAX_AGE_MS = 30_000L

    fun canStartFromBackground(sdkInt: Int, overlayAllowed: Boolean): Boolean =
        sdkInt < BACKGROUND_START_LIMIT_SDK || overlayAllowed

    fun shouldLaunch(trigger: AutoStartTrigger, options: AutoStartOptions, canStartFromBackground: Boolean): Boolean =
        canStartFromBackground && trigger == AutoStartTrigger.BOOT && options.onBoot

    fun regateOnLaunch(launchMarkAgeMs: Long?, authenticatedProfileHasPin: Boolean): Boolean =
        authenticatedProfileHasPin && launchMarkAgeMs != null && launchMarkAgeMs in 0..LAUNCH_MARK_MAX_AGE_MS

    fun shouldAskForOverlay(before: AutoStartOptions, after: AutoStartOptions, canStartFromBackground: Boolean): Boolean =
        !canStartFromBackground && (after.onBoot && !before.onBoot)

    fun needsOverlayNotice(enabled: Boolean, canStartFromBackground: Boolean): Boolean =
        enabled && !canStartFromBackground
}
