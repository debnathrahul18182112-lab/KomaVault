package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AppThemePreset

val LocalAppThemePreset = staticCompositionLocalOf { AppThemePreset.CRIMSON_INK }

val KomaVaultShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun KomaVaultTheme(
  themePreset: AppThemePreset = AppThemePreset.CRIMSON_INK,
  content: @Composable () -> Unit,
) {
  val target = themePreset.palette()
  val animSpec = tween<Color>(durationMillis = 320)

  val primary by animateColorAsState(targetValue = target.primary, animationSpec = animSpec, label = "theme_primary")
  val onPrimary by animateColorAsState(targetValue = target.onPrimary, animationSpec = animSpec, label = "theme_on_primary")
  val secondary by animateColorAsState(targetValue = target.secondary, animationSpec = animSpec, label = "theme_secondary")
  val background by animateColorAsState(targetValue = target.background, animationSpec = animSpec, label = "theme_background")
  val surface by animateColorAsState(targetValue = target.surface, animationSpec = animSpec, label = "theme_surface")
  val surfaceVariant by animateColorAsState(targetValue = target.surfaceVariant, animationSpec = animSpec, label = "theme_surface_variant")
  val border by animateColorAsState(targetValue = target.border, animationSpec = animSpec, label = "theme_border")
  val text by animateColorAsState(targetValue = target.text, animationSpec = animSpec, label = "theme_text")
  val muted by animateColorAsState(targetValue = target.muted, animationSpec = animSpec, label = "theme_muted")

  val colorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primary.copy(alpha = 0.20f),
    onPrimaryContainer = primary,
    secondary = secondary,
    onSecondary = onPrimary,
    secondaryContainer = surfaceVariant,
    onSecondaryContainer = text,
    tertiary = Sky400,
    onTertiary = background,
    tertiaryContainer = surfaceVariant,
    onTertiaryContainer = Sky400,
    background = background,
    onBackground = text,
    surface = surface,
    onSurface = text,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = muted,
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surfaceVariant,
    surfaceContainerHighest = surfaceVariant,
    outline = border,
    outlineVariant = border,
    error = Red400,
    onError = Color(0xFF09090B),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Red400,
  )

  CompositionLocalProvider(LocalAppThemePreset provides themePreset) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = KomaVaultTypography,
      shapes = KomaVaultShapes,
      content = content,
    )
  }
}
