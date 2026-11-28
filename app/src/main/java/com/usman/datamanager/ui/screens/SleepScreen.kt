package com.usman.datamanager.ui.screens

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Store
import com.usman.datamanager.ui.MainViewModel
import com.usman.datamanager.ui.components.DMSwitch
import com.usman.datamanager.ui.components.GhostButton
import com.usman.datamanager.ui.components.GlassCard
import com.usman.datamanager.ui.components.HelperBanner
import com.usman.datamanager.ui.components.Reveal
import com.usman.datamanager.ui.components.RuleCard
import com.usman.datamanager.ui.components.SectionTitle
import com.usman.datamanager.ui.components.SegmentedPill
import com.usman.datamanager.ui.components.Stepper
import com.usman.datamanager.ui.theme.DM
import com.usman.datamanager.util.formatBytes
import com.usman.datamanager.util.formatClock
import com.usman.datamanager.util.formatHm
import com.usman.datamanager.util.nextTimeAfter
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SleepScreen(vm: MainViewModel, onOpenSetup: () -> Unit) {
    val armed by Store.armed.collectAsState()
    val armedAt by Store.armedAt.collectAsState()
    val rules by Store.rules.collectAsState()
    val known by Store.devices.collectAsState()
    val helper by Live.helper.collectAsState()
    val ctx = LocalContext.current

    LazyColumn(contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MoonToggle(armed) { vm.setArmed(!armed) }
                AnimatedContent(
                    targetState = armed,
                    transitionSpec = { (fadeIn(tween(300)) + scaleIn(initialScale = 0.9f)) togetherWith fadeOut(tween(150)) },
                    label = "armedText",
                ) { on ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (on) "Sleep mode is on" else "Sleep mode is off", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                !on -> "Tap the moon, then go to sleep. The app turns things off for you."
                                rules.timeEnabled -> "Armed at ${formatClock(armedAt)} · time rule fires ${formatClock(nextTimeAfter(armedAt, rules.hour, rules.minute))}"
                                else -> "Armed at ${formatClock(armedAt)} · watching ${rules.activeCount} rule${if (rules.activeCount == 1) "" else "s"}"
                            },
                            style = MaterialTheme.typography.bodySmall, color = DM.TextMid, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (!helper.running) {
            item { HelperBanner(helper.error, onOpenSetup) }
        }

        item { SectionTitle("Turn off when") }
        item {
            Reveal(0) {
                RuleCard(
                    Icons.Rounded.Schedule, DM.Cyan, "At a set time", formatHm(rules.hour, rules.minute),
                    rules.timeEnabled, { on -> vm.updateRules { it.copy(timeEnabled = on) } },
                ) {
                    GhostButton("Change time", Modifier.fillMaxWidth(), icon = Icons.Rounded.Schedule) {
                        TimePickerDialog(
                            ctx, android.R.style.Theme_DeviceDefault_Dialog,
                            { _, h, m -> vm.updateRules { it.copy(hour = h, minute = m) } },
                            rules.hour, rules.minute, false,
                        ).show()
                    }
                }
            }
        }
        item {
            Reveal(1) {
                val selected = rules.deviceMacs
                RuleCard(
                    Icons.Rounded.LinkOff, DM.Pink, "When devices disconnect",
                    if (selected.isEmpty()) "Pick which devices to watch" else "${selected.size} device${if (selected.size == 1) "" else "s"} · wait ${rules.graceMin} min",
                    rules.deviceEnabled, { on -> vm.updateRules { it.copy(deviceEnabled = on) } },
                ) {
                    if (known.isEmpty()) {
                        Text("Connect your devices to the hotspot once and they'll show up here.", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                    } else {
                        known.values.sortedWith(compareByDescending<com.usman.datamanager.data.KnownDevice> { it.trusted }.thenByDescending { it.lastSeen })
                            .forEach { d ->
                                val on = d.mac in selected
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            vm.updateRules { r -> r.copy(deviceMacs = if (on) r.deviceMacs - d.mac else r.deviceMacs + d.mac) }
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = on, onCheckedChange = null,
                                        colors = CheckboxDefaults.colors(checkedColor = DM.Pink, uncheckedColor = DM.TextLo, checkmarkColor = Color.White),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(deviceIcon(d.name), null, tint = DM.TextMid, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(d.displayName, style = MaterialTheme.typography.bodyMedium)
                                        Text(d.mac.uppercase(), style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
                                    }
                                }
                            }
                    }
                    Spacer(Modifier.height(12.dp))
                    SegmentedPill(listOf("Any one leaves", "All are gone"), if (rules.deviceAll) 1 else 0, { i -> vm.updateRules { it.copy(deviceAll = i == 1) } })
                    Spacer(Modifier.height(12.dp))
                    Text("Wait before turning off", style = MaterialTheme.typography.labelMedium, color = DM.TextMid)
                    Stepper(rules.graceMin, { v -> vm.updateRules { it.copy(graceMin = v) } }, 1..30, 1) { "$it min" }
                }
            }
        }
        item {
            Reveal(2) {
                RuleCard(
                    Icons.Rounded.HourglassEmpty, DM.Violet, "When the hotspot is idle", "No data used for ${rules.idleMin} min",
                    rules.idleEnabled, { on -> vm.updateRules { it.copy(idleEnabled = on) } },
                ) {
                    Text("Catches devices that stay connected but fall asleep.", style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
                    Spacer(Modifier.height(8.dp))
                    Stepper(rules.idleMin, { v -> vm.updateRules { it.copy(idleMin = v) } }, 5..240, 5) { "$it min" }
                }
            }
        }
        item {
            Reveal(3) {
                RuleCard(
                    Icons.Rounded.BatteryAlert, DM.Amber, "On low battery", "Below ${rules.batteryPct}% while not charging",
                    rules.batteryEnabled, { on -> vm.updateRules { it.copy(batteryEnabled = on) } },
                ) {
                    Slider(
                        value = rules.batteryPct.toFloat(),
                        onValueChange = { v -> vm.updateRules { it.copy(batteryPct = v.toInt()) } },
                        valueRange = 5f..60f,
                        steps = 10,
                        colors = SliderDefaults.colors(thumbColor = DM.Amber, activeTrackColor = DM.Amber, inactiveTrackColor = Color.White.copy(alpha = 0.1f)),
                    )
                }
            }
        }
        item {
            Reveal(4) {
                RuleCard(
                    Icons.Rounded.DataUsage, DM.Mint, "Data cap reached", "After ${formatBytes(rules.capMb * 1024L * 1024L)} in this session",
                    rules.capEnabled, { on -> vm.updateRules { it.copy(capEnabled = on) } },
                ) {
                    Stepper(rules.capMb, { v -> vm.updateRules { it.copy(capMb = v) } }, 256..51200, 256) { formatBytes(it * 1024L * 1024L) }
                }
            }
        }

        item { SectionTitle("Options") }
        item {
            GlassCard {
                Text("Trigger when", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPill(listOf("Any rule matches", "All rules match"), if (rules.matchAll) 1 else 0, { i -> vm.updateRules { it.copy(matchAll = i == 1) } })
                Spacer(Modifier.height(16.dp))
                ToggleRow("Turn off hotspot", rules.turnOffHotspot) { on -> vm.updateRules { it.copy(turnOffHotspot = on) } }
                ToggleRow("Turn off mobile data", rules.turnOffData) { on -> vm.updateRules { it.copy(turnOffData = on) } }
            }
        }
        if (!rules.turnOffHotspot && !rules.turnOffData) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                    Icon(Icons.Rounded.Warning, null, tint = DM.Amber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick at least one thing to turn off.", style = MaterialTheme.typography.bodySmall, color = DM.Amber)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        DMSwitch(checked, onChange)
    }
}

/** Big glowing moon with orbiting stars. */
@Composable
private fun MoonToggle(armed: Boolean, onToggle: () -> Unit) {
    val t = rememberInfiniteTransition(label = "moon")
    val glow by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val rot by t.animateFloat(0f, 360f, infiniteRepeatable(tween(40000, easing = LinearEasing)), label = "rot")
    val twinkle by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "tw")
    val prog by animateFloatAsState(if (armed) 1f else 0f, tween(800, easing = FastOutSlowInEasing), label = "arm")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.4f, stiffness = 400f), label = "moonPress")

    Box(
        Modifier
            .size(230.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(interaction, null, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(
                Brush.radialGradient(listOf(DM.Violet.copy(alpha = 0.55f * prog * glow), DM.Blue.copy(alpha = 0.15f * prog), Color.Transparent), center = center, radius = r),
                radius = r,
            )
            rotate(rot, center) {
                for (i in 0 until 14) {
                    val ang = Math.toRadians(i * 360.0 / 14)
                    val rr = r * if (i % 2 == 0) 0.86f else 0.76f
                    val big = i % 3 == 0
                    val a = (0.12f + 0.75f * prog) * if (big) (0.6f + 0.4f * twinkle) else (1f - 0.5f * twinkle)
                    drawCircle(
                        Color.White.copy(alpha = a.coerceIn(0f, 1f)),
                        radius = if (big) 2.6.dp.toPx() else 1.5.dp.toPx(),
                        center = Offset(center.x + rr * cos(ang).toFloat(), center.y + rr * sin(ang).toFloat()),
                    )
                }
            }
            drawCircle(
                lerp(Color.White.copy(alpha = 0.08f), DM.Violet.copy(alpha = 0.8f), prog),
                radius = r * 0.62f, style = Stroke(1.5.dp.toPx()),
            )
            drawCircle(
                Brush.linearGradient(
                    listOf(lerp(DM.Card2, Color(0xFF3B2F8F), prog), lerp(DM.Card, Color(0xFF1B1646), prog)),
                    start = Offset(center.x - r, center.y - r), end = Offset(center.x + r, center.y + r),
                ),
                radius = r * 0.56f,
            )
        }
        Icon(
            Icons.Rounded.Bedtime, "Toggle sleep mode",
            tint = lerp(DM.TextLo, Color(0xFFFDE68A), prog),
            modifier = Modifier.size(64.dp).graphicsLayer { rotationZ = -20f * prog },
        )
    }
}
