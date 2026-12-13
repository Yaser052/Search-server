package com.globalstratumhunter.pools

import com.globalstratumhunter.core.MiningPool
import com.globalstratumhunter.core.PaymentModel

object PoolClassifier {

  fun detectPaymentModels(text: String, poolName: String = ""): List<PaymentModel> {
    val combined = "$poolName $text".lowercase()
    val models = linkedSetOf<PaymentModel>()
    if (Regex("""\bsolo\b|solo\s+mining|ckpool|public-pool|solohash|solo\s+pool""").containsMatchIn(combined)) {
      models += PaymentModel.SOLO
    }
    if (Regex("""\bfpps\b|full\s+pay\s+per\s+share""").containsMatchIn(combined)) {
      models += PaymentModel.FPPS
    }
    if (Regex("""\bpplns\b|pay\s+per\s+last\s+n\s+shares""").containsMatchIn(combined)) {
      models += PaymentModel.PPLNS
    }
    if (Regex("""\bpps\+?\b|\bpay\s+per\s+share\b""").containsMatchIn(combined)) {
      models += PaymentModel.PPS
    }
    if (Regex("""\bprop\b|\bproportional\b""").containsMatchIn(combined)) {
      models += PaymentModel.PROP
    }
    if (Regex("""\bmerged\b|\bauxpow\b""").containsMatchIn(combined)) {
      models += PaymentModel.MERGED
    }
    if (models.isEmpty()) {
      models += PaymentModel.OTHER
    }
    return models.toList()
  }

  fun extractMinDifficultyHint(text: String): String? {
    val patterns = listOf(
      Regex("""min(?:imum)?\s*diff(?:iculty)?[:\s=]+([0-9]+(?:\.[0-9]+)?[kKmMgG]?)""", RegexOption.IGNORE_CASE),
      Regex("""start(?:ing)?\s*diff(?:iculty)?[:\s=]+([0-9]+(?:\.[0-9]+)?[kKmMgG]?)""", RegexOption.IGNORE_CASE),
      Regex("""vardiff[:\s=]+([0-9]+[-–][0-9]+|[0-9]+)""", RegexOption.IGNORE_CASE),
      Regex("""d=([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    )
    for (p in patterns) {
      val match = p.find(text)
      if (match != null) return match.groupValues[1]
    }
    return null
  }
}

class PoolRegistryManager {
  fun mergePools(existing: List<MiningPool>, incoming: List<MiningPool>): List<MiningPool> {
    val map = linkedMapOf<String, MiningPool>()
    existing.forEach { map[it.id] = it }
    incoming.forEach { inc ->
      val prev = map[inc.id]
      if (prev == null) {
        map[inc.id] = inc
      } else {
        map[inc.id] = prev.copy(
          supportedCoins = (prev.supportedCoins + inc.supportedCoins).distinct(),
          supportedAlgorithms = (prev.supportedAlgorithms + inc.supportedAlgorithms).distinct(),
          paymentModels = (prev.paymentModels + inc.paymentModels).distinct(),
          isSoloPool = prev.isSoloPool || inc.isSoloPool,
          regions = (prev.regions + inc.regions).distinct(),
          poolApiUrl = inc.poolApiUrl ?: prev.poolApiUrl,
          statusPageUrl = inc.statusPageUrl ?: prev.statusPageUrl,
          minDifficultyText = inc.minDifficultyText ?: prev.minDifficultyText,
          supportsTcp = prev.supportsTcp || inc.supportsTcp,
          supportsTls = prev.supportsTls || inc.supportsTls,
          lastVerifiedAt = maxOf(prev.lastVerifiedAt, inc.lastVerifiedAt)
        )
      }
    }
    return map.values.toList()
  }
}
