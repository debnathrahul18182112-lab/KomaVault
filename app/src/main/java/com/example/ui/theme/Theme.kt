package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KomaVaultObsidianScheme = darkColorScheme(
  primary = Indigo500,
  onPrimary = Zinc100,
  primaryContainer = Indigo600,
  onPrimaryContainer = Zinc100,
  secondary = Emerald500,
  onSecondary = Surface950,
  secondaryContainer = Color(0xFF064E3B),
  onSecondaryContainer = Emerald400,
  tertiary = Sky400,
  onTertiary = Surface950,
  tertiaryContainer = Color(0xFF0C4A6E),
  onTertiaryContainer = Sky400,
  background = Surface950,
  onBackground = Zinc100,
  surface = Surface900,
  onSurface = Zinc100,
  surfaceVariant = Surface800,
  onSurfaceVariant = Zinc400,
  surfaceContainerLowest = Surface950,
  surfaceContainerLow = Surface900,
  surfaceContainer = Surface800,
  surfaceContainerHigh = Surface700,
  surfaceContainerHighest = Surface700,
  outline = Zinc700,
  outlineVariant = Zinc800,
  error = Red400,
  onError = Surface950,
  errorContainer = Color(0xFF450A0A),
  onErrorContainer = Red400,
)

val KomaVaultShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun KomaVaultTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = KomaVaultObsidianScheme,
    typography = KomaVaultTypography,
    shapes = KomaVaultShapes,
    content = content,
  )
}
