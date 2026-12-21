package app.done.dynamic.features.setup

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import app.done.dynamic.core.setup.SourceImporter
import app.done.dynamic.core.setup.displayText

/** Words a semantic onboarding failure at the Compose boundary; the sentences are core's. */
@Composable
fun SourceImporter.SetupFailure.displayText(): String = displayText(LocalResources.current)
