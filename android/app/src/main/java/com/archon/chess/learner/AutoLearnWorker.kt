package com.archon.chess.learner

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.archon.chess.data.SavedGamesRepository
import com.archon.chess.data.SettingsStore
import com.archon.chess.engine.ArchonEngine
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Battery-safe periodic Wi-Fi-only WorkManager task for autonomous online self-learning.
 */
class AutoLearnWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = SettingsStore(applicationContext)
        val settings = store.load()
        if (!settings.autoLearnWifiEnabled) return Result.success()

        val repo = SavedGamesRepository(applicationContext)
        val engine = ArchonEngine()
        val expFile = File(applicationContext.filesDir, "archon.exp")
        return try {
            if (settings.customNnuePath.isNotBlank() && File(settings.customNnuePath).exists()) {
                engine.loadNnueFile(settings.customNnuePath)
            } else {
                val bytes = applicationContext.assets.open("archon-default.nnue").use { it.readBytes() }
                engine.loadNnueBytes(bytes, "archon-default.nnue")
            }
            if (expFile.exists()) engine.loadExpFile(expFile.absolutePath)

            val learner = AutoLearnerEngine(applicationContext, repo, engine, expFile)
            val outcome = learner.runStudySession(
                batchSize = settings.autoLearnBatchSize.coerceIn(5, 10),
                threads = 1, // Low thermal impact in background
                hashMb = 32
            )
            store.save(
                settings.copy(
                    lastAutoLearnSummary = outcome.summary,
                    lastAutoLearnAtMs = System.currentTimeMillis()
                )
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            engine.close()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "archon_wifi_auto_learn"

        fun setScheduled(context: Context, enabled: Boolean): Boolean {
            return try {
                val wm = WorkManager.getInstance(context.applicationContext)
                if (!enabled) {
                    wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                    return true
                }
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED) // Wi-Fi only
                    .setRequiresBatteryNotLow(true)
                    .build()
                val req = PeriodicWorkRequestBuilder<AutoLearnWorker>(12, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
                true
            } catch (_: Throwable) {
                false
            }
        }
    }
}
