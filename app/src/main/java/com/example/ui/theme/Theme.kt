package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = AmberPrimary,
    onPrimary = Color.White,
    primaryContainer = AmberContainer,
    onPrimaryContainer = OnAmberContainer,
    secondary = SageSecondary,
    onSecondary = Color.White,
    secondaryContainer = SageContainer,
    onSecondaryContainer = OnSageContainer,
    tertiary = TerracottaTertiary,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaContainer,
    background = CreamBackground,
    onBackground = EspressoInk,
    surface = WarmCardSurface,
    onSurface = EspressoInk,
    surfaceVariant = SoftSandSurface,
    onSurfaceVariant = MutedCocoa,
    outline = WarmBorder,
    error = ErrorBrick,
    errorContainer = ErrorCream,
    onErrorContainer = ErrorBrick,
)

private val DarkColors = darkColorScheme(
    primary = DarkAmberPrimary,
    onPrimary = EspressoInk,
    primaryContainer = DarkAmberContainer,
    onPrimaryContainer = AmberContainer,
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF064E3B),
    secondaryContainer = Color(0xFF145343),
    onSecondaryContainer = SageContainer,
    background = DarkSlateBackground,
    onBackground = DarkCreamInk,
    surface = DarkCharcoalSurface,
    onSurface = DarkCreamInk,
    surfaceVariant = DarkElevatedCard,
    onSurfaceVariant = DarkMutedInk,
    outline = Color(0xFF4A423C),
    error = Color(0xFFFCA5A5),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

val EmojiBoardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun EmojiBoardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = EmojiBoardShapes,
        content = content,
    )
}
