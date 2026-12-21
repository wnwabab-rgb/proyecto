package app.done.dynamic.features.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import app.done.dynamic.R
import app.done.dynamic.core.database.entity.ProfileEntity
import app.done.dynamic.core.database.entity.SourceEntity
import app.done.dynamic.core.model.SourceType
import app.done.dynamic.core.parser.XtreamAccountCache
import app.done.dynamic.core.parser.XtreamClient
import app.done.dynamic.core.profile.ProfileManager
import app.done.dynamic.core.repository.SourceRepository
import app.done.dynamic.features.profiles.ProfileEditorDialog
import app.done.dynamic.features.profiles.ProfileGateSessionViewModel
import app.done.dynamic.features.profiles.ProfilesViewModel
import app.done.dynamic.ui.components.OwnTVAvatar
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.components.longPressMenuGuard
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StagePopup
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.stage.StageTag
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private const val ADD_ROW = -1L

/** How many profiles Settings › Profile lists, for the page's count. */
@Composable
internal fun profileCount(): Int {
    val vm: ProfilesViewModel = koinViewModel()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    return profiles.size
}

/**
 * Settings › Profile: lists each profile (OK opens Profile Detail with its Xtream account summary
 * and edit/delete actions), an opt-in Kids profile switch using the current playlist, Add a profile,
 * and Backup & Restore.
 */
