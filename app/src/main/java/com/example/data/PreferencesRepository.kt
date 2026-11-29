package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.SharingPermissions
import com.example.model.TestingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ludo_control_prefs")

data class StoredPrefs(
  val deviceAlias: String = android.os.Build.MODEL.ifBlank { "Android-Ludo-Lab" },
  val activeMode: TestingMode = TestingMode.NORMAL_MODE,
  val godModeUnlockAnyRoll: Boolean = true,
  val sharingPermissions: SharingPermissions = SharingPermissions(),
  val lastPairedHost: String = "",
  val lastPairedPort: Int = 8945,
  val lastPairedPin: String = "",
  val savedPairingPin: String = "",
  val autoReconnectEnabled: Boolean = true,
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val DEVICE_ALIAS = stringPreferencesKey("device_alias")
    val ACTIVE_MODE = stringPreferencesKey("active_mode")
    val GOD_UNLOCK_ANY_ROLL = booleanPreferencesKey("god_unlock_any_roll")
    val SHARE_PROGRESS = booleanPreferencesKey("share_progress")
    val SHARE_DICE = booleanPreferencesKey("share_dice")
    val SHARE_MODE = booleanPreferencesKey("share_mode")
    val LAST_HOST = stringPreferencesKey("last_host")
    val LAST_PORT = intPreferencesKey("last_port")
    val LAST_PIN = stringPreferencesKey("last_pin")
    val SAVED_PAIRING_PIN = stringPreferencesKey("saved_pairing_pin")
    val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
  }

  val prefsFlow: Flow<StoredPrefs> =
    context.dataStore.data.map { prefs ->
      val modeName = prefs[Keys.ACTIVE_MODE] ?: TestingMode.NORMAL_MODE.name
      val mode = TestingMode.entries.firstOrNull { it.name == modeName } ?: TestingMode.NORMAL_MODE
      StoredPrefs(
        deviceAlias = prefs[Keys.DEVICE_ALIAS] ?: android.os.Build.MODEL.ifBlank { "Android-Ludo-Lab" },
        activeMode = mode,
        godModeUnlockAnyRoll = prefs[Keys.GOD_UNLOCK_ANY_ROLL] ?: true,
        sharingPermissions =
          SharingPermissions(
            shareGameProgress = prefs[Keys.SHARE_PROGRESS] ?: true,
            shareDiceTelemetry = prefs[Keys.SHARE_DICE] ?: true,
            shareActiveMode = prefs[Keys.SHARE_MODE] ?: true,
          ),
        lastPairedHost = prefs[Keys.LAST_HOST] ?: "",
        lastPairedPort = prefs[Keys.LAST_PORT] ?: 8945,
        lastPairedPin = prefs[Keys.LAST_PIN] ?: "",
        savedPairingPin = prefs[Keys.SAVED_PAIRING_PIN] ?: "",
        autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: true,
      )
    }

  suspend fun saveDeviceAlias(alias: String) {
    context.dataStore.edit { it[Keys.DEVICE_ALIAS] = alias.trim().ifEmpty { "Android-Ludo" }.take(36) }
  }

  suspend fun saveActiveMode(mode: TestingMode) {
    context.dataStore.edit { it[Keys.ACTIVE_MODE] = mode.name }
  }

  suspend fun saveGodModeUnlock(enabled: Boolean) {
    context.dataStore.edit { it[Keys.GOD_UNLOCK_ANY_ROLL] = enabled }
  }

  suspend fun saveSharingPermissions(permissions: SharingPermissions) {
    context.dataStore.edit {
      it[Keys.SHARE_PROGRESS] = permissions.shareGameProgress
      it[Keys.SHARE_DICE] = permissions.shareDiceTelemetry
      it[Keys.SHARE_MODE] = permissions.shareActiveMode
    }
  }

  suspend fun saveLastPairedTarget(host: String, port: Int, pin: String) {
    context.dataStore.edit {
      it[Keys.LAST_HOST] = host.trim()
      it[Keys.LAST_PORT] = port
      it[Keys.LAST_PIN] = pin.trim()
    }
  }

  suspend fun savePairingPin(pin: String) {
    context.dataStore.edit { it[Keys.SAVED_PAIRING_PIN] = pin.filter { c -> c.isDigit() }.take(6) }
  }

  suspend fun saveAutoReconnect(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
  }
}
