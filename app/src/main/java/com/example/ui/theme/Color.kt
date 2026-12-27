package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ThemePaletteSpec(
  val canvas: Color,
  val surface: Color,
  val surfaceVariant: Color,
  val text: Color,
  val textSecondary: Color,
  val accent: Color,
  val onAccent: Color,
  val outline: Color,
  val outlineVariant: Color,
  val danger: Color,
  val onDanger: Color,
  val success: Color,
  val warning: Color,
  val isDark: Boolean
)

// Exact proposed swatches from DiskPrism Mobile brief
val PorcelainPalette = ThemePaletteSpec(
  canvas = Color(0xFFF7F8FA),
  surface = Color(0xFFFFFFFF),
  surfaceVariant = Color(0xFFEEF0F4),
  text = Color(0xFF15171C),
  textSecondary = Color(0xFF4B5260),
  accent = Color(0xFF4338CA),
  onAccent = Color(0xFFFFFFFF),
  outline = Color(0xFFB5BDC9),
  outlineVariant = Color(0xFFDCE1E8),
  danger = Color(0xFFB42318),
  onDanger = Color(0xFFFFFFFF),
  success = Color(0xFF067647),
  warning = Color(0xFF9A5B00),
  isDark = false
)

val GraphitePalette = ThemePaletteSpec(
  canvas = Color(0xFF15171B),
  surface = Color(0xFF202329),
  surfaceVariant = Color(0xFF2A2E37),
  text = Color(0xFFF5F6FA),
  textSecondary = Color(0xFFB4BAC6),
  accent = Color(0xFFB4B9FF),
  onAccent = Color(0xFF15171B),
  outline = Color(0xFF484E5C),
  outlineVariant = Color(0xFF323744),
  danger = Color(0xFFF97066),
  onDanger = Color(0xFF2B0B09),
  success = Color(0xFF6CE9A6),
  warning = Color(0xFFFEC84B),
  isDark = true
)

val OledPalette = ThemePaletteSpec(
  canvas = Color(0xFF000000),
  surface = Color(0xFF101012),
  surfaceVariant = Color(0xFF1C1C20),
  text = Color(0xFFFFFFFF),
  textSecondary = Color(0xFFB8BCC6),
  accent = Color(0xFFBBB5FF),
  onAccent = Color(0xFF000000),
  outline = Color(0xFF404048),
  outlineVariant = Color(0xFF27272E),
  danger = Color(0xFFFF8080),
  onDanger = Color(0xFF260000),
  success = Color(0xFF70E8A8),
  warning = Color(0xFFFFD166),
  isDark = true
)

val ForestPalette = ThemePaletteSpec(
  canvas = Color(0xFFF2F7F4),
  surface = Color(0xFFFFFFFF),
  surfaceVariant = Color(0xFFE4EFE8),
  text = Color(0xFF122A20),
  textSecondary = Color(0xFF3E5A4D),
  accent = Color(0xFF006747),
  onAccent = Color(0xFFFFFFFF),
  outline = Color(0xFF9EB5A9),
  outlineVariant = Color(0xFFCDE0D5),
  danger = Color(0xFFB42318),
  onDanger = Color(0xFFFFFFFF),
  success = Color(0xFF006747),
  warning = Color(0xFF8C5300),
  isDark = false
)

val MidnightPalette = ThemePaletteSpec(
  canvas = Color(0xFF081526),
  surface = Color(0xFF12243B),
  surfaceVariant = Color(0xFF1A314E),
  text = Color(0xFFEDF5FF),
  textSecondary = Color(0xFFA9C0DA),
  accent = Color(0xFF8DCAFF),
  onAccent = Color(0xFF081526),
  outline = Color(0xFF355072),
  outlineVariant = Color(0xFF213854),
  danger = Color(0xFFFF8A8A),
  onDanger = Color(0xFF2C0808),
  success = Color(0xFF6CE9B8),
  warning = Color(0xFFFFD275),
  isDark = true
)

val SandPalette = ThemePaletteSpec(
  canvas = Color(0xFFFAF6EF),
  surface = Color(0xFFFFFDF9),
  surfaceVariant = Color(0xFFF0E8DA),
  text = Color(0xFF30251B),
  textSecondary = Color(0xFF625040),
  accent = Color(0xFF884114),
  onAccent = Color(0xFFFFFFFF),
  outline = Color(0xFFC5B49C),
  outlineVariant = Color(0xFFE2D7C6),
  danger = Color(0xFFA62218),
  onDanger = Color(0xFFFFFFFF),
  success = Color(0xFF1E6A43),
  warning = Color(0xFF884114),
  isDark = false
)

// Consistent category colors across Map, Rings, Legend, Clean, and History
val CategoryVideoLight = Color(0xFF2E4EA8)
val CategoryPhotoLight = Color(0xFF5D3FD3)
val CategoryAudioLight = Color(0xFF0D7377)
val CategoryDocLight = Color(0xFF8C5300)
val CategoryArchiveLight = Color(0xFF475569)
val CategoryDupLight = Color(0xFFB45309)

val CategoryVideoDark = Color(0xFF7CA7FF)
val CategoryPhotoDark = Color(0xFFB7A2FF)
val CategoryAudioDark = Color(0xFF5EEAD4)
val CategoryDocDark = Color(0xFFF5B963)
val CategoryArchiveDark = Color(0xFF94A3B8)
val CategoryDupDark = Color(0xFFFBBF24)

object ContrastUtils {
  fun relativeLuminance(color: Color): Double {
    fun channel(c: Float): Double {
      val v = c.toDouble()
      return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
  }

  fun contrastRatio(a: Color, b: Color): Double {
    val l1 = relativeLuminance(a)
    val l2 = relativeLuminance(b)
    return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
  }
}
