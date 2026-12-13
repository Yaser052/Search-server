package com.globalstratumhunter.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.globalstratumhunter.core.*

@Entity(tableName = "coins")
data class CoinEntity(
  @PrimaryKey val id: String,
  val symbol: String,
  val fullName: String,
  val network: String,
  val exactAlgorithm: String,
  val algorithmVariant: String,
  val officialWebsite: String,
  val blockExplorer: String,
  val soloMiningSupported: Boolean,
  val algorithmVerified: Boolean,
  val verificationSource: String,
  val discoveredAt: Long,
  val lastVerifiedAt: Long
)

@Entity(tableName = "mining_pools")
data class PoolEntity(
  @PrimaryKey val id: String,
  val name: String,
  val officialWebsite: String,
  val supportedCoinsJson: String,
  val supportedAlgorithmsJson: String,
  val paymentModelsJson: String,
  val isSoloPool: Boolean,
  val regionsJson: String,
  val connectionGuideUrl: String,
  val poolApiUrl: String?,
  val statusPageUrl: String?,
  val minDifficultyText: String?,
  val supportsTcp: Boolean,
  val supportsTls: Boolean,
  val evidenceUrl: String,
  val discoveredAt: Long,
  val lastVerifiedAt: Long
)

@Entity(tableName = "stratum_endpoints")
data class EndpointEntity(
  @PrimaryKey val id: String,
  val hostname: String,
  val port: Int,
  val protocol: String,
  val tlsRequired: Boolean,
  val coinSymbol: String,
  val algorithm: String,
  val poolId: String,
  val poolName: String,
  val isSolo: Boolean,
  val publishedRegion: String?,
  val continent: String,
  val countryCode: String?,
  val isApproxGeolocation: Boolean,
  val sourceUrl: String,
  val discoveryDate: Long,
  val lastVerifiedDate: Long?,
  val evidenceText: String,
  val confidence: Double,
  val validationStage: String,
  val endpointCategory: String,
  val resolvedIpsJson: String,
  val tlsSubject: String?,
  val tlsIssuer: String?,
  val tlsValidUntil: Long?,
  val stratumBanner: String?,
  val extranonce1: String?,
  val minDifficulty: Double?,
  val lastTcpLatencyMs: Double?,
  val lastTlsLatencyMs: Double?,
  val lastStratumLatencyMs: Double?,
  val lastError: String?,
  val isFavorite: Boolean
)

@Entity(tableName = "discovery_sources")
data class SourceEntity(
  @PrimaryKey val id: String,
  val name: String,
  val url: String,
  val sourceType: String,
  val lastSuccessfulAccess: Long?,
  val lastDiscoveryTime: Long?,
  val apiStatus: String,
  val rateLimitPerMinute: Int,
  val reliabilityScore: Double,
  val usefulRecordsCount: Int,
  val enabled: Boolean,
  val requiresApiKey: Boolean,
  val notes: String
)

@Entity(tableName = "benchmarks")
data class BenchmarkEntity(
  @PrimaryKey val id: String,
  val endpointId: String,
  val timestamp: Long,
  val profileAttempts: Int,
  val successCount: Int,
  val timeoutCount: Int,
  val failureCount: Int,
  val reconnectionCount: Int,
  val dnsResolutionMs: Double?,
  val tcpConnectAvgMs: Double?,
  val tlsHandshakeAvgMs: Double?,
  val stratumSubscribeAvgMs: Double?,
  val avgLatencyMs: Double?,
  val minLatencyMs: Double?,
  val maxLatencyMs: Double?,
  val medianLatencyMs: Double?,
  val stdDeviationMs: Double?,
  val jitterMs: Double?,
  val connectionSuccessRate: Double,
  val timeoutRate: Double,
  val reconnectionRate: Double,
  val stabilityScore: Double,
  val sampleLatenciesJson: String,
  val notes: String
)

@Entity(tableName = "discovery_history")
data class DiscoveryHistoryEntity(
  @PrimaryKey val id: String,
  val startedAt: Long,
  val completedAt: Long?,
  val triggerType: String,
  val sourcesSearched: Int,
  val sourcesSucceeded: Int,
  val coinsFound: Int,
  val poolsFound: Int,
  val newEndpointsFound: Int,
  val domainChangesDetected: Int,
  val statusSummary: String
)

@Entity(tableName = "endpoint_history")
data class EndpointHistoryEntity(
  @PrimaryKey val id: String,
  val endpointId: String,
  val timestamp: Long,
  val previousStage: String?,
  val newStage: String,
  val previousIpsJson: String,
  val newIpsJson: String,
  val note: String
)
