package app.done.dynamic.features.live

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.done.dynamic.R
import app.done.dynamic.core.live.LiveKey

/** Built-in rail labels are presentation text; category names remain provider/profile data. */
@Composable
fun LiveRailItem.displayLabel(@StringRes allLabelRes: Int = R.string.content_category_all_channels): String = title ?: when (key) {
    LiveKey.Favorites -> stringResource(R.string.content_category_favorites)
    LiveKey.History -> "Seguir viendo"
    LiveKey.Catchup -> stringResource(R.string.content_catchup)
    LiveKey.All -> stringResource(allLabelRes)
    is LiveKey.Folder -> stringResource(allLabelRes)
    is LiveKey.Custom -> stringResource(allLabelRes)
}
