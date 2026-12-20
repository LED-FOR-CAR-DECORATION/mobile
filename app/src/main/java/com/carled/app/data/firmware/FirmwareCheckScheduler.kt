package com.carled.app.data.firmware

import android.content.Context
import androidx.work.Constraints
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object FirmwareCheckScheduler {

    private const val UNIQUE_WORK_NAME = "firmware_update_check"

    /**
     * Idempotent — safe to call from multiple places (Application.onCreate, after
     * login, from a screen's LaunchedEffect) thanks to KEEP: if the job is already
     * scheduled, this is a no-op.
     */
    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // 12h is a starting point: frequent enough to catch updates promptly,
        // infrequent enough not to be a battery/data complaint. Tune as needed —
        // WorkManager's periodic floor is 15 minutes.
        val request = PeriodicWorkRequestBuilder<FirmwareCheckWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    /** Call on logout so a logged-out device stops polling until a new login re-schedules it. */
    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}