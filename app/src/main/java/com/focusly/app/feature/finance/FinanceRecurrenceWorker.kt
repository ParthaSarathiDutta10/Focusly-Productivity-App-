package com.focusly.app.feature.finance

import android.content.Context
import androidx.work.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface FinanceWorkerDependencies {
  fun financeRepository(): FinanceRepository
}

/** WorkManager is approximate. Opening Finance also catches up due local records. */
class FinanceRecurrenceWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    try {
      val repository = EntryPointAccessors.fromApplication(applicationContext, FinanceWorkerDependencies::class.java).financeRepository()
      val generated = repository.generateDueTransactions()
      if (generated.hasMore) Result.retry() else Result.success(workDataOf("generated" to generated.inserted))
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (invalid: IllegalArgumentException) {
      Result.failure(workDataOf("error" to (invalid.message ?: "Invalid recurring record")))
    } catch (_: Exception) {
      Result.retry()
    }
  }
}

object FinanceSchedules {
  fun schedule(context: Context) {
    val manager = WorkManager.getInstance(context.applicationContext)
    manager.enqueueUniquePeriodicWork(
      "focusly-finance-recurring-daily", ExistingPeriodicWorkPolicy.KEEP,
      PeriodicWorkRequestBuilder<FinanceRecurrenceWorker>(24, TimeUnit.HOURS)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build(),
    )
    manager.enqueueUniqueWork(
      "focusly-finance-recurring-catch-up", ExistingWorkPolicy.KEEP,
      OneTimeWorkRequestBuilder<FinanceRecurrenceWorker>()
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build(),
    )
  }
}
