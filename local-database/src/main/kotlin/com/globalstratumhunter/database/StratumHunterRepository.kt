package com.globalstratumhunter.database

import com.globalstratumhunter.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class StratumHunterRepository(private val db: StratumHunterDatabase) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  val coins: Flow<List<Coin>> = db.coinDao().observeAll().map { list -> list.map { it.toDomain() } }
  val pools: Flow<List<MiningPool>> = db.poolDao().observeAll().map { list -> list.map { it.toDomain() } }
  val endpoints: Flow<List<StratumEndpoint>> = db.endpointDao().observeAll().map { list -> list.map { it.toDomain() } }
  val favoriteEndpoints: Flow<List<StratumEndpoint>> = db.endpointDao().observeFavorites().map { list -> list.map { it.toDomain() } }
  val sources: Flow<List<DiscoverySource>> = db.sourceDao().observeAll().map { list -> list.map { it.toDomain() } }
  val benchmarks: Flow<List<BenchmarkMetrics>> = db.benchmarkDao().observeAll().map { list -> list.map { it.toDomain() } }
  val discoveryHistory: Flow<List<DiscoveryHistoryRecord>> = db.discoveryHistoryDao().observeAll().map { list -> list.map { it.toDomain() } }
  val endpointHistory: Flow<List<EndpointHistoryRecord>> = db.endpointHistoryDao().observeRecent().map { list -> list.map { it.toDomain() } }

  suspend fun getAllEndpointsOnce(): List<StratumEndpoint> = db.endpointDao().getAllOnce().map { it.toDomain() }
  suspend fun getAllSourcesOnce(): List<DiscoverySource> = db.sourceDao().getAllOnce().map { it.toDomain() }
  suspend fun getAllCoinsOnce(): List<Coin> = db.coinDao().getAllOnce().map { it.toDomain() }
  suspend fun getAllPoolsOnce(): List<MiningPool> = db.poolDao().getAllOnce().map { it.toDomain() }

  suspend fun saveCoins(items: List<Coin>) {
    if (items.isNotEmpty()) db.coinDao().upsertAll(items.map { it.toEntity() })
  }

  suspend fun savePools(items: List<MiningPool>) {
    if (items.isNotEmpty()) db.poolDao().upsertAll(items.map { it.toEntity() })
  }

  /**
   * Upserts endpoints while preserving user favorite flags and recording stage / DNS IP transitions.
   * Returns Pair(newEndpointsCount, domainChangesCount).
   */
  suspend fun upsertEndpointsWithHistory(incoming: List<StratumEndpoint>): Pair<Int, Int> {
    if (incoming.isEmpty()) return 0 to 0
    val existingMap = db.endpointDao().getAllOnce().associateBy { it.id }
    var newCount = 0
    var dnsChanges = 0
    val toSave = mutableListOf<EndpointEntity>()
    val now = System.currentTimeMillis()

    for (ep in incoming) {
      val prev = existingMap[ep.id]?.toDomain()
      if (prev == null) {
        newCount++
        toSave += ep.toEntity()
        db.endpointHistoryDao().insert(
          EndpointHistoryRecord(
            id = UUID.randomUUID().toString(),
            endpointId = ep.id,
            timestamp = now,
            previousStage = null,
            newStage = ep.validationStage,
            previousIps = emptyList(),
            newIps = ep.resolvedIps,
            note = "Discovered from ${ep.sourceUrl}"
          ).toEntity()
        )
      } else {
        val mergedStage = if (ep.validationStage == ValidationStage.DISCOVERED && prev.validationStage != ValidationStage.DISCOVERED) {
          prev.validationStage
        } else {
          ep.validationStage
        }
        val mergedCategory = if (ep.validationStage == ValidationStage.DISCOVERED && prev.validationStage != ValidationStage.DISCOVERED) {
          prev.endpointCategory
        } else {
          ep.endpointCategory
        }
        val mergedIps = if (ep.resolvedIps.isNotEmpty()) ep.resolvedIps else prev.resolvedIps
        val ipChanged = prev.resolvedIps.isNotEmpty() && ep.resolvedIps.isNotEmpty() && prev.resolvedIps.sorted() != ep.resolvedIps.sorted()
        val stageChanged = prev.validationStage != mergedStage
        if (ipChanged) dnsChanges++

        if (ipChanged || stageChanged) {
          db.endpointHistoryDao().insert(
            EndpointHistoryRecord(
              id = UUID.randomUUID().toString(),
              endpointId = ep.id,
              timestamp = now,
              previousStage = prev.validationStage,
              newStage = mergedStage,
              previousIps = prev.resolvedIps,
              newIps = mergedIps,
              note = buildString {
                if (stageChanged) append("Stage ${prev.validationStage.name} -> ${mergedStage.name}")
                if (ipChanged) {
                  if (isNotEmpty()) append(" • ")
                  append("DNS IPs changed")
                }
              }
            ).toEntity()
          )
        }

        toSave += ep.copy(
          discoveryDate = minOf(prev.discoveryDate, ep.discoveryDate),
          lastVerifiedDate = ep.lastVerifiedDate ?: prev.lastVerifiedDate,
          validationStage = mergedStage,
          endpointCategory = mergedCategory,
          resolvedIps = mergedIps,
          tlsSubject = ep.tlsSubject ?: prev.tlsSubject,
          tlsIssuer = ep.tlsIssuer ?: prev.tlsIssuer,
          tlsValidUntil = ep.tlsValidUntil ?: prev.tlsValidUntil,
          stratumBanner = ep.stratumBanner ?: prev.stratumBanner,
          extranonce1 = ep.extranonce1 ?: prev.extranonce1,
          minDifficulty = ep.minDifficulty ?: prev.minDifficulty,
          lastTcpLatencyMs = ep.lastTcpLatencyMs ?: prev.lastTcpLatencyMs,
          lastTlsLatencyMs = ep.lastTlsLatencyMs ?: prev.lastTlsLatencyMs,
          lastStratumLatencyMs = ep.lastStratumLatencyMs ?: prev.lastStratumLatencyMs,
          lastError = if (ep.validationStage == ValidationStage.DISCOVERED) prev.lastError else ep.lastError,
          isFavorite = prev.isFavorite || ep.isFavorite
        ).toEntity()
      }
    }

    db.endpointDao().upsertAll(toSave)
    return newCount to dnsChanges
  }

  suspend fun updateEndpointValidation(endpoint: StratumEndpoint) {
    upsertEndpointsWithHistory(listOf(endpoint))
  }

  suspend fun toggleFavorite(endpointId: String, favorite: Boolean) {
    db.endpointDao().setFavorite(endpointId, favorite)
  }

  suspend fun saveSources(sources: List<DiscoverySource>) {
    if (sources.isNotEmpty()) db.sourceDao().upsertAll(sources.map { it.toEntity() })
  }

  suspend fun saveSource(source: DiscoverySource) {
    db.sourceDao().upsert(source.toEntity())
  }

  suspend fun saveBenchmark(metrics: BenchmarkMetrics) {
    db.benchmarkDao().insert(metrics.toEntity())
  }

  suspend fun saveDiscoveryRun(record: DiscoveryHistoryRecord) {
    db.discoveryHistoryDao().insert(record.toEntity())
  }

  suspend fun clearAllData() {
    db.coinDao().clearAll()
    db.poolDao().clearAll()
    db.endpointDao().clearAll()
    db.benchmarkDao().clearAll()
    db.discoveryHistoryDao().clearAll()
    db.endpointHistoryDao().clearAll()
  }

  private fun CoinEntity.toDomain() = Coin(
    id = id, symbol = symbol, fullName = fullName, network = network,
    exactAlgorithm = exactAlgorithm, algorithmVariant = algorithmVariant,
    officialWebsite = officialWebsite, blockExplorer = blockExplorer,
    soloMiningSupported = soloMiningSupported, algorithmVerified = algorithmVerified,
    verificationSource = verificationSource, discoveredAt = discoveredAt, lastVerifiedAt = lastVerifiedAt
  )

  private fun Coin.toEntity() = CoinEntity(
    id = id, symbol = symbol, fullName = fullName, network = network,
    exactAlgorithm = exactAlgorithm, algorithmVariant = algorithmVariant,
    officialWebsite = officialWebsite, blockExplorer = blockExplorer,
    soloMiningSupported = soloMiningSupported, algorithmVerified = algorithmVerified,
    verificationSource = verificationSource, discoveredAt = discoveredAt, lastVerifiedAt = lastVerifiedAt
  )

  private fun PoolEntity.toDomain() = MiningPool(
    id = id, name = name, officialWebsite = officialWebsite,
    supportedCoins = decodeList(supportedCoinsJson),
    supportedAlgorithms = decodeList(supportedAlgorithmsJson),
    paymentModels = decodeList(paymentModelsJson).mapNotNull { runCatching { PaymentModel.valueOf(it) }.getOrNull() },
    isSoloPool = isSoloPool, regions = decodeList(regionsJson),
    connectionGuideUrl = connectionGuideUrl, poolApiUrl = poolApiUrl,
    statusPageUrl = statusPageUrl, minDifficultyText = minDifficultyText,
    supportsTcp = supportsTcp, supportsTls = supportsTls,
    evidenceUrl = evidenceUrl, discoveredAt = discoveredAt, lastVerifiedAt = lastVerifiedAt
  )

  private fun MiningPool.toEntity() = PoolEntity(
    id = id, name = name, officialWebsite = officialWebsite,
    supportedCoinsJson = json.encodeToString(supportedCoins),
    supportedAlgorithmsJson = json.encodeToString(supportedAlgorithms),
    paymentModelsJson = json.encodeToString(paymentModels.map { it.name }),
    isSoloPool = isSoloPool, regionsJson = json.encodeToString(regions),
    connectionGuideUrl = connectionGuideUrl, poolApiUrl = poolApiUrl,
    statusPageUrl = statusPageUrl, minDifficultyText = minDifficultyText,
    supportsTcp = supportsTcp, supportsTls = supportsTls,
    evidenceUrl = evidenceUrl, discoveredAt = discoveredAt, lastVerifiedAt = lastVerifiedAt
  )

  private fun EndpointEntity.toDomain() = StratumEndpoint(
    id = id, hostname = hostname, port = port,
    protocol = runCatching { ProtocolType.valueOf(protocol) }.getOrDefault(ProtocolType.STRATUM_TCP),
    tlsRequired = tlsRequired, coinSymbol = coinSymbol, algorithm = algorithm,
    poolId = poolId, poolName = poolName, isSolo = isSolo,
    publishedRegion = publishedRegion,
    continent = runCatching { GeoContinent.valueOf(continent) }.getOrDefault(GeoContinent.UNKNOWN),
    countryCode = countryCode, isApproxGeolocation = isApproxGeolocation,
    sourceUrl = sourceUrl, discoveryDate = discoveryDate, lastVerifiedDate = lastVerifiedDate,
    evidenceText = evidenceText, confidence = confidence,
    validationStage = runCatching { ValidationStage.valueOf(validationStage) }.getOrDefault(ValidationStage.DISCOVERED),
    endpointCategory = runCatching { EndpointCategory.valueOf(endpointCategory) }.getOrDefault(EndpointCategory.PUBLIC_DISCOVERED),
    resolvedIps = decodeList(resolvedIpsJson),
    tlsSubject = tlsSubject, tlsIssuer = tlsIssuer, tlsValidUntil = tlsValidUntil,
    stratumBanner = stratumBanner, extranonce1 = extranonce1, minDifficulty = minDifficulty,
    lastTcpLatencyMs = lastTcpLatencyMs, lastTlsLatencyMs = lastTlsLatencyMs,
    lastStratumLatencyMs = lastStratumLatencyMs, lastError = lastError, isFavorite = isFavorite
  )

  private fun StratumEndpoint.toEntity() = EndpointEntity(
    id = id, hostname = hostname, port = port, protocol = protocol.name,
    tlsRequired = tlsRequired, coinSymbol = coinSymbol, algorithm = algorithm,
    poolId = poolId, poolName = poolName, isSolo = isSolo,
    publishedRegion = publishedRegion, continent = continent.name,
    countryCode = countryCode, isApproxGeolocation = isApproxGeolocation,
    sourceUrl = sourceUrl, discoveryDate = discoveryDate, lastVerifiedDate = lastVerifiedDate,
    evidenceText = evidenceText, confidence = confidence,
    validationStage = validationStage.name, endpointCategory = endpointCategory.name,
    resolvedIpsJson = json.encodeToString(resolvedIps),
    tlsSubject = tlsSubject, tlsIssuer = tlsIssuer, tlsValidUntil = tlsValidUntil,
    stratumBanner = stratumBanner, extranonce1 = extranonce1, minDifficulty = minDifficulty,
    lastTcpLatencyMs = lastTcpLatencyMs, lastTlsLatencyMs = lastTlsLatencyMs,
    lastStratumLatencyMs = lastStratumLatencyMs, lastError = lastError, isFavorite = isFavorite
  )

  private fun SourceEntity.toDomain() = DiscoverySource(
    id = id, name = name, url = url,
    sourceType = runCatching { SourceType.valueOf(sourceType) }.getOrDefault(SourceType.PUBLIC_API),
    lastSuccessfulAccess = lastSuccessfulAccess, lastDiscoveryTime = lastDiscoveryTime,
    apiStatus = runCatching { SourceStatus.valueOf(apiStatus) }.getOrDefault(SourceStatus.UNCHECKED),
    rateLimitPerMinute = rateLimitPerMinute, reliabilityScore = reliabilityScore,
    usefulRecordsCount = usefulRecordsCount, enabled = enabled,
    requiresApiKey = requiresApiKey, notes = notes
  )

  private fun DiscoverySource.toEntity() = SourceEntity(
    id = id, name = name, url = url, sourceType = sourceType.name,
    lastSuccessfulAccess = lastSuccessfulAccess, lastDiscoveryTime = lastDiscoveryTime,
    apiStatus = apiStatus.name, rateLimitPerMinute = rateLimitPerMinute,
    reliabilityScore = reliabilityScore, usefulRecordsCount = usefulRecordsCount,
    enabled = enabled, requiresApiKey = requiresApiKey, notes = notes
  )

  private fun BenchmarkEntity.toDomain() = BenchmarkMetrics(
    id = id, endpointId = endpointId, timestamp = timestamp,
    profileAttempts = profileAttempts, successCount = successCount,
    timeoutCount = timeoutCount, failureCount = failureCount,
    reconnectionCount = reconnectionCount, dnsResolutionMs = dnsResolutionMs,
    tcpConnectAvgMs = tcpConnectAvgMs, tlsHandshakeAvgMs = tlsHandshakeAvgMs,
    stratumSubscribeAvgMs = stratumSubscribeAvgMs, avgLatencyMs = avgLatencyMs,
    minLatencyMs = minLatencyMs, maxLatencyMs = maxLatencyMs,
    medianLatencyMs = medianLatencyMs, stdDeviationMs = stdDeviationMs,
    jitterMs = jitterMs, connectionSuccessRate = connectionSuccessRate,
    timeoutRate = timeoutRate, reconnectionRate = reconnectionRate,
    stabilityScore = stabilityScore, sampleLatenciesMs = decodeDoubleList(sampleLatenciesJson),
    notes = notes
  )

  private fun BenchmarkMetrics.toEntity() = BenchmarkEntity(
    id = id, endpointId = endpointId, timestamp = timestamp,
    profileAttempts = profileAttempts, successCount = successCount,
    timeoutCount = timeoutCount, failureCount = failureCount,
    reconnectionCount = reconnectionCount, dnsResolutionMs = dnsResolutionMs,
    tcpConnectAvgMs = tcpConnectAvgMs, tlsHandshakeAvgMs = tlsHandshakeAvgMs,
    stratumSubscribeAvgMs = stratumSubscribeAvgMs, avgLatencyMs = avgLatencyMs,
    minLatencyMs = minLatencyMs, maxLatencyMs = maxLatencyMs,
    medianLatencyMs = medianLatencyMs, stdDeviationMs = stdDeviationMs,
    jitterMs = jitterMs, connectionSuccessRate = connectionSuccessRate,
    timeoutRate = timeoutRate, reconnectionRate = reconnectionRate,
    stabilityScore = stabilityScore, sampleLatenciesJson = json.encodeToString(sampleLatenciesMs),
    notes = notes
  )

  private fun DiscoveryHistoryEntity.toDomain() = DiscoveryHistoryRecord(
    id = id, startedAt = startedAt, completedAt = completedAt,
    triggerType = triggerType, sourcesSearched = sourcesSearched,
    sourcesSucceeded = sourcesSucceeded, coinsFound = coinsFound,
    poolsFound = poolsFound, newEndpointsFound = newEndpointsFound,
    domainChangesDetected = domainChangesDetected, statusSummary = statusSummary
  )

  private fun DiscoveryHistoryRecord.toEntity() = DiscoveryHistoryEntity(
    id = id, startedAt = startedAt, completedAt = completedAt,
    triggerType = triggerType, sourcesSearched = sourcesSearched,
    sourcesSucceeded = sourcesSucceeded, coinsFound = coinsFound,
    poolsFound = poolsFound, newEndpointsFound = newEndpointsFound,
    domainChangesDetected = domainChangesDetected, statusSummary = statusSummary
  )

  private fun EndpointHistoryEntity.toDomain() = EndpointHistoryRecord(
    id = id, endpointId = endpointId, timestamp = timestamp,
    previousStage = previousStage?.let { runCatching { ValidationStage.valueOf(it) }.getOrNull() },
    newStage = runCatching { ValidationStage.valueOf(newStage) }.getOrDefault(ValidationStage.DISCOVERED),
    previousIps = decodeList(previousIpsJson), newIps = decodeList(newIpsJson), note = note
  )

  private fun EndpointHistoryRecord.toEntity() = EndpointHistoryEntity(
    id = id, endpointId = endpointId, timestamp = timestamp,
    previousStage = previousStage?.name, newStage = newStage.name,
    previousIpsJson = json.encodeToString(previousIps),
    newIpsJson = json.encodeToString(newIps), note = note
  )

  private fun decodeList(raw: String): List<String> =
    runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

  private fun decodeDoubleList(raw: String): List<Double> =
    runCatching { json.decodeFromString<List<Double>>(raw) }.getOrDefault(emptyList())
}
