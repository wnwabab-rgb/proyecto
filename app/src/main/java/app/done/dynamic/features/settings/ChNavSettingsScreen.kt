package app.done.dynamic.features.settings

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import org.koin.androidx.compose.koinViewModel
import app.done.dynamic.R
import app.done.dynamic.core.settings.ChNavLimits
import app.done.dynamic.core.settings.RemoteShortcutAction
import app.done.dynamic.core.settings.RemoteShortcutBinding
import app.done.dynamic.core.settings.RemoteShortcutBindings
import app.done.dynamic.core.settings.RemoteShortcutPress
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.restoreAfterDialogClose
import app.done.dynamic.ui.format.localizedInteger
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

private enum class ChNavDialog { NONE, CAPTURE, ACTION }
private enum class ChNavAccordion { NAV, SHORTCUTS }

@Composable
fun ChNavSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SettingsViewModel = koinViewModel()
    val enabled by vm.chNavEnabled.collectAsStateWithLifecycle()
    val upSkip by vm.chNavUpSkip.collectAsStateWithLifecycle()
    val downSkip by vm.chNavDownSkip.collectAsStateWithLifecycle()
    val bindings by vm.remoteShortcutBindings.collectAsStateWithLifecycle()

    val firstFocus = remember { FocusRequester() }
    val bindingFocus = remember { mutableMapOf<Pair<Int, RemoteShortcutPress>, FocusRequester>() }
    var dialog by remember { mutableStateOf(ChNavDialog.NONE) }
    var pendingBinding by remember { mutableStateOf<RemoteShortcutBinding?>(null) }
    var editingExisting by remember { mutableStateOf(false) }
    var dialogReturn by remember { mutableStateOf<FocusRequester?>(null) }
    var expanded by remember { mutableStateOf<ChNavAccordion?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    val scrollState = rememberScrollState()
    var savedScroll by remember { mutableIntStateOf(0) }
    LaunchedEffect(dialog) {
        if (dialog != ChNavDialog.NONE) {
            savedScroll = scrollState.value
            return@LaunchedEffect
        }
        if (dialogReturn != null) restoreAfterDialogClose(dialogReturn, scrollState, savedScroll)
        dialogReturn = null
    }

    val appGroup = stringResource(R.string.settings_group_app)
    val sorted = remember(bindings) {
        bindings.sortedWith(compareBy<RemoteShortcutBinding> { it.keyCode }.thenBy { it.press.ordinal })
    }
    val separator = dotSeparator()

    fun stepSkip(current: Int, delta: Int, apply: (Int) -> Unit) {
        val step = 5
        val next = (current + delta * step).coerceIn(1, ChNavLimits.HARD_MAX)
        apply(next)
    }

    StageFullPage(
        parents = listOf(appGroup),
        title = "Control remoto y teclas",
        count = "",
        onBack = onBack,
        modifier = modifier,
        scroll = scrollState,
        rowsFocus = firstFocus,
    ) {
        StageSettingRow(
            icon = DOneIcon.CH_NAV,
            title = stringResource(R.string.settings_remote_shortcuts_enabled),
            desc = stringResource(R.string.settings_line_remote_shortcuts_on),
            value = SettingValue.Switch(enabled),
            onClick = { vm.setChNavEnabled(!enabled) },
            help = null,
        )

        val navOpen = expanded == ChNavAccordion.NAV
        AccordionHeaderRow(
            icon = DOneIcon.PAGE_TOWARD_FIRST,
            title = "Navegación de canales",
            summary = "Arriba ${localizedInteger(upSkip, grouping = false)} · Abajo ${localizedInteger(downSkip, grouping = false)}",
            expanded = navOpen,
            onToggle = {
                confirmReset = false
                expanded = if (navOpen) null else ChNavAccordion.NAV
            },
        )
        if (navOpen) {
            StageSettingRow(
                icon = DOneIcon.PAGE_TOWARD_FIRST,
                title = stringResource(R.string.settings_ch_nav_up),
                desc = null,
                value = SettingValue.Stepper(localizedInteger(upSkip, grouping = false)),
                onStep = { d -> stepSkip(upSkip, d, vm::setChNavUpSkip) },
                onClick = { stepSkip(upSkip, 1, vm::setChNavUpSkip) },
                help = null,
            )
            StageSettingRow(
                icon = DOneIcon.PAGE_TOWARD_LAST,
                title = stringResource(R.string.settings_ch_nav_down),
                desc = null,
                value = SettingValue.Stepper(localizedInteger(downSkip, grouping = false)),
                onStep = { d -> stepSkip(downSkip, d, vm::setChNavDownSkip) },
                onClick = { stepSkip(downSkip, 1, vm::setChNavDownSkip) },
                help = null,
            )
        }

        val shortcutsOpen = expanded == ChNavAccordion.SHORTCUTS
        AccordionHeaderRow(
            icon = DOneIcon.GEAR,
            title = "Atajos de botones",
            summary = "${sorted.size} asignados",
            expanded = shortcutsOpen,
            onToggle = {
                confirmReset = false
                expanded = if (shortcutsOpen) null else ChNavAccordion.SHORTCUTS
            },
        )
        if (shortcutsOpen) {
            sorted.forEach { binding ->
                val focus = remember(binding.keyCode, binding.press) {
                    bindingFocus.getOrPut(binding.keyCode to binding.press) { FocusRequester() }
                }
                val pressLabel = stringResource(
                    if (binding.press == RemoteShortcutPress.SHORT) R.string.settings_remote_shortcuts_short_press
                    else R.string.settings_remote_shortcuts_long_press,
                )
                val title = remoteButtonLabel(binding.keyCode) + separator + pressLabel
                StageSettingRow(
                    icon = remoteButtonIcon(binding.keyCode, binding.action),
                    title = title,
                    desc = remoteActionLabel(binding.action),
                    value = SettingValue.Opens(null),
                    onClick = {
                        confirmReset = false
                        dialogReturn = focus
                        pendingBinding = binding
                        editingExisting = true
                        dialog = ChNavDialog.ACTION
                    },
                    modifier = Modifier.focusRequester(focus),
                    help = null,
                )
            }
            StageSettingRow(
                icon = DOneIcon.ADD,
                title = stringResource(R.string.settings_remote_shortcuts_add),
                desc = null,
                value = SettingValue.Action("Agregar"),
                onClick = {
                    confirmReset = false
                    editingExisting = false
                    dialog = ChNavDialog.CAPTURE
                },
                help = null,
            )
            StageSettingRow(
                icon = DOneIcon.REFRESH,
                title = if (confirmReset) "Confirmar restablecimiento" else stringResource(R.string.settings_remote_shortcuts_reset),
                desc = if (confirmReset) "Tocá OK otra vez para restaurar los atajos predeterminados." else null,
                value = SettingValue.Action(if (confirmReset) "Confirmar" else "Restablecer"),
                onClick = {
                    if (!confirmReset) {
                        confirmReset = true
                    } else {
                        confirmReset = false
                        vm.resetRemoteShortcutBindings()
                    }
                },
                help = null,
            )
        }
    }

    when (dialog) {
        ChNavDialog.CAPTURE -> RemoteButtonCapturePopup(
            onCaptured = { keyCode, press ->
                pendingBinding = RemoteShortcutBinding(keyCode, press, RemoteShortcutAction.OPEN_HOME)
                dialog = ChNavDialog.ACTION
            },
            onDismiss = { dialog = ChNavDialog.NONE },
        )
        ChNavDialog.ACTION -> pendingBinding?.let { binding ->
            val activeActions = RemoteShortcutAction.entries.filterNot {
                it == RemoteShortcutAction.OPEN_DOWNLOADS ||
                    it == RemoteShortcutAction.OPEN_PROFILE_SWITCHER ||
                    it == RemoteShortcutAction.FOCUS_NOW_PLAYING ||
                    it == RemoteShortcutAction.EXPAND_NOW_PLAYING ||
                    it == RemoteShortcutAction.ENTER_MINI_PLAYER ||
                    it == RemoteShortcutAction.RECORD_OR_DOWNLOAD
            }
            val actionOptions = activeActions.map { it.name to remoteActionLabel(it) }
            PickerDialog(
                title = stringResource(R.string.settings_remote_shortcuts_choose_action),
                options = if (editingExisting) listOf(String() to stringResource(R.string.common_delete)) + actionOptions else actionOptions,
                selected = binding.action.name,
                searchable = false,
                leadingIcons = buildMap {
                    if (editingExisting) put(String(), DOneIcon.CLOSE)
                    activeActions.forEach { put(it.name, remoteActionIcon(it)) }
                },
                onSelect = { value ->
                    if (value.isEmpty()) vm.removeRemoteShortcutBinding(binding.keyCode, binding.press)
                    else vm.setRemoteShortcutBinding(binding.copy(action = RemoteShortcutAction.valueOf(value)))
                    pendingBinding = null
                    dialog = ChNavDialog.NONE
                },
                onDismiss = { pendingBinding = null; dialog = ChNavDialog.NONE },
            )
        }
        ChNavDialog.NONE -> Unit
    }
}

