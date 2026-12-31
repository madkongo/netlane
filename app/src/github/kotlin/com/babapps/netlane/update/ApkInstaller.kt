package com.babapps.netlane.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.babapps.netlane.core.store.DebugLog
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.ui.ExternalTrip
import java.io.File

/** Hands a checked APK to Android's installer, which always asks the user. */
object ApkInstaller {
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) } // left over from an earlier try
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(apk.length())
        installer.openSession(installer.createSession(params)).use { session ->
            session.openWrite("netlane", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Mutable: Android fills in the result.
            val answer = PendingIntent.getBroadcast(
                context, 0, Intent(context, InstallReceiver::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(answer.intentSender)
        }
    }
}

/** What Android's installer answers: its question for the user, or how it ended. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> ask(context, intent)
            PackageInstaller.STATUS_SUCCESS -> AppLog.i("update", "installed")
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppLog.i("update", "Android's installer: not accepted")
                Updates.installerAnswered(failed = false) // the user said no
            }
            else -> {
                AppLog.w("update", "Android's installer refused: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)?.let(DebugLog::scrub).orEmpty()}")
                Updates.installerAnswered(failed = true)
            }
        }
    }

    private fun ask(context: Context, intent: Intent) {
        val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        if (question == null) return Updates.installerAnswered(failed = true)
        try {
            Updates.installerAsks(question)
            ExternalTrip.start() // a short trip: the parent lock stays open
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            AppLog.w("update", "no installer on this phone", e)
            Updates.installerAnswered(failed = true)
        }
    }
}
