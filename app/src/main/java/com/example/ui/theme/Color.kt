package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.prefs.AppThemePreset

/**
 * Curated dark theme palette definition for KomaVault's 3-theme system.
 */
data class KomaVaultThemePalette(
  val background: Color,
  val surface: Color,
  val surfaceVariant: Color,
  val border: Color,
  val primary: Color,
  val secondary: Color,
  val onPrimary: Color,
  val text: Color,
  val muted: Color,
)

// 1) Crimson Ink (Default)
val CrimsonInkPalette = KomaVaultThemePalette(
  background = Color(0xFF09090B),
  surface = Color(0xFF141418),
  surfaceVariant = Color(0xFF1C1C22),
  border = Color(0xFF27272F),
  primary = Color(0xFFFF2E54),
  secondary = Color(0xFFFF5C7A),
  onPrimary = Color(0xFFFFFFFF),
  text = Color(0xFFF5F5F7),
  muted = Color(0xFF9A9AA6),
)

// 2) Obsidian Blue
val ObsidianBluePalette = KomaVaultThemePalette(
  background = Color(0xFF090C14),
  surface = Color(0xFF121826),
  surfaceVariant = Color(0xFF1A2336),
  border = Color(0xFF24324D),
  primary = Color(0xFF3B82F6),
  secondary = Color(0xFF60A5FA),
  onPrimary = Color(0xFFFFFFFF),
  text = Color(0xFFF1F5FF),
  muted = Color(0xFF8FA3C4),
)

// 3) AMOLED Ghost
val AmoledGhostPalette = KomaVaultThemePalette(
  background = Color(0xFF000000),
  surface = Color(0xFF111111),
  surfaceVariant = Color(0xFF1A1A1A),
  border = Color(0xFF2A2A2A),
  primary = Color(0xFFFFFFFF),
  secondary = Color(0xFFD4D4D8),
  onPrimary = Color(0xFF000000),
  text = Color(0xFFFAFAFA),
  muted = Color(0xFF8E8E93),
)

fun AppThemePreset.palette(): KomaVaultThemePalette = when (this) {
  AppThemePreset.CRIMSON_INK -> CrimsonInkPalette
  AppThemePreset.OBSIDIAN_BLUE -> ObsidianBluePalette
  AppThemePreset.AMOLED_GHOST -> AmoledGhostPalette
}

// Shared semantic / badge & legacy design tokens preserved for reader & badge accents
val Surface950 = Color(0xFF09090B)
val Surface900 = Color(0xFF111115)
val Surface800 = Color(0xFF18181E)
val Surface700 = Color(0xFF23232C)

val Zinc100 = Color(0xFFF4F4F5)
val Zinc200 = Color(0xFFE4E4E7)
val Zinc300 = Color(0xFFD4D4D8)
val Zinc400 = Color(0xFFA1A1AA)
val Zinc500 = Color(0xFF71717A)
val Zinc700 = Color(0xFF3F3F46)
val Zinc800 = Color(0xFF27272A)

val Indigo500 = Color(0xFF6366F1)
val Indigo400 = Color(0xFF818CF8)
val Indigo600 = Color(0xFF4F46E5)

val Blue500 = Color(0xFF3B82F6)
val Sky400 = Color(0xFF38BDF8)

val Emerald500 = Color(0xFF10B981)
val Emerald400 = Color(0xFF34D399)

val Amber400 = Color(0xFFFBBF24)
val Pink500 = Color(0xFFEC4899)
val Red400 = Color(0xFFF87171)
