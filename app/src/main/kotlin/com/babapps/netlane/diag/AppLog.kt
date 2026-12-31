package com.babapps.netlane.diag

import android.content.Context
import android.util.Log
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.store.DebugLog
import com.babapps.netlane.data.AppGraph
import java.io.File
import java.io.IOException
import java.time.Instant

/** Android's own log and, while the user has it on, Netlane's debug log. Never write a site's name to it. */
object AppLog {
    private val OWN_THREADS = listOf("main", "DefaultDispatcher-worker", "netlane-tun", "debug-log")
    private const val CRASH_FILE = "last-crash.txt"
    private const val PROBLEM_FILE = "last-problem.txt"
    private const val FLUSH_MS = 500L
    private var debugLog: DebugLog? = null
    private lateinit var crashFile: File
    private lateinit var problemFile: File

    /** Follows the "Debug log" switch. */
    @Volatile
    var isOn = false

    fun init(context: Context) {
        if (debugLog != null) return
        // noBackupFilesDir: Android's backup must never carry the log to another phone.
        debugLog = DebugLog(File(context.noBackupFilesDir, "debug.log"))
        crashFile = File(context.noBackupFilesDir, CRASH_FILE)
        problemFile = File(context.noBackupFilesDir, PROBLEM_FILE)
        val androidsOwn = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val name = OWN_THREADS.firstOrNull { thread.name == it || thread.name.startsWith("$it-") } ?: "other" // okhttp's threads name the server
                save(crashFile, "Netlane ${BuildConfig.VERSION_NAME}, thread $name", error)
                write('E', "crash", "thread $name", error)
                debugLog?.flush(FLUSH_MS)
            } finally { // out of memory, for one, can fail here too: Android must still hear of the crash
                androidsOwn?.uncaughtException(thread, error)
            }
        }
    }

    /** Only in the debug log, not in Android's: lines that name the user's apps. */
    fun note(tag: String, text: String) = write('I', tag, text)

    /** Kept even with the debug log off, like a crash: the settings, and with them the switch, may be what broke. */
    fun problem(text: String, error: Throwable) {
        e("Netlane", "$text: ${DebugLog.headline(error)}") // no message: it can quote the settings
        save(problemFile, text, error)
    }

    fun i(tag: String, text: String) {
        Log.i(tag, text)
        write('I', tag, text)
    }

    fun w(tag: String, text: String, error: Throwable? = null) {
        Log.w(tag, text, error)
        write('W', tag, text, error)
    }

    fun e(tag: String, text: String, error: Throwable? = null) {
        Log.e(tag, text, error)
        write('E', tag, text, error)
    }

    /** One lookup: which app, which server and how it went. The site's name is left out on purpose. */
    fun lookup(event: QueryEvent) {
        if (!isOn) return
        val label = if (event.error == null) "because" else "error"
        val failure = event.errorKind?.let { " $label=$it" } ?: ""
        val backup = event.backupFor?.let { " backupFor=${AppGraph.serverForLog(it)}" } ?: ""
        write(
            DebugLog.LOOKUP, "lookup",
            "app=${event.packages.firstOrNull() ?: "?"} uid=${event.uid ?: "?"} type=${event.type} server=${AppGraph.serverForLog(event.profileId)} ${event.latencyMs}ms " +
                "rcode=${event.rcode} cache=${event.fromCache}$backup$failure",
        )
    }

    private fun write(level: Char, tag: String, text: String, error: Throwable? = null) {
        if (isOn) debugLog?.add(level, "$tag: $text", error)
    }

    /** Off the main thread: waits for the file. */
    fun read(): String = debugLog?.read() ?: ""

    fun lastCrash(): String = saved(crashFile)

    fun lastProblem(): String = saved(problemFile)

    private fun saved(file: File): String = try {
        if (file.exists()) file.readText() else ""
    } catch (e: IOException) {
        ""
    }

    fun clear() {
        debugLog?.clear()
        crashFile.delete()
        problemFile.delete()
    }

    /** Kept even with the debug log off, so a crash can be reported after it happened. */
    private fun save(file: File, what: String, error: Throwable) {
        try {
            file.writeText("${Instant.now()} $what\n${DebugLog.describe(error)}\n")
        } catch (e: IOException) {
            Log.w("Netlane", "could not save the crash", e)
        }
    }
}
