package com.globalstratumhunter.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StratumCyan
import com.example.ui.theme.VerifiedEmerald
import com.globalstratumhunter.app.export.ExportFormat
import com.globalstratumhunter.app.ui.HunterUiState
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.core.BenchmarkProfile
import com.globalstratumhunter.core.StratumEndpoint
import com.globalstratumhunter.core.ValidationStage

private enum class ServerFilter { ALL, VERIFIED, SOLO, TLS, OFFLINE }
private enum class ServerSort { SCORE, LATENCY, NAME }

@Composable
fun StratumServersScreen(
  state: HunterUiState,
  favoritesOnly: Boolean,
  onStartScan: () -> Unit,
  onToggleFavorite: (StratumEndpoint) -> Unit,
  onValidate: (StratumEndpoint) -> Unit,
  onBenchmark: (StratumEndpoint) -> Unit,
  onInspect: (StratumEndpoint) -> Unit,
  onExport: (List<StratumEndpoint>, ExportFormat) -> Unit
) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  var query by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf(ServerFilter.ALL) }
  var sort by remember { mutableStateOf(ServerSort.SCORE) }

  val baseList = if (favoritesOnly) state.favoriteEndpoints else state.endpoints

  val displayed = remember(baseList, state.scoresByEndpoint, state.latestBenchmarkByEndpoint, query, filter, sort) {
    baseList.filter { ep ->
      val matchesQuery = query.isBlank() ||
        ep.hostPort.contains(query, true) ||
        ep.poolName.contains(query, true) ||
        ep.coinSymbol.contains(query, true) ||
        (ep.publishedRegion?.contains(query, true) == true)
      val matchesFilter = when (filter) {
        ServerFilter.ALL -> true
        ServerFilter.VERIFIED -> ep.validationStage == ValidationStage.STRATUM_VERIFIED
        ServerFilter.SOLO -> ep.isSolo
        ServerFilter.TLS -> ep.tlsRequired
        ServerFilter.OFFLINE -> ep.validationStage == ValidationStage.OFFLINE
      }
      matchesQuery && matchesFilter
    }.sortedWith(
      when (sort) {
        ServerSort.SCORE -> compareByDescending<StratumEndpoint> { state.scoresByEndpoint[it.id]?.totalScore ?: 0.0 }
        ServerSort.LATENCY -> compareBy<StratumEndpoint> {
          state.latestBenchmarkByEndpoint[it.id]?.avgLatencyMs ?: it.lastStratumLatencyMs ?: Double.MAX_VALUE
        }
        ServerSort.NAME -> compareBy<StratumEndpoint> { it.hostname }
      }
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(
        text = if (favoritesOnly) strings.screenFavorites else strings.screenServers,
        style = MaterialTheme.typography.headlineMedium
      )
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = strings.searchPlaceholder) },
        placeholder = { Text(strings.searchPlaceholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("servers_search_input")
      )
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = filter == ServerFilter.ALL, onClick = { filter = ServerFilter.ALL }, label = { Text(strings.filterAll) }) }
        item { FilterChip(selected = filter == ServerFilter.VERIFIED, onClick = { filter = ServerFilter.VERIFIED }, label = { Text(strings.filterVerified) }) }
        item { FilterChip(selected = filter == ServerFilter.SOLO, onClick = { filter = ServerFilter.SOLO }, label = { Text(strings.filterSolo) }) }
        item { FilterChip(selected = filter == ServerFilter.TLS, onClick = { filter = ServerFilter.TLS }, label = { Text(strings.filterTls) }) }
        item { FilterChip(selected = filter == ServerFilter.OFFLINE, onClick = { filter = ServerFilter.OFFLINE }, label = { Text(strings.filterOffline) }) }
      }
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = sort == ServerSort.SCORE, onClick = { sort = ServerSort.SCORE }, label = { Text(strings.sortByScore) })
        FilterChip(selected = sort == ServerSort.LATENCY, onClick = { sort = ServerSort.LATENCY }, label = { Text(strings.sortByLatency) })
        FilterChip(selected = sort == ServerSort.NAME, onClick = { sort = ServerSort.NAME }, label = { Text(strings.sortByName) })
      }
      if (displayed.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        ExportBar(onExport = { fmt -> onExport(displayed, fmt) })
      }
    }

    if (displayed.isEmpty()) {
      item {
        EmptyTelemetryCard(
          title = if (favoritesOnly) strings.screenFavorites else strings.screenServers,
          message = strings.emptyDiscoveryTip,
          actionLabel = if (favoritesOnly) null else strings.startGlobalScan,
          onAction = if (favoritesOnly) null else onStartScan
        )
      }
    } else {
      items(displayed, key = { it.id }) { ep ->
        EndpointCard(
          endpoint = ep,
          score = state.scoresByEndpoint[ep.id],
          metrics = state.latestBenchmarkByEndpoint[ep.id],
          onCopy = { copyToClipboard(context, "Endpoint", ep.hostPort, strings.copiedToClipboard) },
          onToggleFavorite = { onToggleFavorite(ep) },
          onValidate = { onValidate(ep) },
          onBenchmark = { onBenchmark(ep) },
          onInspect = { onInspect(ep) }
        )
      }
    }
  }
}

