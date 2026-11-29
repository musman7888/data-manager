package com.usman.datamanager.helper

import android.net.wifi.WifiConfiguration
import android.os.IBinder
import android.os.ResultReceiver
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * The privileged helper. It is started from a PC with
 * `adb shell sh /sdcard/Android/data/com.usman.datamanager/files/start.sh`
 * and runs as the shell user, which may toggle mobile data and the hotspot
 * and read the hotspot's neighbour table. The app talks to it over a
 * localhost socket, authenticated with a token and the caller's uid.
 *
 * This code runs outside the app process: it must never use a Context
 * or any app class that needs one.
 */
object HelperMain {
    private var token = ""
    private var allowedUid = -1

    @JvmStatic
    fun main(args: Array<String>) {
        token = args.getOrNull(0) ?: ""
        allowedUid = args.getOrNull(1)?.trim()?.toIntOrNull() ?: -1
        // Leave adb's session so unplugging USB doesn't take the helper down with it.
        try {
            android.system.Os.setsid()
            log("setsid ok, pid=${android.os.Process.myPid()}")
        } catch (t: Throwable) {
            log("setsid failed: ${t.message}")
        }
        // A crash in one request thread must not kill the whole helper.
        Thread.setDefaultUncaughtExceptionHandler { th, e -> log("uncaught in ${th.name}: ${e.stackTraceToString()}") }
        Runtime.getRuntime().addShutdownHook(Thread { log("shutting down") })
        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), HelperProtocol.PORT))
        log("listening on port ${HelperProtocol.PORT}, uid=${android.os.Process.myUid()}")
        while (true) {
            val socket = try {
                server.accept()
            } catch (e: Exception) {
                continue
            }
            thread(isDaemon = true) { handle(socket) }
        }
    }

    /** Appends to /data/local/tmp/dm_helper.log (stdout is redirected there by start.sh). */
    private fun log(msg: String) {
        try {
            val ts = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            println("$ts $msg")
            System.out.flush()
        } catch (_: Throwable) {
        }
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 20000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream()))
            val response = try {
                val line = reader.readLine() ?: return
                val req = JSONObject(line)
                if (req.optString("token") != token) {
                    throw SecurityException("Unauthorized: run the start command again from your PC")
                }
                if (allowedUid >= 0) {
                    val peer = Net.uidForPeerPort(socket.port)
                    if (peer != null && peer != allowedUid) throw SecurityException("Unauthorized app")
                }
                val data = dispatch(req.optString("cmd"), req.optJSONObject("args") ?: JSONObject())
                JSONObject().put("ok", true).put("data", data)
            } catch (t: Throwable) {
                val e = if (t is InvocationTargetException) (t.targetException ?: t) else t
                JSONObject().put("ok", false).put("error", e.message ?: e.javaClass.simpleName)
            }
            writer.write(response.toString())
            writer.newLine()
            writer.flush()
        } catch (_: Throwable) {
        } finally {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun dispatch(cmd: String, args: JSONObject): Any = when (cmd) {
        "ping" -> JSONObject().put("version", HelperProtocol.VERSION).put("uid", android.os.Process.myUid())
        "status" -> Hotspot.status()
        "clients" -> Hotspot.clients()
        "data" -> {
            val out = Shell.run(if (args.optBoolean("enable")) "svc data enable" else "svc data disable")
            JSONObject().put("done", true).put("out", out)
        }
        "hotspot" -> Hotspot.setEnabled(args.optBoolean("enable"))
        "diag" -> Hotspot.diag()
        "ap_get" -> Hotspot.getConfig()
        "ap_set" -> Hotspot.setConfig(args.getString("ssid"), args.getString("password"))
        "stop" -> {
            thread {
                Thread.sleep(300)
                System.exit(0)
            }
            JSONObject().put("done", true)
        }
        else -> throw IllegalArgumentException("Unknown command: $cmd")
    }
}

