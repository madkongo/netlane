package com.babapps.netlane.core.packet

/** Big-endian reads and writes, plus the Internet (ones' complement) checksum. */
object Bytes {
    fun u16(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)

    fun u32(b: ByteArray, at: Int): Long =
        (u16(b, at).toLong() shl 16) or u16(b, at + 2).toLong()

    fun put16(b: ByteArray, at: Int, v: Int) {
        b[at] = (v shr 8).toByte()
        b[at + 1] = v.toByte()
    }

    fun put32(b: ByteArray, at: Int, v: Long) {
        put16(b, at, (v shr 16).toInt())
        put16(b, at + 2, v.toInt())
    }

    /** Sum of 16-bit words, not yet folded; an odd last byte is padded with zero. */
    fun onesSum(b: ByteArray, offset: Int = 0, length: Int = b.size): Long {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            sum += u16(b, i)
            i += 2
        }
        if (i < end) sum += (b[i].toInt() and 0xFF) shl 8
        return sum
    }

    /** Folds the carries and complements: 0 means a received packet's checksum is right. */
    fun fold(sum: Long): Int {
        var s = sum
        while (s shr 16 != 0L) s = (s and 0xFFFF) + (s shr 16)
        return (s.inv() and 0xFFFF).toInt()
    }
}
