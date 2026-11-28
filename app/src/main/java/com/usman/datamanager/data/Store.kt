package com.usman.datamanager.data

import android.content.Context
import android.content.SharedPreferences
import com.usman.datamanager.util.UsageMath
import com.usman.datamanager.util.formatBytes
import com.usman.datamanager.util.formatDuration
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Live values that aren't persisted (shared by the UI and the monitor service). */
object Live {
    val helper = MutableStateFlow(HelperStatus(false))
    val hotspot = MutableStateFlow<HotspotStatus?>(null)
    val clients = MutableStateFlow<List<Client>>(emptyList())
    val downMbps = MutableStateFlow(0.0)
    val upMbps = MutableStateFlow(0.0)
    val speedSource = MutableStateFlow("Phone mobile data")
    /** Whether the phone's network ADB port (after `adb tcpip 5555`) is open. */
    val adbTcp = MutableStateFlow(false)
    val autoStartError = MutableStateFlow<String?>(null)
    val autoStarting = MutableStateFlow(false)
}

/** Persistent app state, backed by SharedPreferences. */
object Store {
    private lateinit var prefs: SharedPreferences
    private val lock = Any()

    var token: String = ""
        private set

    val rules = MutableStateFlow(Rules())
    val devices = MutableStateFlow<Map<String, KnownDevice>>(emptyMap())
    val logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val daily = MutableStateFlow<Map<String, Long>>(emptyMap())
    val armed = MutableStateFlow(false)
    val armedAt = MutableStateFlow(0L)
    val sessionBytes = MutableStateFlow(0L)
    val sessionStart = MutableStateFlow(0L)
    var sessionOpen = false
        private set
    val apSsid = MutableStateFlow("")
    val apPass = MutableStateFlow("")
    val speedDown = MutableStateFlow(0.0)
    val speedUp = MutableStateFlow(0.0)
    val speedAt = MutableStateFlow(0L)
    val alertNew = MutableStateFlow(true)

    fun init(ctx: Context) {
        synchronized(lock) { load(ctx) }
    }

