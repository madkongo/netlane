package com.babapps.netlane.core.dns

import com.babapps.netlane.core.packet.Bytes.put16
import com.babapps.netlane.core.packet.Bytes.put32
import com.babapps.netlane.core.packet.Bytes.u16
import com.babapps.netlane.core.packet.Bytes.u32
import java.io.ByteArrayOutputStream

data class DnsQuestion(val name: String, val type: Int, val qclass: Int)

/**
 * Just enough of the DNS wire format (RFC 1035) for a forwarder: read the question, walk the records to read or rewrite
 * TTLs, build a query and a SERVFAIL. Malformed input gives null, never an exception. Every "write" returns a copy.
 */
object DnsWire {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val TYPE_OPT = 41
    const val CLASS_IN = 1
    const val RCODE_NOERROR = 0
    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3
    private const val HEADER = 12
    private const val MAX_JUMPS = 16
    private const val MAX_NAME = 255
    private const val MAX_TTL = 0x7FFF_FFFFL

    fun id(m: ByteArray): Int = u16(m, 0)
    fun withId(m: ByteArray, id: Int): ByteArray = m.copyOf().also { put16(it, 0, id) }
    fun isResponse(m: ByteArray): Boolean = m.size >= HEADER && (m[2].toInt() and 0x80) != 0
    fun isTruncated(m: ByteArray): Boolean = m.size >= HEADER && (m[2].toInt() and 0x02) != 0
    fun rcode(m: ByteArray): Int = m[3].toInt() and 0x0F
    fun answerCount(m: ByteArray): Int = u16(m, 6)

    fun question(m: ByteArray): DnsQuestion? {
        if (m.size < HEADER || u16(m, 4) < 1) return null
        val (name, next) = readName(m, HEADER) ?: return null
        if (next + 4 > m.size) return null
        return DnsQuestion(name.lowercase(), u16(m, next), u16(m, next + 2))
    }

    /** Offset just past the whole question section, or null when it is malformed. */
    fun questionEnd(m: ByteArray): Int? {
        if (m.size < HEADER) return null
        var pos = HEADER
        repeat(u16(m, 4)) {
            pos = (skipName(m, pos) ?: return null) + 4
            if (pos > m.size) return null
        }
        return pos
    }

    fun buildQuery(name: String, type: Int, id: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val header = ByteArray(HEADER)
        put16(header, 0, id)
        header[2] = 0x01 // recursion desired
        put16(header, 4, 1)
        out.write(header)
        name.trimEnd('.').split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            require(bytes.size in 1..63) { "bad label in $name" }
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)
        out.write(byteArrayOf((type shr 8).toByte(), type.toByte(), 0, CLASS_IN.toByte()))
        return out.toByteArray()
    }

    /** SERVFAIL for [query]: same id, opcode, RD and first question; no records. */
    fun servfail(query: ByteArray): ByteArray = errorResponse(query, RCODE_SERVFAIL)

    /** An answer with [rcode] and no records for [query]: same id, opcode, RD and first question. */
    fun errorResponse(query: ByteArray, rcode: Int): ByteArray {
        val qEnd = skipName(query, HEADER)?.let { it + 4 }?.takeIf { it <= query.size }
        val out = query.copyOf(qEnd ?: HEADER)
        out[2] = (0x80 or (query[2].toInt() and 0x79)).toByte()
        out[3] = (0x80 or rcode).toByte()
        put16(out, 4, if (qEnd != null) 1 else 0)
        put16(out, 6, 0)
        put16(out, 8, 0)
        put16(out, 10, 0)
        return out
    }

    /** Smallest TTL among answer and authority records (OPT excluded), null if there are none or it is malformed. */
    fun minTtl(m: ByteArray): Long? {
        var min: Long? = null
        val ok = forEachRecord(m) { type, ttlPos, section ->
            if (section < 2 && type != TYPE_OPT) {
                val ttl = u32(m, ttlPos)
                min = min?.let { minOf(it, ttl) } ?: ttl
            }
        }
        return if (ok) min else null
    }

    fun answerTtls(m: ByteArray): List<Long> {
        val out = mutableListOf<Long>()
        forEachRecord(m) { _, ttlPos, section -> if (section == 0) out += u32(m, ttlPos) }
        return out
    }

    /** Copy of [m] with every TTL (OPT excluded) passed through [transform]; null when malformed. */
    fun rewriteTtls(m: ByteArray, transform: (Long) -> Long): ByteArray? {
        val copy = m.copyOf()
        val ok = forEachRecord(copy) { type, ttlPos, _ ->
            if (type != TYPE_OPT) put32(copy, ttlPos, transform(u32(copy, ttlPos)).coerceIn(0, MAX_TTL))
        }
        return if (ok) copy else null
    }

    /** Calls [action] with (type, offset of TTL, section 0=answer 1=authority 2=additional). False if malformed. */
    private inline fun forEachRecord(m: ByteArray, action: (Int, Int, Int) -> Unit): Boolean {
        var pos = questionEnd(m) ?: return false
        val counts = intArrayOf(u16(m, 6), u16(m, 8), u16(m, 10))
        for (section in 0..2) {
            for (i in 0 until counts[section]) {
                pos = skipName(m, pos) ?: return false
                if (pos + 10 > m.size) return false
                val type = u16(m, pos)
                val ttlPos = pos + 4
                pos += 10 + u16(m, pos + 8)
                if (pos > m.size) return false
                action(type, ttlPos, section)
            }
        }
        return true
    }

    private fun skipName(m: ByteArray, start: Int): Int? {
        var pos = start
        while (pos < m.size) {
            val len = m[pos].toInt() and 0xFF
            when {
                len == 0 -> return pos + 1
                len and 0xC0 == 0xC0 -> return if (pos + 2 <= m.size) pos + 2 else null
                len and 0xC0 != 0 -> return null
                else -> pos += 1 + len
            }
        }
        return null
    }

    /** The dotted name at [start] (following compression pointers) and the offset after it. */
    private fun readName(m: ByteArray, start: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var pos = start
        var end = -1
        var jumps = 0
        while (true) {
            if (pos >= m.size) return null
            val len = m[pos].toInt() and 0xFF
            when {
                len == 0 -> return (if (sb.isEmpty()) "." else sb.toString()) to (if (end >= 0) end else pos + 1)
                len and 0xC0 == 0xC0 -> {
                    if (pos + 2 > m.size || ++jumps > MAX_JUMPS) return null
                    if (end < 0) end = pos + 2
                    pos = ((len and 0x3F) shl 8) or (m[pos + 1].toInt() and 0xFF)
                }
                len and 0xC0 != 0 -> return null
                else -> {
                    if (pos + 1 + len > m.size) return null
                    if (sb.isNotEmpty()) sb.append('.')
                    for (i in pos + 1..pos + len) sb.append((m[i].toInt() and 0xFF).toChar())
                    if (sb.length > MAX_NAME) return null
                    pos += 1 + len
                }
            }
        }
    }
}
