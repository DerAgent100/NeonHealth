package de.neonhealth.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import de.neonhealth.AppContainer

/** Läuft alle 15+ Minuten: Health Connect lesen, abgleichen, Erinnerungen prüfen. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!AppContainer.isReady) return Result.retry()
        val app = AppContainer.instance
        val hooks = app.hooks as AndroidHooks
        runCatching { if (hooks.hasHealthPermissions()) hooks.importHealth(3) }
        runCatching { app.sync.syncNow() }
        runCatching { app.checkReminders() }
        return Result.success()
    }

    companion object { const val NAME = "neonhealth-sync" }
}

/** Erstellt den gemeinsamen Container für Android (einmal pro Prozess). */
object NeonAndroid {
    fun init(ctx: Context): AppContainer {
        if (AppContainer.isReady) return AppContainer.instance
        AndroidHooks.createChannels(ctx)
        val hooks = AndroidHooks(ctx.applicationContext)
        val app = AppContainer(java.io.File(ctx.filesDir, "neonhealth"), hooks)
        hooks.app = app
        AppContainer.instance = app
        hooks.scheduleBackgroundWork()
        hooks.refreshLiveService()
        return app
    }
}
