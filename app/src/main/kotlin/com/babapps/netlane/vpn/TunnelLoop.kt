package com.babapps.netlane.vpn

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.core.engine.DnsEngine
import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.packet.IpCodec
import com.babapps.netlane.core.packet.UdpDatagram
import com.babapps.netlane.data.AppCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetAddress

/**
 * Reads packets from the tunnel on one thread and answers each DNS query in its own coroutine. Only UDP to our fake DNS
 * addresses ever arrives (the tunnel routes nothing else); anything else is dropped.
 */
class TunnelLoop(
    private val pfd: ParcelFileDescriptor,
    private val engine: DnsEngine,
    private val uidLookup: UidLookup,
    private val catalog: AppCatalog,
    private val dnsAddresses: Set<InetAddress>,
    private val onEvent: (QueryEvent) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val output = FileOutputStream(pfd.fileDescriptor)
    private val thread = Thread(::readLoop, "netlane-tun")

    @Volatile
    private var running = true

    fun start() = thread.start()

    fun stop() {
        running = false
        scope.cancel()
        thread.join(JOIN_MS)
    }

    private fun readLoop() {
        val input = FileInputStream(pfd.fileDescriptor)
        val buf = ByteArray(MAX_PACKET)
        val poll = StructPollfd().apply {
            fd = pfd.fileDescriptor
            events = OsConstants.POLLIN.toShort()
        }
        while (running) {
            val ready = try {
                Os.poll(arrayOf(poll), POLL_MS)
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EINTR) continue
                AppLog.w(TAG, "poll failed, tunnel loop ends", e)
                break
            }
            if (poll.revents.toInt() and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL) != 0) {
                if (running) AppLog.w(TAG, "the tunnel was closed under us: ${poll.revents}")
                break
            }
            if (ready <= 0) continue
            val n = try {
                input.read(buf)
            } catch (e: IOException) {
                if (running) AppLog.w(TAG, "tunnel read failed", e)
                break
            }
            val datagram = if (n > 0) IpCodec.parseUdp(buf, n) else null
            if (datagram != null && datagram.dstPort == DNS_PORT && datagram.dstAddr in dnsAddresses) {
                scope.launch { answer(datagram) }
            }
        }
    }

    private suspend fun answer(query: UdpDatagram) {
        val uid = uidLookup.ownerUid(query)
        val packages = uid?.let(catalog::packagesForUid).orEmpty()
        val result = engine.resolve(query.payload, uid, packages) ?: return
        write(IpCodec.buildUdp(query.dstAddr, query.dstPort, query.srcAddr, query.srcPort, result.response))
        onEvent(result.event)
    }

    private fun write(packet: ByteArray) = synchronized(output) {
        try {
            output.write(packet)
        } catch (e: IOException) {
            if (running) AppLog.w(TAG, "tunnel write failed", e)
        }
    }

    private companion object {
        const val TAG = "Netlane"
        const val MAX_PACKET = 32_767
        const val POLL_MS = 500
        const val JOIN_MS = 1_000L
        const val DNS_PORT = 53
    }
}
