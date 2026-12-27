package com.example.core.engine

import android.graphics.Bitmap
import kotlin.math.roundToInt

/**
 * Local 64-bit perceptual difference hash (dHash) for optional similar-photo grouping.
 * Kept strictly separate from exact duplicate detection; never used to auto-select deletions.
 */
object PerceptualHash {
  fun computeDHash(bitmap: Bitmap): Long {
    val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
    var hash = 0L
    var bit = 0
    for (y in 0 until 8) {
      for (x in 0 until 8) {
        val left = luminance(scaled.getPixel(x, y))
        val right = luminance(scaled.getPixel(x + 1, y))
        if (left > right) {
          hash = hash or (1L shl bit)
        }
        bit += 1
      }
    }
    if (scaled !== bitmap) {
      scaled.recycle()
    }
    return hash
  }

  private fun luminance(argb: Int): Int {
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF
    return (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
  }

  fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
