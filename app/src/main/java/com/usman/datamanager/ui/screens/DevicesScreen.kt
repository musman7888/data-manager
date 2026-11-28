package com.usman.datamanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tablet
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.usman.datamanager.data.Client
import com.usman.datamanager.data.KnownDevice
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Store
import com.usman.datamanager.ui.MainViewModel
import com.usman.datamanager.ui.components.Chip
import com.usman.datamanager.ui.components.EmptyState
import com.usman.datamanager.ui.components.GlassCard
import com.usman.datamanager.ui.components.GradientButton
import com.usman.datamanager.ui.components.HelperBanner
import com.usman.datamanager.ui.components.IconBadge
import com.usman.datamanager.ui.components.InfoNote
import com.usman.datamanager.ui.components.Reveal
import com.usman.datamanager.ui.components.SectionTitle
import com.usman.datamanager.ui.theme.DM
import com.usman.datamanager.util.formatDuration
import com.usman.datamanager.util.timeAgo
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun DevicesScreen(vm: MainViewModel, onOpenSetup: () -> Unit) {
    val helper by Live.helper.collectAsState()
    val hs by Live.hotspot.collectAsState()
    val clients by Live.clients.collectAsState()
    val known by Store.devices.collectAsState()
    val busy by vm.busy.collectAsState()
    var renaming by remember { mutableStateOf<String?>(null) }
    var confirmKick by remember { mutableStateOf(false) }
    var forgetting by remember { mutableStateOf<KnownDevice?>(null) }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(10_000)
            value = System.currentTimeMillis()
        }
    }

    val connectedMacs = clients.map { it.mac }.toSet()
    val unknownConnected = clients.count { known[it.mac]?.trusted != true }
    val previous = known.values.filter { it.mac !in connectedMacs }.sortedByDescending { it.lastSeen }

    LazyColumn(contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Reveal(0) {
                Text(
                    when {
                        !helper.running -> "Start the helper to see who's connected"
                        hs?.enabled != true -> "Your hotspot is off"
                        else -> "${clients.size} connected right now"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = DM.TextMid,
                )
            }
        }
        if (!helper.running) {
            item { Reveal(1) { HelperBanner(helper.error, onOpenSetup) } }
        } else if (clients.isEmpty()) {
            item {
                Reveal(1) {
                    GlassCard {
                        EmptyState(
                            Icons.Rounded.Devices, "No devices connected",
                            if (hs?.enabled == true) "Devices that join your hotspot appear here within a few seconds." else "Turn on your hotspot from the Hotspot tab.",
                        )
                    }
                }
            }
        }
        items(clients, key = { "c" + it.mac }) { c ->
            Reveal(1) {
                DeviceCard(known[c.mac], c.mac, c, now, onRename = { renaming = c.mac }, onTrust = { vm.toggleTrusted(c.mac) }, onForget = null)
            }
        }
        if (helper.running && unknownConnected > 0) {
            item {
                Reveal(2) {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.Block, DM.Rose)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("$unknownConnected unknown device${if (unknownConnected == 1) "" else "s"}", style = MaterialTheme.typography.titleMedium)
                                Text("Star your own devices. Remove the rest by changing the password.", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        GradientButton("Remove unknown devices", Modifier.fillMaxWidth(), icon = Icons.Rounded.Block, loading = busy) { confirmKick = true }
                    }
                }
            }
        }
        if (previous.isNotEmpty()) {
            item { SectionTitle("Previously seen") }
            items(previous, key = { "p" + it.mac }) { d ->
                DeviceCard(d, d.mac, null, now, onRename = { renaming = d.mac }, onTrust = { vm.toggleTrusted(d.mac) }, onForget = { forgetting = d })
            }
        }
        item {
            InfoNote("Tap ☆ to mark a device as yours and ✎ to name it. Android 10 can't show data per device or kick one device without root, so “Remove unknown devices” sets a new password and restarts the hotspot.")
        }
    }

    renaming?.let { mac ->
        var name by remember(mac) { mutableStateOf(known[mac]?.name ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = DM.Card2,
            title = { Text("Name this device") },
            text = {
                Column {
                    Text(mac, style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(32) }, singleLine = true,
                        placeholder = { Text("e.g. My laptop") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = fieldColors(),
                    )
                }
            },
            confirmButton = {
                TextButton({
                    vm.renameDevice(mac, name)
                    renaming = null
                }) { Text("Save", color = DM.Cyan) }
            },
            dismissButton = { TextButton({ renaming = null }) { Text("Cancel", color = DM.TextMid) } },
        )
    }

    if (confirmKick) {
        AlertDialog(
            onDismissRequest = { confirmKick = false },
            containerColor = DM.Card2,
            title = { Text("Remove unknown devices?") },
            text = {
                Text(
                    "This sets a new random hotspot password and restarts the hotspot. Every device disconnects, and only devices you give the new QR code or password can rejoin.",
                    color = DM.TextMid,
                )
            },
            confirmButton = {
                TextButton({
                    confirmKick = false
                    vm.kickUnknown()
                }) { Text("Change password", color = DM.Rose) }
            },
            dismissButton = { TextButton({ confirmKick = false }) { Text("Cancel", color = DM.TextMid) } },
        )
    }

    forgetting?.let { d ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            containerColor = DM.Card2,
            title = { Text("Forget ${d.displayName}?") },
            text = { Text("It will be removed from your list and from Sleep mode rules.", color = DM.TextMid) },
            confirmButton = {
                TextButton({
                    vm.forgetDevice(d.mac)
                    forgetting = null
                }) { Text("Forget", color = DM.Rose) }
            },
            dismissButton = { TextButton({ forgetting = null }) { Text("Cancel", color = DM.TextMid) } },
        )
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DM.Cyan,
    unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
    focusedTextColor = DM.TextHi,
    unfocusedTextColor = DM.TextHi,
    cursorColor = DM.Cyan,
    focusedLabelColor = DM.Cyan,
    unfocusedLabelColor = DM.TextMid,
    focusedPlaceholderColor = DM.TextLo,
    unfocusedPlaceholderColor = DM.TextLo,
)

