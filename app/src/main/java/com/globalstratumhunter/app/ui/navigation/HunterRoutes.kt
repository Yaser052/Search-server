package com.globalstratumhunter.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface HunterRoute {
  @Serializable data object Dashboard : HunterRoute
  @Serializable data object WorldwideDiscovery : HunterRoute
  @Serializable data object Sha256Coins : HunterRoute
  @Serializable data object MiningPools : HunterRoute
  @Serializable data object SoloMiningPools : HunterRoute
  @Serializable data object StratumServers : HunterRoute
  @Serializable data class ServerBenchmark(val endpointId: String? = null) : HunterRoute
  @Serializable data object BestServers : HunterRoute
  @Serializable data object BitaxeGammaMode : HunterRoute
  @Serializable data object Favorites : HunterRoute
  @Serializable data object DiscoveryHistory : HunterRoute
  @Serializable data object SourceExplorer : HunterRoute
  @Serializable data object Settings : HunterRoute
  @Serializable data object GlobalMap : HunterRoute
  @Serializable data object ExploreHub : HunterRoute
}
