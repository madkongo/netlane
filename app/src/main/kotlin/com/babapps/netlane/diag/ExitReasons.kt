package com.babapps.netlane.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import com.babapps.netlane.core.store.DebugLog
import java.io.IOException
import java.time.Instant

/** Why Android says Netlane's process ended, the last few times: killed for memory or battery, frozen, crashed. */
object ExitReasons {
    private const val MAX_EXITS = 10
    private const val MAX_FRAMES = 30

    fun read(context: Context): String =
        context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, MAX_EXITS).joinToString("\n") { exit ->
            val note = exit.description?.let { " \"${DebugLog.scrub(it)}\"" } ?: ""
            "${Instant.ofEpochMilli(exit.timestamp)} ${name(exit.reason)} status=${exit.status} importance=${exit.importance} memory=${exit.pss / 1024}MB$note" +
                (if (exit.reason == ApplicationExitInfo.REASON_ANR) "\n" + frozenAt(exit) else "")
        }

    /** Where the main thread stood when the app stopped answering. */
    private fun frozenAt(exit: ApplicationExitInfo): String = try {
        exit.traceInputStream?.bufferedReader()?.useLines { lines ->
            lines.dropWhile { !it.startsWith("\"main\"") }.drop(1).takeWhile { it.isNotBlank() }
                .filter { it.trimStart().startsWith("at ") || it.trimStart().startsWith("- ") }.take(MAX_FRAMES).joinToString("\n")
        }.orEmpty()
    } catch (e: IOException) {
        "    (no trace: ${DebugLog.headline(e)})"
    }

    private fun name(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "ended itself"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by a signal"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission changed"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "used too much battery or memory"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "stopped by the user or an update"
        ApplicationExitInfo.REASON_USER_STOPPED -> "phone user stopped"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "something it needs ended"
        ApplicationExitInfo.REASON_FREEZER -> "frozen by the system"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "an app update"
        ApplicationExitInfo.REASON_OTHER -> "killed by the system"
        else -> "reason $reason"
    }
}