fun deviceIcon(name: String): ImageVector {
    val n = name.lowercase()
    return when {
        n.isBlank() -> Icons.Rounded.DevicesOther
        listOf("laptop", "pc", "mac", "book", "computer", "desktop").any { it in n } -> Icons.Rounded.Laptop
        listOf("tv", "fire", "chromecast").any { it in n } -> Icons.Rounded.Tv
        listOf("tab", "ipad").any { it in n } -> Icons.Rounded.Tablet
        else -> Icons.Rounded.Smartphone
    }
}

private val avatarColors = listOf(DM.Cyan, DM.Violet, DM.Pink, DM.Mint, DM.Amber, DM.Blue)

@Composable
fun DeviceAvatar(name: String, mac: String, connected: Boolean) {
    val c = avatarColors[abs(mac.hashCode()) % avatarColors.size]
    Box {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(c.copy(alpha = 0.45f), c.copy(alpha = 0.12f)))),
            contentAlignment = Alignment.Center,
        ) { Icon(deviceIcon(name), null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        if (connected) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(DM.Card),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(9.dp).clip(CircleShape).background(DM.Mint)) }
        }
    }
}

@Composable
private fun DeviceCard(
    dev: KnownDevice?,
    mac: String,
    client: Client?,
    now: Long,
    onRename: () -> Unit,
    onTrust: () -> Unit,
    onForget: (() -> Unit)?,
) {
    val name = dev?.displayName ?: "Unknown device"
    val trusted = dev?.trusted == true
    GlassCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeviceAvatar(dev?.name ?: "", mac, client != null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!trusted) {
                        Spacer(Modifier.width(6.dp))
                        Chip("Unknown", DM.Amber)
                    }
                }
                Text(
                    if (client != null) {
                        val since = dev?.since ?: 0L
                        "${client.ip}" + if (since > 0) " · connected ${formatDuration(now - since)}" else ""
                    } else {
                        "Last seen ${timeAgo(dev?.lastSeen ?: 0L, now)} · total ${formatDuration(dev?.totalMs ?: 0L)}"
                    },
                    style = MaterialTheme.typography.bodySmall, color = DM.TextMid, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(mac.uppercase(), style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
            }
            IconButton(onTrust) { Icon(if (trusted) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Trust", tint = if (trusted) DM.Amber else DM.TextLo) }
            IconButton(onRename) { Icon(Icons.Rounded.Edit, "Rename", tint = DM.TextMid) }
            if (onForget != null) IconButton(onForget) { Icon(Icons.Rounded.Delete, "Forget", tint = DM.TextLo) }
        }
    }
}