internal object Net {
    /** Finds the uid owning the client end of a localhost connection. */
    fun uidForPeerPort(port: Int): Int? {
        val peer = String.format("%04X", port)
        val server = String.format("%04X", HelperProtocol.PORT)
        for (path in arrayOf("/proc/net/tcp", "/proc/net/tcp6")) {
            val lines = try {
                File(path).readLines()
            } catch (_: Throwable) {
                continue
            }
            for (line in lines.drop(1)) {
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 8) continue
                if (parts[1].endsWith(":$peer") && parts[2].endsWith(":$server")) return parts[7].toIntOrNull()
            }
        }
        return null
    }
}

internal object Shell {
    fun run(cmd: String): String {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        return out.trim()
    }
}

/** Reflection access to framework binder interfaces (no hidden-API limits in app_process). */
internal object Hidden {
    private val stubs = mapOf(
        "connectivity" to "android.net.IConnectivityManager\$Stub",
        "wifi" to "android.net.wifi.IWifiManager\$Stub",
    )
    private val cache = HashMap<String, Any>()

    @Synchronized
    fun service(name: String): Any {
        cache[name]?.let { return it }
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, name) as? IBinder ?: throw IllegalStateException("$name service not found")
        val stub = Class.forName(stubs.getValue(name))
        val iface = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            ?: throw IllegalStateException("$name interface unavailable")
        cache[name] = iface
        return iface
    }

    fun method(target: Any, name: String, argCount: Int? = null): Method? =
        target.javaClass.methods.firstOrNull { it.name == name && (argCount == null || it.parameterTypes.size == argCount) }

    fun call(target: Any, name: String, vararg args: Any?): Any? {
        val m = method(target, name, args.size) ?: throw NoSuchMethodException(name)
        return m.invoke(target, *args)
    }
}

@Suppress("DEPRECATION")
internal object Hotspot {
    private const val CALLER = "com.android.shell"
    private const val TETHERING_WIFI = 0

    private data class Neigh(val ip: String, val mac: String, val state: String)

    var lastTetherError: String? = null
        private set
    private var cachedIface: String? = null
    private var cachedAt = 0L

    private val notHotspot = listOf("lo", "wlan0", "ccmni", "rmnet", "dummy", "tun", "ifb", "sit", "ip6", "p2p", "rndis", "usb", "bt", "ncm", "eth")

    private fun reflectedIfaces(): List<String> = try {
        @Suppress("UNCHECKED_CAST")
        val arr = Hidden.call(Hidden.service("connectivity"), "getTetheredIfaces") as? Array<String>
        lastTetherError = null
        arr?.toList() ?: emptyList()
    } catch (t: Throwable) {
        val e = if (t is InvocationTargetException) (t.targetException ?: t) else t
        lastTetherError = "${e.javaClass.simpleName}: ${e.message}"
        emptyList()
    }

    /** Known hotspot interface names that are up (have an IPv4 address). */
    private fun knownNames(): List<String> {
        val up = ifacesWithAddress().keys
        return listOf("ap0", "swlan0", "wlan1", "softap0", "wlan2", "wifi_ap", "ap1").filter { it in up }
    }

    /** Any other non-mobile, non-Wi-Fi-client interface with an IPv4 address. */
    private fun gatewayIfaces(): List<String> =
        ifacesWithAddress().keys.filter { name -> notHotspot.none { name.startsWith(it) } }

    private fun wifiIface(): String? {
        val now = System.currentTimeMillis()
        if (now - cachedAt < 8000) return cachedIface
        val fromApi = reflectedIfaces().filter { n -> listOf("rndis", "usb", "bt", "ncm", "eth").none { n.startsWith(it) } }
        val found = fromApi.firstOrNull() ?: knownNames().firstOrNull() ?: gatewayIfaces().firstOrNull()
        cachedIface = found
        cachedAt = now
        return found
    }

