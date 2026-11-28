package com.usman.datamanager.adb

import android.content.Context
import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

/**
 * Minimal ADB client that talks to the phone's own adbd on 127.0.0.1:5555
 * (available after `adb tcpip 5555` until the next reboot). Used to restart
 * the helper without a PC. The first connection makes the phone show
 * "Allow USB debugging?" for this app's key.
 */
object AdbLocal {
    const val PORT = 5555

    private const val A_CNXN = 0x4e584e43
    private const val A_AUTH = 0x48545541
    private const val A_OPEN = 0x4e45504f
    private const val A_OKAY = 0x59414b4f
    private const val A_CLSE = 0x45534c43
    private const val A_WRTE = 0x45545257

    private const val AUTH_TOKEN = 1
    private const val AUTH_SIGNATURE = 2
    private const val AUTH_RSAPUBLICKEY = 3

    private class Msg(val cmd: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    fun isListening(): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", PORT), 600) }
        true
    } catch (e: Exception) {
        false
    }

    /** Runs [command] through adbd's shell service and returns its output. Blocking. */
    fun shell(ctx: Context, command: String, authTimeoutMs: Int = 45_000): String {
        val kp = AdbKey.get(ctx)
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", PORT), 1500)
            s.tcpNoDelay = true
            s.soTimeout = authTimeoutMs
            val ins = DataInputStream(BufferedInputStream(s.getInputStream()))
            val out = BufferedOutputStream(s.getOutputStream())

            send(out, A_CNXN, 0x01000000, 256 * 1024, "host::datamanager\u0000".toByteArray())
            var sentSignature = false
            var sentPublicKey = false
            while (true) {
                val m = read(ins)
                if (m.cmd == A_CNXN) break
                if (m.cmd != A_AUTH || m.arg0 != AUTH_TOKEN) throw IOException("Unexpected reply from adb")
                when {
                    !sentSignature -> {
                        send(out, A_AUTH, AUTH_SIGNATURE, 0, AdbKey.sign(kp, m.data))
                        sentSignature = true
                    }
                    !sentPublicKey -> {
                        send(out, A_AUTH, AUTH_RSAPUBLICKEY, 0, AdbKey.publicKey(kp))
                        sentPublicKey = true
                    }
                    else -> throw IOException("Debugging permission was not allowed on the phone")
                }
            }

            s.soTimeout = 20_000
            val localId = 1
            send(out, A_OPEN, localId, 0, "shell:$command\u0000".toByteArray())
            val sb = StringBuilder()
            while (true) {
                val m = try {
                    read(ins)
                } catch (e: SocketTimeoutException) {
                    break
                }
                when (m.cmd) {
                    A_WRTE -> {
                        sb.append(String(m.data))
                        send(out, A_OKAY, localId, m.arg0, ByteArray(0))
                    }
                    A_CLSE -> {
                        send(out, A_CLSE, localId, m.arg0, ByteArray(0))
                        break
                    }
                    else -> Unit
                }
            }
            return sb.toString().trim()
        }
    }

    private fun send(out: OutputStream, cmd: Int, arg0: Int, arg1: Int, data: ByteArray) {
        var sum = 0
        for (x in data) sum += x.toInt() and 0xff
        val b = ByteBuffer.allocate(24 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(cmd).putInt(arg0).putInt(arg1).putInt(data.size).putInt(sum).putInt(cmd.inv()).put(data)
        out.write(b.array())
        out.flush()
    }

    private fun read(ins: DataInputStream): Msg {
        val h = ByteArray(24)
        ins.readFully(h)
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = b.int
        val a0 = b.int
        val a1 = b.int
        val len = b.int
        if (len < 0 || len > 1024 * 1024) throw IOException("Bad adb message")
        val data = ByteArray(len)
        if (len > 0) ins.readFully(data)
        return Msg(cmd, a0, a1, data)
    }
}

/** The app's own ADB RSA key, created once and kept in private storage. */
object AdbKey {
    private val SHA1_DIGEST_INFO = intArrayOf(
        0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
    ).map { it.toByte() }.toByteArray()

    @Synchronized
    fun get(ctx: Context): KeyPair {
        val dir = File(ctx.filesDir, "adbkey").apply { mkdirs() }
        val priv = File(dir, "private.der")
        val pub = File(dir, "public.der")
        if (priv.exists() && pub.exists()) {
            runCatching {
                val kf = KeyFactory.getInstance("RSA")
                return KeyPair(
                    kf.generatePublic(X509EncodedKeySpec(pub.readBytes())),
                    kf.generatePrivate(PKCS8EncodedKeySpec(priv.readBytes())),
                )
            }
        }
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val kp = kpg.generateKeyPair()
        priv.writeBytes(kp.private.encoded)
        pub.writeBytes(kp.public.encoded)
        return kp
    }

    /** adbd verifies with RSA_verify(NID_sha1, token): PKCS#1 v1.5 type 1 over SHA-1 DigestInfo + token. */
    fun sign(kp: KeyPair, token: ByteArray): ByteArray {
        val k = 256
        val payload = SHA1_DIGEST_INFO + token
        val em = ByteArray(k)
        em[0] = 0
        em[1] = 1
        val psEnd = k - payload.size - 1
        for (i in 2 until psEnd) em[i] = 0xff.toByte()
        em[psEnd] = 0
        System.arraycopy(payload, 0, em, psEnd + 1, payload.size)
        val c = Cipher.getInstance("RSA/ECB/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, kp.private)
        return c.doFinal(em)
    }

    /** Android's mincrypt RSAPublicKey struct, base64 + " name\0". */
    fun publicKey(kp: KeyPair): ByteArray {
        val pub = kp.public as RSAPublicKey
        val n = pub.modulus
        val r32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = r32.subtract(n.mod(r32).modInverse(r32)).mod(r32).toLong().toInt()
        val rr = BigInteger.ONE.shiftLeft(4096).mod(n)
        val b = ByteBuffer.allocate(4 + 4 + 256 + 256 + 4).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(64)
        b.putInt(n0inv)
        b.put(littleEndian(n, 256))
        b.put(littleEndian(rr, 256))
        b.putInt(pub.publicExponent.toInt())
        val s = Base64.encodeToString(b.array(), Base64.NO_WRAP) + " DataManager@phone\u0000"
        return s.toByteArray()
    }

    private fun littleEndian(v: BigInteger, len: Int): ByteArray {
        val be = v.toByteArray()
        val out = ByteArray(len)
        for (i in 0 until len) {
            val idx = be.size - 1 - i
            out[i] = if (idx >= 0) be[idx] else 0
        }
        return out
    }
}
