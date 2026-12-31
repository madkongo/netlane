package com.babapps.netlane.core.store

import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The debug log the user can switch on, then share. Written on its own thread, so the tunnel never waits for the disk.
 * When the file passes [maxBytes] the older half loses its lookups. It never holds the names of sites: see [scrub].
 */
class DebugLog(
    private val file: File,
    private val maxBytes: Long = 1_000_000,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "debug-log").apply { isDaemon = true } }

    fun add(level: Char, text: String, error: Throwable? = null) {
        val line = entry(level, text, error)
        writer.execute {
            try {
                file.appendText(line)
                if (file.length() > maxBytes) dropOlderHalf()
            } catch (e: IOException) {
                // A full disk: there is nowhere left to note it, and the app must go on.
            }
        }
    }

    private fun entry(level: Char, text: String, error: Throwable?): String {
        val time = STAMP.format(Instant.ofEpochMilli(now()).atZone(zone))
        return "$time $level $text\n" + (error?.let { describe(it) + "\n" } ?: "")
    }

    private fun dropOlderHalf() {
        val text = file.readText()
        val cut = text.indexOf('\n', text.length / 2)
        if (cut < 0) return file.writeText("")
        file.writeText(importantOnly(text.substring(0, cut + 1)) + text.substring(cut + 1))
    }

    /** Lookups fill the file within hours; what turned Netlane on or off days ago must still be there. */
    private fun importantOnly(older: String): String {
        var room = maxBytes / IMPORTANT_SHARE
        return older.split(ENTRY_START).filter { it.getOrNull(LEVEL_AT)?.let { level -> level != LOOKUP } == true }
            .takeLastWhile { entry -> (room - entry.toByteArray().size).also { room = it } >= 0 }
            .joinToString("")
    }

    /** Everything written so far. Waits for lines on their way to the file, so call it off the main thread. */
    fun read(): String = onWriter { if (file.exists()) file.readText() else "" } ?: ""

    fun clear() {
        onWriter { file.delete() }
    }

    /** Waits a moment for lines on their way to the file: the app is about to end. */
    fun flush(timeoutMs: Long) {
        try {
            writer.submit {}.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            // Too slow: the last lines are lost, and the app must be allowed to end.
        }
    }

    private fun <T> onWriter(work: () -> T): T? = try {
        writer.submit(Callable(work)).get()
    } catch (e: ExecutionException) {
        null // the file can't be read: the same as an empty log
    }

    companion object {
        private val STAMP = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS")
        private const val MAX_FRAMES = 40

        /** The level of a lookup: the first lines to go. */
        const val LOOKUP = 'D'
        private const val LEVEL_AT = 19 // right after the time
        private const val IMPORTANT_SHARE = 4
        private const val MAX_CAUSES = 5
        private const val HIDDEN = "[hidden]"
        private val URL = Regex("""\w+://\S+""")

        /** Names with a dot (sites, addresses such as 1.2.3.4) and IPv6 addresses. */
        private val DOTTED = Regex("""[\p{L}\p{N}_-]+(\.[\p{L}\p{N}_-]+)+\.?""")
        private val IPV6 = Regex("""[0-9a-fA-F]*:[0-9a-fA-F:]*:[0-9a-fA-F:.]*""")
        private const val OWN_PACKAGE = "com.babapps.netlane"
        private val CODE_PREFIXES = listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "com.android.")

        /** Only these errors keep their message. Network and TLS errors name the server, even one without a dot ("mynas"). */
        private val MESSAGE_KEPT = setOf(
            "java.io.IOException", "java.io.FileNotFoundException", "java.io.EOFException", "java.lang.RuntimeException",
            "java.lang.IllegalStateException", "java.lang.NullPointerException", "java.lang.SecurityException",
            "java.lang.ClassCastException", "java.lang.IndexOutOfBoundsException",
        )

        /** What the release build writes instead of file names: 64 letters that say nothing more than the version does. */
        private val BUILD_ID = Regex("r8-map-id-[0-9a-f]+")

        private val ENTRY_START = Regex("""(?m)^(?=\d\d-\d\d \d\d:)""")

        /** The last [count] entries of a log, newest first; the lines of one entry stay in order. */
        fun newestFirst(log: String, count: Int): String =
            log.split(ENTRY_START).filter { it.isNotBlank() }.takeLast(count).reversed().joinToString("\n") { it.trimEnd() }

        /** Some messages repeat the message of the error that caused them. */
        private val OTHER_ERROR = Regex("""[\w.$]*(Exception|Error)\b""")

        /** Hides web addresses, site names and IP addresses in a message; class names stay. */
        fun scrub(message: String): String = message
            .replace(URL, HIDDEN)
            .replace(IPV6, HIDDEN)
            .replace(DOTTED) { m -> if (isCode(m.value)) m.value else HIDDEN }

        private fun isCode(name: String): Boolean = name == OWN_PACKAGE || name.startsWith("$OWN_PACKAGE.") ||
            (CODE_PREFIXES.any(name::startsWith) && name.substringAfterLast('.').firstOrNull()?.isUpperCase() == true)

        /** The kind of error, with its message only when that can't name a server. */
        fun headline(error: Throwable): String {
            val kind = error.javaClass.name
            if (kind !in MESSAGE_KEPT && !kind.startsWith("android.")) return kind
            val message = error.message ?: return kind
            val own = OTHER_ERROR.find(message)?.let { message.substring(0, it.range.first) } ?: message
            return "$kind: ${scrub(own)}".trimEnd(' ', ':')
        }

        /** The error, its causes and where they happened. */
        fun describe(error: Throwable): String = generateSequence(error) { it.cause }.take(MAX_CAUSES).mapIndexed { i, e ->
            val head = (if (i == 0) "" else "caused by ") + headline(e)
            (listOf(head) + e.stackTrace.take(MAX_FRAMES).map { "    at " + it.toString().replace(BUILD_ID, "r8") }).joinToString("\n")
        }.joinToString("\n")
    }
}
