package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.ReviewItem
import com.example.core.model.ReviewPlan
import com.example.ui.components.FlatInfoBanner
import com.example.ui.components.FlatSectionCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.theme.DiskPrismMonoStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewPlanSheet(
  plan: ReviewPlan,
  isReadOnlyReview: Boolean = false,
  onMoveToTrash: () -> Unit,
  onRequestPermanentDelete: () -> Unit,
  onDismiss: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val trashItems = plan.trashItems
  val permItems = plan.permanentOnlyItems
  val reviewOnly = plan.reviewOnlyItems

  val allVideos = trashItems.isNotEmpty() && trashItems.all { it.file.isVideo }
  val allImages = trashItems.isNotEmpty() && trashItems.all { it.file.isImage }
  val pluralKind = when {
    allVideos -> "videos"
    allImages -> "photos"
    else -> "items"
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
      Text("Review plan", style = MaterialTheme.typography.headlineSmall)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        MonoMetricChip(
          label = "Distinct items",
          value = plan.distinctItemCount.toString(),
          modifier = Modifier.weight(1f)
        )
        MonoMetricChip(
          label = "Total selected size",
          value = ByteFormat.format(plan.totalBytes),
          modifier = Modifier.weight(1f)
        )
      }

      if (trashItems.isNotEmpty()) {
        val trashBytes = trashItems.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }
        FlatSectionCard {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Recoverable Android Trash",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.secondary
            )
            Text(
              text = ByteFormat.dynamicTrashPrompt(trashItems.size, pluralKind),
              style = MaterialTheme.typography.bodyMedium
            )
            Text(
              text = "Selected: ${ByteFormat.format(trashBytes)}. DiskPrism rechecks grants, sizes, and retained copies immediately before launching the Android confirmation dialog.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
              onClick = onMoveToTrash,
              enabled = !isReadOnlyReview,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("confirm_trash_request_button"),
              shape = RoundedCornerShape(8.dp)
            ) {
              Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (isReadOnlyReview) "Disabled in read-only review build"
                else "Move ${trashItems.size} to Trash"
              )
            }
          }
        }
      }

      if (permItems.isNotEmpty()) {
        val permBytes = permItems.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }
        FlatSectionCard(borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Permanent delete (no Trash support)",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.error
            )
            Text(
              text = "${permItems.size} writable document(s) (${ByteFormat.format(permBytes)}) do not support Android Trash. Deleting them is irreversible.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
              onClick = onRequestPermanentDelete,
              enabled = !isReadOnlyReview,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("request_permanent_delete_button"),
              shape = RoundedCornerShape(8.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
              Icon(Icons.Outlined.DeleteForever, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (isReadOnlyReview) "Disabled in read-only review build"
                else "Delete permanently…"
              )
            }
          }
        }
      }

      if (reviewOnly.isNotEmpty()) {
        FlatInfoBanner(
          title = "${reviewOnly.size} review-only item(s)",
          body = "These items do not expose writable delete support from their storage provider and will be skipped.",
          accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
      }

      Text(
        text = stringResource(R.string.disclaimer_duplicate_ref),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
fun PermanentDeleteIrreversibleDialog(
  items: List<ReviewItem>,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit
) {
  val totalBytes = items.distinctBy { it.file.canonicalId }.sumOf { it.file.sizeBytes }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text("Permanently delete ${items.size} document${if (items.size == 1) "" else "s"}?")
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "These provider documents do not support Android Trash. This cannot be undone by DiskPrism.",
          style = MaterialTheme.typography.bodyMedium
        )
        Text(
          text = "Total: ${ByteFormat.format(totalBytes)}",
          style = DiskPrismMonoStyle.copy(fontWeight = FontWeight.SemiBold)
        )
        items.take(5).forEach { item ->
          Text(
            text = "• ${item.file.displayName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.testTag("irreversible_delete_confirm_button")
      ) {
        Text("Delete forever")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}
