package com.cloudsound.music.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cloudsound.music.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RepeatMode { OFF, ALL, ONE }

/** 供 UI 直接渲染的播放状态，不暴露 Media3 类型。 */
data class PlayerUiState(
    val connected: Boolean = false,
    val songId: Long? = null,
    val title: String = "",
    val artist: String = "",
    val coverUri: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queueSize: Int = 0,
    val error: String? = null
) {
    val hasSong: Boolean get() = songId != null
}

/**
 * 播放能力的门面：连接后台 MediaSessionService，把 MediaController 的状态
 * 转换成 [PlayerUiState]，并对外提供简单的控制方法。
 */
class PlayerConnection(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var connecting = false
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var ticker: Job? = null

    /** 「播完当前这首」触发时由 Service 回调。 */
    var onSleepTimerFired: (() -> Unit)? = null

    init {
        PlaybackBridge.onSleepTimerFired = { onSleepTimerFired?.invoke() }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (player.isPlaying) startTicker() else stopTicker()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = error.errorCodeName + "：" + (error.message ?: "播放失败")) }
        }
    }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            connecting = false
            runCatching { future.get() }.onSuccess { mediaController ->
                controller = mediaController
                mediaController.addListener(listener)
                publish(mediaController)
                pendingAction?.invoke(mediaController)
                pendingAction = null
            }.onFailure { error ->
                _state.update { it.copy(error = "无法连接播放服务：${error.message}") }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        withController { controller ->
            val items = songs.map { it.toMediaItem() }
            controller.setMediaItems(items, startIndex.coerceIn(0, songs.lastIndex), 0L)
            controller.prepare()
            controller.play()
        }
    }

    fun playSingle(song: Song) = playSongs(listOf(song), 0)

    fun togglePlayPause() {
        withController { if (it.isPlaying) it.pause() else it.play() }
    }

    fun pause() {
        withController { it.pause() }
    }

    /** 开启后，当前歌曲播放结束会自动暂停（用于睡眠定时）。 */
    fun setPauseAtEndOfMediaItems(enabled: Boolean) {
        PlaybackBridge.setPauseAtEnd(enabled)
    }

    fun next() = withController { it.seekToNextMediaItem() }

    fun previous() = withController {
        if (it.currentPosition > 3_000) it.seekTo(0) else it.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0L)) }

    fun toggleShuffle() = withController {
        it.shuffleModeEnabled = !it.shuffleModeEnabled
    }

    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    private fun withController(action: (MediaController) -> Unit) {
        val current = controller
        if (current != null) action(current) else {
            pendingAction = action
            connect()
        }
    }

    private fun publish(player: Player) {
        val duration = player.duration
        _state.value = PlayerUiState(
            connected = true,
            songId = player.currentMediaItem?.mediaId?.toLongOrNull(),
            title = player.mediaMetadata.title?.toString().orEmpty(),
            artist = player.mediaMetadata.artist?.toString().orEmpty(),
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = if (duration != C.TIME_UNSET && duration > 0) duration else 0L,
            hasNext = player.hasNextMediaItem(),
            hasPrevious = player.hasPreviousMediaItem(),
            shuffle = player.shuffleModeEnabled,
            repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            },
            queueSize = player.mediaItemCount
        )
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                val player = controller ?: break
                val position = runCatching { player.currentPosition }.getOrNull()
                val duration = runCatching { player.duration }.getOrNull()
                if (position != null) {
                    _state.update {
                        it.copy(
                            positionMs = position.coerceAtLeast(0L),
                            durationMs = duration?.takeIf { d -> d != C.TIME_UNSET && d > 0 } ?: it.durationMs
                        )
                    }
                }
                delay(500)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }
}

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(url)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist ?: "未知艺术家")
            .setAlbumTitle(folder.trimEnd('/').substringAfterLast('/'))
            .build()
    )
    .build()
