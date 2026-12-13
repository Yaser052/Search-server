package com.globalstratumhunter.benchmark

import com.globalstratumhunter.core.BenchmarkMetrics
import com.globalstratumhunter.core.BenchmarkProfile
import com.globalstratumhunter.core.StratumEndpoint
import com.globalstratumhunter.stratum.StratumProtocolClient
import com.globalstratumhunter.stratum.StratumV1Client
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class BenchmarkProgress(
  val endpointId: String,
  val attempt: Int,
  val totalAttempts: Int,
  val latestLatencyMs: Double?,
  val succeeded: Boolean,
  val note: String
)

class NetworkBenchmarkEngine(
  private val stratumClient: StratumProtocolClient = StratumV1Client()
) {

  suspend fun runBenchmark(
    endpoint: StratumEndpoint,
    profile: BenchmarkProfile,
    onProgress: suspend (BenchmarkProgress) -> Unit = {}
  ): BenchmarkMetrics {
    val totalAttempts = profile.attempts
    val dnsSamples = mutableListOf<Double>()
    val tcpSamples = mutableListOf<Double>()
    val tlsSamples = mutableListOf<Double>()
    val stratumSamples = mutableListOf<Double>()
    val totalSamples = mutableListOf<Double>()

    var successCount = 0
    var timeoutCount = 0
    var failureCount = 0
    var reconnectionCount = 0
    var previousFailed = false

    for (attempt in 1..totalAttempts) {
      val outcome = stratumClient.probeSubscribe(
        hostname = endpoint.hostname,
        port = endpoint.port,
        useTls = endpoint.tlsRequired,
        connectTimeoutMs = 4500,
        readTimeoutMs = 4500
      )

      outcome.dnsTimeMs?.let { dnsSamples += it }
      outcome.tcpTimeMs?.let { tcpSamples += it }
      outcome.tlsTimeMs?.let { tlsSamples += it }
      outcome.stratumSubscribeTimeMs?.let { stratumSamples += it }

      if (outcome.stratumVerified && outcome.totalLatencyMs != null) {
        successCount++
        totalSamples += outcome.totalLatencyMs!!
        if (previousFailed) reconnectionCount++
        previousFailed = false
        onProgress(
          BenchmarkProgress(
            endpointId = endpoint.id,
            attempt = attempt,
            totalAttempts = totalAttempts,
            latestLatencyMs = outcome.totalLatencyMs,
            succeeded = true,
            note = "Stratum verified in ${"%.1f".format(outcome.totalLatencyMs)} ms"
          )
        )
      } else {
        if (outcome.timedOut) timeoutCount++ else failureCount++
        previousFailed = true
        onProgress(
          BenchmarkProgress(
            endpointId = endpoint.id,
            attempt = attempt,
            totalAttempts = totalAttempts,
            latestLatencyMs = null,
            succeeded = false,
            note = outcome.errorMessage ?: "Attempt failed"
          )
        )
      }

      if (attempt < totalAttempts) {
        // Bounded pacing to avoid overloading public pools
        delay(120L)
      }
    }

    return computeMetrics(
      endpointId = endpoint.id,
      attempts = totalAttempts,
      successCount = successCount,
      timeoutCount = timeoutCount,
      failureCount = failureCount,
      reconnectionCount = reconnectionCount,
      dnsSamples = dnsSamples,
      tcpSamples = tcpSamples,
      tlsSamples = tlsSamples,
      stratumSamples = stratumSamples,
      totalSamples = totalSamples
    )
  }

  companion object {
    fun computeMetrics(
      endpointId: String,
      attempts: Int,
      successCount: Int,
      timeoutCount: Int,
      failureCount: Int,
      reconnectionCount: Int,
      dnsSamples: List<Double>,
      tcpSamples: List<Double>,
      tlsSamples: List<Double>,
      stratumSamples: List<Double>,
      totalSamples: List<Double>
    ): BenchmarkMetrics {
      val sorted = totalSamples.sorted()
      val avg = if (sorted.isNotEmpty()) sorted.average() else null
      val min = sorted.firstOrNull()
      val max = sorted.lastOrNull()
      val median = if (sorted.isNotEmpty()) {
        val mid = sorted.size / 2
        if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid]
      } else null

      val stdDev = if (sorted.size >= 2 && avg != null) {
        sqrt(sorted.sumOf { (it - avg).pow(2) } / sorted.size)
      } else if (sorted.size == 1) 0.0 else null

      val jitter = if (totalSamples.size >= 2) {
        val diffs = (1 until totalSamples.size).map { abs(totalSamples[it] - totalSamples[it - 1]) }
        diffs.average()
      } else if (totalSamples.size == 1) 0.0 else null

      val successRate = if (attempts > 0) successCount.toDouble() / attempts else 0.0
      val timeoutRate = if (attempts > 0) timeoutCount.toDouble() / attempts else 0.0
      val reconnectionRate = if (attempts > 0) reconnectionCount.toDouble() / attempts else 0.0

      val jitterPenalty = ((jitter ?: 100.0) / 100.0).coerceIn(0.0, 1.0) * 25.0
      val stabilityScore = ((successRate * 100.0) - jitterPenalty).coerceIn(0.0, 100.0)

      return BenchmarkMetrics(
        id = UUID.randomUUID().toString(),
        endpointId = endpointId,
        timestamp = System.currentTimeMillis(),
        profileAttempts = attempts,
        successCount = successCount,
        timeoutCount = timeoutCount,
        failureCount = failureCount,
        reconnectionCount = reconnectionCount,
        dnsResolutionMs = dnsSamples.takeIf { it.isNotEmpty() }?.average(),
        tcpConnectAvgMs = tcpSamples.takeIf { it.isNotEmpty() }?.average(),
        tlsHandshakeAvgMs = tlsSamples.takeIf { it.isNotEmpty() }?.average(),
        stratumSubscribeAvgMs = stratumSamples.takeIf { it.isNotEmpty() }?.average(),
        avgLatencyMs = avg,
        minLatencyMs = min,
        maxLatencyMs = max,
        medianLatencyMs = median,
        stdDeviationMs = stdDev,
        jitterMs = jitter,
        connectionSuccessRate = successRate,
        timeoutRate = timeoutRate,
        reconnectionRate = reconnectionRate,
        stabilityScore = stabilityScore,
        sampleLatenciesMs = totalSamples,
        notes = if (successCount == 0) "All $attempts Stratum connection attempts failed or timed out (not reported as packet loss)." else "$successCount/$attempts Stratum V1 attempts verified."
      )
    }
  }
}
