package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionStatus
import com.example.model.PlayerColor
import com.example.model.RemoteDeviceTelemetry
import com.example.model.SharingPermissions
import com.example.ui.components.AnimatedCrimsonButton
import com.example.ui.components.LiveConnectionBadge
import com.example.ui.components.SegmentedPartSelector
import com.example.ui.components.TacticalCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MainDashboardState

@Composable
fun MonitorScreen(
  state: MainDashboardState,
  onSelectDevice: (String?) -> Unit,
  onUpdateSharingPermissions: (SharingPermissions) -> Unit,
  onReconnect: () -> Unit,
  onDisconnectDevice: (String) -> Unit,
) {
  val selectedDevice = state.unifiedPeers.firstOrNull { it.deviceId == state.selectedMonitorDeviceId }

  if (selectedDevice != null) {
    BackHandler { onSelectDevice(null) }
    IndividualDeviceDashboard(
      device = selectedDevice,
      onBack = { onSelectDevice(null) },
      onReconnect = onReconnect,
      onDisconnect = {
        onDisconnectDevice(selectedDevice.deviceId)
        onSelectDevice(null)
      },
    )
    return
  }

  val perms = state.networkState.sharingPermissions
  val game = state.gameState
  var selectedPart by rememberSaveable { mutableIntStateOf(0) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Live Fleet Header
      item {
        TacticalCard(highlighted = state.unifiedPeers.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "LIVE MONITORING DASHBOARD",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonBright,
              )
              Text(
                text = "${state.unifiedPeers.size} Paired Device(s) • Offline Sync",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
              )
            }
            LiveConnectionBadge(status = state.networkState.status, peerCount = state.unifiedPeers.size)
          }
          Spacer(Modifier.height(8.dp))
          Text(
            text = "Displays live local player progress and telemetry shared over Wi-Fi or Hotspot WebSocket. Tap any device for its dedicated dashboard.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      item {
        SegmentedPartSelector(
          parts = listOf("1. Paired Devices", "2. Privacy Controls"),
          selectedIndex = selectedPart,
          onSelect = { selectedPart = it },
        )
      }

      if (selectedPart == 0) {
        // Individual Player Progress Monitor (Red, Gold, Cyan, Emerald)
        item {
          TacticalCard {
            Text("INDIVIDUAL PLAYER PROGRESS", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PlayerColor.entries.forEach { player ->
                val pct = game.progressPercentFor(player)
                val active = game.tokens.count { it.player == player && it.isActiveOnBoard }
                val finished = game.tokens.count { it.player == player && it.isFinished }
                val cfg = game.perPlayerConfigs[player]
                Surface(
                  modifier = Modifier.weight(1f).testTag("monitor_player_${player.name.lowercase()}"),
                  shape = RoundedCornerShape(10.dp),
                  color = ObsidianVoid,
                  border = BorderStroke(1.dp, if (game.currentTurn == player) player.color else BorderSubtle),
                ) {
                  Column(modifier = Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(player.color))
                      Spacer(Modifier.width(5.dp))
                      Text(player.displayName, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("$pct%", style = MaterialTheme.typography.titleSmall, color = player.color, fontWeight = FontWeight.Bold)
                    Text("Act $active • Fin $finished", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(cfg?.mode?.shortLabel ?: "STD", style = MaterialTheme.typography.labelSmall, color = CrimsonBright)
                  }
                }
              }
            }
          }
        }

        if (state.unifiedPeers.isEmpty()) {
          item {
            TacticalCard {
              Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(Icons.Rounded.Devices, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(8.dp))
                Text("No Paired Devices Active", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                  text = "Open the Pairing tab to link devices offline via 6-digit code, QR, Wi-Fi/Hotspot scan, or manual IP.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
          }
        } else {
          items(state.unifiedPeers, key = { it.deviceId }) { peer ->
            PeerSummaryCard(
              peer = peer,
              onInspect = { onSelectDevice(peer.deviceId) },
            )
          }
        }

        if (state.persistentEvents.isNotEmpty()) {
          item {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("CONNECTION & ENGINE ALERTS (LOCAL DB)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
          }
          items(state.persistentEvents.take(8), key = { it.id }) { evt ->
            val badgeColor =
              when (evt.eventType) {
                "CONNECTED" -> StatusOnline
                "DISCONNECTED" -> StatusDanger
                else -> CrimsonBright
              }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ObsidianElevated,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(badgeColor))
                Spacer(Modifier.width(8.dp))
                Text(evt.message, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
              }
            }
          }
        }
      } else {
        item {
          TacticalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Lock, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("MY SHARED TELEMETRY PERMISSIONS", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
            }
            Spacer(Modifier.height(8.dp))
            PrivacyToggleRow(
              label = "Share Game Progress",
              checked = perms.shareGameProgress,
              testTag = "share_progress_switch",
              onCheckedChange = { onUpdateSharingPermissions(perms.copy(shareGameProgress = it)) },
            )
            PrivacyToggleRow(
              label = "Share Dice Telemetry",
              checked = perms.shareDiceTelemetry,
              testTag = "share_dice_switch",
              onCheckedChange = { onUpdateSharingPermissions(perms.copy(shareDiceTelemetry = it)) },
            )
            PrivacyToggleRow(
              label = "Share Active Testing Mode",
              checked = perms.shareActiveMode,
              testTag = "share_mode_switch",
              onCheckedChange = { onUpdateSharingPermissions(perms.copy(shareActiveMode = it)) },
            )
          }
        }
      }
      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun PeerSummaryCard(
  peer: RemoteDeviceTelemetry,
  onInspect: () -> Unit,
) {
  val statusColor =
    when (peer.status) {
      ConnectionStatus.CONNECTED -> StatusOnline
      ConnectionStatus.PAIRING_PENDING -> StatusWarning
      else -> StatusOffline
    }

  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onInspect)
        .testTag("monitor_peer_card_${peer.deviceId}"),
    shape = RoundedCornerShape(16.dp),
    color = ObsidianElevated,
    border = BorderStroke(1.dp, BorderSubtle),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(statusColor))
          Spacer(Modifier.width(8.dp))
          Column {
            Text(peer.deviceName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(
              text = "${peer.transportLabel} • ${peer.ipAddress}" + if (peer.latencyMs > 0) " • ${peer.latencyMs}ms" else "",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
        Icon(Icons.Rounded.Visibility, contentDescription = "Open device dashboard", tint = CrimsonBright)
      }

      Spacer(Modifier.height(10.dp))

      if (peer.progressPercent != null) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(
            text = "Turn: ${peer.currentTurn ?: "—"} • #${peer.turnCount ?: 1}",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
          )
          Text(
            text = "${peer.progressPercent}% (${peer.tokensFinished ?: 0}/4 done)",
            style = MaterialTheme.typography.labelMedium,
            color = StatusOnline,
          )
        }
        Spacer(Modifier.height(5.dp))
        LinearProgressIndicator(
          progress = { (peer.progressPercent / 100f).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
          color = CrimsonCore,
          trackColor = ObsidianVoid,
        )
      } else {
        Text("Progress hidden by player privacy settings", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
      }

      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TelemetryChip("Mode: ${peer.activeMode ?: "Hidden"}")
        TelemetryChip("Last Die: ${peer.lastDiceRoll?.toString() ?: "Hidden"}")
      }
    }
  }
}

