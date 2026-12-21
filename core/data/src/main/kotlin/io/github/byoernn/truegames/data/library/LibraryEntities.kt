package io.github.byoernn.truegames.data.library

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class EntrySource { CATALOG, USER_URL, USER_APP }
enum class LibraryType { WEB, PWA, ANDROID }
enum class OpenMode { PLAYER, CUSTOM_TAB }
enum class LibraryState { OK, NOT_INSTALLED, UNREACHABLE, REMOVED, BLOCKED }
enum class SessionPrecision { EXACT, NONE }

/** Spec 7.3. `id` is `cat-<catalogId>`, `url-<uuid>` or `app-<uuid>`. */
@Serializable
@Entity(
    tableName = "library_entry",
    indices = [Index(value = ["catalogId"], unique = true), Index("url"), Index("packageName")],
)
data class LibraryEntry(
    @PrimaryKey val id: String,
    val catalogId: String? = null,
    val source: EntrySource,
    val type: LibraryType,
    val title: String,
    val iconUri: String? = null,
    val url: String? = null,
    val packageName: String? = null,
    val openMode: OpenMode = OpenMode.PLAYER,
    /** portrait | landscape | any */
    val orientation: String = "any",
    /** entry-<id> | user | default; fixed on first start, never migrated (spec 7.6). */
    val webProfile: String? = null,
    val isFavorite: Boolean = false,
    val addedAt: Long,
    val lastPlayedAt: Long? = null,
    val totalActiveMs: Long = 0,
    val launchCount: Int = 0,
    val isWatchlisted: Boolean = false,
    val state: LibraryState = LibraryState.OK,
    /** Soft delete for the 5 s undo (FR-5.3); purged on next start. */
    @ColumnInfo(defaultValue = "0") val pendingRemoval: Boolean = false,
) {
    val isOwn: Boolean get() = source != EntrySource.CATALOG
    val launchable: Boolean get() = state != LibraryState.BLOCKED && state != LibraryState.NOT_INSTALLED
}

@Entity(tableName = "play_session", indices = [Index("entryId")])
data class PlaySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: String,
    val startedAt: Long,
    val activeMs: Long,
    val endReason: String,
    val precision: SessionPrecision,
    val origin: String,
    /** Device had no network when the session started (tg_offline). */
    @ColumnInfo(defaultValue = "0") val offline: Boolean = false,
)

/** Last valid progress file per entry (spec 19.3); only curated entries with truegamesProgress. */
@Entity(tableName = "game_progress")
data class GameProgressRow(
    @PrimaryKey val entryId: String,
    val json: String,
    val unlocked: Int,
    val total: Int,
    val updatedAt: Long,
)

/** Unlocked TrueGames app achievements; `sentAt == null` is the queue for Play Games (spec 19.2). */
@Entity(tableName = "app_achievement")
data class AppAchievementRow(
    @PrimaryKey val id: String,
    val unlockedAt: Long,
    val sentAt: Long? = null,
)

/** Small persistent flags, e.g. "a shortcut was created once". */
@Entity(tableName = "app_flag")
data class AppFlag(@PrimaryKey val key: String, val value: Long)
