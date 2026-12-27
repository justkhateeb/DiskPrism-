package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.engine.ByteFormat
import com.example.core.model.ExploreView
import com.example.core.model.HistoryView
import com.example.core.model.MapGrouping
import com.example.core.model.ScannedFile
import com.example.core.model.SortOption
import com.example.core.model.TreemapNode
import com.example.ui.DiskPrismUiState
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.FlatSectionCard
import com.example.ui.components.OfflineFileThumbnail
import com.example.ui.components.SquarifiedTreemapCanvas
import com.example.ui.components.SunburstRingsView
import com.example.ui.theme.DiskPrismMonoStyle

/**
 * Explore hosts Map (squarified treemap + Before/Preview cleanup), Rings (3-ring sunburst),
 * and List (deterministic local search chips + sorting + multiselect + explicit open/share).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
  state: DiskPrismUiState,
  onSelectView: (ExploreView) -> Unit,
  onSetGrouping: (MapGrouping) -> Unit,
  onDrillDown: (TreemapNode) -> Unit,
  onPopBreadcrumb: (Int?) -> Unit,
  onTogglePreview: (Boolean) -> Unit,
  onSearchChange: (String) -> Unit,
  onRemoveChip: (String) -> Unit,
  onSetSort: (SortOption) -> Unit,
  onToggleFileSelect: (ScannedFile) -> Unit,
  onInspectFile: (ScannedFile) -> Unit,
  onOpenReview: () -> Unit,
  onClearSelection: () -> Unit,
  onJumpToHistoryView: (HistoryView) -> Unit,
  onStartScan: () -> Unit,
  modifier: Modifier = Modifier
) {
  val result = state.scanResult
  val plan = state.selectedReviewPlan

  if (result == null) {
    Column(
      modifier = modifier
        .fillMaxSize()
        .padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(
        Icons.Outlined.Folder,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(40.dp)
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text("Explore storage visually", style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Run a Quick or Deep scan first to inspect Map, Rings, and searchable List views.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(16.dp))
      Button(
        onClick = onStartScan,
        modifier = Modifier
          .height(48.dp)
          .testTag("explore_empty_scan_button"),
        shape = RoundedCornerShape(12.dp)
      ) {
        Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Deep scan")
      }
    }
    return
  }

  Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      // View switcher (Map / Rings / List)
      SingleChoiceSegmentedButtonRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 10.dp)
      ) {
        ExploreView.entries.forEachIndexed { idx, view ->
          SegmentedButton(
            selected = state.exploreView == view,
            onClick = { onSelectView(view) },
            shape = SegmentedButtonDefaults.itemShape(idx, ExploreView.entries.size),
            modifier = Modifier.testTag("explore_view_${view.name.lowercase()}")
          ) {
            Text(view.label, maxLines = 1)
          }
        }
      }

      when (state.exploreView) {
        ExploreView.MAP -> {
          val current = state.currentTreemapNode ?: result.rootTreemap
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
              start = 20.dp,
              end = 20.dp,
              top = 4.dp,
              bottom = if (plan != null) 96.dp else 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            // Grouping + Breadcrumb + Preview cleanup toggle
            item {
              FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                MapGrouping.entries.forEach { g ->
                  FilterChip(
                    selected = state.mapGrouping == g,
                    onClick = { onSetGrouping(g) },
                    label = { Text(g.label) }
                  )
                }
              }
            }

            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  if (state.mapBreadcrumbIds.isNotEmpty()) {
                    IconButton(onClick = { onPopBreadcrumb(null) }) {
                      Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zoom out")
                    }
                  }
                  Column {
                    Text(
                      text = current.name,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = "${ByteFormat.format(current.sizeBytes)} · ${current.fileCount} items (matches list)",
                      style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text("Preview", style = MaterialTheme.typography.labelSmall)
                  Switch(
                    checked = state.previewCleanupEnabled,
                    onCheckedChange = onTogglePreview,
                    modifier = Modifier
                      .semantics { contentDescription = "Toggle preview cleanup mode" }
                      .testTag("preview_cleanup_switch")
                  )
                }
              }
            }

            if (state.previewCleanupEnabled) {
              item {
                FlatInfoBanner(
                  title = "Preview cleanup active (zero writes)",
                  body = if (plan != null) {
                    "Selected: ${ByteFormat.format(plan.totalBytes)}. Immediate permanent effect: ${ByteFormat.format(plan.expectedImmediateFreeBytes)}. Potential eventual savings after Trash empty: ${ByteFormat.format(plan.potentialEventualSavingsBytes)}."
                  } else {
                    "Select items in List or Clean to preview empty outlined regions while keeping layout stable."
                  },
                  accentColor = MaterialTheme.colorScheme.primary,
                  containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
              }
            }

            item {
              SquarifiedTreemapCanvas(
                nodes = current.children,
                selectedUris = state.selectedUrisForCleanup,
                previewCleanupActive = state.previewCleanupEnabled,
                onTapNode = onDrillDown,
                onLongPressNode = { node ->
                  val match = result.distinctFiles.firstOrNull { it.uriString == node.sampleUri }
                  if (match != null) onInspectFile(match)
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(320.dp)
              )
            }

            // Deep links to Growth & Timeline in History
            item {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = { onJumpToHistoryView(HistoryView.GROWTH) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Text("View Growth", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { onJumpToHistoryView(HistoryView.TIMELINE) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Text("View Timeline", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }

            // Accessible equivalent list matching Map totals exactly
            item {
              Text(
                text = "Equivalent list",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            items(current.children, key = { it.id }) { node ->
              Surface(
                onClick = { onDrillDown(node) },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(node.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${node.fileCount} files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        ExploreView.RINGS -> {
          val current = state.currentTreemapNode ?: result.rootTreemap
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            if (state.mapBreadcrumbIds.isNotEmpty()) {
              item {
                OutlinedButton(
                  onClick = { onPopBreadcrumb(null) },
                  modifier = Modifier.height(48.dp)
                ) {
                  Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Zoom out")
                }
              }
            }
            item {
              SunburstRingsView(
                root = current,
                onSelectNode = onDrillDown
              )
            }
          }
        }

        ExploreView.LIST -> {
          val files = state.filteredAndSortedFiles
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
              start = 20.dp,
              end = 20.dp,
              top = 4.dp,
              bottom = if (plan != null) 96.dp else 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            item {
              OutlinedTextField(
                value = state.searchText,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("videos over 500 MB") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("local_search_input")
              )
            }

            if (state.activeSearchChips.isNotEmpty() || state.parsedSearch.unrecognizedTokens.isNotEmpty()) {
              item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.activeSearchChips.forEach { chip ->
                      InputChip(
                        selected = true,
                        onClick = { onRemoveChip(chip.id) },
                        label = { Text(chip.label) },
                        trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove ${chip.label}") }
                      )
                    }
                  }
                  if (state.parsedSearch.unrecognizedTokens.isNotEmpty()) {
                    Text(
                      text = "Ignored unrecognized token(s): ${state.parsedSearch.unrecognizedTokens.joinToString(", ")}. Try phrases like \"videos over 500 MB\" or \"duplicates in Downloads\".",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.tertiary
                    )
                  }
                }
              }
            }

            item {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SortOption.entries.forEach { sort ->
                  FilterChip(
                    selected = state.listSortOption == sort,
                    onClick = { onSetSort(sort) },
                    label = { Text(sort.label) }
                  )
                }
              }
            }

            item {
              Text(
                text = "${files.size} file(s) · ${ByteFormat.format(files.sumOf { it.sizeBytes })}",
                style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            items(files, key = { it.uriString }) { file ->
              val isSelected = file.uriString in state.selectedUrisForCleanup
              FlatSectionCard(onClick = { onInspectFile(file) }) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  OfflineFileThumbnail(file = file, size = 46.dp)
                  Column(modifier = Modifier.weight(1f)) {
                    Text(file.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      text = buildString {
                        append(file.relativeFolder)
                        if (file.duplicateGroupSize >= 2) append(" · ${file.duplicateGroupSize} copies")
                      },
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = buildString {
                        append(ByteFormat.format(file.sizeBytes))
                        if (file.durationMs > 0L) append(" · ${ByteFormat.formatDuration(file.durationMs)}")
                        if (file.bytesPerMinute > 0L) append(" · ${ByteFormat.format(file.bytesPerMinute)}/m")
                      },
                      style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                      color = MaterialTheme.colorScheme.onBackground
                    )
                  }
                  Checkbox(
                    checked = isSelected,
                    enabled = file.supportsTrash || file.isWritable,
                    onCheckedChange = { onToggleFileSelect(file) },
                    modifier = Modifier.semantics {
                      contentDescription = "Select ${file.displayName} for review"
                    }
                  )
                }
              }
            }
          }
        }
      }
    }

    // Sticky selection bar above system insets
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
            .padding(horizontal = 20.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${plan.distinctItemCount} selected · ${ByteFormat.format(plan.totalBytes)}",
              style = DiskPrismMonoStyle.copy(fontWeight = FontWeight.SemiBold, fontSize = MaterialTheme.typography.titleSmall.fontSize)
            )
            TextButton(onClick = onClearSelection, contentPadding = PaddingValues(0.dp)) {
              Text("Clear", style = MaterialTheme.typography.labelSmall)
            }
          }
          Button(
            onClick = onOpenReview,
            modifier = Modifier.height(48.dp),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text("Review")
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileInspectSheet(
  file: ScannedFile,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        OfflineFileThumbnail(file = file, size = 60.dp)
        Column(modifier = Modifier.weight(1f)) {
          Text(file.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(file.relativeFolder, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Text("Size: ${ByteFormat.formatExact(file.sizeBytes)}", style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize))
      Text("Date (${file.dateSourceLabel}): ${ByteFormat.formatRelativeDate(file.lastModifiedMs)}", style = MaterialTheme.typography.bodySmall)
      Text("MIME: ${file.mimeType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (file.durationMs > 0L) {
        Text("Duration: ${ByteFormat.formatDuration(file.durationMs)} · ${ByteFormat.format(file.bytesPerMinute)}/min", style = MaterialTheme.typography.bodySmall)
      }
      if (file.blake3Hex != null) {
        Text("BLAKE3: ${file.blake3Hex.take(24)}…", style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize))
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedButton(
          onClick = {
            val intent = Intent(Intent.ACTION_VIEW).apply {
              setDataAndType(Uri.parse(file.uriString), file.mimeType)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(intent) }
          },
          modifier = Modifier.weight(1f).height(48.dp),
          shape = RoundedCornerShape(10.dp)
        ) {
          Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Open")
        }
        OutlinedButton(
          onClick = {
            val intent = Intent(Intent.ACTION_SEND).apply {
              type = file.mimeType
              putExtra(Intent.EXTRA_STREAM, Uri.parse(file.uriString))
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "Share file")) }
          },
          modifier = Modifier.weight(1f).height(48.dp),
          shape = RoundedCornerShape(10.dp)
        ) {
          Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Share")
        }
      }
    }
  }
}