@Composable
internal fun ProfileSettingsRows(onOpenBackup: (() -> Unit)? = null) {
    val vm: ProfilesViewModel = koinViewModel()
    val gateSession: ProfileGateSessionViewModel = koinViewModel()
    val profileManager: ProfileManager = koinInject()
    val sourceRepo: SourceRepository = koinInject()
    val xtreamClient: XtreamClient = koinInject()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val activeProfileId by vm.activeProfileId.collectAsStateWithLifecycle()
    val defaultProfileName = stringResource(R.string.profiles_default_name)

    var inspecting by remember { mutableStateOf<ProfileEntity?>(null) }
    var editing by remember { mutableStateOf<ProfileEntity?>(null) }
    var choosingAddMode by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ProfileEntity?>(null) }
    var kidsBusy by remember { mutableStateOf(false) }
    var pinFirst by remember { mutableStateOf<Pair<ProfileEntity, () -> Unit>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val guarded: (ProfileEntity, () -> Unit) -> Unit = { p, open ->
        scope.launch { if (vm.changeNeedsPin(p, activeProfileId)) pinFirst = p to open else open() }
    }

    val rowFocus = remember { HashMap<Long, FocusRequester>() }
    val addFocus = remember { FocusRequester() }
    var returnTo by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(inspecting, editing, choosingAddMode, creating, confirmDelete, pinFirst, profiles) {
        if (inspecting != null || editing != null || choosingAddMode || creating || confirmDelete != null || pinFirst != null) return@LaunchedEffect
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
            stringResource(R.string.common_ok) to "Ver detalle y editar",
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
                    OwnTVIcon(OwnTVIcon.CHEVRON, StageColors.Muted, Modifier.size(20.mpx))
                }
            },
            onClick = { returnTo = p.id; guarded(p) { inspecting = p } },
            onLongClick = if (profiles.size > 1) ({ returnTo = p.id; guarded(p) { confirmDelete = p } }) else null,
            help = help,
            modifier = Modifier.focusRequester(remember(p.id) { rowFocus.getOrPut(p.id) { FocusRequester() } }),
        )
    }

    // Opt-in switch to activate/deactivate the Kids profile using the user's active playlist (never auto-duplicated).
    val hasKidsProfile = remember(profiles) { profiles.any { it.isKids } }
    val hasAdultProfile = remember(profiles) { profiles.any { !it.isKids } }
    StageSettingRow(
        icon = OwnTVIcon.STAR,
        title = "Perfil Kids (Infantil)",
        desc = if (hasKidsProfile) {
            "Activo con tu lista actual · Oculta contenido adulto, deportes, radio y TV sin canales infantiles"
        } else {
            "Activar un perfil infantil seguro usando tu lista actual"
        },
        value = SettingValue.Switch(hasKidsProfile),
        enabled = !kidsBusy && (!hasKidsProfile || hasAdultProfile),
        onClick = {
            if (kidsBusy) return@StageSettingRow
            scope.launch {
                kidsBusy = true
                try {
                    val enable = !hasKidsProfile
                    if (!enable) {
                        val activeIsKids = profiles.firstOrNull { it.id == activeProfileId }?.isKids == true
                        if (activeIsKids) {
                            val fallback = profiles.firstOrNull { !it.isKids }
                            if (fallback != null) {
                                profileManager.switchTo(fallback.id)
                                gateSession.authenticateProfile(fallback.id)
                            }
                        }
                    }
                    profileManager.setKidsProfileEnabled(enable, activeProfileId)
                } finally {
                    kidsBusy = false
                }
            }
        },
        help = SettingHelp(
            title = "Perfil Kids (Infantil)",
            text = "Creá o quitá el perfil infantil cuando quieras. Comparte tu lista actual aplicando filtros estrictos para chicos y ocultando automáticamente Deportes, Radio y TV si la lista no tiene categorías infantiles.",
            hints = listOf(
                stringResource(R.string.common_ok) to if (hasKidsProfile) "Desactivar" else "Activar",
                stringResource(R.string.common_back) to stringResource(R.string.common_nav_settings),
            ),
        ),
    )

    StageSettingRow(
        icon = OwnTVIcon.SPARKLE,
        title = stringResource(R.string.settings_profile_add),
        desc = "Elegí si comparte tu lista actual o carga una nueva desde el remoto",
        value = null,
        onClick = { returnTo = ADD_ROW; choosingAddMode = true },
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

    // Profile Detail Popup (with Xtream Account Details INSIDE the profile!)
    inspecting?.let { raw ->
        val liveProfile = profiles.firstOrNull { it.id == raw.id } ?: raw
        ProfileDetailPopup(
            profile = liveProfile,
            inUse = liveProfile.id == activeProfileId,
            canDelete = profiles.size > 1,
            sourceRepo = sourceRepo,
            xtreamClient = xtreamClient,
            onEdit = {
                inspecting = null
                editing = liveProfile
            },
            onDelete = {
                inspecting = null
                confirmDelete = liveProfile
            },
            onDismiss = { inspecting = null },
        )
    }

    if (choosingAddMode) {
        val sameListFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { sameListFocus.requestFocus() }
        }
        StagePopup(
            onDismiss = { choosingAddMode = false },
            title = "Agregar perfil",
            eyebrow = "NUEVO PERFIL",
            body = "¿Querés usar tu lista actual o cargar una lista nueva desde tu celular o PC?",
            width = 760.mpx,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.mpx)) {
                StageSettingRow(
                    icon = OwnTVIcon.PLAYLIST,
                    title = "Usar la misma lista",
                    desc = "Crea el perfil al instante compartiendo tus listas actuales",
                    value = null,
                    onClick = {
                        choosingAddMode = false
                        creating = true
                    },
                    modifier = Modifier.focusRequester(sameListFocus),
                )
                StageSettingRow(
                    icon = OwnTVIcon.PHONE,
                    title = "Agregar una lista nueva (desde el remoto)",
                    desc = "Abrí el QR para elegir nombre, avatar y cargar la nueva lista",
                    value = null,
                    onClick = {
                        choosingAddMode = false
                        gateSession.startAddingProfileWithNewList()
                    },
                )
            }
        }
    }
    if (creating) {
        ProfileEditorDialog(
            initial = null,
            onConfirm = { name, avatarId, isKids, pin, picture -> vm.create(name, avatarId, isKids, pin, defaultProfileName, picture); creating = false },
            onDismiss = { creating = false },
            takenNames = profiles.map { it.name.trim().lowercase() }.toSet(),
        )
    }
    editing?.let { p ->
        ProfileEditorDialog(
            initial = p,
            onConfirm = { name, avatarId, isKids, pin, _ -> vm.edit(p, name, avatarId, isKids, pin); editing = null },
            onDismiss = { editing = null },
            takenNames = profiles.filter { it.id != p.id }.map { it.name.trim().lowercase() }.toSet(),
            customPath = profiles.firstOrNull { it.id == p.id }?.avatarPath.orEmpty(),
            onPickPicture = { file -> vm.setPicture(p.id, file) },
            onClearPicture = { vm.clearPicture(p.id) },
        )
    }
    pinFirst?.let { (p, open) ->
        app.done.dynamic.features.profiles.ProtectedProfilePinDialog(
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
                gateSession.invalidateIfDeletingActiveProfile(p.id, activeProfileId)
                vm.delete(p)
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null },
            modifier = Modifier.longPressMenuGuard(),
        )
    }
}

/**
 * Profile detail popup: shows profile identity + its linked Xtream Codes account details (reading
 * immediately from [XtreamAccountCache] and supporting live refresh) + Edit / Delete / Close actions.
 */
