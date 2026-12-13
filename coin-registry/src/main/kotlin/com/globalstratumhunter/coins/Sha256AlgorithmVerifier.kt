package com.globalstratumhunter.coins

object Sha256AlgorithmVerifier {

  data class VerificationVerdict(
    val isSha256Family: Boolean,
    val exactAlgorithm: String,
    val algorithmVariant: String,
    val confidence: Double,
    val reason: String
  )

  private val excludedConsensusTokens = listOf(
    "erc-20", "erc20", "bep-20", "bep20", "trc-20", "spl", "wrapped",
    "proof of stake", "proof-of-stake", "pos", "dpos", "proof of authority",
    "scrypt only", "ethash", "kawpow", "randomx", "equihash", "x11", "blake2b"
  )

  /**
   * Verifies a coin's mining algorithm strictly from authoritative technical/API metadata,
   * never from its ticker or name alone.
   */
  fun verifyFromMetadata(
    algorithmMetadata: String,
    technicalDescription: String = "",
    proofType: String = "",
    isTokenOrWrapped: Boolean = false
  ): VerificationVerdict {
    if (isTokenOrWrapped) {
      return VerificationVerdict(
        isSha256Family = false,
        exactAlgorithm = "Token / Non-PoW",
        algorithmVariant = "N/A",
        confidence = 0.0,
        reason = "Classified as wrapped or smart-contract token rather than native PoW coin"
      )
    }

    val algoLower = algorithmMetadata.lowercase().trim()
    val descLower = technicalDescription.lowercase()
    val proofLower = proofType.lowercase()

    if (excludedConsensusTokens.any { algoLower.contains(it) || proofLower.contains(it) }) {
      return VerificationVerdict(
        isSha256Family = false,
        exactAlgorithm = algorithmMetadata.ifBlank { "Non-SHA256" },
        algorithmVariant = "Excluded",
        confidence = 0.0,
        reason = "Metadata indicates non-SHA-256 consensus or token standard"
      )
    }

    val mentionsSha256d = algoLower.contains("sha-256d") ||
      algoLower.contains("sha256d") ||
      algoLower.contains("double sha-256") ||
      algoLower.contains("double sha256") ||
      descLower.contains("sha-256d") ||
      descLower.contains("double sha-256")

    val mentionsSha256 = algoLower.contains("sha-256") ||
      algoLower.contains("sha256") ||
      algoLower.contains("sha 256")

    if (!mentionsSha256 && !mentionsSha256d) {
      // Check technical description only if proofType explicitly confirms PoW
      val descConfirmsSha = (proofLower.contains("proof of work") || proofLower.contains("pow") || proofLower.isBlank()) &&
        (descLower.contains("uses sha-256") || descLower.contains("sha-256 proof-of-work") || descLower.contains("sha256 pow"))
      if (!descConfirmsSha) {
        return VerificationVerdict(
          isSha256Family = false,
          exactAlgorithm = algorithmMetadata.ifBlank { "Unknown" },
          algorithmVariant = "Unverified",
          confidence = 0.0,
          reason = "No authoritative SHA-256 or SHA-256d algorithm evidence"
        )
      }
    }

    val isMultiAlgo = algoLower.contains("multi") || descLower.contains("multi-algorithm") || descLower.contains("multi-algo")
    val isMerged = descLower.contains("auxpow") || descLower.contains("merged mining")

    val exact = if (mentionsSha256d) "SHA-256d" else "SHA-256"
    val variant = buildString {
      append(if (mentionsSha256d) "Double SHA-256 (PoW)" else "SHA-256 (PoW)")
      if (isMultiAlgo) append(" • Multi-Algo")
      if (isMerged) append(" • AuxPoW")
    }

    val confidence = when {
      mentionsSha256d && proofLower.contains("work") -> 0.98
      mentionsSha256 && proofLower.contains("work") -> 0.95
      mentionsSha256d || mentionsSha256 -> 0.88
      else -> 0.72
    }

    return VerificationVerdict(
      isSha256Family = true,
      exactAlgorithm = exact,
      algorithmVariant = variant,
      confidence = confidence,
      reason = "Verified via authoritative algorithm metadata ($algorithmMetadata)"
    )
  }
}
