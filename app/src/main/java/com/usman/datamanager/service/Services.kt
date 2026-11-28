package com.usman.datamanager.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.usman.datamanager.MainActivity
import com.usman.datamanager.R
import com.usman.datamanager.adb.AdbLocal
import com.usman.datamanager.helper.HelperProtocol
import com.usman.datamanager.helper.HelperScript
import com.usman.datamanager.data.Client
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Store
import com.usman.datamanager.helper.HelperClient
import com.usman.datamanager.util.UsageMath
import com.usman.datamanager.util.formatBytes
import com.usman.datamanager.util.formatHm
import com.usman.datamanager.util.nextTimeAfter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object Notifs {
    const val CH_MONITOR = "monitor"
    const val CH_ALERTS = "alerts"
    const val CH_SUMMARY = "summary"
    const val MONITOR_ID = 1
    const val HELPER_ID = 2
    const val SUMMARY_ID = 3

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MONITOR, "Background monitor", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }
        )
        nm.createNotificationChannel(NotificationChannel(CH_ALERTS, "Alerts", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SUMMARY, "Sleep summaries", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun monitor(ctx: Context, text: String): Notification = NotificationCompat.Builder(ctx, CH_MONITOR)
        .setSmallIcon(R.drawable.ic_stat)
        .setContentTitle("Data Manager")
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setColor(0xFF22D3EE.toInt())
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(openApp(ctx))
        .build()

    fun post(ctx: Context, id: Int, channel: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(0xFF8B5CF6.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}

/**
 * Always-on foreground service: records hotspot usage, tracks devices,
 * sends new-device alerts and runs Sleep mode rules.
 */
class MonitorService : Service() {
    companion object {
        private const val INTERVAL = 5000L

        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, MonitorService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastIface: String? = null
    private var wasArmed = false
    private var lastActive = 0L
    private var lastTick = 0L
    private var lastHelperWarn = 0L
    private val seenSinceArm = HashSet<String>()
    private val lastSeen = HashMap<String, Long>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifs.ensureChannels(this)
        ServiceCompat.startForeground(
            this, Notifs.MONITOR_ID, Notifs.monitor(this, "Watching your hotspot"),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        scope.launch {
            while (isActive) {
                runCatching { step() }
                delay(INTERVAL)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        releaseWake()
        super.onDestroy()
    }

    private suspend fun step() {
        val now = System.currentTimeMillis()
        val dtMs = if (lastTick == 0L) INTERVAL else (now - lastTick).coerceIn(0L, 60_000L)
        lastTick = now

        var ping = HelperClient.ping()
        // Start it if it's down, or replace a helper left running from an older app version.
        val outdated = ping.running && ping.version < HelperProtocol.VERSION
        if ((!ping.running || outdated) && HelperStarter.tryAutoStart(this, now)) ping = HelperClient.ping()
        Live.helper.value = ping
        val st = if (ping.running) HelperClient.status() else null
        if (ping.running) Live.hotspot.value = st
        val enabled = st?.enabled == true

        // Hotspot usage from interface counters (rx = clients uploading, tx = clients downloading)
        if (st != null && enabled && st.iface != null) {
            when {
                st.iface != lastIface || lastRx < 0 -> Unit
                st.rx < lastRx || st.tx < lastTx -> Store.addUsage(st.rx + st.tx) // counters reset
                else -> {
                    val d = (st.rx - lastRx) + (st.tx - lastTx)
                    Store.addUsage(d)
                    if (d > 48 * 1024) lastActive = now
                }
            }
            lastRx = st.rx
            lastTx = st.tx
            lastIface = st.iface
        } else {
            lastIface = null
            lastRx = -1
            lastTx = -1
        }

        // Sessions
        if (enabled && !Store.sessionOpen) Store.startSession(now)
        if (st != null && !enabled && Store.sessionOpen) Store.endSession()

        // Devices
        val clients = if (enabled) HelperClient.clients() ?: emptyList() else emptyList()
        if (ping.running) {
            Live.clients.value = clients
            trackDevices(clients, now, dtMs)
        } else {
            Live.clients.value = emptyList()
        }

        // Sleep mode
        val armed = Store.armed.value
        if (armed && !wasArmed) {
            seenSinceArm.clear()
            lastSeen.clear()
            lastActive = now
            clients.forEach {
                seenSinceArm += it.mac
                lastSeen[it.mac] = now
            }
        }
        wasArmed = armed
        if (armed) {
            acquireWake()
            if (!ping.running) warnHelper(now) else evaluate(clients, enabled, now)
        } else {
            releaseWake()
        }

        updateNotification(ping.running, enabled, clients.size)
    }

    private fun trackDevices(clients: List<Client>, now: Long, dtMs: Long) {
        val fresh = Store.updateDevices(clients.map { it.mac }.toSet(), now, dtMs)
        fresh.forEach { mac ->
            Store.log("New device joined", mac, "device")
            if (Store.alertNew.value) {
                Notifs.post(this, mac.hashCode(), Notifs.CH_ALERTS, "New device on your hotspot", "$mac joined. Open Data Manager to name it or remove unknown devices.")
            }
        }
    }

    private fun battery(): Pair<Int, Boolean> {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100 to true
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return (if (level < 0) 100 else level * 100 / scale) to plugged
    }

    private suspend fun evaluate(clients: List<Client>, enabled: Boolean, now: Long) {
        val r = Store.rules.value
        val results = ArrayList<Pair<Boolean, String>>()

        if (r.timeEnabled) {
            val target = nextTimeAfter(Store.armedAt.value, r.hour, r.minute)
            results += (now >= target) to "it reached ${formatHm(r.hour, r.minute)}"
        }
        if (r.deviceEnabled && r.deviceMacs.isNotEmpty()) {
            val connected = clients.map { it.mac }.toSet()
            r.deviceMacs.forEach {
                if (it in connected) {
                    seenSinceArm += it
                    lastSeen[it] = now
                }
            }
            val graceMs = r.graceMin * 60_000L
            fun present(mac: String) = mac in connected || now - (lastSeen[mac] ?: 0L) < graceMs
            val names = Store.devices.value
            val hit: Boolean
            val why: String
            if (r.deviceAll) {
                hit = r.deviceMacs.any { it in seenSinceArm } && r.deviceMacs.none { present(it) }
                why = "all your selected devices disconnected"
            } else {
                val gone = r.deviceMacs.filter { it in seenSinceArm && !present(it) }
                hit = gone.isNotEmpty()
                why = "${gone.joinToString { names[it]?.displayName ?: it }} disconnected"
            }
            results += hit to why
        }
        if (r.idleEnabled) {
            results += (enabled && now - lastActive >= r.idleMin * 60_000L) to "no data was used for ${r.idleMin} min"
        }
        if (r.batteryEnabled) {
            val (level, charging) = battery()
            results += (!charging && level <= r.batteryPct) to "battery dropped to $level%"
        }
        if (r.capEnabled) {
            results += (Store.sessionBytes.value >= r.capMb * 1024L * 1024L) to "the hotspot used ${formatBytes(Store.sessionBytes.value)}"
        }
        if (results.isEmpty()) return
        val fire = if (r.matchAll) results.all { it.first } else results.any { it.first }
        if (fire) trigger(results.filter { it.first }.joinToString(" and ") { it.second })
    }

    private suspend fun trigger(reason: String) {
        val r = Store.rules.value
        val done = ArrayList<String>()
        val failed = ArrayList<String>()
        val summary = Store.sessionSummary()
        if (r.turnOffHotspot) {
            runCatching { HelperClient.setHotspot(false) }
                .onSuccess { done += "hotspot" }
                .onFailure { failed += "hotspot (${it.message})" }
        }
        if (r.turnOffData) {
            runCatching { HelperClient.setData(false) }
                .onSuccess { done += "mobile data" }
                .onFailure { failed += "mobile data (${it.message})" }
        }
        Store.disarmSilently()
        val title = if (done.isEmpty()) "Sleep mode couldn't turn things off" else "Turned off ${done.joinToString(" and ")}"
        val detail = buildString {
            append("Because $reason. ")
            append(summary)
            append('.')
            if (failed.isNotEmpty()) append(" Failed: ${failed.joinToString()}.")
        }
        Store.log(title, detail, if (done.isEmpty()) "error" else "off")
        Notifs.post(this, Notifs.SUMMARY_ID, Notifs.CH_SUMMARY, title, detail)
        SleepTileService.refresh(this)
    }

    private fun warnHelper(now: Long) {
        if (now - lastHelperWarn < 15 * 60_000L) return
        lastHelperWarn = now
        Notifs.post(
            this, Notifs.HELPER_ID, Notifs.CH_ALERTS, "Sleep mode can't work yet",
            "The helper isn't running. Connect your phone to the PC and run the start command.",
        )
    }

    private fun updateNotification(helper: Boolean, enabled: Boolean, devices: Int) {
        val today = formatBytes(UsageMath.today(Store.daily.value))
        val base = when {
            !helper -> "Helper not running · tap to set up"
            enabled -> "Hotspot on · $devices device${if (devices == 1) "" else "s"} · $today today"
            else -> "Hotspot off · $today today"
        }
        val text = if (Store.armed.value) "Sleep mode on · $base" else base
        getSystemService(NotificationManager::class.java).notify(Notifs.MONITOR_ID, Notifs.monitor(this, text))
    }

    private fun acquireWake() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DataManager:sleep").apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWake() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }
}

/**
 * Restarts the helper through the phone's own network ADB (127.0.0.1:5555).
 * Unplugging USB restarts adbd, which kills the helper; this brings it back.
 */
object HelperStarter {
    private var lastTry = 0L
    private val mutex = Mutex()

    /** Throttled background attempt; returns true if the helper was started. */
    suspend fun tryAutoStart(ctx: Context, now: Long): Boolean {
        if (now - lastTry < 15_000) return false
        lastTry = now
        return start(ctx).isSuccess
    }

    suspend fun start(ctx: Context): Result<String> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val open = AdbLocal.isListening()
            Live.adbTcp.value = open
            if (!open) return@withContext Result.failure(IllegalStateException("Network ADB is off. Run “adb tcpip 5555” from your PC."))
            Live.autoStarting.value = true
            val r = runCatching {
                HelperScript.write(ctx)
                val out = AdbLocal.shell(ctx, "sh ${HelperScript.devicePath(ctx)}")
                delay(800)
                if (!HelperClient.ping().running) throw IllegalStateException(out.ifBlank { "Helper didn't start" })
                out
            }
            Live.autoStarting.value = false
            Live.autoStartError.value = r.exceptionOrNull()?.message
            if (r.isSuccess) Store.log("Helper started", "Started on the phone through network ADB, no cable needed", "info")
            r
        }
    }
}

class SleepTileService : TileService() {
    companion object {
        fun refresh(ctx: Context) {
            runCatching { requestListeningState(ctx, ComponentName(ctx, SleepTileService::class.java)) }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        Store.init(this)
        update()
    }

    override fun onClick() {
        super.onClick()
        Store.init(this)
        Store.setArmed(!Store.armed.value)
        MonitorService.start(applicationContext)
        update()
    }

    private fun update() {
        val t = qsTile ?: return
        val on = Store.armed.value
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Sleep mode"
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (on) "On" else "Off"
        t.updateTile()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Store.init(context)
        Notifs.ensureChannels(context)
        Notifs.post(
            context, Notifs.HELPER_ID, Notifs.CH_ALERTS, "Start the Data Manager helper",
            "Your phone restarted. Connect it to your PC and run the start command to turn automatic controls back on.",
        )
        MonitorService.start(context)
    }
}
