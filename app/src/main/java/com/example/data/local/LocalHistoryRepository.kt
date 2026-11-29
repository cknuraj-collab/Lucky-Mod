package com.example.data.local

import kotlinx.coroutines.flow.Flow

class LocalHistoryRepository(private val dao: LudoLocalDao) {

  val pairingHistoryFlow: Flow<List<PairingHistoryEntity>> = dao.getPairingHistory()
  val recentEventsFlow: Flow<List<TelemetryEventEntity>> = dao.getRecentEvents()

  suspend fun recordPairedDevice(
    deviceId: String,
    deviceName: String,
    ipAddress: String,
    port: Int,
    pairingPin: String,
    transportType: String,
    status: String = "Connected",
  ) {
    dao.upsertPairingHistory(
      PairingHistoryEntity(
        deviceId = deviceId,
        deviceName = deviceName,
        ipAddress = ipAddress,
        port = port,
        pairingPin = pairingPin,
        transportType = transportType,
        lastStatus = status,
        lastConnectedMs = System.currentTimeMillis(),
      )
    )
  }

  suspend fun markEndpointStatus(ipAddress: String, port: Int, status: String) {
    dao.updateEndpointStatus(ipAddress, port, status, System.currentTimeMillis())
  }

  suspend fun removePairingEntry(id: Long) {
    dao.deletePairingHistoryById(id)
  }

  suspend fun clearPairingHistory() {
    dao.clearPairingHistory()
  }

  suspend fun logEvent(sourceDeviceName: String, eventType: String, message: String) {
    dao.insertEvent(
      TelemetryEventEntity(
        sourceDeviceName = sourceDeviceName,
        eventType = eventType,
        message = message,
        timestampMs = System.currentTimeMillis(),
      )
    )
    dao.trimOldEvents()
  }

  suspend fun clearEvents() {
    dao.clearEvents()
  }
}
