package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.model.AppTab
import com.example.core.model.ScanMode
import com.example.core.platform.StoragePermissions
import com.example.ui.DiskPrismViewModel
import com.example.ui.components.DiskPrismWordmark
import com.example.ui.screens.CleanScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.FileInspectSheet
import com.example.ui.screens.GroupDetailSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PermanentDeleteIrreversibleDialog
import com.example.ui.screens.ReviewPlanSheet
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DiskPrismTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: DiskPrismViewModel = viewModel()
      val state by vm.uiState.collectAsStateWithLifecycle()

      DiskPrismTheme(
        themeMode = state.settings.themeMode,
        reducedMotion = state.settings.reducedMotion,
        hapticsEnabled = state.settings.hapticsEnabled,
        hiddenPreviews = state.settings.hiddenPreviews
      ) {
        DiskPrismAppHost(vm = vm)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiskPrismAppHost(vm: DiskPrismViewModel) {
  val context = LocalContext.current
  val state by vm.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var restoreCount by remember { mutableIntStateOf(0) }

  val mediaPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { vm.refreshEnvironment() }

  val folderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { uri -> vm.onSafFolderPicked(uri) }

  val filesPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments()
  ) { uris -> vm.onSafFilesPicked(uris) }

  val trashIntentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result -> vm.onTrashPromptResult(result.resultCode == Activity.RESULT_OK) }

  val restoreIntentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result -> vm.onRestoreResult(result.resultCode == Activity.RESULT_OK, restoreCount) }

  LaunchedEffect(state.pendingTrashPrompt, state.isReadOnlyReview) {
    if (state.isReadOnlyReview) return@LaunchedEffect
    val pending = state.pendingTrashPrompt ?: return@LaunchedEffect
    vm.onTrashPromptLaunched()
    trashIntentLauncher.launch(IntentSenderRequest.Builder(pending.pendingIntent.intentSender).build())
  }

  LaunchedEffect(state.pendingRestoreIntent, state.isReadOnlyReview) {
    if (state.isReadOnlyReview) return@LaunchedEffect
    val intent = state.pendingRestoreIntent ?: return@LaunchedEffect
    vm.onRestoreLaunched()
    restoreIntentLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
  }

  LaunchedEffect(state.statusMessage) {
    val msg = state.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    vm.dismissStatusMessage()
  }

  // Hierarchical Back contract: sheet -> selection -> map zoom out -> tab Overview
  val hasBackDestination = state.showReviewSheet ||
    state.inspectedFile != null ||
    state.openGroupId != null ||
    state.showCustomScanDialog ||
    state.showSettings ||
    state.showScanScreen ||
    state.selectedUrisForCleanup.isNotEmpty() ||
    (state.activeTab == AppTab.EXPLORE && state.mapBreadcrumbIds.isNotEmpty()) ||
    state.activeTab != AppTab.OVERVIEW

  BackHandler(enabled = hasBackDestination) {
    vm.handleBackPress()
  }

  val openStorageSettings: () -> Unit = {
    runCatching { context.startActivity(StoragePermissions.buildStorageSettingsIntent()) }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useRail && !state.showSettings && !state.showScanScreen) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surface,
          header = {
            IconButton(
              onClick = { vm.openSettings(true) },
              modifier = Modifier.testTag("rail_settings_button")
            ) {
              Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
            }
          }
        ) {
          Spacer(modifier = Modifier.weight(1f))
          AppTab.entries.forEach { tab ->
            val selected = state.activeTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { vm.selectTab(tab) },
              icon = { TabIcon(tab, selected) },
              label = { Text(tabLabel(tab), maxLines = 1) },
              modifier = Modifier.testTag("nav_tab_${tab.route}")
            )
          }
          Spacer(modifier = Modifier.weight(1f))
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
          if (!state.showSettings && !state.showScanScreen) {
            Column {
              TopAppBar(
                title = { DiskPrismWordmark() },
                actions = {
                  IconButton(
                    onClick = { vm.openSettings(true) },
                    modifier = Modifier.testTag("settings_gear_button")
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Settings,
                      contentDescription = stringResource(R.string.cd_settings),
                      tint = MaterialTheme.colorScheme.onBackground
                    )
                  }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                  containerColor = MaterialTheme.colorScheme.background
                )
              )
              if (state.isReadOnlyReview) {
                androidx.compose.material3.Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("read_only_review_banner")
                ) {
                  Text(
                    text = "READ-ONLY REVIEW BUILD · Deletions & restores disabled at execution layer. Previews stay active.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                  )
                }
              }
            }
          }
        },
        bottomBar = {
          if (!useRail && !state.showSettings && !state.showScanScreen) {
            Box {
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                windowInsets = WindowInsets.navigationBars,
                tonalElevation = 0.dp
              ) {
                AppTab.entries.forEach { tab ->
                  val selected = state.activeTab == tab
                  NavigationBarItem(
                    selected = selected,
                    onClick = { vm.selectTab(tab) },
                    icon = { TabIcon(tab, selected) },
                    label = { Text(tabLabel(tab), maxLines = 1) },
                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                  )
                }
              }
            }
          }
        }
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentAlignment = Alignment.TopCenter
        ) {
          val contentModifier = Modifier
            .fillMaxSize()
            .widthIn(max = if (useRail) 960.dp else 720.dp)

          when {
            state.showSettings -> {
              SettingsScreen(
                state = state,
                onThemeModeChange = vm::updateThemeMode,
                onResetAppearance = vm::resetAppearance,
                onReducedMotionChange = vm::updateReducedMotion,
                onHapticsChange = vm::updateHapticsEnabled,
                onHiddenPreviewsChange = vm::updateHiddenPreviews,
                onLargeThresholdChange = vm::updateLargeFileThreshold,
                onOldAgeChange = vm::updateOldFileAgeDays,
                onGoalGbChange = vm::updateFreeSpaceGoalGb,
                onSimilarPhotosChange = vm::updateSimilarPhotos,
                onApplyRule = vm::applySavedRule,
                onAddRule = vm::addSavedRule,
                onDeleteRule = vm::deleteSavedRule,
                onAddProtectedFolder = vm::protectFolder,
                onRemoveProtectedFolder = vm::removeProtectedFolder,
                onAddExcludedExt = vm::addExcludedExtension,
                onRemoveExcludedExt = vm::removeExcludedExtension,
                onRunBenchmark = vm::runSyntheticBenchmark,
                onClearCache = vm::clearDiskPrismCache,
                onClearHistoryAndIndex = vm::clearHistoryAndIndex,
                onOpenStorageSettings = openStorageSettings,
                onBack = { vm.openSettings(false) },
                modifier = contentModifier
              )
            }

            state.showScanScreen -> {
              ScanScreen(
                progress = state.scanProgress,
                onTogglePause = vm::togglePauseScan,
                onCancel = vm::cancelScan,
                onViewResults = vm::finishScanViewToClean,
                onBack = { vm.openScanScreen(false) },
                modifier = contentModifier
              )
            }

            state.activeTab == AppTab.OVERVIEW -> {
              OverviewScreen(
                state = state,
                onSelectVolume = vm::selectVolume,
                onChooseFolders = { folderPickerLauncher.launch(null) },
                onPickFiles = { filesPickerLauncher.launch(arrayOf("*/*")) },
                onGrantMedia = {
                  mediaPermissionLauncher.launch(StoragePermissions.requiredMediaPermissions())
                },
                onDeepScan = { mode -> vm.startDeepScan(includeMediaStore = true, mode = mode) },
                onOpenCustomScan = { vm.openCustomScanDialog(true) },
                onReviewFindings = { vm.selectTab(AppTab.CLEAN) },
                onTapMapNode = { node ->
                  vm.drillDownTreemap(node)
                  vm.selectTab(AppTab.EXPLORE)
                },
                onLongPressMapNode = { node ->
                  val file = state.scanResult?.distinctFiles?.firstOrNull { it.uriString == node.sampleUri }
                  if (file != null) vm.inspectFile(file)
                },
                onOpenStorageSettings = openStorageSettings,
                onResumeScanView = { vm.openScanScreen(true) },
                modifier = contentModifier
              )
            }

            state.activeTab == AppTab.EXPLORE -> {
              ExploreScreen(
                state = state,
                onSelectView = vm::selectExploreView,
                onSetGrouping = vm::setMapGrouping,
                onDrillDown = vm::drillDownTreemap,
                onPopBreadcrumb = vm::popTreemapBreadcrumb,
                onTogglePreview = vm::setPreviewCleanup,
                onSearchChange = vm::onSearchTextChanged,
                onRemoveChip = vm::removeSearchChip,
                onSetSort = vm::setListSort,
                onToggleFileSelect = vm::toggleDirectFileSelection,
                onInspectFile = vm::inspectFile,
                onOpenReview = { vm.openReviewSheet(true) },
                onClearSelection = vm::clearSelection,
                onJumpToHistoryView = vm::selectHistoryView,
                onStartScan = { vm.startDeepScan(includeMediaStore = true, mode = ScanMode.DEEP) },
                modifier = contentModifier
              )
            }

            state.activeTab == AppTab.CLEAN -> {
              CleanScreen(
                state = state,
                onStartScan = { vm.startDeepScan(includeMediaStore = true, mode = ScanMode.DEEP) },
                onOpenGroup = vm::openGroup,
                onClearCache = vm::clearDiskPrismCache,
                onOpenReview = { vm.openReviewSheet(true) },
                onClearSelection = vm::clearSelection,
                modifier = contentModifier
              )
            }

            state.activeTab == AppTab.HISTORY -> {
              HistoryScreen(
                state = state,
                onSelectView = vm::selectHistoryView,
                onRestore = { entry ->
                  restoreCount = entry.restorableUris.size
                  vm.initiateRestore(entry)
                },
                modifier = contentModifier
              )
            }
          }
        }
      }
    }
  }

  // Modal Sheets & Dialogs
  if (state.showCustomScanDialog) {
    CustomScanDialog(
      selectedMode = state.selectedScanMode,
      onModeSelect = vm::setScanMode,
      hasAnyAccess = state.hasAnyAccess,
      onPickFolder = { folderPickerLauncher.launch(null) },
      onStart = { vm.startDeepScan(includeMediaStore = true, mode = state.selectedScanMode) },
      onDismiss = { vm.openCustomScanDialog(false) }
    )
  }

  state.inspectedFile?.let { file ->
    FileInspectSheet(file = file, onDismiss = { vm.inspectFile(null) })
  }

  state.activeGroup?.let { group ->
    GroupDetailSheet(
      group = group,
      selectedUris = state.selectedUrisForCleanup,
      retainedUriOverride = state.retainedOverrideByGroup[group.id],
      protectedFolders = state.protectedFolders,
      onToggleSelect = { file -> vm.toggleItemSelected(group.id, file) },
      onSetRetained = { uri -> vm.setRetainedCopy(group.id, uri) },
      onProtectFolder = vm::protectFolder,
      onDismiss = { vm.openGroup(null) }
    )
  }

  if (state.showReviewSheet) {
    state.selectedReviewPlan?.let { plan ->
      ReviewPlanSheet(
        plan = plan,
        isReadOnlyReview = state.isReadOnlyReview,
        onMoveToTrash = vm::initiateTrashForSelected,
        onRequestPermanentDelete = vm::requestPermanentDeleteConfirmation,
        onDismiss = { vm.openReviewSheet(false) }
      )
    }
  }

  if (state.pendingPermanentDeleteItems.isNotEmpty()) {
    PermanentDeleteIrreversibleDialog(
      items = state.pendingPermanentDeleteItems,
      onConfirm = vm::confirmPermanentDeleteDocuments,
      onDismiss = vm::dismissPermanentDeleteConfirmation
    )
  }
}

