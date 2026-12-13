package com.globalstratumhunter.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.*
import com.globalstratumhunter.app.export.ExportFormat
import com.globalstratumhunter.app.ui.HunterUiState
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.core.GeoContinent
import com.globalstratumhunter.core.StratumEndpoint

private enum class RankingCategory { GENERAL, SOLO, TLS, BITAXE }

@Composable
fun BestServersScreen(
  state: HunterUiState,
  onStartScan: () -> Unit,
  onToggleFavorite: (StratumEndpoint) -> Unit,
  onValidate: (StratumEndpoint) -> Unit,
  onBenchmark: (StratumEndpoint) -> Unit,
  onInspect: (StratumEndpoint) -> Unit,
  onExport: (List<StratumEndpoint>, ExportFormat) -> Unit
) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  var category by remember { mutableStateOf(RankingCategory.GENERAL) }
  var selectedCoin by remember { mutableStateOf<String?>(null) }
  var selectedContinent by remember { mutableStateOf<GeoContinent?>(null) }

  val coinsAvailable = remember(state.endpoints) {
    state.endpoints.map { it.coinSymbol }.distinct().sorted()
  }

  val ranked = remember(state.rankedEndpoints, category, selectedCoin, selectedContinent) {
    state.rankedEndpoints.filter { (ep, score) ->
      val catOk = when (category) {
        RankingCategory.GENERAL -> true
        RankingCategory.SOLO -> ep.isSolo
        RankingCategory.TLS -> ep.tlsRequired
        RankingCategory.BITAXE -> score.isBitaxeCompatible
      }
      val coinOk = selectedCoin == null || ep.coinSymbol.equals(selectedCoin, true)
      val regOk = selectedContinent == null || ep.continent == selectedContinent
      catOk && coinOk && regOk
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(strings.screenBestServers, style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Transparent 0-100 ranking. Unverified endpoints are strictly capped and never ranked as verified winners.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = category == RankingCategory.GENERAL, onClick = { category = RankingCategory.GENERAL }, label = { Text("General") }) }
        item { FilterChip(selected = category == RankingCategory.SOLO, onClick = { category = RankingCategory.SOLO }, label = { Text("Solo") }) }
        item { FilterChip(selected = category == RankingCategory.TLS, onClick = { category = RankingCategory.TLS }, label = { Text("TLS") }) }
        item { FilterChip(selected = category == RankingCategory.BITAXE, onClick = { category = RankingCategory.BITAXE }, label = { Text("Bitaxe") }) }
      }
      if (coinsAvailable.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item { FilterChip(selected = selectedCoin == null, onClick = { selectedCoin = null }, label = { Text("All Coins") }) }
          items(coinsAvailable) { c ->
            FilterChip(selected = selectedCoin == c, onClick = { selectedCoin = if (selectedCoin == c) null else c }, label = { Text(c) })
          }
        }
      }
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = selectedContinent == null, onClick = { selectedContinent = null }, label = { Text("All Regions") }) }
        items(GeoContinent.entries.filter { it != GeoContinent.UNKNOWN }) { cont ->
          FilterChip(selected = selectedContinent == cont, onClick = { selectedContinent = if (selectedContinent == cont) null else cont }, label = { Text(cont.name.replace("_", " ")) })
        }
      }
      if (ranked.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        ExportBar(onExport = { fmt -> onExport(ranked.map { it.first }, fmt) })
      }
    }

    if (ranked.isEmpty()) {
      item {
        EmptyTelemetryCard(
          title = strings.screenBestServers,
          message = strings.emptyDiscoveryTip,
          actionLabel = strings.startGlobalScan,
          onAction = onStartScan
        )
      }
    } else {
      itemsIndexed(ranked, key = { _, pair -> pair.first.id }) { idx, (ep, score) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "#${idx + 1} • ${if (score.isVerifiedWinnerEligible) strings.verifiedWinnerBadge else strings.unverifiedCappedBadge}",
              style = MaterialTheme.typography.labelSmall,
              color = if (score.isVerifiedWinnerEligible) VerifiedEmerald else WarningYellow
            )
            Text(
              text = "Score: ${"%.1f".format(score.totalScore)}/100",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
              color = MaterialTheme.colorScheme.primary
            )
          }
          EndpointCard(
            endpoint = ep,
            score = score,
            metrics = state.latestBenchmarkByEndpoint[ep.id],
            onCopy = { copyToClipboard(context, "Endpoint", ep.hostPort, strings.copiedToClipboard) },
            onToggleFavorite = { onToggleFavorite(ep) },
            onValidate = { onValidate(ep) },
            onBenchmark = { onBenchmark(ep) },
            onInspect = { onInspect(ep) }
          )
          // Transparent why-this-score summary
          Text(
            text = score.explanationReasons.take(3).joinToString(" | "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
          )
        }
      }
    }
  }
}

