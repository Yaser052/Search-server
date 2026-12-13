package com.globalstratumhunter.coins

import org.junit.Assert.*
import org.junit.Test

class Sha256AlgorithmVerifierTest {

  @Test
  fun `verifies SHA-256d PoW coin from technical metadata`() {
    val verdict = Sha256AlgorithmVerifier.verifyFromMetadata(
      algorithmMetadata = "SHA-256d",
      technicalDescription = "Peer-to-peer proof-of-work currency using double SHA-256.",
      proofType = "Proof of Work"
    )
    assertTrue(verdict.isSha256Family)
    assertEquals("SHA-256d", verdict.exactAlgorithm)
    assertTrue(verdict.confidence > 0.9)
  }

  @Test
  fun `rejects wrapped BTC token even with BTC ticker resemblance`() {
    val verdict = Sha256AlgorithmVerifier.verifyFromMetadata(
      algorithmMetadata = "ERC-20",
      technicalDescription = "Wrapped Bitcoin on Ethereum",
      proofType = "Token",
      isTokenOrWrapped = true
    )
    assertFalse(verdict.isSha256Family)
  }

  @Test
  fun `rejects Scrypt and RandomX PoW algorithms`() {
    val scrypt = Sha256AlgorithmVerifier.verifyFromMetadata("Scrypt", proofType = "Proof of Work")
    val randomx = Sha256AlgorithmVerifier.verifyFromMetadata("RandomX", proofType = "Proof of Work")
    assertFalse(scrypt.isSha256Family)
    assertFalse(randomx.isSha256Family)
  }
}