@Composable
private fun CustomScanDialog(
  selectedMode: ScanMode,
  onModeSelect: (ScanMode) -> Unit,
  hasAnyAccess: Boolean,
  onPickFolder: () -> Unit,
  onStart: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Choose scan mode") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScanMode.entries.forEach { mode ->
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FilterChip(
              selected = selectedMode == mode,
              onClick = { onModeSelect(mode) },
              label = { Text(mode.label) }
            )
            Text(
              mode.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        if (!hasAnyAccess) {
          TextButton(onClick = onPickFolder) { Text("Pick a folder first") }
        }
      }
    },
    confirmButton = {
      Button(onClick = onStart, enabled = hasAnyAccess) { Text("Start scan") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

@Composable
private fun TabIcon(tab: AppTab, selected: Boolean) {
  val icon = when (tab) {
    AppTab.OVERVIEW -> if (selected) Icons.Filled.Storage else Icons.Outlined.Storage
    AppTab.EXPLORE -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
    AppTab.CLEAN -> if (selected) Icons.Filled.CleaningServices else Icons.Outlined.CleaningServices
    AppTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
  }
  Icon(icon, contentDescription = null)
}

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
  AppTab.OVERVIEW -> stringResource(R.string.tab_overview)
  AppTab.EXPLORE -> stringResource(R.string.tab_explore)
  AppTab.CLEAN -> stringResource(R.string.tab_clean)
  AppTab.HISTORY -> stringResource(R.string.tab_history)
}
