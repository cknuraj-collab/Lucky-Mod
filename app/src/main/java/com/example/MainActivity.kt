package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.PreferencesRepository
import com.example.data.local.LocalHistoryRepository
import com.example.data.local.LudoControlDatabase
import com.example.network.LanWebSocketManager
import com.example.ui.components.LiveConnectionBadge
import com.example.ui.screens.ArenaScreen
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.DiceLabScreen
import com.example.ui.screens.ModesScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.LudoControlTheme
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.LudoControlViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

const val ROUTE_ARENA = "arena"
const val ROUTE_MODES = "modes"
const val ROUTE_DICE_LAB = "dice_lab"
const val ROUTE_CONNECT = "connect"
const val ROUTE_MONITOR = "monitor"

data class NavTab(
  val route: String,
  val labelRes: Int,
  val icon: ImageVector,
  val testTag: String,
)

private val NAV_TABS =
  listOf(
    NavTab(ROUTE_ARENA, R.string.nav_arena, Icons.Rounded.GridView, "nav_tab_arena"),
    NavTab(ROUTE_MODES, R.string.nav_modes, Icons.Rounded.Tune, "nav_tab_modes"),
    NavTab(ROUTE_DICE_LAB, R.string.nav_dice_lab, Icons.Rounded.Casino, "nav_tab_dice_lab"),
    NavTab(ROUTE_CONNECT, R.string.nav_connect, Icons.Rounded.WifiTethering, "nav_tab_connect"),
    NavTab(ROUTE_MONITOR, R.string.nav_monitor, Icons.Rounded.MonitorHeart, "nav_tab_monitor"),
  )

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      LudoControlTheme {
        MainShell()
      }
    }
  }
}

