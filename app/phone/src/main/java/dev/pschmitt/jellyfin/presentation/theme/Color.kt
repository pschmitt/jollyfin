package dev.pschmitt.jellyfin.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Aubergine with coral for the main action and yellow for "on the way". The TV app keeps its own
// colors (core's ColorDark). Coral is too pale for text on a light background, so the light scheme
// uses a darker red instead.

val lightScheme =
    lightColorScheme(
        primary = Color(0xFFB3392D),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDAD4),
        onPrimaryContainer = Color(0xFF410603),
        secondary = Color(0xFF594D7C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE4DBF8),
        onSecondaryContainer = Color(0xFF1A1330),
        tertiary = Color(0xFF765A00),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF4C95D),
        onTertiaryContainer = Color(0xFF2C1F00),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFBF8FF),
        onBackground = Color(0xFF1A1330),
        surface = Color(0xFFFBF8FF),
        onSurface = Color(0xFF1A1330),
        surfaceVariant = Color(0xFFE4DBF8),
        onSurfaceVariant = Color(0xFF554A75),
        outline = Color(0xFF7A6CA3),
        outlineVariant = Color(0xFFD0C5EA),
        scrim = Color(0xFF000000),
        inverseSurface = Color(0xFF2F2747),
        inverseOnSurface = Color(0xFFF6F2FF),
        inversePrimary = Color(0xFFFF7A6B),
        surfaceDim = Color(0xFFDDD5EE),
        surfaceBright = Color(0xFFFBF8FF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5F0FF),
        surfaceContainer = Color(0xFFEFE9FB),
        surfaceContainerHigh = Color(0xFFE9E2F9),
        surfaceContainerHighest = Color(0xFFE4DBF8),
    )

val darkScheme =
    darkColorScheme(
        primary = Color(0xFFFF7A6B),
        onPrimary = Color(0xFF250A06),
        primaryContainer = Color(0xFF6E2A24),
        onPrimaryContainer = Color(0xFFFFDAD4),
        secondary = Color(0xFFC9BFE6),
        onSecondary = Color(0xFF251B43),
        secondaryContainer = Color(0xFF33285A),
        onSecondaryContainer = Color(0xFFF6F2FF),
        tertiary = Color(0xFFF4C95D),
        onTertiary = Color(0xFF2C1F00),
        tertiaryContainer = Color(0xFFF4C95D),
        onTertiaryContainer = Color(0xFF2C1F00),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF7D1F1B),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF1A1330),
        onBackground = Color(0xFFF6F2FF),
        surface = Color(0xFF1A1330),
        onSurface = Color(0xFFF6F2FF),
        surfaceVariant = Color(0xFF33285A),
        onSurfaceVariant = Color(0xFFC9BFE6),
        outline = Color(0xFF8F80BC),
        outlineVariant = Color(0xFF4A3D70),
        scrim = Color(0xFF000000),
        inverseSurface = Color(0xFFF6F2FF),
        inverseOnSurface = Color(0xFF2F2747),
        inversePrimary = Color(0xFFB3392D),
        surfaceDim = Color(0xFF1A1330),
        surfaceBright = Color(0xFF3A2E5E),
        surfaceContainerLowest = Color(0xFF140E26),
        surfaceContainerLow = Color(0xFF1F1739),
        surfaceContainer = Color(0xFF251B43),
        surfaceContainerHigh = Color(0xFF2C214E),
        surfaceContainerHighest = Color(0xFF33285A),
    )
