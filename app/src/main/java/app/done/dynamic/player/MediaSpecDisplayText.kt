package app.done.dynamic.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R

@Composable
fun MediaSpec.displayText(): String? {
    val dec = when (val d = decoder) {
        is DecoderSpec.Hardware -> if (d.direct) "HW (direct)" else "HW"
        is DecoderSpec.Software -> if (d.gpu) "SW (GPU)" else "SW"
        is DecoderSpec.Named -> d.value
        null -> null
    }
    return listOfNotNull(
        codec?.takeIf { it.isNotBlank() },
        resolution?.takeIf { it.isNotBlank() },
        dec?.takeIf { it.isNotBlank() },
    ).joinToString(stringResource(R.string.content_epg_bits_separator)).takeIf { it.isNotBlank() }
}
