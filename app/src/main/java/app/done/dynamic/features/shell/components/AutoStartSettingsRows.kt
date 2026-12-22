package app.done.dynamic.features.shell.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.done.dynamic.R
import app.done.dynamic.features.autostart.AutoStart
import app.done.dynamic.features.autostart.AutoStartOptions
import app.done.dynamic.features.autostart.AutoStartPolicy
import app.done.dynamic.features.autostart.AutoStartStore
import app.done.dynamic.ui.components.DOneIcon

@Stable
internal class AutoStartSettingsState(private val context: Context) {
    var options by mutableStateOf(AutoStartStore(context).read())
        private set

    var canStartFromBackground by mutableStateOf(AutoStart.canStartFromBackground(context))
        private set

    fun toggleBoot() {
        val before = options
        val after = options.copy(onBoot = !options.onBoot)
        options = after
        AutoStart.update(context, before, after)
    }

    fun refresh() {
        canStartFromBackground = AutoStart.canStartFromBackground(context)
    }
}

@Composable
internal fun rememberAutoStartSettingsState(): AutoStartSettingsState {
    val context = LocalContext.current
    val state = remember(context) { AutoStartSettingsState(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.refresh() }
    return state
}

@Composable
internal fun autoStartRootRows(state: AutoStartSettingsState): List<RootRow> = listOf(bootSwitch(state)).map { s ->
    RootRow(
        s.key, TileTone.SECONDARY, DOneIcon.POWER,
        title = stringResource(s.title), desc = stringResource(s.desc),
        chip = stringResource(if (s.on) R.string.common_on else R.string.common_off),
        chipTone = if (s.on) TileTone.PRIMARY else TileTone.SECONDARY,
        onClick = s.toggle,
    )
}

@Composable
internal fun autoStartSearchEntries(state: AutoStartSettingsState): List<SettingsSearchEntry> {
    val s = bootSwitch(state)
    return listOf(
        SettingsSearchEntry(
            stringResource(R.string.settings_group_app),
            stringResource(s.title),
            stringResource(R.string.settings_search_keywords_auto_start),
            DOneIcon.POWER,
            TileTone.SECONDARY,
            chip = stringResource(if (s.on) R.string.common_on else R.string.common_off),
            chipTone = if (s.on) TileTone.PRIMARY else TileTone.SECONDARY,
            showChevron = false,
            onClick = s.toggle,
        ),
    )
}

private class AutoStartSwitch(
    val key: String,
    @StringRes val title: Int,
    @StringRes val desc: Int,
    val on: Boolean,
    val toggle: () -> Unit,
)

private fun bootSwitch(state: AutoStartSettingsState): AutoStartSwitch {
    val boot = state.options.onBoot
    val desc = if (AutoStartPolicy.needsOverlayNotice(boot, state.canStartFromBackground)) {
        R.string.settings_auto_start_needs_overlay
    } else {
        R.string.settings_auto_start_boot_description
    }
    return AutoStartSwitch("auto_start_boot", R.string.settings_auto_start_boot, desc, boot, state::toggleBoot)
}
