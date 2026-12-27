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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.SavedReviewRule
import com.example.core.model.ThemeMode
import com.example.ui.DiskPrismUiState
import com.example.ui.components.FlatSectionCard
import com.example.ui.theme.DiskPrismMonoStyle
import com.example.ui.theme.paletteFor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  state: DiskPrismUiState,
  onThemeModeChange: (ThemeMode) -> Unit,
  onResetAppearance: () -> Unit,
  onReducedMotionChange: (Boolean) -> Unit,
  onHapticsChange: (Boolean) -> Unit,
  onHiddenPreviewsChange: (Boolean) -> Unit,
  onLargeThresholdChange: (Int) -> Unit,
  onOldAgeChange: (Int) -> Unit,
  onGoalGbChange: (Int) -> Unit,
  onSimilarPhotosChange: (Boolean) -> Unit,
  onApplyRule: (SavedReviewRule) -> Unit,
  onAddRule: (String, String) -> Unit,
  onDeleteRule: (String) -> Unit,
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
  var ruleTitle by remember { mutableStateOf("") }
  var ruleQuery by remember { mutableStateOf("") }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.cd_back))
        }
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
      }
    }

    // 6 Theme Swatches + Follow system + live preview + reset
    item {
      FlatSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Theme (live preview)", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onResetAppearance) { Text("Reset") }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            ThemeMode.entries.forEach { mode ->
              val (swatchPalette, _) = paletteFor(mode, systemDark = false)
              val selected = state.settings.themeMode == mode
              Surface(
                onClick = { onThemeModeChange(mode) },
                shape = RoundedCornerShape(10.dp),
                color = swatchPalette.surface,
                border = BorderStroke(
                  width = if (selected) 2.dp else 1.dp,
                  color = if (selected) MaterialTheme.colorScheme.primary else swatchPalette.outlineVariant
                ),
                modifier = Modifier.testTag("theme_swatch_${mode.name.lowercase()}")
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(16.dp)
                      .clip(CircleShape)
                      .background(swatchPalette.accent)
                  )
                  Text(
                    text = mode.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = swatchPalette.text
                  )
                }
              }
            }
          }

          ToggleRow(
            title = "Reduced motion",
            subtitle = "Disable press scales and layout animations.",
            checked = state.settings.reducedMotion,
            onCheckedChange = onReducedMotionChange
          )
          ToggleRow(
            title = "Subtle haptics",
            subtitle = "Light tactile confirmation on deliberate selections.",
            checked = state.settings.hapticsEnabled,
            onCheckedChange = onHapticsChange
          )
          ToggleRow(
            title = "Hidden-preview mode",
            subtitle = "Hide local photo/video thumbnails for privacy.",
            checked = state.settings.hiddenPreviews,
            onCheckedChange = onHiddenPreviewsChange
          )
        }
      }
    }

    // Thresholds & Free-space goal
    item {
      FlatSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Goals & thresholds", style = MaterialTheme.typography.titleMedium)
          Text("Free-space goal: ${state.settings.freeSpaceGoalGb} GB", style = MaterialTheme.typography.bodySmall)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2, 5, 10, 20).forEach { gb ->
              FilterChip(
                selected = state.settings.freeSpaceGoalGb == gb,
                onClick = { onGoalGbChange(gb) },
                label = { Text("$gb GB") }
              )
            }
          }

          Text("Large files threshold: ${state.settings.largeFileThresholdMb} MB", style = MaterialTheme.typography.bodySmall)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(50, 100, 250, 500, 1000).forEach { mb ->
              FilterChip(
                selected = state.settings.largeFileThresholdMb == mb,
                onClick = { onLargeThresholdChange(mb) },
                label = { Text(if (mb == 1000) "1 GB" else "$mb MB") }
              )
            }
          }

          Text("Old downloads / APK / archive age: ${state.settings.oldFileAgeDays} days", style = MaterialTheme.typography.bodySmall)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 60, 90, 180, 365).forEach { d ->
              FilterChip(
                selected = state.settings.oldFileAgeDays == d,
                onClick = { onOldAgeChange(d) },
                label = { Text("${d}d") }
              )
            }
          }

          ToggleRow(
            title = "Similar photos (local dHash)",
            subtitle = "Opt-in visual comparison; never treated as exact duplicates.",
            checked = state.settings.enableSimilarPhotos,
            onCheckedChange = onSimilarPhotosChange
          )
        }
      }
    }

    // Saved review rules (manual open only — zero unattended cleanup)
    item {
      FlatSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Saved review rules", style = MaterialTheme.typography.titleMedium)
          Text(
            "Rules open a filtered review view only — DiskPrism never performs unattended cleanup.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          state.savedRules.forEach { rule ->
            Surface(
              onClick = { onApplyRule(rule) },
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(rule.title, style = MaterialTheme.typography.bodyMedium)
                  Text("\"${rule.queryText}\"", style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDeleteRule(rule.id) }) {
                  Icon(Icons.Outlined.Close, contentDescription = "Remove rule ${rule.title}")
                }
              }
            }
          }
          OutlinedTextField(
            value = ruleTitle,
            onValueChange = { ruleTitle = it },
            label = { Text("Rule name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = ruleQuery,
              onValueChange = { ruleQuery = it },
              label = { Text("Filter query (e.g. videos over 1 GB)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            IconButton(
              onClick = {
                if (ruleTitle.isNotBlank() && ruleQuery.isNotBlank()) {
                  onAddRule(ruleTitle, ruleQuery)
                  ruleTitle = ""
                  ruleQuery = ""
                }
              }
            ) {
              Icon(Icons.Outlined.Add, contentDescription = "Add review rule")
            }
          }
        }
      }
    }

    // Protected folders & excluded extensions
    item {
      FlatSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Protected folders", style = MaterialTheme.typography.titleMedium)
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = folderInput,
              onValueChange = { folderInput = it },
              label = { Text("Folder name or path") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
              if (folderInput.isNotBlank()) {
                onAddProtectedFolder(folderInput)
                folderInput = ""
              }
            }) { Icon(Icons.Outlined.Add, contentDescription = "Add protected folder") }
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
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = extInput,
              onValueChange = { extInput = it },
              label = { Text("e.g. raw, dng, bak") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
              if (extInput.isNotBlank()) {
                onAddExcludedExt(extInput)
                extInput = ""
              }
            }) { Icon(Icons.Outlined.Add, contentDescription = "Add excluded extension") }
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

    // Engine & 100k Synthetic Benchmark
    item {
      FlatSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Engine & self-test", style = MaterialTheme.typography.titleMedium)
          Text(state.engineInfo.activeEngine, style = MaterialTheme.typography.bodyMedium)
          Text(
            text = "BLAKE3 vector self-test: ${if (state.engineInfo.blake3SelfTestPassed) "PASS" else "FAIL"}",
            style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = if (state.engineInfo.blake3SelfTestPassed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
          )
          Text(state.engineInfo.rustBridgeNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Button(
            onClick = onRunBenchmark,
            enabled = !state.isBenchmarkRunning,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_benchmark_button"),
            shape = RoundedCornerShape(10.dp)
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
            Text(
              text = "${res.rowCount} synthetic rows in ${res.elapsedMs} ms · ${res.duplicateGroupsFound} dup-size groups · heap delta ${res.peakHeapDeltaKb} KB · cancel ${res.cancelLatencyMs} ms",
              style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize)
            )
          }
        }
      }
    }

    // Privacy & local storage management
    item {
      FlatSectionCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Local data & privacy", style = MaterialTheme.typography.titleMedium)
          Text(stringResource(R.string.disclaimer_offline_only), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          OutlinedButton(
            onClick = onClearCache,
            enabled = !state.isReadOnlyReview,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(10.dp)
          ) {
            Text(
              if (state.isReadOnlyReview) "Cache clear disabled (read-only)"
              else "Clear DiskPrism cache (${ByteFormat.format(state.appCacheBytes)})"
            )
          }
          OutlinedButton(onClick = onClearHistoryAndIndex, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("clear_history_index_button"), shape = RoundedCornerShape(10.dp)) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_clear_index))
          }
          OutlinedButton(onClick = onOpenStorageSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(10.dp)) {
            Text(stringResource(R.string.action_storage_settings))
          }
          Text(stringResource(R.string.missing_assets_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }
}

@Composable
private fun ToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyMedium)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
