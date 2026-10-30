package com.cloudsound.music.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloudsound.music.data.MusicRepository
import com.cloudsound.music.ui.state.PlaylistsUiState
import com.cloudsound.music.ui.state.SongsUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 歌曲列表 + 歌单列表的业务逻辑。界面只读取 StateFlow、调用方法。 */
class LibraryViewModel(private val repository: MusicRepository) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selection = MutableStateFlow<Set<Long>>(emptySet())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val songsState: StateFlow<SongsUiState> =
        combine(repository.songs, query, selection) { songs, q, selected ->
            SongsUiState(songs = songs, query = q, selection = selected, isLoading = false)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongsUiState())

    val playlistsState: StateFlow<PlaylistsUiState> =
        repository.playlists
            .map { PlaylistsUiState(playlists = it, isLoading = false) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistsUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun toggleSelection(songId: Long) {
        selection.update { if (songId in it) it - songId else it + songId }
    }

    fun selectAll(songIds: Set<Long>) {
        selection.value = songIds
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun addSongsToPlaylist(songIds: Set<Long>, playlistId: Long) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            repository.addSongsToPlaylist(playlistId, songIds)
            selection.value = emptySet()
            _messages.emit("已加入歌单")
        }
    }

    fun createPlaylistWithSongs(name: String, songIds: Set<Long>, coverUri: String? = null) {
        viewModelScope.launch {
            repository.createPlaylistWithSongs(name, songIds, coverUri)
            selection.value = emptySet()
            _messages.emit("已创建歌单「${name.trim()}」")
        }
    }

    fun createPlaylist(name: String, coverUri: String? = null) {
        viewModelScope.launch { repository.createPlaylist(name, coverUri) }
    }

    fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        viewModelScope.launch {
            repository.updatePlaylistCover(playlistId, coverUri)
            _messages.emit(if (coverUri != null) "歌单封面已更新" else "歌单封面已移除")
        }
    }

    fun removeSongs(songIds: Set<Long>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            songIds.forEach { repository.deleteSong(it) }
            selection.value = emptySet()
            _messages.emit("已从歌曲列表移除 ${songIds.size} 首")
        }
    }

    fun removeSong(songId: Long) {
        viewModelScope.launch { repository.deleteSong(songId) }
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch { repository.renamePlaylist(playlistId, name) }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _messages.emit("歌单已删除")
        }
    }
}
