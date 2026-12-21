package app.done.dynamic.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import app.done.dynamic.core.theme.AppFontFamily
import app.done.dynamic.core.theme.FontCustomization
import app.done.dynamic.core.theme.PopupFontScale
import app.done.dynamic.core.theme.UiFontScale
import app.done.dynamic.ui.components.OwnTVIcon

/**
 * Settings › Appearance › Text size: Plus Jakarta Sans is fixed as the sole typeface, so only
 * Text size, Popup text size, and Reset are shown.
 */
@Composable
fun FontSettingsScreen(
    current: FontCustomization,
    onSet: (FontCustomization) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<FontEdit?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    val percent: @Composable (Int) -> String = { stringResource(R.string.common_percent, it) }
    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_appearance)),
        title = "Tamaño del texto",
        count = pluralStringResource(R.plurals.settings_setting_count, 3, 3),
        onBack = onBack,
        modifier = modifier,
    ) {
        val sizeTitle = stringResource(R.string.settings_font_size)
        val sizeValue = SettingValue.Stepper(percent(current.sizePercent))
        val stepSize = { d: Int ->
            onSet(
                current.copy(
                    mainFamily = AppFontFamily.PLUS_JAKARTA_SANS,
                    popupFamily = AppFontFamily.PLUS_JAKARTA_SANS,
                    sizePercent = UiFontScale.clamp(current.sizePercent + d * UiFontScale.STEP),
                ),
            )
        }
        StageSettingRow(
            icon = OwnTVIcon.TEXT_SIZE,
            title = sizeTitle,
            desc = stringResource(R.string.settings_font_size_range, UiFontScale.MIN, UiFontScale.MAX),
            value = sizeValue,
            onClick = { editing = FontEdit.SIZE },
            onStep = stepSize,
            help = settingHelp(null, sizeTitle, stringResource(R.string.settings_font_size_range, UiFontScale.MIN, UiFontScale.MAX), sizeValue, pinnable = false),
            modifier = Modifier.focusRequester(first),
        )
        val popupTitle = stringResource(R.string.settings_popup_font_size)
        val popupValue = SettingValue.Stepper(percent(current.popupFontSizePercent))
        val stepPopup = { d: Int ->
            onSet(
                current.copy(
                    mainFamily = AppFontFamily.PLUS_JAKARTA_SANS,
                    popupFamily = AppFontFamily.PLUS_JAKARTA_SANS,
                    popupFontSizePercent = PopupFontScale.clamp(current.popupFontSizePercent + d * PopupFontScale.STEP),
                ),
            )
        }
        StageSettingRow(
            icon = OwnTVIcon.TEXT_SIZE,
            title = popupTitle,
            desc = stringResource(R.string.settings_popup_font_size_description),
            value = popupValue,
            onClick = { editing = FontEdit.POPUP },
            onStep = stepPopup,
            help = settingHelp(null, popupTitle, stringResource(R.string.settings_popup_font_size_description), popupValue, pinnable = false),
        )
        val reset = stringResource(R.string.common_reset)
        val resetDesc = "Restablece el tamaño de fuente principal y emergente al 100%."
        StageSettingRow(
            icon = OwnTVIcon.REFRESH,
            title = reset,
            desc = resetDesc,
            value = null,
            // Popup size has its own row in Appearance; Reset leaves it alone.
            onClick = { onSet(FontCustomization(popupSizePercent = current.popupSizePercent)) },
            help = SettingHelp(reset, resetDesc, hints = settingHints(null, pinnable = false)),
        )

        when (editing) {
            FontEdit.SIZE -> panelEditor({ editing = null }) {
                PanelStepper(
                    percent(current.sizePercent),
                    onStep = stepSize,
                    onReset = { onSet(current.copy(sizePercent = UiFontScale.DEFAULT)) },
                    onDone = { editing = null },
                )
            }
            FontEdit.POPUP -> panelEditor({ editing = null }) {
                PanelStepper(
                    percent(current.popupFontSizePercent),
                    onStep = stepPopup,
                    onReset = { onSet(current.copy(popupFontSizePercent = PopupFontScale.DEFAULT)) },
                    onDone = { editing = null },
                    preview = { PopupSizeSample(current.popupSizePercent) },
                )
            }
            null -> Unit
        }
    }
}

private enum class FontEdit { SIZE, POPUP }
