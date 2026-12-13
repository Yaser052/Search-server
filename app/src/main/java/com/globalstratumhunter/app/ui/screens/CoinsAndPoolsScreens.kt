package com.globalstratumhunter.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BitaxeAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StratumCyan
import com.example.ui.theme.VerifiedEmerald
import com.globalstratumhunter.app.ui.HunterUiState
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.core.PaymentModel

@Composable
fun Sha256CoinsScreen(
  state: HunterUiState,
  onStartScan: () -> Unit
) {
  val strings = LocalStrings.current
  var query by remember { mutableStateOf("") }

  val filtered = remember(state.coins, query) {
    if (query.isBlank()) state.coins
    else state.coins.filter {
      it.symbol.contains(query, true) ||
        it.fullName.contains(query, true) ||
        it.exactAlgorithm.contains(query, true)
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(strings.screenCoins, style = MaterialTheme.typography.headlineMedium)
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = strings.searchPlaceholder) },
        placeholder = { Text(strings.searchPlaceholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("coins_search_input")
      )
    }

    if (filtered.isEmpty()) {
      item {
        EmptyTelemetryCard(
          title = strings.screenCoins,
          message = strings.emptyDiscoveryTip,
          actionLabel = strings.startGlobalScan,
          onAction = onStartScan
        )
      }
    } else {
      items(filtered, key = { it.id }) { coin ->
        val poolCount = state.pools.count { p -> p.supportedCoins.any { it.equals(coin.symbol, true) } }
        val endpointCount = state.endpoints.count { it.coinSymbol.equals(coin.symbol, true) }
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = coin.symbol,
                  style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                  color = BitaxeAmber
                )
                Text(coin.fullName, style = MaterialTheme.typography.titleMedium)
              }
              if (coin.algorithmVerified) {
                Icon(Icons.Filled.Verified, contentDescription = "Algorithm Verified", tint = VerifiedEmerald, modifier = Modifier.size(18.dp))
              }
            }
            Text(
              text = "${coin.exactAlgorithm} • ${coin.algorithmVariant} • ${coin.network}",
              style = MaterialTheme.typography.labelSmall,
              color = StratumCyan
            )
            Text(
              text = "Pools: $poolCount | Endpoints: $endpointCount | Solo: ${if (coin.soloMiningSupported) "Supported" else "No"}",
              style = MaterialTheme.typography.bodyMedium
            )
            Text("Website: ${coin.officialWebsite}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Explorer: ${coin.blockExplorer}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Verified via: ${coin.verificationSource}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}

@Composable
fun MiningPoolsScreen(
  state: HunterUiState,
  soloOnly: Boolean,
  onStartScan: () -> Unit
) {
  val strings = LocalStrings.current
  var query by remember { mutableStateOf("") }
  var selectedModel by remember { mutableStateOf<PaymentModel?>(if (soloOnly) PaymentModel.SOLO else null) }

  val filtered = remember(state.pools, query, selectedModel, soloOnly) {
    state.pools.filter { pool ->
      val matchesSolo = !soloOnly || pool.isSoloPool || PaymentModel.SOLO in pool.paymentModels
      val matchesModel = selectedModel == null || selectedModel in pool.paymentModels
      val matchesQuery = query.isBlank() ||
        pool.name.contains(query, true) ||
        pool.supportedCoins.any { it.contains(query, true) } ||
        pool.regions.any { it.contains(query, true) }
      matchesSolo && matchesModel && matchesQuery
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(
        text = if (soloOnly) strings.screenSoloPools else strings.screenPools,
        style = MaterialTheme.typography.headlineMedium
      )
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = strings.searchPlaceholder) },
        placeholder = { Text(strings.searchPlaceholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("pools_search_input")
      )
      if (!soloOnly) {
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = selectedModel == null,
              onClick = { selectedModel = null },
              label = { Text(strings.filterAll) }
            )
          }
          items(PaymentModel.entries) { model ->
            FilterChip(
              selected = selectedModel == model,
              onClick = { selectedModel = if (selectedModel == model) null else model },
              label = { Text(model.name) }
            )
          }
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        EmptyTelemetryCard(
          title = if (soloOnly) strings.screenSoloPools else strings.screenPools,
          message = strings.emptyDiscoveryTip,
          actionLabel = strings.startGlobalScan,
          onAction = onStartScan
        )
      }
    } else {
      items(filtered, key = { it.id }) { pool ->
        val poolEndpoints = state.endpoints.filter { it.poolId == pool.id }
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(pool.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
              Text(
                text = pool.paymentModels.joinToString("/"),
                style = MaterialTheme.typography.labelSmall,
                color = if (pool.isSoloPool) BitaxeAmber else StratumCyan
              )
            }
            Text(
              text = "Coins: ${pool.supportedCoins.joinToString(", ")} • Endpoints: ${poolEndpoints.size}",
              style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("TCP: ${if (pool.supportsTcp) "Yes" else "No"}", style = MaterialTheme.typography.labelSmall)
              Text("TLS: ${if (pool.supportsTls) "Yes" else "No"}", style = MaterialTheme.typography.labelSmall)
              pool.minDifficultyText?.let { Text("MinDiff: $it", style = MaterialTheme.typography.labelSmall, color = BitaxeAmber) }
            }
            if (pool.regions.isNotEmpty()) {
              Text("Regions: ${pool.regions.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Site: ${pool.officialWebsite}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Guide: ${pool.connectionGuideUrl}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}
