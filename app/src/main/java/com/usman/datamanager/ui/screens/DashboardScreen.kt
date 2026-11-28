package com.usman.datamanager.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Store
import com.usman.datamanager.ui.MainViewModel
import com.usman.datamanager.ui.components.AnimatedBytes
import com.usman.datamanager.ui.components.Chip
import com.usman.datamanager.ui.components.DMSwitch
import com.usman.datamanager.ui.components.GlassCard
import com.usman.datamanager.ui.components.GradientButton
import com.usman.datamanager.ui.components.HelperBanner
import com.usman.datamanager.ui.components.IconBadge
import com.usman.datamanager.ui.components.PulseDot
import com.usman.datamanager.ui.components.Reveal
import com.usman.datamanager.ui.components.SegmentedPill
import com.usman.datamanager.ui.components.Sparkline
import com.usman.datamanager.ui.components.SpeedGauge
import com.usman.datamanager.ui.components.StatTile
import com.usman.datamanager.ui.components.UsageBars
import com.usman.datamanager.ui.theme.DM
import com.usman.datamanager.util.UsageMath
import com.usman.datamanager.util.formatBytes
import com.usman.datamanager.util.formatDuration
import com.usman.datamanager.util.formatMbps
import com.usman.datamanager.util.timeAgo
import kotlinx.coroutines.delay

val screenPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 130.dp)

@Composable
fun DashboardScreen(vm: MainViewModel, onOpenSetup: () -> Unit, onOpenSleep: () -> Unit) {
    val helper by Live.helper.collectAsState()
    val hs by Live.hotspot.collectAsState()
    val clients by Live.clients.collectAsState()
    val down by Live.downMbps.collectAsState()
    val up by Live.upMbps.collectAsState()
    val source by Live.speedSource.collectAsState()
    val daily by Store.daily.collectAsState()
    val sessionBytes by Store.sessionBytes.collectAsState()
    val sessionStart by Store.sessionStart.collectAsState()
    val armed by Store.armed.collectAsState()
    val rules by Store.rules.collectAsState()
    val testing by vm.testing.collectAsState()
    val testMbps by vm.testMbps.collectAsState()
    val phase by vm.testPhase.collectAsState()
    val sd by Store.speedDown.collectAsState()
    val su by Store.speedUp.collectAsState()
    val sat by Store.speedAt.collectAsState()
    val downHist by vm.downHistory.collectAsState()
    val upHist by vm.upHistory.collectAsState()
    var range by rememberSaveable { mutableIntStateOf(0) }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }

    val enabled = hs?.enabled == true
    val gaugeMax = maxOf(sd * 1.15, 10.0)

    LazyColumn(contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!helper.running) {
            item { Reveal(0) { HelperBanner(helper.error, onOpenSetup) } }
        }
        item {
            Reveal(1) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulseDot(if (enabled) DM.Mint else DM.TextLo, active = enabled)
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    !helper.running -> "Hotspot status unknown"
                                    enabled -> "Hotspot is on"
                                    else -> "Hotspot is off"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                if (enabled && sessionStart > 0) "On for ${formatDuration(now - sessionStart)} · ${formatBytes(sessionBytes)} used"
                                else "Turn on your hotspot to see live usage",
                                style = MaterialTheme.typography.bodySmall, color = DM.TextMid,
                            )
                        }
                        if (enabled) Chip("${clients.size} device${if (clients.size == 1) "" else "s"}", DM.Cyan)
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth()) {
                        LiveSpeed(Icons.Rounded.ArrowDownward, "Download", down, DM.Cyan, Modifier.weight(1f))
                        LiveSpeed(Icons.Rounded.ArrowUpward, "Upload", up, DM.Violet, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(14.dp))
                    Sparkline(downHist, upHist, Modifier.fillMaxWidth().height(90.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(source, style = MaterialTheme.typography.labelSmall, color = DM.TextLo, modifier = Modifier.weight(1f))
                        Text("Last 60 s", style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
                    }
                }
            }
        }
        item {
            Reveal(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Today", UsageMath.today(daily), Icons.Rounded.Today, DM.Cyan, Modifier.weight(1f))
                    StatTile("This session", sessionBytes, Icons.Rounded.Timer, DM.Violet, Modifier.weight(1f))
                }
            }
        }
        item {
            Reveal(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Last 7 days", UsageMath.week(daily), Icons.Rounded.DateRange, DM.Pink, Modifier.weight(1f))
                    StatTile("This month", UsageMath.month(daily), Icons.Rounded.CalendarMonth, DM.Mint, Modifier.weight(1f))
                }
            }
        }
        item {
            Reveal(4) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Speed, DM.Amber)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Internet speed test", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (sat > 0) "Last tested ${timeAgo(sat, now)}" else "Find your real maximum speed",
                                style = MaterialTheme.typography.bodySmall, color = DM.TextMid,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    SpeedGauge(
                        value = if (testing) testMbps else sd,
                        max = if (testing) maxOf(gaugeMax, testMbps * 1.2) else gaugeMax,
                        caption = when {
                            testing -> "Testing $phase…"
                            sd > 0 -> "Last download result"
                            else -> "Tap the button to test"
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.15f),
                    )
                    Row(Modifier.fillMaxWidth()) {
                        BigSpeed("Download", sd, DM.Cyan, Modifier.weight(1f))
                        BigSpeed("Upload", su, DM.Violet, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    GradientButton(
                        text = if (testing) "Testing $phase…" else "Run speed test",
                        icon = Icons.Rounded.Speed,
                        loading = testing,
                        modifier = Modifier.fillMaxWidth(),
                    ) { vm.runSpeedTest() }
                    Spacer(Modifier.height(8.dp))
                    Text("Uses roughly 20–50 MB of data.", style = MaterialTheme.typography.labelSmall, color = DM.TextLo)
                }
            }
        }
        item {
            Reveal(5) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.BarChart, DM.Cyan)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Hotspot usage", style = MaterialTheme.typography.titleMedium)
                            val data = UsageMath.lastDays(daily, if (range == 0) 7 else 30)
                            AnimatedBytes(data.sumOf { it.second }, MaterialTheme.typography.bodySmall, DM.TextMid)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SegmentedPill(listOf("7 days", "30 days"), range, { range = it })
                    Spacer(Modifier.height(16.dp))
                    UsageBars(UsageMath.lastDays(daily, if (range == 0) 7 else 30))
                }
            }
        }
        item {
            Reveal(6) {
                GlassCard(onClick = onOpenSleep) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.NightsStay, if (armed) DM.Violet else DM.TextLo)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Sleep mode", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (armed) "On · watching ${rules.activeCount} rule${if (rules.activeCount == 1) "" else "s"}" else "Off · tap to set rules",
                                style = MaterialTheme.typography.bodySmall, color = DM.TextMid,
                            )
                        }
                        DMSwitch(armed, { vm.setArmed(it) })
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSpeed(icon: ImageVector, label: String, mbps: Double, color: Color, modifier: Modifier) {
    val shown by animateFloatAsState(mbps.toFloat(), tween(700), label = "live$label")
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatMbps(shown.toDouble()), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.width(4.dp))
            Text("Mbps", style = MaterialTheme.typography.labelMedium, color = DM.TextMid, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

@Composable
private fun BigSpeed(label: String, mbps: Double, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(if (mbps > 0) formatMbps(mbps) else "—", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.width(4.dp))
            Text("Mbps", style = MaterialTheme.typography.labelMedium, color = DM.TextMid, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}
