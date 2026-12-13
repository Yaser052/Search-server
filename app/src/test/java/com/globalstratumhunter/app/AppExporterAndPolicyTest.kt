package com.globalstratumhunter.app

import com.globalstratumhunter.app.export.ExportFormat
import com.globalstratumhunter.app.export.ServerExporter
import com.globalstratumhunter.core.*
import com.globalstratumhunter.sources.RobotsTxtPolicyChecker
import org.junit.Assert.*
import org.junit.Test

class AppExporterAndPolicyTest {

  @Test
  fun `exporter formats TXT strictly as hostname_port and CSV and JSON cleanly`() {
    val ep = StratumEndpoint(
      id = "ep-2",
      hostname = "eusolo.ckpool.org",
      port = 3333,
      protocol = ProtocolType.STRATUM_TCP,
      tlsRequired = false,
      coinSymbol = "BTC",
      algorithm = "SHA-256",
      poolId = "ckpool",
      poolName = "CKPool EU",
      isSolo = true,
      sourceUrl = "https://eusolo.ckpool.org",
      discoveryDate = 1000L,
      evidenceText = "stratum+tcp://eusolo.ckpool.org:3333",
      confidence = 0.95
    )
    val txt = ServerExporter.formatEndpoints(listOf(ep), emptyMap(), ExportFormat.TXT)
    assertEquals("eusolo.ckpool.org:3333", txt)

    val csv = ServerExporter.formatEndpoints(listOf(ep), emptyMap(), ExportFormat.CSV)
    assertTrue(csv.contains("hostname,port,protocol"))
    assertTrue(csv.contains("\"eusolo.ckpool.org\",3333"))

    val json = ServerExporter.formatEndpoints(listOf(ep), emptyMap(), ExportFormat.JSON)
    assertTrue(json.contains("eusolo.ckpool.org"))
  }

  @Test
  fun `robots txt parser respects wildcard disallow rules`() {
    val robots = """
      User-agent: *
      Disallow: /private/
      Disallow: /api/internal
    """.trimIndent()
    val rules = RobotsTxtPolicyChecker.parseDisallowForWildcard(robots)
    assertEquals(listOf("/private/", "/api/internal"), rules)
  }

  @Test
  fun `region classifier classifies published subdomains without device location`() {
    val eu = RegionClassifier.classifyFromPublishedMetadata("eu.examplepool.org")
    val me = RegionClassifier.classifyFromPublishedMetadata("dubai.examplepool.org", "Middle East")
    val unk = RegionClassifier.classifyFromPublishedMetadata("pool.example.org")
    assertEquals(GeoContinent.EUROPE, eu.continent)
    assertEquals(GeoContinent.MIDDLE_EAST, me.continent)
    assertEquals(GeoContinent.UNKNOWN, unk.continent)
  }
}
