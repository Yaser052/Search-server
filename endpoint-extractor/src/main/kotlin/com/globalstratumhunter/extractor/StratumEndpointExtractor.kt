package com.globalstratumhunter.extractor

import com.globalstratumhunter.core.*
import org.jsoup.Jsoup
import java.net.Inet6Address
import java.net.InetAddress

class StratumEndpointExtractor {

  private val explicitStratumRegex = Regex(
    """(?i)\b(stratum\+tcp|stratum\+ssl|stratum\+tls|stratum)://(\[[0-9a-fA-F:]+]|[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}\.?|(?:\d{1,3}\.){3}\d{1,3}):(\d{2,5})\b"""
  )

  private val contextualHostPortRegex = Regex(
    """(?i)(?:\b|(?<=\s))(\[[0-9a-fA-F:]+]|[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+\.[a-zA-Z]{2,}\.?|(?:\d{1,3}\.){3}\d{1,3}):(\d{2,5})\b"""
  )

  // Multilingual mining context keywords (EN, AR, ZH, RU, ES, DE, FR)
  private val miningContextKeywords = listOf(
    "stratum", "mining", "miner", "pool", "solo", "sha256", "sha-256", "bitaxe", "asic",
    "worker", "port", "host", "server", "ssl", "tls", "tcp", "vardiff", "diff",
    "تعدين", "ستراتوم", "خادم", "منفذ", "مجمع", "منفرد",
    "矿池", "挖矿", "端口", "服务器", "майнинг", "пул", "сервер", "порт", "minería", "servidor"
  )

  private val nonMiningHostSuffixes = listOf(
    ".png", ".jpg", ".jpeg", ".svg", ".css", ".js", ".woff", ".woff2", ".ico", ".gif", ".webp"
  )

  private val coinHints = mapOf(
    "BTC" to listOf("btc", "bitcoin", "sha256", "sha-256"),
    "BCH" to listOf("bch", "bitcoin cash", "bitcoincash"),
    "BSV" to listOf("bsv", "bitcoin sv", "bitcoinsv"),
    "XEC" to listOf("xec", "ecash"),
    "DGB" to listOf("dgb", "digibyte"),
    "NMC" to listOf("nmc", "namecoin"),
    "PPC" to listOf("ppc", "peercoin"),
    "FB" to listOf("fractal", "fb ")
  )

