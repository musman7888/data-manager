package com.usman.datamanager.util

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

fun formatBytes(b: Long): String {
    val v = b.coerceAtLeast(0).toDouble()
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        v < kb -> "${v.toLong()} B"
        v < mb -> String.format(Locale.US, "%.0f KB", v / kb)
        v < 10 * mb -> String.format(Locale.US, "%.1f MB", v / mb)
        v < gb -> String.format(Locale.US, "%.0f MB", v / mb)
        else -> String.format(Locale.US, "%.2f GB", v / gb)
    }
}

fun formatMbps(m: Double): String = when {
    m <= 0.0 -> "0"
    m < 10 -> String.format(Locale.US, "%.1f", m)
    else -> String.format(Locale.US, "%.0f", m)
}

fun formatDuration(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    val h = m / 60
    return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
}

fun timeAgo(t: Long, now: Long = System.currentTimeMillis()): String {
    if (t <= 0) return "never"
    val d = now - t
    return when {
        d < 60_000 -> "just now"
        d < 3_600_000 -> "${d / 60_000} min ago"
        d < 86_400_000 -> "${d / 3_600_000} h ago"
        else -> "${d / 86_400_000} d ago"
    }
}

fun formatClock(t: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(t))

fun formatDayTime(t: Long): String = SimpleDateFormat("EEE d MMM · h:mm a", Locale.getDefault()).format(Date(t))

fun formatHm(h: Int, m: Int): String {
    val c = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, h)
        set(Calendar.MINUTE, m)
    }
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(c.time)
}

/** Next time hh:mm happens after [from]. */
fun nextTimeAfter(from: Long, hour: Int, minute: Int): Long {
    val c = Calendar.getInstance().apply {
        timeInMillis = from
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (c.timeInMillis <= from) c.add(Calendar.DAY_OF_YEAR, 1)
    return c.timeInMillis
}

object UsageMath {
    private fun fmt() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun key(t: Long = System.currentTimeMillis()): String = fmt().format(Date(t))

    fun today(d: Map<String, Long>): Long = d[key()] ?: 0L

    fun lastDays(d: Map<String, Long>, n: Int): List<Pair<String, Long>> {
        val f = fmt()
        val label = SimpleDateFormat(if (n <= 7) "EEE" else "d", Locale.getDefault())
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -(n - 1))
        val out = ArrayList<Pair<String, Long>>()
        repeat(n) {
            out += label.format(cal.time) to (d[f.format(cal.time)] ?: 0L)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return out
    }

    fun week(d: Map<String, Long>): Long = lastDays(d, 7).sumOf { it.second }

    fun month(d: Map<String, Long>): Long {
        val prefix = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        return d.filterKeys { it.startsWith(prefix) }.values.sum()
    }
}

object Passwords {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
    private val rnd = SecureRandom()

    fun generate(length: Int = 12): String = buildString {
        repeat(length) { append(ALPHABET[rnd.nextInt(ALPHABET.length)]) }
    }
}

object QrGen {
    private fun esc(s: String) = s
        .replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
        .replace(":", "\\:").replace("\"", "\\\"")

    fun wifiText(ssid: String, pass: String): String =
        if (pass.isEmpty()) "WIFI:T:nopass;S:${esc(ssid)};;" else "WIFI:T:WPA;S:${esc(ssid)};P:${esc(pass)};;"

    fun wifi(ssid: String, pass: String, size: Int = 640): ImageBitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8")
        val m = QRCodeWriter().encode(wifiText(ssid, pass), BarcodeFormat.QR_CODE, size, size, hints)
        val dark = 0xFF0B1020.toInt()
        val light = 0xFFFFFFFF.toInt()
        val px = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) px[y * size + x] = if (m.get(x, y)) dark else light
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

/** Measures max speed with Cloudflare's public speed endpoints. */
object SpeedTest {
    private const val DOWN_URL = "https://speed.cloudflare.com/__down?bytes=25000000"
    private const val UP_URL = "https://speed.cloudflare.com/__up"

    suspend fun measure(onProgress: (String, Double) -> Unit): Pair<Double, Double> = withContext(Dispatchers.IO) {
        val down = download(onProgress)
        val up = runCatching { upload(onProgress) }.getOrDefault(0.0)
        down to up
    }

    private suspend fun download(onProgress: (String, Double) -> Unit): Double = coroutineScope {
        val total = AtomicLong(0)
        val start = System.nanoTime()
        val durNs = 8_000_000_000L
        val jobs = List(3) {
            launch(Dispatchers.IO) {
                val buf = ByteArray(64 * 1024)
                while (isActive && System.nanoTime() - start < durNs) {
                    val c = URL(DOWN_URL).openConnection() as HttpURLConnection
                    c.connectTimeout = 6000
                    c.readTimeout = 6000
                    try {
                        c.inputStream.use { ins ->
                            while (System.nanoTime() - start < durNs) {
                                val n = ins.read(buf)
                                if (n < 0) break
                                total.addAndGet(n.toLong())
                            }
                        }
                    } catch (e: IOException) {
                        if (total.get() == 0L) throw e
                    } finally {
                        c.disconnect()
                    }
                }
            }
        }
        while (jobs.any { it.isActive }) {
            delay(200)
            val el = (System.nanoTime() - start) / 1e9
            if (el > 0.5) onProgress("download", total.get() * 8 / el / 1e6)
        }
        jobs.joinAll()
        val el = ((System.nanoTime() - start) / 1e9).coerceAtLeast(0.001)
        total.get() * 8 / el / 1e6
    }

    private suspend fun upload(onProgress: (String, Double) -> Unit): Double = coroutineScope {
        val total = AtomicLong(0)
        val start = System.nanoTime()
        val durNs = 6_000_000_000L
        val perRequest = 8L * 1024 * 1024
        val jobs = List(2) {
            launch(Dispatchers.IO) {
                val chunk = Random.nextBytes(64 * 1024)
                while (isActive && System.nanoTime() - start < durNs) {
                    val c = URL(UP_URL).openConnection() as HttpURLConnection
                    c.doOutput = true
                    c.requestMethod = "POST"
                    c.connectTimeout = 6000
                    c.readTimeout = 6000
                    c.setFixedLengthStreamingMode(perRequest)
                    c.setRequestProperty("Content-Type", "application/octet-stream")
                    try {
                        c.outputStream.use { os ->
                            var sent = 0L
                            while (sent < perRequest && System.nanoTime() - start < durNs) {
                                os.write(chunk)
                                sent += chunk.size
                                total.addAndGet(chunk.size.toLong())
                            }
                        }
                        runCatching { c.inputStream.use { it.readBytes() } }
                    } catch (_: IOException) {
                    } finally {
                        c.disconnect()
                    }
                }
            }
        }
        while (jobs.any { it.isActive }) {
            delay(200)
            val el = (System.nanoTime() - start) / 1e9
            if (el > 0.5) onProgress("upload", total.get() * 8 / el / 1e6)
        }
        jobs.joinAll()
        val el = ((System.nanoTime() - start) / 1e9).coerceAtLeast(0.001)
        total.get() * 8 / el / 1e6
    }
}
