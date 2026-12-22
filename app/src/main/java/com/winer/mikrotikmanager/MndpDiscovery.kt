package com.winer.mikrotikmanager

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException

data class DiscoveredRouter(
    val address: String,
    val identity: String,
    val board: String,
    val version: String,
    val mac: String
)

/**
 * Passive MikroTik Neighbor Discovery (MNDP) listener on UDP 5678, the same port WinBox
 * uses for its "Neighbors" list. Routers broadcast these packets periodically.
 */
object MndpDiscovery {
    private const val PORT = 5678

    fun discover(context: Context): Flow<DiscoveredRouter> = callbackFlow {
        val socket = DatagramSocket(null).apply {
            reuseAddress = true
            broadcast = true
            soTimeout = 1000
            bind(InetSocketAddress(PORT))
        }
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        // Broadcast packets are dropped by Wi-Fi power saving unless a multicast lock is held.
        val lock = wifi.createMulticastLock("mndp-discovery").apply {
            setReferenceCounted(false)
            acquire()
        }

        val listener = launch(Dispatchers.IO) {
            val buffer = ByteArray(4096)
            val packet = DatagramPacket(buffer, buffer.size)
            while (isActive) {
                try {
                    socket.receive(packet)
                    val ip = packet.address?.hostAddress ?: continue
                    parse(packet.data, packet.length, ip)?.let { trySend(it) }
                } catch (ignored: SocketTimeoutException) {
                    // No packet within the timeout; loop again and re-check isActive.
                } catch (ignored: SocketException) {
                    break // socket closed
                }
            }
        }

        awaitClose {
            listener.cancel()
            socket.close()
            lock.release()
        }
    }

    /** MNDP payload is a sequence of TLVs: 2-byte type, 2-byte length, both big-endian. */
    private fun parse(data: ByteArray, length: Int, address: String): DiscoveredRouter? {
        val fields = HashMap<Int, ByteArray>()
        var i = 0
        while (i + 4 <= length) {
            val type = ((data[i].toInt() and 0xff) shl 8) or (data[i + 1].toInt() and 0xff)
            val len = ((data[i + 2].toInt() and 0xff) shl 8) or (data[i + 3].toInt() and 0xff)
            i += 4
            if (i + len > length) break
            fields[type] = data.copyOfRange(i, i + len)
            i += len
        }
        if (fields.isEmpty()) return null

        fun text(type: Int): String = fields[type]?.toString(Charsets.UTF_8).orEmpty()
        val mac = fields[TYPE_MAC]?.joinToString(":") { "%02X".format(it) }.orEmpty()
        return DiscoveredRouter(
            address = address,
            identity = text(TYPE_IDENTITY),
            board = text(TYPE_BOARD),
            version = text(TYPE_VERSION),
            mac = mac
        )
    }

    private const val TYPE_MAC = 1
    private const val TYPE_IDENTITY = 5
    private const val TYPE_VERSION = 7
    private const val TYPE_BOARD = 12
}
