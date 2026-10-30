package com.cloudsound.music.ui.state

import com.cloudsound.music.data.DavEntry
import com.cloudsound.music.data.PlaylistWithCount
import com.cloudsound.music.data.ServerEntity
import com.cloudsound.music.data.Song

/** 歌曲页状态（纯数据，不含任何 Android / Compose 依赖）。 */
data class SongsUiState(
    val songs: List<Song> = emptyList(),
    val query: String = "",
    val selection: Set<Long> = emptySet(),
    val isLoading: Boolean = true
) {
    val visibleSongs: List<Song>
        get() = if (query.isBlank()) {
            songs
        } else {
            songs.filter { song ->
                song.title.contains(query, ignoreCase = true) ||
                    song.artist?.contains(query, ignoreCase = true) == true ||
                    song.fileName.contains(query, ignoreCase = true)
            }
        }

    val isSelecting: Boolean get() = selection.isNotEmpty()
}

data class PlaylistsUiState(
    val playlists: List<PlaylistWithCount> = emptyList(),
    val isLoading: Boolean = true
)

data class PlaylistDetailUiState(
    val playlistId: Long = 0L,
    val name: String = "",
    val colorIndex: Int = 0,
    val coverUri: String? = null,
    val songs: List<Song> = emptyList(),
    val isLoading: Boolean = true
)

/** 云音乐库（WebDAV 文件管理）页状态。 */
data class CloudUiState(
    val servers: List<ServerEntity> = emptyList(),
    val activeServer: ServerEntity? = null,
    val currentPath: String = "/",
    val currentTitle: String = "云音乐库",
    val entries: List<DavEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selection: Set<String> = emptySet(),
    val selectionMode: Boolean = false,
    val isImporting: Boolean = false,
    val importProgress: String = "",
    val message: String? = null,
    val canGoUp: Boolean = false,
    val testing: Boolean = false,
    val testResult: String? = null,
    val testSucceeded: Boolean = false
) {
    val connected: Boolean get() = activeServer != null
    val selectedEntries: List<DavEntry> get() = entries.filter { it.url in selection }
    val selectedCount: Int get() = selection.size
    val folders: List<DavEntry> get() = entries.filter { it.isDirectory }
    val audioFiles: List<DavEntry> get() = entries.filter { it.isAudio }
}