  fun extractFromContent(
    rawContent: String,
    contentType: String,
    sourceUrl: String,
    poolId: String,
    poolName: String,
    defaultCoinSymbol: String = "BTC",
    isSoloPool: Boolean = false
  ): List<StratumEndpoint> {
    if (rawContent.isBlank()) return emptyList()

    val searchableBlocks = mutableListOf<String>()
    if (contentType.contains("html", ignoreCase = true) || rawContent.trimStart().startsWith("<")) {
      val doc = Jsoup.parse(rawContent, sourceUrl)
      doc.select("code, pre, td, th, li, p, div, span, a, input[value]").forEach { el ->
        val txt = el.text().trim()
        if (txt.isNotEmpty() && txt.length <= 600) searchableBlocks += txt
        val valAttr = el.attr("value").trim()
        if (valAttr.isNotEmpty()) searchableBlocks += valAttr
      }
      // Also inspect inline JSON/config scripts for stratum URIs
      doc.select("script").forEach { script ->
        val data = script.data()
        if (data.contains("stratum", ignoreCase = true)) {
          searchableBlocks += data
        }
      }
      if (searchableBlocks.isEmpty()) searchableBlocks += doc.text()
    } else {
      searchableBlocks += rawContent.lines().chunked(4).map { it.joinToString(" ") }
    }

    val results = mutableListOf<StratumEndpoint>()
    val now = System.currentTimeMillis()

    for (block in searchableBlocks) {
      // 1. Explicit stratum*://host:port matches (highest confidence)
      explicitStratumRegex.findAll(block).forEach { match ->
        val scheme = match.groupValues[1].lowercase()
        val rawHost = match.groupValues[2]
        val port = match.groupValues[3].toIntOrNull() ?: return@forEach
        if (port !in 1..65535) return@forEach
        if (isInvalidHost(rawHost)) return@forEach

        val protocol = when (scheme) {
          "stratum+ssl" -> ProtocolType.STRATUM_SSL
          "stratum+tls" -> ProtocolType.STRATUM_TLS
          "stratum" -> ProtocolType.STRATUM_GENERIC
          else -> ProtocolType.STRATUM_TCP
        }
        val tlsRequired = protocol == ProtocolType.STRATUM_SSL || protocol == ProtocolType.STRATUM_TLS
        val evidence = snippetAround(block, match.range.first, match.range.last)
        val normalizedHost = normalizeHostname(rawHost)
        val geo = RegionClassifier.classifyFromPublishedMetadata(normalizedHost, evidenceText = evidence)
        val coin = detectCoinSymbol(evidence, defaultCoinSymbol)
        val id = EndpointDeduplicator.buildId(normalizedHost, port, protocol, poolId)

        results += StratumEndpoint(
          id = id,
          hostname = normalizedHost,
          port = port,
          protocol = protocol,
          tlsRequired = tlsRequired,
          coinSymbol = coin,
          algorithm = "SHA-256",
          poolId = poolId,
          poolName = poolName,
          isSolo = isSoloPool || evidence.contains("solo", ignoreCase = true),
          publishedRegion = geo.publishedLabel,
          continent = geo.continent,
          countryCode = geo.countryCode,
          isApproxGeolocation = true,
          sourceUrl = sourceUrl,
          discoveryDate = now,
          evidenceText = evidence,
          confidence = 0.96,
          validationStage = ValidationStage.DISCOVERED,
          endpointCategory = EndpointCategory.PUBLIC_DISCOVERED
        )
      }

      // 2. Contextual host:port matches (only when mining keywords are nearby in the block)
      val lowerBlock = block.lowercase()
      val hasMiningContext = miningContextKeywords.any { lowerBlock.contains(it) }
      if (hasMiningContext) {
        contextualHostPortRegex.findAll(block).forEach { match ->
          // Skip if preceded by http:// or https://
          val startIdx = match.range.first
          val prefix = if (startIdx >= 8) block.substring(startIdx - 8, startIdx).lowercase() else block.substring(0, startIdx).lowercase()
          if (prefix.endsWith("http://") || prefix.endsWith("https://") || prefix.endsWith("://")) {
            return@forEach
          }

          val rawHost = match.groupValues[1]
          val port = match.groupValues[2].toIntOrNull() ?: return@forEach
          if (port !in 1024..65535 && port != 443 && port != 80 && port != 3333) return@forEach
          if (port == 80 || port == 443) return@forEach // Avoid normal HTTP/HTTPS web links unless explicit stratum://
          if (isInvalidHost(rawHost)) return@forEach

          val evidence = snippetAround(block, match.range.first, match.range.last)
          val tlsRequired = evidence.contains("ssl", ignoreCase = true) || evidence.contains("tls", ignoreCase = true)
          val protocol = if (tlsRequired) ProtocolType.STRATUM_TLS else ProtocolType.HOST_PORT
          val normalizedHost = normalizeHostname(rawHost)
          val geo = RegionClassifier.classifyFromPublishedMetadata(normalizedHost, evidenceText = evidence)
          val coin = detectCoinSymbol(evidence, defaultCoinSymbol)
          val id = EndpointDeduplicator.buildId(normalizedHost, port, protocol, poolId)

          results += StratumEndpoint(
            id = id,
            hostname = normalizedHost,
            port = port,
            protocol = protocol,
            tlsRequired = tlsRequired,
            coinSymbol = coin,
            algorithm = "SHA-256",
            poolId = poolId,
            poolName = poolName,
            isSolo = isSoloPool || evidence.contains("solo", ignoreCase = true),
            publishedRegion = geo.publishedLabel,
            continent = geo.continent,
            countryCode = geo.countryCode,
            isApproxGeolocation = true,
            sourceUrl = sourceUrl,
            discoveryDate = now,
            evidenceText = evidence,
            confidence = 0.78,
            validationStage = ValidationStage.DISCOVERED,
            endpointCategory = EndpointCategory.PUBLIC_DISCOVERED
          )
        }
      }
    }

    return EndpointDeduplicator.deduplicate(results)
  }

