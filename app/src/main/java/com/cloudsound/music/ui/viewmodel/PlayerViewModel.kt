package com.cloudsound.music.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloudsound.music.data.MusicRepository
import com.cloudsound.music.data.Song
import com.cloudsound.music.playback.PlayerConnection
import com.cloudsound.music.playback.PlayerUiState
import com.cloudsound.music.playback.SleepMode
import com.cloudsound.music.playback.SleepTimerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 播放页 / 迷你播放器的状态与控制入口。 */
class PlayerViewModel(
    private val connection: PlayerConnection,
    private val repository: MusicRepository
) : ViewModel() {

    private val _sleepTimer = MutableStateFlow(SleepTimerState())
    val sleepTimer: StateFlow<SleepTimerState> = _sleepTimer.asStateFlow()

    /** 当前歌曲的替代封面（歌曲本身没有封面时取所属歌单的封面）。 */
    private val coverUri = MutableStateFlow<String?>(null)

    val state: StateFlow<PlayerUiState> = combine(connection.state, coverUri) { playerState, cover ->
        playerState.copy(coverUri = cover)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, connection.state.value)

    private var sleepJob: Job? = null

    init {
        connection.connect()
        connection.onSleepTimerFired = {
            sleepJob?.cancel()
            sleepJob = null
            _sleepTimer.value = SleepTimerState()
        }
        // 换歌时刷新替代封面
        viewModelScope.launch {
            connection.state
                .map { it.songId }
                .distinctUntilChanged()
                .collect { songId ->
                    coverUri.value = if (songId != null && songId > 0) {
                        repository.coverForSong(songId)
                    } else {
                        null
                    }
                }
        }
        // 播放到一定时间后把时长写回数据库，列表里就能显示真实时长。
        viewModelScope.launch {
            connection.state
                .map { it.songId to it.durationMs }
                .distinctUntilChanged()
                .collect { (songId, duration) ->
                    if (songId != null && songId > 0 && duration > 0) {
                        repository.updateDuration(songId, duration)
                    }
                }
        }
    }

    fun play(songs: List<Song>, startIndex: Int) = connection.playSongs(songs, startIndex)

    fun playSingle(song: Song) = connection.playSingle(song)

    fun togglePlayPause() = connection.togglePlayPause()

    fun next() = connection.next()

    fun previous() = connection.previous()

    fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

    fun toggleShuffle() = connection.toggleShuffle()

    fun cycleRepeat() = connection.cycleRepeat()

    fun clearError() = connection.clearError()

    // ---------------- 定时停止 ----------------

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        connection.setPauseAtEndOfMediaItems(false)
        val total = minutes * 60_000L
        _sleepTimer.value = SleepTimerState(SleepMode.MINUTES, total, minutes)
        sleepJob = viewModelScope.launch {
            var remaining = total
            while (remaining > 0) {
                delay(1_000)
                remaining = (remaining - 1_000).coerceAtLeast(0)
                _sleepTimer.update { it.copy(remainingMs = remaining) }
            }
            connection.pause()
            _sleepTimer.value = SleepTimerState()
        }
    }

    fun setSleepAfterCurrentTrack(enabled: Boolean) {
        sleepJob?.cancel()
        sleepJob = null
        connection.setPauseAtEndOfMediaItems(enabled)
        _sleepTimer.value = if (enabled) SleepTimerState(SleepMode.AFTER_TRACK) else SleepTimerState()
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        connection.setPauseAtEndOfMediaItems(false)
        _sleepTimer.value = SleepTimerState()
    }
}
