package com.globalstratumhunter.sources

import com.globalstratumhunter.core.*
import com.globalstratumhunter.extractor.EndpointDeduplicator
import com.globalstratumhunter.extractor.StratumEndpointExtractor
import com.globalstratumhunter.pools.PoolClassifier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder

data class SourceAdapterBatch(
  val updatedSource: DiscoverySource,
  val pools: List<MiningPool>,
  val endpoints: List<StratumEndpoint>,
  val newlyDiscoveredSources: List<DiscoverySource>
)

object DefaultSourceCatalog {

  fun initialSources(): List<DiscoverySource> {
    val specs = listOf(
      Triple("mempool-pools", "Mempool.space Mining Pools API", "https://mempool.space/api/v1/mining/pools/1w") to SourceType.PUBLIC_API,
      Triple("blockchain-pools", "Blockchain.info Pools API", "https://api.blockchain.info/pools?timespan=5days") to SourceType.PUBLIC_API,
      Triple("miningpoolstats", "MiningPoolStats Public Directory", "https://miningpoolstats.stream/") to SourceType.MINING_DIRECTORY,
      Triple("zergpool-api", "Zergpool Public Pools API", "https://zergpool.com/api/pools") to SourceType.PUBLIC_API,
      Triple("zpool-api", "Zpool Public Status API", "https://api.zpool.ca/api/status") to SourceType.PUBLIC_API,
      Triple("ckpool-solo", "CKPool Solo (US)", "https://solo.ckpool.org/") to SourceType.POOL_WEBSITE,
      Triple("ckpool-eusolo", "CKPool Solo (EU)", "https://eusolo.ckpool.org/") to SourceType.POOL_WEBSITE,
      Triple("public-pool", "Public-Pool.io Open Source Solo", "https://web.public-pool.io/") to SourceType.POOL_WEBSITE,
      Triple("ocean-pool", "OCEAN Mining Pool", "https://ocean.xyz/") to SourceType.POOL_WEBSITE,
      Triple("braiins-pool", "Braiins Pool Docs", "https://academy.braiins.com/en/braiins-pool/getting-started/") to SourceType.POOL_WEBSITE,
      Triple("kano-pool", "KanoPool Help & Stratum Guide", "https://kano.is/index.php?k=started") to SourceType.POOL_WEBSITE,
      Triple("solohash", "SoloHash UK Solo Pool", "https://solohash.co.uk/") to SourceType.POOL_WEBSITE,
      Triple("satoshiradio", "SatoshiRadio Solo Pool", "https://pool.satoshiradio.nl/") to SourceType.POOL_WEBSITE,
      Triple("viabtc-pool", "ViaBTC Mining Pool", "https://www.viabtc.com/pool/state") to SourceType.POOL_WEBSITE,
      Triple("f2pool", "F2Pool Official", "https://www.f2pool.com/") to SourceType.POOL_WEBSITE,
      Triple("antpool", "Antpool Official", "https://www.antpool.com/") to SourceType.POOL_WEBSITE,
      Triple("mining-dutch", "Mining-Dutch Multi-Coin Pool", "https://www.mining-dutch.nl/") to SourceType.MINING_DIRECTORY,
      Triple("github-stratum-repos", "GitHub Public Stratum & Bitaxe Configs", "https://api.github.com/search/repositories?q=stratum+sha256+pool+OR+bitaxe&sort=stars&per_page=8") to SourceType.GIT_REPOSITORY,
      Triple("common-crawl-index", "Common Crawl Public Web Index", "https://index.commoncrawl.org/collinfo.json") to SourceType.COMMON_CRAWL
    )
    return specs.map { (triple, type) ->
      DiscoverySource(
        id = triple.first,
        name = triple.second,
        url = triple.third,
        sourceType = type,
        rateLimitPerMinute = if (type == SourceType.GIT_REPOSITORY) 10 else 30,
        reliabilityScore = 0.75
      )
    }
  }
}

