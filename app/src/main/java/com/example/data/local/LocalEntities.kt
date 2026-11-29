package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pairing_history")
data class PairingHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val deviceId: String,
  val deviceName: String,
  val ipAddress: String,
  val port: Int,
  val pairingPin: String,
  val transportType: String,
  val lastStatus: String,
  val lastConnectedMs: Long,
)

@Entity(tableName = "telemetry_events")
data class TelemetryEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val sourceDeviceName: String,
  val eventType: String,
  val message: String,
  val timestampMs: Long,
)
