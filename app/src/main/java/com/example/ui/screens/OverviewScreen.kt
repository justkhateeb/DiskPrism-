package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.MediaAccessLevel
import com.example.core.model.SortOption
import com.example.core.model.TreemapNode
import com.example.core.model.VolumeInfo
import com.example.ui.DiskPrismUiState
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.FlatSectionCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.components.SegmentedUsageBar
import com.example.ui.components.UsageSegment
import com.example.ui.theme.DiskPrismMonoStyle
import com.example.ui.theme.LocalDiskPrismColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
  state: DiskPrismUiState,
  onDeepScan: () -> Unit,
  onRequestMediaAccess: () -> Unit,
  onPickFolder: () -> Unit,
  onPickFiles: () -> Unit,
  onOpenExplorer: (String?) -> Unit,
  onOpenStorageSettings: () -> Unit,
  onResumeScanView: () -> Unit,
  modifier: Modifier = Modifier
) {
  val extra = LocalDiskPrismColors.current
  val primaryVolume = state.volumes.firstOrNull { it.isPrimary } ?: state.volumes.firstOrNull()
  val breakdown = state.scanResult?.breakdown

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Low storage banner when free < 10%
    if (primaryVolume != null && primaryVolume.isLowStorage) {
      item {
        FlatInfoBanner(
          title = "Low device storage",
          body = "Only ${ByteFormat.format(primaryVolume.freeBytes)} free on ${primaryVolume.label}. Run a read-only Deep scan to review safe options.",
          accentColor = MaterialTheme.colorScheme.tertiary,
          containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
      }
    }

    // Partial or missing permission callout
    if (state.permissionState.mediaAccess == MediaAccessLevel.NONE &&
      state.selectedSafTreeUris.isEmpty() &&
      state.selectedSafFileUris.isEmpty()
    ) {
      item {
        FlatInfoBanner(
          title = "Choose what DiskPrism can inspect",
          body = "Start with the system folder or file picker, or grant read-only media access. No internet or all-files access is requested.",
          accentColor = MaterialTheme.colorScheme.primary,
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          actionLabel = "Pick folder",
          onAction = onPickFolder
        )
      }
    } else if (state.permissionState.isApi34Partial) {
      item {
        FlatInfoBanner(
          title = "Partial photo & video access",
          body = "Android 14+ limited access is active. Only selected photos, videos, and picked folders will be scanned.",
          accentColor = MaterialTheme.colorScheme.secondary,
          containerColor = MaterialTheme.colorScheme.secondaryContainer,
          actionLabel = "Adjust",
          onAction = onRequestMediaAccess
        )
      }
    }

    // Active scan shortcut if user stepped back
    if (state.scanProgress.isActive) {
      item {
        FlatInfoBanner(
          title = "Scan in progress · ${state.scanProgress.stage.label}",
          body = "${state.scanProgress.filesExamined} files examined · ${ByteFormat.format(state.scanProgress.bytesRead)} read",
          accentColor = MaterialTheme.colorScheme.primary,
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          actionLabel = "View",
          onAction = onResumeScanView
        )
      }
    }

    // Device Volumes card(s)
    items(state.volumes, key = { it.id }) { volume ->
      VolumeOverviewCard(
        volume = volume,
        accessibleBytes = if (volume.isPrimary) breakdown?.accessibleTotalBytes ?: 0L else 0L,
        hasScan = state.scanResult != null,
        segments = if (volume.isPrimary) {
          buildSegmentsForVolume(volume, breakdown, extra)
        } else {
          listOf(
            UsageSegment("used_${volume.id}", "Used", volume.usedBytes, extra.systemUnscanned),
            UsageSegment("free_${volume.id}", "Free", volume.freeBytes, extra.freeSpace)
          )
        },
        onSegmentTap = { seg ->
          if (state.scanResult != null) {
            onOpenExplorer(seg.id)
          }
        }
      )
    }

    // Scope & Primary Action Card (one-handed ergonomic primary CTA: Deep scan)
    item {
      FlatSectionCard {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Scan scope",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
              )
              val lastScanText = state.scanResult?.let {
                "Last scan ${ByteFormat.formatRelativeDate(it.lastScanMs)} · ${it.scannedFileCount} distinct items"
              } ?: state.lastPersistedSummary?.let {
                "Last scan ${ByteFormat.formatRelativeDate(it.lastScanMs)} · ${it.scannedFileCount} items indexed"
              } ?: "Not scanned yet"
              Text(
                text = lastScanText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            ScopeChip(
              label = stringResource(R.string.action_pick_folder),
              count = state.selectedSafTreeUris.size,
              icon = Icons.Outlined.CreateNewFolder,
              onClick = onPickFolder,
              testTag = "pick_folder_chip"
            )
            ScopeChip(
              label = stringResource(R.string.action_pick_files),
              count = state.selectedSafFileUris.size,
              icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
              onClick = onPickFiles,
              testTag = "pick_files_chip"
            )
            ScopeChip(
              label = if (state.permissionState.mediaAccess == MediaAccessLevel.NONE) {
                "Grant media"
              } else {
                state.permissionState.mediaAccess.label
              },
              count = 0,
              icon = Icons.Outlined.PermMedia,
              onClick = onRequestMediaAccess,
              testTag = "grant_media_chip"
            )
          }

          Button(
            onClick = onDeepScan,
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("deep_scan_button"),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary
            )
          ) {
            Icon(
              imageVector = Icons.Outlined.Radar,
              contentDescription = null,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.action_deep_scan),
              style = MaterialTheme.typography.labelLarge
            )
          }

          if (state.scanResult != null) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              MonoMetricChip(
                label = "Confirmed duplicates",
                value = ByteFormat.format(state.scanResult.confirmedDuplicateSavingsBytes),
                accent = extra.duplicates,
                modifier = Modifier.weight(1f)
              )
              MonoMetricChip(
                label = "Aliases collapsed",
                value = state.scanResult.aliasDeduplicatedCount.toString(),
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
              )
            }
          }
        }
      }
    }

    // Accessible vs Device storage honesty note + Explore / Android Settings links
    item {
      FlatSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = stringResource(R.string.disclaimer_accessible_only),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (state.scanResult != null) {
              OutlinedButton(
                onClick = { onOpenExplorer(null) },
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("explore_folders_button"),
                shape = RoundedCornerShape(8.dp)
              ) {
                Icon(Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Explore folders", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            OutlinedButton(
              onClick = onOpenStorageSettings,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("android_storage_settings_button"),
              shape = RoundedCornerShape(8.dp)
            ) {
              Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Storage settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(8.dp)) }
  }
}

