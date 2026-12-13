package com.globalstratumhunter.validator

import com.globalstratumhunter.core.EndpointCategory
import com.globalstratumhunter.core.StratumEndpoint
import com.globalstratumhunter.core.ValidationStage
import com.globalstratumhunter.stratum.StratumProtocolClient
import com.globalstratumhunter.stratum.StratumV1Client
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class EndpointValidator(
  private val stratumClient: StratumProtocolClient = StratumV1Client(),
  maxConcurrency: Int = 6
) {
  private val semaphore = Semaphore(maxConcurrency)

  suspend fun validateEndpoint(endpoint: StratumEndpoint): StratumEndpoint = semaphore.withPermit {
    val outcome = stratumClient.probeSubscribe(
      hostname = endpoint.hostname,
      port = endpoint.port,
      useTls = endpoint.tlsRequired,
      connectTimeoutMs = 5000,
      readTimeoutMs = 5000
    )

    val category = when (outcome.stageReached) {
      ValidationStage.STRATUM_VERIFIED -> EndpointCategory.VERIFIED
      ValidationStage.OFFLINE -> EndpointCategory.OFFLINE
      ValidationStage.UNSUPPORTED_PROTOCOL -> EndpointCategory.INACCESSIBLE
      ValidationStage.DISCOVERED, ValidationStage.UNVERIFIED -> EndpointCategory.PUBLIC_DISCOVERED
      else -> EndpointCategory.INACCESSIBLE
    }

    endpoint.copy(
      validationStage = outcome.stageReached,
      endpointCategory = category,
      lastVerifiedDate = System.currentTimeMillis(),
      resolvedIps = outcome.resolvedIps.ifEmpty { endpoint.resolvedIps },
      tlsSubject = outcome.tlsSubject ?: endpoint.tlsSubject,
      tlsIssuer = outcome.tlsIssuer ?: endpoint.tlsIssuer,
      tlsValidUntil = outcome.tlsValidUntil ?: endpoint.tlsValidUntil,
      stratumBanner = outcome.rawBanner ?: endpoint.stratumBanner,
      extranonce1 = outcome.extranonce1 ?: endpoint.extranonce1,
      minDifficulty = outcome.minDifficulty ?: endpoint.minDifficulty,
      lastTcpLatencyMs = outcome.tcpTimeMs ?: endpoint.lastTcpLatencyMs,
      lastTlsLatencyMs = outcome.tlsTimeMs ?: endpoint.lastTlsLatencyMs,
      lastStratumLatencyMs = outcome.stratumSubscribeTimeMs ?: endpoint.lastStratumLatencyMs,
      lastError = outcome.errorMessage
    )
  }

  suspend fun validateBatch(
    endpoints: List<StratumEndpoint>,
    onProgress: suspend (completed: Int, total: Int, updated: StratumEndpoint) -> Unit = { _, _, _ -> }
  ): List<StratumEndpoint> = coroutineScope {
    var done = 0
    val total = endpoints.size
    endpoints.map { ep ->
      async {
        val updated = validateEndpoint(ep)
        done++
        onProgress(done, total, updated)
        updated
      }
    }.awaitAll()
  }
}
