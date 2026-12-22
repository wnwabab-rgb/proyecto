package app.done.dynamic.features.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import app.done.dynamic.ui.components.BackgroundImageChooserDialog
import app.done.dynamic.ui.components.BrowseMode
import app.done.dynamic.ui.components.StorageBrowser
import java.io.File

@Composable
internal fun ProfilePictureChooser(
    hasImage: Boolean,
    onPicked: (File) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pickLocal by remember { mutableStateOf(false) }
    if (pickLocal) {
        StorageBrowser(
            title = stringResource(R.string.profiles_avatar_own_picture),
            mode = BrowseMode.FILE,
            fileExtensions = setOf("png", "jpg", "jpeg", "webp", "bmp"),
            onPick = onPicked,
            onDismiss = onDismiss,
        )
    } else {
        BackgroundImageChooserDialog(
            hasImage = hasImage,
            onPickLocal = { pickLocal = true },
            onPickRemote = { pickLocal = true },
            onClear = onClear,
            onDismiss = onDismiss,
        )
    }
}