@Composable
private fun MainShell() {
  val viewModel: LudoControlViewModel =
    viewModel(
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val db = LudoControlDatabase.getInstance(app)
            val localHistoryRepo = LocalHistoryRepository(db.ludoLocalDao())
            val prefsRepo = PreferencesRepository(app)
            val lanScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val lanManager = LanWebSocketManager(app, lanScope)
            LudoControlViewModel(
              localHistoryRepo = localHistoryRepo,
              prefsRepo = prefsRepo,
              lanManager = lanManager,
            )
          }
        },
    )

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: ROUTE_ARENA
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(state.statusBanner) {
    val msg = state.statusBanner
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearBanner()
    }
  }

  val navigateToTab: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
    val useRail = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useRail) {
        NavigationRail(
          containerColor = ObsidianSurface,
          contentColor = TextPrimary,
          modifier =
            Modifier
              .fillMaxHeight()
              .windowInsetsPadding(WindowInsets.safeDrawing)
              .border(1.dp, BorderSubtle),
        ) {
          Spacer(Modifier.size(16.dp))
          NAV_TABS.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationRailItem(
              selected = selected,
              onClick = { navigateToTab(tab.route) },
              icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
              label = { Text(stringResource(tab.labelRes), style = MaterialTheme.typography.labelSmall) },
              modifier = Modifier.testTag(tab.testTag),
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = TextPrimary,
                  selectedTextColor = CrimsonBright,
                  indicatorColor = CrimsonCore,
                  unselectedIconColor = TextSecondary,
                  unselectedTextColor = TextSecondary,
                ),
            )
          }
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        containerColor = ObsidianVoid,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .border(1.dp, BorderSubtle)
                .windowInsetsPadding(WindowInsets(0))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "LUDO CONTROL ENGINE",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(CrimsonCore.copy(alpha = 0.25f))
                      .border(1.dp, CrimsonCore.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                      .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                  Text(
                    text = state.gameState.activeGlobalMode.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonBright,
                  )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(4.dp))
                      .background(StatusOnline.copy(alpha = 0.14f))
                      .border(1.dp, StatusOnline.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                      .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                  Text(
                    text = "OFFLINE ENGINE • PIN ${state.networkState.pairingPin}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusOnline,
                  )
                }
              }
            }

            LiveConnectionBadge(
              status = state.networkState.status,
              peerCount = state.unifiedPeers.size,
            )
          }
        },
        bottomBar = {
          if (!useRail) {
            NavigationBar(
              containerColor = ObsidianSurface,
              contentColor = TextPrimary,
              tonalElevation = 0.dp,
            ) {
              NAV_TABS.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTab(tab.route) },
                  icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                  label = { Text(stringResource(tab.labelRes), style = MaterialTheme.typography.labelSmall) },
                  modifier = Modifier.testTag(tab.testTag),
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = TextPrimary,
                      selectedTextColor = CrimsonBright,
                      indicatorColor = CrimsonCore,
                      unselectedIconColor = TextSecondary,
                      unselectedTextColor = TextSecondary,
                    ),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          NavHost(
            navController = navController,
            startDestination = ROUTE_ARENA,
          ) {
            composable(ROUTE_ARENA) {
              ArenaScreen(
                state = state,
                onRollDice = viewModel::rollCurrentOrSelectedPlayer,
                onSelectManualDiceNumber = viewModel::selectAndRollManualNumber,
                onTokenTap = viewModel::onTokenTapped,
                onResetGame = viewModel::resetLudoGame,
                onToggleAutoTesting = viewModel::toggleAutoDiceTesting,
                onOpenModesTab = { navigateToTab(ROUTE_MODES) },
              )
            }
            composable(ROUTE_MODES) {
              ModesScreen(
                state = state,
                onToggleModeSwitch = viewModel::setTestingModeSwitch,
                onToggleGodUnlock = viewModel::setGodModeUnlockAnyRoll,
              )
            }
            composable(ROUTE_DICE_LAB) {
              DiceLabScreen(
                state = state,
                onSelectControlPlayer = viewModel::selectControlPlayer,
                onSelectManualNumber = viewModel::selectAndRollManualNumber,
                onRollPlayer = viewModel::rollCurrentOrSelectedPlayer,
                onToggleManualMode = viewModel::setPlayerManualDiceMode,
                onToggleRandomMode = viewModel::setPlayerRandomMode,
                onToggleAutoTesting = viewModel::toggleAutoDiceTesting,
                onSelectPlayerMode = viewModel::setPlayerTestingMode,
                onUpdatePlayerWeight = viewModel::updatePlayerWeight,
                onRunBatchSimulation = viewModel::runBatchSimulation,
              )
            }
            composable(ROUTE_CONNECT) {
              ConnectScreen(
                state = state,
                onToggleHostOptIn = viewModel::toggleHostOptIn,
                onRegenerateCode = viewModel::regeneratePairingCode,
                onJoinSixDigitCode = viewModel::joinWithSixDigitCode,
                onToggleNearbyDiscovery = viewModel::toggleNearbyDiscovery,
                onConnectManualIp = viewModel::connectManualIp,
                onQrDecoded = viewModel::connectFromQrString,
                onConnectLoopback = viewModel::connectLoopbackTest,
                onReconnect = viewModel::reconnectSession,
                onDisconnectAll = viewModel::disconnectAll,
                onRespondPendingRequest = viewModel::respondToPendingRequest,
                onReconnectHistory = viewModel::reconnectHistoryEntry,
                onRemoveHistory = viewModel::removeHistoryEntry,
                onClearHistory = viewModel::clearPairingHistory,
                onUpdateDeviceAlias = viewModel::updateDeviceAlias,
                onToggleAutoReconnect = viewModel::toggleAutoReconnect,
              )
            }
            composable(ROUTE_MONITOR) {
              MonitorScreen(
                state = state,
                onSelectDevice = viewModel::selectMonitorDevice,
                onUpdateSharingPermissions = viewModel::updateSharingPermissions,
                onReconnect = viewModel::reconnectSession,
                onDisconnectDevice = viewModel::disconnectPeer,
              )
            }
          }
        }
      }
    }
  }
}
