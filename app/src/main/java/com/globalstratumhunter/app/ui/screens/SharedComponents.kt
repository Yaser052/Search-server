package com.globalstratumhunter.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BitaxeAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OfflineRed
import com.example.ui.theme.StratumCyan
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.WarningYellow
import com.globalstratumhunter.app.export.ExportFormat
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.core.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun copyToClipboard(context: Context, label: String, value: String, toastPrefix: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
  Toast.makeText(context, "$toastPrefix: $value", Toast.LENGTH_SHORT).show()
}

fun formatTimestamp(ts: Long?): String {
  if (ts == null || ts <= 0L) return "—"
  val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
  return fmt.format(Date(ts))
}

@Composable
fun StatTile(
  label: String,
  value: String,
  icon: ImageVector,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier
) {
  Card(
    modifier = modifier,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = accentColor,
          modifier = Modifier.size(16.dp)
        )
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFamily),
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

@Composable
fun ValidationBadge(stage: ValidationStage) {
  val (bg, fg, label) = when (stage) {
    ValidationStage.STRATUM_VERIFIED -> Triple(VerifiedEmerald.copy(alpha = 0.16f), VerifiedEmerald, "STRATUM VERIFIED")
    ValidationStage.STRATUM_RESPONSE_RECEIVED,
    ValidationStage.TLS_CERT_VERIFIED,
    ValidationStage.TLS_HANDSHAKE_OK,
    ValidationStage.TCP_REACHABLE,
    ValidationStage.DNS_RESOLVED -> Triple(StratumCyan.copy(alpha = 0.16f), StratumCyan, stage.name)
    ValidationStage.OFFLINE -> Triple(OfflineRed.copy(alpha = 0.16f), OfflineRed, "OFFLINE")
    ValidationStage.UNSUPPORTED_PROTOCOL -> Triple(WarningYellow.copy(alpha = 0.16f), WarningYellow, "UNSUPPORTED")
    ValidationStage.DISCOVERED,
    ValidationStage.UNVERIFIED -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, stage.name)
  }
  Surface(
    color = bg,
    shape = RoundedCornerShape(6.dp),
    border = BorderStroke(1.dp, fg.copy(alpha = 0.4f))
  ) {
    Text(
      text = label,
      color = fg,
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
    )
  }
}

