package com.castrolabs.kbsupernova.core.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.castrolabs.kbsupernova.core.data.DataGraphOwner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/** Actualización del catálogo (mensual o manual) + guía EPG + diagnóstico acotado. */
class CatalogSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as DataGraphOwner).dataGraph
        val trigger = inputData.getString(KEY_TRIGGER) ?: "mensual"
        val result = graph.syncCatalog(trigger)
        // La guía se refresca siempre que haya catálogo, aunque una fuente haya fallado.
        runCatching { graph.refreshEpg() }
        if (result.success) {
            // Diagnóstico liviano de Argentina y favoritos tras cada actualización.
            runCatching { graph.diagnostics.run(maxChannels = 60) }
        }
        return if (result.success) Result.success(workDataOf("message" to result.message))
        else if (runAttemptCount < 2) Result.retry() else Result.failure(workDataOf("message" to result.message))
    }

    companion object { const val KEY_TRIGGER = "trigger" }
}

class DiagnosticsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as DataGraphOwner).dataGraph
        val checked = graph.diagnostics.run(maxChannels = inputData.getInt(KEY_MAX, 120)) { done, total ->
            setProgress(workDataOf(PROGRESS_DONE to done, PROGRESS_TOTAL to total))
        }
        return Result.success(workDataOf(PROGRESS_DONE to checked))
    }

    companion object {
        const val KEY_MAX = "max"
        const val PROGRESS_DONE = "done"
        const val PROGRESS_TOTAL = "total"
    }
}

class SyncScheduler(private val context: Context) {
    private val workManager get() = WorkManager.getInstance(context)

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true)
        .build()

    /** Una vez al mes, cuando el dispositivo tenga red y recursos. */
    fun scheduleMonthly() {
        val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(30, TimeUnit.DAYS, 3, TimeUnit.DAYS)
            .setConstraints(constraints)
            .setInputData(workDataOf(CatalogSyncWorker.KEY_TRIGGER to "mensual"))
            .setInitialDelay(30, TimeUnit.DAYS)
            .build()
        workManager.enqueueUniquePeriodicWork(MONTHLY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun syncNow(trigger: String = "manual") {
        val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(CatalogSyncWorker.KEY_TRIGGER to trigger))
            .build()
        workManager.enqueueUniqueWork(MANUAL, ExistingWorkPolicy.KEEP, request)
    }

    fun runDiagnostics(maxChannels: Int = 120) {
        val request = OneTimeWorkRequestBuilder<DiagnosticsWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(DiagnosticsWorker.KEY_MAX to maxChannels))
            .build()
        workManager.enqueueUniqueWork(DIAGNOSTICS, ExistingWorkPolicy.KEEP, request)
    }

    fun observeSyncRunning(): Flow<Boolean> = workManager.getWorkInfosForUniqueWorkFlow(MANUAL)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }

    fun observeDiagnostics(): Flow<DiagnosticsProgress?> = workManager.getWorkInfosForUniqueWorkFlow(DIAGNOSTICS)
        .map { infos ->
            infos.firstOrNull { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }?.let {
                DiagnosticsProgress(
                    it.progress.getInt(DiagnosticsWorker.PROGRESS_DONE, 0),
                    it.progress.getInt(DiagnosticsWorker.PROGRESS_TOTAL, 0),
                )
            }
        }

    companion object {
        const val MONTHLY = "catalog-monthly"
        const val MANUAL = "catalog-manual"
        const val DIAGNOSTICS = "catalog-diagnostics"
    }
}

data class DiagnosticsProgress(val done: Int, val total: Int)
