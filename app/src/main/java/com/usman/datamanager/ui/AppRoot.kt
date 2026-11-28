package com.usman.datamanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.usman.datamanager.data.Live
import com.usman.datamanager.ui.components.AuroraBackground
import com.usman.datamanager.ui.components.FloatingNavBar
import com.usman.datamanager.ui.components.NavItem
import com.usman.datamanager.ui.components.PulseDot
import com.usman.datamanager.ui.screens.ActivityScreen
import com.usman.datamanager.ui.screens.DashboardScreen
import com.usman.datamanager.ui.screens.DevicesScreen
import com.usman.datamanager.ui.screens.HotspotScreen
import com.usman.datamanager.ui.screens.SetupScreen
import com.usman.datamanager.ui.screens.SleepScreen
import com.usman.datamanager.ui.theme.DM

private val tabs = listOf(
    NavItem("Home", Icons.Rounded.Home),
    NavItem("Devices", Icons.Rounded.Devices),
    NavItem("Sleep", Icons.Rounded.Bedtime),
    NavItem("Hotspot", Icons.Rounded.WifiTethering),
    NavItem("Activity", Icons.Rounded.History),
)
private val titles = listOf("Overview", "Devices", "Sleep mode", "Hotspot", "Activity")

@Composable
fun AppRoot(vm: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var setup by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val helper by Live.helper.collectAsState()

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.goTo.collect { tab = it } }
    BackHandler(enabled = setup) { setup = false }
    BackHandler(enabled = !setup && tab != 0) { tab = 0 }

    Box(Modifier.fillMaxSize()) {
        AuroraBackground()
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("DATA MANAGER", style = MaterialTheme.typography.labelSmall, color = DM.Cyan)
                    AnimatedContent(
                        targetState = titles[tab],
                        transitionSpec = { (fadeIn(tween(260)) + slideInVertically { it / 2 }) togetherWith fadeOut(tween(160)) },
                        label = "title",
                    ) { Text(it, style = MaterialTheme.typography.headlineMedium) }
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                        .clickable { setup = true }
                        .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PulseDot(if (helper.running) DM.Mint else DM.Amber, active = true, size = 7.dp)
                    Text(if (helper.running) "Helper on" else "Helper off", style = MaterialTheme.typography.labelMedium, color = DM.TextHi)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable { setup = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Settings, "Settings", tint = DM.TextHi, modifier = Modifier.size(20.dp)) }
            }

            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(380)) { it / 6 * dir } + fadeIn(tween(380))) togetherWith
                        (slideOutHorizontally(tween(280)) { -it / 6 * dir } + fadeOut(tween(200)))
                },
                label = "tabs",
            ) { t ->
                when (t) {
                    0 -> DashboardScreen(vm, onOpenSetup = { setup = true }, onOpenSleep = { tab = 2 })
                    1 -> DevicesScreen(vm, onOpenSetup = { setup = true })
                    2 -> SleepScreen(vm, onOpenSetup = { setup = true })
                    3 -> HotspotScreen(vm, onOpenSetup = { setup = true })
                    else -> ActivityScreen(vm)
                }
            }
        }

        FloatingNavBar(
            items = tabs,
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        ) { data ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DM.Card2)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) { Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium) }
        }

        AnimatedVisibility(
            visible = setup,
            enter = slideInVertically(tween(420)) { it } + fadeIn(tween(300)),
            exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(250)),
        ) {
            SetupScreen(vm, onClose = { setup = false })
        }
    }
}
