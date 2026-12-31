package com.babapps.netlane.core.packet

import com.babapps.netlane.core.packet.Bytes.fold
import com.babapps.netlane.core.packet.Bytes.onesSum
import com.babapps.netlane.core.packet.Bytes.put16
import com.babapps.netlane.core.packet.Bytes.u16
import java.net.InetAddress

/** One UDP datagram read from, or written to, the tunnel. */
class UdpDatagram(
    val srcAddr: InetAddress,
    val srcPort: Int,
    val dstAddr: InetAddress,
    val dstPort: Int,
    val payload: ByteArray,
)

/**
 * Reads and writes IPv4/IPv6 packets carrying UDP. Only what a DNS tunnel needs: no options are written, IPv6 extension
 * headers and IPv4 fragments are not handled (DNS queries from the system resolver never use them).
 */
object IpCodec {
    private const val PROTO_UDP = 17
    private const val IPV4_HEADER = 20
    private const val IPV6_HEADER = 40
    private const val UDP_HEADER = 8
    private const val DEFAULT_TTL = 64

    fun parseUdp(buf: ByteArray, length: Int): UdpDatagram? {
        if (length < 1 || length > buf.size) return null
        return when ((buf[0].toInt() ushr 4) and 0xF) {
            4 -> parseV4(buf, length)
            6 -> parseV6(buf, length)
            else -> null
        }
    }

    private fun parseV4(buf: ByteArray, length: Int): UdpDatagram? {
        if (length < IPV4_HEADER + UDP_HEADER) return null
        val ihl = (buf[0].toInt() and 0xF) * 4
        val total = u16(buf, 2)
        if (ihl < IPV4_HEADER || total > length || total < ihl + UDP_HEADER) return null
        if (buf[9].toInt() != PROTO_UDP) return null
        if (u16(buf, 6) and 0x3FFF != 0) return null // more-fragments flag or a fragment offset
        val src = InetAddress.getByAddress(buf.copyOfRange(12, 16))
        val dst = InetAddress.getByAddress(buf.copyOfRange(16, 20))
        return parseUdpHeader(buf, ihl, total, src, dst)
    }

    private fun parseV6(buf: ByteArray, length: Int): UdpDatagram? {
        if (length < IPV6_HEADER + UDP_HEADER) return null
        if (buf[6].toInt() != PROTO_UDP) return null
        val end = IPV6_HEADER + u16(buf, 4)
        if (end > length) return null
        val src = InetAddress.getByAddress(buf.copyOfRange(8, 24))
        val dst = InetAddress.getByAddress(buf.copyOfRange(24, 40))
        return parseUdpHeader(buf, IPV6_HEADER, end, src, dst)
    }

    private fun parseUdpHeader(buf: ByteArray, off: Int, end: Int, src: InetAddress, dst: InetAddress): UdpDatagram? {
        val udpLen = u16(buf, off + 4)
        if (udpLen < UDP_HEADER || off + udpLen > end) return null
        return UdpDatagram(src, u16(buf, off), dst, u16(buf, off + 2), buf.copyOfRange(off + UDP_HEADER, off + udpLen))
    }

    fun buildUdp(src: InetAddress, srcPort: Int, dst: InetAddress, dstPort: Int, payload: ByteArray): ByteArray {
        val s = src.address
        val d = dst.address
        require(s.size == d.size) { "source and destination must be the same IP version" }
        val udpLen = UDP_HEADER + payload.size
        val headerLen = if (s.size == 4) IPV4_HEADER else IPV6_HEADER
        val out = ByteArray(headerLen + udpLen)
        if (s.size == 4) writeV4Header(out, s, d, udpLen) else writeV6Header(out, s, d, udpLen)
        put16(out, headerLen, srcPort)
        put16(out, headerLen + 2, dstPort)
        put16(out, headerLen + 4, udpLen)
        payload.copyInto(out, headerLen + UDP_HEADER)
        val checksum = fold(pseudoSum(s, d, udpLen) + onesSum(out, headerLen, udpLen))
        put16(out, headerLen + 6, if (checksum == 0) 0xFFFF else checksum)
        return out
    }

    private fun writeV4Header(out: ByteArray, s: ByteArray, d: ByteArray, udpLen: Int) {
        out[0] = 0x45
        put16(out, 2, IPV4_HEADER + udpLen)
        out[6] = 0x40 // don't fragment
        out[8] = DEFAULT_TTL.toByte()
        out[9] = PROTO_UDP.toByte()
        s.copyInto(out, 12)
        d.copyInto(out, 16)
        put16(out, 10, fold(onesSum(out, 0, IPV4_HEADER)))
    }

    private fun writeV6Header(out: ByteArray, s: ByteArray, d: ByteArray, udpLen: Int) {
        out[0] = 0x60
        put16(out, 4, udpLen)
        out[6] = PROTO_UDP.toByte()
        out[7] = DEFAULT_TTL.toByte()
        s.copyInto(out, 8)
        d.copyInto(out, 24)
    }

    /** The pseudo-header sum is the same shape for IPv4 and IPv6 as long as the UDP length fits in 16 bits. */
    private fun pseudoSum(s: ByteArray, d: ByteArray, udpLen: Int): Long =
        onesSum(s) + onesSum(d) + PROTO_UDP + udpLen

    /** 0 when the IPv4 header checksum is right. */
    fun verifyIpv4HeaderChecksum(packet: ByteArray): Int = fold(onesSum(packet, 0, (packet[0].toInt() and 0xF) * 4))

    /** 0 when the UDP checksum is right. */
    fun verifyUdpChecksum(packet: ByteArray): Int {
        val v4 = (packet[0].toInt() ushr 4) == 4
        val off = if (v4) (packet[0].toInt() and 0xF) * 4 else IPV6_HEADER
        val s = if (v4) packet.copyOfRange(12, 16) else packet.copyOfRange(8, 24)
        val d = if (v4) packet.copyOfRange(16, 20) else packet.copyOfRange(24, 40)
        val udpLen = u16(packet, off + 4)
        return fold(pseudoSum(s, d, udpLen) + onesSum(packet, off, udpLen))
    }
}
