package com.babapps.netlane.core

import com.babapps.netlane.core.packet.IpCodec
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.net.InetAddress

class IpCodecTest {
    private val v4a = InetAddress.getByName("10.215.53.1")
    private val v4b = InetAddress.getByName("10.215.53.53")
    private val v6a = InetAddress.getByName("fd53:babe::1")
    private val v6b = InetAddress.getByName("fd53:babe::53")
    private val payload = byteArrayOf(1, 2, 3, 4, 5)

    @Test
    fun `IPv4 UDP packet round-trips with valid checksums`() {
        val packet = IpCodec.buildUdp(v4a, 40000, v4b, 53, payload)
        val parsed = IpCodec.parseUdp(packet, packet.size)!!
        assertEquals(v4a, parsed.srcAddr)
        assertEquals(40000, parsed.srcPort)
        assertEquals(v4b, parsed.dstAddr)
        assertEquals(53, parsed.dstPort)
        assertArrayEquals(payload, parsed.payload)
        assertEquals(0, IpCodec.verifyIpv4HeaderChecksum(packet))
        assertEquals(0, IpCodec.verifyUdpChecksum(packet))
    }

    @Test
    fun `IPv6 UDP packet round-trips with valid checksum`() {
        val packet = IpCodec.buildUdp(v6a, 51000, v6b, 53, payload)
        val parsed = IpCodec.parseUdp(packet, packet.size)!!
        assertEquals(v6a, parsed.srcAddr)
        assertEquals(v6b, parsed.dstAddr)
        assertEquals(51000, parsed.srcPort)
        assertArrayEquals(payload, parsed.payload)
        assertEquals(0, IpCodec.verifyUdpChecksum(packet))
    }

    @Test
    fun `reads only the given length of a larger buffer`() {
        val packet = IpCodec.buildUdp(v4a, 1, v4b, 53, payload)
        val buffer = packet + ByteArray(100) { 7 }
        assertArrayEquals(payload, IpCodec.parseUdp(buffer, packet.size)!!.payload)
    }

    @Test
    fun `rejects fragments, non-UDP, truncated and garbage packets`() {
        val packet = IpCodec.buildUdp(v4a, 1, v4b, 53, payload)
        val fragment = packet.copyOf().also { it[6] = 0x20 } // more-fragments flag
        val tcp = packet.copyOf().also { it[9] = 6 }
        assertNull(IpCodec.parseUdp(fragment, fragment.size))
        assertNull(IpCodec.parseUdp(tcp, tcp.size))
        assertNull(IpCodec.parseUdp(packet, 25))
        assertNull(IpCodec.parseUdp(ByteArray(3), 3))
        assertNull(IpCodec.parseUdp(ByteArray(60) { 0x70 }, 60))
    }
}
