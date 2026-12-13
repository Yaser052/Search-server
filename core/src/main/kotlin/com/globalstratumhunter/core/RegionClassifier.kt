package com.globalstratumhunter.core

object RegionClassifier {

  data class GeoGuess(
    val continent: GeoContinent,
    val countryCode: String?,
    val publishedLabel: String?
  )

  fun classifyFromPublishedMetadata(
    hostname: String,
    publishedRegion: String? = null,
    evidenceText: String = ""
  ): GeoGuess {
    val combined = listOfNotNull(publishedRegion, hostname, evidenceText)
      .joinToString(" ")
      .lowercase()

    // Explicit published region / subdomain tags only — never inferred from device location.
    return when {
      containsToken(combined, "us-east", "us-west", "na.", "us.", "usa", "north america", "ashburn", "ny.", "ca.", "canada", "toronto", "dallas", "virginia") ->
        GeoGuess(GeoContinent.NORTH_AMERICA, if (combined.contains("canada") || combined.contains("ca.") || combined.contains("toronto")) "CA" else "US", publishedRegion ?: "North America")

      containsToken(combined, "sa-east", "latam", "brazil", "sao paulo", "south america", "br.") ->
        GeoGuess(GeoContinent.SOUTH_AMERICA, "BR", publishedRegion ?: "South America")

      containsToken(combined, "eu.", "europe", "eu-west", "eu-central", "de.", "germany", "frankfurt", "falkenstein", "fi.", "finland", "helsinki", "nl.", "amsterdam", "uk.", "london", "fr.", "paris", "ch.", "zurich", "pl.", "se.", "es.") ->
        GeoGuess(
          GeoContinent.EUROPE,
          when {
            containsToken(combined, "de.", "germany", "frankfurt", "falkenstein") -> "DE"
            containsToken(combined, "fi.", "finland", "helsinki") -> "FI"
            containsToken(combined, "nl.", "amsterdam") -> "NL"
            containsToken(combined, "uk.", "london") -> "GB"
            containsToken(combined, "fr.", "paris") -> "FR"
            else -> "EU"
          },
          publishedRegion ?: "Europe"
        )

      containsToken(combined, "me.", "middle east", "uae", "dubai", "ae.", "bahrain", "bh.", "saudi", "sa.", "riyadh", "oman", "qatar", "tr.", "istanbul") ->
        GeoGuess(
          GeoContinent.MIDDLE_EAST,
          when {
            containsToken(combined, "uae", "dubai", "ae.") -> "AE"
            containsToken(combined, "saudi", "riyadh") -> "SA"
            containsToken(combined, "bahrain", "bh.") -> "BH"
            containsToken(combined, "tr.", "istanbul") -> "TR"
            else -> "ME"
          },
          publishedRegion ?: "Middle East"
        )

      containsToken(combined, "asia", "ap.", "ap-southeast", "ap-northeast", "sg.", "singapore", "jp.", "tokyo", "japan", "hk.", "hongkong", "hong kong", "cn.", "china", "kr.", "seoul", "tw.", "in.", "mumbai", "ru.", "moscow") ->
        GeoGuess(
          GeoContinent.ASIA,
          when {
            containsToken(combined, "sg.", "singapore") -> "SG"
            containsToken(combined, "jp.", "tokyo", "japan") -> "JP"
            containsToken(combined, "hk.", "hongkong", "hong kong") -> "HK"
            containsToken(combined, "cn.", "china") -> "CN"
            containsToken(combined, "kr.", "seoul") -> "KR"
            containsToken(combined, "in.", "mumbai") -> "IN"
            else -> "AP"
          },
          publishedRegion ?: "Asia"
        )

      containsToken(combined, "au.", "oceania", "sydney", "melbourne", "australia", "nz.") ->
        GeoGuess(GeoContinent.OCEANIA, "AU", publishedRegion ?: "Oceania")

      containsToken(combined, "af.", "africa", "za.", "johannesburg", "cape town", "egypt", "cairo") ->
        GeoGuess(GeoContinent.AFRICA, if (containsToken(combined, "za.", "johannesburg")) "ZA" else "AF", publishedRegion ?: "Africa")

      containsToken(combined, "global", "anycast", "auto", "geo") ->
        GeoGuess(GeoContinent.GLOBAL_ANYCAST, "GLOBAL", publishedRegion ?: "Global Anycast")

      else -> GeoGuess(GeoContinent.UNKNOWN, null, publishedRegion)
    }
  }

  private fun containsToken(haystack: String, vararg tokens: String): Boolean {
    return tokens.any { token ->
      if (token.endsWith(".")) {
        haystack.contains("://$token") || haystack.contains(" $token") || haystack.startsWith(token) || haystack.contains(".$token")
      } else {
        haystack.contains(token)
      }
    }
  }
}
