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
import com.example.core.model.ThemeMode

private val LightColors = lightColorScheme(
  primary = LightPrimary,
  onPrimary = LightOnPrimary,
  primaryContainer = LightPrimaryContainer,
  onPrimaryContainer = LightOnPrimaryContainer,
  secondary = LightSecondary,
  onSecondary = LightOnSecondary,
  secondaryContainer = LightSecondaryContainer,
  onSecondaryContainer = LightOnSecondaryContainer,
  tertiary = LightTertiary,
  tertiaryContainer = LightTertiaryContainer,
  onTertiaryContainer = LightOnTertiaryContainer,
  background = LightBackground,
  onBackground = LightOnBackground,
  surface = LightSurface,
  onSurface = LightOnBackground,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnSurfaceVariant,
  surfaceContainer = LightSurfaceContainer,
  surfaceContainerLow = LightSurface,
  surfaceContainerHigh = LightSurfaceVariant,
  outline = LightOutline,
  outlineVariant = LightOutlineVariant,
  error = LightError,
  errorContainer = LightErrorContainer,
  onErrorContainer = LightOnErrorContainer
)

private val OledDarkColors = darkColorScheme(
  primary = OledPrimary,
  onPrimary = OledOnPrimary,
  primaryContainer = OledPrimaryContainer,
  onPrimaryContainer = OledOnPrimaryContainer,
  secondary = OledSecondary,
  onSecondary = OledOnSecondary,
  secondaryContainer = OledSecondaryContainer,
  onSecondaryContainer = OledOnSecondaryContainer,
  tertiary = OledTertiary,
  tertiaryContainer = OledTertiaryContainer,
  onTertiaryContainer = OledOnTertiaryContainer,
  background = OledBackground,
  onBackground = OledOnBackground,
  surface = OledSurface,
  onSurface = OledOnBackground,
  surfaceVariant = OledSurfaceVariant,
  onSurfaceVariant = OledOnSurfaceVariant,
  surfaceContainer = OledSurfaceContainer,
  surfaceContainerLow = OledSurface,
  surfaceContainerHigh = OledSurfaceVariant,
  outline = OledOutline,
  outlineVariant = OledOutlineVariant,
  error = OledError,
  errorContainer = OledErrorContainer,
  onErrorContainer = OledOnErrorContainer
)

private val DiskPrismShapes = Shapes(
  small = RoundedCornerShape(6.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(20.dp)
)

data class DiskPrismExtraColors(
  val isOledDark: Boolean,
  val duplicates: Color,
  val largeFiles: Color,
  val oldFiles: Color,
  val screenshots: Color,
  val otherAccessible: Color,
  val systemUnscanned: Color,
  val freeSpace: Color
)

val LocalDiskPrismColors = staticCompositionLocalOf {
  DiskPrismExtraColors(
    isOledDark = false,
    duplicates = SegmentDuplicates,
    largeFiles = SegmentLargeFiles,
    oldFiles = SegmentOldFiles,
    screenshots = SegmentScreenshots,
    otherAccessible = SegmentOtherAccessible,
    systemUnscanned = SegmentSystemUnscanned,
    freeSpace = SegmentFreeLight
  )
}

val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun DiskPrismTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  reducedMotion: Boolean = false,
  content: @Composable () -> Unit
) {
  val useDark = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.OLED_DARK -> true
  }
  val extra = if (useDark) {
    DiskPrismExtraColors(
      isOledDark = true,
      duplicates = SegmentDuplicatesDark,
      largeFiles = SegmentLargeFilesDark,
      oldFiles = SegmentOldFilesDark,
      screenshots = SegmentScreenshotsDark,
      otherAccessible = SegmentOtherAccessibleDark,
      systemUnscanned = SegmentSystemUnscannedDark,
      freeSpace = SegmentFreeDark
    )
  } else {
    DiskPrismExtraColors(
      isOledDark = false,
      duplicates = SegmentDuplicates,
      largeFiles = SegmentLargeFiles,
      oldFiles = SegmentOldFiles,
      screenshots = SegmentScreenshots,
      otherAccessible = SegmentOtherAccessible,
      systemUnscanned = SegmentSystemUnscanned,
      freeSpace = SegmentFreeLight
    )
  }

  CompositionLocalProvider(
    LocalDiskPrismColors provides extra,
    LocalReducedMotion provides reducedMotion
  ) {
    MaterialTheme(
      colorScheme = if (useDark) OledDarkColors else LightColors,
      typography = DiskPrismTypography,
      shapes = DiskPrismShapes,
      content = content
    )
  }
}
