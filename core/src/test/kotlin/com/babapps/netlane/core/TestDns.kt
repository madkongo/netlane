package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsWire
import java.io.ByteArrayOutputStream

/** Builds DNS responses for tests: the query's header and question, then A answers that point back at the question name. */
object TestDns {
    fun answerA(query: ByteArray, ttls: List<Long>, withOpt: Boolean = false, rcode: Int = 0): ByteArray {
        val questionEnd = DnsWire.questionEnd(query)!!
        val out = ByteArrayOutputStream()
        val header = query.copyOfRange(0, 12)
        header[2] = (0x80 or (header[2].toInt() and 0x79)).toByte()
        header[3] = (0x80 or rcode).toByte()
        header[6] = 0; header[7] = ttls.size.toByte()
        header[8] = 0; header[9] = 0
        header[10] = 0; header[11] = if (withOpt) 1 else 0
        out.write(header)
        out.write(query, 12, questionEnd - 12)
        ttls.forEachIndexed { i, ttl ->
            out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0, 1, 0, 1))
            out.write(u32(ttl))
            out.write(byteArrayOf(0, 4, 93, 184.toByte(), 216.toByte(), (34 + i).toByte()))
        }
        if (withOpt) {
            // OPT pseudo-record: root name, type 41, class = UDP size 4096, "TTL" = extended flags (must stay untouched).
            out.write(byteArrayOf(0, 0, 41, 0x10, 0, 0, 0, 0x80.toByte(), 0, 0, 0))
        }
        return out.toByteArray()
    }

    fun u32(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
}
