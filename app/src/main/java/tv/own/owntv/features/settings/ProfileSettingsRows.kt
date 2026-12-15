package tv.own.owntv.features.settings

import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import tv.own.owntv.core.database.entity.SourceEntity
import tv.own.owntv.core.model.SourceType
import tv.own.owntv.core.parser.XtreamClient
import tv.own.owntv.core.repository.SourceRepository
import tv.own.owntv.ui.stage.StageFocus
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.stageText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.R
import tv.own.owntv.core.database.entity.ProfileEntity
import tv.own.owntv.features.profiles.ProfileEditorDialog
import tv.own.owntv.features.profiles.ProfileGateSessionViewModel
import tv.own.owntv.features.profiles.ProfilesViewModel
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.components.longPressMenuGuard
import tv.own.owntv.ui.stage.StageTag
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent

private const val ADD_ROW = -1L

/** How many profiles Settings › Profile lists, for the page's count. */
@Composable
internal fun profileCount(): Int {
    val vm: ProfilesViewModel = koinViewModel()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    return profiles.size
}

/**
 * Settings › Profile: the profiles themselves, then Add a profile. OK edits a profile (the profile
 * editor), a held OK offers to delete it while more than one exists. The panel explains
 * profiles as a whole.
 */
@Composable
internal fun ProfileSettingsRows(onOpenBackup: (() -> Unit)? = null) {
    val vm: ProfilesViewModel = koinViewModel()
    val gateSession: ProfileGateSessionViewModel = koinViewModel()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val activeProfileId by vm.activeProfileId.collectAsStateWithLifecycle()
    val defaultProfileName = stringResource(R.string.profiles_default_name)
    var editing by remember { mutableStateOf<ProfileEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ProfileEntity?>(null) }
    // Editing or deleting a protected profile from another one asks one of its PINs first:
    // the profile and what opens once it is right.
    var pinFirst by remember { mutableStateOf<Pair<ProfileEntity, () -> Unit>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val guarded: (ProfileEntity, () -> Unit) -> Unit = { p, open ->
        scope.launch { if (vm.changeNeedsPin(p, activeProfileId)) pinFirst = p to open else open() }
    }
    // A closing editor or confirmation hands focus back to the row it came from (Add a profile, or the
    // profile — its neighbour when it was deleted).
    val rowFocus = remember { HashMap<Long, FocusRequester>() }
    val addFocus = remember { FocusRequester() }
    var returnTo by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(editing, creating, confirmDelete, pinFirst, profiles) {
        if (editing != null || creating || confirmDelete != null || pinFirst != null) return@LaunchedEffect
        val id = returnTo ?: return@LaunchedEffect
        withFrameNanos { }
        val target = rowFocus[id].takeIf { profiles.any { it.id == id } } ?: profiles.lastOrNull()?.let { rowFocus[it.id] } ?: addFocus
        if (id == ADD_ROW) runCatching { addFocus.requestFocus() } else runCatching { target.requestFocus() }
        returnTo = null
    }

    val help = SettingHelp(
        title = stringResource(R.string.profiles_title),
        text = stringResource(R.string.settings_help_profiles),
        hints = listOfNotNull(
            stringResource(R.string.common_ok) to stringResource(R.string.common_edit),
            // The only way to delete a profile, so it has to be shown; never for the last one.
            if (profiles.size > 1) stringResource(R.string.content_key_hold_ok) to stringResource(R.string.common_delete) else null,
            stringResource(R.string.common_back) to stringResource(R.string.common_nav_settings),
        ),
    )
    val sep = stringResource(R.string.content_epg_bits_separator)
    profiles.forEach { p ->
        val inUse = p.id == activeProfileId
        val line = listOfNotNull(
            if (inUse) stringResource(R.string.settings_profile_in_use) else null,
            if (p.isKids) stringResource(R.string.settings_profile_kids) else null,
            stringResource(if (p.pinHash != null) R.string.settings_profile_pin_lock else R.string.settings_profile_no_lock),
        ).joinToString(sep)
        val inUseTag = stringResource(R.string.settings_profile_in_use).uppercase()
        val kidsTag = stringResource(R.string.profiles_kids_tag).uppercase()
        val pinTag = stringResource(R.string.profiles_pin).uppercase()
        val accent = stageAccent.accent
        StageSettingRow(
            icon = OwnTVIcon.PERSON,
            title = p.name,
            desc = line,
            value = SettingValue.Custom {
                Row(horizontalArrangement = Arrangement.spacedBy(8.mpx), verticalAlignment = Alignment.CenterVertically) {
                    if (inUse) StageTag(inUseTag, tint = accent)
                    if (p.isKids) StageTag(kidsTag)
                    if (p.pinHash != null) StageTag(pinTag)
                    if (!inUse) OwnTVIcon(OwnTVIcon.CHEVRON, StageColors.Muted, Modifier.size(20.mpx))
                }
            },
            onClick = { returnTo = p.id; guarded(p) { editing = p } },
            onLongClick = if (profiles.size > 1) ({ returnTo = p.id; guarded(p) { confirmDelete = p } }) else null,
            help = help,
            modifier = Modifier.focusRequester(remember(p.id) { rowFocus.getOrPut(p.id) { FocusRequester() } }),
        )
    }
    StageSettingRow(
        icon = OwnTVIcon.SPARKLE,
        title = stringResource(R.string.settings_profile_add),
        desc = stringResource(R.string.settings_profile_add_line),
        value = null,
        onClick = { returnTo = ADD_ROW; creating = true },
        help = help,
        modifier = Modifier.focusRequester(addFocus),
    )
    if (onOpenBackup != null) {
        StageSettingRow(
            icon = OwnTVIcon.DOWNLOADS,
            title = stringResource(R.string.settings_backup_restore),
            desc = "Exportar o restaurar perfiles, fuentes y configuración",
            value = SettingValue.Opens(stringResource(R.string.settings_backup_remote)),
            onClick = onOpenBackup,
        )
    }
    XtreamAccountDetailsSection(activeProfileId = activeProfileId)

    if (creating) {
        ProfileEditorDialog(
            initial = null,
            onConfirm = { name, avatarId, isKids, pin, picture -> vm.create(name, avatarId, isKids, pin, defaultProfileName, picture); creating = false },
            onDismiss = { creating = false },
            // Names must stay unique (backup restore matches profiles by name).
            takenNames = profiles.map { it.name.trim().lowercase() }.toSet(),
        )
    }
    editing?.let { p ->
        ProfileEditorDialog(
            initial = p,
            onConfirm = { name, avatarId, isKids, pin, _ -> vm.edit(p, name, avatarId, isKids, pin); editing = null },
            onDismiss = { editing = null },
            takenNames = profiles.filter { it.id != p.id }.map { it.name.trim().lowercase() }.toSet(),
            // From the live list, not [p]: [p] is the row as it was when the dialog opened, and a
            // picture chosen here applies at once.
            customPath = profiles.firstOrNull { it.id == p.id }?.avatarPath.orEmpty(),
            onPickPicture = { file -> vm.setPicture(p.id, file) },
            onClearPicture = { vm.clearPicture(p.id) },
        )
    }
    pinFirst?.let { (p, open) ->
        tv.own.owntv.features.profiles.ProtectedProfilePinDialog(
            profileName = p.name,
            body = stringResource(R.string.profiles_protected_edit),
            verify = { pin -> vm.verifyProtected(p, pin) },
            onUnlocked = { pinFirst = null; open() },
            onDismiss = { pinFirst = null },
        )
    }
    confirmDelete?.let { p ->
        ConfirmDialog(
            title = stringResource(R.string.profiles_delete_title, p.name),
            message = stringResource(R.string.profiles_delete_message),
            onConfirm = {
                // Only an active-profile deletion changes the identity this Activity authenticated.
                gateSession.invalidateIfDeletingActiveProfile(p.id, activeProfileId)
                vm.delete(p)
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null },
            // Opened by a held OK: without the guard its repeats press Cancel, so the confirmation
            // closed the moment it appeared and a profile could never be deleted.
            modifier = Modifier.longPressMenuGuard(),
        )
    }
}

/**
 * Live Xtream Codes account summary inside Settings › Profile: shows active connections,
 * max simultaneous connections, expiry date (with remaining days) and account status.
 * Pressing OK on the card refreshes live status directly from the Xtream panel.
 */
@Composable
private fun XtreamAccountDetailsSection(activeProfileId: Long) {
    if (activeProfileId < 0L) return
    val sourceRepo: SourceRepository = koinInject()
    val xtreamClient: XtreamClient = koinInject()
    val sources by remember(activeProfileId) { sourceRepo.observeSources(activeProfileId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    if (sources.isEmpty()) return

    val xtreamSources = remember(sources) { sources.filter { it.type == SourceType.XTREAM } }
    StageSettingsHeading(
        text = "Detalle de cuenta",
        count = if (xtreamSources.isNotEmpty()) xtreamSources.size else sources.size,
    )

    if (xtreamSources.isEmpty()) {
        val summaryNames = sources.joinToString(" · ") { it.name }
        StageSettingRow(
            icon = OwnTVIcon.PLAYLIST,
            title = if (sources.size == 1) sources.first().name else "Listas activas (${sources.size})",
            desc = "$summaryNames · Lista M3U / Portal (sin datos de suscripción Xtream)",
            value = null,
            onClick = {},
        )
        return
    }

    xtreamSources.forEach { source ->
        XtreamAccountCard(source = source, xtreamClient = xtreamClient)
    }
}

@Composable
private fun XtreamAccountCard(
    source: SourceEntity,
    xtreamClient: XtreamClient,
) {
    val accent = stageAccent.accent
    var refreshTick by remember(source.id) { mutableIntStateOf(0) }
    var loading by remember(source.id) { mutableStateOf(true) }
    var details by remember(source.id) { mutableStateOf<XtreamClient.XtAccountDetails?>(null) }
    var failed by remember(source.id) { mutableStateOf(false) }

    LaunchedEffect(source.id, source.url, source.username, source.password, refreshTick) {
        loading = true
        failed = false
        val fetched = withContext(Dispatchers.IO) {
            runCatching { xtreamClient.fetchAccountDetails(source) }.getOrNull()
        }
        details = fetched
        failed = fetched == null
        loading = false
    }

    val activeConText = when {
        loading && details == null -> "…"
        details != null && details!!.activeConnections >= 0 -> details!!.activeConnections.toString()
        else -> "—"
    }
    val maxConVal = details?.maxConnections?.takeIf { it > 0 } ?: source.maxConnections.takeIf { it > 0 } ?: 0
    val maxConText = when {
        loading && details == null && maxConVal == 0 -> "…"
        maxConVal > 0 -> maxConVal.toString()
        details != null -> "Ilimitadas"
        else -> "—"
    }
    val expiryInfo = remember(details?.expiryMs) { formatXtreamExpiry(details?.expiryMs) }
    val expiryText = when {
        loading && details == null -> "Consultando…"
        failed -> "Sin conexión"
        else -> expiryInfo.label
    }

    val statusLabel: String
    val statusColor: Color
    when {
        loading && details == null -> {
            statusLabel = "CONSULTANDO"
            statusColor = StageColors.Muted
        }
        failed -> {
            statusLabel = "SIN RESPUESTA"
            statusColor = StageColors.Warn
        }
        details?.authOk == false || expiryInfo.expired ||
            details?.status.orEmpty().contains("expir", ignoreCase = true) ||
            details?.status.orEmpty().contains("ban", ignoreCase = true) ||
            details?.status.orEmpty().contains("disab", ignoreCase = true) -> {
            statusLabel = if (expiryInfo.expired) "VENCIDA" else (details?.status?.uppercase(Locale.getDefault()) ?: "INACTIVA")
            statusColor = StageColors.Danger
        }
        details?.trial == true -> {
            statusLabel = "PRUEBA"
            statusColor = StageColors.Warn
        }
        else -> {
            statusLabel = "ACTIVA"
            statusColor = StageColors.Ok
        }
    }

    val cleanHost = remember(source.url) {
        source.url.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
    }
    val shape = RoundedCornerShape(22.mpx)
    val help = SettingHelp(
        title = "Detalle de cuenta Xtream",
        text = "Muestra conexiones activas, límite simultáneo y fecha de vencimiento de tu cuenta Xtream Codes. Presioná OK para actualizar el estado en vivo.",
        hints = listOf(
            stringResource(R.string.common_ok) to "Actualizar estado",
            stringResource(R.string.common_back) to stringResource(R.string.common_nav_settings),
        ),
    )

    StageSurface(
        onClick = { refreshTick++ },
        radius = 22.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier
            .background(StageColors.Ink.copy(alpha = 0.045f), shape)
            .border(1.mpx, StageColors.Ink.copy(alpha = 0.10f), shape),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.mpx),
    ) { focused ->
        val titleColor = if (focused) StageColors.FxText else StageColors.Text
        val subColor = if (focused) StageColors.FxText.copy(alpha = 0.80f) else StageColors.Muted
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.mpx, vertical = 20.mpx),
            verticalArrangement = Arrangement.spacedBy(16.mpx),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.mpx)
                        .background(accent.copy(alpha = 0.16f), RoundedCornerShape(12.mpx)),
                    contentAlignment = Alignment.Center,
                ) {
                    OwnTVIcon(OwnTVIcon.PLAYLIST, accent, Modifier.size(22.mpx))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = source.name,
                        style = stageText(22, 800),
                        color = titleColor,
                        maxLines = 1,
                    )
                    Text(
                        text = listOfNotNull(
                            source.username?.takeIf { it.isNotBlank() }?.let { "Usuario: $it" },
                            cleanHost.takeIf { it.isNotBlank() },
                        ).joinToString("  ·  "),
                        style = stageText(15.5f, 500),
                        color = subColor,
                        maxLines = 1,
                    )
                }
                StageTag(statusLabel, tint = statusColor)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.mpx),
            ) {
                AccountMetricPill(
                    label = "Conexiones activas",
                    value = activeConText,
                    valueColor = if (details != null && details!!.activeConnections > 0) accent else StageColors.Text,
                    modifier = Modifier.weight(1f),
                )
                AccountMetricPill(
                    label = "Máximo permitido",
                    value = maxConText,
                    valueColor = StageColors.Text,
                    modifier = Modifier.weight(1f),
                )
                AccountMetricPill(
                    label = "Caducidad",
                    value = expiryText,
                    valueColor = when {
                        expiryInfo.expired -> StageColors.Danger
                        expiryInfo.expiringSoon -> StageColors.Warn
                        else -> StageColors.Text
                    },
                    modifier = Modifier.weight(1.35f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (loading) "Actualizando estado de la cuenta…" else "OK para actualizar estado en vivo",
                    style = stageText(14, 600),
                    color = if (focused) accent else StageColors.Muted,
                    maxLines = 1,
                )
                OwnTVIcon(OwnTVIcon.REFRESH, if (focused) accent else StageColors.Muted, Modifier.size(18.mpx))
            }
        }
    }
}

