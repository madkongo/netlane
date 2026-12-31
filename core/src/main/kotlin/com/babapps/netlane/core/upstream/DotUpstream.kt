package com.babapps.netlane.core.upstream

import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.Transport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.internal.tls.OkHostnameVerifier
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * DNS over TLS (RFC 7858) on one kept-open connection, one query at a time. If the connection has gone stale the query
 * is retried once on a fresh one. 📐 Not yet tested against a real server.
 */
class DotUpstream(private val transport: Transport.Dot, private val timeoutMs: Int = 4_000) : Upstream {
    private val mutex = Mutex()
    private val random = SecureRandom()
    private var socket: SSLSocket? = null

    override suspend fun exchange(query: ByteArray): ByteArray = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                send(connection(), query)
            } catch (e: IOException) {
                drop()
                send(connection(), query)
            }
        }
    }

    private fun connection(): SSLSocket {
        socket?.takeIf { !it.isClosed }?.let { return it }
        val address = transport.bootstrap.firstOrNull()?.let(InetAddress::getByName) ?: InetAddress.getByName(transport.host)
        val plain = Socket()
        plain.connect(InetSocketAddress(address, transport.port), timeoutMs)
        plain.soTimeout = timeoutMs
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(plain, transport.host, transport.port, true) as SSLSocket
        ssl.startHandshake()
        if (!OkHostnameVerifier.verify(transport.host, ssl.session)) {
            ssl.close()
            throw SSLPeerUnverifiedException("certificate does not match ${transport.host}")
        }
        socket = ssl
        return ssl
    }

    private fun send(ssl: SSLSocket, query: ByteArray): ByteArray {
        val id = random.nextInt(0x10000)
        val msg = DnsWire.withId(query, id)
        val out = ssl.outputStream
        out.write(byteArrayOf((msg.size shr 8).toByte(), msg.size.toByte()) + msg)
        out.flush()
        val input = DataInputStream(ssl.inputStream)
        while (true) {
            val answer = ByteArray(input.readUnsignedShort())
            input.readFully(answer)
            if (answer.size >= 12 && DnsWire.id(answer) == id) return answer
        }
    }

    private fun drop() {
        runCatching { socket?.close() }
        socket = null
    }

    override fun close() = drop()
}
