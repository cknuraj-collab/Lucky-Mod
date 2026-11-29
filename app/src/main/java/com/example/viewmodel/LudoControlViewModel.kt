package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PreferencesRepository
import com.example.data.local.LocalHistoryRepository
import com.example.data.local.PairingHistoryEntity
import com.example.data.local.TelemetryEventEntity
import com.example.engine.LudoGameEngine
import com.example.model.BatchSimulationResult
import com.example.model.LudoGameState
import com.example.model.NetworkUiState
import com.example.model.PlayerColor
import com.example.model.RemoteDeviceTelemetry
import com.example.model.SharingPermissions
import com.example.model.TestingMode
import com.example.network.LanWebSocketManager
import com.example.network.QrCodeUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MainDashboardState(
  val gameState: LudoGameState = LudoGameEngine.createInitialState(),
  val selectedControlPlayer: PlayerColor = PlayerColor.RED,
  val manualDiceModePlayers: Set<PlayerColor> = emptySet(),
  val autoDiceTestingActive: Boolean = false,
  val autoTestIntervalMs: Long = 1000L,
  val batchSimulation: BatchSimulationResult? = null,
  val networkState: NetworkUiState = NetworkUiState(),
  val unifiedPeers: List<RemoteDeviceTelemetry> = emptyList(),
  val pairingHistory: List<PairingHistoryEntity> = emptyList(),
  val persistentEvents: List<TelemetryEventEntity> = emptyList(),
  val selectedMonitorDeviceId: String? = null,
  val statusBanner: String? = null,
)

