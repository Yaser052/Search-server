package com.globalstratumhunter.core

import kotlinx.serialization.Serializable

@Serializable
enum class ProtocolType(val prefix: String) {
  STRATUM_TCP("stratum+tcp://"),
  STRATUM_SSL("stratum+ssl://"),
  STRATUM_TLS("stratum+tls://"),
  STRATUM_GENERIC("stratum://"),
  HOST_PORT("")
}

@Serializable
enum class ValidationStage(val order: Int) {
  DISCOVERED(1),
  UNVERIFIED(2),
  DNS_RESOLVED(3),
  TCP_REACHABLE(4),
  TLS_HANDSHAKE_OK(5),
  TLS_CERT_VERIFIED(6),
  STRATUM_RESPONSE_RECEIVED(7),
  STRATUM_VERIFIED(8),
  OFFLINE(9),
  UNSUPPORTED_PROTOCOL(10);

  val isStratumVerified: Boolean
    get() = this == STRATUM_VERIFIED
}

@Serializable
enum class EndpointCategory {
  PUBLIC_DISCOVERED,
  VERIFIED,
  OFFLINE,
  INACCESSIBLE,
  UNKNOWN
}

@Serializable
enum class PaymentModel {
  SOLO,
  PPLNS,
  PPS,
  FPPS,
  PROP,
  MERGED,
  OTHER
}

@Serializable
enum class SourceType {
  MINING_DIRECTORY,
  POOL_WEBSITE,
  PUBLIC_API,
  GIT_REPOSITORY,
  SEARCH_ENGINE,
  COMMON_CRAWL,
  CUSTOM_SOURCE
}

@Serializable
enum class SourceStatus {
  HEALTHY,
  RATE_LIMITED,
  DEGRADED,
  UNREACHABLE,
  BLOCKED_PROTECTED,
  UNCHECKED
}

@Serializable
enum class GeoContinent {
  NORTH_AMERICA,
  SOUTH_AMERICA,
  EUROPE,
  MIDDLE_EAST,
  ASIA,
  AFRICA,
  OCEANIA,
  GLOBAL_ANYCAST,
  UNKNOWN
}

@Serializable
enum class BenchmarkProfile(val attempts: Int) {
  ATTEMPTS_5(5),
  ATTEMPTS_10(10),
  ATTEMPTS_20(20),
  ATTEMPTS_50(50)
}

