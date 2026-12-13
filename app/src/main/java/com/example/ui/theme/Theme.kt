package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
  primary = StratumCyan,
  onPrimary = Color(0xFF002433),
  primaryContainer = StratumCyanContainer,
  onPrimaryContainer = Color(0xFFB3F0FF),
  secondary = BitaxeAmber,
  onSecondary = Color(0xFF2B1800),
  secondaryContainer = BitaxeAmberContainer,
  onSecondaryContainer = Color(0xFFFFDF9E),
  tertiary = VerifiedEmerald,
  onTertiary = Color(0xFF00291B),
  error = OfflineRed,
  onError = Color.White,
  background = ObsidianBg,
  onBackground = Color(0xFFE2E8F0),
  surface = ObsidianSurface,
  onSurface = Color(0xFFE2E8F0),
  surfaceVariant = ObsidianSurfaceVariant,
  onSurfaceVariant = Color(0xFF94A3B8),
  outline = ObsidianOutline
)

private val LightColors = lightColorScheme(
  primary = LightPrimary,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFE0F2FE),
  onPrimaryContainer = Color(0xFF0C4A6E),
  secondary = LightSecondary,
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFFEF3C7),
  onSecondaryContainer = Color(0xFF78350F),
  tertiary = Color(0xFF059669),
  onTertiary = Color.White,
  error = Color(0xFFDC2626),
  onError = Color.White,
  background = LightBg,
  onBackground = Color(0xFF0F172A),
  surface = LightSurface,
  onSurface = Color(0xFF0F172A),
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = Color(0xFF475569),
  outline = LightOutline
)

private val AppShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp)
)

@Composable
fun GlobalStratumHunterTheme(
  themeMode: String = "DARK",
  content: @Composable () -> Unit
) {
  val useDark = when (themeMode.uppercase()) {
    "LIGHT" -> false
    "SYSTEM" -> isSystemInDarkTheme()
    else -> true
  }
  MaterialTheme(
    colorScheme = if (useDark) DarkColors else LightColors,
    typography = AppTypography,
    shapes = AppShapes,
    content = content
  )
}
