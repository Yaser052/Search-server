package com.globalstratumhunter.ranking

import com.globalstratumhunter.core.*

object BitaxeGamma1370Evaluator {
  val profile = BitaxeProfile()

  data class CompatibilityAssessment(
    val compatible: Boolean,
    val notes: List<String>
  )

  fun evaluate(endpoint: StratumEndpoint, metrics: BenchmarkMetrics?): CompatibilityAssessment {
    val notes = mutableListOf<String>()
    val isSha256 = endpoint.algorithm.contains("SHA-256", ignoreCase = true)
    if (!isSha256) {
      notes += "Incompatible algorithm (${endpoint.algorithm}); BM1370 requires SHA-256"
    }
    if (endpoint.validationStage != ValidationStage.STRATUM_VERIFIED) {
      notes += "Not yet Stratum V1 verified"
    } else {
      notes += "Stratum V1 mining.subscribe verified"
    }

    val diff = endpoint.minDifficulty
    if (diff != null) {
      if (diff <= profile.maxRecommendedStartDiff) {
        notes += "Starting difficulty $diff suits BM1370 (~1.2 TH/s)"
      } else {
        notes += "High starting difficulty ($diff) may cause slow share cadence on BM1370"
      }
    } else {
      notes += "Difficulty not published in handshake; verify pool VarDiff"
    }

    if (endpoint.tlsRequired) {
      notes += "Requires TLS (ensure Bitaxe/Stratum proxy supports TLS)"
    } else {
      notes += "Standard Stratum V1 TCP (native Bitaxe AxeOS support)"
    }

    if (metrics != null && metrics.connectionSuccessRate >= 0.95) {
      notes += "High stability (${(metrics.connectionSuccessRate * 100).toInt()}% success)"
    }

    val compatible = isSha256 &&
      endpoint.validationStage == ValidationStage.STRATUM_VERIFIED &&
      (diff == null || diff <= 65536.0)

    return CompatibilityAssessment(compatible = compatible, notes = notes)
  }
}

class ServerRankingEngine {

  fun scoreServer(
    endpoint: StratumEndpoint,
    metrics: BenchmarkMetrics?,
    weights: RankingWeights = RankingWeights()
  ): ServerScore {
    val w = weights.normalized()
    val reasons = mutableListOf<String>()

    val isVerified = endpoint.validationStage == ValidationStage.STRATUM_VERIFIED

    // Missing measurements are NEVER silently treated as perfect scores (default 0.0 when absent).
    val avgLatency = metrics?.avgLatencyMs
      ?: endpoint.lastStratumLatencyMs?.let { (endpoint.lastTcpLatencyMs ?: 0.0) + it }
    val latencyScore = if (avgLatency == null) {
      reasons += "Average latency: unmeasured (0 pts)"
      0.0
    } else {
      // 0ms -> 100, 50ms -> 85, 150ms -> 55, 400ms+ -> 0
      val s = (100.0 - (avgLatency / 4.0)).coerceIn(0.0, 100.0)
      reasons += "Avg latency ${"%.1f".format(avgLatency)} ms -> ${"%.1f".format(s)}/100"
      s
    }

    val jitter = metrics?.jitterMs
    val jitterScore = if (jitter == null) {
      reasons += "Jitter: requires multi-sample benchmark (0 pts)"
      0.0
    } else {
      // 0ms -> 100, 20ms -> 60, 50ms+ -> 0
      val s = (100.0 - (jitter * 2.0)).coerceIn(0.0, 100.0)
      reasons += "Jitter ${"%.1f".format(jitter)} ms -> ${"%.1f".format(s)}/100"
      s
    }

    val reliabilityScore = if (metrics != null) {
      val s = (metrics.connectionSuccessRate * 100.0).coerceIn(0.0, 100.0)
      reasons += "Reliability ${(metrics.connectionSuccessRate * 100).toInt()}% (${metrics.successCount}/${metrics.profileAttempts}) -> ${"%.1f".format(s)}/100"
      s
    } else {
      if (isVerified) {
        reasons += "Single-probe verified; full reliability benchmark pending (45/100)"
        45.0
      } else {
        reasons += "Reliability unmeasured (0 pts)"
        0.0
      }
    }

    val stratumResp = metrics?.stratumSubscribeAvgMs ?: endpoint.lastStratumLatencyMs
    val stratumScore = if (stratumResp == null) {
      reasons += "Stratum subscribe latency: unmeasured (0 pts)"
      0.0
    } else {
      val s = (100.0 - (stratumResp / 3.0)).coerceIn(0.0, 100.0)
      reasons += "Stratum subscribe ${"%.1f".format(stratumResp)} ms -> ${"%.1f".format(s)}/100"
      s
    }

    val validationScore = when (endpoint.validationStage) {
      ValidationStage.STRATUM_VERIFIED -> {
        if (endpoint.tlsRequired && endpoint.tlsCertVerifiedOrNotRequired()) 100.0 else 95.0
      }
      ValidationStage.STRATUM_RESPONSE_RECEIVED -> 65.0
      ValidationStage.TLS_CERT_VERIFIED -> 45.0
      ValidationStage.TLS_HANDSHAKE_OK -> 35.0
      ValidationStage.TCP_REACHABLE -> 25.0
      ValidationStage.DNS_RESOLVED -> 15.0
      ValidationStage.DISCOVERED, ValidationStage.UNVERIFIED -> 5.0
      ValidationStage.OFFLINE, ValidationStage.UNSUPPORTED_PROTOCOL -> 0.0
    }
    reasons += "Validation stage: ${endpoint.validationStage.name} -> ${"%.0f".format(validationScore)}/100"

    val rawTotal = (latencyScore * w.latencyWeight) +
      (jitterScore * w.jitterWeight) +
      (reliabilityScore * w.reliabilityWeight) +
      (stratumScore * w.stratumResponseWeight) +
      (validationScore * w.protocolValidationWeight)

    // Unverified servers are capped at 35.0 and ineligible as verified winners.
    val finalTotal = if (isVerified) {
      rawTotal.coerceIn(0.0, 100.0)
    } else {
      reasons += "Capped <= 35.0: not Stratum V1 verified"
      rawTotal.coerceAtMost(35.0).coerceIn(0.0, 35.0)
    }

    val bitaxe = BitaxeGamma1370Evaluator.evaluate(endpoint, metrics)

    return ServerScore(
      endpointId = endpoint.id,
      totalScore = finalTotal,
      latencyScore = latencyScore,
      jitterScore = jitterScore,
      reliabilityScore = reliabilityScore,
      stratumScore = stratumScore,
      validationScore = validationScore,
      explanationReasons = reasons,
      isVerifiedWinnerEligible = isVerified,
      isBitaxeCompatible = bitaxe.compatible,
      bitaxeCompatibilityNotes = bitaxe.notes
    )
  }

  private fun StratumEndpoint.tlsCertVerifiedOrNotRequired(): Boolean {
    return !tlsRequired || (tlsSubject != null && lastError == null)
  }

  fun rankEndpoints(
    endpoints: List<StratumEndpoint>,
    latestBenchmarksByEndpoint: Map<String, BenchmarkMetrics>,
    weights: RankingWeights = RankingWeights()
  ): List<Pair<StratumEndpoint, ServerScore>> {
    return endpoints
      .map { ep -> ep to scoreServer(ep, latestBenchmarksByEndpoint[ep.id], weights) }
      .sortedWith(
        compareByDescending<Pair<StratumEndpoint, ServerScore>> { it.second.isVerifiedWinnerEligible }
          .thenByDescending { it.second.totalScore }
          .thenBy { it.first.hostname }
      )
  }
}