    fun diag(): JSONObject {
        cachedAt = 0
        val o = JSONObject()
        o.put("reflectedIfaces", JSONArray(reflectedIfaces()))
        o.put("reflectError", lastTetherError ?: "")
        o.put("knownNames", JSONArray(knownNames()))
        o.put("gatewayIfaces", JSONArray(gatewayIfaces()))
        val chosen = wifiIface()
        o.put("chosen", chosen ?: "")
        o.put("counters", chosen?.let { netDev()[it]?.let { c -> "rx=${c.first} tx=${c.second}" } } ?: "")
        o.put("apState", apState())
        o.put("addr", runCatching { Shell.run("ip -4 -o addr show") }.getOrDefault(""))
        o.put("neigh", runCatching { Shell.run("ip -4 neigh") }.getOrDefault(""))
        o.put("netdev", runCatching { File("/proc/net/dev").readText() }.getOrDefault(""))
        return o
    }

    private fun apState(): Int = try {
        (Hidden.call(Hidden.service("wifi"), "getWifiApEnabledState") as? Int) ?: -1
    } catch (_: Throwable) {
        -1
    }

    // Byte counters per interface from /proc/net/dev. Android 10 denies the shell user
    // access to the per-interface statistics files under /sys/class/net.
    private fun netDev(): Map<String, Pair<Long, Long>> {
        val m = HashMap<String, Pair<Long, Long>>()
        try {
            File("/proc/net/dev").readLines().drop(2).forEach { line ->
                val name = line.substringBefore(':').trim()
                val f = line.substringAfter(':').trim().split(Regex("\\s+"))
                if (name.isNotEmpty() && f.size >= 9) m[name] = (f[0].toLongOrNull() ?: 0L) to (f[8].toLongOrNull() ?: 0L)
            }
        } catch (_: Throwable) {
        }
        return m
    }

    /** Interfaces that currently have an IPv4 address. */
    private fun ifacesWithAddress(): Map<String, String> {
        val res = LinkedHashMap<String, String>()
        val out = try {
            Shell.run("ip -4 -o addr show")
        } catch (_: Throwable) {
            ""
        }
        for (line in out.lines()) {
            val t = line.trim().split(Regex("\\s+"))
            if (t.size < 4) continue
            res[t[1].removeSuffix(":").substringBefore('@')] = t[3].substringBefore('/')
        }
        return res
    }

    fun status(): JSONObject {
        val iface = wifiIface()
        val state = apState()
        // 12 = enabling, 13 = enabled (WifiManager.WIFI_AP_STATE_*)
        val enabled = when (state) {
            12, 13 -> true
            -1 -> iface != null
            else -> false
        }
        val o = JSONObject().put("enabled", enabled).put("apState", state)
        if (iface != null) {
            val c = netDev()[iface]
            o.put("iface", iface)
            o.put("rx", c?.first ?: 0L)
            o.put("tx", c?.second ?: 0L)
        }
        return o
    }

