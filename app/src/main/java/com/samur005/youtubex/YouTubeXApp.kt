package com.samur005.youtubex

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import com.samur005.youtubex.update.UpdateCheckWorker
import com.samur005.youtubex.update.UpdateInstallReceiver
import com.samur005.youtubex.update.UpdateManager
import javax.inject.Inject

@HiltAndroidApp
class YouTubeXApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var updateManager: UpdateManager

    override fun onCreate() {
        super.onCreate()
        // Автообновление: всё в фоне, любая ошибка не влияет на запуск.
        runCatching {
            UpdateCheckWorker.managerProvider = { updateManager }
            UpdateInstallReceiver.statusListener = { status, msg -> updateManager.onInstallStatus(status, msg) }
            UpdateCheckWorker.schedule(this)
            updateManager.checkOnStartIfDue()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
