package com.globalstratumhunter.discovery

import com.globalstratumhunter.coins.CoinDiscoveryService
import com.globalstratumhunter.core.*
import com.globalstratumhunter.extractor.EndpointDeduplicator
import com.globalstratumhunter.pools.PoolRegistryManager
import com.globalstratumhunter.sources.DefaultSourceCatalog
import com.globalstratumhunter.sources.MultiSourceDiscoveryAdapters
import com.globalstratumhunter.validator.EndpointValidator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID

data class DiscoveryRunResult(
  val coins: List<Coin>,
  val pools: List<MiningPool>,
  val endpoints: List<StratumEndpoint>,
  val sources: List<DiscoverySource>,
  val historyRecord: DiscoveryHistoryRecord
)

class GlobalDiscoveryEngine(
  private val coinDiscoveryService: CoinDiscoveryService = CoinDiscoveryService(),
  private val sourceAdapters: MultiSourceDiscoveryAdapters = MultiSourceDiscoveryAdapters(),
  private val poolRegistryManager: PoolRegistryManager = PoolRegistryManager(),
  private val endpointValidator: EndpointValidator = EndpointValidator()
) {
  private val _liveProgress = MutableStateFlow(CoverageMetrics())
  val liveProgress: StateFlow<CoverageMetrics> = _liveProgress.asStateFlow()

  suspend fun runGlobalDiscovery(
    existingSources: List<DiscoverySource>,
    existingPools: List<MiningPool>,
    existingEndpoints: List<StratumEndpoint>,
    triggerType: String,
    customSearchApiKey: String,
    fullCrawl: Boolean = false
  ): DiscoveryRunResult {
    val startedAt = System.currentTimeMillis()
    val hasSearchKey = customSearchApiKey.isNotBlank()

    val seededSources = mergeSourceCatalog(existingSources, DefaultSourceCatalog.initialSources())
      .filter { it.enabled }

    _liveProgress.value = _liveProgress.value.copy(
      isDiscovering = true,
      currentPhase = "Discovering verifiable SHA-256 & SHA-256d coins",
      progressFraction = 0.08f,
      searchApiConfigured = hasSearchKey
    )

    // Phase 1: SHA-256 / SHA-256d coin discovery
    val coinResult = coinDiscoveryService.discoverSha256Coins()
    val discoveredCoins = coinResult.coins

    // Phase 2: Query active primary sources concurrently (bounded concurrency)
    val semaphore = Semaphore(4)
    var searchedCount = 0
    var succeededCount = 0
    var failedCount = 0

    val primarySources = if (fullCrawl) seededSources else seededSources.take(18)
    val totalPrimary = primarySources.size.coerceAtLeast(1)

    val batches = coroutineScope {
      primarySources.map { src ->
        async {
          semaphore.withPermit {
            _liveProgress.value = _liveProgress.value.copy(
              currentPhase = "Querying public sources",
              activeSourceName = src.name,
              progressFraction = 0.15f + (0.40f * searchedCount / totalPrimary)
            )
            val batch = runCatching { sourceAdapters.querySource(src, customSearchApiKey) }
              .getOrElse { e ->
                com.globalstratumhunter.sources.SourceAdapterBatch(
                  updatedSource = src.copy(
                    lastDiscoveryTime = System.currentTimeMillis(),
                    apiStatus = SourceStatus.UNREACHABLE,
                    notes = e.message ?: "Adapter failure"
                  ),
                  pools = emptyList(),
                  endpoints = emptyList(),
                  newlyDiscoveredSources = emptyList()
                )
              }
            searchedCount++
            if (batch.updatedSource.apiStatus == SourceStatus.HEALTHY) succeededCount++ else failedCount++
            batch
          }
        }
      }.awaitAll()
    }

    val updatedSourcesMap = linkedMapOf<String, DiscoverySource>()
    seededSources.forEach { updatedSourcesMap[it.id] = it }
    batches.forEach { updatedSourcesMap[it.updatedSource.id] = it.updatedSource }

    // Phase 3: Dynamic second-pass crawl of newly discovered pool websites (bounded)
    val dynamicCandidates = batches
      .flatMap { it.newlyDiscoveredSources }
      .filter { !updatedSourcesMap.containsKey(it.id) }
      .distinctBy { it.url }
      .take(if (fullCrawl) 16 else 8)

    dynamicCandidates.forEach { updatedSourcesMap[it.id] = it }

    val dynamicBatches = if (dynamicCandidates.isNotEmpty()) {
      coroutineScope {
        dynamicCandidates.mapIndexed { idx, dyn ->
          async {
            semaphore.withPermit {
              _liveProgress.value = _liveProgress.value.copy(
                currentPhase = "Crawling newly discovered pool guides",
                activeSourceName = dyn.name,
                progressFraction = 0.55f + (0.15f * (idx + 1) / dynamicCandidates.size)
              )
              val batch = runCatching { sourceAdapters.querySource(dyn, customSearchApiKey) }
                .getOrNull()
              searchedCount++
              if (batch?.updatedSource?.apiStatus == SourceStatus.HEALTHY) succeededCount++ else failedCount++
              batch
            }
          }
        }.awaitAll().filterNotNull()
      }
    } else emptyList()

    dynamicBatches.forEach { updatedSourcesMap[it.updatedSource.id] = it.updatedSource }

    val allPools = poolRegistryManager.mergePools(
      existingPools,
      batches.flatMap { it.pools } + dynamicBatches.flatMap { it.pools }
    )

    val extractedEndpoints = EndpointDeduplicator.deduplicate(
      batches.flatMap { it.endpoints } + dynamicBatches.flatMap { it.endpoints }
    )

    // Merge with existing endpoints so unvalidated or previously found endpoints can be verified
    val existingIds = existingEndpoints.map { it.id }.toSet()
    val newEndpointsCount = extractedEndpoints.count { it.id !in existingIds }

    val toValidate = extractedEndpoints.take(if (fullCrawl) 60 else 30)
    val validated = if (toValidate.isNotEmpty()) {
      endpointValidator.validateBatch(toValidate) { done, total, updated ->
        _liveProgress.value = _liveProgress.value.copy(
          currentPhase = "Validating DNS, TCP, TLS & Stratum",
          activeSourceName = updated.hostPort,
          progressFraction = 0.70f + (0.28f * done / total.coerceAtLeast(1))
        )
      }
    } else emptyList()

    val validatedMap = validated.associateBy { it.id }
    val finalEndpoints = extractedEndpoints.map { validatedMap[it.id] ?: it }

    val completedAt = System.currentTimeMillis()
    val summary = "Coins: ${discoveredCoins.size}, Pools: ${allPools.size}, Endpoints extracted: ${finalEndpoints.size}, Verified: ${finalEndpoints.count { it.validationStage == ValidationStage.STRATUM_VERIFIED }}"

    _liveProgress.value = _liveProgress.value.copy(
      isDiscovering = false,
      currentPhase = "Discovery cycle complete",
      activeSourceName = "",
      progressFraction = 1f,
      sourcesSearched = searchedCount,
      sourcesSucceeded = succeededCount,
      sourcesFailed = failedCount,
      coinsDiscovered = discoveredCoins.size,
      poolsDiscovered = allPools.size,
      soloPoolsDiscovered = allPools.count { it.isSoloPool },
      endpointsDiscovered = finalEndpoints.size,
      verifiedEndpoints = finalEndpoints.count { it.validationStage == ValidationStage.STRATUM_VERIFIED },
      offlineEndpoints = finalEndpoints.count { it.validationStage == ValidationStage.OFFLINE },
      unverifiedEndpoints = finalEndpoints.count { it.validationStage == ValidationStage.DISCOVERED || it.validationStage == ValidationStage.UNVERIFIED },
      newEndpointsToday = newEndpointsCount,
      lastUpdateTimestamp = completedAt,
      searchApiConfigured = hasSearchKey
    )

    return DiscoveryRunResult(
      coins = discoveredCoins,
      pools = allPools,
      endpoints = finalEndpoints,
      sources = updatedSourcesMap.values.toList(),
      historyRecord = DiscoveryHistoryRecord(
        id = UUID.randomUUID().toString(),
        startedAt = startedAt,
        completedAt = completedAt,
        triggerType = triggerType,
        sourcesSearched = searchedCount,
        sourcesSucceeded = succeededCount,
        coinsFound = discoveredCoins.size,
        poolsFound = allPools.size,
        newEndpointsFound = newEndpointsCount,
        domainChangesDetected = 0,
        statusSummary = summary
      )
    )
  }

  private fun mergeSourceCatalog(
    existing: List<DiscoverySource>,
    defaults: List<DiscoverySource>
  ): List<DiscoverySource> {
    val map = linkedMapOf<String, DiscoverySource>()
    defaults.forEach { map[it.id] = it }
    existing.forEach { map[it.id] = it }
    return map.values.toList()
  }
}
