package app.done.dynamic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import app.done.dynamic.core.theme.DOnePalette

// Per-region colours of the browse layout, as the panel-width diagrams draw it. The values are core's,
// because the mobile app paints the same regions.
val ContentPanelFill: Color
    @Composable @ReadOnlyComposable get() =
        Color(if (app.done.dynamic.ui.theme.LocalStagePalette.current.isLight) DOnePalette.LightContentPanel else DOnePalette.DarkContentPanel)

val PreviewPanelFill: Color
    @Composable @ReadOnlyComposable get() =
        Color(if (app.done.dynamic.ui.theme.LocalStagePalette.current.isLight) DOnePalette.LightPreviewPanel else DOnePalette.DarkPreviewPanel)
