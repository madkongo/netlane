package com.babapps.netlane.core

import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.store.AppListCodec
import com.babapps.netlane.core.store.CachedApp
import com.babapps.netlane.core.store.LogCodec
import com.babapps.netlane.core.store.LogRetention
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalStoresTest {
    private fun event(timeMs: Long, name: String = "example.com") =
        QueryEvent(timeMs, 10_123, listOf("com.x"), name, 1, "cloudflare", 12, 0, false, null)

    @Test
    fun `app list survives a round trip`() {
        val apps = listOf(CachedApp("com.a", "A", 10_001, false), CachedApp("com.b", "B \"quoted\"", 10_002, true))
        assertEquals(apps, AppListCodec.decode(AppListCodec.encode(apps)))
    }

    @Test
    fun `broken app list file means no cache`() {
        assertEquals(null, AppListCodec.decode("{oops"))
        assertEquals(null, AppListCodec.decode(""))
    }

    @Test
    fun `log survives a round trip, newest first`() {
        val events = listOf(event(3_000, "c.com"), event(2_000, "b.com"), event(1_000, "a.com"))
        assertEquals(events, LogCodec.decode(LogCodec.encode(events)))
    }

    @Test
    fun `a corrupt log line is skipped, the rest is kept`() {
        val text = LogCodec.encode(listOf(event(2_000))) + "\n{half a line" + "\n" + LogCodec.encode(listOf(event(1_000)))
        assertEquals(listOf(event(2_000), event(1_000)), LogCodec.decode(text))
    }

    @Test
    fun `entries older than 24 hours are dropped`() {
        val now = 100 * HOUR
        val events = listOf(event(now - HOUR), event(now - 23 * HOUR), event(now - 25 * HOUR))
        assertEquals(events.take(2), LogRetention.prune(events, now))
    }

    @Test
    fun `log is capped at the newest entries`() {
        val events = (0 until LogRetention.MAX_ENTRIES + 10).map { event(1_000_000L - it) }
        val kept = LogRetention.prune(events, nowMs = 1_000_000L)
        assertEquals(LogRetention.MAX_ENTRIES, kept.size)
        assertTrue(kept.first().timeMs > kept.last().timeMs)
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}

class OwnSecureDnsTest {
    @Test
    fun `browsers with their own secure dns are known, other apps are not`() {
        assertTrue(com.babapps.netlane.core.model.OwnSecureDns.settingFor("com.android.chrome")!!.contains("secure DNS"))
        assertEquals(null, com.babapps.netlane.core.model.OwnSecureDns.settingFor("com.whatsapp"))
    }
}
