package app.done.dynamic.features.autostart

import android.app.Activity
import android.app.Application
import android.os.Bundle
import org.koin.android.ext.android.get
import org.koin.androidx.viewmodel.ext.android.getViewModel
import app.done.dynamic.MainActivity
import app.done.dynamic.features.profiles.ProfileGateSessionViewModel
import app.done.dynamic.features.profiles.ProfileLoadState
import app.done.dynamic.features.profiles.ProfilesViewModel
import app.done.dynamic.features.profiles.stopPlaybackForProfileGate

/** Locks a PIN-protected profile again when boot AutoStart launches D ONE. */
internal class AutoStartProfileGate(private val app: Application) : Application.ActivityLifecycleCallbacks {

    fun register() {
        app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        if (activity !is MainActivity) return
        val markAge = AutoStartLaunchMark.consume(activity) ?: return
        regate(activity, markAge)
    }

    private fun regate(activity: MainActivity, launchMarkAgeMs: Long) {
        AutoStartLaunchMark.clear(activity)
        val session = activity.getViewModel<ProfileGateSessionViewModel>()
        val authenticated = session.authenticatedProfileId ?: return
        val profiles = (activity.getViewModel<ProfilesViewModel>().profileState.value as? ProfileLoadState.Loaded)
            ?.profiles.orEmpty()
        val hasPin = profiles.any { it.id == authenticated && it.pinHash != null }
        if (!AutoStartPolicy.regateOnLaunch(launchMarkAgeMs, hasPin)) return
        stopPlaybackForProfileGate(activity.getViewModel(), activity.get())
        session.invalidateAuthentication()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
