package com.globalstratumhunter.backend

import com.globalstratumhunter.core.DiscoverySource
import com.globalstratumhunter.core.StratumEndpoint
import com.globalstratumhunter.core.UrlSafetyValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class BackendSnapshotResponse(
  val generatedAt: Long = 0L,
  val sources: List<DiscoverySource> = emptyList(),
  val endpoints: List<StratumEndpoint> = emptyList()
)

/**
 * Optional independent backend client.
 * Not required for Android local discovery or benchmarking.
 * Protects against SSRF by validating the configured base URL before network calls.
 */
class OptionalBackendClient(
  private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .build()
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun fetchAggregatedSnapshot(baseUrl: String): Result<BackendSnapshotResponse> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trim().trimEnd('/')
      require(cleanBase.isNotEmpty()) { "Backend URL is not configured" }
      require(UrlSafetyValidator.isSafePublicHttpUrl(cleanBase)) {
        "Blocked unsafe or private backend URL (SSRF guard)"
      }
      val snapshotUrl = "$cleanBase/api/v1/stratum/snapshot"
      val req = Request.Builder()
        .url(snapshotUrl)
        .header("Accept", "application/json")
        .header("User-Agent", "GlobalStratumHunter-Android/1.0")
        .build()
      httpClient.newCall(req).execute().use { response ->
        if (!response.isSuccessful) {
          throw IllegalStateException("Backend HTTP ${response.code}")
        }
        val body = response.body?.string() ?: throw IllegalStateException("Empty backend body")
        json.decodeFromString<BackendSnapshotResponse>(body)
      }
    }
  }
}