@Composable
private fun VolumeOverviewCard(
  volume: VolumeInfo,
  accessibleBytes: Long,
  hasScan: Boolean,
  segments: List<UsageSegment>,
  onSegmentTap: (UsageSegment) -> Unit
) {
  FlatSectionCard {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          Icon(
            imageVector = if (volume.isRemovable) Icons.Outlined.SdStorage else Icons.Outlined.Storage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
          )
          Text(
            text = volume.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Text(
          text = "${ByteFormat.format(volume.freeBytes)} free",
          style = DiskPrismMonoStyle.copy(
            fontSize = MaterialTheme.typography.titleSmall.fontSize,
            fontWeight = FontWeight.SemiBold
          ),
          color = if (volume.isLowStorage) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = "OS reported used: ${ByteFormat.format(volume.usedBytes)} of ${ByteFormat.format(volume.totalBytes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (hasScan && volume.isPrimary) {
          Text(
            text = "Accessible: ${ByteFormat.format(accessibleBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
          )
        }
      }

      SegmentedUsageBar(
        segments = segments,
        totalBytes = volume.totalBytes,
        onSegmentTap = onSegmentTap
      )
    }
  }
}

private fun buildSegmentsForVolume(
  volume: VolumeInfo,
  breakdown: com.example.core.model.StorageBreakdown?,
  extra: com.example.ui.theme.DiskPrismExtraColors
): List<UsageSegment> {
  if (breakdown == null) {
    return listOf(
      UsageSegment("system", "Used (not scanned yet)", volume.usedBytes, extra.systemUnscanned),
      UsageSegment("free", "Free", volume.freeBytes, extra.freeSpace)
    )
  }
  val unscanned = (volume.usedBytes - breakdown.accessibleTotalBytes).coerceAtLeast(0L)
  return listOf(
    UsageSegment("duplicates", "Duplicates", breakdown.confirmedDuplicateBytes, extra.duplicates),
    UsageSegment("large", "Large", breakdown.largeFilesBytes, extra.largeFiles),
    UsageSegment("old", "Old/APKs", breakdown.oldFilesBytes, extra.oldFiles),
    UsageSegment("screens", "Screenshots/Msg", breakdown.screenshotsMessagingBytes, extra.screenshots),
    UsageSegment("other", "Other accessible", breakdown.otherAccessibleBytes, extra.otherAccessible),
    UsageSegment("system", "OS & other apps", unscanned, extra.systemUnscanned),
    UsageSegment("free", "Free", volume.freeBytes, extra.freeSpace)
  ).filter { it.bytes > 0L || it.id == "free" }
}

