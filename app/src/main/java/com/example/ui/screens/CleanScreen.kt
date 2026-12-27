package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.engine.DiskPrismAnalyzer
import com.example.core.model.CleanCategory
import com.example.core.model.FindingGroup
import com.example.core.model.ScannedFile
import com.example.ui.DiskPrismUiState
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.FlatSectionCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.components.OfflineFileThumbnail
import com.example.ui.theme.DiskPrismMonoStyle
import com.example.ui.theme.LocalDiskPrismColors

@Composable
fun CleanScreen(
  state: DiskPrismUiState,
  onStartScan: () -> Unit,
  onOpenGroup: (String) -> Unit,
  onClearCache: () -> Unit,
  onOpenReview: () -> Unit,
  onClearSelection: () -> Unit,
  modifier: Modifier = Modifier
) {
  val extra = LocalDiskPrismColors.current
  val result = state.scanResult
  val plan = state.selectedReviewPlan

  Box(modifier = modifier.fillMaxSize()) {
    if (result == null) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(
          imageVector = Icons.Outlined.CleaningServices,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "No findings yet",
          style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Run a read-only Deep scan to check for exact BLAKE3 duplicates, large videos, older downloads, and similar photos.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
          onClick = onStartScan,
          modifier = Modifier
            .height(48.dp)
            .testTag("clean_empty_scan_button"),
          shape = RoundedCornerShape(10.dp)
        ) {
          Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.action_deep_scan))
        }
      }
      return@Box
    }

    val confirmedGroups = result.findings.filter { it.category == CleanCategory.EXACT_DUPLICATES }
    val exploratoryGroups = result.findings.filter {
      it.category != CleanCategory.EXACT_DUPLICATES && it.category != CleanCategory.APP_CACHE
    }
    val cacheGroup = result.findings.firstOrNull { it.category == CleanCategory.APP_CACHE }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 12.dp,
        bottom = if (plan != null) 96.dp else 16.dp
      ),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (result.wasInterrupted) {
        item {
          FlatInfoBanner(
            title = "Showing partial scan results",
            body = "The last scan stopped early. Exact duplicates are only shown when fully verified.",
            accentColor = MaterialTheme.colorScheme.tertiary,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
          )
        }
      }

      // Summary separation metrics (strictly separating Confirmed vs Exploratory)
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          MonoMetricChip(
            label = "Confirmed duplicate savings",
            value = ByteFormat.format(result.confirmedDuplicateSavingsBytes),
            accent = extra.duplicates,
            modifier = Modifier.weight(1f)
          )
          MonoMetricChip(
            label = "Files inspected",
            value = result.scannedFileCount.toString(),
            modifier = Modifier.weight(0.75f)
          )
        }
      }

      // Free-space goal banner (ranks opportunities without auto-selecting anything)
      state.goalSummary?.let { goal ->
        item {
          FlatInfoBanner(
            title = if (goal.meetsGoal) "Goal ${state.settings.freeSpaceGoalGb} GB reachable" else "Goal ${state.settings.freeSpaceGoalGb} GB exceeds accessible items",
            body = goal.message,
            accentColor = if (goal.meetsGoal) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
            containerColor = MaterialTheme.colorScheme.surfaceVariant
          )
        }
      }

      if (result.findings.isEmpty()) {
        item {
          FlatSectionCard {
            Column(
              modifier = Modifier.padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Text("Nothing needs review", style = MaterialTheme.typography.titleMedium)
              Text(
                "No verified exact duplicates or review signals matched your current thresholds.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }

      if (confirmedGroups.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Confirmed reclaimable savings",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = "Each physical item is counted once. Zero items are pre-selected.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        items(confirmedGroups, key = { it.id }) { group ->
          val selectedCount = group.items.count { it.uriString in state.selectedUrisForCleanup }
          FindingCard(
            group = group,
            selectedCount = selectedCount,
            onClick = { onOpenGroup(group.id) }
          )
        }
      }

      if (exploratoryGroups.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Exploratory review categories",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = "Kept separate from confirmed duplicate savings. Review manually before selecting.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        items(exploratoryGroups, key = { it.id }) { group ->
          val selectedCount = group.items.count { it.uriString in state.selectedUrisForCleanup }
          FindingCard(
            group = group,
            selectedCount = selectedCount,
            onClick = { onOpenGroup(group.id) }
          )
        }
      }

      if (cacheGroup != null) {
        item {
          FlatSectionCard {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Icon(
                Icons.Outlined.Storage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(cacheGroup.title, style = MaterialTheme.typography.titleSmall)
                Text(
                  "${ByteFormat.format(cacheGroup.potentialSavingsBytes)} · ${cacheGroup.reason}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              OutlinedButton(
                onClick = onClearCache,
                enabled = !state.isReadOnlyReview,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(if (state.isReadOnlyReview) "Read-only" else "Clear")
              }
            }
          }
        }
      }
    }

    // Sticky Review Summary Bar when user explicitly selected >= 1 item
    if (plan != null) {
      Surface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${plan.distinctItemCount} selected · ${ByteFormat.format(plan.totalBytes)}",
              style = DiskPrismMonoStyle.copy(
                fontSize = MaterialTheme.typography.titleSmall.fontSize,
                fontWeight = FontWeight.SemiBold
              ),
              color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
              onClick = onClearSelection,
              contentPadding = PaddingValues(0.dp)
            ) {
              Text("Clear selection", style = MaterialTheme.typography.labelSmall)
            }
          }
          Button(
            onClick = onOpenReview,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("open_review_button"),
            shape = RoundedCornerShape(10.dp)
          ) {
            Text(stringResource(R.string.action_review_selection))
          }
        }
      }
    }
  }
}

