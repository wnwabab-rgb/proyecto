package app.done.dynamic.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import app.done.dynamic.core.sync.SyncContentTypes
import app.done.dynamic.core.sync.SyncCounts
import app.done.dynamic.core.sync.SyncProgressCounts
import app.done.dynamic.core.sync.SyncProgressDisplay
import app.done.dynamic.core.sync.SyncWarning
import app.done.dynamic.core.sync.breakdownText
import app.done.dynamic.core.sync.compactCount
import app.done.dynamic.core.sync.detailText
import app.done.dynamic.core.sync.displayText
import app.done.dynamic.core.sync.labelText
import app.done.dynamic.core.sync.primaryText
import app.done.dynamic.core.sync.remainderText
import app.done.dynamic.core.sync.summaryText
import app.done.dynamic.core.sync.warningText

/**
 * Import counts at the Compose presentation boundary. The sentences themselves are core's, shared
 * with the mobile app; these are only the composable wrappers that reach for the resources.
 */

@Composable
fun SyncCounts.breakdownText(includeEpg: Boolean = false): String =
    breakdownText(LocalResources.current, includeEpg)

@Composable
fun SyncCounts.summaryText(includeEpg: Boolean = false): String =
    summaryText(LocalResources.current, includeEpg)

@Composable
fun SyncProgressCounts.displayText(): String = displayText(LocalResources.current)

internal fun compactCount(context: Context, value: Int): String = compactCount(context.resources, value)

@Composable
fun SyncProgressDisplay.primaryText(): String = primaryText(LocalResources.current)

@Composable
fun SyncProgressDisplay.detailText(): String = detailText(LocalResources.current)

@Composable
fun SyncWarning.labelText(): String = labelText(LocalResources.current)

@Composable
fun List<SyncWarning>.warningText(): String? = warningText(LocalResources.current)

@Composable
fun SyncContentTypes.remainderText(): String? = remainderText(LocalResources.current)
