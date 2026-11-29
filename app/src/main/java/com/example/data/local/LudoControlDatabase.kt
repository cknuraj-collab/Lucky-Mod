package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [PairingHistoryEntity::class, TelemetryEventEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class LudoControlDatabase : RoomDatabase() {
  abstract fun ludoLocalDao(): LudoLocalDao

  companion object {
    @Volatile
    private var instance: LudoControlDatabase? = null

    fun getInstance(context: Context): LudoControlDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
              context.applicationContext,
              LudoControlDatabase::class.java,
              "ludo_control_offline.db",
            )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { instance = it }
        }
    }
  }
}