class MultiSourceDiscoveryAdapters(
  private val fetcher: PoliteHttpFetcher = PoliteHttpFetcher(),
  private val extractor: StratumEndpointExtractor = StratumEndpointExtractor()
) {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  suspend fun querySource(
    source: DiscoverySource,
    customSearchApiKey: String = ""
  ): SourceAdapterBatch {
    val now = System.currentTimeMillis()
    return when (source.sourceType) {
      SourceType.PUBLIC_API -> handlePublicApiSource(source, now)
      SourceType.GIT_REPOSITORY -> handleGitHubSource(source, now)
      SourceType.COMMON_CRAWL -> handleCommonCrawlSource(source, now)
      SourceType.SEARCH_ENGINE -> handleSearchEngineSource(source, customSearchApiKey, now)
      SourceType.MINING_DIRECTORY,
      SourceType.POOL_WEBSITE,
      SourceType.CUSTOM_SOURCE -> handleWebsiteAndDocsSource(source, now)
    }
  }

  private suspend fun handlePublicApiSource(source: DiscoverySource, now: Long): SourceAdapterBatch {
    val res = fetcher.fetch(source.url, minDelayMs = 800L)
    if (res.status != FetchOutcomeStatus.SUCCESS) {
      return failedBatch(source, res, now)
    }

    val pools = mutableListOf<MiningPool>()
    val endpoints = mutableListOf<StratumEndpoint>()
    val newSources = mutableListOf<DiscoverySource>()

    // Mempool.space pools API: { "pools": [ { "name": "...", "link": "https://...", "slug": "..." } ] }
    if (source.url.contains("mempool.space")) {
      runCatching {
        val root = json.parseToJsonElement(res.body).jsonObject
        val arr = root["pools"]?.jsonArray.orEmpty()
        arr.forEach { el ->
          val obj = el.jsonObject
          val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@forEach
          val link = obj["link"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
          val poolId = DeterministicId.sha256("pool:${name.lowercase()}")
          val models = PoolClassifier.detectPaymentModels(name, name)
          pools += MiningPool(
            id = poolId,
            name = name,
            officialWebsite = link,
            supportedCoins = listOf("BTC"),
            supportedAlgorithms = listOf("SHA-256d"),
            paymentModels = models,
            isSoloPool = PaymentModel.SOLO in models,
            regions = emptyList(),
            connectionGuideUrl = link,
            poolApiUrl = source.url,
            evidenceUrl = source.url,
            discoveredAt = now,
            lastVerifiedAt = now
          )
          if (UrlSafetyValidator.isSafePublicHttpUrl(link)) {
            newSources += DiscoverySource(
              id = "dyn-${DeterministicId.sha256(link)}",
              name = "$name Website",
              url = link,
              sourceType = SourceType.POOL_WEBSITE,
              reliabilityScore = 0.65,
              notes = "Discovered via Mempool.space pools API"
            )
          }
        }
      }
    }

    // Generic extraction from any API JSON payload (e.g. Zergpool, Zpool, Blockchain.info)
    endpoints += extractor.extractFromContent(
      rawContent = res.body,
      contentType = res.contentType,
      sourceUrl = source.url,
      poolId = source.id,
      poolName = source.name,
      defaultCoinSymbol = "BTC",
      isSoloPool = source.name.contains("solo", ignoreCase = true)
    )

    if (source.url.contains("zergpool.com") || source.url.contains("zpool.ca")) {
      val host = URI(source.url).host?.removePrefix("api.") ?: "zergpool.com"
      val poolId = DeterministicId.sha256("pool:$host")
      pools += MiningPool(
        id = poolId,
        name = source.name.substringBefore(" Public"),
        officialWebsite = "https://$host",
        supportedCoins = listOf("BTC", "BCH", "DGB"),
        supportedAlgorithms = listOf("SHA-256", "SHA-256d"),
        paymentModels = listOf(PaymentModel.PPLNS, PaymentModel.SOLO),
        isSoloPool = true,
        regions = listOf("North America", "Europe", "Asia"),
        connectionGuideUrl = "https://$host",
        poolApiUrl = source.url,
        supportsTcp = true,
        supportsTls = true,
        evidenceUrl = source.url,
        discoveredAt = now,
        lastVerifiedAt = now
      )
    }

    val totalRecords = pools.size + endpoints.size + newSources.size
    return SourceAdapterBatch(
      updatedSource = source.copy(
        lastSuccessfulAccess = now,
        lastDiscoveryTime = now,
        apiStatus = SourceStatus.HEALTHY,
        reliabilityScore = (source.reliabilityScore * 0.7 + 0.3).coerceIn(0.1, 1.0),
        usefulRecordsCount = source.usefulRecordsCount + totalRecords,
        notes = "Fetched ${pools.size} pools, ${endpoints.size} endpoints, ${newSources.size} links"
      ),
      pools = pools,
      endpoints = EndpointDeduplicator.deduplicate(endpoints),
      newlyDiscoveredSources = newSources
    )
  }

  private suspend fun handleWebsiteAndDocsSource(source: DiscoverySource, now: Long): SourceAdapterBatch {
    val mainRes = fetcher.fetch(source.url, minDelayMs = 1100L)
    if (mainRes.status != FetchOutcomeStatus.SUCCESS) {
      return failedBatch(source, mainRes, now)
    }

    val poolId = DeterministicId.sha256("pool:${URI(source.url).host?.lowercase() ?: source.id}")
    val combinedHtml = StringBuilder(mainRes.body)
    val allEndpoints = mutableListOf<StratumEndpoint>()
    val isSoloHint = source.name.contains("solo", ignoreCase = true) ||
      source.url.contains("solo", ignoreCase = true) ||
      source.url.contains("public-pool", ignoreCase = true) ||
      source.url.contains("kano", ignoreCase = true)

    allEndpoints += extractor.extractFromContent(
      rawContent = mainRes.body,
      contentType = mainRes.contentType,
      sourceUrl = source.url,
      poolId = poolId,
      poolName = source.name,
      defaultCoinSymbol = "BTC",
      isSoloPool = isSoloHint
    )

    // Recursive discovery of public documentation / getting-started / FAQ / connection links on the same host
    val docLinks = extractSameHostDocLinks(source.url, mainRes.body).take(3)
    for (docUrl in docLinks) {
      val subRes = fetcher.fetch(docUrl, minDelayMs = 1000L)
      if (subRes.status == FetchOutcomeStatus.SUCCESS) {
        combinedHtml.append("\n").append(subRes.body)
        allEndpoints += extractor.extractFromContent(
          rawContent = subRes.body,
          contentType = subRes.contentType,
          sourceUrl = docUrl,
          poolId = poolId,
          poolName = source.name,
          defaultCoinSymbol = "BTC",
          isSoloPool = isSoloHint
        )
      }
    }

    val plainText = runCatching { Jsoup.parse(combinedHtml.toString()).text() }.getOrDefault("")
    val dedupedEndpoints = EndpointDeduplicator.deduplicate(allEndpoints)
    val paymentModels = PoolClassifier.detectPaymentModels(plainText, source.name)
    val minDiff = PoolClassifier.extractMinDifficultyHint(plainText)
    val supportedCoins = dedupedEndpoints.map { it.coinSymbol }.ifEmpty { listOf("BTC") }.distinct()
    val regions = dedupedEndpoints.mapNotNull { it.publishedRegion }.distinct()

    val pool = MiningPool(
      id = poolId,
      name = source.name.replace(" Website", ""),
      officialWebsite = source.url,
      supportedCoins = supportedCoins,
      supportedAlgorithms = listOf("SHA-256", "SHA-256d"),
      paymentModels = paymentModels,
      isSoloPool = isSoloHint || PaymentModel.SOLO in paymentModels,
      regions = regions,
      connectionGuideUrl = docLinks.firstOrNull() ?: source.url,
      minDifficultyText = minDiff,
      supportsTcp = dedupedEndpoints.any { !it.tlsRequired } || dedupedEndpoints.isEmpty(),
      supportsTls = dedupedEndpoints.any { it.tlsRequired },
      evidenceUrl = source.url,
      discoveredAt = now,
      lastVerifiedAt = now
    )

    return SourceAdapterBatch(
      updatedSource = source.copy(
        lastSuccessfulAccess = now,
        lastDiscoveryTime = now,
        apiStatus = SourceStatus.HEALTHY,
        reliabilityScore = (source.reliabilityScore * 0.7 + 0.3).coerceIn(0.1, 1.0),
        usefulRecordsCount = source.usefulRecordsCount + dedupedEndpoints.size + 1,
        notes = "Crawled main + ${docLinks.size} doc pages; extracted ${dedupedEndpoints.size} endpoints"
      ),
      pools = listOf(pool),
      endpoints = dedupedEndpoints,
      newlyDiscoveredSources = emptyList()
    )
  }

  private suspend fun handleGitHubSource(source: DiscoverySource, now: Long): SourceAdapterBatch {
    val res = fetcher.fetch(source.url, minDelayMs = 1500L)
    if (res.status != FetchOutcomeStatus.SUCCESS) {
      return failedBatch(source, res, now)
    }

    val endpoints = mutableListOf<StratumEndpoint>()
    val newSources = mutableListOf<DiscoverySource>()
    val pools = mutableListOf<MiningPool>()

    runCatching {
      val root = json.parseToJsonElement(res.body).jsonObject
      val items = root["items"]?.jsonArray.orEmpty().take(5)
      for (item in items) {
        val obj = item.jsonObject
        val fullName = obj["full_name"]?.jsonPrimitive?.contentOrNull ?: continue
        val branch = obj["default_branch"]?.jsonPrimitive?.contentOrNull ?: "main"
        val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull ?: "https://github.com/$fullName"
        val rawReadme = "https://raw.githubusercontent.com/$fullName/$branch/README.md"
        val readmeRes = fetcher.fetch(rawReadme, minDelayMs = 900L, respectRobots = false)
        if (readmeRes.status == FetchOutcomeStatus.SUCCESS) {
          val poolId = DeterministicId.sha256("gh:$fullName")
          val extracted = extractor.extractFromContent(
            rawContent = readmeRes.body,
            contentType = "text/plain",
            sourceUrl = rawReadme,
            poolId = poolId,
            poolName = fullName.substringAfter('/'),
            defaultCoinSymbol = "BTC",
            isSoloPool = readmeRes.body.contains("solo", ignoreCase = true)
          )
          endpoints += extracted
          if (extracted.isNotEmpty()) {
            pools += MiningPool(
              id = poolId,
              name = fullName.substringAfter('/'),
              officialWebsite = htmlUrl,
              supportedCoins = extracted.map { it.coinSymbol }.distinct(),
              supportedAlgorithms = listOf("SHA-256"),
              paymentModels = PoolClassifier.detectPaymentModels(readmeRes.body, fullName),
              isSoloPool = extracted.any { it.isSolo },
              regions = extracted.mapNotNull { it.publishedRegion }.distinct(),
              connectionGuideUrl = htmlUrl,
              supportsTcp = extracted.any { !it.tlsRequired },
              supportsTls = extracted.any { it.tlsRequired },
              evidenceUrl = rawReadme,
              discoveredAt = now,
              lastVerifiedAt = now
            )
          }
        }
      }
    }

    val deduped = EndpointDeduplicator.deduplicate(endpoints)
    return SourceAdapterBatch(
      updatedSource = source.copy(
        lastSuccessfulAccess = now,
        lastDiscoveryTime = now,
        apiStatus = SourceStatus.HEALTHY,
        reliabilityScore = (source.reliabilityScore * 0.7 + 0.3).coerceIn(0.1, 1.0),
        usefulRecordsCount = source.usefulRecordsCount + deduped.size,
        notes = "Inspected public GitHub READMEs; extracted ${deduped.size} endpoints"
      ),
      pools = pools,
      endpoints = deduped,
      newlyDiscoveredSources = newSources
    )
  }

  private suspend fun handleCommonCrawlSource(source: DiscoverySource, now: Long): SourceAdapterBatch {
    val collRes = fetcher.fetch(source.url, minDelayMs = 1000L)
    if (collRes.status != FetchOutcomeStatus.SUCCESS) {
      return failedBatch(source, collRes, now)
    }

    val newSources = mutableListOf<DiscoverySource>()
    runCatching {
      val arr = json.parseToJsonElement(collRes.body).jsonArray
      val cdxApi = arr.firstOrNull()?.jsonObject?.get("cdx-api")?.jsonPrimitive?.contentOrNull
      if (cdxApi != null && UrlSafetyValidator.isSafePublicHttpUrl(cdxApi)) {
        val queryUrl = "$cdxApi?url=${URLEncoder.encode("*stratum*pool*", "UTF-8")}&output=json&limit=8"
        val cdxRes = fetcher.fetch(queryUrl, minDelayMs = 1200L)
        if (cdxRes.status == FetchOutcomeStatus.SUCCESS) {
          cdxRes.body.lines().filter { it.isNotBlank() }.take(8).forEach { line ->
            runCatching {
              val row = json.parseToJsonElement(line).jsonObject
              val foundUrl = row["url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching
              if (UrlSafetyValidator.isSafePublicHttpUrl(foundUrl)) {
                newSources += DiscoverySource(
                  id = "cc-${DeterministicId.sha256(foundUrl)}",
                  name = URI(foundUrl).host ?: "CommonCrawl Host",
                  url = foundUrl,
                  sourceType = SourceType.POOL_WEBSITE,
                  reliabilityScore = 0.55,
                  notes = "Discovered via Common Crawl CDX index"
                )
              }
            }
          }
        }
      }
    }

    return SourceAdapterBatch(
      updatedSource = source.copy(
        lastSuccessfulAccess = now,
        lastDiscoveryTime = now,
        apiStatus = SourceStatus.HEALTHY,
        reliabilityScore = (source.reliabilityScore * 0.7 + 0.3).coerceIn(0.1, 1.0),
        usefulRecordsCount = source.usefulRecordsCount + newSources.size,
        notes = "Indexed ${newSources.size} candidate pool documentation URLs from Common Crawl"
      ),
      pools = emptyList(),
      endpoints = emptyList(),
      newlyDiscoveredSources = newSources
    )
  }

  private suspend fun handleSearchEngineSource(
    source: DiscoverySource,
    customSearchApiKey: String,
    now: Long
  ): SourceAdapterBatch {
    if (customSearchApiKey.isBlank()) {
      return SourceAdapterBatch(
        updatedSource = source.copy(
          lastDiscoveryTime = now,
          apiStatus = SourceStatus.DEGRADED,
          notes = "Optional web search API key not configured; continuing with direct public adapters"
        ),
        pools = emptyList(),
        endpoints = emptyList(),
        newlyDiscoveredSources = emptyList()
      )
    }
    // Custom search provider support when user configures key in Settings
    val res = fetcher.fetch(source.url, minDelayMs = 1200L)
    return if (res.status == FetchOutcomeStatus.SUCCESS) {
      val extracted = extractor.extractFromContent(
        rawContent = res.body,
        contentType = res.contentType,
        sourceUrl = source.url,
        poolId = source.id,
        poolName = source.name
      )
      SourceAdapterBatch(
        updatedSource = source.copy(
          lastSuccessfulAccess = now,
          lastDiscoveryTime = now,
          apiStatus = SourceStatus.HEALTHY,
          usefulRecordsCount = source.usefulRecordsCount + extracted.size
        ),
        pools = emptyList(),
        endpoints = extracted,
        newlyDiscoveredSources = emptyList()
      )
    } else {
      failedBatch(source, res, now)
    }
  }

  private fun extractSameHostDocLinks(baseUrl: String, html: String): List<String> {
    val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
    val baseHost = baseUri.host?.lowercase() ?: return emptyList()
    val docTokens = listOf("start", "connect", "help", "faq", "guide", "doc", "stratum", "pool", "solo", "status", "api")

    return runCatching {
      val doc = Jsoup.parse(html, baseUrl)
      doc.select("a[href]")
        .mapNotNull { it.absUrl("href").trim().takeIf { u -> u.isNotBlank() } }
        .filter { candidate ->
          UrlSafetyValidator.isSafePublicHttpUrl(candidate) &&
            runCatching { URI(candidate).host?.lowercase() == baseHost }.getOrDefault(false) &&
            candidate.trimEnd('/') != baseUrl.trimEnd('/') &&
            docTokens.any { token -> candidate.lowercase().contains(token) }
        }
        .distinct()
    }.getOrDefault(emptyList())
  }

  private fun failedBatch(source: DiscoverySource, res: FetchResult, now: Long): SourceAdapterBatch {
    val status = when (res.status) {
      FetchOutcomeStatus.PROTECTED_CHALLENGE, FetchOutcomeStatus.ROBOTS_DISALLOWED -> SourceStatus.BLOCKED_PROTECTED
      FetchOutcomeStatus.RATE_LIMITED -> SourceStatus.RATE_LIMITED
      FetchOutcomeStatus.HTTP_ERROR -> SourceStatus.DEGRADED
      else -> SourceStatus.UNREACHABLE
    }
    return SourceAdapterBatch(
      updatedSource = source.copy(
        lastDiscoveryTime = now,
        apiStatus = status,
        reliabilityScore = (source.reliabilityScore * 0.85).coerceAtLeast(0.1),
        notes = res.errorMessage ?: status.name
      ),
      pools = emptyList(),
      endpoints = emptyList(),
      newlyDiscoveredSources = emptyList()
    )
  }
}
