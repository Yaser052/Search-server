package com.globalstratumhunter.ranking

import com.globalstratumhunter.core.*
import org.junit.Assert.*
import org.junit.Test

class ServerRankingEngineTest {

  private val rankingEngine = ServerRankingEngine()

  private fun baseEndpoint(id: String, stage: ValidationStage, minDiff: Double? = 1024.0) = StratumEndpoint(
    id = id,
    hostname = "stratum.$id.example",
    port = 3333,
    protocol = ProtocolType.STRATUM_TCP,
    tlsRequired = false,
    coinSymbol = "BTC",
    algorithm = "SHA-256",
    poolId = "p-$id",
    poolName = "Pool $id",
    isSolo = true,
    sourceUrl = "https://example.org",
    discoveryDate = 1000L,
    evidenceText = "stratum+tcp://stratum.$id.example:3333",
    confidence = 0.95,
    validationStage = stage,
    minDifficulty = minDiff
  )

  @Test
  fun `unverified server cannot outrank verified server or receive perfect missing scores`() {
    val unverified = baseEndpoint("unv", ValidationStage.TCP_REACHABLE)
    val verified = baseEndpoint("ver", ValidationStage.STRATUM_VERIFIED)
    val metrics = BenchmarkMetrics(
      id = "b1",
      endpointId = "ver",
      timestamp = 2000L,
      profileAttempts = 10,
      successCount = 10,
      timeoutCount = 0,
      failureCount = 0,
      reconnectionCount = 0,
      dnsResolutionMs = 5.0,
      tcpConnectAvgMs = 20.0,
      tlsHandshakeAvgMs = null,
      stratumSubscribeAvgMs = 22.0,
      avgLatencyMs = 42.0,
      minLatencyMs = 35.0,
      maxLatencyMs = 50.0,
      medianLatencyMs = 41.0,
      stdDeviationMs = 4.2,
      jitterMs = 3.5,
      connectionSuccessRate = 1.0,
      timeoutRate = 0.0,
      reconnectionRate = 0.0,
      stabilityScore = 99.0,
      sampleLatenciesMs = listOf(40.0, 42.0)
    )

    val unverifiedScore = rankingEngine.scoreServer(unverified, null)
    val verifiedScore = rankingEngine.scoreServer(verified, metrics)

    assertFalse(unverifiedScore.isVerifiedWinnerEligible)
    assertTrue(unverifiedScore.totalScore <= 35.0)
    assertEquals(0.0, unverifiedScore.jitterScore, 0.001)
    assertTrue(verifiedScore.isVerifiedWinnerEligible)
    assertTrue(verifiedScore.totalScore > 80.0)
    assertTrue(verifiedScore.isBitaxeCompatible)
  }
}
