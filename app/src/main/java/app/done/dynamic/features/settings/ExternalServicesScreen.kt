package app.done.dynamic.features.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.core.metadata.MetadataMode
import app.done.dynamic.core.subtitles.OpenSubtitlesAccountManager
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.components.DOneSpinner
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Servicios externos (TMDB y OpenSubtitles):
 * - 100% texto plano sobre negro puro en acordeon (sin logos drawables ni popups flotantes).
 * - Aclara expresamente que son servicios externos de terceros independientes de D ONE.
 * - Muestra aviso de sesion vencida de OpenSubtitles aqui (nunca dentro del reproductor).
 */
@Composable
fun ExternalServicesScreen(
    settingsVm: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val osVm: OpenSubtitlesViewModel = koinViewModel()
    val osAccounts: OpenSubtitlesAccountManager = koinInject()
    val settingsRepo: app.done.dynamic.core.settings.SettingsRepository = koinInject()
    val osState by osVm.state.collectAsStateWithLifecycle()
    val osError by osVm.error.collectAsStateWithLifecycle()
    val expiredProfiles by osAccounts.expiredProfiles.collectAsStateWithLifecycle()
    val activeProfileId by settingsRepo.activeProfileId.collectAsStateWithLifecycle(initialValue = -1L)
    val tmdbKey by settingsVm.tmdbApiKey.collectAsStateWithLifecycle()

    LaunchedEffect(activeProfileId) {
        if (activeProfileId >= 0L) osAccounts.isExpired(activeProfileId)
    }
    val osSessionExpired = activeProfileId >= 0L &&
        osState is OpenSubtitlesViewModel.UiState.SignedOut &&
        activeProfileId in expiredProfiles

    var expandedService by remember { mutableStateOf<String?>(null) }
    val firstFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(50)
        runCatching { firstFocus.requestFocus() }
    }

    BackHandler {
        if (expandedService != null) expandedService = null else onBack()
    }

    val accent = stageAccent.accent
    val signedIn = osState as? OpenSubtitlesViewModel.UiState.SignedIn
    val osBusy = osState is OpenSubtitlesViewModel.UiState.Busy

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 64.mpx)
            .focusGroup(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.mpx, bottom = 10.mpx)
                .height(56.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Servicios externos",
                style = stageText(30, 800),
                color = StageColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "TMDB y OpenSubtitles son servicios externos de terceros independientes de D ONE. Su uso es opcional y requiere credenciales propias o incluidas en tu lista M3U.",
            style = stageText(16, 400),
            color = StageColors.Muted,
            modifier = Modifier.padding(bottom = 20.mpx),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scroll)
                .padding(bottom = 40.mpx),
            verticalArrangement = Arrangement.spacedBy(0.mpx),
        ) {
            // --- 1. OpenSubtitles ---
            val osStatusText = when {
                osBusy -> "Conectando…"
                signedIn != null -> "Conectado · ${signedIn.session.username}"
                osSessionExpired -> "Sesión vencida"
                else -> "Sin configurar"
            }
            val osStatusColor = when {
                signedIn != null -> accent
                osSessionExpired -> StageColors.Danger
                else -> StageColors.Dim
            }
            val osDesc = when {
                signedIn != null -> {
                    val rem = signedIn.session.remainingDownloads
                    if (rem != null) "Descargas disponibles hoy: $rem · archivos temporales al salir del video."
                    else "Subtítulos temporales en reproducción · se borran al salir."
                }
                osSessionExpired -> "Tu sesión venció en el servidor. Volvé a iniciar sesión para mostrarlo en el reproductor."
                else -> "Buscador temporal de subtítulos en VODs (visible en el reproductor solo al iniciar sesión)."
            }
            ExternalServiceRow(
                icon = DOneIcon.SUBTITLE,
                title = "OpenSubtitles",
                desc = osDesc,
                statusText = osStatusText,
                statusColor = osStatusColor,
                expanded = expandedService == "opensubtitles",
                modifier = Modifier.focusRequester(firstFocus),
                onClick = {
                    osVm.dismissError()
                    expandedService = if (expandedService == "opensubtitles") null else "opensubtitles"
                },
            )
            if (expandedService == "opensubtitles") {
                OpenSubtitlesInlinePanel(
                    osState = osState,
                    osError = osError,
                    sessionExpired = osSessionExpired,
                    onSignIn = { u, p -> osVm.signIn(u, p, staySignedIn = true) },
                    onSignOut = { osVm.signOut() },
                    onDismissError = { osVm.dismissError() },
                )
            }

            // --- 2. TMDB ---
            val hasTmdb = tmdbKey.isNotBlank()
            ExternalServiceRow(
                icon = DOneIcon.MOVIES,
                title = "TMDB",
                desc = if (hasTmdb) "Clave API activa (manual o autorrellenada desde tu lista M3U)." else "Sinopsis, puntajes y elenco de películas y series (clave API propia o en lista M3U).",
                statusText = if (hasTmdb) "Activa" else "Sin configurar",
                statusColor = if (hasTmdb) accent else StageColors.Dim,
                expanded = expandedService == "tmdb",
                onClick = {
                    expandedService = if (expandedService == "tmdb") null else "tmdb"
                },
            )
            if (expandedService == "tmdb") {
                TmdbInlinePanel(
                    storedKey = tmdbKey,
                    onSave = { key ->
                        val clean = key.trim()
                        settingsVm.setTmdbApiKey(clean)
                        settingsVm.setMetadataMode(if (clean.isNotEmpty()) MetadataMode.PROVIDER_PLUS_TMDB else MetadataMode.PROVIDER)
                        expandedService = null
                    },
                    onRemove = {
                        settingsVm.setTmdbApiKey("")
                        settingsVm.setMetadataMode(MetadataMode.PROVIDER)
                        expandedService = null
                    },
                    onCancel = { expandedService = null },
                )
            }
        }
    }
}

