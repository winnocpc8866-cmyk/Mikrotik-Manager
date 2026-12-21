package com.winer.mikrotikmanager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocketFactory

/**
 * Small RouterOS API sentence client. Use API-SSL (8729) on untrusted networks.
 * Plain API (8728) is intentionally not enabled by the UI's remote-safe defaults.
 */
class RouterOsApi(
    private val host: String,
    private val port: Int,
    private val username: String,
    private val password: String,
    private val useTls: Boolean = true
) {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null

    suspend fun connect(): List<String> = withContext(Dispatchers.IO) {
        val s = if (useTls) {
            (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket()
        } else Socket()
        s.connect(InetSocketAddress(host, port), 8000)
        s.soTimeout = 12000
        socket = s
        input = BufferedInputStream(s.getInputStream())
        output = BufferedOutputStream(s.getOutputStream())
        command(listOf("/login", "=name=$username", "=password=$password"))
    }

    suspend fun command(words: List<String>): List<String> = withContext(Dispatchers.IO) {
        val out = output ?: error("Not connected")
        words.forEach { writeWord(out, it) }
        writeWord(out, "")
        out.flush()
        val rows = mutableListOf<String>()
        while (true) {
            val sentence = mutableListOf<String>()
            while (true) {
                val word = readWord(input ?: error("Not connected"))
                if (word.isEmpty()) break
                sentence.add(word)
            }
            if (sentence.firstOrNull() == "!re") rows.addAll(sentence.drop(1))
            if (sentence.firstOrNull() == "!done") break
            if (sentence.firstOrNull() == "!trap" || sentence.firstOrNull() == "!fatal") {
                error(sentence.joinToString(" "))
            }
        }
        return@withContext rows
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        try { socket?.close() } finally { socket = null; input = null; output = null }
    }

    private fun writeWord(out: BufferedOutputStream, value: String) {
        val b = value.toByteArray(Charsets.UTF_8)
        writeLength(out, b.size); out.write(b)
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
    private fun readWord(input: BufferedInputStream): String {
        val first = input.read()
        if (first < 0) error("Router disconnected")
        val len = when {
            first and 0x80 == 0 -> first
            first and 0xC0 == 0x80 -> ((first and 0x3f) shl 8) or readByte(input)
            first and 0xE0 == 0xC0 -> ((first and 0x1f) shl 16) or (readByte(input) shl 8) or readByte(input)
            first and 0xF0 == 0xE0 -> ((first and 0x0f) shl 24) or (readByte(input) shl 16) or (readByte(input) shl 8) or readByte(input)
            first == 0xF0 -> (readByte(input) shl 24) or (readByte(input) shl 16) or (readByte(input) shl 8) or readByte(input)
            else -> error("Invalid API length")
        }
        val data = ByteArray(len); var offset = 0
        while (offset < len) { val count = input.read(data, offset, len-offset); if (count < 0) error("Unexpected EOF"); offset += count }
        return String(data, Charsets.UTF_8)
    }
    private fun readByte(input: BufferedInputStream): Int { val v=input.read(); if(v<0) error("Unexpected EOF"); return v }
}
