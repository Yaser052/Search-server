package com.globalstratumhunter.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BitaxeAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OfflineRed
import com.example.ui.theme.StratumCyan
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.WarningYellow
import com.globalstratumhunter.app.ui.HunterUiState
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.app.ui.navigation.HunterRoute
import com.globalstratumhunter.core.EndpointCategory
import com.globalstratumhunter.core.StratumEndpoint

@Composable
fun GlobalDashboardScreen(
  state: HunterUiState,
  onStartScan: (Boolean) -> Unit,
  onNavigate: (HunterRoute) -> Unit,
  onInspectEndpoint: (StratumEndpoint) -> Unit,
  onToggleFavorite: (StratumEndpoint) -> Unit,
  onValidateEndpoint: (StratumEndpoint) -> Unit,
  onBenchmarkEndpoint: (StratumEndpoint) -> Unit
) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  val cov = state.coverage

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
      ) {
        Box(modifier = Modifier.fillMaxWidth().height(190.dp)) {
          Image(
            painter = painterResource(id = R.drawable.img_dashboard_hero_1797178905696),
            contentDescription = strings.screenDashboard,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Black.copy(alpha = 0.25f), Color(0xFF0B1120).copy(alpha = 0.92f))
                )
              )
          )
          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = strings.appTitle,
              style = MaterialTheme.typography.headlineMedium,
              color = Color.White
            )
            Text(
              text = strings.coverageDisclaimer,
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White.copy(alpha = 0.85f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { onStartScan(false) },
                enabled = !cov.isDiscovering,
                modifier = Modifier.testTag("dashboard_scan_btn")
              ) {
                Icon(Icons.Filled.Radar, contentDescription = strings.startGlobalScan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (cov.isDiscovering) strings.scanningInProgress else strings.startGlobalScan)
              }
              OutlinedButton(
                onClick = { onNavigate(HunterRoute.GlobalMap) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StratumCyan),
                modifier = Modifier.testTag("dashboard_map_btn")
              ) {
                Icon(Icons.Filled.Public, contentDescription = strings.screenMap, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.screenMap)
              }
            }
          }
        }
      }
    }

    if (cov.isDiscovering) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(cov.currentPhase, style = MaterialTheme.typography.titleMedium)
            if (cov.activeSourceName.isNotBlank()) {
              Text(cov.activeSourceName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(
              progress = { cov.progressFraction.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
            )
          }
        }
      }
    }

    if (!cov.searchApiConfigured) {
      item {
        Surface(
          color = WarningYellow.copy(alpha = 0.12f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, WarningYellow.copy(alpha = 0.4f))
        ) {
          Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = WarningYellow)
            Text(strings.searchKeyMissingNotice, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }

    // 11 Dashboard Coverage Metrics Grid
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatTile(strings.totalCoins, cov.coinsDiscovered.toString(), Icons.Filled.CurrencyBitcoin, BitaxeAmber, Modifier.weight(1f))
          StatTile(strings.totalPools, cov.poolsDiscovered.toString(), Icons.Filled.Hub, StratumCyan, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatTile(strings.soloPools, cov.soloPoolsDiscovered.toString(), Icons.Filled.PersonPin, BitaxeAmber, Modifier.weight(1f))
          StatTile(strings.totalEndpoints, cov.endpointsDiscovered.toString(), Icons.Filled.Dns, StratumCyan, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatTile(strings.verifiedEndpoints, cov.verifiedEndpoints.toString(), Icons.Filled.Verified, VerifiedEmerald, Modifier.weight(1f))
          StatTile(strings.offlineEndpoints, cov.offlineEndpoints.toString(), Icons.Filled.CloudOff, OfflineRed, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatTile(strings.unverifiedEndpoints, cov.unverifiedEndpoints.toString(), Icons.Filled.HourglassEmpty, WarningYellow, Modifier.weight(1f))
          StatTile(strings.sourcesSearched, "${cov.sourcesSucceeded}/${cov.sourcesSearched}", Icons.Filled.TravelExplore, StratumCyan, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StatTile(strings.newToday, cov.newEndpointsToday.toString(), Icons.Filled.NewReleases, VerifiedEmerald, Modifier.weight(1f))
          StatTile(strings.lastUpdated, cov.lastUpdateTimestamp?.let { formatTimestamp(it) } ?: strings.neverRun, Icons.Filled.Schedule, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
        }
      }
    }

    // Quick section shortcuts
    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { onNavigate(HunterRoute.Sha256Coins) }, modifier = Modifier.weight(1f)) {
          Text(strings.screenCoins, maxLines = 1)
        }
        FilledTonalButton(onClick = { onNavigate(HunterRoute.BestServers) }, modifier = Modifier.weight(1f)) {
          Text(strings.screenBestServers, maxLines = 1)
        }
        FilledTonalButton(onClick = { onNavigate(HunterRoute.SoloMiningPools) }, modifier = Modifier.weight(1f)) {
          Text(strings.soloPools, maxLines = 1)
        }
      }
    }

    if (state.rankedEndpoints.isEmpty()) {
      item {
        EmptyTelemetryCard(
          title = strings.appTitle,
          message = strings.emptyDiscoveryTip,
          actionLabel = strings.startGlobalScan,
          onAction = { onStartScan(false) }
        )
      }
    } else {
      item {
        Text(strings.screenBestServers, style = MaterialTheme.typography.titleLarge)
      }
      items(state.rankedEndpoints.take(5), key = { it.first.id }) { (ep, score) ->
        EndpointCard(
          endpoint = ep,
          score = score,
          metrics = state.latestBenchmarkByEndpoint[ep.id],
          onCopy = { copyToClipboard(context, "Endpoint", ep.hostPort, strings.copiedToClipboard) },
          onToggleFavorite = { onToggleFavorite(ep) },
          onValidate = { onValidateEndpoint(ep) },
          onBenchmark = { onBenchmarkEndpoint(ep) },
          onInspect = { onInspectEndpoint(ep) }
        )
      }
    }
  }
}

