package app.done.dynamic.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.done.dynamic.core.theme.AccentColor

/**
 * OwnTV's resolved Material 3 color roles for the current theme + accent. Read as `DOneTheme.colors`.
 *
 * Exposes the full M3 surface-container tiers and primary/secondary/tertiary roles the MD3 UI needs.
 * A few legacy aliases (`panel`/`card`/`rail`/`textPrimary`/`textSecondary`/`accent`) map onto M3
 * roles so older components keep working.
 */
@Immutable
data class DOneColors(
    val isDark: Boolean,
    // Surfaces
    val background: Color,
    val surface: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    // Primary
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    // Secondary
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    // Tertiary
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    // Focus / status
    val focusBorder: Color,
    val focusGlow: Color,
    val favorite: Color,
    /**
     * The accent as it must look on the player's chrome, which is always dark scrim over video no
     * matter which theme the app is in. [primary] can't be used there: on the light theme it is the
     * deep tone M3 picks for a light surface (teal becomes #006B5E), which all but disappears against
     * a dark HUD. This is the same accent resolved for dark surfaces, so the seek bar and the active
     * buttons stay readable — and on the dark theme it is simply [primary].
     */
    val accentOnVideo: Color,
    /** Text/icon colour for content drawn ON [accentOnVideo] — e.g. the count inside a badge. */
    val onAccentOnVideo: Color,
) {
    // Legacy aliases used by existing components.
    val textPrimary: Color get() = onSurface
    val textSecondary: Color get() = onSurfaceVariant
    val panel: Color get() = surfaceContainerLow
    val card: Color get() = surfaceContainerHigh
    val rail: Color get() = surfaceContainer
    val accent: Color get() = primary
}

/**
 * Parses "#RRGGBB" / "RRGGBB" (also 8-digit AARRGGBB) into a [Color]; null when invalid.
 *
 * The parsing itself is core's, so the mobile app reads a user's custom accent identically.
 */
fun parseAccentHex(hex: String): Color? =
    app.done.dynamic.core.theme.parseAccentHex(hex)?.let { Color(it) }

/** The four M3 primary roles, resolved either from a preset or generated from a custom seed. */
private data class AccentRoles(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

/**
 * Generate tonal primary roles from an arbitrary seed color (the custom hex accent).
 * The derivation is core's [app.done.dynamic.core.theme.accentRolesFromSeed]; this only wraps its
 * values in [Color].
 */
private fun rolesFrom(seed: Color, isDark: Boolean): AccentRoles {
    val roles = app.done.dynamic.core.theme.accentRolesFromSeed(
        seed = seed.toArgb().toLong() and 0xFFFFFFFFL,
        isDark = isDark,
    )
    return AccentRoles(
        primary = Color(roles.primary),
        onPrimary = Color(roles.onPrimary),
        primaryContainer = Color(roles.primaryContainer),
        onPrimaryContainer = Color(roles.onPrimaryContainer),
    )
}

/**
 * Build the resolved M3 tokens for a theme (dark/light) and accent. A valid [customAccent] hex
 * overrides the preset (its tonal roles are generated from the seed color).
 *
 * [focusHighlight] recolors the focus ring and its glow only: the accent still owns buttons,
 * chips and containers, so a loud focus color does not repaint the whole app. Blank = the accent.
 */
fun dOneColors(
    isDark: Boolean,
    accent: AccentColor,
    customAccent: String = "",
    focusHighlight: String = "",
): DOneColors {
    val roles = parseAccentHex(customAccent)?.let { rolesFrom(it, isDark) } ?: AccentRoles(
        primary = accent.primary(isDark),
        onPrimary = accent.onPrimary(isDark),
        primaryContainer = accent.primaryContainer(isDark),
        onPrimaryContainer = accent.onPrimaryContainer(isDark),
    )
    val primary = roles.primary
    // Always the dark-surface tone of the same accent: the player HUD is dark chrome in every theme.
    val onVideoRoles = parseAccentHex(customAccent)?.let { rolesFrom(it, true) } ?: AccentRoles(
        primary = accent.primary(true),
        onPrimary = accent.onPrimary(true),
        primaryContainer = accent.primaryContainer(true),
        onPrimaryContainer = accent.onPrimaryContainer(true),
    )
    val focus = parseAccentHex(focusHighlight) ?: primary
    val resolvedFocus = parseAccentHex(focusHighlight) ?: when (accent) {
        AccentColor.TEAL -> Color(0xFF34D399)
        AccentColor.GREEN -> Color(0xFF22D3EE)
        AccentColor.BLUE -> Color(0xFF60A5FA)
        AccentColor.VIOLET -> Color(0xFFA78BFA)
        AccentColor.AMBER -> Color(0xFFFBBF24)
    }.let { presetFocus -> if (parseAccentHex(customAccent) != null) primary else presetFocus }
    return if (true) {
        DOneColors(
            isDark = true,
            background = Color(0xFF000000),
            surface = Color(0xFF0D0F13),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0A0C10),
            surfaceContainer = Color(0xFF111318),
            surfaceContainerHigh = Color(0xFF171A21),
            surfaceContainerHighest = Color(0xFF1E222B),
            onSurface = Color(0xFFF3F6F5),
            onSurfaceVariant = Color(0xFF9EA8A4),
            outline = Color(0xFF2D333B),
            outlineVariant = Color(0xFF1D2228),
            primary = primary,
            onPrimary = roles.onPrimary,
            primaryContainer = roles.primaryContainer,
            onPrimaryContainer = roles.onPrimaryContainer,
            secondary = primary,
            onSecondary = roles.onPrimary,
            secondaryContainer = roles.primaryContainer,
            onSecondaryContainer = roles.onPrimaryContainer,
            tertiary = resolvedFocus,
            onTertiary = roles.onPrimary,
            tertiaryContainer = roles.primaryContainer,
            onTertiaryContainer = roles.onPrimaryContainer,
            focusBorder = resolvedFocus,
            focusGlow = Color.Transparent,
            favorite = DarkError,
            accentOnVideo = onVideoRoles.primary,
            onAccentOnVideo = onVideoRoles.onPrimary,
        )
    } else {
        DOneColors(
            isDark = false,
            background = LightBackground,
            surface = LightSurface,
            surfaceContainerLowest = LightSurfaceContainerLowest,
            surfaceContainerLow = LightSurfaceContainerLow,
            surfaceContainer = LightSurfaceContainer,
            surfaceContainerHigh = LightSurfaceContainerHigh,
            surfaceContainerHighest = LightSurfaceContainerHighest,
            onSurface = LightOnSurface,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            outlineVariant = LightOutlineVariant,
            primary = primary,
            onPrimary = roles.onPrimary,
            primaryContainer = roles.primaryContainer,
            onPrimaryContainer = roles.onPrimaryContainer,
            secondary = LightSecondary,
            onSecondary = LightOnSecondary,
            secondaryContainer = LightSecondaryContainer,
            onSecondaryContainer = LightOnSecondaryContainer,
            tertiary = LightTertiary,
            onTertiary = LightOnTertiary,
            tertiaryContainer = LightTertiaryContainer,
            onTertiaryContainer = LightOnTertiaryContainer,
            focusBorder = focus,
            focusGlow = focus.copy(alpha = 0.28f),
            favorite = LightError,
            accentOnVideo = onVideoRoles.primary,
            onAccentOnVideo = onVideoRoles.onPrimary,
        )
    }
}

val LocalDOneColors = staticCompositionLocalOf { dOneColors(isDark = true, accent = AccentColor.TEAL) }
