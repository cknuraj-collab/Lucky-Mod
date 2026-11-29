package com.example.model

enum class ConnectionStatus(val label: String) {
  DISCONNECTED("Offline"),
  HOSTING_READY("Hosting Ready"),
  DISCOVERING("Scanning"),
  PAIRING_PENDING("Pairing..."),
  CONNECTED("Connected"),
  ERROR("Error"),
}

enum class ConnectionRole {
  IDLE,
  HOSTING,
  CLIENT,
}

data class SharingPermissions(
  val shareGameProgress: Boolean = true,
  val shareDiceTelemetry: Boolean = true,
  val shareActiveMode: Boolean = true,
)

data class PairingQrPayload(
  val host: String = "",
  val port: Int = 8945,
  val pin: String = "",
  val deviceName: String = "",
  val sessionId: String = "",
)

data class DiscoveredDevice(
  val serviceName: String,
  val deviceName: String,
  val host: String,
  val port: Int,
  val discoveredAtMs: Long,
  val discoverySource: String = "Wi-Fi / Hotspot",
)

data class PendingPairRequest(
  val requestId: String,
  val deviceId: String,
  val deviceName: String,
  val remoteAddress: String,
  val pinProvided: String,
  val pinMatched: Boolean,
)

data class PeerConnectionEvent(
  val deviceId: String,
  val deviceName: String,
  val ipAddress: String,
  val port: Int,
  val pairingPin: String,
  val transportLabel: String,
  val connected: Boolean,
  val reason: String,
)

data class RemoteDeviceTelemetry(
  val deviceId: String,
  val deviceName: String,
  val ipAddress: String,
  val port: Int,
  val transportLabel: String,
  val status: ConnectionStatus,
  val latencyMs: Long = 0L,
  val lastSeenMs: Long = 0L,
  val permissions: SharingPermissions = SharingPermissions(),
  val activeMode: String? = null,
  val currentTurn: String? = null,
  val lastDiceRoll: Int? = null,
  val tokensFinished: Int? = null,
  val tokensActive: Int? = null,
  val tokensHome: Int? = null,
  val progressPercent: Int? = null,
  val turnCount: Int? = null,
  val recentEvents: List<String> = emptyList(),
)

data class NetworkUiState(
  val localDeviceId: String = "",
  val localDeviceName: String = "Android-Ludo",
  val localIpAddresses: List<String> = emptyList(),
  val selectedHostIp: String = "127.0.0.1",
  val serverPort: Int = 8945,
  val pairingPin: String = "000000",
  val sessionId: String = "",
  val isOptedInToPairing: Boolean = false,
  val isDiscoveringNearby: Boolean = false,
  val isSearchingByPin: Boolean = false,
  val autoReconnectEnabled: Boolean = true,
  val isInternetAvailable: Boolean = false,
  val networkTransportLabel: String = "Offline Local Engine",
  val role: ConnectionRole = ConnectionRole.IDLE,
  val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
  val statusDetail: String = "100% Offline Ready • Enable Host Opt-In or enter a 6-digit code",
  val discoveredDevices: List<DiscoveredDevice> = emptyList(),
  val pendingRequests: List<PendingPairRequest> = emptyList(),
  val connectedDevices: List<RemoteDeviceTelemetry> = emptyList(),
  val sharingPermissions: SharingPermissions = SharingPermissions(),
  val networkLogs: List<String> = emptyList(),
)