@Serializable
data class Coin(
  val id: String,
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

@Serializable
data class MiningPool(
  val id: String,
  val name: String,
  val officialWebsite: String,
  val supportedCoins: List<String>,
  val supportedAlgorithms: List<String>,
  val paymentModels: List<PaymentModel>,
  val isSoloPool: Boolean,
  val regions: List<String>,
  val connectionGuideUrl: String,
  val poolApiUrl: String? = null,
  val statusPageUrl: String? = null,
  val minDifficultyText: String? = null,
  val supportsTcp: Boolean = true,
  val supportsTls: Boolean = false,
  val evidenceUrl: String,
  val discoveredAt: Long,
  val lastVerifiedAt: Long
)

@Serializable
data class StratumEndpoint(
  val id: String,
  val hostname: String,
  val port: Int,
  val protocol: ProtocolType,
  val tlsRequired: Boolean,
  val coinSymbol: String,
  val algorithm: String,
  val poolId: String,
  val poolName: String,
  val isSolo: Boolean,
  val publishedRegion: String? = null,
  val continent: GeoContinent = GeoContinent.UNKNOWN,
  val countryCode: String? = null,
  val isApproxGeolocation: Boolean = true,
  val sourceUrl: String,
  val discoveryDate: Long,
  val lastVerifiedDate: Long? = null,
  val evidenceText: String,
  val confidence: Double,
  val validationStage: ValidationStage = ValidationStage.DISCOVERED,
  val endpointCategory: EndpointCategory = EndpointCategory.PUBLIC_DISCOVERED,
  val resolvedIps: List<String> = emptyList(),
  val tlsSubject: String? = null,
  val tlsIssuer: String? = null,
  val tlsValidUntil: Long? = null,
  val stratumBanner: String? = null,
  val extranonce1: String? = null,
  val minDifficulty: Double? = null,
  val lastTcpLatencyMs: Double? = null,
  val lastTlsLatencyMs: Double? = null,
  val lastStratumLatencyMs: Double? = null,
  val lastError: String? = null,
  val isFavorite: Boolean = false
) {
  val hostPort: String
    get() = if (hostname.contains(":") && !hostname.startsWith("[")) "[$hostname]:$port" else "$hostname:$port"

  val connectionUri: String
    get() = if (protocol.prefix.isNotEmpty()) "${protocol.prefix}$hostPort" else hostPort
}

@Serializable
data class DiscoverySource(
  val id: String,
  val name: String,
  val url: String,
  val sourceType: SourceType,
  val lastSuccessfulAccess: Long? = null,
  val lastDiscoveryTime: Long? = null,
  val apiStatus: SourceStatus = SourceStatus.UNCHECKED,
  val rateLimitPerMinute: Int = 30,
  val reliabilityScore: Double = 0.5,
  val usefulRecordsCount: Int = 0,
  val enabled: Boolean = true,
  val requiresApiKey: Boolean = false,
  val notes: String = ""
)

@Serializable
data class BenchmarkMetrics(
  val id: String,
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
  val sampleLatenciesMs: List<Double> = emptyList(),
  val notes: String = ""
)

@Serializable
data class RankingWeights(
  val latencyWeight: Double = 0.25,
  val jitterWeight: Double = 0.25,
  val reliabilityWeight: Double = 0.20,
  val stratumResponseWeight: Double = 0.20,
  val protocolValidationWeight: Double = 0.10
) {
  fun normalized(): RankingWeights {
    val sum = (latencyWeight + jitterWeight + reliabilityWeight + stratumResponseWeight + protocolValidationWeight)
      .coerceAtLeast(0.0001)
    return RankingWeights(
      latencyWeight = latencyWeight / sum,
      jitterWeight = jitterWeight / sum,
      reliabilityWeight = reliabilityWeight / sum,
      stratumResponseWeight = stratumResponseWeight / sum,
      protocolValidationWeight = protocolValidationWeight / sum
    )
  }
}

@Serializable
data class ServerScore(
  val endpointId: String,
  val totalScore: Double,
  val latencyScore: Double,
  val jitterScore: Double,
  val reliabilityScore: Double,
  val stratumScore: Double,
  val validationScore: Double,
  val explanationReasons: List<String>,
  val isVerifiedWinnerEligible: Boolean,
  val isBitaxeCompatible: Boolean,
  val bitaxeCompatibilityNotes: List<String>
)

@Serializable
data class CoverageMetrics(
  val sourcesSearched: Int = 0,
  val sourcesSucceeded: Int = 0,
  val sourcesFailed: Int = 0,
  val coinsDiscovered: Int = 0,
  val poolsDiscovered: Int = 0,
  val soloPoolsDiscovered: Int = 0,
  val endpointsDiscovered: Int = 0,
  val verifiedEndpoints: Int = 0,
  val offlineEndpoints: Int = 0,
  val unverifiedEndpoints: Int = 0,
  val inaccessibleEndpoints: Int = 0,
  val newEndpointsToday: Int = 0,
  val lastUpdateTimestamp: Long? = null,
  val currentPhase: String = "",
  val progressFraction: Float = 0f,
  val activeSourceName: String = "",
  val isDiscovering: Boolean = false,
  val searchApiConfigured: Boolean = false
)

@Serializable
data class DiscoveryHistoryRecord(
  val id: String,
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

@Serializable
data class EndpointHistoryRecord(
  val id: String,
  val endpointId: String,
  val timestamp: Long,
  val previousStage: ValidationStage?,
  val newStage: ValidationStage,
  val previousIps: List<String>,
  val newIps: List<String>,
  val note: String
)

@Serializable
data class BitaxeProfile(
  val deviceName: String = "Bitaxe Gamma 1370",
  val asicChip: String = "BM1370",
  val algorithm: String = "SHA-256",
  val preferredProtocol: String = "Stratum V1",
  val supportsSolo: Boolean = true,
  val maxRecommendedStartDiff: Double = 4096.0
)

@Serializable
data class UserPreferences(
  val languageCode: String = "en",
  val themeMode: String = "DARK", // DARK, LIGHT, SYSTEM
  val defaultBenchmarkProfile: BenchmarkProfile = BenchmarkProfile.ATTEMPTS_10,
  val rankingWeights: RankingWeights = RankingWeights(),
  val sourceDiscoveryIntervalMinutes: Int = 60,
  val endpointRevalidationIntervalMinutes: Int = 15,
  val backgroundDiscoveryPaused: Boolean = false,
  val customSearchApiKey: String = "",
  val customBackendUrl: String = ""
)
