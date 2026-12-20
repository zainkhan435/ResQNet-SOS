package com.resqnet.app.data.remote

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.resqnet.app.ResQNetApplication
import com.resqnet.app.util.LocationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Best-effort 30-minute community presence reconciliation worker.
 * Android battery optimization & Doze restrict background radio scanning, so this worker
 * performs a periodic local presence/heartbeat/missing-device evaluation and peer discovery
 * refresh without falsely claiming continuous background connectivity.
 */
class CommunityPresenceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as? ResQNetApplication ?: return@withContext Result.success()
        runCatching {
            val prefs = app.container.preferences
            val repo = app.container.repository
            val mesh = app.container.meshController
            mesh.refreshEnvironmentState()
            val loc = LocationHelper.getBestLastKnownLocation(applicationContext)
            if (loc != null) {
                prefs.recordLastKnownLocation(loc.lat, loc.lng, loc.acc, System.currentTimeMillis())
            }
            val battery = LocationHelper.getBatteryPercentage(applicationContext)
            repo.broadcastHeartbeat(loc, battery)
            repo.retryPendingOutboundOverTcp()
            repo.checkMissingDevices()
            prefs.recordPresenceRefresh()
        }
        Result.success()
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK = "resqnet_community_presence_30m"

        fun schedulePeriodic(context: Context) {
            runCatching {
                val req = PeriodicWorkRequestBuilder<CommunityPresenceWorker>(30, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_WORK,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
            }
        }
    }
}