@Composable
private fun ScopeChip(
  label: String,
  count: Int,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  testTag: String
) {
  Surface(
    onClick = onClick,
    modifier = Modifier
      .height(48.dp)
      .testTag(testTag),
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp)
      )
      Text(
        text = if (count > 0) "$label ($count)" else label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/**
 * Interactive Storage Explorer: Zoomable flat treemap + sortable list equivalent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageExplorerSheet(
  rootNode: TreemapNode,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var nodeStack by remember(rootNode) { mutableStateOf(listOf(rootNode)) }
  var showListMode by remember { mutableStateOf(false) }
  var sortOption by remember { mutableStateOf(SortOption.SIZE_DESC) }
  val current = nodeStack.last()

  val sortedChildren = remember(current, sortOption) {
    when (sortOption) {
      SortOption.SIZE_DESC -> current.children.sortedByDescending { it.sizeBytes }
      SortOption.SIZE_ASC -> current.children.sortedBy { it.sizeBytes }
      SortOption.NAME_ASC -> current.children.sortedBy { it.name.lowercase() }
      SortOption.MODIFIED_OLDEST -> current.children.sortedBy { it.name.lowercase() }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          if (nodeStack.size > 1) {
            IconButton(onClick = { nodeStack = nodeStack.dropLast(1) }) {
              Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cd_back)
              )
            }
          }
          Column {
            Text(
              text = current.name,
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "${ByteFormat.format(current.sizeBytes)} · ${current.fileCount} accessible file(s)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        IconButton(
          onClick = { showListMode = !showListMode },
          modifier = Modifier.testTag("explorer_toggle_view")
        ) {
          Icon(
            imageVector = if (showListMode) Icons.Outlined.GridView else Icons.AutoMirrored.Outlined.ViewList,
            contentDescription = if (showListMode) "Switch to treemap" else "Switch to list"
          )
        }
      }

      if (!showListMode) {
        TreemapGridView(
          nodes = sortedChildren.take(12),
          totalBytes = current.sizeBytes.coerceAtLeast(1L),
          onNodeClick = { clicked ->
            if (clicked.isDirectory && clicked.children.isNotEmpty()) {
              nodeStack = nodeStack + clicked
            }
          }
        )
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          listOf(SortOption.SIZE_DESC, SortOption.SIZE_ASC, SortOption.NAME_ASC).forEach { opt ->
            FilterChip(
              selected = sortOption == opt,
              onClick = { sortOption = opt },
              label = { Text(opt.label, maxLines = 1) }
            )
          }
        }
      }

      // Always offer accessible list items beneath treemap or full list mode
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .height(if (showListMode) 360.dp else 200.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        items(sortedChildren, key = { it.id }) { node ->
          Surface(
            onClick = {
              if (node.isDirectory && node.children.isNotEmpty()) {
                nodeStack = nodeStack + node
              }
            },
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Icon(
                imageVector = if (node.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                contentDescription = null,
                tint = if (node.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = node.name,
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = if (node.isDirectory) "${node.fileCount} file(s)" else node.path,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Text(
                text = ByteFormat.format(node.sizeBytes),
                style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                color = MaterialTheme.colorScheme.onBackground
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TreemapGridView(
  nodes: List<TreemapNode>,
  totalBytes: Long,
  onNodeClick: (TreemapNode) -> Unit
) {
  val palette = listOf(
    LocalDiskPrismColors.current.largeFiles,
    LocalDiskPrismColors.current.oldFiles,
    LocalDiskPrismColors.current.duplicates,
    LocalDiskPrismColors.current.screenshots,
    LocalDiskPrismColors.current.otherAccessible
  )
  if (nodes.isEmpty()) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center
    ) {
      Text("No sized accessible entries in this folder.", style = MaterialTheme.typography.bodySmall)
    }
    return
  }

  val topRow = nodes.take(2)
  val secondRow = nodes.drop(2).take(3)
  val thirdRow = nodes.drop(5).take(4)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    TreemapRow(topRow, palette, 0, 88.dp, totalBytes, onNodeClick)
    if (secondRow.isNotEmpty()) {
      TreemapRow(secondRow, palette, 2, 64.dp, totalBytes, onNodeClick)
    }
    if (thirdRow.isNotEmpty()) {
      TreemapRow(thirdRow, palette, 5, 52.dp, totalBytes, onNodeClick)
    }
  }
}

@Composable
private fun TreemapRow(
  nodes: List<TreemapNode>,
  palette: List<Color>,
  colorOffset: Int,
  rowHeight: androidx.compose.ui.unit.Dp,
  totalBytes: Long,
  onNodeClick: (TreemapNode) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(rowHeight),
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    nodes.forEachIndexed { i, node ->
      val weight = (node.sizeBytes.toFloat() / totalBytes.toFloat()).coerceAtLeast(0.18f)
      val color = palette[(colorOffset + i) % palette.size]
      Box(
        modifier = Modifier
          .weight(weight)
          .height(rowHeight)
          .clip(RoundedCornerShape(6.dp))
          .background(color)
          .clickable(role = Role.Button) { onNodeClick(node) }
          .padding(8.dp)
          .semantics {
            contentDescription = "${node.name}, ${ByteFormat.format(node.sizeBytes)}"
          }
      ) {
        Column(
          modifier = Modifier.align(Alignment.BottomStart),
          verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
          Text(
            text = node.name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = ByteFormat.format(node.sizeBytes),
            style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1
          )
        }
      }
    }
  }
}
