package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        InstanceEntity::class,
        InstalledModEntity::class,
        PlayerSkinEntity::class,
        AccountEntity::class,
        ControlLayoutEntity::class,
        ServerEntryEntity::class,
        ConsoleLogEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun instanceDao(): InstanceDao
    abstract fun installedModDao(): InstalledModDao
    abstract fun playerSkinDao(): PlayerSkinDao
    abstract fun accountDao(): AccountDao
    abstract fun controlLayoutDao(): ControlLayoutDao
    abstract fun serverDao(): ServerDao
    abstract fun consoleLogDao(): ConsoleLogDao

    companion object {
        @Volatile
        private var INSTANCE: LauncherDatabase? = null

        fun getInstance(context: Context): LauncherDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "royal_launcher.db",
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
