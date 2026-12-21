package io.github.byoernn.truegames.data.library

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Catalog and link entries, sessions and progress. Backed up (spec 7.7, backup rules name the file).
 */
@Database(
    entities = [LibraryEntry::class, PlaySession::class, GameProgressRow::class, AppAchievementRow::class, AppFlag::class],
    version = 1,
    exportSchema = true,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao
    abstract fun sessions(): SessionDao
    abstract fun achievements(): AchievementDao

    companion object {
        const val NAME = "library.db"
        fun open(context: Context) = Room.databaseBuilder(context, LibraryDatabase::class.java, NAME).build()
    }
}

/**
 * Installed apps the user added (USER_APP). Kept apart so the app list never lands in the
 * auto-backup (FR-7 AK, spec 7.7). Sessions of these entries live in library.db under their
 * opaque `app-<uuid>` id only.
 */
@Database(entities = [LibraryEntry::class], version = 1, exportSchema = true)
abstract class DeviceDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao

    companion object {
        const val NAME = "device.db"
        fun open(context: Context) = Room.databaseBuilder(context, DeviceDatabase::class.java, NAME).build()
    }
}
