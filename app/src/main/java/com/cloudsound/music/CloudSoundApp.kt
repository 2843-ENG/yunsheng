package com.cloudsound.music

import android.app.Application
import android.content.Context
import com.cloudsound.music.data.CredentialsStore
import com.cloudsound.music.data.LibraryDatabase
import com.cloudsound.music.data.MusicRepository
import com.cloudsound.music.data.ServerRepository
import com.cloudsound.music.data.WebDavAuthInterceptor
import com.cloudsound.music.data.WebDavClient
import com.cloudsound.music.playback.AudioCacheManager
import com.cloudsound.music.playback.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class CloudSoundApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/**
 * 手动依赖注入容器：数据层、网络层、播放层全部在这里组装，
 * UI 只拿它提供的对象，不关心实现细节。
 */
class AppContainer(context: Context) {

    /** 仅用于把旧版本的单服务器配置迁移到新的多服务器表。 */
    private val legacyCredentials = CredentialsStore(context)

    private val database = LibraryDatabase.build(context)

    val serverRepository = ServerRepository(database, legacyCredentials)

    val repository = MusicRepository(database)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(WebDavAuthInterceptor { url -> serverRepository.credentialsFor(url) })
        .build()

    val webDavClient = WebDavClient(okHttpClient)

    val playerConnection = PlayerConnection(context)

    /** 播放缓存：设置、用量、淘汰都在这里，播放服务与界面共用同一份。 */
    val audioCache = AudioCacheManager(context)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // 启动时同步完成迁移与缓存预热，保证播放器请求随时能拿到账号。
        runBlocking {
            serverRepository.ensureMigrated()
            serverRepository.refresh()
        }
        // 保持内存中的服务器缓存与数据库同步。
        appScope.launch { serverRepository.servers.collect { } }
    }
}