    private fun neighbours(iface: String): List<Neigh> {
        val list = ArrayList<Neigh>()
        val out = try {
            Shell.run("ip -4 neigh show dev $iface")
        } catch (_: Throwable) {
            ""
        }
        for (line in out.lines()) {
            val t = line.trim().split(Regex("\\s+"))
            val idx = t.indexOf("lladdr")
            if (idx < 1 || idx + 1 >= t.size) continue
            list.add(Neigh(t[0], t[idx + 1].lowercase(), t.last().uppercase()))
        }
        if (list.isEmpty()) {
            try {
                File("/proc/net/arp").readLines().drop(1).forEach { line ->
                    val t = line.trim().split(Regex("\\s+"))
                    if (t.size >= 6 && t[5] == iface && t[3] != "00:00:00:00:00:00") {
                        list.add(Neigh(t[0], t[3].lowercase(), if (t[2] == "0x2") "STALE" else "FAILED"))
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return list
    }

    /** Sending any packet makes the kernel re-verify a stale neighbour, so devices that left turn FAILED. */
    private fun poke(ip: String) {
        try {
            DatagramSocket().use { s -> s.send(DatagramPacket(ByteArray(1), 1, InetAddress.getByName(ip), 9)) }
        } catch (_: Throwable) {
        }
    }

    fun clients(): JSONArray {
        val arr = JSONArray()
        val iface = wifiIface() ?: return arr
        val entries = neighbours(iface)
        entries.filter { it.state != "REACHABLE" && it.state != "PERMANENT" }.forEach { poke(it.ip) }
        entries.filter { it.state != "FAILED" && it.state != "INCOMPLETE" }
            .distinctBy { it.mac }
            .forEach { arr.put(JSONObject().put("ip", it.ip).put("mac", it.mac).put("state", it.state)) }
        return arr
    }

    fun setEnabled(enable: Boolean): JSONObject {
        val cm = Hidden.service("connectivity")
        if (enable) {
            val m = Hidden.method(cm, "startTethering")
                ?: throw UnsupportedOperationException("Turning the hotspot on isn't supported on this Android version")
            when (m.parameterTypes.size) {
                4 -> m.invoke(cm, TETHERING_WIFI, ResultReceiver(null), false, CALLER)
                3 -> m.invoke(cm, TETHERING_WIFI, ResultReceiver(null), false)
                else -> throw UnsupportedOperationException("Unsupported startTethering signature")
            }
        } else {
            val m = Hidden.method(cm, "stopTethering")
                ?: throw UnsupportedOperationException("Turning the hotspot off isn't supported on this Android version")
            when (m.parameterTypes.size) {
                2 -> m.invoke(cm, TETHERING_WIFI, CALLER)
                1 -> m.invoke(cm, TETHERING_WIFI)
                else -> throw UnsupportedOperationException("Unsupported stopTethering signature")
            }
        }
        return JSONObject().put("done", true)
    }

    fun getConfig(): JSONObject {
        val wifi = Hidden.service("wifi")
        // Android 11+
        Hidden.method(wifi, "getSoftApConfiguration", 0)?.let { m ->
            val c = m.invoke(wifi)
            if (c != null) {
                val ssid = runCatching { c.javaClass.getMethod("getSsid").invoke(c) as? String }.getOrNull()
                val pass = runCatching { c.javaClass.getMethod("getPassphrase").invoke(c) as? String }.getOrNull()
                if (ssid != null) return JSONObject().put("ssid", ssid).put("password", pass ?: "")
            }
        }
        // Android 10 and older
        val cfg = Hidden.call(wifi, "getWifiApConfiguration") as? WifiConfiguration
            ?: throw IllegalStateException("Hotspot settings unavailable")
        return JSONObject()
            .put("ssid", cfg.SSID?.trim('"') ?: "")
            .put("password", cfg.preSharedKey?.trim('"') ?: "")
    }

    fun setConfig(ssid: String, password: String): JSONObject {
        require(ssid.isNotBlank()) { "Hotspot name can't be empty" }
        require(password.length >= 8) { "Password must be at least 8 characters" }
        val wifi = Hidden.service("wifi")
        val current = try {
            Hidden.call(wifi, "getWifiApConfiguration") as? WifiConfiguration
        } catch (_: Throwable) {
            null
        }
        val cfg = current ?: WifiConfiguration()
        cfg.SSID = ssid
        cfg.preSharedKey = password
        cfg.allowedKeyManagement.clear()
        cfg.allowedKeyManagement.set(4) // KeyMgmt.WPA2_PSK
        val m = Hidden.method(wifi, "setWifiApConfiguration")
            ?: throw UnsupportedOperationException("Changing hotspot settings isn't supported on this Android version")
        val ok = when (m.parameterTypes.size) {
            2 -> m.invoke(wifi, cfg, CALLER)
            1 -> m.invoke(wifi, cfg)
            else -> throw UnsupportedOperationException("Unsupported setWifiApConfiguration signature")
        }
        if (ok == false) throw IllegalStateException("Phone refused the new hotspot settings")
        return JSONObject().put("done", true)
    }
}