    private fun load(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("dm", Context.MODE_PRIVATE)
        token = prefs.getString("token", null)
            ?: UUID.randomUUID().toString().replace("-", "").also { prefs.edit().putString("token", it).apply() }
        rules.value = runCatching { Rules.fromJson(JSONObject(prefs.getString("rules", "{}") ?: "{}")) }.getOrDefault(Rules())
        devices.value = runCatching {
            val a = JSONArray(prefs.getString("devices", "[]") ?: "[]")
            (0 until a.length()).map { KnownDevice.fromJson(a.getJSONObject(it)) }.associateBy { it.mac }
        }.getOrDefault(emptyMap())
        logs.value = runCatching {
            val a = JSONArray(prefs.getString("logs", "[]") ?: "[]")
            (0 until a.length()).map { LogEntry.fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        daily.value = runCatching {
            val o = JSONObject(prefs.getString("daily", "{}") ?: "{}")
            val m = HashMap<String, Long>()
            o.keys().forEach { m[it] = o.getLong(it) }
            m
        }.getOrDefault(emptyMap())
        armed.value = prefs.getBoolean("armed", false)
        armedAt.value = prefs.getLong("armedAt", 0)
        sessionBytes.value = prefs.getLong("sessBytes", 0)
        sessionStart.value = prefs.getLong("sessStart", 0)
        sessionOpen = prefs.getBoolean("sessOpen", false)
        apSsid.value = prefs.getString("apSsid", "") ?: ""
        apPass.value = prefs.getString("apPass", "") ?: ""
        speedDown.value = prefs.getFloat("spDown", 0f).toDouble()
        speedUp.value = prefs.getFloat("spUp", 0f).toDouble()
        speedAt.value = prefs.getLong("spAt", 0)
        alertNew.value = prefs.getBoolean("alertNew", true)
    }

    fun setRules(r: Rules) {
        rules.value = r
        prefs.edit().putString("rules", r.toJson().toString()).apply()
    }

    fun setArmed(on: Boolean) {
        if (armed.value == on) return
        val now = System.currentTimeMillis()
        armed.value = on
        if (on) armedAt.value = now
        prefs.edit().putBoolean("armed", on).putLong("armedAt", armedAt.value).apply()
        if (on) {
            val n = rules.value.activeCount
            log("Sleep mode on", if (n == 0) "No rules are enabled yet" else "Watching $n rule${if (n == 1) "" else "s"}", "sleep")
        } else {
            log("Sleep mode off", "Turned off by you", "sleep")
        }
    }

    /** Used when a rule fires: disarm without the "turned off by you" log line. */
    fun disarmSilently() {
        armed.value = false
        prefs.edit().putBoolean("armed", false).apply()
    }

    fun startSession(now: Long) = synchronized(lock) {
        sessionOpen = true
        sessionStart.value = now
        sessionBytes.value = 0
        prefs.edit().putBoolean("sessOpen", true).putLong("sessStart", now).putLong("sessBytes", 0).apply()
    }

    fun endSession() = synchronized(lock) {
        sessionOpen = false
        prefs.edit().putBoolean("sessOpen", false).apply()
    }

    fun sessionSummary(now: Long = System.currentTimeMillis()): String {
        val start = sessionStart.value
        val dur = if (start > 0) formatDuration(now - start) else "—"
        return "Hotspot ran $dur and used ${formatBytes(sessionBytes.value)}"
    }

    fun addUsage(bytes: Long) {
        if (bytes <= 0) return
        synchronized(lock) { recordUsage(bytes) }
    }

    private fun recordUsage(bytes: Long) {
        val k = UsageMath.key()
        val m = HashMap(daily.value)
        m[k] = (m[k] ?: 0L) + bytes
        if (m.size > 120) m.keys.sorted().take(m.size - 120).forEach { m.remove(it) }
        daily.value = m
        sessionBytes.value = sessionBytes.value + bytes
        prefs.edit()
            .putString("daily", JSONObject(m as Map<*, *>).toString())
            .putLong("sessBytes", sessionBytes.value)
            .apply()
    }

    /** Updates connection tracking; returns MACs seen for the first time. */
    fun updateDevices(connected: Set<String>, now: Long, dtMs: Long): List<String> = synchronized(lock) {
        val m = HashMap(devices.value)
        val fresh = ArrayList<String>()
        var changed = false
        for (mac in connected) {
            val d = m[mac]
            if (d == null) {
                m[mac] = KnownDevice(mac = mac, firstSeen = now, lastSeen = now, since = now)
                fresh += mac
            } else {
                m[mac] = d.copy(lastSeen = now, totalMs = d.totalMs + dtMs, since = if (d.since == 0L) now else d.since)
            }
            changed = true
        }
        for ((mac, d) in m) {
            if (mac !in connected && d.since != 0L) {
                m[mac] = d.copy(since = 0)
                changed = true
            }
        }
        if (changed) saveDevices(m)
        fresh
    }

    fun renameDevice(mac: String, name: String) = synchronized(lock) {
        val m = HashMap(devices.value)
        val d = m[mac] ?: KnownDevice(mac = mac, firstSeen = System.currentTimeMillis())
        m[mac] = d.copy(name = name.trim(), trusted = true)
        saveDevices(m)
    }

    fun toggleTrusted(mac: String) = synchronized(lock) {
        val m = HashMap(devices.value)
        val d = m[mac] ?: KnownDevice(mac = mac, firstSeen = System.currentTimeMillis())
        m[mac] = d.copy(trusted = !d.trusted)
        saveDevices(m)
    }

    fun forgetDevice(mac: String) = synchronized(lock) {
        val m = HashMap(devices.value)
        m.remove(mac)
        saveDevices(m)
        if (mac in rules.value.deviceMacs) setRules(rules.value.copy(deviceMacs = rules.value.deviceMacs - mac))
    }

    private fun saveDevices(m: Map<String, KnownDevice>) {
        devices.value = m
        val a = JSONArray()
        m.values.forEach { a.put(it.toJson()) }
        prefs.edit().putString("devices", a.toString()).apply()
    }

    fun log(title: String, detail: String, kind: String) = synchronized(lock) {
        val list = (listOf(LogEntry(System.currentTimeMillis(), title, detail, kind)) + logs.value).take(200)
        logs.value = list
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        prefs.edit().putString("logs", a.toString()).apply()
    }

    fun clearLogs() = synchronized(lock) {
        logs.value = emptyList()
        prefs.edit().putString("logs", "[]").apply()
    }

    fun setAp(ssid: String, pass: String) {
        apSsid.value = ssid
        apPass.value = pass
        prefs.edit().putString("apSsid", ssid).putString("apPass", pass).apply()
    }

    fun setSpeed(down: Double, up: Double) {
        speedDown.value = down
        speedUp.value = up
        speedAt.value = System.currentTimeMillis()
        prefs.edit().putFloat("spDown", down.toFloat()).putFloat("spUp", up.toFloat()).putLong("spAt", speedAt.value).apply()
    }

    fun setAlertNew(on: Boolean) {
        alertNew.value = on
        prefs.edit().putBoolean("alertNew", on).apply()
    }
}
