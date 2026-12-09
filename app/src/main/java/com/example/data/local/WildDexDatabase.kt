package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [LocalSightingEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(WildDexRoomConverters::class)
abstract class WildDexDatabase : RoomDatabase() {
    abstract fun sightingDao(): SightingDao

    companion object {
        private const val DB_NAME = "wilddex_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sightings ADD COLUMN identificationDetailsJson TEXT")
            }
        }

        @Volatile
        private var instance: WildDexDatabase? = null

        fun getInstance(context: Context): WildDexDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WildDexDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
