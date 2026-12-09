package pl.arenapilot.app

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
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
        scheduleUpdateChecks(this)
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

        fun scheduleUpdateChecks(context: Context) {
            val network = if (Settings.wifiOnlyUpdates(context)) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                "arena_pilot_update_check",
                ExistingPeriodicWorkPolicy.UPDATE,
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
        Telemetry.record(
            applicationContext,
            "WORKER",
            "INFO",
            "stall check: $stalled",
            org.json.JSONObject().put("stalled", stalled)
        )
        Telemetry.maybeAutoUpload(applicationContext)
        return ListenableWorker.Result.success()
    }
}

/** Periodic GitHub Releases check: downloads the new APK and posts one notification. */
class UpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): ListenableWorker.Result {
        AppRepository.init(applicationContext)
        if (!Settings.autoUpdate(applicationContext)) {
            return ListenableWorker.Result.success()
        }
        val info = Updater.check(applicationContext)
            ?: return ListenableWorker.Result.success()
        Settings.setLastUpdateCheck(applicationContext, System.currentTimeMillis())
        if (Settings.autoDownload(applicationContext)) {
            Updater.download(applicationContext, info)
        }
        if (Settings.alertsEnabled(applicationContext)) {
            Notifications.showUpdateAvailable(applicationContext, info)
        }
        return ListenableWorker.Result.success()
    }
}
