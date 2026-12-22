package app.done.dynamic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import java.io.File

@Composable
fun BackgroundImageChooserDialog(
    hasImage: Boolean,
    onPickLocal: () -> Unit,
    onPickRemote: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    app.done.dynamic.ui.stage.StagePopup(
        onDismiss = onDismiss,
        title = stringResource(R.string.profiles_avatar_own_picture),
        eyebrow = null,
    ) {
        app.done.dynamic.ui.stage.StageMenuItem(
            label = stringResource(R.string.backup_from_device),
            icon = DOneIcon.FOLDER,
            onClick = onPickLocal,
            modifier = Modifier.focusRequester(first),
        )
        if (hasImage) {
            app.done.dynamic.ui.stage.StageMenuItem(
                label = stringResource(R.string.common_clear),
                icon = DOneIcon.TRASH,
                onClick = onClear,
            )
        }
    }
}

fun ingestBackgroundImage(source: File, dir: File): String {
    if (!dir.exists()) dir.mkdirs()
    dir.listFiles()?.forEach { runCatching { it.delete() } }
    val ext = source.extension.ifBlank { "png" }.lowercase()
    val dest = File(dir, "background_${System.currentTimeMillis()}.$ext")
    source.inputStream().use { input -> dest.outputStream().use { output -> input.copyTo(output) } }
    return dest.absolutePath
}
