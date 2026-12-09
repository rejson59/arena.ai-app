package pl.arenapilot.app

import android.app.Application
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class ArenaPilotApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppRepository.init(this)
        Notifications.createChannels(this)
        scheduleStallChecks(this)
        if (Settings.isDemo(this) && AppRepository.sessions.value.isEmpty()) {
            AppRepository.startDemo(this)
        }
    }

    companion object {
        fun scheduleStallChecks(context: Context) {
            val request = PeriodicWorkRequestBuilder<StallWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                "arena_pilot_stall_check",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

/** Detects stalled agents and reminds the user instead of silently dying in background. */
class StallWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): ListenableWorker.Result {
        AppRepository.init(applicationContext)
        val stalled = AppRepository.markStaleSessions()
        if (stalled > 0 && Settings.alertsEnabled(applicationContext)) {
            Notifications.showStall(applicationContext, stalled)
        }
        return ListenableWorker.Result.success()
    }
}
