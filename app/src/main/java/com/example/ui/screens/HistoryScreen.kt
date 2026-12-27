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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.engine.TimelineAnalyzer
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.core.model.HistoryView
import com.example.core.model.TimelineMonthCell
import com.example.ui.DiskPrismUiState
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.FlatSectionCard
import com.example.ui.theme.DiskPrismMonoStyle
import kotlin.math.abs

@Composable
fun HistoryScreen(
  state: DiskPrismUiState,
  onSelectView: (HistoryView) -> Unit,
  onRestore: (HistoryEntry) -> Unit,
  modifier: Modifier = Modifier
) {
  Column(modifier = modifier.fillMaxSize()) {
    SingleChoiceSegmentedButtonRow(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
      HistoryView.entries.forEachIndexed { idx, view ->
        SegmentedButton(
          selected = state.historyView == view,
          onClick = { onSelectView(view) },
          shape = SegmentedButtonDefaults.itemShape(idx, HistoryView.entries.size),
          modifier = Modifier.testTag("history_view_${view.name.lowercase()}")
        ) {
          Text(view.label, maxLines = 1)
        }
      }
    }

    when (state.historyView) {
      HistoryView.RECEIPTS -> ReceiptsContent(state.history, state.isReadOnlyReview, onRestore)
      HistoryView.GROWTH -> GrowthContent(state)
      HistoryView.TIMELINE -> TimelineContent(state)
    }
  }
}

