package com.babapps.netlane.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.babapps.netlane.R
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.i18n.LocalizedContext
import com.babapps.netlane.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Looks for a new version once a day, when Android finds a good moment. */
class UpdateJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = AppGraph.scope.launch {
            Updates.checkInBackground()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false // tomorrow is soon enough
    }

    companion object {
        private const val JOB_ID = 1
        private const val DAY_MS = 24 * 60 * 60_000L

        fun schedule(context: Context, on: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (!on) return scheduler.cancel(JOB_ID)
            if (scheduler.getPendingJob(JOB_ID) != null) return // scheduling again would restart the day
            scheduler.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java))
                    .setPeriodic(DAY_MS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NOT_ROAMING)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}

object UpdateNotice {
    private const val CHANNEL = "updates"
    private const val ID = 3

    /** A tap opens [target]. False when the user doesn't allow Netlane's notifications: then nothing was shown. */
    fun post(context: Context, version: String, target: Intent = Intent(context, MainActivity::class.java)): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return false
        val text = LocalizedContext.of(context)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, text.getString(R.string.update_section), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, 0, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(text.getString(R.string.update_available, version))
                .setContentText(text.getString(R.string.update_notif_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return true
    }

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}
