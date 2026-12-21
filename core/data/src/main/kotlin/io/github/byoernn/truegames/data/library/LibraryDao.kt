package io.github.byoernn.truegames.data.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Entries; used by both databases (library.db and the not-backed-up device.db). */
@Dao
interface EntryDao {
    @Query("SELECT * FROM library_entry WHERE pendingRemoval = 0")
    fun observeEntries(): Flow<List<LibraryEntry>>

    @Query("SELECT * FROM library_entry WHERE pendingRemoval = 0")
    suspend fun entries(): List<LibraryEntry>

    @Query("SELECT * FROM library_entry WHERE id = :id")
    suspend fun byId(id: String): LibraryEntry?

    @Query("SELECT * FROM library_entry WHERE catalogId = :catalogId")
    suspend fun byCatalogId(catalogId: String): LibraryEntry?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: LibraryEntry)

    @Update
    suspend fun update(entry: LibraryEntry)

    @Query("UPDATE library_entry SET pendingRemoval = :pending WHERE id = :id")
    suspend fun setPendingRemoval(id: String, pending: Boolean)

    @Query("SELECT id FROM library_entry WHERE pendingRemoval = 1")
    suspend fun pendingRemovalIds(): List<String>

    @Query("DELETE FROM library_entry WHERE pendingRemoval = 1")
    suspend fun purgeRemoved()
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insertSession(session: PlaySession)

    @Query("SELECT * FROM play_session WHERE entryId = :entryId ORDER BY startedAt DESC")
    suspend fun sessions(entryId: String): List<PlaySession>

    @Query("SELECT COUNT(*) FROM play_session")
    suspend fun sessionCount(): Int

    @Query("DELETE FROM play_session WHERE entryId IN (:ids)")
    suspend fun deleteSessions(ids: List<String>)

    @Query("SELECT * FROM game_progress WHERE entryId = :entryId")
    suspend fun progress(entryId: String): GameProgressRow?

    @Query("SELECT * FROM game_progress")
    fun observeProgress(): Flow<List<GameProgressRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(row: GameProgressRow)

    @Query("DELETE FROM game_progress WHERE entryId IN (:ids)")
    suspend fun deleteProgress(ids: List<String>)
}

@Dao
interface AchievementDao {
    @Query("SELECT * FROM play_session")
    suspend fun allSessions(): List<PlaySession>

    @Query("SELECT COALESCE(SUM(unlocked), 0) FROM game_progress")
    suspend fun gameAchievementsUnlocked(): Int

    @Query("SELECT * FROM app_achievement")
    fun observeUnlocked(): Flow<List<AppAchievementRow>>

    @Query("SELECT * FROM app_achievement")
    suspend fun unlocked(): List<AppAchievementRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUnlocked(rows: List<AppAchievementRow>)

    @Query("SELECT * FROM app_achievement WHERE sentAt IS NULL")
    suspend fun pending(): List<AppAchievementRow>

    @Query("UPDATE app_achievement SET sentAt = :at WHERE id = :id")
    suspend fun markSent(id: String, at: Long)

    @Query("SELECT value FROM app_flag WHERE `key` = :key")
    suspend fun flag(key: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setFlag(flag: AppFlag)
}
