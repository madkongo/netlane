package com.babapps.netlane.core

import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.store.DebugLog
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.time.ZoneOffset
import javax.net.ssl.SSLPeerUnverifiedException

class DebugLogTest {
    @TempDir
    lateinit var dir: File
    private fun profile(id: String) = BuiltInServers.all.first().copy(id = id)
    private val file by lazy { File(dir, "debug.log") }

    @Test
    fun `lines come back in order with their time`() {
        val log = DebugLog(file, zone = ZoneOffset.UTC, now = { 0 })
        log.add('I', "one")
        log.add('W', "two")
        assertEquals("01-01 00:00:00.000 I one\n01-01 00:00:00.000 W two\n", log.read())
    }

    @Test
    fun `a long log keeps its newest lines, whole, and stays under the cap`() {
        val log = DebugLog(file, maxBytes = 2_000)
        repeat(500) { log.add('I', "line $it") }
        val lines = log.read().trimEnd().lines()
        assertTrue(file.length() <= 2_000)
        assertTrue(lines.last().endsWith("line 499"))
        assertTrue(lines.all { Regex("""\d\d-\d\d \S+ I line \d+""").matches(it) })
    }

    @Test
    fun `lookups are dropped before anything else`() {
        val log = DebugLog(file, maxBytes = 20_000)
        log.add('W', "switched off", IOException("why"))
        repeat(5_000) { log.add('D', "lookup $it") }
        val text = log.read()
        assertTrue(text.contains("W switched off\njava.io.IOException: why\n    at "))
        assertTrue(text.trimEnd().endsWith("lookup 4999") && !text.contains("lookup 0\n"))
        assertTrue(file.length() <= 20_000)
    }

    @Test
    fun `clearing empties it, and it can be written again`() {
        val log = DebugLog(file)
        log.add('I', "old")
        log.clear()
        assertEquals("", log.read())
        log.add('I', "new")
        assertTrue(log.read().endsWith("I new\n"))
    }

    @Test
    fun `a file that can't be written does not throw`() {
        val log = DebugLog(File(dir, "missing/debug.log"))
        log.add('I', "x")
        assertEquals("", log.read())
    }

    @Test
    fun `site names, web addresses and IP addresses are hidden, class names stay`() {
        assertEquals("Unable to resolve host \"[hidden]\"", DebugLog.scrub("Unable to resolve host \"secret.example.com\""))
        assertEquals("GET [hidden] failed", DebugLog.scrub("GET https://dns.nextdns.io/abc123 failed"))
        assertEquals("to [hidden] port 853", DebugLog.scrub("to 192.168.1.7 port 853"))
        assertEquals("to [hidden] (port 853)", DebugLog.scrub("to 2a00:1450::8a (port 853)"))
        assertEquals("host [hidden]", DebugLog.scrub("host דוגמה.קום"))
        assertEquals("java.io.EOFException: end", DebugLog.scrub("java.io.EOFException: end"))
        assertEquals("timeout after 5000ms", DebugLog.scrub("timeout after 5000ms"))
    }

    @Test
    fun `a site that starts like a package name is hidden too`() {
        assertEquals("to [hidden]", DebugLog.scrub("to android.clients.google.com"))
        assertEquals("to [hidden]", DebugLog.scrub("to java.mydns.net"))
    }

    @Test
    fun `an error is written with its cause and place, without the site`() {
        val text = DebugLog.describe(IOException("lookup failed", UnknownHostException("secret.example.com")))
        assertTrue(text.startsWith("java.io.IOException: lookup failed\n    at "))
        assertTrue(text.contains("caused by java.net.UnknownHostException\n"))
        assertFalse(text.contains("example"))
    }

    @Test
    fun `a server name without a dot never gets through`() {
        listOf(
            UnknownHostException("Unable to resolve host \"mynas\": No address associated with hostname"),
            ConnectException("Failed to connect to mynas/192.168.1.2:443"),
            SSLPeerUnverifiedException("Hostname mynas not verified: DN: CN=mynas"),
            RuntimeException(UnknownHostException("mynas")),
            IOException("canceled due to java.net.ConnectException: mynas"),
            IOException("unexpected end of stream on https://mynas/..."),
            IllegalArgumentException("bad host mynas"),
        ).forEach { assertFalse(DebugLog.describe(it).lines().filterNot { l -> l.startsWith("    at ") }.any { l -> "mynas" in l }, it.toString()) }
    }

    @Test
    fun `an HTTP code is kept, the address is not`() =
        assertEquals("java.io.IOException: HTTP 503 from [hidden]", DebugLog.headline(IOException("HTTP 503 from https://mynas/dns-query")))

    @Test
    fun `the newest entry comes first, with its own lines in order`() {
        val log = "12-31 10:00:00.000 I a\n12-31 10:00:01.000 W b\n    at x\n    at y\n12-31 10:00:02.000 I c\n"
        assertEquals("12-31 10:00:02.000 I c\n12-31 10:00:01.000 W b\n    at x\n    at y", DebugLog.newestFirst(log, 2))
        assertEquals("", DebugLog.newestFirst("", 2))
    }

    @Test
    fun `flush waits for waiting lines`() {
        val log = DebugLog(file)
        repeat(100) { log.add('I', "line $it") }
        log.flush(5_000)
        assertTrue(file.readText().endsWith("line 99\n"))
    }

    @Test
    fun `only built-in servers are named`() {
        assertEquals("quad9", BuiltInServers.idForLog("quad9"))
        assertEquals("custom", BuiltInServers.idForLog("nas.home"))
        val own = listOf(profile("a.home"), profile("nas.home"))
        assertEquals("custom#2", BuiltInServers.idForLog("nas.home", own))
    }
}