  private fun isInvalidHost(host: String): Boolean {
    val clean = host.trim().lowercase().removePrefix("[").removeSuffix("]")
    if (clean.length < 3) return true
    if (clean == "localhost" || clean == "0.0.0.0" || clean == "127.0.0.1" || clean == "example.com") return true
    if (nonMiningHostSuffixes.any { clean.endsWith(it) }) return true
    if (clean.startsWith("192.168.") || clean.startsWith("10.") || clean.startsWith("127.")) return true
    return false
  }

  private fun snippetAround(text: String, start: Int, end: Int): String {
    val s = (start - 50).coerceAtLeast(0)
    val e = (end + 70).coerceAtMost(text.length)
    return text.substring(s, e).replace(Regex("""\s+"""), " ").trim()
  }

  private fun detectCoinSymbol(evidence: String, fallback: String): String {
    val lower = evidence.lowercase()
    for ((symbol, hints) in coinHints) {
      if (hints.any { Regex("""\b${Regex.escape(it.trim())}\b""").containsMatchIn(lower) }) {
        return symbol
      }
    }
    return fallback
  }

  companion object {
    fun normalizeHostname(raw: String): String {
      val trimmed = raw.trim().lowercase().trimEnd('.')
      val unwrapped = trimmed.removePrefix("[").removeSuffix("]")
      // Canonicalize literal IPv6 addresses without altering DNS names
      if (unwrapped.contains(":")) {
        runCatching {
          val addr = InetAddress.getByName(unwrapped)
          if (addr is Inet6Address) return addr.hostAddress ?: unwrapped
        }
      }
      return unwrapped
    }
  }
}

object EndpointDeduplicator {

  fun buildId(hostname: String, port: Int, protocol: ProtocolType, poolId: String): String {
    val normalizedHost = StratumEndpointExtractor.normalizeHostname(hostname)
    // Different ports and distinct hostnames are NEVER merged into one endpoint.
    return DeterministicId.sha256("$normalizedHost|$port|${protocol.name}|$poolId")
  }

  fun deduplicate(endpoints: List<StratumEndpoint>): List<StratumEndpoint> {
    val grouped = linkedMapOf<String, StratumEndpoint>()
    for (ep in endpoints) {
      val normalizedHost = StratumEndpointExtractor.normalizeHostname(ep.hostname)
      val key = buildId(normalizedHost, ep.port, ep.protocol, ep.poolId)
      val normalizedEp = ep.copy(id = key, hostname = normalizedHost)
      val existing = grouped[key]
      if (existing == null) {
        grouped[key] = normalizedEp
      } else {
        grouped[key] = existing.copy(
          confidence = maxOf(existing.confidence, normalizedEp.confidence),
          discoveryDate = minOf(existing.discoveryDate, normalizedEp.discoveryDate),
          isSolo = existing.isSolo || normalizedEp.isSolo,
          tlsRequired = existing.tlsRequired || normalizedEp.tlsRequired,
          publishedRegion = existing.publishedRegion ?: normalizedEp.publishedRegion,
          continent = if (existing.continent != GeoContinent.UNKNOWN) existing.continent else normalizedEp.continent,
          countryCode = existing.countryCode ?: normalizedEp.countryCode,
          evidenceText = if (normalizedEp.confidence > existing.confidence) normalizedEp.evidenceText else existing.evidenceText
        )
      }
    }
    return grouped.values.toList()
  }
}
