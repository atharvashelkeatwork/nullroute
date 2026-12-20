package io.github.atharvashelkeatwork.nullroute.filter

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Refreshes enabled remote lists in the background (scheduled every 24h). */
class FilterUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val manager = FilterListManager(applicationContext)
        if (manager.preferences.enabledIds.isEmpty()) return Result.success()

        val results = manager.update()
        return when {
            results.all { it.success } -> Result.success()
            results.any { it.success } -> Result.success()
            else -> Result.retry()
        }
    }
}
