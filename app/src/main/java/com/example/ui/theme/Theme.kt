package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.core.contracts.SupportedLanguage

private val ZebrakaDarkColorScheme = darkColorScheme(
    primary = ZebrakaCyan,
    onPrimary = ZebrakaOnCyan,
    primaryContainer = ZebrakaCyanContainer,
    onPrimaryContainer = ZebrakaCyan,
    secondary = ZebrakaIvory,
    onSecondary = NightCanvas,
    secondaryContainer = NightSurfaceElevated,
    onSecondaryContainer = ZebrakaTextPrimary,
    background = NightCanvas,
    onBackground = ZebrakaTextPrimary,
    surface = NightSurface,
    onSurface = ZebrakaTextPrimary,
    surfaceVariant = NightSurfaceElevated,
    onSurfaceVariant = ZebrakaTextSecondary,
    outline = NightOutline,
    outlineVariant = NightOutlineSubtle,
    error = ZebrakaError,
    onError = NightCanvas,
    errorContainer = ZebrakaErrorContainer,
    onErrorContainer = ZebrakaError,
)

private val ZebrakaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ZebrakaTheme(
    language: SupportedLanguage = SupportedLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ZebrakaDarkColorScheme,
        typography = typographyForLanguage(language),
        shapes = ZebrakaShapes,
        content = content,
    )
}
