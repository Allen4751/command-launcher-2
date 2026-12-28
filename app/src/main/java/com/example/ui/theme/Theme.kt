package com.example.ui.theme

import androidx.compose.material3.LocalContentColor
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.ThemeMode

private val AuraLightColorScheme = lightColorScheme(
    primary = AuraBlueLight,
    onPrimary = LightSurface,
    secondary = AuraIndigoLight,
    onSecondary = LightSurface,
    tertiary = AuraTealLight,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline,
    error = LightDestructive
)

private val AuraDarkColorScheme = darkColorScheme(
    primary = AuraBlueDark,
    onPrimary = DarkBackground,
    secondary = AuraIndigoDark,
    onSecondary = DarkBackground,
    tertiary = AuraTealDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    error = DarkDestructive
)

val AuraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AuraLauncherTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDarkTheme -> AuraDarkColorScheme
        else -> AuraLightColorScheme
    }

    val glassPalette = if (useDarkTheme) {
        DarkGlassPalette.copy(accentBlue = colorScheme.primary)
    } else {
        LightGlassPalette.copy(accentBlue = colorScheme.primary)
    }

    // Screens here are built on plain Boxes, not Surfaces, so set the default text/icon
    // colour ourselves; otherwise it stays black in dark theme.
    CompositionLocalProvider(
        LocalAuraGlass provides glassPalette,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            shapes = AuraShapes,
            content = content
        )
    }
}
