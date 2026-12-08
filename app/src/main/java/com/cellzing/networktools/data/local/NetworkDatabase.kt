package com.cellzing.networktools.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DiagnosticLogEntity::class, SignalSpotEntity::class, SignalFluctuationEntity::class],
    version = 5,
    exportSchema = false
)
abstract class NetworkDatabase : RoomDatabase() {
    abstract fun diagnosticLogDao(): DiagnosticLogDao
    abstract fun signalSpotDao(): SignalSpotDao
    abstract fun signalFluctuationDao(): SignalFluctuationDao

    companion object {
        @Volatile
        private var INSTANCE: NetworkDatabase? = null

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_diagnostic_logs_timestampMillis` ON `diagnostic_logs` (`timestampMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_signal_spots_timestampMillis` ON `signal_spots` (`timestampMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_signal_spots_zoneCategory` ON `signal_spots` (`zoneCategory`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_signal_fluctuations_timestampMillis` ON `signal_fluctuations` (`timestampMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_signal_fluctuations_source_timestampMillis` ON `signal_fluctuations` (`source`, `timestampMillis`)"
                )
            }
        }

        fun getInstance(context: Context): NetworkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NetworkDatabase::class.java,
                    "netcontrol_diagnostics.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
