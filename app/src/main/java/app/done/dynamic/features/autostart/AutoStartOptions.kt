package app.done.dynamic.features.autostart

import android.content.Context
import androidx.core.content.edit

internal data class AutoStartOptions(val onBoot: Boolean = false)

internal class AutoStartStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(): AutoStartOptions = AutoStartOptions(onBoot = prefs.getBoolean(KEY_BOOT, false))

    fun write(options: AutoStartOptions) {
        prefs.edit { putBoolean(KEY_BOOT, options.onBoot) }
    }

    private companion object {
        const val PREFS = "owntv_auto_start"
        const val KEY_BOOT = "on_boot"
    }
}
