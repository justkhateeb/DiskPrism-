package com.example.core.engine

import java.util.Locale
import java.util.concurrent.TimeUnit

object ByteFormat {
  private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

  fun format(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1000.0 && unitIndex < UNITS.lastIndex) {
      value /= 1000.0
      unitIndex += 1
    }
    return if (unitIndex == 0) {
      "${bytes} B"
    } else if (value >= 100.0) {
      String.format(Locale.US, "%.0f %s", value, UNITS[unitIndex])
    } else {
      String.format(Locale.US, "%.1f %s", value, UNITS[unitIndex])
    }
  }

  fun formatExact(bytes: Long): String = "${format(bytes)} (${String.format(Locale.US, "%,d", bytes)} B)"

  fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(durationMs)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
  }

  fun formatRelativeDate(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return "Unknown date"
    val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
    val days = TimeUnit.MILLISECONDS.toDays(diffMs)
    val hours = TimeUnit.MILLISECONDS.toHours(diffMs)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMs)
    return when {
      minutes < 1 -> "Just now"
      minutes < 60 -> "${minutes}m ago"
      hours < 24 -> "${hours}h ago"
      days == 1L -> "Yesterday"
      days < 30 -> "${days}d ago"
      days < 365 -> "${days / 30}mo ago"
      else -> "${days / 365}y ago"
    }
  }

  fun dynamicTrashPrompt(count: Int, mediaKindPlural: String): String {
    val label = if (count == 1) mediaKindPlural.removeSuffix("s") else mediaKindPlural
    return "Move $count $label to trash? Space may stay occupied until trash is emptied."
  }
}
