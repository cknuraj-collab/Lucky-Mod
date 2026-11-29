package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LudoLocalDao {

  @Query("SELECT * FROM pairing_history ORDER BY lastConnectedMs DESC LIMIT 25")
  fun getPairingHistory(): Flow<List<PairingHistoryEntity>>

  @Query("DELETE FROM pairing_history WHERE ipAddress = :ipAddress AND port = :port")
  suspend fun deleteByEndpoint(ipAddress: String, port: Int)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPairingHistory(entry: PairingHistoryEntity)

  @Transaction
  suspend fun upsertPairingHistory(entry: PairingHistoryEntity) {
    deleteByEndpoint(entry.ipAddress, entry.port)
    insertPairingHistory(entry)
  }

  @Query("UPDATE pairing_history SET lastStatus = :status, lastConnectedMs = :timestampMs WHERE ipAddress = :ipAddress AND port = :port")
  suspend fun updateEndpointStatus(ipAddress: String, port: Int, status: String, timestampMs: Long)

  @Query("DELETE FROM pairing_history WHERE id = :id")
  suspend fun deletePairingHistoryById(id: Long)

  @Query("DELETE FROM pairing_history")
  suspend fun clearPairingHistory()

  @Query("SELECT * FROM telemetry_events ORDER BY timestampMs DESC LIMIT 60")
  fun getRecentEvents(): Flow<List<TelemetryEventEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEvent(event: TelemetryEventEntity)

  @Query("DELETE FROM telemetry_events WHERE id NOT IN (SELECT id FROM telemetry_events ORDER BY timestampMs DESC LIMIT 60)")
  suspend fun trimOldEvents()

  @Query("DELETE FROM telemetry_events")
  suspend fun clearEvents()
}
