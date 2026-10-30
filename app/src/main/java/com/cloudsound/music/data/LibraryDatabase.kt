package com.cloudsound.music.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** 一台 WebDAV 服务器。可同时保存多台，[isActive] 表示当前正在浏览的那台。 */
@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val url: String,
    val username: String = "",
    val password: String = "",
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val displayName: String get() = name.ifBlank { url }
}

@Entity(tableName = "songs", indices = [Index(value = ["url"], unique = true)])
data class Song(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val artist: String? = null,
    val url: String,
    val path: String,
    val fileName: String,
    val folder: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val serverId: Long = 0L,
    val addedAt: Long = System.currentTimeMillis()
) {
    val subtitle: String
        get() = listOfNotNull(
            artist?.takeIf { it.isNotBlank() },
            folder.trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { "未知艺术家" }
}

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val colorIndex: Int = 0,
    val coverUri: String? = null
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(
            entity = Playlist::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Song::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("songId")]
)
data class PlaylistSong(
    val playlistId: Long,
    val songId: Long,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithCount(
    @Embedded val playlist: Playlist,
    @ColumnInfo(name = "songCount") val songCount: Int
)

@Dao
interface ServerDao {

    @Query("SELECT * FROM servers ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers ORDER BY createdAt ASC")
    suspend fun all(): List<ServerEntity>

    @Query("SELECT * FROM servers WHERE isActive = 1 LIMIT 1")
    suspend fun active(): ServerEntity?

    @Insert
    suspend fun insert(server: ServerEntity): Long

    @Update
    suspend fun update(server: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE servers SET isActive = 0")
    suspend fun clearActive()

    @Query("UPDATE servers SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: Long)

    @Query("SELECT COUNT(*) FROM servers")
    suspend fun count(): Int
}

@Dao
interface MusicDao {

    @Query("SELECT * FROM songs ORDER BY addedAt DESC")
    fun observeSongs(): Flow<List<Song>>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun songById(id: Long): Song?

    @Query("SELECT * FROM songs WHERE url = :url LIMIT 1")
    suspend fun songByUrl(url: String): Song?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSong(song: Song): Long

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun deleteSong(id: Long)

    @Update
    suspend fun updateSong(song: Song)

    @Query("UPDATE songs SET durationMs = :durationMs WHERE id = :id")
    suspend fun updateDuration(id: Long, durationMs: Long)

    @Query(
        """
        SELECT p.*, (SELECT COUNT(*) FROM playlist_songs ps WHERE ps.playlistId = p.id) AS songCount
        FROM playlists p ORDER BY p.createdAt ASC
        """
    )
    fun observePlaylists(): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observePlaylist(id: Long): Flow<Playlist?>

    @Insert
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("UPDATE playlists SET coverUri = :coverUri WHERE id = :id")
    suspend fun updatePlaylistCover(id: Long, coverUri: String?)

    @Query("SELECT coverUri FROM playlists WHERE id = :id")
    suspend fun playlistCover(id: Long): String?

    /** 歌曲自身没有封面时，取它所在歌单里第一个已设置封面的歌单封面。 */
    @Query(
        """
        SELECT p.coverUri FROM playlists p
        INNER JOIN playlist_songs ps ON ps.playlistId = p.id
        WHERE ps.songId = :songId AND p.coverUri IS NOT NULL AND p.coverUri != ''
        ORDER BY p.createdAt ASC LIMIT 1
        """
    )
    suspend fun coverForSong(songId: Long): String?

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playlist_songs ps ON s.id = ps.songId
        WHERE ps.playlistId = :playlistId
        ORDER BY ps.position ASC
        """
    )
    fun observePlaylistSongs(playlistId: Long): Flow<List<Song>>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistSong(ref: PlaylistSong): Long

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeFromPlaylist(playlistId: Long, songId: Long)

    @Query("SELECT COUNT(*) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun countInPlaylist(playlistId: Long): Int
}

@Database(
    entities = [ServerEntity::class, Song::class, Playlist::class, PlaylistSong::class],
    version = 3,
    exportSchema = false
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
    abstract fun serverDao(): ServerDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `servers` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, " +
                        "`username` TEXT NOT NULL, " +
                        "`password` TEXT NOT NULL, " +
                        "`isActive` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `serverId` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `playlists` ADD COLUMN `coverUri` TEXT DEFAULT NULL")
            }
        }

        fun build(context: Context): LibraryDatabase =
            Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration()
                .build()
    }
}
