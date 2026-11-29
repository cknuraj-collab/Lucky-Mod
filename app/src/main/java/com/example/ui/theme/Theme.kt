package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LudoDarkColorScheme =
  darkColorScheme(
    primary = CrimsonCore,
    onPrimary = TextPrimary,
    primaryContainer = CrimsonDeep,
    onPrimaryContainer = TextPrimary,
    secondary = CrimsonBright,
    onSecondary = ObsidianVoid,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusOnline,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = StatusDanger,
    onError = TextPrimary,
  )

private val LudoShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
  )

@Composable
fun LudoControlTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = LudoDarkColorScheme,
    typography = LudoTypography,
    shapes = LudoShapes,
    content = content,
  )
}
