package app.done.dynamic.ui.theme

import androidx.compose.ui.graphics.Color
import app.done.dynamic.core.theme.AccentColor
import app.done.dynamic.core.theme.DOnePalette

/**
 * Material 3 tonal palette for OwnTV (teal-seeded). NEUTRAL + secondary/tertiary roles are
 * theme-only; the `primary` roles are seeded per [AccentColor] (default teal == these values).
 *
 * Dark uses a near-black background (#040e0b) so the panel colours pop against
 * the deep dark surface while keeping a subtle green undertone.
 *
 * **The values themselves live in core**, in [DOnePalette], because the mobile app renders the
 * same product and a second copy of the hex codes would drift. This file only wraps them in
 * Compose's [Color], which core cannot do — it carries the Compose runtime, not `compose-ui`.
 */

// Brand mark color (the OwnTV play logo) — constant.
val AccentCyan = Color(DOnePalette.AccentCyan)

// ---------------- DARK (M3 dark over near-black #040e0b) ----------------
val DarkBackground = Color(DOnePalette.DarkBackground) // Option A — nav + inter-panel gap surface
val DarkSurface = Color(DOnePalette.DarkSurface)
val DarkSurfaceContainerLowest = Color(DOnePalette.DarkSurfaceContainerLowest)
val DarkSurfaceContainerLow = Color(DOnePalette.DarkSurfaceContainerLow)
val DarkSurfaceContainer = Color(DOnePalette.DarkSurfaceContainer)
val DarkSurfaceContainerHigh = Color(DOnePalette.DarkSurfaceContainerHigh)
val DarkSurfaceContainerHighest = Color(DOnePalette.DarkSurfaceContainerHighest)
val DarkOnSurface = Color(DOnePalette.DarkOnSurface)
val DarkOnSurfaceVariant = Color(DOnePalette.DarkOnSurfaceVariant)
val DarkOutline = Color(DOnePalette.DarkOutline)
val DarkOutlineVariant = Color(DOnePalette.DarkOutlineVariant)
val DarkSecondary = Color(DOnePalette.DarkSecondary)
val DarkOnSecondary = Color(DOnePalette.DarkOnSecondary)
val DarkSecondaryContainer = Color(DOnePalette.DarkSecondaryContainer)
val DarkOnSecondaryContainer = Color(DOnePalette.DarkOnSecondaryContainer)
val DarkTertiary = Color(DOnePalette.DarkTertiary)
val DarkOnTertiary = Color(DOnePalette.DarkOnTertiary)
val DarkTertiaryContainer = Color(DOnePalette.DarkTertiaryContainer)
val DarkOnTertiaryContainer = Color(DOnePalette.DarkOnTertiaryContainer)
val DarkError = Color(DOnePalette.DarkError)

// ---------------- LIGHT (M3 light) ----------------
val LightBackground = Color(DOnePalette.LightBackground)
val LightSurface = Color(DOnePalette.LightSurface)
val LightSurfaceContainerLowest = Color(DOnePalette.LightSurfaceContainerLowest)
val LightSurfaceContainerLow = Color(DOnePalette.LightSurfaceContainerLow)
val LightSurfaceContainer = Color(DOnePalette.LightSurfaceContainer)
val LightSurfaceContainerHigh = Color(DOnePalette.LightSurfaceContainerHigh)
val LightSurfaceContainerHighest = Color(DOnePalette.LightSurfaceContainerHighest)
val LightOnSurface = Color(DOnePalette.LightOnSurface)
val LightOnSurfaceVariant = Color(DOnePalette.LightOnSurfaceVariant)
val LightOutline = Color(DOnePalette.LightOutline)
val LightOutlineVariant = Color(DOnePalette.LightOutlineVariant)
val LightSecondary = Color(DOnePalette.LightSecondary)
val LightOnSecondary = Color(DOnePalette.LightOnSecondary)
val LightSecondaryContainer = Color(DOnePalette.LightSecondaryContainer)
val LightOnSecondaryContainer = Color(DOnePalette.LightOnSecondaryContainer)
val LightTertiary = Color(DOnePalette.LightTertiary)
val LightOnTertiary = Color(DOnePalette.LightOnTertiary)
val LightTertiaryContainer = Color(DOnePalette.LightTertiaryContainer)
val LightOnTertiaryContainer = Color(DOnePalette.LightOnTertiaryContainer)
val LightError = Color(DOnePalette.LightError)
