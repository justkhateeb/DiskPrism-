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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.ByteFormat
import com.example.core.model.HistoryEntry
import com.example.core.model.HistoryOutcome
import com.example.ui.components.FlatSectionCard
import com.example.ui.theme.DiskPrismMonoStyle

@Composable
fun HistoryScreen(
  history: List<HistoryEntry>,
  onRestore: (HistoryEntry) -> Unit,
  modifier: Modifier = Modifier
) {
  if (history.isEmpty()) {
    Column(
      modifier = modifier
        .fillMaxSize()
        .padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(
        imageVector = Icons.Outlined.History,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(40.dp)
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text("No cleanup actions yet", style = MaterialTheme.typography.titleLarge)
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Confirmed Trash moves, permanent document deletes, cancellations, and interrupted operations are logged locally here.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    return
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(
        text = "Action journal",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground
      )
      Text(
        text = "Bytes moved to Android Trash are reported separately from observed free-space change.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    items(history, key = { it.id }) { entry ->
      HistoryEntryCard(entry = entry, onRestore = { onRestore(entry) })
    }
  }
}

@Composable
private fun HistoryEntryCard(
  entry: HistoryEntry,
  onRestore: () -> Unit
) {
  val accent = when (entry.outcome) {
    HistoryOutcome.TRASHED, HistoryOutcome.RESTORED, HistoryOutcome.CACHE_CLEARED -> MaterialTheme.colorScheme.secondary
    HistoryOutcome.PERMANENTLY_DELETED -> MaterialTheme.colorScheme.error
    HistoryOutcome.PENDING_RECONCILE, HistoryOutcome.SKIPPED -> MaterialTheme.colorScheme.tertiary
    HistoryOutcome.FAILED -> MaterialTheme.colorScheme.error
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
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(entry.summary, style = MaterialTheme.typography.titleSmall)
          Text(
            text = ByteFormat.formatRelativeDate(entry.timestampMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = accent.copy(alpha = 0.14f)
        ) {
          Text(
            text = entry.outcome.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = accent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      Text(
        text = entry.detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      if (entry.reportedBytes > 0L) {
        Text(
          text = "Reported bytes: ${ByteFormat.format(entry.reportedBytes)}",
          style = DiskPrismMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
          color = MaterialTheme.colorScheme.onBackground
        )
      }

      if (entry.outcome == HistoryOutcome.TRASHED && entry.restorableUris.isNotEmpty()) {
        OutlinedButton(
          onClick = onRestore,
          modifier = Modifier
            .height(48.dp)
            .testTag("restore_entry_${entry.id}"),
          shape = RoundedCornerShape(8.dp)
        ) {
          Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_restore))
        }
      }
    }
  }
}
