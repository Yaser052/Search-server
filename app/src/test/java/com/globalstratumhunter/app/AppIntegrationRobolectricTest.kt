package com.globalstratumhunter.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.MainActivity
import com.globalstratumhunter.app.export.ExportFormat
import com.globalstratumhunter.app.export.ServerExporter
import com.globalstratumhunter.app.workers.DiscoveryScheduler
import com.globalstratumhunter.app.workers.GlobalDiscoveryWorker
import com.globalstratumhunter.core.*
import com.globalstratumhunter.database.StratumHunterDatabase
import com.globalstratumhunter.database.StratumHunterRepository
import com.globalstratumhunter.sources.RobotsTxtPolicyChecker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppIntegrationRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `room database persists endpoints and tracks DNS and stage transitions`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, StratumHunterDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val repo = StratumHunterRepository(db)

    val initial = StratumEndpoint(
      id = "ep-1",
      hostname = "solo.ckpool.org",
      port = 3333,
      protocol = ProtocolType.STRATUM_TCP,
      tlsRequired = false,
      coinSymbol = "BTC",
      algorithm = "SHA-256d",
      poolId = "ckpool",
      poolName = "CKPool Solo",
      isSolo = true,
      sourceUrl = "https://solo.ckpool.org/",
      discoveryDate = 1000L,
      evidenceText = "stratum+tcp://solo.ckpool.org:3333",
      confidence = 0.96,
      validationStage = ValidationStage.DISCOVERED,
      resolvedIps = listOf("1.1.1.1")
    )

    val (newCount1, changes1) = repo.upsertEndpointsWithHistory(listOf(initial))
    assertEquals(1, newCount1)
    assertEquals(0, changes1)

    val updated = initial.copy(
      validationStage = ValidationStage.STRATUM_VERIFIED,
      endpointCategory = EndpointCategory.VERIFIED,
      resolvedIps = listOf("2.2.2.2")
    )
    val (newCount2, changes2) = repo.upsertEndpointsWithHistory(listOf(updated))
    assertEquals(0, newCount2)
    assertEquals(1, changes2)

    val history = repo.endpointHistory.first()
    assertEquals(2, history.size)
    db.close()
  }

  @Test
  fun `exporter formats TXT strictly as hostname_port and CSV with headers`() {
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
  fun `workmanager schedules periodic discovery and can pause`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    WorkManagerTestInitHelper.initializeTestWorkManager(
      context,
      Configuration.Builder().build()
    )
    val scheduler = DiscoveryScheduler(context)
    scheduler.syncSchedules(UserPreferences(backgroundDiscoveryPaused = false))
    val wm = WorkManager.getInstance(context)
    val infos = wm.getWorkInfosForUniqueWork(GlobalDiscoveryWorker.UNIQUE_NAME).get()
    assertTrue(infos.isNotEmpty())
    assertEquals(WorkInfo.State.ENQUEUED, infos.first().state)

    scheduler.syncSchedules(UserPreferences(backgroundDiscoveryPaused = true))
    val cancelledInfos = wm.getWorkInfosForUniqueWork(GlobalDiscoveryWorker.UNIQUE_NAME).get()
    assertTrue(cancelledInfos.isEmpty() || cancelledInfos.first().state == WorkInfo.State.CANCELLED)
  }

  @Test
  fun `dashboard screen renders primary scan action`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_scan_btn").assertIsDisplayed()
  }
}
