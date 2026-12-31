package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.core.upstream.DohUpstream
import com.babapps.netlane.core.upstream.UdpUpstream
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.concurrent.thread

class UpstreamTest {
    private val query = DnsWire.buildQuery("example.com", DnsWire.TYPE_A, id = 77)

    @Test
    fun `udp upstream sends the query and returns the answer`() = runBlocking {
        val server = DatagramSocket(0, InetAddress.getLoopbackAddress())
        thread {
            val buf = ByteArray(512)
            val packet = DatagramPacket(buf, buf.size)
            server.receive(packet)
            val answer = TestDns.answerA(buf.copyOf(packet.length), listOf(60))
            server.send(DatagramPacket(answer, answer.size, packet.socketAddress))
        }
        val upstream = UdpUpstream(Transport.Plain(listOf("127.0.0.1"), port = server.localPort), timeoutMs = 2_000)
        val answer = upstream.exchange(query)
        assertEquals(listOf(60L), DnsWire.answerTtls(answer))
        server.close()
    }

    @Test
    fun `doh upstream posts dns-message and returns the body`() = runBlocking {
        val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        var contentType = ""
        http.createContext("/dns-query") { ex ->
            contentType = ex.requestHeaders.getFirst("Content-Type")
            val body = ex.requestBody.readBytes()
            val answer = TestDns.answerA(body, listOf(120))
            ex.responseHeaders.add("Content-Type", "application/dns-message")
            ex.sendResponseHeaders(200, answer.size.toLong())
            ex.responseBody.use { it.write(answer) }
        }
        http.start()
        val url = "http://127.0.0.1:${http.address.port}/dns-query"
        val upstream = DohUpstream(Transport.Doh(url), OkHttpClient())
        val answer = upstream.exchange(query)
        assertEquals(listOf(120L), DnsWire.answerTtls(answer))
        assertEquals("application/dns-message", contentType)
        http.stop(0)
    }

    @Test
    fun `doh upstream fails on a non-200 answer`() {
        val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        http.createContext("/dns-query") { ex -> ex.sendResponseHeaders(503, -1); ex.close() }
        http.start()
        val upstream = DohUpstream(Transport.Doh("http://127.0.0.1:${http.address.port}/dns-query"), OkHttpClient())
        assertThrows<IOException> { runBlocking { upstream.exchange(query) } }
        http.stop(0)
    }
}
