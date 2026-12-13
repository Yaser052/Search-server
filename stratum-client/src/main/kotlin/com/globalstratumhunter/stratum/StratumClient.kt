package com.globalstratumhunter.stratum

import com.globalstratumhunter.core.UrlSafetyValidator
import com.globalstratumhunter.core.ValidationStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class StratumVersion {
  STRATUM_V1,
  STRATUM_V2_PLANNED
}

data class StratumProbeOutcome(
  val hostname: String,
  val port: Int,
  val useTls: Boolean,
  val resolvedIps: List<String> = emptyList(),
  val dnsTimeMs: Double? = null,
  val tcpTimeMs: Double? = null,
  val tlsTimeMs: Double? = null,
  val stratumSubscribeTimeMs: Double? = null,
  val totalLatencyMs: Double? = null,
  val tlsHandshakeOk: Boolean = false,
  val tlsCertVerified: Boolean = false,
  val tlsSubject: String? = null,
  val tlsIssuer: String? = null,
  val tlsValidUntil: Long? = null,
  val stratumResponseReceived: Boolean = false,
  val stratumVerified: Boolean = false,
  val rawBanner: String? = null,
  val extranonce1: String? = null,
  val minDifficulty: Double? = null,
  val stageReached: ValidationStage = ValidationStage.UNVERIFIED,
  val timedOut: Boolean = false,
  val errorMessage: String? = null
)

interface StratumProtocolClient {
  val version: StratumVersion
  suspend fun probeSubscribe(
    hostname: String,
    port: Int,
    useTls: Boolean,
    connectTimeoutMs: Int = 5000,
    readTimeoutMs: Int = 5000
  ): StratumProbeOutcome
}

/**
 * Real Stratum V1 TCP/TLS client implementing JSON-RPC line framing and `mining.subscribe` verification.
 * Never sends `mining.authorize` or `mining.submit` during discovery or validation.
 */