@Composable
private fun AccountMetricPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.mpx)
    Column(
        modifier = modifier
            .background(StageColors.Ink.copy(alpha = 0.055f), shape)
            .border(1.mpx, StageColors.Ink.copy(alpha = 0.08f), shape)
            .padding(horizontal = 16.mpx, vertical = 12.mpx),
        verticalArrangement = Arrangement.spacedBy(4.mpx),
    ) {
        Text(
            text = label,
            style = stageText(13.5f, 600),
            color = StageColors.Muted,
            maxLines = 1,
        )
        Text(
            text = value,
            style = stageText(20, 800),
            color = valueColor,
            maxLines = 1,
        )
    }
}

private data class XtreamExpiryDisplay(
    val label: String,
    val expired: Boolean = false,
    val expiringSoon: Boolean = false,
)

private fun formatXtreamExpiry(expiryMs: Long?): XtreamExpiryDisplay {
    if (expiryMs == null || expiryMs <= 0L) return XtreamExpiryDisplay("Sin vencimiento")
    val formatted = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(expiryMs))
    val diffMs = expiryMs - System.currentTimeMillis()
    if (diffMs <= 0L) return XtreamExpiryDisplay("$formatted · Vencida", expired = true)
    val days = ceil(diffMs / 86_400_000.0).toLong().coerceAtLeast(1L)
    val suffix = if (days == 1L) "1 día" else "$days días"
    return XtreamExpiryDisplay(
        label = "$formatted ($suffix)",
        expired = false,
        expiringSoon = days <= 7L,
    )
}
