package com.babapps.netlane.core

import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.store.LogCodec
import com.babapps.netlane.core.store.QueryLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class QueryLogTest {
    @TempDir
    lateinit var dir: File
    private val file by lazy { File(dir, "log.jsonl") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock = AtomicLong(START)

    @AfterEach
    fun stop() = scope.cancel()

    private fun log(expiryCheckMs: Long = NEVER) = QueryLog(file, scope, clock::get, SAVE_MS, expiryCheckMs)

    private fun event(timeMs: Long, name: String = "example.com") =
        QueryEvent(timeMs, 10_123, listOf("com.x"), name, 1, "cloudflare", 12, 0, false, null)

    private fun saved() = if (file.exists()) LogCodec.decode(file.readText()) else emptyList()

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!condition()) {
            assertTrue(System.nanoTime() < deadline, "timed out waiting for: $what")
            Thread.sleep(5)
        }
    }

    @Test
    fun `one lookup is saved once, not again and again`() {
        val log = log()
        log.record(event(START), keepInList = true)
        waitFor("first save") { saved().size == 1 }
        Thread.sleep(SAVE_MS) // let the first save finish
        assertTrue(file.delete())
        Thread.sleep(SAVE_MS * 10)
        assertFalse(file.exists(), "saved again although nothing changed")
    }

    @Test
    fun `lookups that arrive later are saved too`() {
        val log = log()
        (0 until 40).forEach {
            log.record(event(START + it, "$it.com"), keepInList = true)
            Thread.sleep(3)
        }
        waitFor("all saved") { saved().size == 40 }
    }

    @Test
    fun `old lookups go when the app is opened, also from the file`() {
        val log = log()
        log.record(event(START, "old.com"), keepInList = true)
        log.record(event(START + 2 * HOUR, "new.com"), keepInList = true)
        waitFor("saved") { saved().size == 2 }
        clock.set(START + 25 * HOUR)
        log.dropOld()
        waitFor("old one gone") { log.events.value.map { it.name } == listOf("new.com") }
        waitFor("old one gone from the file") { saved().map { it.name } == listOf("new.com") }
    }

    @Test
    fun `old lookups go by themselves while nothing happens`() {
        val log = log(expiryCheckMs = SAVE_MS)
        log.record(event(START), keepInList = true)
        waitFor("saved") { saved().size == 1 }
        clock.set(START + 25 * HOUR)
        waitFor("gone") { log.events.value.isEmpty() && saved().isEmpty() }
    }

    @Test
    fun `lookups loaded at start go later without a new lookup`() {
        file.writeText(LogCodec.encode(listOf(event(START - HOUR))))
        val log = log(expiryCheckMs = SAVE_MS)
        waitFor("loaded") { log.events.value.size == 1 }
        clock.set(START + 6 * 24 * HOUR)
        waitFor("gone") { log.events.value.isEmpty() && saved().isEmpty() }
    }

    @Test
    fun `old lookups in the saved file go at start`() {
        file.writeText(LogCodec.encode(listOf(event(START - HOUR, "new.com"), event(START - 25 * HOUR, "old.com"))))
        val log = log()
        waitFor("loaded") { log.events.value.map { it.name } == listOf("new.com") }
        waitFor("file cleaned") { saved().map { it.name } == listOf("new.com") }
    }

    @Test
    fun `clear removes the file and it stays gone`() {
        val log = log()
        log.record(event(START), keepInList = true)
        waitFor("saved") { saved().size == 1 }
        log.clear()
        waitFor("file gone") { !file.exists() }
        Thread.sleep(SAVE_MS * 5)
        assertTrue(saved().isEmpty())
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val START = 1_000 * HOUR
        const val SAVE_MS = 40L
        const val NEVER = Long.MAX_VALUE
    }
}
