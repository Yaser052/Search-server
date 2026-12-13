package com.globalstratumhunter.app.export

import android.content.Context
import android.content.Intent
import com.globalstratumhunter.core.ServerScore
import com.globalstratumhunter.core.StratumEndpoint
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ExportFormat(val extension: String, val mimeType: String) {
  TXT("txt", "text/plain"),
  CSV("csv", "text/csv"),
  JSON("application/json", "application/json")
}

object ServerExporter {
  private val prettyJson = Json { prettyPrint = true }

  fun formatEndpoints(
    endpoints: List<StratumEndpoint>,
    scoresById: Map<String, ServerScore>,
    format: ExportFormat
  ): String {
    return when (format) {
      ExportFormat.TXT -> {
        // Strict TXT export format: hostname:port
        endpoints.joinToString("\n") { it.hostPort }
      }
      ExportFormat.CSV -> {
        val header = "hostname,port,protocol,tls_required,coin,algorithm,pool_name,is_solo,region,continent,validation_stage,score,tcp_ms,tls_ms,stratum_ms,source_url"
        val rows = endpoints.map { ep ->
          val sc = scoresById[ep.id]?.totalScore
          listOf(
            csvCell(ep.hostname),
            ep.port.toString(),
            ep.protocol.name,
            ep.tlsRequired.toString(),
            csvCell(ep.coinSymbol),
            csvCell(ep.algorithm),
            csvCell(ep.poolName),
            ep.isSolo.toString(),
            csvCell(ep.publishedRegion ?: ""),
            ep.continent.name,
            ep.validationStage.name,
            sc?.let { "%.1f".format(it) } ?: "",
            ep.lastTcpLatencyMs?.let { "%.2f".format(it) } ?: "",
            ep.lastTlsLatencyMs?.let { "%.2f".format(it) } ?: "",
            ep.lastStratumLatencyMs?.let { "%.2f".format(it) } ?: "",
            csvCell(ep.sourceUrl)
          ).joinToString(",")
        }
        (listOf(header) + rows).joinToString("\n")
      }
      ExportFormat.JSON -> {
        prettyJson.encodeToString(endpoints)
      }
    }
  }

  private fun csvCell(value: String): String {
    val escaped = value.replace("\"", "\"\"")
    return "\"$escaped\""
  }

  fun shareText(context: Context, title: String, content: String, mimeType: String = "text/plain") {
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_SUBJECT, title)
      putExtra(Intent.EXTRA_TEXT, content)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}
