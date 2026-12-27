package com.example.core.engine

import com.example.core.model.TreemapNode
import kotlin.math.max
import kotlin.math.min

data class TreemapRect(
  val node: TreemapNode,
  val x: Float,
  val y: Float,
  val width: Float,
  val height: Float
)

/**
 * Deterministic squarified treemap layout (Bruls, Huizing, van Wijk).
 * Tile area is strictly proportional to logical byte size — never inflated to imply more bytes.
 */
object SquarifiedTreemap {

  fun layout(
    nodes: List<TreemapNode>,
    width: Float,
    height: Float,
    gutter: Float = 2f
  ): List<TreemapRect> {
    if (nodes.isEmpty() || width <= 0f || height <= 0f) return emptyList()
    val sized = nodes
      .filter { it.sizeBytes > 0L }
      .sortedWith(compareByDescending<TreemapNode> { it.sizeBytes }.thenBy { it.name.lowercase() })
    if (sized.isEmpty()) return emptyList()

    val totalBytes = sized.sumOf { it.sizeBytes }.toDouble()
    val totalArea = (width * height).toDouble()
    val items = sized.map { it to (it.sizeBytes.toDouble() / totalBytes * totalArea) }

    val out = mutableListOf<TreemapRect>()
    squarify(items, 0f, 0f, width, height, gutter, out)
    return out
  }

  private fun squarify(
    items: List<Pair<TreemapNode, Double>>,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    gutter: Float,
    out: MutableList<TreemapRect>
  ) {
    if (items.isEmpty() || w <= 0.5f || h <= 0.5f) return
    if (items.size == 1) {
      val inset = (gutter * 0.5f).coerceAtMost(min(w, h) * 0.15f)
      out.add(
        TreemapRect(
          node = items[0].first,
          x = x + inset,
          y = y + inset,
          width = (w - inset * 2f).coerceAtLeast(0f),
          height = (h - inset * 2f).coerceAtLeast(0f)
        )
      )
      return
    }

    val horizontal = w >= h
    val shortSide = min(w, h).toDouble()
    var row = mutableListOf<Pair<TreemapNode, Double>>()
    var rowArea = 0.0
    var idx = 0
    var bestWorst = Double.MAX_VALUE

    while (idx < items.size) {
      val next = items[idx]
      val candidateArea = rowArea + next.second
      val candidateWorst = worstAspect(row, next.second, candidateArea, shortSide)
      if (row.isEmpty() || candidateWorst <= bestWorst) {
        row.add(next)
        rowArea = candidateArea
        bestWorst = candidateWorst
        idx += 1
      } else {
        break
      }
    }

    if (horizontal) {
      val stripW = ((rowArea / h.toDouble()).toFloat()).coerceIn(0f, w)
      var curY = y
      for ((node, area) in row) {
        val tileH = if (rowArea > 0.0) ((area / rowArea) * h).toFloat() else 0f
        val inset = (gutter * 0.5f).coerceAtMost(min(stripW, tileH) * 0.15f)
        out.add(
          TreemapRect(
            node = node,
            x = x + inset,
            y = curY + inset,
            width = (stripW - inset * 2f).coerceAtLeast(0f),
            height = (tileH - inset * 2f).coerceAtLeast(0f)
          )
        )
        curY += tileH
      }
      squarify(items.subList(idx, items.size), x + stripW, y, w - stripW, h, gutter, out)
    } else {
      val stripH = ((rowArea / w.toDouble()).toFloat()).coerceIn(0f, h)
      var curX = x
      for ((node, area) in row) {
        val tileW = if (rowArea > 0.0) ((area / rowArea) * w).toFloat() else 0f
        val inset = (gutter * 0.5f).coerceAtMost(min(tileW, stripH) * 0.15f)
        out.add(
          TreemapRect(
            node = node,
            x = curX + inset,
            y = y + inset,
            width = (tileW - inset * 2f).coerceAtLeast(0f),
            height = (stripH - inset * 2f).coerceAtLeast(0f)
          )
        )
        curX += tileW
      }
      squarify(items.subList(idx, items.size), x, y + stripH, w, h - stripH, gutter, out)
    }
  }

  private fun worstAspect(
    currentRow: List<Pair<TreemapNode, Double>>,
    nextArea: Double,
    totalArea: Double,
    side: Double
  ): Double {
    if (side <= 0.0 || totalArea <= 0.0) return Double.MAX_VALUE
    val sideSq = side * side
    val totalSq = totalArea * totalArea
    var maxA = nextArea
    var minA = nextArea
    for ((_, a) in currentRow) {
      if (a > maxA) maxA = a
      if (a < minA) minA = a
    }
    if (minA <= 0.0) return Double.MAX_VALUE
    return max((sideSq * maxA) / totalSq, totalSq / (sideSq * minA))
  }
}
