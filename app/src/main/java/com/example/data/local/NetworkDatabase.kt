package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DiagnosticLogEntity::class, SignalSpotEntity::class, SignalFluctuationEntity::class],
    version = 4,
    exportSchema = false
)
abstract class NetworkDatabase : RoomDatabase() {
    abstract fun diagnosticLogDao(): DiagnosticLogDao
    abstract fun signalSpotDao(): SignalSpotDao
    abstract fun signalFluctuationDao(): SignalFluctuationDao

    companion object {
        @Volatile
        private var INSTANCE: NetworkDatabase? = null

        fun getInstance(context: Context): NetworkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NetworkDatabase::class.java,
                    "netcontrol_diagnostics.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