class LudoControlViewModel(
  private val localHistoryRepo: LocalHistoryRepository,
  private val prefsRepo: PreferencesRepository,
  private val lanManager: LanWebSocketManager,
) : ViewModel() {

  private val _gameState = MutableStateFlow(LudoGameEngine.createInitialState())
  private val _selectedControlPlayer = MutableStateFlow(PlayerColor.RED)
  private val _manualDiceModePlayers = MutableStateFlow<Set<PlayerColor>>(emptySet())
  private val _autoDiceTestingActive = MutableStateFlow(false)
  private val _batchSimulation = MutableStateFlow<BatchSimulationResult?>(null)
  private val _selectedMonitorDeviceId = MutableStateFlow<String?>(null)
  private val _statusBanner = MutableStateFlow<String?>(null)

  private var autoTestJob: Job? = null

  val uiState: StateFlow<MainDashboardState> =
    combine(
      _gameState,
      _selectedControlPlayer,
      _manualDiceModePlayers,
      _autoDiceTestingActive,
      _batchSimulation,
      lanManager.state,
      localHistoryRepo.pairingHistoryFlow,
      localHistoryRepo.recentEventsFlow,
      _selectedMonitorDeviceId,
      _statusBanner,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val game = values[0] as LudoGameState
      val selPlayer = values[1] as PlayerColor
      val manualSet = values[2] as Set<PlayerColor>
      val autoActive = values[3] as Boolean
      val batch = values[4] as BatchSimulationResult?
      val net = values[5] as NetworkUiState
      val history = values[6] as List<PairingHistoryEntity>
      val events = values[7] as List<TelemetryEventEntity>
      val selectedMonId = values[8] as String?
      val banner = values[9] as String?

      MainDashboardState(
        gameState = game,
        selectedControlPlayer = selPlayer,
        manualDiceModePlayers = manualSet,
        autoDiceTestingActive = autoActive,
        batchSimulation = batch,
        networkState = net,
        unifiedPeers = net.connectedDevices,
        pairingHistory = history,
        persistentEvents = events,
        selectedMonitorDeviceId = selectedMonId,
        statusBanner = banner,
      )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MainDashboardState())

  init {
    // Restore persistent local preferences cleanly without any network call
    viewModelScope.launch {
      val stored = prefsRepo.prefsFlow.first()
      lanManager.setDeviceName(stored.deviceAlias)
      lanManager.setSharingPermissions(stored.sharingPermissions)
      lanManager.setAutoReconnectEnabled(stored.autoReconnectEnabled)
      if (stored.savedPairingPin.length == 6) {
        lanManager.setInitialPairingPinIfEmpty(stored.savedPairingPin)
      } else {
        prefsRepo.savePairingPin(lanManager.state.value.pairingPin)
      }
      _gameState.update {
        LudoGameEngine.createInitialState(stored.activeMode).copy(
          godModeUnlockAnyRoll = stored.godModeUnlockAnyRoll
        )
      }
    }

    // Listen to live connection & disconnection alerts and save to Room local database
    viewModelScope.launch {
      lanManager.connectionEvents.collect { evt ->
        if (evt.connected) {
          localHistoryRepo.recordPairedDevice(
            deviceId = evt.deviceId,
            deviceName = evt.deviceName,
            ipAddress = evt.ipAddress,
            port = evt.port,
            pairingPin = evt.pairingPin,
            transportType = evt.transportLabel,
            status = "Connected",
          )
          localHistoryRepo.logEvent(
            sourceDeviceName = evt.deviceName,
            eventType = "CONNECTED",
            message = "Connected ${evt.deviceName} (${evt.ipAddress}:${evt.port}) via ${evt.transportLabel}",
          )
          prefsRepo.saveLastPairedTarget(evt.ipAddress, evt.port, evt.pairingPin)
          _statusBanner.value = "Connected: ${evt.deviceName} (${evt.ipAddress})"
          syncTelemetryNow()
        } else {
          localHistoryRepo.markEndpointStatus(evt.ipAddress, evt.port, "Disconnected")
          localHistoryRepo.logEvent(
            sourceDeviceName = evt.deviceName,
            eventType = "DISCONNECTED",
            message = "Disconnected ${evt.deviceName}: ${evt.reason}",
          )
          _statusBanner.value = "Disconnected: ${evt.deviceName}"
        }
      }
    }

    // Battery-efficient telemetry heartbeat: sleeps completely unless at least one peer is connected
    viewModelScope.launch {
      lanManager.state
        .map { it.connectedDevices.isNotEmpty() }
        .distinctUntilChanged()
        .collect { hasPeers ->
          while (hasPeers && isActive && lanManager.state.value.connectedDevices.isNotEmpty()) {
            lanManager.broadcastTelemetry(_gameState.value)
            delay(2000L)
          }
        }
    }
  }

  // --- Testing Modes (Each with Individual ON/OFF Switch) ---

  fun setTestingModeSwitch(mode: TestingMode, enabled: Boolean) {
    val nextMode =
      if (enabled) {
        mode
      } else {
        if (_gameState.value.activeGlobalMode == mode && mode != TestingMode.NORMAL_MODE) {
          TestingMode.NORMAL_MODE
        } else {
          _gameState.value.activeGlobalMode
        }
      }
    applyGlobalMode(nextMode)
  }

  fun setGodModeUnlockAnyRoll(enabled: Boolean) {
    _gameState.update { st ->
      st.copy(
        godModeUnlockAnyRoll = enabled,
        eventLog = (listOf("God Mode Yard Unlock ${if (enabled) "ON" else "OFF"}") + st.eventLog).take(40),
      )
    }
    viewModelScope.launch { prefsRepo.saveGodModeUnlock(enabled) }
  }

  private fun applyGlobalMode(mode: TestingMode) {
    _gameState.update { st ->
      val updatedConfigs =
        st.perPlayerConfigs.mapValues { (_, cfg) ->
          cfg.copy(
            mode = mode,
            customWeights = mode.defaultWeights,
            useRandomMode = mode == TestingMode.NORMAL_MODE,
          )
        }
      st.copy(
        activeGlobalMode = mode,
        perPlayerConfigs = updatedConfigs,
        eventLog = (listOf("Mode switched ON: ${mode.label}") + st.eventLog).take(40),
      )
    }
    syncTelemetryNow()
    viewModelScope.launch {
      prefsRepo.saveActiveMode(mode)
      localHistoryRepo.logEvent(lanManager.state.value.localDeviceName, "MODE", "Mode switched ON: ${mode.label}")
    }
  }

  // --- Ludo Board & Dice Control ---

  fun selectControlPlayer(player: PlayerColor) {
    _selectedControlPlayer.value = player
  }

  fun rollCurrentOrSelectedPlayer(player: PlayerColor = _gameState.value.currentTurn) {
    _gameState.update { LudoGameEngine.executeDiceRoll(it, targetPlayer = player) }
    syncTelemetryNow()
  }

  fun selectAndRollManualNumber(player: PlayerColor, face: Int) {
    val cleanFace = face.coerceIn(1, 6)
    _gameState.update { state ->
      val cleared = if (state.awaitingMove) state.copy(awaitingMove = false, validTokenIds = emptySet()) else state
      LudoGameEngine.executeDiceRoll(cleared, targetPlayer = player, manualFace = cleanFace)
    }
    syncTelemetryNow()
  }

  fun setPlayerManualDiceMode(player: PlayerColor, manualEnabled: Boolean) {
    _manualDiceModePlayers.update { set ->
      if (manualEnabled) set + player else set - player
    }
    if (manualEnabled) {
      _gameState.update { st ->
        val cfg = st.perPlayerConfigs[player] ?: return@update st
        st.copy(perPlayerConfigs = st.perPlayerConfigs + (player to cfg.copy(useRandomMode = false)))
      }
    }
  }

  fun setPlayerRandomMode(player: PlayerColor, randomEnabled: Boolean) {
    if (randomEnabled) {
      _manualDiceModePlayers.update { it - player }
    }
    _gameState.update { st ->
      val cfg = st.perPlayerConfigs[player] ?: return@update st
      val nextCfg =
        if (randomEnabled) {
          cfg.copy(useRandomMode = true, mode = TestingMode.NORMAL_MODE, customWeights = TestingMode.NORMAL_MODE.defaultWeights)
        } else {
          cfg.copy(useRandomMode = false)
        }
      st.copy(
        perPlayerConfigs = st.perPlayerConfigs + (player to nextCfg),
        eventLog = (listOf("${player.displayName}: Random Dice Mode ${if (randomEnabled) "ON" else "OFF"}") + st.eventLog).take(40),
      )
    }
  }

  fun setPlayerTestingMode(player: PlayerColor, mode: TestingMode) {
    _gameState.update { st ->
      val cfg = st.perPlayerConfigs[player] ?: return@update st
      st.copy(
        perPlayerConfigs =
          st.perPlayerConfigs +
            (player to cfg.copy(mode = mode, customWeights = mode.defaultWeights, useRandomMode = mode == TestingMode.NORMAL_MODE)),
        eventLog = (listOf("${player.displayName} mode -> ${mode.label}") + st.eventLog).take(40),
      )
    }
  }

  fun updatePlayerWeight(player: PlayerColor, faceIndex: Int, weight: Int) {
    _gameState.update { st ->
      val cfg = st.perPlayerConfigs[player] ?: return@update st
      val mutable = cfg.customWeights.toMutableList()
      if (faceIndex in 0..5) mutable[faceIndex] = weight.coerceIn(0, 100)
      val normalized = LudoGameEngine.normalizeWeights(mutable)
      st.copy(
        perPlayerConfigs = st.perPlayerConfigs + (player to cfg.copy(customWeights = normalized, useRandomMode = false))
      )
    }
  }

  fun toggleAutoDiceTesting(enabled: Boolean) {
    _autoDiceTestingActive.value = enabled
    autoTestJob?.cancel()
    if (!enabled) return
    autoTestJob =
      viewModelScope.launch {
        _gameState.update { st ->
          st.copy(eventLog = (listOf("Automatic Dice Testing Mode STARTED") + st.eventLog).take(40))
        }
        while (isActive && _autoDiceTestingActive.value) {
          val state = _gameState.value
          if (state.winner != null) {
            _autoDiceTestingActive.value = false
            break
          }
          if (state.awaitingMove && state.validTokenIds.isNotEmpty()) {
            val bestTokenId = chooseBestTestingToken(state)
            _gameState.update { LudoGameEngine.moveToken(it, bestTokenId) }
          } else {
            _gameState.update { LudoGameEngine.executeDiceRoll(it, targetPlayer = it.currentTurn) }
          }
          syncTelemetryNow()
          delay(750L)
        }
      }
  }

  private fun chooseBestTestingToken(state: LudoGameState): Int {
    val validTokens = state.tokens.filter { it.id in state.validTokenIds }
    return validTokens.maxByOrNull { it.progress }?.id ?: state.validTokenIds.first()
  }

  fun onTokenTapped(tokenId: Int) {
    val st = _gameState.value
    if (st.awaitingMove && tokenId in st.validTokenIds) {
      _gameState.update { LudoGameEngine.moveToken(it, tokenId) }
      syncTelemetryNow()
    } else if (st.activeGlobalMode == TestingMode.GOD_MODE) {
      _gameState.update { LudoGameEngine.godModeAdvanceToken(it, tokenId, steps = 6) }
      syncTelemetryNow()
    }
  }

  fun resetLudoGame() {
    autoTestJob?.cancel()
    _autoDiceTestingActive.value = false
    val mode = _gameState.value.activeGlobalMode
    val godUnlock = _gameState.value.godModeUnlockAnyRoll
    _gameState.value = LudoGameEngine.createInitialState(mode).copy(godModeUnlockAnyRoll = godUnlock)
    syncTelemetryNow()
  }

  fun runBatchSimulation(player: PlayerColor, sampleSize: Int) {
    val cfg = _gameState.value.perPlayerConfigs[player] ?: return
    val result = LudoGameEngine.runBatchSimulation(player, cfg.customWeights, cfg.useRandomMode, sampleSize)
    _batchSimulation.value = result
  }

  // --- 100% Offline Pairing & Local WebSocket Sync ---

  fun toggleHostOptIn(enable: Boolean) {
    lanManager.toggleHostOptIn(enable)
    _statusBanner.value =
      if (enable) {
        "Offline Host ON • PIN ${lanManager.state.value.pairingPin}"
      } else {
        "Offline Host stopped"
      }
  }

  fun regeneratePairingCode() {
    val newCode = lanManager.regeneratePairingCode()
    viewModelScope.launch { prefsRepo.savePairingPin(newCode) }
    _statusBanner.value = "New 6-digit code: $newCode"
  }

  fun joinWithSixDigitCode(code: String) {
    lanManager.pairBySixDigitCodeOffline(code) { errorMsg ->
      _statusBanner.value = errorMsg
    }
  }

  fun toggleNearbyDiscovery(enable: Boolean) {
    lanManager.toggleNearbyDiscovery(enable)
  }

  fun connectManualIp(host: String, port: Int, pin: String) {
    lanManager.connectViaWebSocket(host, port, pin, autoQrApprove = false, transportLabel = "Manual IP WebSocket")
    viewModelScope.launch { prefsRepo.saveLastPairedTarget(host, port, pin) }
  }

  fun connectFromQrString(raw: String): Boolean {
    val parsed = QrCodeUtils.decodePairingPayload(raw) ?: return false
    if (parsed.host.isNotBlank()) {
      lanManager.connectViaWebSocket(
        host = parsed.host,
        port = parsed.port,
        pin = parsed.pin,
        autoQrApprove = true,
        transportLabel = "QR Code Pairing",
      )
    } else if (parsed.pin.length == 6 && parsed.pin.all { it.isDigit() }) {
      joinWithSixDigitCode(parsed.pin)
    }
    return true
  }

  fun connectLoopbackTest() {
    lanManager.connectLoopbackSelfTest()
  }

  fun respondToPendingRequest(requestId: String, approve: Boolean) {
    lanManager.respondToPendingPairRequest(requestId, approve)
  }

  fun reconnectSession() {
    val activeDevices = lanManager.state.value.connectedDevices
    if (activeDevices.isNotEmpty()) {
      _statusBanner.value = "Already synced with ${activeDevices.size} peer(s)."
      return
    }
    viewModelScope.launch {
      val prefs = prefsRepo.prefsFlow.first()
      if (prefs.lastPairedHost.isNotBlank()) {
        lanManager.connectViaWebSocket(
          host = prefs.lastPairedHost,
          port = prefs.lastPairedPort,
          pin = prefs.lastPairedPin,
          autoQrApprove = false,
          transportLabel = "Reconnect",
        )
      } else {
        lanManager.reconnectLastWebSocketPeer()
      }
    }
  }

  fun reconnectHistoryEntry(entry: PairingHistoryEntity) {
    lanManager.connectViaWebSocket(
      host = entry.ipAddress,
      port = entry.port,
      pin = entry.pairingPin,
      autoQrApprove = entry.pairingPin.isNotBlank(),
      transportLabel = entry.transportType,
    )
  }

  fun removeHistoryEntry(id: Long) {
    viewModelScope.launch { localHistoryRepo.removePairingEntry(id) }
  }

  fun clearPairingHistory() {
    viewModelScope.launch { localHistoryRepo.clearPairingHistory() }
  }

  fun disconnectPeer(deviceId: String) {
    lanManager.disconnectDevice(deviceId)
  }

  fun disconnectAll() {
    lanManager.state.value.connectedDevices.forEach { lanManager.disconnectDevice(it.deviceId) }
    _statusBanner.value = "Disconnected from all paired devices"
  }

  fun updateSharingPermissions(permissions: SharingPermissions) {
    lanManager.setSharingPermissions(permissions)
    syncTelemetryNow()
    viewModelScope.launch {
      prefsRepo.saveSharingPermissions(permissions)
    }
  }

  fun updateDeviceAlias(alias: String) {
    lanManager.setDeviceName(alias)
    viewModelScope.launch {
      prefsRepo.saveDeviceAlias(alias)
    }
  }

  fun toggleAutoReconnect(enabled: Boolean) {
    lanManager.setAutoReconnectEnabled(enabled)
    viewModelScope.launch { prefsRepo.saveAutoReconnect(enabled) }
  }

  fun selectMonitorDevice(deviceId: String?) {
    _selectedMonitorDeviceId.value = deviceId
  }

  fun clearBanner() {
    _statusBanner.value = null
  }

  private fun syncTelemetryNow() {
    lanManager.broadcastTelemetry(_gameState.value)
  }

  override fun onCleared() {
    super.onCleared()
    autoTestJob?.cancel()
    lanManager.shutdown()
  }
}