@Composable
private fun FindingCard(
  group: FindingGroup,
  selectedCount: Int,
  onClick: () -> Unit
) {
  val extra = LocalDiskPrismColors.current
  val icon = when (group.category) {
    CleanCategory.EXACT_DUPLICATES -> Icons.Outlined.ContentCopy
    CleanCategory.LARGE_FILES -> Icons.Outlined.VideoFile
    CleanCategory.OLD_DOWNLOADS_AND_INSTALLERS -> Icons.Outlined.FolderZip
    CleanCategory.SCREENSHOTS_AND_MESSAGING -> Icons.Outlined.FolderSpecial
    CleanCategory.SIMILAR_PHOTOS -> Icons.Outlined.ImageSearch
    CleanCategory.APP_CACHE -> Icons.Outlined.Storage
  }
  val accent = when (group.category) {
    CleanCategory.EXACT_DUPLICATES -> extra.duplicates
    CleanCategory.LARGE_FILES -> extra.largeFiles
    CleanCategory.OLD_DOWNLOADS_AND_INSTALLERS -> extra.oldFiles
    CleanCategory.SCREENSHOTS_AND_MESSAGING -> extra.screenshots
    CleanCategory.SIMILAR_PHOTOS -> extra.screenshots
    CleanCategory.APP_CACHE -> MaterialTheme.colorScheme.secondary
  }
  val displayBytes = if (group.category.isConfirmedSavings) {
    group.potentialSavingsBytes
  } else {
    group.exploratoryBytes
  }
  val badgeLabel = if (group.category.isConfirmedSavings) {
    "Save ${ByteFormat.format(displayBytes)}"
  } else {
    "Review ${ByteFormat.format(displayBytes)}"
  }

  FlatSectionCard(
    onClick = onClick,
    modifier = Modifier.testTag("finding_card_${group.id}")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = group.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = group.category.title,
            style = MaterialTheme.typography.labelSmall,
            color = accent
          )
        }
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = accent.copy(alpha = 0.14f)
        ) {
          Text(
            text = badgeLabel,
            style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      Text(
        text = group.reason,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      if (group.hashPreview != null || selectedCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (group.hashPreview != null) {
            Text(
              text = "BLAKE3: ${group.hashPreview}…",
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          } else {
            Spacer(modifier = Modifier.width(1.dp))
          }
          if (selectedCount > 0) {
            Text(
              text = "$selectedCount selected",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.primary
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailSheet(
  group: FindingGroup,
  selectedUris: Set<String>,
  retainedUriOverride: String?,
  protectedFolders: List<String>,
  onToggleSelect: (ScannedFile) -> Unit,
  onSetRetained: (String) -> Unit,
  onProtectFolder: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val retained = retainedUriOverride ?: group.retainedUri
  val isExactDup = group.category == CleanCategory.EXACT_DUPLICATES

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
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(group.title, style = MaterialTheme.typography.titleLarge)
      Text(
        text = group.warningNote ?: group.reason,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .height(380.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(group.items, key = { it.uriString }) { file ->
          val isRetained = isExactDup && file.uriString == retained
          val isSelected = file.uriString in selectedUris
          val isProtected = DiskPrismAnalyzer.isProtected(file, protectedFolders)

          FlatSectionCard(
            containerColor = if (isRetained) {
              MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            } else {
              MaterialTheme.colorScheme.surfaceContainer
            }
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              OfflineFileThumbnail(file = file, size = 54.dp)

              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = file.displayName,
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = file.relativeFolder,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = ByteFormat.format(file.sizeBytes),
                    style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    color = MaterialTheme.colorScheme.onBackground
                  )
                  Text(
                    text = ByteFormat.formatRelativeDate(file.lastModifiedMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  if (file.durationMs > 0L) {
                    Icon(
                      Icons.Outlined.PlayCircleOutline,
                      contentDescription = "Video duration",
                      modifier = Modifier.size(12.dp),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                      text = ByteFormat.formatDuration(file.durationMs),
                      style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
                Row(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  if (isRetained) {
                    Text(
                      text = "Keep copy",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.secondary
                    )
                  }
                  if (isProtected) {
                    Icon(
                      Icons.Outlined.Lock,
                      contentDescription = "Protected folder",
                      modifier = Modifier.size(12.dp),
                      tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                      text = "Protected",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.secondary
                    )
                  }
                  if (!file.supportsTrash && !file.isWritable) {
                    Text(
                      text = "Review only",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  } else if (!file.supportsTrash) {
                    Text(
                      text = "Permanent only",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.error
                    )
                  }
                }
              }

              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isExactDup) {
                  RadioButton(
                    selected = isRetained,
                    onClick = { onSetRetained(file.uriString) },
                    modifier = Modifier.semantics {
                      contentDescription = "Keep ${file.displayName}"
                    }
                  )
                  Text(
                    text = "Keep",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Checkbox(
                  checked = isSelected,
                  enabled = !isRetained && !isProtected && (file.supportsTrash || file.isWritable),
                  onCheckedChange = { onToggleSelect(file) },
                  modifier = Modifier.semantics {
                    contentDescription = "Select ${file.displayName} for review"
                  }
                )
                Text(
                  text = "Review",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        }
      }

      val firstFolder = group.items.firstOrNull()?.relativeFolder
      if (!firstFolder.isNullOrBlank()) {
        OutlinedButton(
          onClick = { onProtectFolder(firstFolder) },
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
          shape = RoundedCornerShape(8.dp)
        ) {
          Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Protect folder: $firstFolder", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}
