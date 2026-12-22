package app.done.dynamic.features.autostart

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AutoStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            AutoStart.onBroadcast(context, AutoStartTrigger.BOOT)
        }
    }
}
