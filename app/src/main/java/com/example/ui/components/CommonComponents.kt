package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.ScannedFile
import com.example.ui.theme.DiskPrismMonoStyle
import com.example.ui.theme.LocalDiskPrismColors
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Monochrome geometric three-facet prism logo + typographic wordmark.
 * Placeholder until official NovarqSoft brand assets are supplied.
 */
@Composable
fun DiskPrismWordmark(modifier: Modifier = Modifier) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val onBg = MaterialTheme.colorScheme.onBackground
  val cd = stringResource(R.string.cd_prism_logo)
  Row(
    modifier = modifier.semantics { contentDescription = cd },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Canvas(modifier = Modifier.size(22.dp)) {
      val w = size.width
      val h = size.height
      // Left facet
      drawPath(
        path = Path().apply {
          moveTo(w * 0.5f, h * 0.08f)
          lineTo(w * 0.1f, h * 0.80f)
          lineTo(w * 0.5f, h * 0.68f)
          close()
        },
        color = onBg
      )
      // Right facet
      drawPath(
        path = Path().apply {
          moveTo(w * 0.5f, h * 0.08f)
          lineTo(w * 0.9f, h * 0.80f)
          lineTo(w * 0.5f, h * 0.68f)
          close()
        },
        color = primary
      )
      // Base facet
      drawPath(
        path = Path().apply {
          moveTo(w * 0.1f, h * 0.80f)
          lineTo(w * 0.5f, h * 0.68f)
          lineTo(w * 0.9f, h * 0.80f)
          lineTo(w * 0.5f, h * 0.94f)
          close()
        },
        color = secondary
      )
    }
    Column {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.titleLarge,
        color = onBg,
        maxLines = 1
      )
      Text(
        text = stringResource(R.string.brand_maker),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
      )
    }
  }
}

@Composable
fun FlatSectionCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
  content: @Composable () -> Unit
) {
  val baseMod = modifier.fillMaxWidth()
  if (onClick != null) {
    Surface(
      onClick = onClick,
      modifier = baseMod,
      shape = RoundedCornerShape(12.dp),
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      tonalElevation = 0.dp
    ) {
      content()
    }
  } else {
    Surface(
      modifier = baseMod,
      shape = RoundedCornerShape(12.dp),
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      tonalElevation = 0.dp
    ) {
      content()
    }
  }
}

data class UsageSegment(
  val id: String,
  val label: String,
  val bytes: Long,
  val color: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SegmentedUsageBar(
  segments: List<UsageSegment>,
  totalBytes: Long,
  onSegmentTap: (UsageSegment) -> Unit,
  modifier: Modifier = Modifier
) {
  val reducedMotion = LocalReducedMotion.current
  val safeTotal = totalBytes.coerceAtLeast(1L).toFloat()

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(20.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(LocalDiskPrismColors.current.freeSpace),
      horizontalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
      segments.filter { it.bytes > 0L }.forEach { seg ->
        val targetWeight = (seg.bytes.toFloat() / safeTotal).coerceAtLeast(0.015f)
        val weight by animateFloatAsState(
          targetValue = targetWeight,
          animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 420f),
          label = "seg_${seg.id}"
        )
        Box(
          modifier = Modifier
            .weight(weight)
            .height(20.dp)
            .background(seg.color)
            .clickable(role = Role.Button, onClickLabel = "Explore ${seg.label}") {
              onSegmentTap(seg)
            }
            .semantics {
              contentDescription = "${seg.label}: ${ByteFormat.format(seg.bytes)}"
            }
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      segments.forEach { seg ->
        Surface(
          onClick = { onSegmentTap(seg) },
          shape = RoundedCornerShape(6.dp),
          color = Color.Transparent
        ) {
          Row(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(seg.color)
            )
            Text(
              text = seg.label,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = ByteFormat.format(seg.bytes),
              style = DiskPrismMonoStyle.copy(
                fontSize = MaterialTheme.typography.bodySmall.fontSize
              ),
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1
            )
          }
        }
      }
    }
  }
}

@Composable
fun OfflineFileThumbnail(
  file: ScannedFile,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val hiddenPreviews = com.example.ui.theme.LocalHiddenPreviews.current
  var bitmap by remember(file.uriString, hiddenPreviews) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(file.uriString, hiddenPreviews) {
    if (!hiddenPreviews && (file.isImage || file.isVideo)) {
      bitmap = withContext(Dispatchers.IO) {
        runCatching {
          context.contentResolver.loadThumbnail(
            Uri.parse(file.uriString),
            Size(160, 160),
            null
          )
        }.getOrNull()
      }
    }
  }

  val fallbackIcon = when {
    file.isImage -> Icons.Outlined.Image
    file.isVideo -> Icons.Outlined.VideoFile
    file.isAudio -> Icons.Outlined.AudioFile
    file.isApk || file.isArchive -> Icons.Outlined.FolderZip
    else -> Icons.AutoMirrored.Outlined.InsertDriveFile
  }

  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(8.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant),
    contentAlignment = Alignment.Center
  ) {
    val loaded = bitmap
    if (loaded != null) {
      Image(
        bitmap = loaded.asImageBitmap(),
        contentDescription = file.displayName,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size)
      )
    } else {
      Icon(
        imageVector = fallbackIcon,
        contentDescription = file.mimeType,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp)
      )
    }
  }
}

@Composable
fun MonoMetricChip(
  label: String,
  value: String,
  accent: Color = MaterialTheme.colorScheme.onBackground,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceVariant
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style = DiskPrismMonoStyle.copy(
          fontSize = MaterialTheme.typography.titleSmall.fontSize,
          fontWeight = FontWeight.SemiBold
        ),
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

@Composable
fun FlatInfoBanner(
  title: String,
  body: String,
  accentColor: Color,
  containerColor: Color,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(10.dp),
    color = containerColor,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .width(3.dp)
          .height(36.dp)
          .background(accentColor, RoundedCornerShape(2.dp))
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (actionLabel != null && onAction != null) {
        Surface(
          onClick = onAction,
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
        ) {
          Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelLarge,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
          )
        }
      }
    }
  }
}
