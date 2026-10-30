package com.cloudsound.music.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * 播放器与界面之间的轻量桥接：用于「播完当前这首自动暂停」。
 * 只在同进程内使用，Service 销毁时会解除引用。
 */
@androidx.annotation.OptIn(UnstableApi::class)
object PlaybackBridge {

    @Volatile
    private var player: ExoPlayer? = null

    @Volatile
    var pauseAtEndOfMediaItems: Boolean = false
        private set

    /** 定时器触发（播完当前这首）时的回调，由 PlayerConnection 挂载。 */
    @Volatile
    var onSleepTimerFired: (() -> Unit)? = null

    /**
     * 当前播放项的缓存 key（等于媒体 URI）。
     * 清理缓存时用它保护正在播放的那首，避免把文件从磁盘上删掉。
     *
     * 只由播放服务在主线程写入：ExoPlayer 的 getter 必须在创建它的线程上调用，
     * 后台线程直接读 player 会抛 "Player is accessed on the wrong thread"。
     */
    @Volatile
    var currentCacheKey: String? = null
        private set

    /** 换歌时由 [PlaybackService] 在主线程更新。 */
    fun updateCurrentKey(mediaItem: MediaItem?) {
        currentCacheKey = mediaItem?.localConfiguration?.uri?.toString()
    }

    fun attach(exoPlayer: ExoPlayer) {
        player = exoPlayer
        exoPlayer.setPauseAtEndOfMediaItems(pauseAtEndOfMediaItems)
        currentCacheKey = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
    }

    fun detach() {
        player = null
        currentCacheKey = null
        pauseAtEndOfMediaItems = false
    }

    fun setPauseAtEnd(enabled: Boolean) {
        pauseAtEndOfMediaItems = enabled
        player?.setPauseAtEndOfMediaItems(enabled)
    }

    fun notifySleepTimerFired() {
        onSleepTimerFired?.invoke()
    }
}
