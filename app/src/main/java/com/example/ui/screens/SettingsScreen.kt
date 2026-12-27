package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.ThemeMode
import com.example.ui.DiskPrismUiState
import com.example.ui.components.FlatSectionCard
import com.example.ui.theme.DiskPrismMonoStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  state: DiskPrismUiState,
  onThemeModeChange: (ThemeMode) -> Unit,
  onReducedMotionChange: (Boolean) -> Unit,
  onLargeThresholdChange: (Int) -> Unit,
  onOldAgeChange: (Int) -> Unit,
  onSimilarPhotosChange: (Boolean) -> Unit,
  onAddProtectedFolder: (String) -> Unit,
  onRemoveProtectedFolder: (String) -> Unit,
  onAddExcludedExt: (String) -> Unit,
  onRemoveExcludedExt: (String) -> Unit,
  onRunBenchmark: () -> Unit,
  onClearCache: () -> Unit,
  onClearHistoryAndIndex: () -> Unit,
  onOpenStorageSettings: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  var folderInput by remember { mutableStateOf("") }
  var extInput by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
          Icon(
            Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_back)
          )
        }
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
      }
    }

    // Appearance & Motion
    item {
      FlatSectionCard {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Appearance", style = MaterialTheme.typography.titleMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
              FilterChip(
                selected = state.settings.themeMode == mode,
                onClick = { onThemeModeChange(mode) },
                label = { Text(mode.label) }
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Reduced motion", style = MaterialTheme.typography.bodyMedium)
              Text(
                "Disable spring transitions for calmer updates.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Switch(
              checked = state.settings.reducedMotion,
              onCheckedChange = onReducedMotionChange
            )
          }
        }
      }
    }

    // Scan thresholds
    item {
      FlatSectionCard {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Scan thresholds", style = MaterialTheme.typography.titleMedium)
          Text(
            "Large files threshold: ${state.settings.largeFileThresholdMb} MB",
            style = MaterialTheme.typography.bodySmall
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(50, 100, 250, 500, 1000).forEach { mb ->
              FilterChip(
                selected = state.settings.largeFileThresholdMb == mb,
                onClick = { onLargeThresholdChange(mb) },
                label = { Text(if (mb == 1000) "1 GB" else "$mb MB") }
              )
            }
          }
          Text(
            "Old downloads / APK / archive age: ${state.settings.oldFileAgeDays} days",
            style = MaterialTheme.typography.bodySmall
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 60, 90, 180, 365).forEach { d ->
              FilterChip(
                selected = state.settings.oldFileAgeDays == d,
                onClick = { onOldAgeChange(d) },
                label = { Text("${d}d") }
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Similar photos (dHash)", style = MaterialTheme.typography.bodyMedium)
              Text(
                "Local perceptual hash grouping, strictly separate from exact duplicates.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Switch(
              checked = state.settings.enableSimilarPhotos,
              onCheckedChange = onSimilarPhotosChange
            )
          }
        }
      }
    }

    // Protected folders & excluded extensions
    item {
      FlatSectionCard {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Protected folders", style = MaterialTheme.typography.titleMedium)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = folderInput,
              onValueChange = { folderInput = it },
              label = { Text("Folder name or path") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            IconButton(
              onClick = {
                if (folderInput.isNotBlank()) {
                  onAddProtectedFolder(folderInput)
                  folderInput = ""
                }
              }
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add protected folder")
            }
          }
          if (state.protectedFolders.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              state.protectedFolders.forEach { folder ->
                InputChip(
                  selected = false,
                  onClick = { onRemoveProtectedFolder(folder) },
                  label = { Text(folder) },
                  trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove $folder") }
                )
              }
            }
          }

          Text("Excluded extensions", style = MaterialTheme.typography.titleMedium)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = extInput,
              onValueChange = { extInput = it },
              label = { Text("e.g. raw, dng, bak") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            IconButton(
              onClick = {
                if (extInput.isNotBlank()) {
                  onAddExcludedExt(extInput)
                  extInput = ""
                }
              }
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add excluded extension")
            }
          }
          if (state.settings.excludedExtensions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              state.settings.excludedExtensions.forEach { ext ->
                InputChip(
                  selected = false,
                  onClick = { onRemoveExcludedExt(ext) },
                  label = { Text(".$ext") },
                  trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove .$ext") }
                )
              }
            }
          }
        }
      }
    }

    // Engine status & 100k Synthetic Benchmark
    item {
      FlatSectionCard {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Engine & self-test", style = MaterialTheme.typography.titleMedium)
          Text(
            text = state.engineInfo.activeEngine,
            style = MaterialTheme.typography.bodyMedium
          )
          Text(
            text = "BLAKE3 vector self-test: ${if (state.engineInfo.blake3SelfTestPassed) "PASS" else "FAIL"}",
            style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = if (state.engineInfo.blake3SelfTestPassed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
          )
          Text(
            text = state.engineInfo.rustBridgeNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Button(
            onClick = onRunBenchmark,
            enabled = !state.isBenchmarkRunning,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("run_benchmark_button"),
            shape = RoundedCornerShape(8.dp)
          ) {
            if (state.isBenchmarkRunning) {
              CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
              Icon(Icons.Outlined.Speed, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.action_run_benchmark))
            }
          }
          state.benchmarkResult?.let { res ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Last run: ${res.rowCount} rows in ${res.elapsedMs} ms · ${res.duplicateGroupsFound} dup-size groups · heap delta ${res.peakHeapDeltaKb} KB · cancel check ${res.cancelLatencyMs} ms",
                style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = MaterialTheme.colorScheme.onBackground
              )
              Text(
                text = "Measured on this device (synthetic metadata only, zero disk I/O).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }
    }

    // Local data & system links
    item {
      FlatSectionCard {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Local data & privacy", style = MaterialTheme.typography.titleMedium)
          Text(
            text = stringResource(R.string.disclaimer_offline_only),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedButton(
            onClick = onClearCache,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(8.dp)
          ) {
            Text("Clear DiskPrism cache (${ByteFormat.format(state.appCacheBytes)})")
          }
          OutlinedButton(
            onClick = onClearHistoryAndIndex,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("clear_history_index_button"),
            shape = RoundedCornerShape(8.dp)
          ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_clear_index))
          }
          OutlinedButton(
            onClick = onOpenStorageSettings,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(8.dp)
          ) {
            Text(stringResource(R.string.action_storage_settings))
          }
          Text(
            text = stringResource(R.string.missing_assets_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }
  }
}
