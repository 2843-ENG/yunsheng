package com.cloudsound.music.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

/**
 * 音乐库的唯一业务入口。UI / ViewModel 只能通过它读写数据，
 * 将来换成别的数据源（本地扫描、SMB 等）时不需要改界面。
 */
class MusicRepository(private val db: LibraryDatabase) {

    private val dao = db.musicDao()

    val songs: Flow<List<Song>> = dao.observeSongs()
    val playlists: Flow<List<PlaylistWithCount>> = dao.observePlaylists()

    fun playlistSongs(playlistId: Long): Flow<List<Song>> = dao.observePlaylistSongs(playlistId)
    fun playlist(playlistId: Long): Flow<Playlist?> = dao.observePlaylist(playlistId)

    suspend fun createPlaylist(name: String, coverUri: String? = null): Long {
        val trimmed = name.trim().ifEmpty { "新建歌单" }
        val color = abs(trimmed.hashCode()) % 6
        return dao.insertPlaylist(Playlist(name = trimmed, colorIndex = color, coverUri = coverUri))
    }

    /** 新建歌单并立刻放入指定歌曲。 */
    suspend fun createPlaylistWithSongs(
        name: String,
        songIds: Collection<Long>,
        coverUri: String? = null
    ): Long {
        val id = createPlaylist(name, coverUri)
        addSongsToPlaylist(id, songIds)
        return id
    }

    /** 把已在歌曲库里的歌曲加入歌单（自动去重）。 */
    suspend fun addSongsToPlaylist(playlistId: Long, songIds: Collection<Long>) = db.withTransaction {
        var position = dao.maxPosition(playlistId)
        for (songId in songIds) {
            position++
            dao.insertPlaylistSong(PlaylistSong(playlistId, songId, position))
        }
    }

    suspend fun renamePlaylist(playlistId: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) dao.renamePlaylist(playlistId, trimmed)
    }

    suspend fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        val oldCover = dao.playlistCover(playlistId)
        dao.updatePlaylistCover(playlistId, coverUri)
        if (!oldCover.isNullOrBlank() && oldCover != coverUri) {
            CoverStorage.deleteFile(oldCover)
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        val cover = dao.playlistCover(playlistId)
        dao.deletePlaylist(playlistId)
        CoverStorage.deleteFile(cover)
    }

    suspend fun deleteSong(songId: Long) = dao.deleteSong(songId)

    suspend fun removeFromPlaylist(playlistId: Long, songId: Long) =
        dao.removeFromPlaylist(playlistId, songId)

    suspend fun updateDuration(songId: Long, durationMs: Long) {
        if (durationMs > 0) dao.updateDuration(songId, durationMs)
    }

    /** 歌曲没有自己的封面时，用它所属歌单的封面代替。 */
    suspend fun coverForSong(songId: Long): String? = dao.coverForSong(songId)

    /**
     * 把 WebDAV 条目导入歌曲库；[playlistId] 不为空时同时加入该歌单。
     * 已存在的歌曲按 URL 去重，但仍然会加入歌单。
     */
    suspend fun importEntries(
        entries: List<DavEntry>,
        playlistId: Long? = null,
        serverId: Long = 0L
    ): ImportResult =
        db.withTransaction {
            val audioFiles = entries.filter { it.isAudio }
            var added = 0
            var duplicated = 0
            var position = playlistId?.let { dao.maxPosition(it) } ?: -1

            for (entry in audioFiles) {
                val existing = dao.songByUrl(entry.url)
                val songId: Long
                if (existing != null) {
                    duplicated++
                    songId = existing.id
                } else {
                    val newId = dao.insertSong(entry.toSong(serverId))
                    if (newId > 0) {
                        added++
                        songId = newId
                    } else {
                        val fallback = dao.songByUrl(entry.url) ?: continue
                        duplicated++
                        songId = fallback.id
                    }
                }

                if (playlistId != null) {
                    position++
                    dao.insertPlaylistSong(PlaylistSong(playlistId, songId, position))
                }
            }
            ImportResult(added = added, duplicated = duplicated, total = audioFiles.size)
        }

    private fun DavEntry.toSong(serverId: Long): Song = toSongModel(serverId)
}

/** 把云端条目转换成可临时播放的歌曲对象（未入库时 id 为 0）。 */
fun DavEntry.toSongModel(serverId: Long = 0L): Song {
    val (title, artist) = TrackMeta.parse(name)
    return Song(
        title = title,
        artist = artist,
        url = url,
        path = path,
        fileName = name,
        folder = path.substringBeforeLast('/', ""),
        sizeBytes = sizeBytes.coerceAtLeast(0L),
        serverId = serverId
    )
}