@Composable
private fun ReceiptsContent(
  history: List<HistoryEntry>,
  isReadOnlyReview: Boolean,
  onRestore: (HistoryEntry) -> Unit
) {
  if (history.isEmpty()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
      Spacer(modifier = Modifier.height(12.dp))
      Text("No cleanup receipts yet", style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Confirmed Trash moves, permanent document deletes, cancellations, and interrupted operations appear here.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(
        text = "Reported bytes moved to Android Trash are shown separately from measured free-space change.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    items(history, key = { it.id }) { entry ->
      val accent = when (entry.outcome) {
        HistoryOutcome.TRASHED, HistoryOutcome.RESTORED, HistoryOutcome.CACHE_CLEARED -> MaterialTheme.colorScheme.secondary
        HistoryOutcome.PERMANENTLY_DELETED, HistoryOutcome.FAILED -> MaterialTheme.colorScheme.error
        HistoryOutcome.PENDING_RECONCILE, HistoryOutcome.SKIPPED -> MaterialTheme.colorScheme.tertiary
        HistoryOutcome.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
      }
      val icon = when (entry.outcome) {
        HistoryOutcome.TRASHED -> Icons.Outlined.RestoreFromTrash
        HistoryOutcome.PERMANENTLY_DELETED -> Icons.Outlined.DeleteForever
        HistoryOutcome.RESTORED, HistoryOutcome.CACHE_CLEARED -> Icons.Outlined.CheckCircle
        HistoryOutcome.PENDING_RECONCILE -> Icons.Outlined.SyncProblem
        else -> Icons.Outlined.ErrorOutline
      }
      FlatSectionCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(entry.summary, style = MaterialTheme.typography.titleSmall)
              Text(ByteFormat.formatRelativeDate(entry.timestampMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(entry.outcome.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = accent)
          }
          Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          if (entry.reportedBytes > 0L) {
            Text(
              "Reported: ${ByteFormat.format(entry.reportedBytes)}",
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize)
            )
          }
          if (entry.outcome == HistoryOutcome.TRASHED && entry.restorableUris.isNotEmpty()) {
            OutlinedButton(
              onClick = { onRestore(entry) },
              enabled = !isReadOnlyReview,
              modifier = Modifier.heightIn(min = 48.dp),
              shape = RoundedCornerShape(10.dp)
            ) {
              Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (isReadOnlyReview) "Restore disabled (read-only)"
                else stringResource(R.string.action_restore)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GrowthContent(state: DiskPrismUiState) {
  val report = state.latestGrowthReport
  if (report == null) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text("Need two completed scans", style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Run another scan later to compare additions and removals with diverging bars. Removing folder access is never counted as cleaned space.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    return
  }

  val maxMag = report.rows.maxOfOrNull { abs(it.netBytes) }?.coerceAtLeast(1L) ?: 1L
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(report.summarySentence, style = MaterialTheme.typography.titleMedium)
      Text(
        text = "Comparing ${ByteFormat.formatRelativeDate(report.olderScanMs)} → ${ByteFormat.formatRelativeDate(report.newerScanMs)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    report.scopeWarning?.let { warning ->
      item {
        FlatInfoBanner(
          title = "Scope changed between scans",
          body = warning,
          accentColor = MaterialTheme.colorScheme.tertiary,
          containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
      }
    }

    items(report.rows, key = { it.label }) { row ->
      val frac = (abs(row.netBytes).toFloat() / maxMag.toFloat()).coerceIn(0.04f, 1f)
      val barColor = if (row.isScopeChangeWarning) MaterialTheme.colorScheme.tertiary
      else if (row.netBytes > 0L) MaterialTheme.colorScheme.primary
      else MaterialTheme.colorScheme.secondary

      FlatSectionCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(row.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(
              text = if (row.netBytes > 0L) "+${ByteFormat.format(row.netBytes)}" else "-${ByteFormat.format(-row.netBytes)}",
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
              color = barColor
            )
          }
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant)
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(frac)
                .height(8.dp)
                .background(barColor)
            )
          }
          if (row.note.isNotBlank()) {
            Text(row.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
          }
        }
      }
    }

    report.forecastSentence?.let { forecast ->
      item {
        FlatInfoBanner(
          title = "Trend forecast (assumption-gated)",
          body = forecast,
          accentColor = MaterialTheme.colorScheme.secondary,
          containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineContent(state: DiskPrismUiState) {
  val files = state.scanResult?.distinctFiles.orEmpty()
  if (files.isEmpty()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text("No scan timeline yet", style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Run a scan to view month-by-month storage totals. Modification dates are always labeled honestly.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    return
  }

  val years = remember(files) { TimelineAnalyzer.availableYears(files) }
  var selectedYear by remember(years) { mutableIntStateOf(years.firstOrNull() ?: 2026) }
  val cells = remember(files, selectedYear) { TimelineAnalyzer.buildYearGrid(files, selectedYear) }
  val maxCell = cells.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
  var selectedCell by remember(cells) { mutableStateOf<TimelineMonthCell?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    if (years.isNotEmpty()) {
      item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          years.forEach { y ->
            FilterChip(
              selected = selectedYear == y,
              onClick = { selectedYear = y; selectedCell = null },
              label = { Text(y.toString()) }
            )
          }
        }
      }
    }

    item {
      Text(
        text = "Uses capture dates when reliable, otherwise modification dates. Age never implies last use.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    // Accessible month heatmap list
    items(cells, key = { "${it.year}_${it.month}" }) { cell ->
      val intensity = (cell.totalBytes.toFloat() / maxCell.toFloat()).coerceIn(0f, 1f)
      Surface(
        onClick = { selectedCell = if (selectedCell?.label == cell.label) null else cell },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
          1.dp,
          if (selectedCell?.label == cell.label) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Box(
            modifier = Modifier
              .size(20.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(
                if (cell.totalBytes == 0L) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f + 0.8f * intensity)
              )
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(cell.label, style = MaterialTheme.typography.bodyMedium)
            Text(
              text = "${cell.fileCount} files · ${if (cell.usesCaptureDate) "Captured" else "Modified"}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Text(
            text = ByteFormat.format(cell.totalBytes),
            style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
          )
        }
      }
    }

    selectedCell?.let { cell ->
      if (cell.topFiles.isNotEmpty()) {
        item {
          Text("Largest in ${cell.label}", style = MaterialTheme.typography.titleSmall)
        }
        items(cell.topFiles, key = { it.uriString }) { f ->
          FlatSectionCard {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(f.displayName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
              Text(
                ByteFormat.format(f.sizeBytes),
                style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize)
              )
            }
          }
        }
      }
    }
  }
}
