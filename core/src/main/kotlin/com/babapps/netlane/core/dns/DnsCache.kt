package com.babapps.netlane.core.dns

/**
 * Answers cached per server profile, so two apps on different servers never see each other's answers. TTLs count down
 * on the way out. Only NOERROR and NXDOMAIN are cached; answers with no records live for [negativeTtlSec] at most.
 */
class DnsCache(
    private val maxEntries: Int = 4096,
    private val clock: () -> Long = System::currentTimeMillis,
    private val negativeTtlSec: Long = 60,
    private val maxTtlSec: Long = 86_400,
) {
    private data class Key(val profileId: String, val name: String, val type: Int, val qclass: Int)
    private class Entry(val response: ByteArray, val storedAtMs: Long, val ttlSec: Long)

    private val map = object : LinkedHashMap<Key, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?) = size > maxEntries
    }

    val size: Int get() = synchronized(map) { map.size }

    fun get(profileId: String, q: DnsQuestion): ByteArray? {
        val key = Key(profileId, q.name, q.type, q.qclass)
        val entry = synchronized(map) { map[key] } ?: return null
        val ageSec = (clock() - entry.storedAtMs) / 1000
        if (ageSec >= entry.ttlSec) {
            synchronized(map) { map.remove(key) }
            return null
        }
        return DnsWire.rewriteTtls(entry.response) { (it - ageSec).coerceAtLeast(0) }
    }

    fun put(profileId: String, q: DnsQuestion, response: ByteArray) {
        val rcode = DnsWire.rcode(response)
        if (rcode != DnsWire.RCODE_NOERROR && rcode != DnsWire.RCODE_NXDOMAIN) return
        if (DnsWire.isTruncated(response)) return
        val ttl = if (DnsWire.answerCount(response) == 0) {
            minOf(DnsWire.minTtl(response) ?: negativeTtlSec, negativeTtlSec)
        } else {
            DnsWire.minTtl(response) ?: return
        }.coerceAtMost(maxTtlSec)
        if (ttl <= 0) return
        synchronized(map) { map[Key(profileId, q.name, q.type, q.qclass)] = Entry(response.copyOf(), clock(), ttl) }
    }

    fun clear() = synchronized(map) { map.clear() }
}