@Composable
fun EndpointCard(
  endpoint: StratumEndpoint,
  score: ServerScore?,
  metrics: BenchmarkMetrics?,
  onCopy: () -> Unit,
  onToggleFavorite: () -> Unit,
  onValidate: () -> Unit,
  onBenchmark: () -> Unit,
  onInspect: () -> Unit,
  modifier: Modifier = Modifier
) {
  val strings = LocalStrings.current
  Card(
    onClick = onInspect,
    modifier = modifier
      .fillMaxWidth()
      .testTag("endpoint_card_${endpoint.id}"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (endpoint.validationStage == ValidationStage.STRATUM_VERIFIED)
        VerifiedEmerald.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    )
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = endpoint.hostPort,
            style = MaterialTheme.typography.titleMedium.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${endpoint.poolName} • ${endpoint.coinSymbol} (${endpoint.algorithm})",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (score != null) {
            Surface(
              color = if (score.isVerifiedWinnerEligible) VerifiedEmerald.copy(alpha = 0.16f)
              else MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(
                text = "${"%.1f".format(score.totalScore)}",
                style = MaterialTheme.typography.labelMedium,
                color = if (score.isVerifiedWinnerEligible) VerifiedEmerald
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
          IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("favorite_btn_${endpoint.id}")
          ) {
            Icon(
              imageVector = if (endpoint.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = strings.screenFavorites,
              tint = if (endpoint.isFavorite) BitaxeAmber else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        ValidationBadge(endpoint.validationStage)
        if (endpoint.isSolo) {
          AssistChip(
            onClick = {},
            label = { Text("SOLO", style = MaterialTheme.typography.labelSmall) },
            colors = AssistChipDefaults.assistChipColors(
              labelColor = BitaxeAmber,
              containerColor = BitaxeAmber.copy(alpha = 0.14f)
            ),
            border = null
          )
        }
        if (endpoint.tlsRequired) {
          AssistChip(
            onClick = {},
            label = { Text("TLS", style = MaterialTheme.typography.labelSmall) },
            colors = AssistChipDefaults.assistChipColors(
              labelColor = StratumCyan,
              containerColor = StratumCyan.copy(alpha = 0.14f)
            ),
            border = null
          )
        }
        endpoint.publishedRegion?.let { reg ->
          Text(
            text = reg,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      // Telemetry row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        val tcpText = (metrics?.tcpConnectAvgMs ?: endpoint.lastTcpLatencyMs)?.let { "${"%.1f".format(it)}ms" } ?: "—"
        val stratumText = (metrics?.stratumSubscribeAvgMs ?: endpoint.lastStratumLatencyMs)?.let { "${"%.1f".format(it)}ms" } ?: "—"
        val jitterText = metrics?.jitterMs?.let { "${"%.1f".format(it)}ms" } ?: "—"

        Text("${strings.tcpLatencyLabel}: $tcpText", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${strings.stratumLatencyLabel}: $stratumText", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${strings.jitterLabel}: $jitterText", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedButton(
          onClick = onCopy,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("copy_btn_${endpoint.id}"),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyHostPort, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.copyHostPort, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        OutlinedButton(
          onClick = onValidate,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("validate_btn_${endpoint.id}"),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
          Icon(Icons.Filled.VerifiedUser, contentDescription = strings.validateNow, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.validateNow, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Button(
          onClick = onBenchmark,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("benchmark_btn_${endpoint.id}"),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
          Icon(Icons.Filled.Speed, contentDescription = strings.benchmarkNow, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.benchmarkNow, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
      }
    }
  }
}

@Composable
fun ExportBar(
  onExport: (ExportFormat) -> Unit,
  modifier: Modifier = Modifier
) {
  val strings = LocalStrings.current
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    OutlinedButton(
      onClick = { onExport(ExportFormat.TXT) },
      modifier = Modifier.weight(1f).testTag("export_txt_btn")
    ) {
      Icon(Icons.Filled.Description, contentDescription = strings.exportTxt, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(4.dp))
      Text(strings.exportTxt, style = MaterialTheme.typography.labelSmall)
    }
    OutlinedButton(
      onClick = { onExport(ExportFormat.CSV) },
      modifier = Modifier.weight(1f).testTag("export_csv_btn")
    ) {
      Icon(Icons.Filled.TableChart, contentDescription = strings.exportCsv, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(4.dp))
      Text(strings.exportCsv, style = MaterialTheme.typography.labelSmall)
    }
    OutlinedButton(
      onClick = { onExport(ExportFormat.JSON) },
      modifier = Modifier.weight(1f).testTag("export_json_btn")
    ) {
      Icon(Icons.Filled.Code, contentDescription = strings.exportJson, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(4.dp))
      Text(strings.exportJson, style = MaterialTheme.typography.labelSmall)
    }
  }
}

@Composable
fun EmptyTelemetryCard(
  title: String,
  message: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(
        imageVector = Icons.Filled.Radar,
        contentDescription = title,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(40.dp)
      )
      Text(title, style = MaterialTheme.typography.titleLarge)
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (actionLabel != null && onAction != null) {
        Button(onClick = onAction, modifier = Modifier.testTag("empty_action_btn")) {
          Text(actionLabel)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndpointDetailSheet(
  endpoint: StratumEndpoint,
  score: ServerScore?,
  metrics: BenchmarkMetrics?,
  onDismiss: () -> Unit,
  onBenchmark: () -> Unit,
  onValidate: () -> Unit
) {
  val context = LocalContext.current
  val strings = LocalStrings.current

  ModalBottomSheet(onDismissRequest = onDismiss) {
    LazyColumn(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(bottom = 28.dp)
    ) {
      item {
        Text(
          text = endpoint.connectionUri,
          style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
          color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "${endpoint.poolName} • ${endpoint.coinSymbol} • ${endpoint.algorithm}",
          style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(8.dp))
        ValidationBadge(endpoint.validationStage)
      }

      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { copyToClipboard(context, "Stratum Endpoint", endpoint.hostPort, strings.copiedToClipboard) },
            modifier = Modifier.weight(1f)
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyHostPort, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings.copyHostPort)
          }
          OutlinedButton(onClick = onValidate, modifier = Modifier.weight(1f)) {
            Text(strings.validateNow)
          }
          OutlinedButton(onClick = onBenchmark, modifier = Modifier.weight(1f)) {
            Text(strings.benchmarkNow)
          }
        }
      }

      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings.evidenceTitle, style = MaterialTheme.typography.titleMedium)
            Text("Source URL: ${endpoint.sourceUrl}", style = MaterialTheme.typography.labelSmall)
            Text("Evidence: ${endpoint.evidenceText}", style = MaterialTheme.typography.bodyMedium)
            Text("Confidence: ${(endpoint.confidence * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Text("Discovered: ${formatTimestamp(endpoint.discoveryDate)}", style = MaterialTheme.typography.labelSmall)
            Text("Last Verified: ${formatTimestamp(endpoint.lastVerifiedDate)}", style = MaterialTheme.typography.labelSmall)
            if (endpoint.resolvedIps.isNotEmpty()) {
              Text("DNS IPs: ${endpoint.resolvedIps.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
            }
            Text("Region: ${endpoint.publishedRegion ?: endpoint.continent.name} (Approx. metadata)", style = MaterialTheme.typography.labelSmall)
            endpoint.tlsSubject?.let { Text("TLS Subject: $it", style = MaterialTheme.typography.labelSmall) }
            endpoint.tlsIssuer?.let { Text("TLS Issuer: $it", style = MaterialTheme.typography.labelSmall) }
            endpoint.extranonce1?.let { Text("Extranonce1: $it", style = MaterialTheme.typography.labelSmall) }
            endpoint.minDifficulty?.let { Text("Min Diff: $it", style = MaterialTheme.typography.labelSmall) }
            endpoint.stratumBanner?.let { Text("Stratum JSON: $it", style = MaterialTheme.typography.labelSmall) }
            endpoint.lastError?.let { Text("Diagnostic: $it", style = MaterialTheme.typography.labelSmall, color = OfflineRed) }
          }
        }
      }

      if (score != null) {
        item {
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("${strings.scoreBreakdownTitle}: ${"%.1f".format(score.totalScore)} / 100", style = MaterialTheme.typography.titleMedium)
              score.explanationReasons.forEach { reason ->
                Text("• $reason", style = MaterialTheme.typography.bodyMedium)
              }
              HorizontalDivider(Modifier.padding(vertical = 4.dp))
              Text("Bitaxe Gamma 1370: ${if (score.isBitaxeCompatible) "Compatible" else "Incompatible/Unverified"}", style = MaterialTheme.typography.titleMedium)
              score.bitaxeCompatibilityNotes.forEach { note ->
                Text("• $note", style = MaterialTheme.typography.bodyMedium)
              }
            }
          }
        }
      }

      if (metrics != null) {
        item {
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Latest Benchmark (${metrics.profileAttempts} attempts)", style = MaterialTheme.typography.titleMedium)
              Text("Success: ${metrics.successCount}/${metrics.profileAttempts} (${(metrics.connectionSuccessRate * 100).toInt()}%)", style = MaterialTheme.typography.bodyMedium)
              Text("Avg: ${metrics.avgLatencyMs?.let { "%.1f ms".format(it) } ?: "—"} | Median: ${metrics.medianLatencyMs?.let { "%.1f ms".format(it) } ?: "—"}", style = MaterialTheme.typography.labelSmall)
              Text("Jitter: ${metrics.jitterMs?.let { "%.2f ms".format(it) } ?: "—"} | StdDev: ${metrics.stdDeviationMs?.let { "%.2f ms".format(it) } ?: "—"}", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }
  }
}
