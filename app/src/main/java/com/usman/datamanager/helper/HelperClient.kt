package com.usman.datamanager.helper

import android.content.Context
import com.usman.datamanager.data.Client
import com.usman.datamanager.data.HelperStatus
import com.usman.datamanager.data.HotspotStatus
import com.usman.datamanager.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket

class HelperException(message: String) : Exception(message)

/** App-side client for the helper's localhost socket. */
object HelperClient {
    private suspend fun call(cmd: String, args: JSONObject = JSONObject(), timeoutMs: Int = 8000): JSONObject =
        withContext(Dispatchers.IO) {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", HelperProtocol.PORT), 700)
                s.soTimeout = timeoutMs
                val w = BufferedWriter(OutputStreamWriter(s.getOutputStream()))
                w.write(JSONObject().put("token", Store.token).put("cmd", cmd).put("args", args).toString())
                w.newLine()
                w.flush()
                val line = BufferedReader(InputStreamReader(s.getInputStream())).readLine()
                    ?: throw HelperException("Helper closed the connection")
                val o = JSONObject(line)
                if (!o.optBoolean("ok")) throw HelperException(o.optString("error", "Helper error"))
                o
            }
        }

    suspend fun ping(): HelperStatus = try {
        val d = call("ping", timeoutMs = 3000).optJSONObject("data")
        HelperStatus(running = true, version = d?.optInt("version") ?: 0)
    } catch (e: HelperException) {
        HelperStatus(running = false, error = e.message)
    } catch (e: Exception) {
        HelperStatus(running = false)
    }

    suspend fun status(): HotspotStatus? = try {
        val d = call("status").getJSONObject("data")
        HotspotStatus(
            enabled = d.optBoolean("enabled"),
            iface = d.optString("iface").ifBlank { null },
            rx = d.optLong("rx"),
            tx = d.optLong("tx"),
        )
    } catch (e: Exception) {
        null
    }

    suspend fun clients(): List<Client>? = try {
        val a = call("clients").getJSONArray("data")
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Client(o.getString("ip"), o.getString("mac"), o.optString("state"))
        }
    } catch (e: Exception) {
        null
    }

    suspend fun setData(enable: Boolean) {
        call("data", JSONObject().put("enable", enable))
    }

    suspend fun setHotspot(enable: Boolean) {
        call("hotspot", JSONObject().put("enable", enable), timeoutMs = 15000)
    }

    suspend fun getAp(): Pair<String, String> {
        val d = call("ap_get").getJSONObject("data")
        return d.optString("ssid") to d.optString("password")
    }

    suspend fun setAp(ssid: String, password: String) {
        call("ap_set", JSONObject().put("ssid", ssid).put("password", password))
    }

    /** Human-readable report of what the helper sees, for troubleshooting. */
    suspend fun diag(): String {
        val d = call("diag", timeoutMs = 15000).getJSONObject("data")
        return buildString {
            appendLine("Helper v${HelperProtocol.VERSION} · API ${android.os.Build.VERSION.SDK_INT} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
            appendLine("chosen iface: ${d.optString("chosen").ifBlank { "NONE" }}  ${d.optString("counters")}")
            appendLine("apState: ${d.optInt("apState")}")
            appendLine("tethered (api): ${d.optJSONArray("reflectedIfaces")}  ${d.optString("reflectError")}")
            appendLine("known names up: ${d.optJSONArray("knownNames")}")
            appendLine("gateway ifaces: ${d.optJSONArray("gatewayIfaces")}")
            appendLine("mobile stats: rx=${android.net.TrafficStats.getMobileRxBytes()} tx=${android.net.TrafficStats.getMobileTxBytes()}")
            appendLine("--- ip addr"); appendLine(d.optString("addr"))
            appendLine("--- ip neigh"); appendLine(d.optString("neigh"))
            appendLine("--- /proc/net/dev"); append(d.optString("netdev"))
        }
    }

    suspend fun stop() {
        runCatching { call("stop") }
    }
}

/** Writes start.sh where `adb shell` can read it. */
object HelperScript {
    private const val MAIN_CLASS = "com.usman.datamanager.helper.HelperMain"

    fun devicePath(ctx: Context) = "/sdcard/Android/data/${ctx.packageName}/files/start.sh"
    fun command(ctx: Context) = "adb shell sh ${devicePath(ctx)}"

    fun write(ctx: Context) {
        val dir = ctx.getExternalFilesDir(null) ?: return
        val apk = ctx.applicationInfo.sourceDir
        val uid = ctx.applicationInfo.uid
        val pkg = ctx.packageName
        val lines = listOf(
            "#!/system/bin/sh",
            "# Data Manager helper starter. Run from a PC: ${command(ctx)}",
            "PKG=\"$pkg\"",
            "APK=\$(pm path \"\$PKG\" 2>/dev/null | head -n 1 | sed 's/^package://')",
            "[ -z \"\$APK\" ] && APK=\"$apk\"",
            "LOG=/data/local/tmp/dm_helper.log",
            "pkill -f datamanager_helper >/dev/null 2>&1",
            "sleep 1",
            "cd /",
            "if command -v setsid >/dev/null 2>&1; then RUN=\"setsid\"; else RUN=\"\"; fi",
            "echo \"--- start \$(date) setsid=\${RUN:-none}\" >> \$LOG",
            "# Start in a subshell so the helper is re-parented to init and survives unplugging the cable",
            "( \$RUN nohup app_process -Djava.class.path=\"\$APK\" /system/bin --nice-name=datamanager_helper $MAIN_CLASS \"${Store.token}\" \"$uid\" </dev/null >>\$LOG 2>&1 & )",
            "sleep 2",
            "if pgrep -f datamanager_helper >/dev/null 2>&1; then",
            "  echo \"Data Manager helper is running. You can unplug the cable.\"",
            "else",
            "  echo \"Helper failed to start. Open the app and check the setup steps.\"",
            "fi",
        )
        File(dir, "start.sh").writeText(lines.joinToString("\n", postfix = "\n"))
    }
}
