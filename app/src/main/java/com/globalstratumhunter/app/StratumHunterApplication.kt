package com.globalstratumhunter.app

import android.app.Application
import com.globalstratumhunter.app.workers.DiscoveryScheduler
import com.globalstratumhunter.backend.OptionalBackendClient
import com.globalstratumhunter.benchmark.NetworkBenchmarkEngine
import com.globalstratumhunter.database.SettingsRepository
import com.globalstratumhunter.database.StratumHunterDatabase
import com.globalstratumhunter.database.StratumHunterRepository
import com.globalstratumhunter.discovery.GlobalDiscoveryEngine
import com.globalstratumhunter.ranking.ServerRankingEngine
import com.globalstratumhunter.stratum.StratumV1Client
import com.globalstratumhunter.validator.EndpointValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
  val database: StratumHunterDatabase by lazy { StratumHunterDatabase.getInstance(application) }
  val repository: StratumHunterRepository by lazy { StratumHunterRepository(database) }
  val settingsRepository: SettingsRepository by lazy { SettingsRepository(application) }
  val stratumClient: StratumV1Client by lazy { StratumV1Client() }
  val validator: EndpointValidator by lazy { EndpointValidator(stratumClient) }
  val discoveryEngine: GlobalDiscoveryEngine by lazy { GlobalDiscoveryEngine(endpointValidator = validator) }
  val benchmarkEngine: NetworkBenchmarkEngine by lazy { NetworkBenchmarkEngine(stratumClient) }
  val rankingEngine: ServerRankingEngine by lazy { ServerRankingEngine() }
  val backendClient: OptionalBackendClient by lazy { OptionalBackendClient() }
  val scheduler: DiscoveryScheduler by lazy { DiscoveryScheduler(application) }
}

class StratumHunterApplication : Application() {
  lateinit var container: AppContainer
    private set

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    appScope.launch {
      val prefs = container.settingsRepository.preferences.first()
      container.scheduler.syncSchedules(prefs)
    }
  }
}
