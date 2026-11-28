package com.usman.datamanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.usman.datamanager.data.LogEntry
import com.usman.datamanager.data.Store
import com.usman.datamanager.ui.MainViewModel
import com.usman.datamanager.ui.components.EmptyState
import com.usman.datamanager.ui.components.GhostButton
import com.usman.datamanager.ui.components.GlassCard
import com.usman.datamanager.ui.components.Reveal
import com.usman.datamanager.ui.theme.DM
import com.usman.datamanager.util.formatDayTime

@Composable
fun ActivityScreen(vm: MainViewModel) {
    val logs by Store.logs.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(0.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "What Sleep mode and the app did, newest first",
                    style = MaterialTheme.typography.bodyMedium, color = DM.TextMid, modifier = Modifier.weight(1f),
                )
                if (logs.isNotEmpty()) GhostButton("Clear", icon = Icons.Rounded.DeleteSweep) { confirmClear = true }
            }
        }
        if (logs.isEmpty()) {
            item { GlassCard { EmptyState(Icons.Rounded.History, "Nothing yet", "Sleep mode actions, new devices and speed tests will show up here.") } }
        }
        itemsIndexed(logs, key = { i, e -> "${e.time}-$i" }) { i, e ->
            Reveal(minOf(i, 8)) { TimelineRow(e, isLast = i == logs.lastIndex) }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = DM.Card2,
            title = { Text("Clear activity?") },
            text = { Text("This removes the whole activity history. It can't be undone.", color = DM.TextMid) },
            confirmButton = {
                TextButton({
                    vm.clearLogs()
                    confirmClear = false
                }) { Text("Clear", color = DM.Rose) }
            },
            dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel", color = DM.TextMid) } },
        )
    }
}

private fun kindStyle(kind: String) = when (kind) {
    "sleep" -> DM.Violet to Icons.Rounded.Bedtime
    "off" -> DM.Mint to Icons.Rounded.PowerSettingsNew
    "device" -> DM.Cyan to Icons.Rounded.Devices
    "kick" -> DM.Amber to Icons.Rounded.Block
    "error" -> DM.Rose to Icons.Rounded.Warning
    else -> DM.Blue to Icons.Rounded.Info
}

@Composable
private fun TimelineRow(e: LogEntry, isLast: Boolean) {
    val (color, icon) = kindStyle(e.kind)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(40.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.15f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            if (!isLast) {
                Box(
                    Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.4f), Color.White.copy(alpha = 0.04f))))
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).padding(bottom = 12.dp)) {
            GlassCard(padding = 14.dp) {
                Text(e.title, style = MaterialTheme.typography.titleMedium)
                if (e.detail.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(e.detail, style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                }
                Spacer(Modifier.height(6.dp))
                Text(formatDayTime(e.time), style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
            }
        }
    }
}
