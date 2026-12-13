package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.theme.GlobalStratumHunterTheme
import com.globalstratumhunter.app.ui.MainViewModel
import com.globalstratumhunter.app.ui.i18n.ArabicStrings
import com.globalstratumhunter.app.ui.i18n.EnglishStrings
import com.globalstratumhunter.app.ui.i18n.LocalStrings
import com.globalstratumhunter.app.ui.navigation.HunterRoute
import com.globalstratumhunter.app.ui.screens.*
import com.globalstratumhunter.core.StratumEndpoint

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      StratumHunterRootApp()
    }
  }
}

private data class TopNavTab(
  val label: String,
  val icon: ImageVector,
  val route: HunterRoute,
  val tag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StratumHunterRootApp(viewModel: MainViewModel = viewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val isArabic = state.preferences.languageCode == "ar"
  val strings = if (isArabic) ArabicStrings else EnglishStrings
  val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
  val context = LocalContext.current

  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination

  var inspectedEndpoint by remember { mutableStateOf<StratumEndpoint?>(null) }

  val topTabs = listOf(
    TopNavTab(strings.navDashboard, Icons.Filled.Dashboard, HunterRoute.Dashboard, "nav_dashboard"),
    TopNavTab(strings.navDiscovery, Icons.Filled.Radar, HunterRoute.WorldwideDiscovery, "nav_discovery"),
    TopNavTab(strings.navServers, Icons.Filled.Dns, HunterRoute.StratumServers, "nav_servers"),
    TopNavTab(strings.navBitaxe, Icons.Filled.Memory, HunterRoute.BitaxeGammaMode, "nav_bitaxe"),
    TopNavTab(strings.navMore, Icons.Filled.Explore, HunterRoute.ExploreHub, "nav_more")
  )

  val isTopLevel = topTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true }

  val navigateTop: (HunterRoute) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  CompositionLocalProvider(
    LocalStrings provides strings,
    LocalLayoutDirection provides layoutDir
  ) {
    GlobalStratumHunterTheme(themeMode = state.preferences.themeMode) {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          contentWindowInsets = WindowInsets.safeDrawing,
          topBar = {
            TopAppBar(
              title = { Text(strings.appTitle, style = MaterialTheme.typography.titleLarge) },
              navigationIcon = {
                if (!isTopLevel) {
                  IconButton(
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("top_back_btn")
                  ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                  }
                }
              },
              actions = {
                IconButton(
                  onClick = { navController.navigate(HunterRoute.GlobalMap) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("top_map_btn")
                ) {
                  Icon(Icons.Filled.Public, contentDescription = strings.screenMap)
                }
                IconButton(
                  onClick = { navController.navigate(HunterRoute.Settings) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("top_settings_btn")
                ) {
                  Icon(Icons.Filled.Settings, contentDescription = strings.screenSettings)
                }
              }
            )
          },
          bottomBar = {
            if (!useRail) {
              NavigationBar {
                topTabs.forEach { tab ->
                  val selected = currentDest?.hasRoute(tab.route::class) == true
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateTop(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label, maxLines = 1) },
                    modifier = Modifier.testTag(tab.tag)
                  )
                }
              }
            }
          }
        ) { innerPadding ->
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding)
          ) {
            if (useRail) {
              NavigationRail {
                topTabs.forEach { tab ->
                  val selected = currentDest?.hasRoute(tab.route::class) == true
                  NavigationRailItem(
                    selected = selected,
                    onClick = { navigateTop(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label) },
                    modifier = Modifier.testTag(tab.tag)
                  )
                }
              }
            }

            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              state.statusBannerMessage?.let { msg ->
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.dismissStatusMessage() }) { Text("OK") }
                  }
                }
              }

              Box(modifier = Modifier.widthIn(max = 900.dp).fillMaxSize()) {
                NavHost(
                  navController = navController,
                  startDestination = HunterRoute.Dashboard
                ) {
                  composable<HunterRoute.Dashboard> {
                    GlobalDashboardScreen(
                      state = state,
                      onStartScan = { full -> viewModel.runGlobalDiscovery(full) },
                      onNavigate = { route -> navController.navigate(route) },
                      onInspectEndpoint = { inspectedEndpoint = it },
                      onToggleFavorite = { viewModel.toggleFavorite(it) },
                      onValidateEndpoint = { viewModel.validateEndpoint(it) },
                      onBenchmarkEndpoint = { ep -> navController.navigate(HunterRoute.ServerBenchmark(ep.id)) }
                    )
                  }
                  composable<HunterRoute.WorldwideDiscovery> {
                    WorldwideDiscoveryScreen(
                      state = state,
                      onStartScan = { full -> viewModel.runGlobalDiscovery(full) },
                      onNavigateToMap = { navController.navigate(HunterRoute.GlobalMap) },
                      onNavigateToSources = { navController.navigate(HunterRoute.SourceExplorer) }
                    )
                  }
                  composable<HunterRoute.Sha256Coins> {
                    Sha256CoinsScreen(
                      state = state,
                      onStartScan = { viewModel.runGlobalDiscovery(false) }
                    )
                  }
                  composable<HunterRoute.MiningPools> {
                    MiningPoolsScreen(
                      state = state,
                      soloOnly = false,
                      onStartScan = { viewModel.runGlobalDiscovery(false) }
                    )
                  }
                  composable<HunterRoute.SoloMiningPools> {
                    MiningPoolsScreen(
                      state = state,
                      soloOnly = true,
                      onStartScan = { viewModel.runGlobalDiscovery(false) }
                    )
                  }
                  composable<HunterRoute.StratumServers> {
                    StratumServersScreen(
                      state = state,
                      favoritesOnly = false,
                      onStartScan = { viewModel.runGlobalDiscovery(false) },
                      onToggleFavorite = { viewModel.toggleFavorite(it) },
                      onValidate = { viewModel.validateEndpoint(it) },
                      onBenchmark = { ep -> navController.navigate(HunterRoute.ServerBenchmark(ep.id)) },
                      onInspect = { inspectedEndpoint = it },
                      onExport = { list, fmt -> viewModel.exportEndpoints(context, list, fmt) }
                    )
                  }
                  composable<HunterRoute.Favorites> {
                    StratumServersScreen(
                      state = state,
                      favoritesOnly = true,
                      onStartScan = { viewModel.runGlobalDiscovery(false) },
                      onToggleFavorite = { viewModel.toggleFavorite(it) },
                      onValidate = { viewModel.validateEndpoint(it) },
                      onBenchmark = { ep -> navController.navigate(HunterRoute.ServerBenchmark(ep.id)) },
                      onInspect = { inspectedEndpoint = it },
                      onExport = { list, fmt -> viewModel.exportEndpoints(context, list, fmt) }
                    )
                  }
                  composable<HunterRoute.ServerBenchmark> { entry ->
                    val args = entry.toRoute<HunterRoute.ServerBenchmark>()
                    ServerBenchmarkScreen(
                      state = state,
                      initialEndpointId = args.endpointId,
                      onRunBenchmark = { ep, profile -> viewModel.runBenchmark(ep, profile) },
                      onStartScan = { viewModel.runGlobalDiscovery(false) }
                    )
                  }
                  composable<HunterRoute.BestServers> {
                    BestServersScreen(
                      state = state,
                      onStartScan = { viewModel.runGlobalDiscovery(false) },
                      onToggleFavorite = { viewModel.toggleFavorite(it) },
                      onValidate = { viewModel.validateEndpoint(it) },
                      onBenchmark = { ep -> navController.navigate(HunterRoute.ServerBenchmark(ep.id)) },
                      onInspect = { inspectedEndpoint = it },
                      onExport = { list, fmt -> viewModel.exportEndpoints(context, list, fmt) }
                    )
                  }
                  composable<HunterRoute.BitaxeGammaMode> {
                    BitaxeGammaModeScreen(
                      state = state,
                      onStartScan = { viewModel.runGlobalDiscovery(false) },
                      onBenchmark = { ep -> navController.navigate(HunterRoute.ServerBenchmark(ep.id)) },
                      onInspect = { inspectedEndpoint = it }
                    )
                  }
                  composable<HunterRoute.DiscoveryHistory> {
                    DiscoveryHistoryScreen(state = state)
                  }
                  composable<HunterRoute.SourceExplorer> {
                    SourceExplorerScreen(
                      state = state,
                      onAddCustomSource = { name, url -> viewModel.addCustomSource(name, url) }
                    )
                  }
                  composable<HunterRoute.Settings> {
                    SettingsScreen(
                      state = state,
                      onUpdatePrefs = { viewModel.updatePreferences(it) },
                      onSyncBackend = { viewModel.syncOptionalBackend() },
                      onClearDatabase = { viewModel.clearDatabase() }
                    )
                  }
                  composable<HunterRoute.GlobalMap> {
                    GlobalDiscoveryMapScreen(
                      state = state,
                      onInspect = { inspectedEndpoint = it },
                      onValidate = { viewModel.validateEndpoint(it) },
                      onBenchmark = { ep -> navController.navigate(HunterRoute.ServerBenchmark(ep.id)) },
                      onToggleFavorite = { viewModel.toggleFavorite(it) }
                    )
                  }
                  composable<HunterRoute.ExploreHub> {
                    ExploreHubScreen(onNavigate = { route -> navController.navigate(route) })
                  }
                }
              }
            }
          }

          inspectedEndpoint?.let { selected ->
            val fresh = state.endpoints.firstOrNull { it.id == selected.id } ?: selected
            EndpointDetailSheet(
              endpoint = fresh,
              score = state.scoresByEndpoint[fresh.id],
              metrics = state.latestBenchmarkByEndpoint[fresh.id],
              onDismiss = { inspectedEndpoint = null },
              onBenchmark = {
                inspectedEndpoint = null
                navController.navigate(HunterRoute.ServerBenchmark(fresh.id))
              },
              onValidate = { viewModel.validateEndpoint(fresh) }
            )
          }
        }
      }
    }
  }
}
