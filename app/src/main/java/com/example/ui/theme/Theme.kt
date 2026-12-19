package com.example.ui.theme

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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class FtthSemanticColors(
    val isDark: Boolean,
    val canvas: Color,
    val tonalCard: Color,
    val elevatedSurface: Color,
    val cardBorder: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color
)

val LocalFtthSemanticColors = staticCompositionLocalOf {
    FtthSemanticColors(
        isDark = false,
        canvas = LightCanvas,
        tonalCard = LightTonalCard,
        elevatedSurface = LightElevatedSurface,
        cardBorder = LightOutline,
        success = LightSuccess,
        onSuccess = Color.White,
        successContainer = LightSuccess.copy(alpha = 0.12f)
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimaryTonal,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkPrimaryTonal,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkElevatedSurface,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkSuccess,
    onTertiary = Color(0xFF042612),
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkTonalCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevatedSurface,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkCanvas,
    surfaceContainerLow = DarkTonalCard,
    surfaceContainer = DarkTonalCard,
    surfaceContainerHigh = DarkElevatedSurface,
    surfaceContainerHighest = Color(0xFF32353C),
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightSoftTonal,
    onPrimaryContainer = LightOnSoftTonal,
    secondary = LightPrimary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightElevatedSurface,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightSuccess,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightTonalCard,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevatedSurface,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightCanvas,
    surfaceContainer = LightElevatedSurface,
    surfaceContainerHigh = Color(0xFFE8EDF4),
    surfaceContainerHighest = Color(0xFFE0E6EE),
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = AlertRed,
    onError = Color.White,
    errorContainer = AlertRedContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

val FtthShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FtthCollectorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val semanticColors = if (darkTheme) {
        FtthSemanticColors(
            isDark = true,
            canvas = DarkCanvas,
            tonalCard = DarkTonalCard,
            elevatedSurface = DarkElevatedSurface,
            cardBorder = Color.Transparent,
            success = DarkSuccess,
            onSuccess = Color(0xFF042612),
            successContainer = DarkSuccess.copy(alpha = 0.16f)
        )
    } else {
        FtthSemanticColors(
            isDark = false,
            canvas = LightCanvas,
            tonalCard = LightTonalCard,
            elevatedSurface = LightElevatedSurface,
            cardBorder = LightOutline,
            success = LightSuccess,
            onSuccess = Color.White,
            successContainer = LightSuccess.copy(alpha = 0.12f)
        )
    }

    CompositionLocalProvider(LocalFtthSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FtthTypography,
            shapes = FtthShapes,
            content = content
        )
    }
}