@Composable
private fun IndividualDeviceDashboard(
  device: RemoteDeviceTelemetry,
  onBack: () -> Unit,
  onReconnect: () -> Unit,
  onDisconnect: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        TacticalCard(highlighted = true) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("monitor_detail_back")) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to monitoring list", tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(device.deviceName, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
              Text(
                text = "${device.transportLabel} • ${device.ipAddress}:${device.port}",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
              )
            }
            LiveConnectionBadge(status = device.status, peerCount = 1)
          }

          Spacer(Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AnimatedCrimsonButton(
              text = "Reconnect",
              testTag = "detail_reconnect_button",
              onClick = onReconnect,
              isSecondary = true,
              modifier = Modifier.weight(1f),
            )
            AnimatedCrimsonButton(
              text = "Disconnect",
              testTag = "detail_disconnect_button",
              onClick = onDisconnect,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      item {
        TacticalCard {
          Text("SHARED PLAYER TELEMETRY", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
          Spacer(Modifier.height(8.dp))
          DetailMetricRow("Active Testing Mode", device.activeMode ?: "Hidden by player")
          DetailMetricRow("Current Turn", device.currentTurn ?: "Hidden by player")
          DetailMetricRow("Last Dice Roll", device.lastDiceRoll?.toString() ?: "Hidden by player")
          DetailMetricRow(
            "Match Progress",
            device.progressPercent?.let { "$it% (Turn #${device.turnCount ?: 1})" } ?: "Hidden by player",
          )
          DetailMetricRow(
            "Tokens Breakdown",
            if (device.tokensFinished != null) {
              "Finished ${device.tokensFinished} • Active ${device.tokensActive ?: 0} • Home ${device.tokensHome ?: 0}"
            } else {
              "Hidden by player"
            },
          )
        }
      }

      item {
        Text("DEVICE EVENT STREAM", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
      }
      if (device.recentEvents.isEmpty()) {
        item {
          Text(
            text = "No shared events yet.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      } else {
        items(device.recentEvents) { evt ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianElevated,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(evt, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(10.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun PrivacyToggleRow(
  label: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = TextPrimary,
          checkedTrackColor = CrimsonCore,
          uncheckedThumbColor = TextSecondary,
          uncheckedTrackColor = ObsidianVoid,
        ),
    )
  }
}

@Composable
private fun TelemetryChip(text: String) {
  Box(
    modifier =
      Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(ObsidianVoid)
        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
        .padding(horizontal = 8.dp, vertical = 4.dp)
  ) {
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
  }
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    Text(value, style = MaterialTheme.typography.labelMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
  }
}
