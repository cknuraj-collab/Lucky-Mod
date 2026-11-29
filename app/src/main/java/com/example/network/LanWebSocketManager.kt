package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Base64
import android.util.Log
import com.example.model.ConnectionRole
import com.example.model.ConnectionStatus
import com.example.model.DiscoveredDevice
import com.example.model.LudoGameState
import com.example.model.NetworkUiState
import com.example.model.PeerConnectionEvent
import com.example.model.PendingPairRequest
import com.example.model.RemoteDeviceTelemetry
import com.example.model.SharingPermissions
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class LanWebSocketManager(
  private val context: Context,
  private val scope: CoroutineScope,
) {

  private companion object {
    const val TAG = "LanWebSocket"
    const val SERVICE_TYPE = "_ludotest._tcp."
    const val DEFAULT_PORT = 8945
    const val UDP_DISCOVERY_PORT = 8946
    const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
  }

  private val secureRandom = SecureRandom()
  private val localDeviceId = UUID.randomUUID().toString().take(12)
  private val sessionId = UUID.randomUUID().toString().take(8)

  private val _state =
    MutableStateFlow(
      NetworkUiState(
        localDeviceId = localDeviceId,
        localDeviceName = android.os.Build.MODEL.ifBlank { "Android-Ludo" },
        pairingPin = generateSixDigitCode(),
        sessionId = sessionId,
      )
    )
  val state: StateFlow<NetworkUiState> = _state.asStateFlow()

  private val _connectionEvents = MutableSharedFlow<PeerConnectionEvent>(extraBufferCapacity = 24)
  val connectionEvents: SharedFlow<PeerConnectionEvent> = _connectionEvents.asSharedFlow()

  private var nsdManager: NsdManager? = null
  private var registrationListener: NsdManager.RegistrationListener? = null
  private var discoveryListener: NsdManager.DiscoveryListener? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  private var serverSocket: ServerSocket? = null
  private var serverAcceptJob: Job? = null
  private var udpBeaconJob: Job? = null
  private var udpDiscoveryJob: Job? = null
  private var pingLoopJob: Job? = null
  private var autoReconnectJob: Job? = null

  private data class PeerChannel(
    val id: String,
    val socket: Socket,
    val output: OutputStream,
    val isClientSide: Boolean,
    val remoteIp: String,
    val remotePort: Int,
    var deviceName: String,
    val pairingPin: String,
    val transportLabel: String,
    var authorized: Boolean,
    var lastPingSentMs: Long = 0L,
    @Volatile var intentionalDisconnect: Boolean = false,
  )

  private data class LastTarget(
    val host: String,
    val port: Int,
    val pin: String,
    val transportLabel: String,
  )

  private val channels = ConcurrentHashMap<String, PeerChannel>()
  private var lastManualTarget: LastTarget? = null

  init {
    refreshNetworkState()
    registerOfflineNetworkMonitor()
  }

  fun generateSixDigitCode(): String = (100000 + secureRandom.nextInt(900000)).toString()

  fun setInitialPairingPinIfEmpty(savedPin: String) {
    if (savedPin.length == 6 && savedPin.all { it.isDigit() }) {
      _state.update { it.copy(pairingPin = savedPin) }
    }
  }

  fun regeneratePairingCode(): String {
    val nextPin = generateSixDigitCode()
    _state.update { it.copy(pairingPin = nextPin) }
    appendLog("Generated new 6-digit pairing code: $nextPin")
    return nextPin
  }

  fun setDeviceName(name: String) {
    val clean = name.trim().ifEmpty { "Android-Ludo" }.take(36)
    _state.update { it.copy(localDeviceName = clean) }
  }

  fun setSharingPermissions(permissions: SharingPermissions) {
    _state.update { it.copy(sharingPermissions = permissions) }
  }

  fun setAutoReconnectEnabled(enabled: Boolean) {
    _state.update { it.copy(autoReconnectEnabled = enabled) }
    if (!enabled) autoReconnectJob?.cancel()
  }

  private fun registerOfflineNetworkMonitor() {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshNetworkState()
        override fun onLost(network: Network) = refreshNetworkState()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = refreshNetworkState()
      }
    networkCallback = callback
    runCatching { cm.registerDefaultNetworkCallback(callback) }
  }

  fun refreshNetworkState() {
    val ips = refreshLocalIps()
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val hasHotspotInterface = ips.any { it.startsWith("192.168.43.") || it.startsWith("192.168.49.") }

    val transportLabel =
      when {
        hasHotspotInterface -> "Mobile Hotspot (Offline LAN)"
        hasWifi && !hasInternet -> "Wi-Fi (No Internet • Offline)"
        hasWifi -> "Wi-Fi LAN (Offline Engine)"
        ips.any { it != "127.0.0.1" } -> "Local LAN Interface"
        else -> "Offline Standalone"
      }

    _state.update {
      it.copy(
        isInternetAvailable = hasInternet,
        networkTransportLabel = transportLabel,
      )
    }
  }

  fun refreshLocalIps(): List<String> {
    val detected = mutableListOf<String>()
    try {
      val interfaces = NetworkInterface.getNetworkInterfaces()
      while (interfaces.hasMoreElements()) {
        val ni = interfaces.nextElement()
        if (!ni.isUp || ni.isLoopback) continue
        val addrs = ni.inetAddresses
        while (addrs.hasMoreElements()) {
          val addr = addrs.nextElement()
          if (addr is Inet4Address && !addr.isLoopbackAddress) {
            addr.hostAddress?.let { ip ->
              if (ni.name.startsWith("wlan") || ni.name.startsWith("ap") || ni.name.startsWith("swlan")) {
                detected.add(0, ip)
              } else {
                detected.add(ip)
              }
            }
          }
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Unable to enumerate interfaces: ${e.message}")
    }
    val finalIps = detected.distinct().ifEmpty { listOf("127.0.0.1") }
    _state.update {
      it.copy(
        localIpAddresses = finalIps,
        selectedHostIp = finalIps.firstOrNull() ?: "127.0.0.1",
      )
    }
    return finalIps
  }

  private fun collectLanBroadcastTargets(): List<InetAddress> {
    val targets = linkedSetOf<String>()
    try {
      val interfaces = NetworkInterface.getNetworkInterfaces()
      while (interfaces.hasMoreElements()) {
        val ni = interfaces.nextElement()
        if (!ni.isUp || ni.isLoopback) continue
        for (ifAddr in ni.interfaceAddresses) {
          val inet = ifAddr.address
          if (inet is Inet4Address && !inet.isLoopbackAddress) {
            ifAddr.broadcast?.hostAddress?.let { targets.add(it) }
            val host = inet.hostAddress ?: continue
            val prefix = host.substringBeforeLast('.', "")
            if (prefix.isNotBlank()) {
              targets.add("$prefix.255")
              targets.add("$prefix.1")
            }
          }
        }
      }
    } catch (_: Exception) {
    }
    targets.add("255.255.255.255")
    targets.add("192.168.43.1")
    targets.add("192.168.49.1")
    return targets.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
  }

  fun toggleHostOptIn(enable: Boolean) {
    if (enable) startHosting() else stopHosting()
  }

  fun startHosting() {
    if (_state.value.isOptedInToPairing && serverSocket != null) return
    refreshNetworkState()
    scope.launch(Dispatchers.IO) {
      try {
        val ss =
          try {
            ServerSocket(DEFAULT_PORT)
          } catch (_: Exception) {
            ServerSocket(0)
          }
        serverSocket = ss
        val boundPort = ss.localPort
        _state.update {
          it.copy(
            isOptedInToPairing = true,
            serverPort = boundPort,
            role = ConnectionRole.HOSTING,
            status = if (it.connectedDevices.isEmpty()) ConnectionStatus.HOSTING_READY else ConnectionStatus.CONNECTED,
            statusDetail = "Offline WS ws://${it.selectedHostIp}:$boundPort • PIN ${it.pairingPin}",
          )
        }
        appendLog("Offline WebSocket host ready on port $boundPort (PIN ${state.value.pairingPin})")
        registerNsdService(boundPort)
        startUdpHostResponder()

        serverAcceptJob?.cancel()
        serverAcceptJob =
          scope.launch(Dispatchers.IO) {
            while (isActive && !ss.isClosed) {
              try {
                val clientSocket = ss.accept()
                launch { handleIncomingWebSocketClient(clientSocket) }
              } catch (e: Exception) {
                if (isActive && !ss.isClosed) {
                  Log.w(TAG, "Accept error: ${e.message}")
                }
                break
              }
            }
          }
      } catch (e: Exception) {
        _state.update {
          it.copy(
            isOptedInToPairing = false,
            status = ConnectionStatus.ERROR,
            statusDetail = "Offline host error: ${e.message}",
          )
        }
      }
    }
  }

  fun stopHosting() {
    unregisterNsdService()
    udpBeaconJob?.cancel()
    serverAcceptJob?.cancel()
    runCatching { serverSocket?.close() }
    serverSocket = null
    _state.update {
      it.copy(
        isOptedInToPairing = false,
        role = if (channels.isNotEmpty()) ConnectionRole.CLIENT else ConnectionRole.IDLE,
        status = if (channels.isNotEmpty()) ConnectionStatus.CONNECTED else ConnectionStatus.DISCONNECTED,
        statusDetail = if (channels.isNotEmpty()) "Connected over local WebSocket" else "Offline hosting stopped.",
      )
    }
    appendLog("Stopped local WebSocket host & discovery responder")
  }

  private fun startUdpHostResponder() {
    udpBeaconJob?.cancel()
    udpBeaconJob =
      scope.launch(Dispatchers.IO) {
        var udpSocket: DatagramSocket? = null
        try {
          udpSocket =
            DatagramSocket(null).apply {
              reuseAddress = true
              broadcast = true
              bind(InetSocketAddress(UDP_DISCOVERY_PORT))
              soTimeout = 1500
            }
          val buf = ByteArray(512)
          while (isActive && _state.value.isOptedInToPairing) {
            try {
              val packet = DatagramPacket(buf, buf.size)
              udpSocket.receive(packet)
              val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
              val st = _state.value
              if (!st.isOptedInToPairing) continue

              val senderDeviceId = msg.substringAfterLast("|", "")
              if (senderDeviceId == localDeviceId) continue

              val shouldRespond =
                msg.startsWith("DISCOVER_ALL|") ||
                  msg.startsWith("DISCOVER_PIN|${st.pairingPin}|")

              if (shouldRespond) {
                refreshLocalIps()
                val ip = _state.value.selectedHostIp
                val offer = "HOST_OFFER|$ip|${st.serverPort}|${st.pairingPin}|${st.localDeviceName}|$localDeviceId"
                val replyBytes = offer.toByteArray(Charsets.UTF_8)
                val replyPacket = DatagramPacket(replyBytes, replyBytes.size, packet.address, packet.port)
                runCatching { udpSocket.send(replyPacket) }
              }
            } catch (_: SocketTimeoutException) {
              // Loop check for cancellation
            }
          }
        } catch (e: Exception) {
          Log.w(TAG, "UDP responder warning: ${e.message}")
        } finally {
          runCatching { udpSocket?.close() }
        }
      }
  }

  /**
   * 100% Offline 6-digit code pairing over Wi-Fi / Mobile Hotspot (UDP broadcast probe + WebSocket).
   */
  fun pairBySixDigitCodeOffline(rawCode: String, onNotFound: (String) -> Unit = {}) {
    val cleanPin = rawCode.filter { it.isDigit() }.take(6)
    if (cleanPin.length != 6) {
      onNotFound("Enter a valid 6-digit pairing code.")
      return
    }
    if (_state.value.isOptedInToPairing && cleanPin == _state.value.pairingPin) {
      connectLoopbackSelfTest()
      return
    }

    _state.update {
      it.copy(
        isSearchingByPin = true,
        status = ConnectionStatus.PAIRING_PENDING,
        statusDetail = "Searching Wi-Fi / Hotspot for PIN $cleanPin...",
      )
    }
    appendLog("Searching Wi-Fi / Hotspot LAN for 6-digit code $cleanPin...")

    scope.launch(Dispatchers.IO) {
      var probeSocket: DatagramSocket? = null
      var matchedOffer: Triple<String, Int, String>? = null
      try {
        probeSocket =
          DatagramSocket().apply {
            broadcast = true
            soTimeout = 450
          }
        val probeBytes = "DISCOVER_PIN|$cleanPin|$localDeviceId".toByteArray(Charsets.UTF_8)
        val targets = collectLanBroadcastTargets()
        val buf = ByteArray(512)

        for (attempt in 0 until 5) {
          if (!isActive || matchedOffer != null) break
          targets.forEach { target ->
            runCatching {
              probeSocket.send(DatagramPacket(probeBytes, probeBytes.size, target, UDP_DISCOVERY_PORT))
            }
          }
          val deadline = System.currentTimeMillis() + 500L
          while (System.currentTimeMillis() < deadline && matchedOffer == null) {
            try {
              val resp = DatagramPacket(buf, buf.size)
              probeSocket.receive(resp)
              val text = String(resp.data, 0, resp.length, Charsets.UTF_8).trim()
              if (text.startsWith("HOST_OFFER|")) {
                val parts = text.split("|")
                if (parts.size >= 6 && parts[3] == cleanPin && parts[5] != localDeviceId) {
                  val hostIp = resp.address?.hostAddress ?: parts[1]
                  val port = parts[2].toIntOrNull() ?: DEFAULT_PORT
                  val name = parts[4].ifBlank { "Paired Phone" }
                  matchedOffer = Triple(hostIp, port, name)
                }
              }
            } catch (_: SocketTimeoutException) {
            }
          }
        }
      } catch (e: Exception) {
        Log.w(TAG, "PIN UDP discovery error: ${e.message}")
      } finally {
        runCatching { probeSocket?.close() }
        _state.update { it.copy(isSearchingByPin = false) }
      }

      val found = matchedOffer
      if (found != null) {
        appendLog("PIN $cleanPin matched ${found.third} at ${found.first}:${found.second}")
        connectViaWebSocket(
          host = found.first,
          port = found.second,
          pin = cleanPin,
          autoQrApprove = true,
          transportLabel = "6-Digit Code (Wi-Fi)",
        )
      } else {
        // Fallback: check already-discovered NSD devices by attempting PIN handshake against first candidate if present
        val candidate = _state.value.discoveredDevices.firstOrNull()
        if (candidate != null) {
          appendLog("Trying discovered peer ${candidate.deviceName} (${candidate.host}) with PIN $cleanPin")
          connectViaWebSocket(
            host = candidate.host,
            port = candidate.port,
            pin = cleanPin,
            autoQrApprove = false,
            transportLabel = "6-Digit Code (NSD)",
          )
        } else {
          val msg = "No opted-in phone found for PIN $cleanPin on Wi-Fi / Hotspot. Check Host Opt-In or use Manual IP."
          _state.update {
            it.copy(
              status = if (it.isOptedInToPairing) ConnectionStatus.HOSTING_READY else ConnectionStatus.DISCONNECTED,
              statusDetail = msg,
            )
          }
          appendLog(msg)
          onNotFound(msg)
        }
      }
    }
  }

  fun toggleNearbyDiscovery(enable: Boolean) {
    if (enable) startDiscovery() else stopDiscovery()
  }

  private fun startDiscovery() {
    stopDiscovery()
    val manager = (context.getSystemService(Context.NSD_SERVICE) as? NsdManager)
    nsdManager = manager
    if (manager != null) {
      val listener =
        object : NsdManager.DiscoveryListener {
          override fun onDiscoveryStarted(regType: String) {
            _state.update { it.copy(isDiscoveringNearby = true) }
            appendLog("Scanning Wi-Fi & Mobile Hotspot for opted-in devices...")
          }

          override fun onServiceFound(service: NsdServiceInfo) {
            if (service.serviceType != SERVICE_TYPE) return
            if (service.serviceName.contains(localDeviceId)) return
            @Suppress("DEPRECATION")
            manager.resolveService(
              service,
              object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                  Log.w(TAG, "NSD resolve failed ($errorCode)")
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                  val hostIp = resolved.host?.hostAddress ?: return
                  val port = resolved.port
                  val display = resolved.serviceName.substringBefore("_$localDeviceId").removePrefix("LudoCtrl-")
                  addOrUpdateDiscoveredDevice(
                    DiscoveredDevice(
                      serviceName = resolved.serviceName,
                      deviceName = display.ifBlank { "Nearby Ludo Device" },
                      host = hostIp,
                      port = port,
                      discoveredAtMs = System.currentTimeMillis(),
                      discoverySource = "Wi-Fi NSD",
                    )
                  )
                }
              },
            )
          }

          override fun onServiceLost(service: NsdServiceInfo) {
            _state.update { st ->
              st.copy(discoveredDevices = st.discoveredDevices.filterNot { it.serviceName == service.serviceName })
            }
          }

          override fun onDiscoveryStopped(serviceType: String) {
            _state.update { it.copy(isDiscoveringNearby = false) }
          }

          override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.w(TAG, "NSD start failed ($errorCode); continuing UDP hotspot scan")
          }

          override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            _state.update { it.copy(isDiscoveringNearby = false) }
          }
        }
      discoveryListener = listener
      runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    // Companion UDP LAN/Hotspot discovery loop (works cleanly on Android Hotspots too)
    _state.update { it.copy(isDiscoveringNearby = true) }
    udpDiscoveryJob?.cancel()
    udpDiscoveryJob =
      scope.launch(Dispatchers.IO) {
        var sock: DatagramSocket? = null
        try {
          sock =
            DatagramSocket().apply {
              broadcast = true
              soTimeout = 700
            }
          val probeBytes = "DISCOVER_ALL|$localDeviceId".toByteArray(Charsets.UTF_8)
          val buf = ByteArray(512)
          while (isActive && _state.value.isDiscoveringNearby) {
            val targets = collectLanBroadcastTargets()
            targets.forEach { target ->
              runCatching { sock.send(DatagramPacket(probeBytes, probeBytes.size, target, UDP_DISCOVERY_PORT)) }
            }
            val windowEnd = System.currentTimeMillis() + 2400L
            while (isActive && System.currentTimeMillis() < windowEnd) {
              try {
                val resp = DatagramPacket(buf, buf.size)
                sock.receive(resp)
                val text = String(resp.data, 0, resp.length, Charsets.UTF_8).trim()
                if (text.startsWith("HOST_OFFER|")) {
                  val parts = text.split("|")
                  if (parts.size >= 6 && parts[5] != localDeviceId) {
                    val hostIp = resp.address?.hostAddress ?: parts[1]
                    val port = parts[2].toIntOrNull() ?: DEFAULT_PORT
                    val name = parts[4].ifBlank { "Nearby Ludo Device" }
                    addOrUpdateDiscoveredDevice(
                      DiscoveredDevice(
                        serviceName = "udp_${parts[5]}",
                        deviceName = name,
                        host = hostIp,
                        port = port,
                        discoveredAtMs = System.currentTimeMillis(),
                        discoverySource = "Hotspot / LAN Beacon",
                      )
                    )
                  }
                }
              } catch (_: SocketTimeoutException) {
              }
            }
            delay(1500L)
          }
        } catch (e: Exception) {
          Log.w(TAG, "UDP discovery warning: ${e.message}")
        } finally {
          runCatching { sock?.close() }
        }
      }
  }

  private fun addOrUpdateDiscoveredDevice(found: DiscoveredDevice) {
    _state.update { st ->
      val updated = (st.discoveredDevices.filterNot { it.host == found.host && it.port == found.port } + found)
      st.copy(discoveredDevices = updated)
    }
    appendLog("Discovered opted-in peer: ${found.deviceName} (${found.host}:${found.port})")
  }

  private fun stopDiscovery() {
    udpDiscoveryJob?.cancel()
    val manager = nsdManager
    val listener = discoveryListener
    if (manager != null && listener != null) {
      runCatching { manager.stopServiceDiscovery(listener) }
    }
    discoveryListener = null
    _state.update { it.copy(isDiscoveringNearby = false) }
  }

  private fun registerNsdService(port: Int) {
    unregisterNsdService()
    val manager = (context.getSystemService(Context.NSD_SERVICE) as? NsdManager) ?: return
    nsdManager = manager
    val info =
      NsdServiceInfo().apply {
        serviceName = "LudoCtrl-${_state.value.localDeviceName.take(16)}_$localDeviceId"
        serviceType = SERVICE_TYPE
        setPort(port)
      }
    val listener =
      object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(nsdServiceInfo: NsdServiceInfo) {
          appendLog("NSD service active: ${nsdServiceInfo.serviceName}")
        }

        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
          Log.w(TAG, "NSD registration failed: $errorCode")
        }

        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
      }
    registrationListener = listener
    runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
  }

  private fun unregisterNsdService() {
    val manager = nsdManager ?: return
    val listener = registrationListener ?: return
    runCatching { manager.unregisterService(listener) }
    registrationListener = null
  }

  fun connectViaWebSocket(
    host: String,
    port: Int,
    pin: String,
    autoQrApprove: Boolean = false,
    transportLabel: String = "Manual IP WebSocket",
  ) {
    val cleanHost = host.trim()
    if (cleanHost.isBlank()) {
      _state.update { it.copy(status = ConnectionStatus.ERROR, statusDetail = "Host IP cannot be empty") }
      return
    }
    autoReconnectJob?.cancel()
    lastManualTarget = LastTarget(cleanHost, port, pin.trim(), transportLabel)

    scope.launch(Dispatchers.IO) {
      _state.update {
        it.copy(
          status = ConnectionStatus.PAIRING_PENDING,
          statusDetail = "Opening offline WebSocket ws://$cleanHost:$port...",
        )
      }
      try {
        val socket = Socket()
        socket.connect(InetSocketAddress(cleanHost, port), 5000)
        val input = BufferedInputStream(socket.getInputStream())
        val output = BufferedOutputStream(socket.getOutputStream())
        if (!performClientWebSocketHandshake(cleanHost, port, input, output)) {
          socket.close()
          _state.update {
            it.copy(status = ConnectionStatus.ERROR, statusDetail = "WebSocket handshake rejected by $cleanHost:$port")
          }
          return@launch
        }

        val channelId = "ws_${cleanHost}_$port"
        val channel =
          PeerChannel(
            id = channelId,
            socket = socket,
            output = output,
            isClientSide = true,
            remoteIp = cleanHost,
            remotePort = port,
            deviceName = "Host ($cleanHost)",
            pairingPin = pin.trim(),
            transportLabel = if (cleanHost == "127.0.0.1") "WS Loopback" else transportLabel,
            authorized = false,
          )
        channels[channelId] = channel

        val pairReq =
          JSONObject().apply {
            put("type", "PAIR_REQUEST")
            put("deviceId", localDeviceId)
            put("deviceName", _state.value.localDeviceName)
            put("pin", pin.trim())
            put("qrAuto", autoQrApprove)
          }
        sendWsText(channel, pairReq.toString())
        appendLog("Sent WebSocket PAIR_REQUEST to ws://$cleanHost:$port")
        readWsLoop(channel, input)
      } catch (e: Exception) {
        _state.update {
          it.copy(
            status = ConnectionStatus.ERROR,
            statusDetail = "WebSocket unreachable ($cleanHost:$port): ${e.localizedMessage ?: "Offline"}",
          )
        }
        appendLog("WebSocket connect failed ($cleanHost:$port): ${e.message}")
      }
    }
  }

  fun reconnectLastWebSocketPeer() {
    val target = lastManualTarget
    if (target == null) {
      appendLog("No previous WebSocket target to reconnect")
      return
    }
    connectViaWebSocket(target.host, target.port, target.pin, autoQrApprove = false, transportLabel = target.transportLabel)
  }

  fun connectLoopbackSelfTest() {
    if (!_state.value.isOptedInToPairing) {
      startHosting()
    }
    scope.launch(Dispatchers.IO) {
      delay(350)
      val port = _state.value.serverPort
      val pin = _state.value.pairingPin
      connectViaWebSocket("127.0.0.1", port, pin, autoQrApprove = true, transportLabel = "WS Loopback")
    }
  }

  fun respondToPendingPairRequest(requestId: String, approve: Boolean) {
    val req = _state.value.pendingRequests.firstOrNull { it.requestId == requestId } ?: return
    _state.update { st ->
      st.copy(pendingRequests = st.pendingRequests.filterNot { it.requestId == requestId })
    }
    val channel = channels[requestId] ?: return
    scope.launch(Dispatchers.IO) {
      if (approve) {
        channel.authorized = true
        val ack =
          JSONObject().apply {
            put("type", "PAIR_ACCEPTED")
            put("deviceId", localDeviceId)
            put("deviceName", _state.value.localDeviceName)
          }
        sendWsText(channel, ack.toString())
        registerConnectedPeer(channel)
        appendLog("Approved offline pairing for ${req.deviceName}")
      } else {
        val rej =
          JSONObject().apply {
            put("type", "PAIR_REJECTED")
            put("reason", "Declined by host operator")
          }
        sendWsText(channel, rej.toString())
        disconnectDevice(requestId)
        appendLog("Declined pairing from ${req.deviceName}")
      }
    }
  }

  fun disconnectDevice(deviceId: String) {
    autoReconnectJob?.cancel()
    val channel = channels.remove(deviceId)
    if (channel != null) {
      channel.intentionalDisconnect = true
      scope.launch(Dispatchers.IO) {
        runCatching {
          sendWsText(channel, JSONObject().put("type", "DISCONNECT").toString())
          channel.socket.close()
        }
      }
      _connectionEvents.tryEmit(
        PeerConnectionEvent(
          deviceId = channel.id,
          deviceName = channel.deviceName,
          ipAddress = channel.remoteIp,
          port = channel.remotePort,
          pairingPin = channel.pairingPin,
          transportLabel = channel.transportLabel,
          connected = false,
          reason = "Disconnected by operator",
        )
      )
    }
    _state.update { st ->
      val remaining = st.connectedDevices.filterNot { it.deviceId == deviceId }
      if (remaining.isEmpty()) stopPingLoopIfIdle()
      st.copy(
        connectedDevices = remaining,
        status =
          when {
            remaining.isNotEmpty() -> ConnectionStatus.CONNECTED
            st.isOptedInToPairing -> ConnectionStatus.HOSTING_READY
            else -> ConnectionStatus.DISCONNECTED
          },
      )
    }
    appendLog("Disconnected WebSocket peer $deviceId")
  }

  fun broadcastTelemetry(gameState: LudoGameState) {
    val activeChannels = channels.values.filter { it.authorized }
    if (activeChannels.isEmpty()) return

    val perms = _state.value.sharingPermissions
    val current = gameState.currentTurn
    val playerTokens = gameState.tokens.filter { it.player == current }

    val payload =
      JSONObject().apply {
        put("type", "TELEMETRY_UPDATE")
        put("deviceId", localDeviceId)
        put("deviceName", _state.value.localDeviceName)
        put("shareGameProgress", perms.shareGameProgress)
        put("shareDiceTelemetry", perms.shareDiceTelemetry)
        put("shareActiveMode", perms.shareActiveMode)
        if (perms.shareActiveMode) {
          put("activeMode", gameState.activeGlobalMode.label)
        }
        if (perms.shareGameProgress) {
          put("currentTurn", current.displayName)
          put("tokensFinished", playerTokens.count { it.isFinished })
          put("tokensActive", playerTokens.count { it.isActiveOnBoard })
          put("tokensHome", playerTokens.count { it.isHome })
          put("progressPercent", gameState.overallMatchProgressPercent())
          put("turnCount", gameState.turnCount)
        }
        if (perms.shareDiceTelemetry && gameState.lastRoll != null) {
          put("lastDiceRoll", gameState.lastRoll)
        }
        val eventsArr = JSONArray()
        if (perms.shareGameProgress && perms.shareDiceTelemetry) {
          gameState.eventLog.take(6).forEach { eventsArr.put(it) }
        }
        put("recentEvents", eventsArr)
      }

    val text = payload.toString()
    scope.launch(Dispatchers.IO) {
      activeChannels.forEach { ch ->
        sendWsText(ch, text)
      }
    }
  }

  private fun startPingLoop() {
    if (pingLoopJob?.isActive == true) return
    pingLoopJob =
      scope.launch(Dispatchers.IO) {
        while (isActive) {
          val authorized = channels.values.filter { it.authorized }
          if (authorized.isEmpty()) break
          delay(2500)
          authorized.forEach { ch ->
            ch.lastPingSentMs = System.currentTimeMillis()
            sendWsText(ch, JSONObject().put("type", "PING").put("ts", ch.lastPingSentMs).toString())
          }
        }
      }
  }

  private fun stopPingLoopIfIdle() {
    if (channels.values.none { it.authorized }) {
      pingLoopJob?.cancel()
      pingLoopJob = null
    }
  }

  private fun scheduleAutoReconnect(channel: PeerChannel) {
    if (!channel.isClientSide || channel.intentionalDisconnect || !_state.value.autoReconnectEnabled) return
    if (channel.remoteIp == "127.0.0.1") return
    autoReconnectJob?.cancel()
    autoReconnectJob =
      scope.launch(Dispatchers.IO) {
        for (attempt in 1..4) {
          if (!isActive || !_state.value.autoReconnectEnabled) break
          if (channels.values.any { it.remoteIp == channel.remoteIp && it.remotePort == channel.remotePort && it.authorized }) {
            break
          }
          _state.update {
            it.copy(
              status = ConnectionStatus.PAIRING_PENDING,
              statusDetail = "Auto-reconnecting to ${channel.deviceName} ($attempt/4)...",
            )
          }
          appendLog("Auto-reconnect attempt $attempt/4 -> ${channel.remoteIp}:${channel.remotePort}")
          delay(3000L)
          val success = attemptSingleReconnect(channel.remoteIp, channel.remotePort, channel.pairingPin, channel.transportLabel)
          if (success) break
        }
      }
  }

  private fun attemptSingleReconnect(host: String, port: Int, pin: String, transportLabel: String): Boolean {
    return try {
      val socket = Socket()
      socket.connect(InetSocketAddress(host, port), 4000)
      val input = BufferedInputStream(socket.getInputStream())
      val output = BufferedOutputStream(socket.getOutputStream())
      if (!performClientWebSocketHandshake(host, port, input, output)) {
        socket.close()
        return false
      }
      val channelId = "ws_${host}_$port"
      val ch =
        PeerChannel(
          id = channelId,
          socket = socket,
          output = output,
          isClientSide = true,
          remoteIp = host,
          remotePort = port,
          deviceName = "Host ($host)",
          pairingPin = pin,
          transportLabel = transportLabel,
          authorized = false,
        )
      channels[channelId] = ch
      val pairReq =
        JSONObject().apply {
          put("type", "PAIR_REQUEST")
          put("deviceId", localDeviceId)
          put("deviceName", _state.value.localDeviceName)
          put("pin", pin)
          put("qrAuto", true)
        }
      sendWsText(ch, pairReq.toString())
      scope.launch(Dispatchers.IO) { readWsLoop(ch, input) }
      true
    } catch (_: Exception) {
      false
    }
  }

  private suspend fun handleIncomingWebSocketClient(socket: Socket) {
    try {
      val input = BufferedInputStream(socket.getInputStream())
      val output = BufferedOutputStream(socket.getOutputStream())
      if (!performServerWebSocketHandshake(input, output)) {
        socket.close()
        return
      }
      val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
      val remotePort = socket.port
      val channelId = "peer_${remoteIp}_$remotePort"
      val channel =
        PeerChannel(
          id = channelId,
          socket = socket,
          output = output,
          isClientSide = false,
          remoteIp = remoteIp,
          remotePort = remotePort,
          deviceName = "Peer ($remoteIp)",
          pairingPin = _state.value.pairingPin,
          transportLabel = if (remoteIp == "127.0.0.1") "WS Loopback" else "Wi-Fi WebSocket",
          authorized = false,
        )
      channels[channelId] = channel
      readWsLoop(channel, input)
    } catch (e: Exception) {
      Log.w(TAG, "Client handler error: ${e.message}")
      runCatching { socket.close() }
    }
  }

  private fun readWsLoop(channel: PeerChannel, input: BufferedInputStream) {
    val dataIn = DataInputStream(input)
    try {
      while (!channel.socket.isClosed) {
        val text = readWsTextFrame(dataIn) ?: break
        handleJsonMessage(channel, text)
      }
    } catch (_: Exception) {
      // Socket closed or EOF
    } finally {
      val wasAuthorized = channel.authorized
      channels.remove(channel.id)
      stopPingLoopIfIdle()
      _state.update { st ->
        val updated = st.connectedDevices.filterNot { it.deviceId == channel.id }
        st.copy(
          connectedDevices = updated,
          pendingRequests = st.pendingRequests.filterNot { it.requestId == channel.id },
          status =
            when {
              updated.isNotEmpty() -> ConnectionStatus.CONNECTED
              st.isOptedInToPairing -> ConnectionStatus.HOSTING_READY
              else -> ConnectionStatus.DISCONNECTED
            },
        )
      }
      if (wasAuthorized && !channel.intentionalDisconnect) {
        _connectionEvents.tryEmit(
          PeerConnectionEvent(
            deviceId = channel.id,
            deviceName = channel.deviceName,
            ipAddress = channel.remoteIp,
            port = channel.remotePort,
            pairingPin = channel.pairingPin,
            transportLabel = channel.transportLabel,
            connected = false,
            reason = "Connection lost",
          )
        )
        appendLog("Connection lost with ${channel.deviceName}")
        scheduleAutoReconnect(channel)
      }
      runCatching { channel.socket.close() }
    }
  }

  private fun handleJsonMessage(channel: PeerChannel, rawJson: String) {
    val obj = try { JSONObject(rawJson) } catch (_: Exception) { return }
    when (obj.optString("type")) {
      "PAIR_REQUEST" -> {
        val peerName = obj.optString("deviceName", "Remote-Device")
        val pin = obj.optString("pin", "")
        val qrAuto = obj.optBoolean("qrAuto", false)
        channel.deviceName = peerName
        val pinMatched = pin == _state.value.pairingPin
        if (pinMatched && (qrAuto || pin.isNotBlank())) {
          channel.authorized = true
          val ack =
            JSONObject().apply {
              put("type", "PAIR_ACCEPTED")
              put("deviceId", localDeviceId)
              put("deviceName", _state.value.localDeviceName)
            }
          sendWsText(channel, ack.toString())
          registerConnectedPeer(channel)
          appendLog("Secure PIN verified: $peerName paired over local WebSocket")
        } else {
          val pending =
            PendingPairRequest(
              requestId = channel.id,
              deviceId = obj.optString("deviceId", channel.id),
              deviceName = peerName,
              remoteAddress = "${channel.remoteIp}:${channel.remotePort}",
              pinProvided = pin,
              pinMatched = false,
            )
          _state.update { st -> st.copy(pendingRequests = st.pendingRequests + pending) }
          appendLog("Pairing request from $peerName awaiting approval")
        }
      }

      "PAIR_ACCEPTED" -> {
        channel.authorized = true
        channel.deviceName = obj.optString("deviceName", channel.deviceName)
        registerConnectedPeer(channel)
        appendLog("Offline WebSocket paired with ${channel.deviceName}")
      }

      "PAIR_REJECTED" -> {
        val reason = obj.optString("reason", "Rejected by host")
        channel.intentionalDisconnect = true
        _state.update { it.copy(status = ConnectionStatus.ERROR, statusDetail = reason) }
        disconnectDevice(channel.id)
      }

      "PING" -> {
        val ts = obj.optLong("ts", 0L)
        sendWsText(channel, JSONObject().put("type", "PONG").put("ts", ts).toString())
      }

      "PONG" -> {
        val sent = obj.optLong("ts", 0L)
        if (sent > 0L) {
          val rtt = (System.currentTimeMillis() - sent).coerceAtLeast(1L)
          _state.update { st ->
            st.copy(
              connectedDevices =
                st.connectedDevices.map { dev ->
                  if (dev.deviceId == channel.id) dev.copy(latencyMs = rtt, lastSeenMs = System.currentTimeMillis()) else dev
                }
            )
          }
        }
      }

      "TELEMETRY_UPDATE" -> {
        if (!channel.authorized) return
        val shareProgress = obj.optBoolean("shareGameProgress", false)
        val shareDice = obj.optBoolean("shareDiceTelemetry", false)
        val shareMode = obj.optBoolean("shareActiveMode", false)
        val events = mutableListOf<String>()
        obj.optJSONArray("recentEvents")?.let { arr ->
          for (i in 0 until arr.length()) events.add(arr.optString(i))
        }
        _state.update { st ->
          val updated =
            st.connectedDevices.map { dev ->
              if (dev.deviceId == channel.id) {
                dev.copy(
                  deviceName = obj.optString("deviceName", dev.deviceName),
                  lastSeenMs = System.currentTimeMillis(),
                  permissions = SharingPermissions(shareProgress, shareDice, shareMode),
                  activeMode = if (shareMode && obj.has("activeMode")) obj.optString("activeMode") else null,
                  currentTurn = if (shareProgress && obj.has("currentTurn")) obj.optString("currentTurn") else null,
                  tokensFinished = if (shareProgress && obj.has("tokensFinished")) obj.optInt("tokensFinished") else null,
                  tokensActive = if (shareProgress && obj.has("tokensActive")) obj.optInt("tokensActive") else null,
                  tokensHome = if (shareProgress && obj.has("tokensHome")) obj.optInt("tokensHome") else null,
                  progressPercent = if (shareProgress && obj.has("progressPercent")) obj.optInt("progressPercent") else null,
                  turnCount = if (shareProgress && obj.has("turnCount")) obj.optInt("turnCount") else null,
                  lastDiceRoll = if (shareDice && obj.has("lastDiceRoll")) obj.optInt("lastDiceRoll") else null,
                  recentEvents = events,
                )
              } else dev
            }
          st.copy(connectedDevices = updated)
        }
      }

      "DISCONNECT" -> {
        channel.intentionalDisconnect = true
        disconnectDevice(channel.id)
      }
    }
  }

  private fun registerConnectedPeer(channel: PeerChannel) {
    startPingLoop()
    val telemetry =
      RemoteDeviceTelemetry(
        deviceId = channel.id,
        deviceName = channel.deviceName,
        ipAddress = channel.remoteIp,
        port = channel.remotePort,
        transportLabel = channel.transportLabel,
        status = ConnectionStatus.CONNECTED,
        latencyMs = 1L,
        lastSeenMs = System.currentTimeMillis(),
        permissions = SharingPermissions(),
      )
    _state.update { st ->
      val updated = st.connectedDevices.filterNot { it.deviceId == channel.id } + telemetry
      st.copy(
        connectedDevices = updated,
        status = ConnectionStatus.CONNECTED,
        statusDetail = "${updated.size} local WebSocket peer(s) synced",
      )
    }
    _connectionEvents.tryEmit(
      PeerConnectionEvent(
        deviceId = channel.id,
        deviceName = channel.deviceName,
        ipAddress = channel.remoteIp,
        port = channel.remotePort,
        pairingPin = channel.pairingPin,
        transportLabel = channel.transportLabel,
        connected = true,
        reason = "Paired over ${channel.transportLabel}",
      )
    )
  }

  private fun performServerWebSocketHandshake(input: InputStream, output: OutputStream): Boolean {
    val headers = readHttpHeaders(input) ?: return false
    val key = headers["sec-websocket-key"] ?: return false
    val acceptBytes =
      MessageDigest.getInstance("SHA-1").digest((key.trim() + WS_GUID).toByteArray(Charsets.US_ASCII))
    val accept = Base64.encodeToString(acceptBytes, Base64.NO_WRAP)
    val response =
      "HTTP/1.1 101 Switching Protocols\r\n" +
        "Upgrade: websocket\r\n" +
        "Connection: Upgrade\r\n" +
        "Sec-WebSocket-Accept: $accept\r\n\r\n"
    output.write(response.toByteArray(Charsets.US_ASCII))
    output.flush()
    return true
  }

  private fun performClientWebSocketHandshake(
    host: String,
    port: Int,
    input: InputStream,
    output: OutputStream,
  ): Boolean {
    val nonce = ByteArray(16).also { secureRandom.nextBytes(it) }
    val key = Base64.encodeToString(nonce, Base64.NO_WRAP)
    val req =
      "GET /ludo-ws HTTP/1.1\r\n" +
        "Host: $host:$port\r\n" +
        "Upgrade: websocket\r\n" +
        "Connection: Upgrade\r\n" +
        "Sec-WebSocket-Key: $key\r\n" +
        "Sec-WebSocket-Version: 13\r\n\r\n"
    output.write(req.toByteArray(Charsets.US_ASCII))
    output.flush()
    val statusLine = readHttpLine(input) ?: return false
    if (!statusLine.contains("101")) return false
    while (true) {
      val line = readHttpLine(input) ?: return false
      if (line.isEmpty()) break
    }
    return true
  }

  private fun readHttpHeaders(input: InputStream): Map<String, String>? {
    val firstLine = readHttpLine(input) ?: return null
    if (!firstLine.startsWith("GET")) return null
    val map = mutableMapOf<String, String>()
    while (true) {
      val line = readHttpLine(input) ?: return null
      if (line.isEmpty()) break
      val colon = line.indexOf(':')
      if (colon > 0) {
        map[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
      }
    }
    return map
  }

  private fun readHttpLine(input: InputStream): String? {
    val sb = StringBuilder()
    while (true) {
      val b = input.read()
      if (b == -1) return null
      if (b == '\n'.code) {
        val len = sb.length
        if (len > 0 && sb[len - 1] == '\r') sb.deleteCharAt(len - 1)
        return sb.toString()
      }
      sb.append(b.toChar())
      if (sb.length > 4096) return null
    }
  }

  private fun sendWsText(channel: PeerChannel, message: String) {
    val payload = message.toByteArray(Charsets.UTF_8)
    synchronized(channel.output) {
      try {
        val len = payload.size
        val maskBit = if (channel.isClientSide) 0x80 else 0x00
        channel.output.write(0x81)
        when {
          len <= 125 -> channel.output.write(maskBit or len)
          len <= 65535 -> {
            channel.output.write(maskBit or 126)
            channel.output.write((len ushr 8) and 0xFF)
            channel.output.write(len and 0xFF)
          }
          else -> {
            channel.output.write(maskBit or 127)
            for (shift in 56 downTo 0 step 8) {
              channel.output.write(((len.toLong() ushr shift) and 0xFF).toInt())
            }
          }
        }
        if (channel.isClientSide) {
          val mask = ByteArray(4).also { secureRandom.nextBytes(it) }
          channel.output.write(mask)
          val masked = ByteArray(len)
          for (i in 0 until len) {
            masked[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
          }
          channel.output.write(masked)
        } else {
          channel.output.write(payload)
        }
        channel.output.flush()
      } catch (_: Exception) {
      }
    }
  }

  private fun readWsTextFrame(dataIn: DataInputStream): String? {
    while (true) {
      val b0 = dataIn.read()
      if (b0 == -1) return null
      val b1 = dataIn.read()
      if (b1 == -1) return null
      val opcode = b0 and 0x0F
      val masked = (b1 and 0x80) != 0
      var len = (b1 and 0x7F).toLong()
      if (len == 126L) {
        len = ((dataIn.read() shl 8) or dataIn.read()).toLong()
      } else if (len == 127L) {
        len = dataIn.readLong()
      }
      if (len < 0 || len > 1_048_576L) return null
      val maskKey = if (masked) ByteArray(4).also { dataIn.readFully(it) } else null
      val payload = ByteArray(len.toInt())
      dataIn.readFully(payload)
      if (maskKey != null) {
        for (i in payload.indices) {
          payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
        }
      }
      when (opcode) {
        0x8 -> return null
        0x1 -> return String(payload, Charsets.UTF_8)
        else -> continue
      }
    }
  }

  private fun appendLog(entry: String) {
    _state.update { st -> st.copy(networkLogs = (listOf(entry) + st.networkLogs).take(30)) }
  }

  fun shutdown() {
    networkCallback?.let { cb ->
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      runCatching { cm?.unregisterNetworkCallback(cb) }
    }
    autoReconnectJob?.cancel()
    stopDiscovery()
    stopHosting()
    pingLoopJob?.cancel()
    channels.keys.toList().forEach { disconnectDevice(it) }
  }
}
