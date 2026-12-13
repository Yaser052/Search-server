package com.globalstratumhunter.pools

import com.globalstratumhunter.core.PaymentModel
import org.junit.Assert.*
import org.junit.Test

class PoolClassifierTest {

  @Test
  fun `classifies solo, pplns, fpps, and extracts min difficulty hints`() {
    val text = "Solo mining pool with FPPS and PPLNS options. Starting difficulty: 1024"
    val models = PoolClassifier.detectPaymentModels(text, "CKPool Solo")
    assertTrue(PaymentModel.SOLO in models)
    assertTrue(PaymentModel.FPPS in models)
    assertTrue(PaymentModel.PPLNS in models)
    assertEquals("1024", PoolClassifier.extractMinDifficultyHint(text))
  }
}
