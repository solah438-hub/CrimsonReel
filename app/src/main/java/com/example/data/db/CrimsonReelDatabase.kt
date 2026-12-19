package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VideoItem::class,
        Playlist::class,
        PlaylistCrossRef::class,
        DownloadJob::class
    ],
    version = 4,
    exportSchema = false
)
abstract class CrimsonReelDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadJobDao(): DownloadJobDao

    companion object {
        @Volatile
        private var INSTANCE: CrimsonReelDatabase? = null

        fun getInstance(context: Context): CrimsonReelDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CrimsonReelDatabase::class.java,
                    "crimson_reel.db"
                ).addMigrations(preserveLibrary(1), preserveLibrary(2), collections)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

// The four library tables have identical schemas in both prior installations.
// Room validates them on upgrade. Unrelated tables and existing media stay intact.
private fun preserveLibrary(from: Int) = object : androidx.room.migration.Migration(from, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
}

private val collections = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE videos ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE videos ADD COLUMN later INTEGER NOT NULL DEFAULT 0")
    }
}
