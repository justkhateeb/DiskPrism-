package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.ByteFormat
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.model.MediaAccessLevel
import com.example.core.model.MediaTypeBucket
import com.example.core.model.ScanMode
import com.example.core.model.TreemapNode
import com.example.ui.DiskPrismUiState
import com.example.ui.components.DiskPrismPrimaryButton
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.SlimCapacityBar
import com.example.ui.components.SquarifiedTreemapCanvas
import com.example.ui.theme.DiskPrismMonoStyle
import com.example.ui.theme.LocalDiskPrismColors

/**
 * First-20-seconds Overview designed cleanly for compact 360 dp widths AND wide screens:
 * - Volume selector + last successful scan timestamp
 * - 40 sp tabular free space + 16 sp total capacity + slim used/free bar
 * - "Scanned files" + byte count directly above interactive squarified Map (~40% height)
 * - Labeled legend + 1-sentence largest finding explanation
 * - One anchored 56 dp primary button adapting to state:
 *   Choose folders -> Deep scan -> Review findings
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
  state: DiskPrismUiState,
  onSelectVolume: (String) -> Unit,
  onChooseFolders: () -> Unit,
  onPickFiles: () -> Unit,
  onGrantMedia: () -> Unit,
  onDeepScan: (ScanMode) -> Unit,
  onOpenCustomScan: () -> Unit,
  onReviewFindings: () -> Unit,
  onTapMapNode: (TreemapNode) -> Unit,
  onLongPressMapNode: (TreemapNode) -> Unit,
  onOpenStorageSettings: () -> Unit,
  onResumeScanView: () -> Unit,
  modifier: Modifier = Modifier
) {
  val extra = LocalDiskPrismColors.current
  val volume = state.activeVolume
  val result = state.scanResult
  val accessibleBytes = result?.totalAccessibleBytes ?: 0L

  val primaryLabel: String
  val primaryIcon: androidx.compose.ui.graphics.vector.ImageVector
  val primaryAction: () -> Unit
  when {
    !state.hasAnyAccess -> {
      primaryLabel = "Choose folders"
      primaryIcon = Icons.Outlined.CreateNewFolder
      primaryAction = onChooseFolders
    }
    result == null -> {
      primaryLabel = "Deep scan"
      primaryIcon = Icons.Outlined.Radar
      primaryAction = { onDeepScan(ScanMode.DEEP) }
    }
    else -> {
      primaryLabel = "Review findings"
      primaryIcon = Icons.Outlined.CleaningServices
      primaryAction = onReviewFindings
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Volume selector + last successful scan time
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (state.volumes.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              state.volumes.forEach { vol ->
                FilterChip(
                  selected = vol.id == volume?.id,
                  onClick = { onSelectVolume(vol.id) },
                  leadingIcon = {
                    Icon(
                      imageVector = if (vol.isRemovable) Icons.Outlined.SdStorage else Icons.Outlined.Storage,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp)
                    )
                  },
                  label = { Text(vol.label, maxLines = 1) }
                )
              }
            }
          } else if (volume != null) {
            Text(
              text = "${volume.label} · ${
                result?.let { "Scanned ${ByteFormat.formatRelativeDate(it.lastScanMs)}" }
                  ?: state.lastPersistedSummary?.let { "Indexed ${ByteFormat.formatRelativeDate(it.lastScanMs)}" }
                  ?: "Not scanned yet"
              }",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      // 40 sp tabular free space + 16 sp capacity + slim bar
      if (volume != null) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = ByteFormat.format(volume.freeBytes),
                style = DiskPrismMonoStyle.copy(
                  fontSize = 40.sp,
                  lineHeight = 44.sp,
                  fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = "free",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Bottom).padding(bottom = 5.dp)
              )
            }
            Text(
              text = "${ByteFormat.format(volume.totalBytes)} total capacity · ${
                if (result != null) "${ByteFormat.format(accessibleBytes)} accessible"
                else "Accessible share shown after scan"
              }",
              style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            SlimCapacityBar(
              usedBytes = volume.usedBytes,
              accessibleBytes = if (volume.isPrimary) accessibleBytes else 0L,
              totalBytes = volume.totalBytes
            )
          }
        }
      }

      // Running scan banner keeping previous map visible
      if (state.scanProgress.isActive) {
        item {
          FlatInfoBanner(
            title = "${state.scanProgress.scanMode.label} · ${state.scanProgress.stage.label}",
            body = "${state.scanProgress.filesExamined} examined · ${ByteFormat.format(state.scanProgress.bytesRead)} read. Previous map stays visible below.",
            accentColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            actionLabel = "View",
            onAction = onResumeScanView
          )
        }
      }

      // Partial access hint
      if (state.permissionState.isApi34Partial) {
        item {
          FlatInfoBanner(
            title = "Partial photo & video access",
            body = "Only selected media and picked folders are included in scans.",
            accentColor = MaterialTheme.colorScheme.secondary,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            actionLabel = "Adjust",
            onAction = onGrantMedia
          )
        }
      }

      // Interactive squarified Map (~40% height) with "Scanned files" header directly above
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Scanned files",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = if (result != null) {
                "${ByteFormat.format(result.totalAccessibleBytes)} · ${result.scannedFileCount} items"
              } else {
                "Waiting for scope"
              },
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          if (result != null) {
            SquarifiedTreemapCanvas(
              nodes = result.rootTreemap.children,
              selectedUris = state.selectedUrisForCleanup,
              previewCleanupActive = state.previewCleanupEnabled,
              onTapNode = onTapMapNode,
              onLongPressNode = onLongPressMapNode,
              modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .testTag("overview_treemap")
            )

            // Labeled category legend
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              listOf(
                MediaTypeBucket.VIDEO,
                MediaTypeBucket.IMAGE,
                MediaTypeBucket.AUDIO,
                MediaTypeBucket.DOCUMENT,
                MediaTypeBucket.ARCHIVE_APK
              ).forEach { bucket ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(9.dp)
                      .clip(RoundedCornerShape(2.dp))
                      .background(extra.colorForBucket(bucket))
                  )
                  Text(
                    text = bucket.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }

            // One evidence-based sentence explaining the largest finding
            Text(
              text = DiskPrismAnalyzer.largestFindingSentence(result),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
          } else {
            Surface(
              onClick = onChooseFolders,
              modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Icon(
                  Icons.Outlined.CreateNewFolder,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                  text = "Where did my space go?",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = "Grant read-only access to folders or media. DiskPrism never guesses Android OS sizes or invents junk counts.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        }
      }

      // Secondary controls below the fold on compact 360 dp screens
      item {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Scan scope & modes",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = onChooseFolders,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("pick_folder_chip"),
              shape = RoundedCornerShape(10.dp)
            ) {
              Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (state.selectedSafTreeUris.isEmpty()) "Folders"
                else "Folders (${state.selectedSafTreeUris.size})"
              )
            }
            OutlinedButton(
              onClick = onPickFiles,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("pick_files_chip"),
              shape = RoundedCornerShape(10.dp)
            ) {
              Text(
                if (state.selectedSafFileUris.isEmpty()) "Files"
                else "Files (${state.selectedSafFileUris.size})"
              )
            }
            OutlinedButton(
              onClick = onGrantMedia,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("grant_media_chip"),
              shape = RoundedCornerShape(10.dp)
            ) {
              Icon(Icons.Outlined.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (state.permissionState.mediaAccess == MediaAccessLevel.NONE) "Media access"
                else "Media"
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = { onDeepScan(ScanMode.QUICK) },
              enabled = state.hasAnyAccess,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              shape = RoundedCornerShape(10.dp)
            ) {
              Text("Quick scan", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onOpenCustomScan,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              shape = RoundedCornerShape(10.dp)
            ) {
              Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Custom", maxLines = 1)
            }
          }

          OutlinedButton(
            onClick = onOpenStorageSettings,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("android_storage_settings_button"),
            shape = RoundedCornerShape(10.dp)
          ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Android storage settings")
          }
        }
      }
    }

    // Anchored single dominant 56 dp primary button
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
      DiskPrismPrimaryButton(
        text = primaryLabel,
        icon = primaryIcon,
        onClick = primaryAction,
        testTag = "deep_scan_button"
      )
    }
  }
}
