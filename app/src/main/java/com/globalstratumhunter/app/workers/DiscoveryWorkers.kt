package com.globalstratumhunter.app.workers

import android.content.Context
import androidx.work.*
import com.globalstratumhunter.app.StratumHunterApplication
import com.globalstratumhunter.core.UserPreferences
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class GlobalDiscoveryWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? StratumHunterApplication ?: return Result.failure()
    val repo = app.container.repository
    val settings = app.container.settingsRepository.preferences.first()
    if (settings.backgroundDiscoveryPaused && inputData.getBoolean(KEY_MANUAL, false).not()) {
      return Result.success()
    }

    return runCatching {
      val existingSources = repo.getAllSourcesOnce()
      val existingPools = repo.getAllPoolsOnce()
      val existingEndpoints = repo.getAllEndpointsOnce()
      val fullCrawl = inputData.getBoolean(KEY_FULL_CRAWL, false)
      val trigger = if (inputData.getBoolean(KEY_MANUAL, false)) "Manual" else "Scheduled"

      val runResult = app.container.discoveryEngine.runGlobalDiscovery(
        existingSources = existingSources,
        existingPools = existingPools,
        existingEndpoints = existingEndpoints,
        triggerType = trigger,
        customSearchApiKey = settings.customSearchApiKey,
        fullCrawl = fullCrawl
      )

      repo.saveCoins(runResult.coins)
      repo.savePools(runResult.pools)
      repo.saveSources(runResult.sources)
      val (newCount, dnsChanges) = repo.upsertEndpointsWithHistory(runResult.endpoints)
      repo.saveDiscoveryRun(
        runResult.historyRecord.copy(
          newEndpointsFound = newCount,
          domainChangesDetected = dnsChanges
        )
      )
      Result.success()
    }.getOrElse {
      if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
  }

  companion object {
    const val UNIQUE_NAME = "global_discovery_periodic"
    const val KEY_MANUAL = "is_manual"
    const val KEY_FULL_CRAWL = "is_full_crawl"
  }
}

class EndpointRevalidationWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? StratumHunterApplication ?: return Result.failure()
    val repo = app.container.repository
    val settings = app.container.settingsRepository.preferences.first()
    if (settings.backgroundDiscoveryPaused) return Result.success()

    return runCatching {
      val allEndpoints = repo.getAllEndpointsOnce()
      val targets = (allEndpoints.filter { it.isFavorite } + allEndpoints)
        .distinctBy { it.id }
        .sortedBy { it.lastVerifiedDate ?: 0L }
        .take(20)

      if (targets.isNotEmpty()) {
        val validated = app.container.validator.validateBatch(targets)
        repo.upsertEndpointsWithHistory(validated)
      }
      Result.success()
    }.getOrElse {
      if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
  }

  companion object {
    const val UNIQUE_NAME = "endpoint_revalidation_periodic"
  }
}

class DiscoveryScheduler(private val context: Context) {
  private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

  fun syncSchedules(prefs: UserPreferences) {
    if (prefs.backgroundDiscoveryPaused) {
      workManager.cancelUniqueWork(GlobalDiscoveryWorker.UNIQUE_NAME)
      workManager.cancelUniqueWork(EndpointRevalidationWorker.UNIQUE_NAME)
      return
    }

    val constraints = Constraints.Builder()
      .setRequiredNetworkType(NetworkType.CONNECTED)
      .build()

    val discoveryInterval = prefs.sourceDiscoveryIntervalMinutes.coerceAtLeast(15).toLong()
    val discoveryRequest = PeriodicWorkRequestBuilder<GlobalDiscoveryWorker>(discoveryInterval, TimeUnit.MINUTES)
      .setConstraints(constraints)
      .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 2, TimeUnit.MINUTES)
      .build()

    workManager.enqueueUniquePeriodicWork(
      GlobalDiscoveryWorker.UNIQUE_NAME,
      ExistingPeriodicWorkPolicy.UPDATE,
      discoveryRequest
    )

    val revalInterval = prefs.endpointRevalidationIntervalMinutes.coerceAtLeast(15).toLong()
    val revalRequest = PeriodicWorkRequestBuilder<EndpointRevalidationWorker>(revalInterval, TimeUnit.MINUTES)
      .setConstraints(constraints)
      .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
      .build()

    workManager.enqueueUniquePeriodicWork(
      EndpointRevalidationWorker.UNIQUE_NAME,
      ExistingPeriodicWorkPolicy.UPDATE,
      revalRequest
    )
  }

  fun triggerImmediateDiscovery(fullCrawl: Boolean = false) {
    val req = OneTimeWorkRequestBuilder<GlobalDiscoveryWorker>()
      .setInputData(
        workDataOf(
          GlobalDiscoveryWorker.KEY_MANUAL to true,
          GlobalDiscoveryWorker.KEY_FULL_CRAWL to fullCrawl
        )
      )
      .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
      .build()
    workManager.enqueue(req)
  }
}
