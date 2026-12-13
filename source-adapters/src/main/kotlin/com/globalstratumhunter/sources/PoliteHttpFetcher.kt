package com.globalstratumhunter.sources

import com.globalstratumhunter.core.UrlSafetyValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class FetchOutcomeStatus {
  SUCCESS,
  ROBOTS_DISALLOWED,
  PROTECTED_CHALLENGE,
  RATE_LIMITED,
  UNSAFE_URL,
  HTTP_ERROR,
  NETWORK_ERROR
}

data class FetchResult(
  val url: String,
  val status: FetchOutcomeStatus,
  val httpCode: Int? = null,
  val contentType: String = "",
  val body: String = "",
  val errorMessage: String? = null
)

class RobotsTxtPolicyChecker(
  private val httpClient: OkHttpClient
) {
  private val cache = ConcurrentHashMap<String, List<String>>()

  suspend fun isAllowed(url: String): Boolean = withContext(Dispatchers.IO) {
    val uri = runCatching { URI(url) }.getOrNull() ?: return@withContext false
    val scheme = uri.scheme?.lowercase() ?: return@withContext false
    val host = uri.host?.lowercase() ?: return@withContext false
    val path = uri.rawPath.orEmpty().ifEmpty { "/" }
    val origin = "$scheme://$host"

    val disallowed = cache[origin] ?: fetchDisallowRules(origin).also { cache[origin] = it }
    disallowed.none { rule ->
      rule == "/" || (rule.isNotBlank() && path.startsWith(rule))
    }
  }

  private fun fetchDisallowRules(origin: String): List<String> {
    val robotsUrl = "$origin/robots.txt"
    if (!UrlSafetyValidator.isSafePublicHttpUrl(robotsUrl)) return emptyList()
    return runCatching {
      val req = Request.Builder()
        .url(robotsUrl)
        .header("User-Agent", USER_AGENT)
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return emptyList()
        val text = resp.body?.string().orEmpty()
        parseDisallowForWildcard(text)
      }
    }.getOrDefault(emptyList())
  }

  companion object {
    const val USER_AGENT = "GlobalStratumHunter/1.0 (Android Research; +https://bitcoin.org)"

    fun parseDisallowForWildcard(robotsTxt: String): List<String> {
      val rules = mutableListOf<String>()
      var appliesToUs = false
      for (rawLine in robotsTxt.lines()) {
        val line = rawLine.substringBefore('#').trim()
        if (line.isEmpty()) continue
        val idx = line.indexOf(':')
        if (idx <= 0) continue
        val key = line.substring(0, idx).trim().lowercase()
        val value = line.substring(idx + 1).trim()
        when (key) {
          "user-agent" -> {
            appliesToUs = value == "*" || value.equals("GlobalStratumHunter", ignoreCase = true)
          }
          "disallow" -> {
            if (appliesToUs && value.isNotEmpty()) {
              rules += value
            }
          }
        }
      }
      return rules
    }
  }
}

class PoliteHttpFetcher(
  val httpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()
) {
  private val robotsChecker = RobotsTxtPolicyChecker(httpClient)
  private val hostLastCall = ConcurrentHashMap<String, Long>()
  private val hostMutexes = ConcurrentHashMap<String, Mutex>()

  suspend fun fetch(url: String, minDelayMs: Long = 1000L, respectRobots: Boolean = true): FetchResult =
    withContext(Dispatchers.IO) {
      if (!UrlSafetyValidator.isSafePublicHttpUrl(url)) {
        return@withContext FetchResult(url, FetchOutcomeStatus.UNSAFE_URL, errorMessage = "Rejected non-public or invalid URL")
      }
      val host = runCatching { URI(url).host?.lowercase() }.getOrNull().orEmpty()
      if (host.isEmpty()) {
        return@withContext FetchResult(url, FetchOutcomeStatus.UNSAFE_URL, errorMessage = "Missing host")
      }

      if (respectRobots && !robotsChecker.isAllowed(url)) {
        return@withContext FetchResult(url, FetchOutcomeStatus.ROBOTS_DISALLOWED, errorMessage = "Disallowed by robots.txt")
      }

      val mutex = hostMutexes.getOrPut(host) { Mutex() }
      mutex.withLock {
        val elapsed = System.currentTimeMillis() - (hostLastCall[host] ?: 0L)
        if (elapsed < minDelayMs) {
          delay(minDelayMs - elapsed)
        }
        hostLastCall[host] = System.currentTimeMillis()
      }

      runCatching {
        val req = Request.Builder()
          .url(url)
          .header("User-Agent", RobotsTxtPolicyChecker.USER_AGENT)
          .header("Accept", "application/json, text/html, text/plain, application/xml, */*;q=0.8")
          .build()
        httpClient.newCall(req).execute().use { resp ->
          val code = resp.code
          val contentType = resp.header("Content-Type").orEmpty()
          val cfMitigated = resp.header("cf-mitigated")
          val body = resp.body?.string().orEmpty()

          when {
            code == 429 -> FetchResult(url, FetchOutcomeStatus.RATE_LIMITED, code, contentType, "", "HTTP 429 Rate Limited")
            cfMitigated != null || code == 403 || isChallengePage(body) ->
              FetchResult(url, FetchOutcomeStatus.PROTECTED_CHALLENGE, code, contentType, "", "Access protected or anti-bot challenge (HTTP $code)")
            !resp.isSuccessful ->
              FetchResult(url, FetchOutcomeStatus.HTTP_ERROR, code, contentType, "", "HTTP $code")
            else ->
              FetchResult(url, FetchOutcomeStatus.SUCCESS, code, contentType, body)
          }
        }
      }.getOrElse { e ->
        FetchResult(url, FetchOutcomeStatus.NETWORK_ERROR, errorMessage = e.message ?: "Network error")
      }
    }

  private fun isChallengePage(body: String): Boolean {
    if (body.length > 50_000) return false
    val lower = body.lowercase()
    return (lower.contains("cf-browser-verification") ||
      lower.contains("just a moment...") ||
      lower.contains("captcha") && lower.contains("verify you are human"))
  }
}