@Composable
private fun ProfileDetailPopup(
    profile: ProfileEntity,
    inUse: Boolean,
    canDelete: Boolean,
    sourceRepo: SourceRepository,
    xtreamClient: XtreamClient,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = stageAccent.accent
    val sources by remember(profile.id) { sourceRepo.observeSources(profile.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val xtreamSources = remember(sources) { sources.filter { it.type == SourceType.XTREAM } }
    val editFocus = remember { FocusRequester() }

    LaunchedEffect(profile.id) {
        withFrameNanos { }
        runCatching { editFocus.requestFocus() }
    }

    StagePopup(
        onDismiss = onDismiss,
        title = null,
        eyebrow = "DETALLE DEL PERFIL",
        width = 860.mpx,
        buttons = {
            if (canDelete) {
                StageButton(
                    text = stringResource(R.string.common_delete),
                    icon = OwnTVIcon.TRASH,
                    onClick = onDelete,
                    height = 52.mpx,
                    textSize = 18,
                )
            }
            StageButton(
                text = "Cerrar",
                onClick = onDismiss,
                height = 52.mpx,
                textSize = 18,
            )
            StageButton(
                text = "Editar perfil",
                icon = OwnTVIcon.PENCIL,
                onClick = onEdit,
                height = 52.mpx,
                textSize = 18,
                tinted = true,
                modifier = Modifier.focusRequester(editFocus),
            )
        },
    ) {
        // Profile identity header
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.mpx),
            horizontalArrangement = Arrangement.spacedBy(18.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OwnTVAvatar(
                avatarId = profile.avatarId,
                imagePath = profile.avatarPath.orEmpty(),
                modifier = Modifier.size(64.mpx),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.mpx)) {
                Text(
                    text = profile.name,
                    style = stageText(32, 800),
                    color = StageColors.Text,
                    maxLines = 1,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.mpx), verticalAlignment = Alignment.CenterVertically) {
                    if (inUse) StageTag(stringResource(R.string.settings_profile_in_use).uppercase(), tint = accent)
                    if (profile.isKids) StageTag(stringResource(R.string.profiles_kids_tag).uppercase())
                    if (profile.pinHash != null) StageTag(stringResource(R.string.profiles_pin).uppercase())
                }
            }
        }

        // Account details inside the profile
        if (xtreamSources.isNotEmpty()) {
            Text(
                text = "DETALLE DE CUENTA XTREAM",
                style = stageText(13, 800),
                color = StageColors.Dim,
                modifier = Modifier.padding(bottom = 8.mpx),
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.mpx)) {
                xtreamSources.forEach { source ->
                    XtreamAccountCard(source = source, xtreamClient = xtreamClient)
                }
            }
        } else if (sources.isNotEmpty()) {
            val shape = RoundedCornerShape(18.mpx)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StageColors.Ink.copy(alpha = 0.045f), shape)
                    .border(1.mpx, StageColors.Ink.copy(alpha = 0.10f), shape)
                    .padding(horizontal = 20.mpx, vertical = 16.mpx),
                horizontalArrangement = Arrangement.spacedBy(14.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OwnTVIcon(OwnTVIcon.PLAYLIST, accent, Modifier.size(22.mpx))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (sources.size == 1) sources.first().name else "Listas vinculadas (${sources.size})",
                        style = stageText(19, 700),
                        color = StageColors.Text,
                        maxLines = 1,
                    )
                    Text(
                        text = sources.joinToString(" · ") { it.name } + " · Lista M3U / Portal",
                        style = stageText(15, 500),
                        color = StageColors.Muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun XtreamAccountCard(
    source: SourceEntity,
    xtreamClient: XtreamClient,
) {
    val accent = stageAccent.accent
    val cacheVersion by XtreamAccountCache.version.collectAsStateWithLifecycle()
    val cached = remember(source.id, cacheVersion) { XtreamAccountCache.get(source.id) }

    var refreshTick by remember(source.id) { mutableIntStateOf(0) }
    var loading by remember(source.id) { mutableStateOf(false) }
    var liveDetails by remember(source.id) { mutableStateOf<XtreamClient.XtAccountDetails?>(null) }
    var liveFailed by remember(source.id) { mutableStateOf(false) }

    LaunchedEffect(source.id, source.url, source.username, source.password, refreshTick) {
        loading = true
        liveFailed = false
        val fetched = withContext(Dispatchers.IO) {
            runCatching { xtreamClient.fetchAccountDetails(source) }.getOrNull()
        }
        if (fetched != null) {
            liveDetails = fetched
        } else {
            liveFailed = true
        }
        loading = false
    }

    // Prefer fresh live response, falling back immediately to persistent XtreamAccountCache + SourceEntity!
    val effExpiryMs = liveDetails?.expiryMs ?: cached?.expiryMs
    val effActiveCon = liveDetails?.activeConnections?.takeIf { it >= 0 }
        ?: cached?.activeConnections?.takeIf { it >= 0 }
        ?: -1
    val effMaxCon = liveDetails?.maxConnections?.takeIf { it > 0 }
        ?: cached?.maxConnections?.takeIf { it > 0 }
        ?: source.maxConnections.takeIf { it > 0 }
        ?: 0
    val effStatus = liveDetails?.status ?: cached?.status
    val effAuthOk = liveDetails?.authOk ?: cached?.authOk ?: true
    val effTrial = liveDetails?.trial ?: cached?.trial ?: false
    val hasAnyData = liveDetails != null || cached != null

    val activeConText = when {
        effActiveCon >= 0 -> effActiveCon.toString()
        loading && !hasAnyData -> "…"
        else -> "—"
    }
    val maxConText = when {
        effMaxCon > 0 -> effMaxCon.toString()
        hasAnyData -> "Ilimitadas"
        loading -> "…"
        else -> "—"
    }
    val expiryInfo = remember(effExpiryMs) { formatXtreamExpiry(effExpiryMs) }
    val expiryText = when {
        hasAnyData -> expiryInfo.label
        loading -> "Consultando…"
        liveFailed -> "Sin respuesta"
        else -> "Sin datos"
    }

    val statusLabel: String
    val statusColor: Color
    when {
        !hasAnyData && loading -> {
            statusLabel = "CONSULTANDO"
            statusColor = StageColors.Muted
        }
        !hasAnyData && liveFailed -> {
            statusLabel = "SIN RESPUESTA"
            statusColor = StageColors.Warn
        }
        !effAuthOk || expiryInfo.expired ||
            effStatus.orEmpty().contains("expir", ignoreCase = true) ||
            effStatus.orEmpty().contains("ban", ignoreCase = true) ||
            effStatus.orEmpty().contains("disab", ignoreCase = true) -> {
            statusLabel = if (expiryInfo.expired) "VENCIDA" else (effStatus?.uppercase(Locale.getDefault()) ?: "INACTIVA")
            statusColor = StageColors.Danger
        }
        effTrial -> {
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
    val shape = RoundedCornerShape(20.mpx)

    StageSurface(
        onClick = { refreshTick++ },
        radius = 20.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier
            .background(StageColors.Ink.copy(alpha = 0.045f), shape)
            .border(1.mpx, StageColors.Ink.copy(alpha = 0.10f), shape),
        modifier = Modifier.fillMaxWidth(),
    ) { focused ->
        val titleColor = if (focused) StageColors.FxText else StageColors.Text
        val subColor = if (focused) StageColors.FxText.copy(alpha = 0.80f) else StageColors.Muted
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.mpx, vertical = 18.mpx),
            verticalArrangement = Arrangement.spacedBy(14.mpx),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.mpx),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.mpx)
                        .background(accent.copy(alpha = 0.16f), RoundedCornerShape(12.mpx)),
                    contentAlignment = Alignment.Center,
                ) {
                    OwnTVIcon(OwnTVIcon.PLAYLIST, accent, Modifier.size(22.mpx))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = source.name,
                        style = stageText(21, 800),
                        color = titleColor,
                        maxLines = 1,
                    )
                    Text(
                        text = listOfNotNull(
                            source.username?.takeIf { it.isNotBlank() }?.let { "Usuario: $it" },
                            cleanHost.takeIf { it.isNotBlank() },
                        ).joinToString("  ·  "),
                        style = stageText(15, 500),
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
                    valueColor = if (effActiveCon > 0) accent else StageColors.Text,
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
                    text = when {
                        loading -> "Actualizando estado en vivo…"
                        liveFailed && cached != null -> "Mostrando datos guardados · OK para reintentar"
                        else -> "OK para actualizar estado en vivo"
                    },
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
            .padding(horizontal = 14.mpx, vertical = 10.mpx),
        verticalArrangement = Arrangement.spacedBy(4.mpx),
    ) {
        Text(
            text = label,
            style = stageText(13, 600),
            color = StageColors.Muted,
            maxLines = 1,
        )
        Text(
            text = value,
            style = stageText(19, 800),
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