class StratumV1Client : StratumProtocolClient {
  override val version: StratumVersion = StratumVersion.STRATUM_V1
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  override suspend fun probeSubscribe(
    hostname: String,
    port: Int,
    useTls: Boolean,
    connectTimeoutMs: Int,
    readTimeoutMs: Int
  ): StratumProbeOutcome = withContext(Dispatchers.IO) {
    val dnsStart = System.nanoTime()
    val addresses = try {
      InetAddress.getAllByName(hostname).toList()
    } catch (e: Exception) {
      return@withContext StratumProbeOutcome(
        hostname = hostname,
        port = port,
        useTls = useTls,
        stageReached = ValidationStage.OFFLINE,
        errorMessage = "DNS resolution failed: ${e.message}"
      )
    }
    val dnsMs = (System.nanoTime() - dnsStart) / 1_000_000.0
    val safeAddresses = addresses.filter { UrlSafetyValidator.isSafeResolvedAddress(it) }
    if (safeAddresses.isEmpty()) {
      return@withContext StratumProbeOutcome(
        hostname = hostname,
        port = port,
        useTls = useTls,
        resolvedIps = addresses.mapNotNull { it.hostAddress },
        dnsTimeMs = dnsMs,
        stageReached = ValidationStage.UNSUPPORTED_PROTOCOL,
        errorMessage = "Resolved to private/loopback address; blocked by safety policy"
      )
    }

    val resolvedIps = safeAddresses.mapNotNull { it.hostAddress }.distinct()
    val targetAddr = safeAddresses.first()
    var plainSocket: Socket? = null
    var activeSocket: Socket? = null

    try {
      val tcpStart = System.nanoTime()
      plainSocket = Socket().apply {
        soTimeout = readTimeoutMs
        connect(InetSocketAddress(targetAddr, port), connectTimeoutMs)
      }
      val tcpMs = (System.nanoTime() - tcpStart) / 1_000_000.0

      var tlsMs: Double? = null
      var tlsHandshakeOk = false
      var tlsCertVerified = false
      var tlsSubject: String? = null
      var tlsIssuer: String? = null
      var tlsValidUntil: Long? = null

      if (useTls) {
        val tlsStart = System.nanoTime()
        val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val sslSocket = (sslFactory.createSocket(plainSocket, hostname, port, true) as SSLSocket).apply {
          soTimeout = readTimeoutMs
          useClientMode = true
          startHandshake()
        }
        tlsMs = (System.nanoTime() - tlsStart) / 1_000_000.0
        tlsHandshakeOk = true

        val session = sslSocket.session
        val hostnameVerified = HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)
        val x509 = session.peerCertificates?.firstOrNull() as? X509Certificate
        tlsSubject = x509?.subjectX500Principal?.name
        tlsIssuer = x509?.issuerX500Principal?.name
        tlsValidUntil = x509?.notAfter?.time
        val certValidNow = runCatching { x509?.checkValidity(); true }.getOrDefault(false)
        tlsCertVerified = hostnameVerified && certValidNow
        activeSocket = sslSocket
      } else {
        activeSocket = plainSocket
      }

      val writer = BufferedWriter(OutputStreamWriter(activeSocket.getOutputStream(), Charsets.UTF_8))
      val reader = BufferedReader(InputStreamReader(activeSocket.getInputStream(), Charsets.UTF_8))

      val subStart = System.nanoTime()
      val subscribePayload = """{"id":1,"method":"mining.subscribe","params":["GlobalStratumHunter/1.0"]}""" + "\n"
      writer.write(subscribePayload)
      writer.flush()

      val lines = mutableListOf<String>()
      var parsed: StratumParseResult? = null
      // Read up to 4 JSON-RPC lines within readTimeout
      for (i in 0 until 4) {
        val line = try {
          reader.readLine()
        } catch (_: SocketTimeoutException) {
          if (lines.isEmpty()) throw SocketTimeoutException("Stratum subscribe timed out")
          null
        } ?: break

        if (line.isNotBlank()) {
          lines += line
          val attemptParse = parseStratumLines(lines)
          if (attemptParse.stratumVerified) {
            parsed = attemptParse
            break
          }
          parsed = attemptParse
        }
      }

      val subMs = (System.nanoTime() - subStart) / 1_000_000.0
      val totalMs = tcpMs + (tlsMs ?: 0.0) + subMs

      if (lines.isEmpty()) {
        return@withContext StratumProbeOutcome(
          hostname = hostname,
          port = port,
          useTls = useTls,
          resolvedIps = resolvedIps,
          dnsTimeMs = dnsMs,
          tcpTimeMs = tcpMs,
          tlsTimeMs = tlsMs,
          tlsHandshakeOk = tlsHandshakeOk,
          tlsCertVerified = tlsCertVerified,
          tlsSubject = tlsSubject,
          tlsIssuer = tlsIssuer,
          tlsValidUntil = tlsValidUntil,
          stageReached = if (useTls && tlsCertVerified) ValidationStage.TLS_CERT_VERIFIED
          else if (useTls && tlsHandshakeOk) ValidationStage.TLS_HANDSHAKE_OK
          else ValidationStage.TCP_REACHABLE,
          errorMessage = "Socket closed without Stratum response"
        )
      }

      val finalParse = parsed ?: parseStratumLines(lines)
      val stage = when {
        finalParse.stratumVerified -> ValidationStage.STRATUM_VERIFIED
        finalParse.stratumResponseReceived -> ValidationStage.STRATUM_RESPONSE_RECEIVED
        else -> ValidationStage.UNSUPPORTED_PROTOCOL
      }

      StratumProbeOutcome(
        hostname = hostname,
        port = port,
        useTls = useTls,
        resolvedIps = resolvedIps,
        dnsTimeMs = dnsMs,
        tcpTimeMs = tcpMs,
        tlsTimeMs = tlsMs,
        stratumSubscribeTimeMs = subMs,
        totalLatencyMs = totalMs,
        tlsHandshakeOk = tlsHandshakeOk,
        tlsCertVerified = tlsCertVerified,
        tlsSubject = tlsSubject,
        tlsIssuer = tlsIssuer,
        tlsValidUntil = tlsValidUntil,
        stratumResponseReceived = finalParse.stratumResponseReceived,
        stratumVerified = finalParse.stratumVerified,
        rawBanner = lines.joinToString("\n").take(500),
        extranonce1 = finalParse.extranonce1,
        minDifficulty = finalParse.minDifficulty,
        stageReached = stage,
        errorMessage = if (!finalParse.stratumVerified) finalParse.reason else null
      )
    } catch (e: SocketTimeoutException) {
      StratumProbeOutcome(
        hostname = hostname,
        port = port,
        useTls = useTls,
        resolvedIps = resolvedIps,
        dnsTimeMs = dnsMs,
        stageReached = ValidationStage.OFFLINE,
        timedOut = true,
        errorMessage = "Connection/Stratum timeout: ${e.message}"
      )
    } catch (e: SSLException) {
      StratumProbeOutcome(
        hostname = hostname,
        port = port,
        useTls = useTls,
        resolvedIps = resolvedIps,
        dnsTimeMs = dnsMs,
        stageReached = ValidationStage.TCP_REACHABLE,
        errorMessage = "TLS handshake/certificate error: ${e.message}"
      )
    } catch (e: Exception) {
      StratumProbeOutcome(
        hostname = hostname,
        port = port,
        useTls = useTls,
        resolvedIps = resolvedIps,
        dnsTimeMs = dnsMs,
        stageReached = ValidationStage.OFFLINE,
        errorMessage = e.message ?: "Connection failed"
      )
    } finally {
      runCatching { activeSocket?.close() }
      runCatching { plainSocket?.close() }
    }
  }

  data class StratumParseResult(
    val stratumResponseReceived: Boolean,
    val stratumVerified: Boolean,
    val extranonce1: String? = null,
    val minDifficulty: Double? = null,
    val reason: String? = null
  )

  fun parseStratumLines(lines: List<String>): StratumParseResult {
    var receivedJson = false
    var verified = false
    var extranonce1: String? = null
    var minDiff: Double? = null
    var errorDetail: String? = null

    for (line in lines) {
      val trimmed = line.trim()
      if (!trimmed.startsWith("{")) continue
      val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull() ?: continue
      receivedJson = true

      // Check mining.subscribe response (id == 1, non-null result array)
      val idVal = obj["id"]?.jsonPrimitive?.intOrNull
      val resultEl = obj["result"]
      val errorEl = obj["error"]

      if (idVal == 1 && resultEl != null && resultEl !is JsonNull) {
        if (resultEl is JsonArray && resultEl.size >= 2) {
          verified = true
          extranonce1 = resultEl.getOrNull(1)?.jsonPrimitive?.contentOrNull
        } else if (resultEl is JsonPrimitive && resultEl.booleanOrNull == true) {
          verified = true
        }
      }

      if (errorEl != null && errorEl !is JsonNull) {
        errorDetail = "Stratum error response: $errorEl"
      }

      // Check Stratum notifications sent immediately by some pools
      val method = obj["method"]?.jsonPrimitive?.contentOrNull
      if (method == "mining.set_difficulty") {
        val diff = obj["params"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull
        if (diff != null) minDiff = diff
      } else if (method == "mining.notify") {
        // Server emitted valid Stratum mining job notification
        if (obj["params"] is JsonArray) verified = true
      }
    }

    return StratumParseResult(
      stratumResponseReceived = receivedJson,
      stratumVerified = verified,
      extranonce1 = extranonce1,
      minDifficulty = minDiff,
      reason = if (!receivedJson) "Non-JSON response (unsupported protocol)" else errorDetail ?: "Invalid mining.subscribe result"
    )
  }
}

/**
 * Modular extension interface for Stratum V2 (Noise NX + binary framing) when documented & enabled.
 */
class StratumV2ModularAdapter : StratumProtocolClient {
  override val version: StratumVersion = StratumVersion.STRATUM_V2_PLANNED

  override suspend fun probeSubscribe(
    hostname: String,
    port: Int,
    useTls: Boolean,
    connectTimeoutMs: Int,
    readTimeoutMs: Int
  ): StratumProbeOutcome = StratumProbeOutcome(
    hostname = hostname,
    port = port,
    useTls = useTls,
    stageReached = ValidationStage.UNSUPPORTED_PROTOCOL,
    errorMessage = "Stratum V2 binary Noise handshake requires server static public key"
  )
}
