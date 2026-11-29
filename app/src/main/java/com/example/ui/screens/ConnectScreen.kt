package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PairingHistoryEntity
import com.example.model.PairingQrPayload
import com.example.network.QrCodeUtils
import com.example.ui.components.AnimatedCrimsonButton
import com.example.ui.components.LiveConnectionBadge
import com.example.ui.components.SegmentedPartSelector
import com.example.ui.components.TacticalCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MainDashboardState

@Composable
fun ConnectScreen(
  state: MainDashboardState,
  onToggleHostOptIn: (Boolean) -> Unit,
  onRegenerateCode: () -> Unit,
  onJoinSixDigitCode: (String) -> Unit,
  onToggleNearbyDiscovery: (Boolean) -> Unit,
  onConnectManualIp: (String, Int, String) -> Unit,
  onQrDecoded: (String) -> Boolean,
  onConnectLoopback: () -> Unit,
  onReconnect: () -> Unit,
  onDisconnectAll: () -> Unit,
  onRespondPendingRequest: (String, Boolean) -> Unit,
  onReconnectHistory: (PairingHistoryEntity) -> Unit,
  onRemoveHistory: (Long) -> Unit,
  onClearHistory: () -> Unit,
  onUpdateDeviceAlias: (String) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
) {
  val net = state.networkState
  var selectedPart by rememberSaveable { mutableIntStateOf(0) }
  var codeInput by remember { mutableStateOf("") }
  var manualIpInput by remember { mutableStateOf("") }
  var manualPortInput by remember { mutableStateOf("8945") }
  var manualPinInput by remember { mutableStateOf("") }
  var aliasInput by remember(net.localDeviceName) { mutableStateOf(net.localDeviceName) }
  var showQrScanner by remember { mutableStateOf(false) }

  val qrBitmap =
    remember(net.selectedHostIp, net.serverPort, net.pairingPin, net.localDeviceName, net.sessionId) {
      val payload =
        QrCodeUtils.encodePairingPayload(
          PairingQrPayload(
            host = net.selectedHostIp,
            port = net.serverPort,
            pin = net.pairingPin,
            deviceName = net.localDeviceName,
            sessionId = net.sessionId,
          )
        )
      QrCodeUtils.generateQrBitmap(payload, sizePx = 380)
    }

  if (showQrScanner) {
    QrScannerDialog(
      onQrDecoded = onQrDecoded,
      onDismiss = { showQrScanner = false },
    )
  }

  net.pendingRequests.firstOrNull()?.let { pending ->
    AlertDialog(
      onDismissRequest = { onRespondPendingRequest(pending.requestId, false) },
      containerColor = ObsidianCard,
      title = { Text("Authorize Device Pairing?", color = TextPrimary) },
      text = {
        Text(
          text = "${pending.deviceName} (${pending.remoteAddress}) wants to pair over local WebSocket.",
          color = TextSecondary,
        )
      },
      confirmButton = {
        TextButton(onClick = { onRespondPendingRequest(pending.requestId, true) }) {
          Text("Approve", color = StatusOnline, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { onRespondPendingRequest(pending.requestId, false) }) {
          Text("Decline", color = CrimsonBright)
        }
      },
    )
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Part-by-Part Selector
      item {
        SegmentedPartSelector(
          parts = listOf("1. Code", "2. QR", "3. Wi-Fi", "4. Manual IP"),
          selectedIndex = selectedPart,
          onSelect = { selectedPart = it },
        )
      }

      // Live Offline Transport Banner
      item {
        TacticalCard(highlighted = net.isOptedInToPairing || state.unifiedPeers.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${net.localDeviceName} • ${net.networkTransportLabel}",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              Text(
                text = "Local WS ws://${net.selectedHostIp}:${net.serverPort}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
            LiveConnectionBadge(status = net.status, peerCount = state.unifiedPeers.size)
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = net.statusDetail,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      when (selectedPart) {
        0 -> {
          // PART 1: 6-Digit Offline Pairing Code + Host Opt-In + Reconnect + Room History
          item {
            TacticalCard(highlighted = true) {
              Text("PART 1 • 6-DIGIT OFFLINE CODE", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
              Spacer(Modifier.height(10.dp))

              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianVoid)
                    .border(1.dp, CrimsonCore.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text("YOUR 6-DIGIT CODE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                  Text(
                    text = net.pairingPin.chunked(3).joinToString(" "),
                    style = MaterialTheme.typography.displaySmall,
                    color = CrimsonBright,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("pairing_code_display"),
                  )
                }
                IconButton(
                  onClick = onRegenerateCode,
                  modifier = Modifier.testTag("regenerate_code_button"),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = "Generate new 6-digit code", tint = TextPrimary)
                }
              }

              Spacer(Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Opt Into Pairing (Host)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                  Text(
                    "Open local WebSocket server & Wi-Fi/Hotspot responder (no internet)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                }
                Switch(
                  checked = net.isOptedInToPairing,
                  onCheckedChange = onToggleHostOptIn,
                  modifier = Modifier.testTag("host_opt_in_switch"),
                  colors =
                    SwitchDefaults.colors(
                      checkedThumbColor = TextPrimary,
                      checkedTrackColor = CrimsonCore,
                      uncheckedThumbColor = TextSecondary,
                      uncheckedTrackColor = ObsidianElevated,
                    ),
                )
              }

              Spacer(Modifier.height(6.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Auto-Reconnect Peer", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                  Text(
                    "Automatically retry local WebSocket if Wi-Fi link drops",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                }
                Switch(
                  checked = net.autoReconnectEnabled,
                  onCheckedChange = onToggleAutoReconnect,
                  modifier = Modifier.testTag("auto_reconnect_switch"),
                  colors =
                    SwitchDefaults.colors(
                      checkedThumbColor = TextPrimary,
                      checkedTrackColor = StatusOnline,
                      uncheckedThumbColor = TextSecondary,
                      uncheckedTrackColor = ObsidianElevated,
                    ),
                )
              }

              Spacer(Modifier.height(12.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = codeInput,
                  onValueChange = { input -> codeInput = input.filter { it.isDigit() }.take(6) },
                  label = { Text("Enter Friend's 6-Digit Code") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f).testTag("join_code_input"),
                )
                AnimatedCrimsonButton(
                  text = if (net.isSearchingByPin) "..." else "Pair",
                  testTag = "join_code_button",
                  enabled = codeInput.length == 6 && !net.isSearchingByPin,
                  onClick = { onJoinSixDigitCode(codeInput) },
                )
              }

              Spacer(Modifier.height(12.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AnimatedCrimsonButton(
                  text = "Reconnect",
                  testTag = "reconnect_button",
                  onClick = onReconnect,
                  isSecondary = true,
                  modifier = Modifier.weight(1f),
                  leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                AnimatedCrimsonButton(
                  text = "Disconnect All",
                  testTag = "disconnect_all_button",
                  onClick = onDisconnectAll,
                  isSecondary = true,
                  modifier = Modifier.weight(1f),
                  leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
              }
            }
          }

          if (state.pairingHistory.isNotEmpty()) {
            item {
              TacticalCard {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SAVED PAIRING HISTORY (LOCAL)", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
                  }
                  TextButton(onClick = onClearHistory, modifier = Modifier.testTag("clear_history_button")) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                  }
                }
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  state.pairingHistory.take(5).forEach { entry ->
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = ObsidianVoid,
                      border = BorderStroke(1.dp, BorderSubtle),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(entry.deviceName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                          Text(
                            "${entry.ipAddress}:${entry.port} • ${entry.transportType} • ${entry.lastStatus}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                          )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          IconButton(
                            onClick = { onRemoveHistory(entry.id) },
                            modifier = Modifier.testTag("delete_history_${entry.id}"),
                          ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove pairing history", tint = TextSecondary)
                          }
                          AnimatedCrimsonButton(
                            text = "Pair",
                            testTag = "history_reconnect_${entry.id}",
                            onClick = { onReconnectHistory(entry) },
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          // PART 2: Offline QR Code Pairing
          item {
            TacticalCard(highlighted = true) {
              Text("PART 2 • OFFLINE QR PAIRING", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
              Spacer(Modifier.height(12.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                qrBitmap?.let { bmp ->
                  Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_qr_code),
                    modifier =
                      Modifier
                        .size(144.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(2.dp, CrimsonCore, RoundedCornerShape(12.dp))
                        .testTag("pairing_qr_image"),
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text("Instant Local QR Handshake", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                  Spacer(Modifier.height(4.dp))
                  Text(
                    "Scan another phone's QR code to verify the 6-digit PIN and open a direct offline WebSocket over Wi-Fi or Hotspot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                  Spacer(Modifier.height(12.dp))
                  AnimatedCrimsonButton(
                    text = "Scan QR Code",
                    testTag = "scan_qr_button",
                    onClick = { showQrScanner = true },
                    leadingIcon = {
                      Icon(
                        Icons.Rounded.QrCodeScanner,
                        contentDescription = stringResource(R.string.cd_scan_qr),
                        modifier = Modifier.size(18.dp),
                      )
                    },
                  )
                }
              }
            }
          }
        }

        2 -> {
          // PART 3: Nearby Wi-Fi / Hotspot Auto-Discovery (NSD + UDP Beacon)
          item {
            TacticalCard(highlighted = net.isDiscoveringNearby) {
              Text("PART 3 • WI-FI & HOTSPOT DISCOVERY", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
              Spacer(Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  Icon(Icons.Rounded.WifiFind, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(20.dp))
                  Spacer(Modifier.width(8.dp))
                  Column {
                    Text("Discover Nearby Opted-In Devices", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                      if (net.isDiscoveringNearby) "Scanning Wi-Fi mDNS & Hotspot UDP..." else "Toggle ON to scan Wi-Fi / Hotspot",
                      style = MaterialTheme.typography.bodySmall,
                      color = TextSecondary,
                    )
                  }
                }
                Switch(
                  checked = net.isDiscoveringNearby,
                  onCheckedChange = onToggleNearbyDiscovery,
                  modifier = Modifier.testTag("nearby_discovery_switch"),
                  colors =
                    SwitchDefaults.colors(
                      checkedThumbColor = TextPrimary,
                      checkedTrackColor = StatusOnline,
                      uncheckedThumbColor = TextSecondary,
                      uncheckedTrackColor = ObsidianElevated,
                    ),
                )
              }

              Spacer(Modifier.height(12.dp))
              if (net.discoveredDevices.isEmpty()) {
                Text(
                  text = "No nearby opted-in devices found yet. Ensure both phones share the same Wi-Fi or Mobile Hotspot with Host Opt-In ON.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  net.discoveredDevices.forEach { dev ->
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = ObsidianVoid,
                      border = BorderStroke(1.dp, BorderSubtle),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(dev.deviceName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                          Text("${dev.host}:${dev.port} • ${dev.discoverySource}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        AnimatedCrimsonButton(
                          text = "Pair",
                          testTag = "nsd_pair_${dev.host}",
                          onClick = { onConnectManualIp(dev.host, dev.port, manualPinInput.ifBlank { net.pairingPin }) },
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        else -> {
          // PART 4: Manual IP WebSocket Connection + Local Device Alias + Network Logs
          item {
            TacticalCard {
              Text("PART 4 • MANUAL IP WEBSOCKET", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
              Spacer(Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                  value = manualIpInput,
                  onValueChange = { manualIpInput = it },
                  label = { Text("Host IP") },
                  placeholder = { Text("192.168.43.1") },
                  singleLine = true,
                  modifier = Modifier.weight(2f).testTag("manual_ip_input"),
                )
                OutlinedTextField(
                  value = manualPortInput,
                  onValueChange = { manualPortInput = it.filter { c -> c.isDigit() }.take(5) },
                  label = { Text("Port") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f).testTag("manual_port_input"),
                )
              }
              Spacer(Modifier.height(8.dp))
              OutlinedTextField(
                value = manualPinInput,
                onValueChange = { manualPinInput = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("6-Digit Pairing PIN") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("manual_pin_input"),
              )
              Spacer(Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AnimatedCrimsonButton(
                  text = "Connect IP",
                  testTag = "connect_manual_ip_button",
                  onClick = {
                    val port = manualPortInput.toIntOrNull() ?: 8945
                    onConnectManualIp(manualIpInput, port, manualPinInput)
                  },
                  modifier = Modifier.weight(1f),
                )
                AnimatedCrimsonButton(
                  text = "Loopback Test",
                  testTag = "loopback_ws_test_button",
                  onClick = onConnectLoopback,
                  isSecondary = true,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          item {
            TacticalCard {
              Text("LOCAL DEVICE IDENTITY", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
              Spacer(Modifier.height(8.dp))
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = aliasInput,
                  onValueChange = { aliasInput = it.take(36) },
                  label = { Text("Device Name (Visible on Wi-Fi)") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("device_alias_input"),
                )
                AnimatedCrimsonButton(
                  text = "Save",
                  testTag = "save_alias_button",
                  isSecondary = true,
                  onClick = { onUpdateDeviceAlias(aliasInput) },
                )
              }
            }
          }

          item {
            Text("OFFLINE NETWORK & PAIRING LOG", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
          }
          items(net.networkLogs.take(8)) { log ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ObsidianElevated,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = log,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              )
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
