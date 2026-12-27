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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.core.platform.StoragePermissions
import com.example.ui.DiskPrismViewModel
import com.example.ui.components.DiskPrismWordmark
import com.example.ui.screens.CleanScreen
import com.example.ui.screens.GroupDetailSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PermanentDeleteIrreversibleDialog
import com.example.ui.screens.ReviewPlanSheet
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StorageExplorerSheet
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
        reducedMotion = state.settings.reducedMotion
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

  // System Permission Launcher (API 30–32, 33, 34+)
  val mediaPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) {
    vm.refreshEnvironment()
  }

  // SAF Folder Picker Launcher
  val folderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { uri ->
    vm.onSafFolderPicked(uri)
  }

  // SAF Files Picker Launcher
  val filesPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments()
  ) { uris ->
    vm.onSafFilesPicked(uris)
  }

  // MediaStore.createTrashRequest launcher
  val trashIntentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    vm.onTrashPromptResult(result.resultCode == Activity.RESULT_OK)
  }

  // MediaStore restore from trash launcher
  val restoreIntentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    vm.onRestoreResult(result.resultCode == Activity.RESULT_OK, restoreCount)
  }

  // Launch system Trash prompt when prepared
  LaunchedEffect(state.pendingTrashPrompt) {
    val pending = state.pendingTrashPrompt ?: return@LaunchedEffect
    vm.onTrashPromptLaunched()
    trashIntentLauncher.launch(IntentSenderRequest.Builder(pending.pendingIntent.intentSender).build())
  }

  // Launch system Restore prompt when prepared
  LaunchedEffect(state.pendingRestoreIntent) {
    val intent = state.pendingRestoreIntent ?: return@LaunchedEffect
    vm.onRestoreLaunched()
    restoreIntentLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
  }

  // Transient feedback snackbar
  LaunchedEffect(state.statusMessage) {
    val msg = state.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    vm.dismissStatusMessage()
  }

  // Back handlers for secondary views
  BackHandler(enabled = state.showSettings) { vm.openSettings(false) }
  BackHandler(enabled = state.showScanScreen && !state.showSettings) { vm.openScanScreen(false) }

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
              label = { Text(tabLabel(tab)) },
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
                    label = { Text(tabLabel(tab)) },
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
            .widthIn(max = 720.dp)

          when {
            state.showSettings -> {
              SettingsScreen(
                state = state,
                onThemeModeChange = vm::updateThemeMode,
                onReducedMotionChange = vm::updateReducedMotion,
                onLargeThresholdChange = vm::updateLargeFileThreshold,
                onOldAgeChange = vm::updateOldFileAgeDays,
                onSimilarPhotosChange = vm::updateSimilarPhotos,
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
                onDeepScan = { vm.startDeepScan(includeMediaStore = true) },
                onRequestMediaAccess = {
                  mediaPermissionLauncher.launch(StoragePermissions.requiredMediaPermissions())
                },
                onPickFolder = { folderPickerLauncher.launch(null) },
                onPickFiles = { filesPickerLauncher.launch(arrayOf("*/*")) },
                onOpenExplorer = { cat -> vm.openExplorer(true, cat) },
                onOpenStorageSettings = openStorageSettings,
                onResumeScanView = { vm.openScanScreen(true) },
                modifier = contentModifier
              )
            }

            state.activeTab == AppTab.CLEAN -> {
              CleanScreen(
                state = state,
                onStartScan = { vm.startDeepScan(includeMediaStore = true) },
                onOpenGroup = vm::openGroup,
                onClearCache = vm::clearDiskPrismCache,
                onOpenReview = { vm.openReviewSheet(true) },
                onClearSelection = vm::clearSelection,
                modifier = contentModifier
              )
            }

            state.activeTab == AppTab.HISTORY -> {
              HistoryScreen(
                history = state.history,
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
  if (state.showExplorer) {
    state.scanResult?.rootTreemap?.let { root ->
      StorageExplorerSheet(
        rootNode = root,
        onDismiss = { vm.openExplorer(false) }
      )
    }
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
private fun TabIcon(tab: AppTab, selected: Boolean) {
  val icon = when (tab) {
    AppTab.OVERVIEW -> if (selected) Icons.Filled.Storage else Icons.Outlined.Storage
    AppTab.CLEAN -> if (selected) Icons.Filled.CleaningServices else Icons.Outlined.CleaningServices
    AppTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
  }
  Icon(icon, contentDescription = null)
}

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
  AppTab.OVERVIEW -> stringResource(R.string.tab_overview)
  AppTab.CLEAN -> stringResource(R.string.tab_clean)
  AppTab.HISTORY -> stringResource(R.string.tab_history)
}