@Composable
fun WorldwideDiscoveryScreen(
  state: HunterUiState,
  onStartScan: (Boolean) -> Unit,
  onNavigateToMap: () -> Unit,
  onNavigateToSources: () -> Unit
) {
  val strings = LocalStrings.current
  val cov = state.coverage

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Text(strings.screenDiscovery, style = MaterialTheme.typography.headlineMedium)
      Text(
        text = strings.coverageDisclaimer,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = { onStartScan(false) },
          enabled = !cov.isDiscovering,
          modifier = Modifier.weight(1f).testTag("discovery_standard_scan_btn")
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.startGlobalScan)
        }
        FilledTonalButton(
          onClick = { onStartScan(true) },
          enabled = !cov.isDiscovering,
          modifier = Modifier.weight(1f).testTag("discovery_deep_scan_btn")
        ) {
          Icon(Icons.Filled.AutoAwesomeMotion, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.startFullScan)
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Pipeline Telemetry", style = MaterialTheme.typography.titleMedium)
          Text(
            text = if (cov.isDiscovering) "${cov.currentPhase} — ${cov.activeSourceName}"
            else cov.currentPhase.ifBlank { strings.neverRun },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
          )
          LinearProgressIndicator(
            progress = { if (cov.isDiscovering) cov.progressFraction.coerceIn(0f, 1f) else if (cov.endpointsDiscovered > 0) 1f else 0f },
            modifier = Modifier.fillMaxWidth()
          )
          Text(
            text = "Sources searched: ${cov.sourcesSearched} | Succeeded: ${cov.sourcesSucceeded} | Failed/Protected: ${cov.sourcesFailed}",
            style = MaterialTheme.typography.labelSmall
          )
        }
      }
    }

    // Coverage status taxonomy
    item {
      val publicCount = state.endpoints.count { it.endpointCategory == EndpointCategory.PUBLIC_DISCOVERED }
      val verifiedCount = state.endpoints.count { it.endpointCategory == EndpointCategory.VERIFIED }
      val offlineCount = state.endpoints.count { it.endpointCategory == EndpointCategory.OFFLINE }
      val inaccessibleCount = state.endpoints.count { it.endpointCategory == EndpointCategory.INACCESSIBLE }
      val unknownCount = state.endpoints.count { it.endpointCategory == EndpointCategory.UNKNOWN }

      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Endpoint Classification Breakdown", style = MaterialTheme.typography.titleMedium)
          CoverageRow("Verified Stratum Endpoints", verifiedCount, VerifiedEmerald)
          CoverageRow("Publicly Discovered (Pending Probe)", publicCount, StratumCyan)
          CoverageRow("Offline Endpoints", offlineCount, OfflineRed)
          CoverageRow("Private / Inaccessible / Unsupported", inaccessibleCount, WarningYellow)
          CoverageRow("Unknown Endpoints", unknownCount, MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }

    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onNavigateToMap, modifier = Modifier.weight(1f)) {
          Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings.screenMap)
        }
        OutlinedButton(onClick = onNavigateToSources, modifier = Modifier.weight(1f)) {
          Icon(Icons.Filled.Source, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings.screenSources)
        }
      }
    }

    items(state.sources.take(10), key = { it.id }) { src ->
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
        Row(
          Modifier.fillMaxWidth().padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(Modifier.weight(1f)) {
            Text(src.name, style = MaterialTheme.typography.titleMedium)
            Text("${src.sourceType.name} • Records: ${src.usefulRecordsCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Text(src.apiStatus.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
      }
    }
  }
}

@Composable
private fun CoverageRow(label: String, count: Int, color: Color) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Text(
      text = count.toString(),
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
      color = color
    )
  }
}

@Composable
fun ExploreHubScreen(onNavigate: (HunterRoute) -> Unit) {
  val strings = LocalStrings.current
  val entries: List<Triple<String, ImageVector, HunterRoute>> = listOf(
    Triple(strings.screenCoins, Icons.Filled.CurrencyBitcoin, HunterRoute.Sha256Coins),
    Triple(strings.screenPools, Icons.Filled.Hub, HunterRoute.MiningPools),
    Triple(strings.screenSoloPools, Icons.Filled.PersonPin, HunterRoute.SoloMiningPools),
    Triple(strings.screenBestServers, Icons.Filled.EmojiEvents, HunterRoute.BestServers),
    Triple(strings.screenBenchmark, Icons.Filled.Speed, HunterRoute.ServerBenchmark(null)),
    Triple(strings.screenMap, Icons.Filled.Public, HunterRoute.GlobalMap),
    Triple(strings.screenFavorites, Icons.Filled.Favorite, HunterRoute.Favorites),
    Triple(strings.screenHistory, Icons.Filled.History, HunterRoute.DiscoveryHistory),
    Triple(strings.screenSources, Icons.Filled.TravelExplore, HunterRoute.SourceExplorer),
    Triple(strings.screenSettings, Icons.Filled.Settings, HunterRoute.Settings)
  )

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(strings.navMore, style = MaterialTheme.typography.headlineMedium)
    }
    items(entries) { (label, icon, route) ->
      Card(
        onClick = { onNavigate(route) },
        modifier = Modifier.fillMaxWidth().testTag("hub_item_${label.lowercase().replace(" ", "_")}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
          Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
          Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }
}
