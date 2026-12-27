package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.engine.ByteFormat
import com.example.core.engine.SquarifiedTreemap
import com.example.core.model.TreemapNode
import com.example.ui.theme.ContrastUtils
import com.example.ui.theme.DiskPrismMonoStyle
import com.example.ui.theme.LocalDiskPrismColors
import com.example.ui.theme.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Primary action button adhering strictly to the DiskPrism component contract:
 * 56 dp tall, 16 dp corners, 20 dp icon, 8 dp gap, semibold 16 sp label,
 * press-to-0.97 scale in ~80 ms with low-overshoot spring back.
 */
@Composable
fun DiskPrismPrimaryButton(
  text: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  testTag: String = "primary_action_button"
) {
  val reducedMotion = LocalReducedMotion.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && !reducedMotion) 0.97f else 1f,
    animationSpec = if (reducedMotion) snap() else if (pressed) tween(80) else spring(dampingRatio = 0.8f, stiffness = 460f),
    label = "primary_press_scale"
  )

  Button(
    onClick = onClick,
    enabled = enabled,
    interactionSource = interactionSource,
    modifier = modifier
      .fillMaxWidth()
      .height(56.dp)
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .testTag(testTag),
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary
    )
  ) {
    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = MaterialTheme.typography.titleMedium.fontSize
      ),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/**
 * Interactive Squarified Treemap with true proportional byte area and signature
 * "Preview cleanup" dashed-outline mode keeping layout positions completely stable.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SquarifiedTreemapCanvas(
  nodes: List<TreemapNode>,
  selectedUris: Set<String>,
  previewCleanupActive: Boolean,
  onTapNode: (TreemapNode) -> Unit,
  onLongPressNode: (TreemapNode) -> Unit,
  modifier: Modifier = Modifier
) {
  val extra = LocalDiskPrismColors.current
  val surfaceBg = MaterialTheme.colorScheme.surfaceVariant
  val outlineColor = MaterialTheme.colorScheme.primary
  val reducedMotion = LocalReducedMotion.current
  val density = LocalDensity.current

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(surfaceBg)
      .padding(2.dp)
  ) {
    val wPx = with(density) { maxWidth.toPx() }
    val hPx = with(density) { maxHeight.toPx() }
    val rects = remember(nodes, wPx, hPx) {
      SquarifiedTreemap.layout(nodes, wPx, hPx, gutter = with(density) { 2.5.dp.toPx() })
    }

    if (rects.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = "No accessible sized files in this view.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      return@BoxWithConstraints
    }

    rects.forEach { rect ->
      val node = rect.node
      val isSelectedPreview = previewCleanupActive && nodeContainsAnyUri(node, selectedUris)
      val baseColor = if (node.isOtherRollup) {
        extra.otherAccessible
      } else {
        extra.colorForBucket(node.bucket)
      }
      val fillAlpha by animateFloatAsState(
        targetValue = if (isSelectedPreview) 0.10f else 1f,
        animationSpec = if (reducedMotion) snap() else tween(260),
        label = "preview_alpha_${node.id}"
      )
      val wDp = with(density) { rect.width.toDp() }
      val hDp = with(density) { rect.height.toDp() }
      val showTitle = wDp >= 56.dp && hDp >= 34.dp
      val showSize = wDp >= 56.dp && hDp >= 50.dp
      val darkInk = Color(0xFF0A0C10)
      val lightInk = Color.White
      val textColor = if (isSelectedPreview) {
        MaterialTheme.colorScheme.onBackground
      } else {
        val darkRatio = ContrastUtils.contrastRatio(darkInk, baseColor)
        val lightRatio = ContrastUtils.contrastRatio(lightInk, baseColor)
        if (darkRatio >= lightRatio) darkInk else lightInk
      }

      Box(
        modifier = Modifier
          .offset { IntOffset(rect.x.roundToInt(), rect.y.roundToInt()) }
          .size(width = wDp, height = hDp)
          .clip(RoundedCornerShape(6.dp))
          .background(baseColor.copy(alpha = fillAlpha))
          .combinedClickable(
            role = Role.Button,
            onClick = { onTapNode(node) },
            onLongClick = { onLongPressNode(node) }
          )
          .semantics {
            contentDescription = buildString {
              append("${node.name}, ${ByteFormat.format(node.sizeBytes)}")
              if (node.isDirectory) append(", ${node.fileCount} files")
              if (isSelectedPreview) append(", marked for preview cleanup")
            }
          }
          .padding(horizontal = 6.dp, vertical = 5.dp)
      ) {
        if (isSelectedPreview) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val r = 6.dp.toPx()
            drawRoundRect(
              color = outlineColor.copy(alpha = 0.85f),
              cornerRadius = CornerRadius(r, r),
              style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
              )
            )
          }
        }
        if (showTitle) {
          Column(modifier = Modifier.align(Alignment.BottomStart)) {
            Text(
              text = if (isSelectedPreview) "Freed · ${node.name}" else node.name,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = textColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (showSize) {
              Text(
                text = ByteFormat.format(node.sizeBytes),
                style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = textColor.copy(alpha = 0.9f),
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Three-ring Sunburst chart with center total, horizontal readable labels, and tap-to-focus.
 */
