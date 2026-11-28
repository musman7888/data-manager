package com.usman.datamanager.ui

import android.app.Application
import android.net.TrafficStats
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.usman.datamanager.data.Live
import com.usman.datamanager.data.Rules
import com.usman.datamanager.data.Store
import com.usman.datamanager.helper.HelperClient
import com.usman.datamanager.service.HelperStarter
import com.usman.datamanager.service.MonitorService
import com.usman.datamanager.service.SleepTileService
import com.usman.datamanager.util.Passwords
import com.usman.datamanager.util.SpeedTest
import com.usman.datamanager.util.formatMbps
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val goTo = MutableSharedFlow<Int>(extraBufferCapacity = 2)

    val testing = MutableStateFlow(false)
    val testPhase = MutableStateFlow("")
    val testMbps = MutableStateFlow(0.0)
    val busy = MutableStateFlow(false)
    val apLoading = MutableStateFlow(false)
    val apFromPhone = MutableStateFlow(false)
    val apReadError = MutableStateFlow<String?>(null)

    /** Last 60 seconds of live download/upload speed, for the sparkline. */
    val downHistory = MutableStateFlow<List<Double>>(emptyList())
    val upHistory = MutableStateFlow<List<Double>>(emptyList())

    private var pollJob: Job? = null

    fun toast(msg: String) {
        messages.tryEmit(msg)
    }

    fun setVisible(visible: Boolean) {
        pollJob?.cancel()
        pollJob = if (visible) viewModelScope.launch { poll() } else null
    }

    /** 1-second loop for the live speed gauge while the app is on screen. */
    private suspend fun poll() {
        var lastRx = -1L
        var lastTx = -1L
        var lastIface: String? = null
        // Some MediaTek phones report 0 for mobile-only stats; fall back to all interfaces.
        fun rxNow() = TrafficStats.getMobileRxBytes().takeIf { it > 0 } ?: TrafficStats.getTotalRxBytes()
        fun txNow() = TrafficStats.getMobileTxBytes().takeIf { it > 0 } ?: TrafficStats.getTotalTxBytes()
        var lastMRx = rxNow()
        var lastMTx = txNow()
        var lastT = SystemClock.elapsedRealtime()
        var tick = 0
        while (currentCoroutineContext().isActive) {
            if (tick % 5 == 0) Live.helper.value = HelperClient.ping()
            val st = if (Live.helper.value.running) HelperClient.status() else null
            if (Live.helper.value.running) Live.hotspot.value = st
            val now = SystemClock.elapsedRealtime()
            val dt = (now - lastT).coerceAtLeast(1) / 1000.0
            lastT = now
            val mRx = rxNow()
            val mTx = txNow()
            if (st != null && st.enabled && st.iface != null) {
                if (st.iface == lastIface && lastRx >= 0 && st.rx >= lastRx && st.tx >= lastTx) {
                    // On the hotspot interface, tx = data sent to devices (their download)
                    Live.downMbps.value = (st.tx - lastTx) * 8 / dt / 1e6
                    Live.upMbps.value = (st.rx - lastRx) * 8 / dt / 1e6
                }
                lastRx = st.rx
                lastTx = st.tx
                lastIface = st.iface
                Live.speedSource.value = "Live hotspot speed"
            } else {
                lastIface = null
                lastRx = -1
                if (mRx >= 0 && lastMRx >= 0 && mRx >= lastMRx && mTx >= lastMTx) {
                    Live.downMbps.value = (mRx - lastMRx) * 8 / dt / 1e6
                    Live.upMbps.value = (mTx - lastMTx) * 8 / dt / 1e6
                }
                Live.speedSource.value = "Live mobile data speed"
            }
            lastMRx = mRx
            lastMTx = mTx
            downHistory.value = (downHistory.value + Live.downMbps.value).takeLast(60)
            upHistory.value = (upHistory.value + Live.upMbps.value).takeLast(60)
            tick++
            delay(1000)
        }
    }

    fun refreshHelper() = viewModelScope.launch {
        val s = HelperClient.ping()
        Live.helper.value = s
        toast(if (s.running) "Helper is running. Everything is unlocked." else "Helper isn't running yet")
    }

    /** Starts the helper on the phone itself through network ADB (no cable). */
    fun startHelperNoPc() = viewModelScope.launch {
        toast("Starting helper… if a “Allow USB debugging?” popup appears, tick Always allow and tap Allow")
        val r = HelperStarter.start(getApplication())
        Live.helper.value = HelperClient.ping()
        toast(if (r.isSuccess) "Helper is running" else "Couldn't start: ${r.exceptionOrNull()?.message}")
    }

    val diagText = MutableStateFlow<String?>(null)

    fun runDiagnostics() = viewModelScope.launch {
        diagText.value = try {
            HelperClient.diag()
        } catch (e: Exception) {
            "Diagnostics failed: ${e.message}\n(Is the helper running and up to date? Tap Start helper.)"
        }
    }

    fun stopHelper() = viewModelScope.launch {
        HelperClient.stop()
        delay(600)
        Live.helper.value = HelperClient.ping()
        toast("Helper stopped")
    }

    fun runSpeedTest() {
        if (testing.value) return
        viewModelScope.launch {
            testing.value = true
            testMbps.value = 0.0
            testPhase.value = "download"
            try {
                val (d, u) = SpeedTest.measure { phase, mbps ->
                    testPhase.value = phase
                    testMbps.value = mbps
                }
                Store.setSpeed(d, u)
                Store.log("Speed test", "Download ${formatMbps(d)} Mbps · Upload ${formatMbps(u)} Mbps", "info")
            } catch (e: Exception) {
                toast("Speed test failed: ${e.message ?: "no connection"}")
            }
            testing.value = false
            testPhase.value = ""
        }
    }

    fun setArmed(on: Boolean) {
        Store.setArmed(on)
        MonitorService.start(getApplication())
        SleepTileService.refresh(getApplication())
        if (on && !Live.helper.value.running) toast("Sleep mode is on, but start the helper so it can turn things off")
        else if (on && Store.rules.value.activeCount == 0) toast("Turn on at least one rule below")
    }

    fun updateRules(f: (Rules) -> Rules) = Store.setRules(f(Store.rules.value))

    fun renameDevice(mac: String, name: String) = Store.renameDevice(mac, name)
    fun toggleTrusted(mac: String) = Store.toggleTrusted(mac)
    fun forgetDevice(mac: String) = Store.forgetDevice(mac)
    fun clearLogs() = Store.clearLogs()

    fun loadAp() = viewModelScope.launch {
        if (!Live.helper.value.running) return@launch
        apLoading.value = true
        try {
            val (s, p) = HelperClient.getAp()
            if (s.isNotBlank()) {
                Store.setAp(s, p)
                apFromPhone.value = true
                apReadError.value = null
            }
        } catch (e: Exception) {
            apFromPhone.value = false
            apReadError.value = e.message
        }
        apLoading.value = false
    }

    private suspend fun restartHotspotIfOn() {
        if (Live.hotspot.value?.enabled == true) {
            HelperClient.setHotspot(false)
            delay(3000)
            HelperClient.setHotspot(true)
        }
    }

    fun saveAp(ssid: String, pass: String, applyToPhone: Boolean) = viewModelScope.launch {
        if (ssid.isBlank()) return@launch toast("Hotspot name can't be empty")
        if (pass.length < 8) return@launch toast("Password must be at least 8 characters")
        busy.value = true
        if (applyToPhone && Live.helper.value.running) {
            try {
                HelperClient.setAp(ssid, pass)
                restartHotspotIfOn()
                apFromPhone.value = true
                Store.log("Hotspot updated", "Name and password changed on the phone", "info")
                toast("Hotspot updated")
            } catch (e: Exception) {
                toast("Your phone blocked the change (${e.message}). Saved in the app only.")
            }
        } else {
            toast("Saved")
        }
        Store.setAp(ssid, pass)
        busy.value = false
    }

    /** No per-device kick on Android 10: change the password and restart so only devices with the new QR can rejoin. */
    fun kickUnknown() = viewModelScope.launch {
        busy.value = true
        try {
            var ssid = Store.apSsid.value
            if (ssid.isBlank()) ssid = runCatching { HelperClient.getAp().first }.getOrDefault("")
            if (ssid.isBlank()) throw Exception("hotspot name unknown, add it in the Hotspot tab first")
            val pass = Passwords.generate()
            HelperClient.setAp(ssid, pass)
            Store.setAp(ssid, pass)
            HelperClient.setHotspot(false)
            delay(3000)
            HelperClient.setHotspot(true)
            Store.log("Unknown devices removed", "New password set and hotspot restarted", "kick")
            toast("Done. Scan the new QR code on your own devices.")
            goTo.tryEmit(3)
        } catch (e: Exception) {
            toast("Couldn't remove devices: ${e.message}")
        }
        busy.value = false
    }

    fun setHotspot(on: Boolean) = viewModelScope.launch {
        busy.value = true
        try {
            HelperClient.setHotspot(on)
            Store.log(if (on) "Hotspot turned on" else "Hotspot turned off", "From the app", "info")
            toast(if (on) "Turning hotspot on…" else "Hotspot turned off")
        } catch (e: Exception) {
            toast("Couldn't change hotspot: ${e.message}")
        }
        busy.value = false
    }

    fun setData(on: Boolean) = viewModelScope.launch {
        busy.value = true
        try {
            HelperClient.setData(on)
            Store.log(if (on) "Mobile data turned on" else "Mobile data turned off", "From the app", "info")
            toast(if (on) "Mobile data on" else "Mobile data off")
        } catch (e: Exception) {
            toast("Couldn't change mobile data: ${e.message}")
        }
        busy.value = false
    }
}
