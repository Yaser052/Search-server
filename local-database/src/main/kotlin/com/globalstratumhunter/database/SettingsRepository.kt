package com.globalstratumhunter.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.globalstratumhunter.core.BenchmarkProfile
import com.globalstratumhunter.core.RankingWeights
import com.globalstratumhunter.core.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "stratum_hunter_prefs")

class SettingsRepository(private val context: Context) {

  private object Keys {
    val LANGUAGE = stringPreferencesKey("language_code")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val BENCHMARK_ATTEMPTS = intPreferencesKey("benchmark_attempts")
    val WEIGHT_LATENCY = doublePreferencesKey("weight_latency")
    val WEIGHT_JITTER = doublePreferencesKey("weight_jitter")
    val WEIGHT_RELIABILITY = doublePreferencesKey("weight_reliability")
    val WEIGHT_STRATUM = doublePreferencesKey("weight_stratum")
    val WEIGHT_VALIDATION = doublePreferencesKey("weight_validation")
    val DISCOVERY_INTERVAL_MIN = intPreferencesKey("discovery_interval_min")
    val REVALIDATION_INTERVAL_MIN = intPreferencesKey("revalidation_interval_min")
    val PAUSED = booleanPreferencesKey("background_discovery_paused")
    val SEARCH_API_KEY = stringPreferencesKey("custom_search_api_key")
    val BACKEND_URL = stringPreferencesKey("custom_backend_url")
  }

  val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
    val attempts = prefs[Keys.BENCHMARK_ATTEMPTS] ?: 10
    val profile = BenchmarkProfile.entries.firstOrNull { it.attempts == attempts } ?: BenchmarkProfile.ATTEMPTS_10
    UserPreferences(
      languageCode = prefs[Keys.LANGUAGE] ?: "en",
      themeMode = prefs[Keys.THEME_MODE] ?: "DARK",
      defaultBenchmarkProfile = profile,
      rankingWeights = RankingWeights(
        latencyWeight = prefs[Keys.WEIGHT_LATENCY] ?: 0.25,
        jitterWeight = prefs[Keys.WEIGHT_JITTER] ?: 0.25,
        reliabilityWeight = prefs[Keys.WEIGHT_RELIABILITY] ?: 0.20,
        stratumResponseWeight = prefs[Keys.WEIGHT_STRATUM] ?: 0.20,
        protocolValidationWeight = prefs[Keys.WEIGHT_VALIDATION] ?: 0.10
      ),
      sourceDiscoveryIntervalMinutes = prefs[Keys.DISCOVERY_INTERVAL_MIN] ?: 60,
      endpointRevalidationIntervalMinutes = prefs[Keys.REVALIDATION_INTERVAL_MIN] ?: 15,
      backgroundDiscoveryPaused = prefs[Keys.PAUSED] ?: false,
      customSearchApiKey = prefs[Keys.SEARCH_API_KEY] ?: "",
      customBackendUrl = prefs[Keys.BACKEND_URL] ?: ""
    )
  }

  suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    context.dataStore.edit { prefs ->
      val current = UserPreferences(
        languageCode = prefs[Keys.LANGUAGE] ?: "en",
        themeMode = prefs[Keys.THEME_MODE] ?: "DARK",
        defaultBenchmarkProfile = BenchmarkProfile.entries.firstOrNull {
          it.attempts == (prefs[Keys.BENCHMARK_ATTEMPTS] ?: 10)
        } ?: BenchmarkProfile.ATTEMPTS_10,
        rankingWeights = RankingWeights(
          latencyWeight = prefs[Keys.WEIGHT_LATENCY] ?: 0.25,
          jitterWeight = prefs[Keys.WEIGHT_JITTER] ?: 0.25,
          reliabilityWeight = prefs[Keys.WEIGHT_RELIABILITY] ?: 0.20,
          stratumResponseWeight = prefs[Keys.WEIGHT_STRATUM] ?: 0.20,
          protocolValidationWeight = prefs[Keys.WEIGHT_VALIDATION] ?: 0.10
        ),
        sourceDiscoveryIntervalMinutes = prefs[Keys.DISCOVERY_INTERVAL_MIN] ?: 60,
        endpointRevalidationIntervalMinutes = prefs[Keys.REVALIDATION_INTERVAL_MIN] ?: 15,
        backgroundDiscoveryPaused = prefs[Keys.PAUSED] ?: false,
        customSearchApiKey = prefs[Keys.SEARCH_API_KEY] ?: "",
        customBackendUrl = prefs[Keys.BACKEND_URL] ?: ""
      )
      val next = transform(current)
      prefs[Keys.LANGUAGE] = next.languageCode
      prefs[Keys.THEME_MODE] = next.themeMode
      prefs[Keys.BENCHMARK_ATTEMPTS] = next.defaultBenchmarkProfile.attempts
      prefs[Keys.WEIGHT_LATENCY] = next.rankingWeights.latencyWeight
      prefs[Keys.WEIGHT_JITTER] = next.rankingWeights.jitterWeight
      prefs[Keys.WEIGHT_RELIABILITY] = next.rankingWeights.reliabilityWeight
      prefs[Keys.WEIGHT_STRATUM] = next.rankingWeights.stratumResponseWeight
      prefs[Keys.WEIGHT_VALIDATION] = next.rankingWeights.protocolValidationWeight
      prefs[Keys.DISCOVERY_INTERVAL_MIN] = next.sourceDiscoveryIntervalMinutes
      prefs[Keys.REVALIDATION_INTERVAL_MIN] = next.endpointRevalidationIntervalMinutes
      prefs[Keys.PAUSED] = next.backgroundDiscoveryPaused
      prefs[Keys.SEARCH_API_KEY] = next.customSearchApiKey
      prefs[Keys.BACKEND_URL] = next.customBackendUrl
    }
  }
}
