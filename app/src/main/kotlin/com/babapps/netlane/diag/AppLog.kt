package com.babapps.netlane.diag

import android.content.Context
import android.util.Log
import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.store.DebugLog
import java.io.File
import java.io.IOException
import java.time.Instant

/** Android's own log and, while the user has it on, Netlane's debug log. Never write a site's name to it. */
object AppLog {
    private const val CRASH_FILE = "last-crash.txt"
    private const val FLUSH_MS = 500L
    private var debugLog: DebugLog? = null
    private lateinit var crashFile: File

    /** Follows the "Debug log" switch. */
    @Volatile
    var isOn = false

    fun init(context: Context) {
        if (debugLog != null) return
        // noBackupFilesDir: Android's backup must never carry the log to another phone.
        debugLog = DebugLog(File(context.noBackupFilesDir, "debug.log"))
        crashFile = File(context.noBackupFilesDir, CRASH_FILE)
        val androidsOwn = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            saveCrash(error)
            debugLog?.flush(FLUSH_MS)
            androidsOwn?.uncaughtException(thread, error)
        }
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
        val failure = event.errorKind?.let { " error=$it" } ?: ""
        val backup = event.backupFor?.let { " backupFor=${BuiltInServers.idForLog(it)}" } ?: ""
        write(
            'D', "lookup",
            "app=${event.packages.firstOrNull() ?: "?"} type=${event.type} server=${BuiltInServers.idForLog(event.profileId)} ${event.latencyMs}ms " +
                "rcode=${event.rcode} cache=${event.fromCache}$backup$failure",
        )
    }

    private fun write(level: Char, tag: String, text: String, error: Throwable? = null) {
        if (isOn) debugLog?.add(level, "$tag: $text", error)
    }

    /** Off the main thread: waits for the file. */
    fun read(): String = debugLog?.read() ?: ""

    fun lastCrash(): String = try {
        if (crashFile.exists()) crashFile.readText() else ""
    } catch (e: IOException) {
        ""
    }

    fun clear() {
        debugLog?.clear()
        crashFile.delete()
    }

    /** Kept even with the debug log off, so a crash can be reported after it happened. */
    private fun saveCrash(error: Throwable) {
        try {
            crashFile.writeText("${Instant.now()}\n${DebugLog.describe(error)}\n")
        } catch (e: IOException) {
            Log.w("Netlane", "could not save the crash", e)
        }
    }
}
