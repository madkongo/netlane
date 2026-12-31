package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.core.upstream.NetworkDnsUpstream
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

class NetworkDnsTest {
    private val query = DnsWire.buildQuery("example.com", DnsWire.TYPE_A, id = 9)

    private fun fakeRouter(ttl: Long): DatagramSocket {
        val server = DatagramSocket(0, InetAddress.getLoopbackAddress())
        thread {
            val buf = ByteArray(512)
            val packet = DatagramPacket(buf, buf.size)
            server.receive(packet)
            val answer = TestDns.answerA(buf.copyOf(packet.length), listOf(ttl))
            server.send(DatagramPacket(answer, answer.size, packet.socketAddress))
        }
        return server
    }

    @Test
    fun `asks the servers the network hands out, read at query time`() = runBlocking {
        val router = fakeRouter(42)
        var servers = emptyList<String>()
        val upstream = NetworkDnsUpstream(servers = { servers }, port = router.localPort, timeoutMs = 2_000)
        servers = listOf("127.0.0.1")
        assertEquals(listOf(42L), DnsWire.answerTtls(upstream.exchange(query)))
        router.close()
    }

    @Test
    fun `no network servers is a clear failure`() {
        val upstream = NetworkDnsUpstream(servers = { emptyList() })
        val e = assertThrows(IOException::class.java) { runBlocking { upstream.exchange(query) } }
        assertTrue(e.message!!.contains("network"))
    }

    @Test
    fun `network dns is offered as a built-in server and survives saving`() {
        assertTrue(BuiltInServers.all.any { it.id == BuiltInServers.NETWORK_ID && it.transport == Transport.Network })
        val config = AppConfig(defaultProfileId = BuiltInServers.NETWORK_ID, customProfiles = listOf(ServerProfile("c", "C", Transport.Network)))
        assertEquals(config, ConfigCodec.decode(ConfigCodec.encode(config)))
    }
}
