package com.cloudsound.music.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cloudsound.music.data.MusicRepository
import com.cloudsound.music.ui.state.PlaylistDetailUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlaylistDetailViewModel(
    private val repository: MusicRepository,
    private val playlistId: Long
) : ViewModel() {

    val state: StateFlow<PlaylistDetailUiState> = combine(
        repository.playlist(playlistId),
        repository.playlistSongs(playlistId)
    ) { playlist, songs ->
        PlaylistDetailUiState(
            playlistId = playlistId,
            name = playlist?.name.orEmpty(),
            colorIndex = playlist?.colorIndex ?: 0,
            coverUri = playlist?.coverUri,
            songs = songs,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaylistDetailUiState(playlistId = playlistId))

    fun updateCover(coverUri: String?) {
        viewModelScope.launch { repository.updatePlaylistCover(playlistId, coverUri) }
    }

    fun removeSong(songId: Long) {
        viewModelScope.launch { repository.removeFromPlaylist(playlistId, songId) }
    }

    fun rename(name: String) {
        viewModelScope.launch { repository.renamePlaylist(playlistId, name) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            onDeleted()
        }
    }
}

/** 极简 ViewModel 工厂，避免为每个 ViewModel 写一个 Factory 类。 */
class SimpleFactory(private val create: () -> ViewModel) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
}
