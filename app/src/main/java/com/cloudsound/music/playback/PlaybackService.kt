package com.cloudsound.music.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.cloudsound.music.CloudSoundApp
import com.cloudsound.music.MainActivity

/**
 * 后台播放服务：持有 ExoPlayer 与 MediaSession，
 * 通过 OkHttp 数据源直接流式播放 WebDAV 上的文件。
 *
 * 播放时数据会同时写进 [AudioCacheManager] 管理的磁盘缓存，上限与开关都由它决定。
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var audioCache: AudioCacheManager

    override fun onCreate() {
        super.onCreate()
        val container = (application as CloudSoundApp).container
        audioCache = container.audioCache

        val httpDataSourceFactory = OkHttpDataSource.Factory(container.okHttpClient)
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(audioCache.acquireCache())
            .setUpstreamDataSourceFactory(httpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        // 每次准备一首歌时才决定走不走缓存：
        // 这样关掉「自动缓存」后下一首就直接联网，不必重建播放器、也不会打断当前这首。
        val dataSourceFactory = DataSource.Factory {
            if (audioCache.isEnabled) {
                cacheDataSourceFactory.createDataSource()
            } else {
                httpDataSourceFactory.createDataSource()
            }
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()

        PlaybackBridge.attach(player)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // 主线程：先把当前 key 记下来，再让缓存在后台收空间。
                PlaybackBridge.updateCurrentKey(mediaItem)
                // 一首歌播完/切歌时收一次空间：缓存上限改了之后，最迟下一首就落到实处。
                audioCache.scheduleTrim()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying || !PlaybackBridge.pauseAtEndOfMediaItems) return
                val duration = player.duration
                val position = player.currentPosition
                if (duration > 0 && position >= duration - 1200) {
                    // 「播完当前这首」触发：清除标记并通知界面复位定时状态。
                    PlaybackBridge.setPauseAtEnd(false)
                    PlaybackBridge.notifySleepTimerFired()
                }
            }
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.isPlaying) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        PlaybackBridge.detach()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
