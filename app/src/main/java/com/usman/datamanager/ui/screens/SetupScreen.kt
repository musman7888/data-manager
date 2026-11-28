package com.usman.datamanager.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.usman.datamanager.BuildConfig
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Store
import com.usman.datamanager.helper.HelperScript
import com.usman.datamanager.ui.MainViewModel
import com.usman.datamanager.ui.components.AuroraBackground
import com.usman.datamanager.ui.components.DMSwitch
import com.usman.datamanager.ui.components.GhostButton
import com.usman.datamanager.ui.components.GlassCard
import com.usman.datamanager.ui.components.GradientButton
import com.usman.datamanager.ui.components.IconBadge
import com.usman.datamanager.ui.components.InfoNote
import com.usman.datamanager.ui.components.PulseDot
import com.usman.datamanager.ui.components.SectionTitle
import com.usman.datamanager.ui.theme.DM

@Composable
fun SetupScreen(vm: MainViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val helper by Live.helper.collectAsState()
    val alertNew by Store.alertNew.collectAsState()
    val cmd = "adb tcpip 5555"
    val manualCmd = remember { HelperScript.command(ctx) }
    val adbTcp by Live.adbTcp.collectAsState()
    val starting by Live.autoStarting.collectAsState()
    val startError by Live.autoStartError.collectAsState()
    val needsRestart = helper.error?.contains("Unauthorized", ignoreCase = true) == true
    val diag by vm.diagText.collectAsState()
    diag?.let { text ->
        DiagDialog(
            text,
            onCopy = {
                clipboard.setText(AnnotatedString(text))
                vm.toast("Diagnostics copied")
            },
            onShare = {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                ctx.startActivity(Intent.createChooser(i, "Share diagnostics"))
            },
            onDismiss = { vm.diagText.value = null },
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(DM.Bg)
            .clickable(remember { MutableInteractionSource() }, null) {}
    ) {
        AuroraBackground()
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("SETUP", style = MaterialTheme.typography.labelSmall, color = DM.Cyan)
                        Text("Helper & settings", style = MaterialTheme.typography.headlineMedium)
                    }
                    IconButton(onClose) { Icon(Icons.Rounded.Close, "Close", tint = DM.TextHi) }
                }
            }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (helper.running) IconBadge(Icons.Rounded.CheckCircle, DM.Mint, 46.dp)
                        else IconBadge(Icons.Rounded.Usb, DM.Amber, 46.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when {
                                        helper.running -> "Helper is running"
                                        needsRestart -> "Helper needs a restart"
                                        else -> "Helper isn't running"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                PulseDot(if (helper.running) DM.Mint else DM.Amber, active = true, size = 7.dp)
                            }
                            Text(
                                if (helper.running) "Devices, Sleep mode and hotspot controls are unlocked."
                                else "Sleep mode, the device list and hotspot controls need it. Start it once after every phone restart.",
                                style = MaterialTheme.typography.bodySmall, color = DM.TextMid,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulseDot(if (adbTcp) DM.Mint else DM.TextLo, active = adbTcp, size = 6.dp)
                        Text(
                            if (adbTcp) "Network ADB is on: the app restarts the helper by itself" else "Network ADB is off: run step 3 after each phone restart",
                            style = MaterialTheme.typography.labelMedium, color = DM.TextMid,
                        )
                    }
                    if (!helper.running && startError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(startError ?: "", style = MaterialTheme.typography.labelSmall, color = DM.Amber)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GradientButton("Start helper", Modifier.weight(1f), icon = Icons.Rounded.RocketLaunch, loading = starting) { vm.startHelperNoPc() }
                        GhostButton("Check", Modifier.weight(1f), icon = Icons.Rounded.Refresh) { vm.refreshHelper() }
                    }
                }
            }

            item { SectionTitle("Set up once") }
            item { Step(1, "Turn on USB debugging", "Settings → About phone → tap “Build number” 7 times. Then Settings → System → Developer options → turn on “USB debugging”.") }
            item { Step(2, "Get ADB on your PC", "Download “SDK Platform-Tools for Windows” from developer.android.com/tools/releases/platform-tools and unzip it.") }
            item { SectionTitle("After every phone restart") }
            item { Step(3, "Connect and run one command", "Plug the phone into the PC and allow USB debugging. Open the platform-tools folder, type cmd in the address bar, press Enter and run:") }
            item {
                GlassCard {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(1.dp, DM.Cyan.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Text(cmd, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = DM.Cyan)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GradientButton("Copy", Modifier.weight(1f), icon = Icons.Rounded.ContentCopy) {
                            clipboard.setText(AnnotatedString(cmd))
                            vm.toast("Command copied")
                        }
                        GhostButton("Send to PC", Modifier.weight(1f), icon = Icons.Rounded.Share) {
                            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, cmd)
                            ctx.startActivity(Intent.createChooser(i, "Send command"))
                        }
                    }
                }
            }
            item { Step(4, "Unplug and tap Start helper", "Unplug the cable, then tap “Start helper” above. The first time, the phone asks “Allow USB debugging?”: tick Always allow and tap Allow. After that the app keeps the helper running by itself until the next restart.") }
            item {
                InfoNote("Other way: with the cable plugged in, run  $manualCmd  (the helper stops when the cable is removed, then the app restarts it if network ADB is on).")
            }

            item { SectionTitle("Settings") }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Notifications, DM.Cyan)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("New device alerts", style = MaterialTheme.typography.titleMedium)
                            Text("Notify when an unknown device joins", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                        }
                        DMSwitch(alertNew, { Store.setAlertNew(it) })
                    }
                }
            }
            item {
                GlassCard(onClick = {
                    val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                    runCatching { ctx.startActivity(i) }
                        .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.BatterySaver, DM.Mint)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Allow background running", style = MaterialTheme.typography.titleMedium)
                            Text("Stops the phone from killing Sleep mode at night", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                        }
                    }
                }
            }
            item {
                GlassCard(onClick = {
                    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                    runCatching { ctx.startActivity(i) }
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.RocketLaunch, DM.Violet)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Infinix: allow auto-start", style = MaterialTheme.typography.titleMedium)
                            Text("In Phone Master → App management → Auto-start, turn on Data Manager. Also lock the app in Recents.", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                        }
                    }
                }
            }
            if (helper.running) {
                item { GhostButton("Run diagnostics", Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh, color = DM.Cyan) { vm.runDiagnostics() } }
                item { GhostButton("Stop helper", Modifier.fillMaxWidth(), icon = Icons.Rounded.PowerSettingsNew, color = DM.Rose) { vm.stopHelper() } }
            }
            item {
                InfoNote("The helper runs with the same access as a USB-connected PC (ADB). It only listens on the phone itself and only answers this app.")
            }
            item {
                Text(
                    "Data Manager ${BuildConfig.VERSION_NAME}",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    style = MaterialTheme.typography.labelSmall, color = DM.TextLo,
                )
            }
        }
    }
}

@Composable
private fun DiagDialog(text: String, onCopy: () -> Unit, onShare: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DM.Card2,
        title = { Text("Diagnostics") },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(10.dp)
            ) {
                androidx.compose.foundation.lazy.LazyColumn {
                    item {
                        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = DM.TextHi)
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onShare) { Text("Share", color = DM.Cyan) } },
        dismissButton = {
            Row {
                androidx.compose.material3.TextButton(onCopy) { Text("Copy", color = DM.Cyan) }
                androidx.compose.material3.TextButton(onDismiss) { Text("Close", color = DM.TextMid) }
            }
        },
    )
}

@Composable
private fun Step(n: Int, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(DM.Brand),
            contentAlignment = Alignment.Center,
        ) { Text("$n", color = DM.OnBrand, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
        }
    }
}
