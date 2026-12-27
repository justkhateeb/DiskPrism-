package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.ScanProgress
import com.example.core.model.ScanStage
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.FlatSectionCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.theme.DiskPrismMonoStyle

@Composable
fun ScanScreen(
  progress: ScanProgress,
  onTogglePause: () -> Unit,
  onCancel: () -> Unit,
  onViewResults: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  val isDone = progress.stage == ScanStage.COMPLETED ||
    progress.stage == ScanStage.CANCELLED ||
    progress.stage == ScanStage.FAILED

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        IconButton(onClick = onBack) {
          Icon(
            Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_back)
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Read-only deep scan",
            style = MaterialTheme.typography.headlineSmall
          )
          Text(
            text = progress.scopeLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    if (progress.errorMessage != null) {
      item {
        FlatInfoBanner(
          title = "Scan interrupted",
          body = progress.errorMessage,
          accentColor = MaterialTheme.colorScheme.error,
          containerColor = MaterialTheme.colorScheme.errorContainer
        )
      }
    }

    if (progress.thermalThrottled && !isDone) {
      item {
        FlatInfoBanner(
          title = "Thermal pacing active",
          body = "Reduced from 2 concurrent readers to 1 reader to keep device temperature comfortable.",
          accentColor = MaterialTheme.colorScheme.tertiary,
          containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
      }
    }

    // Progress card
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
            Text(
              text = progress.stage.label,
              style = MaterialTheme.typography.titleMedium,
              color = if (progress.stage == ScanStage.COMPLETED) {
                MaterialTheme.colorScheme.secondary
              } else {
                MaterialTheme.colorScheme.onBackground
              }
            )
            Text(
              text = if (isDone) "${progress.elapsedMs} ms" else "${progress.activeReaders} reader${if (progress.activeReaders == 1) "" else "s"}",
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          val totalBytes = progress.totalBytesEstimate
          if (!isDone) {
            if (totalBytes != null && totalBytes > 0L) {
              val fraction = (progress.bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
              LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
              )
            } else {
              LinearProgressIndicator(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(6.dp)
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            MonoMetricChip(
              label = "Files examined",
              value = progress.filesExamined.toString(),
              modifier = Modifier.weight(1f)
            )
            MonoMetricChip(
              label = "Bytes hashed/read",
              value = ByteFormat.format(progress.bytesRead),
              modifier = Modifier.weight(1f)
            )
            MonoMetricChip(
              label = "Skipped",
              value = progress.skippedCount.toString(),
              accent = if (progress.skippedCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.weight(0.75f)
            )
          }

          Text(
            text = "Zero writes are performed during scan. Streams are closed immediately on cancellation.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (!isDone) {
              OutlinedButton(
                onClick = onTogglePause,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("scan_pause_button"),
                shape = RoundedCornerShape(8.dp)
              ) {
                Icon(
                  imageVector = if (progress.isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                  contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (progress.isPaused) stringResource(R.string.action_resume) else stringResource(R.string.action_pause))
              }
              OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("scan_cancel_button"),
                shape = RoundedCornerShape(8.dp)
              ) {
                Icon(Icons.Outlined.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_cancel))
              }
            }
          }

          if (isDone || progress.partialResultsReady) {
            Button(
              onClick = onViewResults,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("scan_view_results_button"),
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(
                if (isDone) stringResource(R.string.action_view_results)
                else "View partial results"
              )
            }
          }
        }
      }
    }

    // Completed stages log
    if (progress.completedStages.isNotEmpty()) {
      item {
        Text(
          text = "Completed stages",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      items(progress.completedStages) { line ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary
          )
          Text(line, style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    // Skipped items sample
    if (progress.skippedSample.isNotEmpty()) {
      item {
        Text(
          text = "Recent skipped items",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      items(progress.skippedSample) { skipped ->
        FlatSectionCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(skipped.name, style = MaterialTheme.typography.bodyMedium)
            Text(
              skipped.reason,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }
  }
}
