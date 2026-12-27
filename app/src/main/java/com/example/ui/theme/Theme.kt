package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ThemeMode

private val DiskPrismShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(20.dp)
)

data class DiskPrismExtraColors(
  val isOledDark: Boolean,
  val isDark: Boolean,
  val paletteName: String,
  val duplicates: Color,
  val largeFiles: Color,
  val oldFiles: Color,
  val screenshots: Color,
  val otherAccessible: Color,
  val systemUnscanned: Color,
  val freeSpace: Color,
  val video: Color,
  val photo: Color,
  val audio: Color,
  val document: Color,
  val archive: Color
) {
  fun colorForBucket(bucket: MediaTypeBucket): Color = when (bucket) {
    MediaTypeBucket.VIDEO -> video
    MediaTypeBucket.IMAGE -> photo
    MediaTypeBucket.AUDIO -> audio
    MediaTypeBucket.DOCUMENT -> document
    MediaTypeBucket.ARCHIVE_APK -> archive
    MediaTypeBucket.OTHER -> otherAccessible
  }
}

val LocalDiskPrismColors = staticCompositionLocalOf {
  extraColorsFor(PorcelainPalette, "Porcelain")
}

val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalHapticsEnabled = staticCompositionLocalOf { true }
val LocalHiddenPreviews = staticCompositionLocalOf { false }

fun paletteFor(themeMode: ThemeMode, systemDark: Boolean): Pair<ThemePaletteSpec, String> = when (themeMode) {
  ThemeMode.SYSTEM -> if (systemDark) OledPalette to "OLED" else PorcelainPalette to "Porcelain"
  ThemeMode.PORCELAIN -> PorcelainPalette to "Porcelain"
  ThemeMode.GRAPHITE -> GraphitePalette to "Graphite"
  ThemeMode.OLED -> OledPalette to "OLED"
  ThemeMode.FOREST -> ForestPalette to "Forest"
  ThemeMode.MIDNIGHT -> MidnightPalette to "Midnight"
  ThemeMode.SAND -> SandPalette to "Sand"
}

private fun extraColorsFor(p: ThemePaletteSpec, name: String): DiskPrismExtraColors {
  return if (p.isDark) {
    DiskPrismExtraColors(
      isOledDark = name == "OLED",
      isDark = true,
      paletteName = name,
      duplicates = CategoryDupDark,
      largeFiles = CategoryVideoDark,
      oldFiles = CategoryAudioDark,
      screenshots = CategoryPhotoDark,
      otherAccessible = Color(0xFF8C96A6),
      systemUnscanned = Color(0xFF475569),
      freeSpace = p.surfaceVariant,
      video = CategoryVideoDark,
      photo = CategoryPhotoDark,
      audio = CategoryAudioDark,
      document = CategoryDocDark,
      archive = CategoryArchiveDark
    )
  } else {
    DiskPrismExtraColors(
      isOledDark = false,
      isDark = false,
      paletteName = name,
      duplicates = CategoryDupLight,
      largeFiles = CategoryVideoLight,
      oldFiles = CategoryAudioLight,
      screenshots = CategoryPhotoLight,
      otherAccessible = Color(0xFF64748B),
      systemUnscanned = Color(0xFF94A3B8),
      freeSpace = p.surfaceVariant,
      video = CategoryVideoLight,
      photo = CategoryPhotoLight,
      audio = CategoryAudioLight,
      document = CategoryDocLight,
      archive = CategoryArchiveLight
    )
  }
}

private fun colorSchemeFor(p: ThemePaletteSpec) = if (p.isDark) {
  darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.surfaceVariant,
    onPrimaryContainer = p.text,
    secondary = p.success,
    onSecondary = p.onAccent,
    secondaryContainer = p.surfaceVariant,
    onSecondaryContainer = p.success,
    tertiary = p.warning,
    tertiaryContainer = p.surfaceVariant,
    onTertiaryContainer = p.warning,
    background = p.canvas,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceVariant,
    onSurfaceVariant = p.textSecondary,
    surfaceContainer = p.surfaceVariant,
    surfaceContainerLow = p.surface,
    surfaceContainerHigh = p.surfaceVariant,
    outline = p.outline,
    outlineVariant = p.outlineVariant,
    error = p.danger,
    onError = p.onDanger,
    errorContainer = p.surfaceVariant,
    onErrorContainer = p.danger
  )
} else {
  lightColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.surfaceVariant,
    onPrimaryContainer = p.text,
    secondary = p.success,
    onSecondary = p.onAccent,
    secondaryContainer = p.surfaceVariant,
    onSecondaryContainer = p.success,
    tertiary = p.warning,
    tertiaryContainer = p.surfaceVariant,
    onTertiaryContainer = p.warning,
    background = p.canvas,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceVariant,
    onSurfaceVariant = p.textSecondary,
    surfaceContainer = p.surfaceVariant,
    surfaceContainerLow = p.surface,
    surfaceContainerHigh = p.surfaceVariant,
    outline = p.outline,
    outlineVariant = p.outlineVariant,
    error = p.danger,
    onError = p.onDanger,
    errorContainer = p.surfaceVariant,
    onErrorContainer = p.danger
  )
}

@Composable
fun DiskPrismTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  reducedMotion: Boolean = false,
  hapticsEnabled: Boolean = true,
  hiddenPreviews: Boolean = false,
  content: @Composable () -> Unit
) {
  val systemDark = isSystemInDarkTheme()
  val (palette, name) = paletteFor(themeMode, systemDark)

  CompositionLocalProvider(
    LocalDiskPrismColors provides extraColorsFor(palette, name),
    LocalReducedMotion provides reducedMotion,
    LocalHapticsEnabled provides hapticsEnabled,
    LocalHiddenPreviews provides hiddenPreviews
  ) {
    MaterialTheme(
      colorScheme = colorSchemeFor(palette),
      typography = DiskPrismTypography,
      shapes = DiskPrismShapes,
      content = content
    )
  }
}
