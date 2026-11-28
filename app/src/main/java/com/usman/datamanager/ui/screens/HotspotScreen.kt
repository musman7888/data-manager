package com.usman.datamanager.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MobiledataOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.WifiTetheringOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Store
import com.usman.datamanager.ui.MainViewModel
import com.usman.datamanager.ui.components.Chip
import com.usman.datamanager.ui.components.GhostButton
import com.usman.datamanager.ui.components.GlassCard
import com.usman.datamanager.ui.components.GradientButton
import com.usman.datamanager.ui.components.HelperBanner
import com.usman.datamanager.ui.components.IconBadge
import com.usman.datamanager.ui.components.InfoNote
import com.usman.datamanager.ui.components.Reveal
import com.usman.datamanager.ui.components.SectionTitle
import com.usman.datamanager.ui.theme.DM
import com.usman.datamanager.util.Passwords
import com.usman.datamanager.util.QrGen

@Composable
fun HotspotScreen(vm: MainViewModel, onOpenSetup: () -> Unit) {
    val ssid by Store.apSsid.collectAsState()
    val pass by Store.apPass.collectAsState()
    val fromPhone by vm.apFromPhone.collectAsState()
    val readError by vm.apReadError.collectAsState()
    val loading by vm.apLoading.collectAsState()
    val helper by Live.helper.collectAsState()
    val hs by Live.hotspot.collectAsState()
    val busy by vm.busy.collectAsState()
    var showPass by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(helper.running) { if (helper.running) vm.loadAp() }

    fun share() {
        val text = "Wi-Fi: $ssid\nPassword: $pass"
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, "Share hotspot"))
    }

    LazyColumn(contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!helper.running) item { Reveal(0) { HelperBanner(helper.error, onOpenSetup) } }

        if (ssid.isBlank()) {
            item {
                Reveal(1) {
                    GlassCard {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            IconBadge(Icons.Rounded.Key, DM.Cyan, 60.dp)
                            Spacer(Modifier.height(14.dp))
                            Text(if (loading) "Reading hotspot details…" else "Add your hotspot details", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (helper.running && readError != null) "Your phone didn't let the app read the password. Enter it once and the app will remember it."
                                else "Enter your hotspot name and password to get a QR code others can scan.",
                                style = MaterialTheme.typography.bodySmall, color = DM.TextMid, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            GradientButton("Enter details", Modifier.fillMaxWidth(), icon = Icons.Rounded.Edit, loading = loading) { editing = true }
                        }
                    }
                }
            }
        } else {
            item { Reveal(1) { QrCard(ssid, pass) } }
            item {
                Reveal(2) {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Hotspot details", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Chip(if (fromPhone) "From phone" else "Saved in app", if (fromPhone) DM.Mint else DM.Amber)
                        }
                        Spacer(Modifier.height(12.dp))
                        DetailRow(Icons.Rounded.Wifi, "Name", ssid, onCopy = {
                            clipboard.setText(AnnotatedString(ssid))
                            vm.toast("Name copied")
                        })
                        DetailRow(
                            Icons.Rounded.Key, "Password", if (showPass) pass else "•".repeat(pass.length.coerceIn(8, 14)),
                            trailing = {
                                IconButton({ showPass = !showPass }) {
                                    Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show", tint = DM.TextMid)
                                }
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(pass))
                                vm.toast("Password copied")
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton("Edit", Modifier.weight(1f), icon = Icons.Rounded.Edit) { editing = true }
                            GhostButton("Share", Modifier.weight(1f), icon = Icons.Rounded.Share) { share() }
                        }
                    }
                }
            }
        }

        item { SectionTitle("Controls") }
        item {
            Reveal(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val on = hs?.enabled == true
                    ControlTile(
                        title = "Hotspot", state = if (!helper.running) "Locked" else if (on) "On" else "Off",
                        icon = if (on) Icons.Rounded.WifiTethering else Icons.Rounded.WifiTetheringOff,
                        accent = DM.Cyan, active = on, enabled = helper.running && !busy, modifier = Modifier.weight(1f),
                    ) { vm.setHotspot(!on) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ControlTile("Data on", "Mobile data", Icons.Rounded.SignalCellularAlt, DM.Mint, false, helper.running && !busy, Modifier.fillMaxWidth(), compact = true) { vm.setData(true) }
                        ControlTile("Data off", "Mobile data", Icons.Rounded.MobiledataOff, DM.Rose, false, helper.running && !busy, Modifier.fillMaxWidth(), compact = true) { vm.setData(false) }
                    }
                }
            }
        }
        item {
            GhostButton("Open phone hotspot settings", Modifier.fillMaxWidth(), icon = Icons.Rounded.OpenInNew) {
                val tether = Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
                runCatching { ctx.startActivity(tether.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } }
            }
        }
        item {
            InfoNote("Changing the name or password restarts the hotspot, so connected devices reconnect with the new details.")
        }
    }

    if (editing) {
        EditApDialog(
            initialSsid = ssid, initialPass = pass, canApply = helper.running,
            onDismiss = { editing = false },
            onSave = { s, p, apply ->
                editing = false
                vm.saveAp(s, p, apply)
            },
        )
    }
}

