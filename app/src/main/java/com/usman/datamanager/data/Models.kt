package com.usman.datamanager.data

import org.json.JSONArray
import org.json.JSONObject

data class HelperStatus(val running: Boolean, val version: Int = 0, val error: String? = null)

data class HotspotStatus(val enabled: Boolean, val iface: String?, val rx: Long, val tx: Long)

data class Client(val ip: String, val mac: String, val state: String)

data class KnownDevice(
    val mac: String,
    val name: String = "",
    val trusted: Boolean = false,
    val firstSeen: Long = 0,
    val lastSeen: Long = 0,
    val totalMs: Long = 0,
    /** When the current connection started; 0 when not connected. */
    val since: Long = 0,
) {
    val displayName: String get() = name.ifBlank { "Unknown device" }

    fun toJson(): JSONObject = JSONObject()
        .put("mac", mac).put("name", name).put("trusted", trusted)
        .put("firstSeen", firstSeen).put("lastSeen", lastSeen).put("totalMs", totalMs).put("since", since)

    companion object {
        fun fromJson(o: JSONObject) = KnownDevice(
            mac = o.getString("mac"),
            name = o.optString("name"),
            trusted = o.optBoolean("trusted"),
            firstSeen = o.optLong("firstSeen"),
            lastSeen = o.optLong("lastSeen"),
            totalMs = o.optLong("totalMs"),
            since = o.optLong("since"),
        )
    }
}

data class LogEntry(val time: Long, val title: String, val detail: String, val kind: String) {
    fun toJson(): JSONObject = JSONObject().put("time", time).put("title", title).put("detail", detail).put("kind", kind)

    companion object {
        fun fromJson(o: JSONObject) = LogEntry(o.optLong("time"), o.optString("title"), o.optString("detail"), o.optString("kind"))
    }
}

data class Rules(
    val timeEnabled: Boolean = true,
    val hour: Int = 0,
    val minute: Int = 0,
    val deviceEnabled: Boolean = false,
    val deviceMacs: Set<String> = emptySet(),
    /** false = turn off when any selected device leaves, true = only when all are gone. */
    val deviceAll: Boolean = false,
    val graceMin: Int = 2,
    val idleEnabled: Boolean = false,
    val idleMin: Int = 30,
    val batteryEnabled: Boolean = false,
    val batteryPct: Int = 15,
    val capEnabled: Boolean = false,
    val capMb: Int = 2048,
    val matchAll: Boolean = false,
    val turnOffHotspot: Boolean = true,
    val turnOffData: Boolean = true,
) {
    val activeCount: Int
        get() = listOf(timeEnabled, deviceEnabled && deviceMacs.isNotEmpty(), idleEnabled, batteryEnabled, capEnabled).count { it }

    fun toJson(): JSONObject = JSONObject()
        .put("timeEnabled", timeEnabled).put("hour", hour).put("minute", minute)
        .put("deviceEnabled", deviceEnabled).put("deviceMacs", JSONArray(deviceMacs.toList()))
        .put("deviceAll", deviceAll).put("graceMin", graceMin)
        .put("idleEnabled", idleEnabled).put("idleMin", idleMin)
        .put("batteryEnabled", batteryEnabled).put("batteryPct", batteryPct)
        .put("capEnabled", capEnabled).put("capMb", capMb)
        .put("matchAll", matchAll).put("turnOffHotspot", turnOffHotspot).put("turnOffData", turnOffData)

    companion object {
        fun fromJson(o: JSONObject): Rules {
            val d = Rules()
            val macs = o.optJSONArray("deviceMacs")
            return Rules(
                timeEnabled = o.optBoolean("timeEnabled", d.timeEnabled),
                hour = o.optInt("hour", d.hour),
                minute = o.optInt("minute", d.minute),
                deviceEnabled = o.optBoolean("deviceEnabled", d.deviceEnabled),
                deviceMacs = if (macs == null) emptySet() else (0 until macs.length()).map { macs.getString(it) }.toSet(),
                deviceAll = o.optBoolean("deviceAll", d.deviceAll),
                graceMin = o.optInt("graceMin", d.graceMin),
                idleEnabled = o.optBoolean("idleEnabled", d.idleEnabled),
                idleMin = o.optInt("idleMin", d.idleMin),
                batteryEnabled = o.optBoolean("batteryEnabled", d.batteryEnabled),
                batteryPct = o.optInt("batteryPct", d.batteryPct),
                capEnabled = o.optBoolean("capEnabled", d.capEnabled),
                capMb = o.optInt("capMb", d.capMb),
                matchAll = o.optBoolean("matchAll", d.matchAll),
                turnOffHotspot = o.optBoolean("turnOffHotspot", d.turnOffHotspot),
                turnOffData = o.optBoolean("turnOffData", d.turnOffData),
            )
        }
    }
}
