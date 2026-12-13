package com.globalstratumhunter.stratum

import org.junit.Assert.*
import org.junit.Test

class StratumClientProtocolTest {

  private val client = StratumV1Client()

  @Test
  fun `validates genuine Stratum V1 mining subscribe and set_difficulty response`() {
    val lines = listOf(
      """{"id":null,"method":"mining.set_difficulty","params":[1024]}""",
      """{"id":1,"result":[[["mining.set_difficulty","deadbeef"],["mining.notify","deadbeef"]],"08000001",4],"error":null}"""
    )
    val parsed = client.parseStratumLines(lines)
    assertTrue(parsed.stratumResponseReceived)
    assertTrue(parsed.stratumVerified)
    assertEquals("08000001", parsed.extranonce1)
    assertEquals(1024.0, parsed.minDifficulty!!, 0.001)
  }

  @Test
  fun `rejects non-JSON HTTP or malformed server banner`() {
    val parsed = client.parseStratumLines(listOf("HTTP/1.1 400 Bad Request", "<html>not stratum</html>"))
    assertFalse(parsed.stratumResponseReceived)
    assertFalse(parsed.stratumVerified)
  }

  @Test
  fun `rejects Stratum error response with null result`() {
    val parsed = client.parseStratumLines(listOf("""{"id":1,"result":null,"error":[20,"Invalid subscribe",null]}"""))
    assertTrue(parsed.stratumResponseReceived)
    assertFalse(parsed.stratumVerified)
  }
}
