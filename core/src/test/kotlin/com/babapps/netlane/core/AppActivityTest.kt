package com.babapps.netlane.core

import com.babapps.netlane.core.engine.AppActivity
import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.engine.appActivity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppActivityTest {
    private fun e(t: Long, pkgs: List<String>, server: String = "quad9", error: String? = null) =
        QueryEvent(t, 10_100, pkgs, "x.com", 1, server, 10, 0, false, error)

    @Test
    fun `counts lookups per app with the newest server and time`() {
        val events = listOf(e(300, listOf("com.a"), "google"), e(200, listOf("com.a")), e(100, listOf("com.b"), error = "boom"))
        val map = appActivity(events)
        assertEquals(AppActivity(count = 2, failed = 0, lastMs = 300, lastServer = "google"), map["com.a"])
        assertEquals(AppActivity(count = 1, failed = 1, lastMs = 100, lastServer = "quad9"), map["com.b"])
    }

    @Test
    fun `apps sharing a uid each get the lookup`() {
        val map = appActivity(listOf(e(100, listOf("com.a", "com.b"))))
        assertEquals(1, map["com.a"]?.count)
        assertEquals(1, map["com.b"]?.count)
    }

    @Test
    fun `lookups with no app are ignored`() {
        assertEquals(emptyMap<String, AppActivity>(), appActivity(listOf(e(100, emptyList()))))
    }
}
