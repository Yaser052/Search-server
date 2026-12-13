package com.globalstratumhunter.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.globalstratumhunter.app.StratumHunterApplication
import com.globalstratumhunter.app.export.ExportFormat
import com.globalstratumhunter.app.export.ServerExporter
import com.globalstratumhunter.benchmark.BenchmarkProgress
import com.globalstratumhunter.core.*
import com.globalstratumhunter.sources.DefaultSourceCatalog
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HunterUiState(
  val coins: List<Coin> = emptyList(),
  val pools: List<MiningPool> = emptyList(),
  val endpoints: List<StratumEndpoint> = emptyList(),
  val favoriteEndpoints: List<StratumEndpoint> = emptyList(),
  val sources: List<DiscoverySource> = emptyList(),
  val benchmarks: List<BenchmarkMetrics> = emptyList(),
  val discoveryHistory: List<DiscoveryHistoryRecord> = emptyList(),
  val endpointHistory: List<EndpointHistoryRecord> = emptyList(),
  val coverage: CoverageMetrics = CoverageMetrics(),
  val preferences: UserPreferences = UserPreferences(),
  val rankedEndpoints: List<Pair<StratumEndpoint, ServerScore>> = emptyList(),
  val bitaxeRanked: List<Pair<StratumEndpoint, ServerScore>> = emptyList(),
  val latestBenchmarkByEndpoint: Map<String, BenchmarkMetrics> = emptyMap(),
  val scoresByEndpoint: Map<String, ServerScore> = emptyMap(),
  val activeBenchmarkProgress: BenchmarkProgress? = null,
  val isBenchmarkRunning: Boolean = false,
  val statusBannerMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val container = (application as StratumHunterApplication).container
  private val repo = container.repository
  private val settingsRepo = container.settingsRepository
  private val discoveryEngine = container.discoveryEngine
  private val benchmarkEngine = container.benchmarkEngine
  private val rankingEngine = container.rankingEngine
  private val validator = container.validator
  private val scheduler = container.scheduler
  private val backendClient = container.backendClient

  private val _benchmarkProgress = MutableStateFlow<BenchmarkProgress?>(null)
  private val _isBenchmarkRunning = MutableStateFlow(false)
  private val _statusMessage = MutableStateFlow<String?>(null)

  init {
    viewModelScope.launch {
      // Seed initial source catalog registry if database is brand new (no fake pools/endpoints!)
      if (repo.getAllSourcesOnce().isEmpty()) {
        repo.saveSources(DefaultSourceCatalog.initialSources())
      }
    }
  }

  val uiState: StateFlow<HunterUiState> = combine(
    repo.coins,
    repo.pools,
    repo.endpoints,
    repo.sources,
    repo.benchmarks,
    repo.discoveryHistory,
    repo.endpointHistory,
    discoveryEngine.liveProgress,
    settingsRepo.preferences,
    _benchmarkProgress,
    _isBenchmarkRunning,
    _statusMessage
  ) { args ->
    @Suppress("UNCHECKED_CAST")
    val coins = args[0] as List<Coin>
    @Suppress("UNCHECKED_CAST")
    val pools = args[1] as List<MiningPool>
    @Suppress("UNCHECKED_CAST")
    val endpoints = args[2] as List<StratumEndpoint>
    @Suppress("UNCHECKED_CAST")
    val sources = args[3] as List<DiscoverySource>
    @Suppress("UNCHECKED_CAST")
    val benchmarks = args[4] as List<BenchmarkMetrics>
    @Suppress("UNCHECKED_CAST")
    val history = args[5] as List<DiscoveryHistoryRecord>
    @Suppress("UNCHECKED_CAST")
    val epHistory = args[6] as List<EndpointHistoryRecord>
    val liveProgress = args[7] as CoverageMetrics
    val prefs = args[8] as UserPreferences
    val benchProg = args[9] as BenchmarkProgress?
    val benchRunning = args[10] as Boolean
    val statusMsg = args[11] as String?

    val latestBenchMap = benchmarks
      .groupBy { it.endpointId }
      .mapValues { (_, list) -> list.maxBy { it.timestamp } }

    val ranked = rankingEngine.rankEndpoints(endpoints, latestBenchMap, prefs.rankingWeights)
    val scoreMap = ranked.associate { (ep, sc) -> ep.id to sc }
    val bitaxeList = ranked.filter { (ep, _) ->
      ep.algorithm.contains("SHA-256", ignoreCase = true)
    }.sortedWith(
      compareByDescending<Pair<StratumEndpoint, ServerScore>> { it.second.isBitaxeCompatible }
        .thenByDescending { it.first.isSolo }
        .thenByDescending { it.second.totalScore }
    )

    val computedCoverage = liveProgress.copy(
      sourcesSearched = if (liveProgress.isDiscovering) liveProgress.sourcesSearched else sources.count { it.lastDiscoveryTime != null },
      sourcesSucceeded = if (liveProgress.isDiscovering) liveProgress.sourcesSucceeded else sources.count { it.apiStatus == SourceStatus.HEALTHY },
      sourcesFailed = if (liveProgress.isDiscovering) liveProgress.sourcesFailed else sources.count { it.apiStatus == SourceStatus.UNREACHABLE || it.apiStatus == SourceStatus.BLOCKED_PROTECTED },
      coinsDiscovered = coins.size,
      poolsDiscovered = pools.size,
      soloPoolsDiscovered = pools.count { it.isSoloPool },
      endpointsDiscovered = endpoints.size,
      verifiedEndpoints = endpoints.count { it.validationStage == ValidationStage.STRATUM_VERIFIED },
      offlineEndpoints = endpoints.count { it.validationStage == ValidationStage.OFFLINE },
      unverifiedEndpoints = endpoints.count { it.validationStage == ValidationStage.DISCOVERED || it.validationStage == ValidationStage.UNVERIFIED },
      inaccessibleEndpoints = endpoints.count { it.endpointCategory == EndpointCategory.INACCESSIBLE },
      newEndpointsToday = if (liveProgress.isDiscovering) liveProgress.newEndpointsToday else countToday(endpoints),
      lastUpdateTimestamp = liveProgress.lastUpdateTimestamp ?: history.firstOrNull()?.completedAt,
      searchApiConfigured = prefs.customSearchApiKey.isNotBlank()
    )

    HunterUiState(
      coins = coins,
      pools = pools,
      endpoints = endpoints,
      favoriteEndpoints = endpoints.filter { it.isFavorite },
      sources = sources,
      benchmarks = benchmarks,
      discoveryHistory = history,
      endpointHistory = epHistory,
      coverage = computedCoverage,
      preferences = prefs,
      rankedEndpoints = ranked,
      bitaxeRanked = bitaxeList,
      latestBenchmarkByEndpoint = latestBenchMap,
      scoresByEndpoint = scoreMap,
      activeBenchmarkProgress = benchProg,
      isBenchmarkRunning = benchRunning,
      statusBannerMessage = statusMsg
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = HunterUiState()
  )

  private fun countToday(endpoints: List<StratumEndpoint>): Int {
    val cutoff = System.currentTimeMillis() - 86_400_000L
    return endpoints.count { it.discoveryDate >= cutoff }
  }

  fun runGlobalDiscovery(fullCrawl: Boolean = false) {
    if (uiState.value.coverage.isDiscovering) return
    viewModelScope.launch {
      _statusMessage.value = null
      runCatching {
        val prefs = settingsRepo.preferences.first()
        val result = discoveryEngine.runGlobalDiscovery(
          existingSources = repo.getAllSourcesOnce(),
          existingPools = repo.getAllPoolsOnce(),
          existingEndpoints = repo.getAllEndpointsOnce(),
          triggerType = if (fullCrawl) "Manual Deep Crawl" else "Manual Global Scan",
          customSearchApiKey = prefs.customSearchApiKey,
          fullCrawl = fullCrawl
        )
        repo.saveCoins(result.coins)
        repo.savePools(result.pools)
        repo.saveSources(result.sources)
        val (newCount, dnsChanges) = repo.upsertEndpointsWithHistory(result.endpoints)
        repo.saveDiscoveryRun(
          result.historyRecord.copy(
            newEndpointsFound = newCount,
            domainChangesDetected = dnsChanges
          )
        )
      }.onFailure { e ->
        _statusMessage.value = "Discovery error: ${e.message}"
      }
    }
  }

  fun validateEndpoint(endpoint: StratumEndpoint) {
    viewModelScope.launch {
      val updated = validator.validateEndpoint(endpoint)
      repo.updateEndpointValidation(updated)
    }
  }

  fun runBenchmark(endpoint: StratumEndpoint, profile: BenchmarkProfile) {
    if (_isBenchmarkRunning.value) return
    viewModelScope.launch {
      _isBenchmarkRunning.value = true
      _benchmarkProgress.value = null
      runCatching {
        val metrics = benchmarkEngine.runBenchmark(endpoint, profile) { prog ->
          _benchmarkProgress.value = prog
        }
        repo.saveBenchmark(metrics)
        // Also refresh endpoint validation stage based on benchmark outcome
        val updatedStage = if (metrics.successCount > 0) ValidationStage.STRATUM_VERIFIED else ValidationStage.OFFLINE
        val updatedCat = if (metrics.successCount > 0) EndpointCategory.VERIFIED else EndpointCategory.OFFLINE
        repo.updateEndpointValidation(
          endpoint.copy(
            validationStage = updatedStage,
            endpointCategory = updatedCat,
            lastVerifiedDate = metrics.timestamp,
            lastTcpLatencyMs = metrics.tcpConnectAvgMs ?: endpoint.lastTcpLatencyMs,
            lastTlsLatencyMs = metrics.tlsHandshakeAvgMs ?: endpoint.lastTlsLatencyMs,
            lastStratumLatencyMs = metrics.stratumSubscribeAvgMs ?: endpoint.lastStratumLatencyMs
          )
        )
      }.onFailure { e ->
        _statusMessage.value = "Benchmark error: ${e.message}"
      }
      _isBenchmarkRunning.value = false
    }
  }

  fun toggleFavorite(endpoint: StratumEndpoint) {
    viewModelScope.launch {
      repo.toggleFavorite(endpoint.id, !endpoint.isFavorite)
    }
  }

  fun addCustomSource(name: String, url: String) {
    viewModelScope.launch {
      val cleanUrl = url.trim()
      if (!UrlSafetyValidator.isSafePublicHttpUrl(cleanUrl)) {
        _statusMessage.value = "Rejected unsafe or invalid public URL"
        return@launch
      }
      val src = DiscoverySource(
        id = "custom-${DeterministicId.sha256(cleanUrl)}",
        name = name.trim().ifBlank { cleanUrl },
        url = cleanUrl,
        sourceType = SourceType.CUSTOM_SOURCE,
        reliabilityScore = 0.65,
        notes = "User-added public discovery source"
      )
      repo.saveSource(src)
      _statusMessage.value = "Added source: ${src.name}"
    }
  }

  fun syncOptionalBackend() {
    viewModelScope.launch {
      val baseUrl = uiState.value.preferences.customBackendUrl
      val res = backendClient.fetchAggregatedSnapshot(baseUrl)
      res.onSuccess { snapshot ->
        if (snapshot.sources.isNotEmpty()) repo.saveSources(snapshot.sources)
        if (snapshot.endpoints.isNotEmpty()) repo.upsertEndpointsWithHistory(snapshot.endpoints)
        _statusMessage.value = "Synced ${snapshot.endpoints.size} endpoints from backend"
      }.onFailure { e ->
        _statusMessage.value = "Backend sync skipped/failed: ${e.message}"
      }
    }
  }

  fun exportEndpoints(context: Context, list: List<StratumEndpoint>, format: ExportFormat) {
    val content = ServerExporter.formatEndpoints(list, uiState.value.scoresByEndpoint, format)
    ServerExporter.shareText(context, "Global Stratum Hunter Export (${format.name})", content, format.mimeType)
  }

  fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    viewModelScope.launch {
      settingsRepo.updatePreferences(transform)
      val next = settingsRepo.preferences.first()
      scheduler.syncSchedules(next)
    }
  }

  fun clearDatabase() {
    viewModelScope.launch {
      repo.clearAllData()
      repo.saveSources(DefaultSourceCatalog.initialSources())
      _statusMessage.value = "Cleared local cache"
    }
  }

  fun dismissStatusMessage() {
    _statusMessage.value = null
  }
}