@Composable
private fun AccordionHeaderRow(
    icon: DOneIcon,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    StageSettingRow(
        icon = icon,
        title = title,
        desc = null,
        value = SettingValue.Custom {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summary,
                    style = stageText(17, 600),
                    color = if (expanded) stageAccent.accent else StageColors.Muted,
                    maxLines = 1,
                )
                DOneIcon(
                    icon = if (expanded) DOneIcon.CHEVRON_UP else DOneIcon.CHEVRON_DOWN,
                    tint = if (expanded) stageAccent.accent else StageColors.Muted,
                    modifier = Modifier.size(20.mpx),
                )
            }
        },
        onClick = onToggle,
        help = null,
    )
}

@Composable
private fun RemoteButtonCapturePopup(
    onCaptured: (Int, RemoteShortcutPress) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    var activeKey by remember { mutableIntStateOf(AndroidKeyEvent.KEYCODE_UNKNOWN) }
    var pressedAt by remember { mutableStateOf(0L) }
    BackHandler { onDismiss() }

    LaunchedEffect(focus) {
        withFrameNanos { }
        kotlinx.coroutines.delay(60)
        runCatching { focus.requestFocus() }
    }
    val captureKeyEvent: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { event ->
        val keyCode = event.nativeKeyEvent.keyCode
        if (RemoteShortcutBindings.isProtectedKey(keyCode)) {
            false
        } else {
            when (event.type) {
                KeyEventType.KeyDown -> {
                    if (activeKey == AndroidKeyEvent.KEYCODE_UNKNOWN) {
                        activeKey = keyCode
                        pressedAt = System.currentTimeMillis()
                    }
                    activeKey == keyCode
                }
                KeyEventType.KeyUp -> {
                    if (activeKey != keyCode) false
                    else {
                        val press = if (System.currentTimeMillis() - pressedAt >= CAPTURE_LONG_PRESS_MS) {
                            RemoteShortcutPress.LONG
                        } else RemoteShortcutPress.SHORT
                        activeKey = AndroidKeyEvent.KEYCODE_UNKNOWN
                        onCaptured(keyCode, press)
                        true
                    }
                }
                else -> activeKey == keyCode
            }
        }
    }
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.settings_remote_shortcuts_capture_title),
        body = stringResource(R.string.settings_remote_shortcuts_capture_description),
        width = 760.mpx,
        modifier = Modifier.onPreviewKeyEvent(captureKeyEvent),
        buttons = {
            app.done.dynamic.ui.stage.StageButton(
                stringResource(R.string.common_cancel),
                onClick = onDismiss,
                height = 56.mpx,
                textSize = 19,
                modifier = Modifier.focusRequester(focus),
            )
        },
    )
}

private const val CAPTURE_LONG_PRESS_MS = 600L
