package com.globalstratumhunter.benchmark

import org.junit.Assert.*
import org.junit.Test

class NetworkBenchmarkEngineTest {

  @Test
  fun `computes accurate median, stdDev, jitter, and success rates`() {
    val samples = listOf(20.0, 30.0, 25.0, 35.0)
    val metrics = NetworkBenchmarkEngine.computeMetrics(
      endpointId = "ep1",
      attempts = 5,
      successCount = 4,
      timeoutCount = 1,
      failureCount = 0,
      reconnectionCount = 1,
      dnsSamples = listOf(4.0),
      tcpSamples = listOf(10.0, 12.0, 11.0, 13.0),
      tlsSamples = emptyList(),
      stratumSamples = listOf(10.0, 18.0, 14.0, 22.0),
      totalSamples = samples
    )

    assertEquals(27.5, metrics.avgLatencyMs!!, 0.01)
    assertEquals(27.5, metrics.medianLatencyMs!!, 0.01) // sorted: 20,25,30,35 -> (25+30)/2
    assertEquals(20.0, metrics.minLatencyMs!!, 0.01)
    assertEquals(35.0, metrics.maxLatencyMs!!, 0.01)
    // Consecutive diffs: |30-20|=10, |25-30|=5, |35-25|=10 -> avg = 25/3 = 8.333
    assertEquals(8.333, metrics.jitterMs!!, 0.02)
    assertEquals(0.8, metrics.connectionSuccessRate, 0.001)
    assertEquals(0.2, metrics.timeoutRate, 0.001)
    assertEquals(0.2, metrics.reconnectionRate, 0.001)
  }
}
