package com.globalstratumhunter.core

import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest

object UrlSafetyValidator {

  fun isSafePublicHttpUrl(rawUrl: String): Boolean {
    return try {
      val uri = URI(rawUrl.trim())
      val scheme = uri.scheme?.lowercase() ?: return false
      if (scheme != "https" && scheme != "http") return false
      val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
      if (host.isBlank()) return false
      if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false
      if (isLiteralPrivateOrLoopback(host)) return false
      true
    } catch (_: Exception) {
      false
    }
  }

  fun isSafeResolvedAddress(address: InetAddress): Boolean {
    return !(address.isLoopbackAddress ||
      address.isSiteLocalAddress ||
      address.isLinkLocalAddress ||
      address.isAnyLocalAddress ||
      address.isMulticastAddress)
  }

  private fun isLiteralPrivateOrLoopback(host: String): Boolean {
    val clean = host.removePrefix("[").removeSuffix("]")
    if (clean == "::1" || clean == "::" || clean.startsWith("fe80:") || clean.startsWith("fc") || clean.startsWith("fd")) {
      return true
    }
    val ipv4Match = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(clean) ?: return false
    val a = ipv4Match.groupValues[1].toIntOrNull() ?: return true
    val b = ipv4Match.groupValues[2].toIntOrNull() ?: return true
    return a == 0 ||
      a == 10 ||
      a == 127 ||
      (a == 169 && b == 254) ||
      (a == 172 && b in 16..31) ||
      (a == 192 && b == 168) ||
      a >= 224
  }
}

object DeterministicId {
  fun sha256(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.take(16).joinToString("") { "%02x".format(it) }
  }
}
