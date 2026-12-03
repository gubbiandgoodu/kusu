package com.example.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val BalyaLightColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = OnSagePrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = OnSagePrimaryContainer,
    secondary = TerracottaSecondary,
    onSecondary = OnTerracottaSecondary,
    secondaryContainer = TerracottaSecondaryContainer,
    onSecondaryContainer = OnTerracottaSecondaryContainer,
    tertiary = SlateTertiary,
    onTertiary = OnSlateTertiary,
    tertiaryContainer = SlateTertiaryContainer,
    onTertiaryContainer = OnSlateTertiaryContainer,
    background = LinenBackground,
    onBackground = EspressoOnBackground,
    surface = LinenSurface,
    onSurface = EspressoOnSurface,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = WarmOnSurfaceVariant,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = WarmOutlineLight,
    outlineVariant = WarmOutlineVariantLight,
    error = RustErrorLight,
    onError = OnRustErrorLight,
    errorContainer = RustErrorContainerLight,
    onErrorContainer = OnRustErrorContainerLight
)

private val BalyaDarkColorScheme = darkColorScheme(
    primary = SagePrimaryDark,
    onPrimary = OnSagePrimaryDark,
    primaryContainer = SagePrimaryContainerDark,
    onPrimaryContainer = OnSagePrimaryContainerDark,
    secondary = TerracottaSecondaryDark,
    onSecondary = OnTerracottaSecondaryDark,
    secondaryContainer = TerracottaSecondaryContainerDark,
    onSecondaryContainer = OnTerracottaSecondaryContainerDark,
    tertiary = SlateTertiaryDark,
    onTertiary = OnSlateTertiaryDark,
    tertiaryContainer = SlateTertiaryContainerDark,
    onTertiaryContainer = OnSlateTertiaryContainerDark,
    background = CharcoalBackgroundDark,
    onBackground = ParchmentOnBackgroundDark,
    surface = CharcoalSurfaceDark,
    onSurface = ParchmentOnSurfaceDark,
    surfaceVariant = WarmSurfaceVariantDark,
    onSurfaceVariant = WarmOnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = WarmOutlineDark,
    outlineVariant = WarmOutlineVariantDark,
    error = RustErrorDark,
    onError = OnRustErrorDark,
    errorContainer = RustErrorContainerDark,
    onErrorContainer = OnRustErrorContainerDark
)

private val BalyaBlackColorScheme = darkColorScheme(
    primary = SagePrimaryDark,
    onPrimary = OnSagePrimaryDark,
    primaryContainer = SagePrimaryContainerDark,
    onPrimaryContainer = OnSagePrimaryContainerDark,
    secondary = TerracottaSecondaryDark,
    onSecondary = OnTerracottaSecondaryDark,
    secondaryContainer = TerracottaSecondaryContainerDark,
    onSecondaryContainer = OnTerracottaSecondaryContainerDark,
    tertiary = SlateTertiaryDark,
    onTertiary = OnSlateTertiaryDark,
    tertiaryContainer = SlateTertiaryContainerDark,
    onTertiaryContainer = OnSlateTertiaryContainerDark,
    background = PureBlackBackground,
    onBackground = PureBlackOnSurface,
    surface = PureBlackSurface,
    onSurface = PureBlackOnSurface,
    surfaceVariant = PureBlackSurfaceVariant,
    onSurfaceVariant = PureBlackOnSurfaceVariant,
    surfaceContainerLowest = SurfaceContainerLowestBlack,
    surfaceContainerLow = SurfaceContainerLowBlack,
    surfaceContainer = SurfaceContainerBlack,
    surfaceContainerHigh = SurfaceContainerHighBlack,
    surfaceContainerHighest = SurfaceContainerHighestBlack,
    outline = BlackOutline,
    outlineVariant = BlackOutlineVariant,
    error = RustErrorDark,
    onError = OnRustErrorDark,
    errorContainer = RustErrorContainerDark,
    onErrorContainer = OnRustErrorContainerDark
)

val BalyaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark"),
    BLACK("Black")
}

private fun applyAccentToScheme(
    base: ColorScheme,
    accentArgb: Long?,
    isDark: Boolean
): ColorScheme {
    if (accentArgb == null || accentArgb == DEFAULT_THEME_ACCENT_ARGB) return base

    val rawColor = Color(accentArgb.toInt())
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(rawColor.toArgb(), hsv)
    val hue = hsv[0]
    val sat = hsv[1]
    val value = hsv[2]

    return if (!isDark) {
        // Light mode: keep user's chosen accent faithful while guaranteeing readable contrast
        val primaryVal = value.coerceIn(0.26f, 0.72f)
        val primarySat = sat.coerceIn(0.0f, 0.92f)
        val primary = Color(AndroidColor.HSVToColor(floatArrayOf(hue, primarySat, primaryVal)))
        val onPrimary = if (primary.luminance() > 0.45f) Color(0xFF1A1917) else Color.White

        val containerSat = (sat * 0.28f).coerceIn(0.06f, 0.24f)
        val primaryContainer = Color(AndroidColor.HSVToColor(floatArrayOf(hue, containerSat, 0.94f)))
        val onPrimaryContainer = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(hue, sat.coerceIn(0.20f, 0.85f), 0.22f)
            )
        )

        val secondaryHue = (hue + 28f) % 360f
        val secondary = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.65f).coerceIn(0.12f, 0.65f), 0.54f)
            )
        )
        val onSecondary = if (secondary.luminance() > 0.45f) Color(0xFF1A1917) else Color.White
        val secondaryContainer = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.22f).coerceIn(0.06f, 0.20f), 0.94f)
            )
        )
        val onSecondaryContainer = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.7f).coerceIn(0.20f, 0.75f), 0.24f)
            )
        )

        base.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer
        )
    } else {
        // Dark & Black modes: luminous, comfortable accent + deep tinted container
        val primarySat = (sat * 0.72f).coerceIn(0.0f, 0.68f)
        val primaryVal = value.coerceIn(0.76f, 0.92f)
        val primary = Color(AndroidColor.HSVToColor(floatArrayOf(hue, primarySat, primaryVal)))
        val onPrimary = if (primary.luminance() > 0.36f) {
            Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat.coerceIn(0.15f, 0.75f), 0.16f)))
        } else {
            Color.White
        }

        val containerSat = (sat * 0.65f).coerceIn(0.08f, 0.58f)
        val primaryContainer = Color(AndroidColor.HSVToColor(floatArrayOf(hue, containerSat, 0.29f)))
        val onPrimaryContainer = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(hue, (sat * 0.25f).coerceIn(0.05f, 0.22f), 0.94f)
            )
        )

        val secondaryHue = (hue + 28f) % 360f
        val secondary = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.55f).coerceIn(0.10f, 0.55f), 0.82f)
            )
        )
        val onSecondary = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.65f).coerceIn(0.15f, 0.70f), 0.18f)
            )
        )
        val secondaryContainer = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.55f).coerceIn(0.08f, 0.50f), 0.26f)
            )
        )
        val onSecondaryContainer = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secondaryHue, (sat * 0.20f).coerceIn(0.05f, 0.20f), 0.93f)
            )
        )

        base.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer
        )
    }
}

@Composable
fun BalyaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentColorArgb: Long? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDarkAppearance = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.BLACK -> true
    }

    val baseScheme = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) BalyaDarkColorScheme else BalyaLightColorScheme
        ThemeMode.LIGHT -> BalyaLightColorScheme
        ThemeMode.DARK -> BalyaDarkColorScheme
        ThemeMode.BLACK -> BalyaBlackColorScheme
    }

    val colorScheme = applyAccentToScheme(
        base = baseScheme,
        accentArgb = accentColorArgb,
        isDark = isDarkAppearance
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDarkAppearance
                controller.isAppearanceLightNavigationBars = !isDarkAppearance
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BalyaTypography,
        shapes = BalyaShapes,
        content = content
    )
}
