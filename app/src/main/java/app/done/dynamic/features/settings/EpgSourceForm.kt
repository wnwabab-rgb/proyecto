package app.done.dynamic.features.settings

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import app.done.dynamic.core.epg.EpgSource
import app.done.dynamic.core.settings.EpgRefresh
import app.done.dynamic.ui.components.DOneIcon

@Composable
internal fun EpgSourceForm(
    initial: EpgSource?,
    initialAutoRefresh: EpgRefresh,
    initialUseLogos: Boolean,
    loadPlaylistOptions: suspend () -> List<EpgSourcesViewModel.PlaylistEpg>,
    onSave: (name: String, url: String, userAgent: String?, autoRefresh: EpgRefresh, useLogos: Boolean) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { firstFocus.requestFocus() } }
    val scrollState = rememberScrollState()
    val submitFocus = remember { FocusRequester() }

    val parent = stringResource(R.string.settings_epg_sources_title)
    val fieldHelp = stringResource(R.string.settings_form_field_help)
    val submitLabel = stringResource(if (initial == null) R.string.settings_epg_sources_add_sync else R.string.settings_epg_sources_save_sync)
    val submitButton: @Composable () -> Unit = {
        if (url.isNotBlank()) {
            StageActionColumn(
                listOf(StageAction(DOneIcon.DOWNLOADS, submitLabel, { onSave(name, url, null, EpgRefresh.OFF, false) })),
                back = null,
                first = submitFocus,
            )
        }
    }
    val toSubmit = Modifier.focusProperties { right = submitFocus }
    val submitHint = if (url.isNotBlank()) "▶" to submitLabel else null

    StageFullPage(
        parents = listOf(parent),
        title = stringResource(if (initial == null) R.string.content_epg_add else R.string.settings_epg_sources_edit),
        count = "",
        onBack = onCancel,
        modifier = modifier,
        scroll = scrollState,
        rowsFocus = firstFocus,
        settingsRoot = false,
    ) {
        val nameLabel = stringResource(R.string.settings_epg_sources_name)
        StageFieldRow(
            DOneIcon.PENCIL, nameLabel, name, { name = it },
            help = SettingHelp(nameLabel, stringResource(R.string.settings_help_epg_name) + " " + fieldHelp, extra = submitButton),
            placeholder = stringResource(R.string.settings_epg_sources_name_hint), backLabel = parent, submitHint = submitHint, modifier = toSubmit,
        )
        val urlLabel = stringResource(R.string.settings_epg_sources_url)
        StageFieldRow(
            DOneIcon.PENCIL, urlLabel, url, { url = it },
            help = SettingHelp(urlLabel, fieldHelp, extra = submitButton),
            placeholder = stringResource(R.string.settings_epg_sources_url_hint), keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
            backLabel = parent, submitHint = submitHint, modifier = toSubmit,
        )
    }
}
