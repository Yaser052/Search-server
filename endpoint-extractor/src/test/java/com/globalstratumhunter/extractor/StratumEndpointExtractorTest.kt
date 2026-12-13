package com.globalstratumhunter.extractor

import com.globalstratumhunter.core.ProtocolType
import com.globalstratumhunter.core.UrlSafetyValidator
import org.junit.Assert.*
import org.junit.Test

class StratumEndpointExtractorTest {

  private val extractor = StratumEndpointExtractor()

  @Test
  fun `extracts explicit and multilingual contextual stratum endpoints without inventing ports`() {
    val html = """
      <html><body>
        <p>Connect your Bitaxe miner to <code>stratum+tcp://EU.ExamplePool.org:3333</code></p>
        <p>TLS port: <code>stratum+ssl://us-east.examplepool.org:4443</code></p>
        <p>خادم التعدين المنفرد ستراتوم منفذ: solo.examplepool.org:3334</p>
        <p>IPv6 mining endpoint: stratum+tcp://[2001:0db8:0000:0000:0000:0000:0000:0001]:3335</p>
        <a href="https://docs.examplepool.org:8443/help">Help</a>
      </body></html>
    """.trimIndent()

    val endpoints = extractor.extractFromContent(
      rawContent = html,
      contentType = "text/html",
      sourceUrl = "https://examplepool.org/start",
      poolId = "pool-1",
      poolName = "ExamplePool",
      defaultCoinSymbol = "BTC",
      isSoloPool = false
    )

    assertEquals(4, endpoints.size)
    assertTrue(endpoints.any { it.hostname == "eu.examplepool.org" && it.port == 3333 && it.protocol == ProtocolType.STRATUM_TCP })
    assertTrue(endpoints.any { it.hostname == "us-east.examplepool.org" && it.port == 4443 && it.tlsRequired })
    assertTrue(endpoints.any { it.hostname == "solo.examplepool.org" && it.port == 3334 && it.isSolo })
    assertTrue(endpoints.any { it.port == 3335 && it.hostname.contains("2001:db8") })
  }

  @Test
  fun `deduplication preserves distinct ports on same host`() {
    val text = "stratum+tcp://POOL.test.org:3333 and stratum+tcp://pool.test.org.:3334 and stratum+tcp://pool.test.org:3333"
    val endpoints = extractor.extractFromContent(
      rawContent = text,
      contentType = "text/plain",
      sourceUrl = "https://test.org",
      poolId = "p1",
      poolName = "TestPool"
    )
    assertEquals(2, endpoints.size)
    assertTrue(endpoints.map { it.port }.containsAll(listOf(3333, 3334)))
  }

  @Test
  fun `ssrf validator rejects private loopback and metadata URLs`() {
    assertFalse(UrlSafetyValidator.isSafePublicHttpUrl("http://127.0.0.1:8080/api"))
    assertFalse(UrlSafetyValidator.isSafePublicHttpUrl("http://169.254.169.254/latest/meta-data"))
    assertFalse(UrlSafetyValidator.isSafePublicHttpUrl("http://192.168.1.10/status"))
    assertFalse(UrlSafetyValidator.isSafePublicHttpUrl("file:///etc/passwd"))
    assertTrue(UrlSafetyValidator.isSafePublicHttpUrl("https://mempool.space/api/v1/mining/pools/1w"))
  }
}