@Composable
private fun ExternalServiceRow(
    icon: DOneIcon,
    title: String,
    desc: String,
    statusText: String,
    statusColor: Color,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = stageAccent.accent
    StageSurface(
        onClick = onClick,
        radius = 12.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        modifier = modifier.fillMaxWidth().height(84.mpx),
    ) { focused ->
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.mpx),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.mpx),
        ) {
            DOneIcon(icon, if (focused) Color.White else accent, Modifier.size(25.mpx))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.mpx)) {
                Text(
                    text = title,
                    style = stageText(21, 800),
                    color = if (focused) Color.White else StageColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = desc,
                    style = stageText(15, 400),
                    color = if (focused) Color.White.copy(alpha = 0.78f) else StageColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = statusText,
                style = stageText(16, 700),
                color = if (focused) Color.White else statusColor,
                maxLines = 1,
            )
            DOneIcon(
                if (expanded) DOneIcon.CHEVRON_DOWN else DOneIcon.CHEVRON,
                if (focused || expanded) accent else StageColors.Dim,
                Modifier.size(18.mpx),
            )
        }
        if (!focused) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.mpx)
                    .height(1.mpx)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
    }
}

@Composable
private fun OpenSubtitlesInlinePanel(
    osState: OpenSubtitlesViewModel.UiState,
    osError: OpenSubtitlesViewModel.Error?,
    sessionExpired: Boolean,
    onSignIn: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onDismissError: () -> Unit,
) {
    val accent = stageAccent.accent
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val firstField = remember { FocusRequester() }
    LaunchedEffect(osState is OpenSubtitlesViewModel.UiState.SignedIn) {
        kotlinx.coroutines.delay(40)
        runCatching { firstField.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 36.mpx, top = 8.mpx, bottom = 16.mpx)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.mpx),
    ) {
        when (osState) {
            is OpenSubtitlesViewModel.UiState.Busy -> {
                Row(
                    modifier = Modifier.padding(vertical = 14.mpx),
                    horizontalArrangement = Arrangement.spacedBy(12.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DOneSpinner(sizeDp = 26)
                    Text("Verificando cuenta en OpenSubtitles…", style = stageText(17, 500), color = StageColors.Muted)
                }
            }
            is OpenSubtitlesViewModel.UiState.SignedIn -> {
                val s = osState.session
                Text(
                    text = "Cuenta conectada: ${s.username}" + (s.remainingDownloads?.let { "  ·  $it descargas restantes hoy" } ?: ""),
                    style = stageText(17, 600),
                    color = StageColors.Text,
                    modifier = Modifier.padding(vertical = 8.mpx, horizontal = 14.mpx),
                )
                StageSurface(
                    onClick = onSignOut,
                    radius = 12.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier,
                    modifier = Modifier.focusRequester(firstField),
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Row(
                        modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                        horizontalArrangement = Arrangement.spacedBy(8.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DOneIcon(DOneIcon.CLOSE, if (focused) Color.White else StageColors.Danger, Modifier.size(18.mpx))
                        Text(
                            text = "Cerrar sesión",
                            style = stageText(18, 700),
                            color = if (focused) Color.White else StageColors.Danger,
                            maxLines = 1,
                        )
                    }
                }
            }
            is OpenSubtitlesViewModel.UiState.SignedOut -> {
                if (sessionExpired) {
                    Text(
                        text = "La sesión anterior caducó. Ingresá nuevamente tu usuario y contraseña de OpenSubtitles.",
                        style = stageText(15.5f, 600),
                        color = StageColors.Danger,
                        modifier = Modifier.padding(bottom = 6.mpx, start = 8.mpx),
                    )
                }
                osError?.let { err ->
                    val msg = when (err.kind) {
                        OpenSubtitlesViewModel.ErrorKind.EMPTY_CREDENTIALS -> "Ingresá usuario y contraseña."
                        OpenSubtitlesViewModel.ErrorKind.INVALID_CREDENTIALS -> "Usuario o contraseña incorrectos en OpenSubtitles."
                        OpenSubtitlesViewModel.ErrorKind.SERVER_ERROR -> "OpenSubtitles rechazó la solicitud (HTTP ${err.httpCode})."
                        OpenSubtitlesViewModel.ErrorKind.NETWORK, OpenSubtitlesViewModel.ErrorKind.REFRESH_NETWORK -> "No se pudo conectar con OpenSubtitles. Revisá tu conexión."
                    }
                    Text(
                        text = msg,
                        style = stageText(15.5f, 600),
                        color = StageColors.Danger,
                        modifier = Modifier.padding(bottom = 6.mpx, start = 8.mpx),
                    )
                }
                StageFieldRow(
                    icon = DOneIcon.PERSON,
                    label = "Usuario de OpenSubtitles",
                    value = username,
                    onValueChange = { username = it; onDismissError() },
                    modifier = Modifier.fillMaxWidth().focusRequester(firstField),
                )
                StageFieldRow(
                    icon = DOneIcon.LOCK,
                    label = "Contraseña",
                    value = password,
                    onValueChange = { password = it; onDismissError() },
                    password = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.mpx),
                    horizontalArrangement = Arrangement.spacedBy(12.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StageSurface(
                        onClick = { onSignIn(username.trim(), password) },
                        radius = 12.mpx,
                        focusStyle = StageFocus.FX,
                        idle = Modifier,
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        Row(
                            modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                            horizontalArrangement = Arrangement.spacedBy(8.mpx),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DOneIcon(DOneIcon.CHECK, if (focused) Color.White else accent, Modifier.size(18.mpx))
                            Text(
                                text = "Iniciar sesión",
                                style = stageText(18, 700),
                                color = if (focused) Color.White else accent,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.mpx)
                .height(1.mpx)
                .background(Color.White.copy(alpha = 0.10f)),
        )
    }
}

@Composable
private fun TmdbInlinePanel(
    storedKey: String,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    val accent = stageAccent.accent
    var apiKey by remember(storedKey) { mutableStateOf(storedKey) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(40)
        runCatching { fieldFocus.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 36.mpx, top = 8.mpx, bottom = 16.mpx)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.mpx),
    ) {
        StageFieldRow(
            icon = DOneIcon.LOCK,
            label = "Clave API de TMDB",
            value = apiKey,
            onValueChange = { apiKey = it },
            password = true,
            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.mpx),
            horizontalArrangement = Arrangement.spacedBy(12.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StageSurface(
                onClick = { onSave(apiKey) },
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Row(
                    modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DOneIcon(DOneIcon.CHECK, if (focused) Color.White else accent, Modifier.size(18.mpx))
                    Text(
                        text = stringResource(R.string.common_save),
                        style = stageText(18, 700),
                        color = if (focused) Color.White else accent,
                        maxLines = 1,
                    )
                }
            }
            if (storedKey.isNotBlank()) {
                StageSurface(
                    onClick = onRemove,
                    radius = 12.mpx,
                    focusStyle = StageFocus.FX,
                    idle = Modifier,
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Row(
                        modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                        horizontalArrangement = Arrangement.spacedBy(8.mpx),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DOneIcon(DOneIcon.TRASH, if (focused) Color.White else StageColors.Danger, Modifier.size(18.mpx))
                        Text(
                            text = "Quitar clave",
                            style = stageText(18, 700),
                            color = if (focused) Color.White else StageColors.Danger,
                            maxLines = 1,
                        )
                    }
                }
            }
            StageSurface(
                onClick = onCancel,
                radius = 12.mpx,
                focusStyle = StageFocus.FX,
                idle = Modifier,
                contentAlignment = Alignment.Center,
            ) { focused ->
                Row(
                    modifier = Modifier.padding(horizontal = 22.mpx, vertical = 12.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DOneIcon(DOneIcon.CLOSE, if (focused) Color.White else StageColors.Muted, Modifier.size(18.mpx))
                    Text(
                        text = stringResource(R.string.common_cancel),
                        style = stageText(18, 700),
                        color = if (focused) Color.White else StageColors.Muted,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.mpx)
                .height(1.mpx)
                .background(Color.White.copy(alpha = 0.10f)),
        )
    }
}
