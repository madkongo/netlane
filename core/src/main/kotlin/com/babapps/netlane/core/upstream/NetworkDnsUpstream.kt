package com.babapps.netlane.core.upstream

import com.babapps.netlane.core.model.Transport
import java.io.IOException

/**
 * "Network DNS": plain DNS to the servers the current network hands out (usually the router). The list is read at
 * query time, so it follows Wi-Fi ↔ mobile changes. Netlane leaves itself out of its own tunnel, so these packets go
 * to the real network.
 */
class NetworkDnsUpstream(
    private val servers: () -> List<String>,
    private val port: Int = 53,
    /** Per server: short enough that a dead first server still leaves time for the second within the engine's 4 s. */
    private val timeoutMs: Int = 1_500,
    private val newSocket: () -> java.net.DatagramSocket = { java.net.DatagramSocket() },
) : Upstream {
    override suspend fun exchange(query: ByteArray): ByteArray {
        val list = servers()
        if (list.isEmpty()) throw IOException("the network gave no DNS servers")
        return UdpUpstream(Transport.Plain(list, port), timeoutMs, newSocket).exchange(query)
    }

    override fun close() {}
}
