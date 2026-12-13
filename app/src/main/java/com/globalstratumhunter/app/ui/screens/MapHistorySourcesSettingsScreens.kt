package com.globalstratumhunter.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*
import com.globalstratumhunter.app.ui.HunterUiState
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.core.*
import kotlin.math.roundToInt

@Composable
fun GlobalDiscoveryMapScreen(
  state: HunterUiState,
  onInspect: (StratumEndpoint) -> Unit,
  onValidate: (StratumEndpoint) -> Unit,
  onBenchmark: (StratumEndpoint) -> Unit,
  onToggleFavorite: (StratumEndpoint) -> Unit
) {
  val strings = LocalStrings.current
  val context = LocalContext.current
  var selectedContinent by remember { mutableStateOf<GeoContinent?>(null) }
  var selectedCountry by remember { mutableStateOf<String?>(null) }

  val countsByContinent = remember(state.endpoints) {
    GeoContinent.entries.associateWith { c -> state.endpoints.count { it.continent == c } }
  }
  val countriesAvailable = remember(state.endpoints, selectedContinent) {
    state.endpoints
      .filter { selectedContinent == null || it.continent == selectedContinent }
      .mapNotNull { it.countryCode }
      .distinct()
      .sorted()
  }
  val filteredEndpoints = remember(state.endpoints, selectedContinent, selectedCountry) {
    state.endpoints.filter { ep ->
      (selectedContinent == null || ep.continent == selectedContinent) &&
        (selectedCountry == null || ep.countryCode == selectedCountry)
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Text(strings.screenMap, style = MaterialTheme.typography.headlineMedium)
      Spacer(Modifier.height(6.dp))
      Surface(
        color = StratumCyan.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, StratumCyan.copy(alpha = 0.4f))
      ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Info, contentDescription = null, tint = StratumCyan)
          Text(strings.approxGeoDisclaimer, style = MaterialTheme.typography.bodyMedium)
        }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
      ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          WorldRegionCanvasMap(
            countsByContinent = countsByContinent,
            selectedContinent = selectedContinent
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
              FilterChip(
                selected = selectedContinent == null,
                onClick = { selectedContinent = null; selectedCountry = null },
                label = { Text("All (${state.endpoints.size})") }
              )
            }
            items(
              listOf(
                GeoContinent.NORTH_AMERICA,
                GeoContinent.SOUTH_AMERICA,
                GeoContinent.EUROPE,
                GeoContinent.MIDDLE_EAST,
                GeoContinent.ASIA,
                GeoContinent.AFRICA,
                GeoContinent.OCEANIA,
                GeoContinent.GLOBAL_ANYCAST
              )
            ) { cont ->
              val c = countsByContinent[cont] ?: 0
              FilterChip(
                selected = selectedContinent == cont,
                onClick = {
                  selectedContinent = if (selectedContinent == cont) null else cont
                  selectedCountry = null
                },
                label = { Text("${cont.name.replace("_", " ")} ($c)") }
              )
            }
          }
          if (countriesAvailable.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                FilterChip(
                  selected = selectedCountry == null,
                  onClick = { selectedCountry = null },
                  label = { Text("All Countries") }
                )
              }
              items(countriesAvailable) { cc ->
                FilterChip(
                  selected = selectedCountry == cc,
                  onClick = { selectedCountry = if (selectedCountry == cc) null else cc },
                  label = { Text(cc) }
                )
              }
            }
          }
        }
      }
    }

    items(filteredEndpoints, key = { it.id }) { ep ->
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

@Composable
private fun WorldRegionCanvasMap(
  countsByContinent: Map<GeoContinent, Int>,
  selectedContinent: GeoContinent?
) {
  val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
  val nodes = listOf(
    Triple(GeoContinent.NORTH_AMERICA, 0.22f, 0.32f),
    Triple(GeoContinent.SOUTH_AMERICA, 0.31f, 0.72f),
    Triple(GeoContinent.EUROPE, 0.52f, 0.27f),
    Triple(GeoContinent.MIDDLE_EAST, 0.60f, 0.45f),
    Triple(GeoContinent.AFRICA, 0.53f, 0.63f),
    Triple(GeoContinent.ASIA, 0.76f, 0.36f),
    Triple(GeoContinent.OCEANIA, 0.84f, 0.76f)
  )

  Canvas(
    modifier = Modifier
      .fillMaxWidth()
      .height(190.dp)
  ) {
    // Telemetry latitude/longitude grid
    for (i in 1..4) {
      val y = size.height * i / 5f
      drawLine(outlineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
    for (i in 1..7) {
      val x = size.width * i / 8f
      drawLine(outlineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
    }
    // Draw subtle inter-region links
    for (i in 0 until nodes.size - 1) {
      val a = Offset(nodes[i].second * size.width, nodes[i].third * size.height)
      val b = Offset(nodes[i + 1].second * size.width, nodes[i + 1].third * size.height)
      drawLine(StratumCyan.copy(alpha = 0.2f), a, b, strokeWidth = 1.5f)
    }
    // Draw region nodes sized by endpoint count
    nodes.forEach { (cont, nx, ny) ->
      val count = countsByContinent[cont] ?: 0
      val center = Offset(nx * size.width, ny * size.height)
      val isSel = selectedContinent == cont
      val baseRadius = (10f + (count.coerceAtMost(20) * 1.1f))
      val nodeColor = when {
        isSel -> BitaxeAmber
        count > 0 -> StratumCyan
        else -> Color.Gray.copy(alpha = 0.45f)
      }
      drawCircle(nodeColor.copy(alpha = 0.22f), radius = baseRadius + 8f, center = center)
      drawCircle(nodeColor, radius = baseRadius, center = center)
    }
  }
}

@Composable
fun DiscoveryHistoryScreen(state: HunterUiState) {
  val strings = LocalStrings.current
  var showEndpointEvents by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Text(strings.screenHistory, style = MaterialTheme.typography.headlineMedium)
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !showEndpointEvents, onClick = { showEndpointEvents = false }, label = { Text("Discovery Runs (${state.discoveryHistory.size})") })
        FilterChip(selected = showEndpointEvents, onClick = { showEndpointEvents = true }, label = { Text("Endpoint Transitions (${state.endpointHistory.size})") })
      }
    }

    if (!showEndpointEvents) {
      items(state.discoveryHistory, key = { it.id }) { rec ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(rec.triggerType, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
              Text(formatTimestamp(rec.startedAt), style = MaterialTheme.typography.labelSmall)
            }
            Text(rec.statusSummary, style = MaterialTheme.typography.bodyMedium)
            Text(
              text = "Sources: ${rec.sourcesSucceeded}/${rec.sourcesSearched} | New endpoints: ${rec.newEndpointsFound} | DNS changes: ${rec.domainChangesDetected}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      items(state.endpointHistory, key = { it.id }) { ev ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${ev.previousStage?.name ?: "NEW"} -> ${ev.newStage.name}", style = MaterialTheme.typography.labelMedium, color = StratumCyan)
            Text(ev.note, style = MaterialTheme.typography.bodyMedium)
            Text(formatTimestamp(ev.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}

@Composable
fun SourceExplorerScreen(
  state: HunterUiState,
  onAddCustomSource: (String, String) -> Unit
) {
  val strings = LocalStrings.current
  var showAddDialog by remember { mutableStateOf(false) }
  var newName by remember { mutableStateOf("") }
  var newUrl by remember { mutableStateOf("") }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(strings.screenSources, style = MaterialTheme.typography.headlineMedium)
        FilledTonalButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_source_btn")) {
          Icon(Icons.Filled.Add, contentDescription = strings.addCustomSource, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.addCustomSource)
        }
      }
    }

    items(state.sources, key = { it.id }) { src ->
      val statusColor = when (src.apiStatus) {
        SourceStatus.HEALTHY -> VerifiedEmerald
        SourceStatus.BLOCKED_PROTECTED, SourceStatus.RATE_LIMITED -> WarningYellow
        SourceStatus.UNREACHABLE, SourceStatus.DEGRADED -> OfflineRed
        SourceStatus.UNCHECKED -> MaterialTheme.colorScheme.onSurfaceVariant
      }
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
      ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(src.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(src.apiStatus.name, style = MaterialTheme.typography.labelSmall, color = statusColor)
          }
          Text(src.url, style = MaterialTheme.typography.labelSmall, color = StratumCyan)
          Text(
            text = "Type: ${src.sourceType.name} | Rate limit: ${src.rateLimitPerMinute}/min | Reliability: ${(src.reliabilityScore * 100).toInt()}% | Useful records: ${src.usefulRecordsCount}",
            style = MaterialTheme.typography.labelSmall
          )
          Text("Last discovery: ${formatTimestamp(src.lastDiscoveryTime)} | Last OK: ${formatTimestamp(src.lastSuccessfulAccess)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          if (src.notes.isNotBlank()) {
            Text(src.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text(strings.addCustomSource) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Source Name") }, singleLine = true)
          OutlinedTextField(value = newUrl, onValueChange = { newUrl = it }, label = { Text("https://...") }, singleLine = true)
        }
      },
      confirmButton = {
        Button(onClick = {
          onAddCustomSource(newName, newUrl)
          newName = ""
          newUrl = ""
          showAddDialog = false
        }) { Text("Add") }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
      }
    )
  }
}

@Composable
fun SettingsScreen(
  state: HunterUiState,
  onUpdatePrefs: ((UserPreferences) -> UserPreferences) -> Unit,
  onSyncBackend: () -> Unit,
  onClearDatabase: () -> Unit
) {
  val strings = LocalStrings.current
  val prefs = state.preferences
  var searchKeyDraft by remember(prefs.customSearchApiKey) { mutableStateOf(prefs.customSearchApiKey) }
  var backendUrlDraft by remember(prefs.customBackendUrl) { mutableStateOf(prefs.customBackendUrl) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      Text(strings.screenSettings, style = MaterialTheme.typography.headlineMedium)
    }

    // Language & Theme
    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = prefs.languageCode == "en",
              onClick = { onUpdatePrefs { it.copy(languageCode = "en") } },
              label = { Text("English") },
              modifier = Modifier.testTag("lang_en_chip")
            )
            FilterChip(
              selected = prefs.languageCode == "ar",
              onClick = { onUpdatePrefs { it.copy(languageCode = "ar") } },
              label = { Text("العربية") },
              modifier = Modifier.testTag("lang_ar_chip")
            )
          }
          Text(strings.themeLabel, style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = prefs.themeMode == "DARK", onClick = { onUpdatePrefs { it.copy(themeMode = "DARK") } }, label = { Text(strings.darkTheme) })
            FilterChip(selected = prefs.themeMode == "LIGHT", onClick = { onUpdatePrefs { it.copy(themeMode = "LIGHT") } }, label = { Text(strings.lightTheme) })
            FilterChip(selected = prefs.themeMode == "SYSTEM", onClick = { onUpdatePrefs { it.copy(themeMode = "SYSTEM") } }, label = { Text(strings.systemTheme) })
          }
        }
      }
    }

    // Ranking weights
    item {
      val norm = prefs.rankingWeights.normalized()
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(strings.rankingWeightsTitle, style = MaterialTheme.typography.titleMedium)
          WeightSlider("Average Latency (${(norm.latencyWeight * 100).roundToInt()}%)", prefs.rankingWeights.latencyWeight.toFloat()) { v ->
            onUpdatePrefs { it.copy(rankingWeights = it.rankingWeights.copy(latencyWeight = v.toDouble())) }
          }
          WeightSlider("Jitter (${(norm.jitterWeight * 100).roundToInt()}%)", prefs.rankingWeights.jitterWeight.toFloat()) { v ->
            onUpdatePrefs { it.copy(rankingWeights = it.rankingWeights.copy(jitterWeight = v.toDouble())) }
          }
          WeightSlider("Connection Reliability (${(norm.reliabilityWeight * 100).roundToInt()}%)", prefs.rankingWeights.reliabilityWeight.toFloat()) { v ->
            onUpdatePrefs { it.copy(rankingWeights = it.rankingWeights.copy(reliabilityWeight = v.toDouble())) }
          }
          WeightSlider("Stratum Response (${(norm.stratumResponseWeight * 100).roundToInt()}%)", prefs.rankingWeights.stratumResponseWeight.toFloat()) { v ->
            onUpdatePrefs { it.copy(rankingWeights = it.rankingWeights.copy(stratumResponseWeight = v.toDouble())) }
          }
          WeightSlider("Protocol Validation (${(norm.protocolValidationWeight * 100).roundToInt()}%)", prefs.rankingWeights.protocolValidationWeight.toFloat()) { v ->
            onUpdatePrefs { it.copy(rankingWeights = it.rankingWeights.copy(protocolValidationWeight = v.toDouble())) }
          }
        }
      }
    }

    // WorkManager background discovery
    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(strings.backgroundSchedulingTitle, style = MaterialTheme.typography.titleMedium)
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(strings.pauseBackgroundDiscovery, style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = prefs.backgroundDiscoveryPaused,
              onCheckedChange = { paused -> onUpdatePrefs { it.copy(backgroundDiscoveryPaused = paused) } },
              modifier = Modifier.testTag("pause_bg_switch")
            )
          }
          Text("Discovery Interval: ${prefs.sourceDiscoveryIntervalMinutes} min", style = MaterialTheme.typography.labelSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30, 60, 180, 360).forEach { mins ->
              FilterChip(
                selected = prefs.sourceDiscoveryIntervalMinutes == mins,
                onClick = { onUpdatePrefs { it.copy(sourceDiscoveryIntervalMinutes = mins) } },
                label = { Text("${mins}m") }
              )
            }
          }
          Text("Revalidation Interval: ${prefs.endpointRevalidationIntervalMinutes} min", style = MaterialTheme.typography.labelSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 60).forEach { mins ->
              FilterChip(
                selected = prefs.endpointRevalidationIntervalMinutes == mins,
                onClick = { onUpdatePrefs { it.copy(endpointRevalidationIntervalMinutes = mins) } },
                label = { Text("${mins}m") }
              )
            }
          }
        }
      }
    }

    // Optional external Search API & Backend
    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = searchKeyDraft,
            onValueChange = { searchKeyDraft = it },
            label = { Text(strings.optionalSearchApiKey) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = backendUrlDraft,
            onValueChange = { backendUrlDraft = it },
            label = { Text(strings.optionalBackendUrl) },
            placeholder = { Text("https://your-aggregator.example.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
              onUpdatePrefs {
                it.copy(
                  customSearchApiKey = searchKeyDraft.trim(),
                  customBackendUrl = backendUrlDraft.trim()
                )
              }
            }) { Text("Save Config") }
            OutlinedButton(onClick = onSyncBackend) {
              Icon(Icons.Filled.Sync, contentDescription = strings.syncBackendNow, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings.syncBackendNow)
            }
          }
        }
      }
    }

    item {
      OutlinedButton(
        onClick = onClearDatabase,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = OfflineRed),
        modifier = Modifier.fillMaxWidth().testTag("clear_db_btn")
      ) {
        Text(strings.clearDatabase)
      }
    }
  }
}

@Composable
private fun WeightSlider(label: String, value: Float, onChanged: (Float) -> Unit) {
  Column {
    Text(label, style = MaterialTheme.typography.labelSmall)
    Slider(value = value.coerceIn(0f, 1f), onValueChange = onChanged, valueRange = 0f..1f)
  }
}