@Composable
fun SunburstRingsView(
  root: TreemapNode,
  onSelectNode: (TreemapNode) -> Unit,
  modifier: Modifier = Modifier
) {
  val extra = LocalDiskPrismColors.current
  val surfaceBg = MaterialTheme.colorScheme.surface
  val textColor = MaterialTheme.colorScheme.onBackground
  val total = root.sizeBytes.coerceAtLeast(1L).toFloat()

  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(
      modifier = Modifier
        .size(260.dp)
        .semantics {
          contentDescription = "Sunburst chart showing ${root.name}, total ${ByteFormat.format(root.sizeBytes)}"
        },
      contentAlignment = Alignment.Center
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val diameter = min(size.width, size.height)
        val stroke1 = diameter * 0.12f
        val stroke2 = diameter * 0.09f
        val stroke3 = diameter * 0.06f

        val r1 = (diameter * 0.5f) - stroke1 - stroke2 - stroke3 - 6f
        val r2 = r1 + stroke1 + 4f
        val r3 = r2 + stroke2 + 4f

        fun drawArcRing(radius: Float, strokeW: Float, startDeg: Float, sweepDeg: Float, color: Color) {
          if (sweepDeg < 0.8f) return
          val topLeft = Offset(center.x - radius, center.y - radius)
          drawArc(
            color = color,
            startAngle = startDeg,
            sweepAngle = (sweepDeg - 1.2f).coerceAtLeast(0.6f),
            useCenter = false,
            topLeft = topLeft,
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = strokeW)
          )
        }

        // Subtle track rings
        drawCircle(color = surfaceBg, radius = r1 - stroke1 * 0.5f)

        var angle1 = -90f
        root.children.forEach { l1 ->
          val sweep1 = (l1.sizeBytes.toFloat() / total) * 360f
          val c1 = extra.colorForBucket(l1.bucket)
          drawArcRing(r1, stroke1, angle1, sweep1, c1)

          var angle2 = angle1
          l1.children.take(6).forEach { l2 ->
            val sweep2 = (l2.sizeBytes.toFloat() / total) * 360f
            drawArcRing(r2, stroke2, angle2, sweep2, c1.copy(alpha = 0.72f))

            var angle3 = angle2
            l2.children.take(4).forEach { l3 ->
              val sweep3 = (l3.sizeBytes.toFloat() / total) * 360f
              drawArcRing(r3, stroke3, angle3, sweep3, c1.copy(alpha = 0.45f))
              angle3 += sweep3
            }
            angle2 += sweep2
          }
          angle1 += sweep1
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 24.dp)
      ) {
        Text(
          text = root.name,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
        )
        Text(
          text = ByteFormat.format(root.sizeBytes),
          style = DiskPrismMonoStyle.copy(
            fontSize = MaterialTheme.typography.titleMedium.fontSize,
            fontWeight = FontWeight.SemiBold
          ),
          color = textColor,
          maxLines = 1
        )
        Text(
          text = "${root.fileCount} files",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }

    // Accessible horizontal ring controls for TalkBack, keyboard, and narrow arcs
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      root.children.forEach { child ->
        val c = extra.colorForBucket(child.bucket)
        Surface(
          onClick = { onSelectNode(child) },
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Box(
              modifier = Modifier
                .size(12.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(c)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(child.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${child.fileCount} files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
              text = ByteFormat.format(child.sizeBytes),
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
              color = MaterialTheme.colorScheme.onBackground
            )
          }
        }
      }
    }
  }
}

/**
 * Slim flat used/free bar honoring the brief:
 * never infers Android OS size from unavailable data.
 */
@Composable
fun SlimCapacityBar(
  usedBytes: Long,
  accessibleBytes: Long,
  totalBytes: Long,
  modifier: Modifier = Modifier
) {
  val safeTotal = totalBytes.coerceAtLeast(1L).toFloat()
  val accessibleFrac = (accessibleBytes.toFloat() / safeTotal).coerceIn(0f, 1f)
  val otherUsedFrac = ((usedBytes - accessibleBytes).coerceAtLeast(0L).toFloat() / safeTotal)
    .coerceIn(0f, (1f - accessibleFrac))
  val freeFrac = (1f - accessibleFrac - otherUsedFrac).coerceAtLeast(0f)

  Row(
    modifier = modifier
      .fillMaxWidth()
      .height(10.dp)
      .clip(RoundedCornerShape(5.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant),
    horizontalArrangement = Arrangement.spacedBy(1.dp)
  ) {
    if (accessibleFrac > 0.005f) {
      Box(
        modifier = Modifier
          .weight(accessibleFrac)
          .height(10.dp)
          .background(MaterialTheme.colorScheme.primary)
      )
    }
    if (otherUsedFrac > 0.005f) {
      Box(
        modifier = Modifier
          .weight(otherUsedFrac)
          .height(10.dp)
          .background(LocalDiskPrismColors.current.systemUnscanned)
      )
    }
    if (freeFrac > 0.005f) {
      Box(
        modifier = Modifier
          .weight(freeFrac)
          .height(10.dp)
          .background(MaterialTheme.colorScheme.surfaceVariant)
      )
    }
  }
}

private fun nodeContainsAnyUri(node: TreemapNode, selectedUris: Set<String>): Boolean {
  if (selectedUris.isEmpty()) return false
  if (node.sampleUri != null && node.sampleUri in selectedUris) return true
  return node.children.any { nodeContainsAnyUri(it, selectedUris) }
}
