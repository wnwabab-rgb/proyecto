package tv.own.owntv.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StagePopup

/**
 * Native Android TV trailer launcher:
 * - Launches trailers directly in YouTube for Android TV (or SmartTube / YouTube) without relying on
 *   PackageManager.resolveActivity (which Android 11–14 package visibility filters out without <queries>).
 * - Pressing Back inside YouTube returns directly to OwnTV.
 */
@Composable
fun TrailerPlayerScreen(
    videoKey: String,
    title: String? = null,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val safeId = remember(videoKey) { videoKey.replace(Regex("""[^A-Za-z0-9_-]"""), "") }
    var launchFailed by remember(safeId) { mutableStateOf(false) }

    LaunchedEffect(safeId) {
        if (safeId.isBlank()) {
            onExit()
            return@LaunchedEffect
        }
        val preferredPackages = listOf(
            "com.google.android.youtube.tv",       // YouTube for Android TV (official)
            "com.teamsmart.videomanager.tv",       // SmartTube
            "com.liskovsoft.smarttubetv.beta",     // SmartTube Beta
            "com.liskovsoft.smarttubetv",          // SmartTube Stable
            "com.google.android.youtube",          // Standard YouTube
        )
        val watchUri = Uri.parse("https://www.youtube.com/watch?v=$safeId")
        val vndUri = Uri.parse("vnd.youtube:$safeId")

        var launchedPkg: String? = null

        // 1. Try launching installed Android TV YouTube / SmartTube apps directly
        for (pkg in preferredPackages) {
            val intent = Intent(Intent.ACTION_VIEW, watchUri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
            if (ok) {
                launchedPkg = pkg
                break
            }
        }

        // 2. Fallback to vnd.youtube: scheme
        if (launchedPkg == null) {
            val vndIntent = Intent(Intent.ACTION_VIEW, vndUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(vndIntent); true }.getOrDefault(false)) {
                launchedPkg = "vnd.youtube"
            }
        }

        // 3. Fallback to generic HTTPS YouTube intent
        if (launchedPkg == null) {
            val webIntent = Intent(Intent.ACTION_VIEW, watchUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(webIntent); true }.getOrDefault(false)) {
                launchedPkg = "generic"
            }
        }

        if (launchedPkg != null) {
            tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "NATIVE_TV pkg=$launchedPkg id=$safeId")
            onExit()
        } else {
            tv.own.owntv.features.diagnostics.UserActionTracker.record("TRL", "NO_YOUTUBE_APP id=$safeId")
            launchFailed = true
        }
    }

    if (launchFailed) {
        StagePopup(
            onDismiss = onExit,
            title = title?.takeIf { it.isNotBlank() } ?: "Tráiler",
            body = "No se encontró la app de YouTube para Android TV instalada en este equipo. Instalá YouTube o SmartTube para reproducir tráilers con el control remoto.",
            buttons = {
                StageButton(
                    text = "Cerrar",
                    onClick = onExit,
                    tinted = true,
                )
            },
        )
    }
}