@Composable
fun ServerBenchmarkScreen(
  state: HunterUiState,
  initialEndpointId: String?,
  onRunBenchmark: (StratumEndpoint, BenchmarkProfile) -> Unit,
  onStartScan: () -> Unit
) {
  val strings = LocalStrings.current
  var selectedId by remember(initialEndpointId, state.endpoints) {
    mutableStateOf(initialEndpointId ?: state.endpoints.firstOrNull()?.id)
  }
  var selectedProfile by remember(state.preferences.defaultBenchmarkProfile) {
    mutableStateOf(state.preferences.defaultBenchmarkProfile)
  }
  var dropdownExpanded by remember { mutableStateOf(false) }

  val selectedEndpoint = state.endpoints.firstOrNull { it.id == selectedId } ?: state.endpoints.firstOrNull()
  val latestMetrics = selectedEndpoint?.let { state.latestBenchmarkByEndpoint[it.id] }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Text(strings.screenBenchmark, style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Direct device-to-pool TCP, TLS, and Stratum V1 mining.subscribe latency & jitter testing.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    if (selectedEndpoint == null) {
      item {
        EmptyTelemetryCard(
          title = strings.screenBenchmark,
          message = strings.emptyDiscoveryTip,
          actionLabel = strings.startGlobalScan,
          onAction = onStartScan
        )
      }
    } else {
      item {
        Box {
          OutlinedButton(
            onClick = { dropdownExpanded = true },
            modifier = Modifier.fillMaxWidth().testTag("benchmark_server_picker")
          ) {
            Text(
              text = "${selectedEndpoint.hostPort} (${selectedEndpoint.poolName})",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
              modifier = Modifier.weight(1f)
            )
          }
          DropdownMenu(
            expanded = dropdownExpanded,
            onDismissRequest = { dropdownExpanded = false }
          ) {
            state.endpoints.take(30).forEach { ep ->
              DropdownMenuItem(
                text = { Text("${ep.hostPort} • ${ep.poolName}", style = MaterialTheme.typography.bodyMedium) },
                onClick = {
                  selectedId = ep.id
                  dropdownExpanded = false
                }
              )
            }
          }
        }
      }

      item {
        Text(strings.attemptsLabel, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BenchmarkProfile.entries.forEach { profile ->
            FilterChip(
              selected = selectedProfile == profile,
              onClick = { selectedProfile = profile },
              label = { Text("${profile.attempts}") },
              modifier = Modifier.weight(1f)
            )
          }
        }
        Spacer(Modifier.height(10.dp))
        Button(
          onClick = { onRunBenchmark(selectedEndpoint, selectedProfile) },
          enabled = !state.isBenchmarkRunning,
          modifier = Modifier.fillMaxWidth().testTag("run_benchmark_btn")
        ) {
          Icon(Icons.Filled.Speed, contentDescription = strings.runBenchmark, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(if (state.isBenchmarkRunning) "Benchmarking..." else "${strings.runBenchmark} (${selectedProfile.attempts}x)")
        }
      }

      state.activeBenchmarkProgress?.let { prog ->
        if (state.isBenchmarkRunning) {
          item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Attempt ${prog.attempt} / ${prog.totalAttempts}", style = MaterialTheme.typography.titleMedium)
                Text(prog.note, style = MaterialTheme.typography.labelSmall)
                LinearProgressIndicator(
                  progress = { prog.attempt.toFloat() / prog.totalAttempts.coerceAtLeast(1) },
                  modifier = Modifier.fillMaxWidth()
                )
              }
            }
          }
        }
      }

      if (latestMetrics != null) {
        if (latestMetrics.sampleLatenciesMs.size >= 2) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Latency Sparkline (${latestMetrics.sampleLatenciesMs.size} verified samples)", style = MaterialTheme.typography.titleMedium)
                LatencySparkline(samples = latestMetrics.sampleLatenciesMs)
              }
            }
          }
        }

        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
          ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Statistical Telemetry", style = MaterialTheme.typography.titleLarge)
              MetricLine("DNS Resolution", latestMetrics.dnsResolutionMs?.let { "%.2f ms".format(it) } ?: "—")
              MetricLine(strings.tcpLatencyLabel, latestMetrics.tcpConnectAvgMs?.let { "%.2f ms".format(it) } ?: "—")
              MetricLine(strings.tlsLatencyLabel, latestMetrics.tlsHandshakeAvgMs?.let { "%.2f ms".format(it) } ?: "—")
              MetricLine(strings.stratumLatencyLabel, latestMetrics.stratumSubscribeAvgMs?.let { "%.2f ms".format(it) } ?: "—")
              HorizontalDivider()
              MetricLine("Average Total Latency", latestMetrics.avgLatencyMs?.let { "%.2f ms".format(it) } ?: "—")
              MetricLine("Min / Max", "${latestMetrics.minLatencyMs?.let { "%.1f".format(it) } ?: "—"} / ${latestMetrics.maxLatencyMs?.let { "%.1f ms".format(it) } ?: "—"}")
              MetricLine(strings.medianLabel, latestMetrics.medianLatencyMs?.let { "%.2f ms".format(it) } ?: "—")
              MetricLine(strings.stdDevLabel, latestMetrics.stdDeviationMs?.let { "%.2f ms".format(it) } ?: "—")
              MetricLine(strings.jitterLabel, latestMetrics.jitterMs?.let { "%.2f ms".format(it) } ?: "—")
              HorizontalDivider()
              MetricLine(strings.successRateLabel, "${(latestMetrics.connectionSuccessRate * 100).toInt()}% (${latestMetrics.successCount}/${latestMetrics.profileAttempts})")
              MetricLine("Timeout Rate", "${(latestMetrics.timeoutRate * 100).toInt()}% (${latestMetrics.timeoutCount})")
              MetricLine("Reconnection Rate", "${(latestMetrics.reconnectionRate * 100).toInt()}%")
              MetricLine("Stability Score", "${"%.1f".format(latestMetrics.stabilityScore)} / 100", VerifiedEmerald)
              Text(latestMetrics.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MetricLine(label: String, value: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily), color = color)
  }
}

@Composable
private fun LatencySparkline(samples: List<Double>) {
  val minV = samples.minOrNull() ?: 0.0
  val maxV = (samples.maxOrNull() ?: 1.0).coerceAtLeast(minV + 1.0)
  Canvas(
    modifier = Modifier
      .fillMaxWidth()
      .height(110.dp)
  ) {
    val stepX = size.width / (samples.size - 1).coerceAtLeast(1)
    val path = Path()
    samples.forEachIndexed { idx, v ->
      val x = idx * stepX
      val normY = ((v - minV) / (maxV - minV)).toFloat()
      val y = size.height - (normY * (size.height - 16f)) - 8f
      if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
      drawCircle(color = StratumCyan, radius = 4f, center = Offset(x, y))
    }
    drawPath(path = path, color = StratumCyan, style = Stroke(width = 3f))
  }
}
