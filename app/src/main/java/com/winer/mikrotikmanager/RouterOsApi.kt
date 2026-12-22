package com.winer.mikrotikmanager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

private const val CONNECT_TIMEOUT_MS = 8000
private const val READ_TIMEOUT_MS = 15000

/**
 * RouterOS API client (word/sentence protocol).
 *
 * - RouterOS v6.43+ and v7: plain /login with name + password.
 * - RouterOS older than v6.43: MD5 challenge-response login.
 * - API-SSL (8729): the router certificate is pinned. When [pinnedSha256] is null the
 *   certificate is accepted once (trust on first use) and its fingerprint is exposed
 *   through [serverSha256] so the caller can store it. A later mismatch is refused.
 *
 * All calls share one socket, so every request is serialized through [lock].
 */
class RouterOsApi(
    private val host: String,
    private val port: Int,
    private val username: String,
    private val password: String,
    private val useTls: Boolean,
    private val pinnedSha256: String? = null
) {
    private val lock = Mutex()
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null

    /** SHA-256 of the router's TLS certificate (uppercase hex, no separators). Null for plain API. */
    var serverSha256: String? = null
        private set

    suspend fun login() {
        lock.withLock {
            withContext(Dispatchers.IO) {
                openSocket()
                writeSentence(listOf("/login", "=name=$username", "=password=$password"))
                var reply = readSentence()

                // Older RouterOS answers !done with a =ret= challenge instead of accepting the password.
                val challenge = attribute(reply, "ret")
                if (reply.firstOrNull() == "!done" && challenge != null) {
                    writeSentence(listOf("/login", "=name=$username", "=response=${legacyResponse(challenge)}"))
                    reply = readSentence()
                }

                throwIfTrap(reply)
                if (reply.firstOrNull() != "!done") throw IOException("Unexpected reply from router")
            }
        }
    }

    /** Runs a command and returns each !re sentence as a key/value map. */
    suspend fun command(words: List<String>): List<Map<String, String>> = lock.withLock {
        withContext(Dispatchers.IO) {
            writeSentence(words)
            val rows = mutableListOf<Map<String, String>>()
            var done = false
            while (!done) {
                val reply = readSentence()
                when (reply.firstOrNull()) {
                    "!re" -> rows.add(attributes(reply))
                    "!done" -> done = true
                    "!trap", "!fatal" -> throwIfTrap(reply)
                }
            }
            rows
        }
    }

    /**
     * Permission set of the logged-in account, taken from its group policy
     * (for example "read", "write", "ppp", "api"). An empty set means nothing could be read.
     */
    suspend fun policies(): Set<String> {
        val group = command(listOf("/user/print", "?name=$username")).firstOrNull()?.get("group")
            ?: return emptySet()
        val policy = command(listOf("/user/group/print", "?name=$group")).firstOrNull()?.get("policy")
            ?: return emptySet()
        return policy.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    // ---- PPP secrets ----

    suspend fun setSecretDisabled(id: String, disabled: Boolean) {
        command(listOf(if (disabled) "/ppp/secret/disable" else "/ppp/secret/enable", "=.id=$id"))
    }

    suspend fun removeSecret(id: String) {
        command(listOf("/ppp/secret/remove", "=.id=$id"))
    }

    /** Adds a secret when [id] is null, otherwise updates the existing one. */
    suspend fun saveSecret(id: String?, fields: Map<String, String>) {
        val args = fields.map { (key, value) -> "=$key=$value" }
        if (id == null) {
            command(listOf("/ppp/secret/add") + args)
        } else {
            command(listOf("/ppp/secret/set", "=.id=$id") + args)
        }
    }

    // ---- PPP active sessions ----

    suspend fun removeActive(id: String) {
        command(listOf("/ppp/active/remove", "=.id=$id"))
    }

    // ---- Interfaces ----

    suspend fun setInterfaceDisabled(id: String, disabled: Boolean) {
        command(listOf(if (disabled) "/interface/disable" else "/interface/enable", "=.id=$id"))
    }

    /** One sample of an interface's rate in bits per second: (rx, tx). */
    suspend fun trafficOnce(name: String): Pair<Long, Long> {
        val row = command(listOf("/interface/monitor-traffic", "=interface=$name", "=once=")).firstOrNull()
            ?: return 0L to 0L
        val rx = row["rx-bits-per-second"]?.toLongOrNull() ?: 0L
        val tx = row["tx-bits-per-second"]?.toLongOrNull() ?: 0L
        return rx to tx
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    private fun openSocket() {
        val raw = Socket()
        try {
            raw.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            raw.soTimeout = READ_TIMEOUT_MS
            val s: Socket = if (useTls) {
                val ctx = SSLContext.getInstance("TLS")
                ctx.init(null, arrayOf(PinningTrustManager(pinnedSha256) { serverSha256 = it }), null)
                (ctx.socketFactory.createSocket(raw, host, port, true) as SSLSocket).also { it.startHandshake() }
            } else {
                raw
            }
            socket = s
            input = BufferedInputStream(s.getInputStream())
            output = BufferedOutputStream(s.getOutputStream())
        } catch (e: Exception) {
            runCatching { raw.close() }
            throw e
        }
    }

    private fun legacyResponse(challengeHex: String): String {
        val md5 = MessageDigest.getInstance("MD5")
        md5.update(0.toByte())
        md5.update(password.toByteArray(Charsets.UTF_8))
        md5.update(challengeHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
        return "00" + md5.digest().joinToString("") { "%02x".format(it) }
    }

    private fun writeSentence(words: List<String>) {
        val out = output ?: throw IOException("Not connected")
        words.forEach { writeWord(out, it) }
        writeWord(out, "")
        out.flush()
    }

    private fun readSentence(): List<String> {
        val inp = input ?: throw IOException("Not connected")
        val sentence = mutableListOf<String>()
        while (true) {
            val word = readWord(inp)
            if (word.isEmpty()) break
            sentence.add(word)
        }
        return sentence
    }

    private fun attributes(sentence: List<String>): Map<String, String> =
        sentence.drop(1).filter { it.startsWith("=") }.associate { word ->
            val eq = word.indexOf('=', 1)
            if (eq < 0) word.substring(1) to "" else word.substring(1, eq) to word.substring(eq + 1)
        }

    private fun attribute(sentence: List<String>, key: String): String? =
        sentence.firstOrNull { it.startsWith("=$key=") }?.substring(key.length + 2)

    private fun throwIfTrap(sentence: List<String>) {
        val first = sentence.firstOrNull()
        if (first == "!trap" || first == "!fatal") {
            throw IOException(attribute(sentence, "message") ?: "RouterOS error")
        }
    }

    private fun writeWord(out: BufferedOutputStream, value: String) {
        val b = value.toByteArray(Charsets.UTF_8)
        writeLength(out, b.size)
        out.write(b)
    }

    private fun writeLength(out: BufferedOutputStream, n: Int) {
        when {
            n < 0x80 -> out.write(n)
            n < 0x4000 -> { out.write((n shr 8) or 0x80); out.write(n and 0xff) }
            n < 0x200000 -> { out.write((n shr 16) or 0xC0); out.write((n shr 8) and 0xff); out.write(n and 0xff) }
            n < 0x10000000 -> { out.write((n shr 24) or 0xE0); out.write((n shr 16) and 0xff); out.write((n shr 8) and 0xff); out.write(n and 0xff) }
            else -> { out.write(0xF0); out.write((n shr 24) and 0xff); out.write((n shr 16) and 0xff); out.write((n shr 8) and 0xff); out.write(n and 0xff) }
        }
    }

    private fun readWord(inp: BufferedInputStream): String {
        val first = inp.read()
        if (first < 0) throw IOException("Router disconnected")
        val len = when {
            (first and 0x80) == 0 -> first
            (first and 0xC0) == 0x80 -> ((first and 0x3f) shl 8) or readByte(inp)
            (first and 0xE0) == 0xC0 -> ((first and 0x1f) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            (first and 0xF0) == 0xE0 -> ((first and 0x0f) shl 24) or (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            first == 0xF0 -> (readByte(inp) shl 24) or (readByte(inp) shl 16) or (readByte(inp) shl 8) or readByte(inp)
            else -> throw IOException("Invalid API length")
        }
        val data = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val count = inp.read(data, offset, len - offset)
            if (count < 0) throw IOException("Unexpected EOF")
            offset += count
        }
        return String(data, Charsets.UTF_8)
    }

    private fun readByte(inp: BufferedInputStream): Int {
        val v = inp.read()
        if (v < 0) throw IOException("Unexpected EOF")
        return v
    }
}

/**
 * Accepts the router certificate only if it matches [pinned] (when set). Otherwise accepts it
 * and reports its fingerprint, so the caller can pin it for later connections.
 */
private class PinningTrustManager(
    private val pinned: String?,
    private val onCertificate: (String) -> Unit
) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("Router sent no certificate")
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
            .joinToString("") { "%02X".format(it) }
        if (pinned != null && !pinned.equals(fingerprint, ignoreCase = true)) {
            throw CertificateException(
                "Router certificate changed since it was saved. If the router was reset, delete the saved profile and connect again."
            )
        }
        onCertificate(fingerprint)
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
