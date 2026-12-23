package com.samur005.youtubex.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Фоновая проверка обновлений примерно раз в сутки. Ошибки не показываются пользователю. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val manager = UpdateCheckWorker.managerProvider?.invoke() ?: return Result.success()
            val p = manager.store.current()
            if (p.autoCheckEnabled) manager.check(manual = false)
            Result.success()
        } catch (t: Throwable) {
            Result.success()
        }
    }

    companion object {
        const val WORK_NAME = "youtubex_update_check"
        @Volatile
        var managerProvider: (() -> UpdateManager)? = null

        fun schedule(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInitialDelay(1, TimeUnit.HOURS)
                    .build()
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}