@Composable
private fun QrCard(ssid: String, pass: String) {
    val qr = remember(ssid, pass) { QrGen.wifi(ssid, pass) }
    val t = rememberInfiniteTransition(label = "qrBorder")
    val ang by t.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "ang")
    val pop = remember(ssid, pass) { Animatable(0.85f) }
    LaunchedEffect(ssid, pass) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 200f)) }
    GlassCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Scan to connect", style = MaterialTheme.typography.titleMedium)
            Text("Open the camera on another phone", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .drawBehind {
                        rotate(ang) {
                            drawCircle(Brush.sweepGradient(listOf(DM.Cyan, DM.Violet, DM.Pink, DM.Cyan)), radius = size.maxDimension)
                        }
                    }
                    .padding(4.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White)
                    .padding(20.dp),
            ) {
                Image(qr, "Hotspot QR code", Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
            }
            Spacer(Modifier.height(16.dp))
            Text(ssid, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    trailing: (@Composable () -> Unit)? = null,
    onCopy: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = DM.Cyan, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
            Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
        IconButton(onCopy) { Icon(Icons.Rounded.ContentCopy, "Copy", tint = DM.TextMid, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun ControlTile(
    title: String,
    state: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    GlassCard(modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }, padding = if (compact) 14.dp else 18.dp, onClick = if (enabled) onClick else null) {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.labelLarge)
                    Text(state, style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
                }
            }
        } else {
            Box(
                Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active) DM.Brand else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.04f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = if (active) DM.OnBrand else accent, modifier = Modifier.size(26.dp)) }
            Spacer(Modifier.height(22.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(state, style = MaterialTheme.typography.bodySmall, color = if (active) DM.Mint else DM.TextMid)
            Spacer(Modifier.height(4.dp))
            Text("Tap to switch", style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
        }
    }
}

@Composable
private fun EditApDialog(
    initialSsid: String,
    initialPass: String,
    canApply: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit,
) {
    var s by remember { mutableStateOf(initialSsid) }
    var p by remember { mutableStateOf(initialPass) }
    var apply by remember { mutableStateOf(canApply) }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DM.Card2,
        title = { Text("Hotspot details") },
        text = {
            Column {
                OutlinedTextField(s, { s = it.take(32) }, label = { Text("Hotspot name") }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    p, { p = it.take(63) }, label = { Text("Password (8+ characters)") }, singleLine = true, colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton({ visible = !visible }) { Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show", tint = DM.TextMid) }
                            IconButton({
                                p = Passwords.generate()
                                visible = true
                            }) { Icon(Icons.Rounded.Autorenew, "Generate", tint = DM.Cyan) }
                        }
                    },
                )
                if (canApply) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(apply, { apply = it }, colors = CheckboxDefaults.colors(checkedColor = DM.Cyan, uncheckedColor = DM.TextLo, checkmarkColor = DM.OnBrand))
                        Text("Also change it on the phone", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text("Saved in the app only. Start the helper to change it on the phone.", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                }
            }
        },
        confirmButton = { TextButton({ onSave(s.trim(), p, apply && canApply) }) { Text("Save", color = DM.Cyan) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = DM.TextMid) } },
    )
}
