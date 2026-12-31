package com.babapps.netlane.core.upstream

import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.Transport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.security.SecureRandom

/** Plain DNS on port 53. Each query gets its own socket and a random id; servers are tried in order. */
class UdpUpstream(
    private val transport: Transport.Plain,
    private val timeoutMs: Int = 3_000,
    /** Makes each socket; Network DNS ties it to the network the servers came from. */
    private val newSocket: () -> DatagramSocket = ::DatagramSocket,
) : Upstream {
    private val random = SecureRandom()

    override suspend fun exchange(query: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        var last: IOException? = null
        for (server in transport.servers) {
            try {
                return@withContext ask(InetAddress.getByName(server), query)
            } catch (e: IOException) {
                last = e
            }
        }
        throw last ?: IOException("no servers configured")
    }

    private fun ask(address: InetAddress, query: ByteArray): ByteArray {
        val id = random.nextInt(0x10000)
        val out = DnsWire.withId(query, id)
        newSocket().use { socket ->
            socket.soTimeout = timeoutMs
            socket.connect(address, transport.port)
            socket.send(DatagramPacket(out, out.size))
            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(MAX_UDP)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                socket.receive(packet)
                if (packet.length >= 12 && DnsWire.id(buf) == id) return buf.copyOf(packet.length)
            }
            throw SocketTimeoutException("no answer from $address")
        }
    }

    override fun close() {}

    private companion object {
        const val MAX_UDP = 65_535
    }
}