@Composable
fun BitaxeGammaModeScreen(
  state: HunterUiState,
  onStartScan: () -> Unit,
  onBenchmark: (StratumEndpoint) -> Unit,
  onInspect: (StratumEndpoint) -> Unit
) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  var soloOnly by remember { mutableStateOf(true) }

  val filtered = remember(state.bitaxeRanked, soloOnly) {
    state.bitaxeRanked.filter { (ep, _) -> !soloOnly || ep.isSolo }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, BitaxeAmber.copy(alpha = 0.5f))
      ) {
        Box(modifier = Modifier.fillMaxWidth().height(180.dp)) {
          Image(
            painter = painterResource(id = R.drawable.img_bitaxe_hero_1797178908425),
            contentDescription = strings.screenBitaxe,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Black.copy(alpha = 0.25f), Color(0xFF0B1120).copy(alpha = 0.92f))
                )
              )
          )
          Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Filled.Memory, contentDescription = "BM1370", tint = BitaxeAmber)
              Text("Bitaxe Gamma 1370", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            }
            Text(
              text = "ASIC: BM1370 • Algorithm: SHA-256 • Protocol: Stratum V1 • Solo & Pool",
              style = MaterialTheme.typography.labelSmall,
              color = BitaxeAmber
            )
          }
        }
      }
    }

    item {
      Surface(
        color = BitaxeAmber.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BitaxeAmber.copy(alpha = 0.45f))
      ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Info, contentDescription = null, tint = BitaxeAmber)
          Text(strings.bitaxeMathDisclaimer, style = MaterialTheme.typography.bodyMedium)
        }
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = soloOnly, onClick = { soloOnly = true }, label = { Text("Solo Mining Only") })
        FilterChip(selected = !soloOnly, onClick = { soloOnly = false }, label = { Text("Solo + Pool Modes") })
      }
    }

    if (filtered.isEmpty()) {
      item {
        EmptyTelemetryCard(
          title = strings.screenBitaxe,
          message = strings.emptyDiscoveryTip,
          actionLabel = strings.startGlobalScan,
          onAction = onStartScan
        )
      }
    } else {
      items(filtered, key = { it.first.id }) { (ep, score) ->
        val metrics = state.latestBenchmarkByEndpoint[ep.id]
        Card(
          onClick = { onInspect(ep) },
          modifier = Modifier.fillMaxWidth().testTag("bitaxe_card_${ep.id}"),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(
            1.dp,
            if (score.isBitaxeCompatible) BitaxeAmber.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
          )
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = ep.hostPort,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                color = BitaxeAmber
              )
              Text(
                text = "${"%.1f".format(score.totalScore)}/100",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = if (score.isBitaxeCompatible) VerifiedEmerald else MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Text("${ep.poolName} • ${ep.coinSymbol} • ${ep.protocol.name} • TLS: ${if (ep.tlsRequired) "Required" else "Optional/TCP"}", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("Stratum: ${ep.lastStratumLatencyMs?.let { "%.1f ms".format(it) } ?: "—"}", style = MaterialTheme.typography.labelSmall)
              Text("Avg: ${metrics?.avgLatencyMs?.let { "%.1f ms".format(it) } ?: "—"}", style = MaterialTheme.typography.labelSmall)
              Text("Jitter: ${metrics?.jitterMs?.let { "%.1f ms".format(it) } ?: "—"}", style = MaterialTheme.typography.labelSmall)
            }
            Text("Source: ${ep.sourceUrl}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            score.bitaxeCompatibilityNotes.take(2).forEach { note ->
              Text("• $note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { copyToClipboard(context, "Bitaxe Stratum", ep.hostPort, strings.copiedToClipboard) },
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyHostPort, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.copyHostPort)
              }
              OutlinedButton(
                onClick = { onBenchmark(ep) },
                modifier = Modifier.weight(1f)
              ) {
                Text(strings.benchmarkNow)
              }
            }
          }
        }
      }
    }
  }
}
