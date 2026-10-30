package com.cloudsound.music.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** 缓存上限的可选项。 */
object CacheLimits {

    private const val MB = 1024L * 1024L
    private const val GB = 1024L * MB

    /** UI 里按顺序展示的上限档位。 */
    val options: List<Long> = listOf(256 * MB, 512 * MB, 1 * GB, 2 * GB, 4 * GB)

    val defaultMaxBytes: Long = 1 * GB

    /**
     * SimpleCache 的硬上限。
     *
     * 之所以把淘汰器的上限固定在最大档位、再由 [AudioCacheManager] 自己按用户设定收紧：
     * `LeastRecentlyUsedCacheEvictor` 的 maxBytes 是 final 的，用户调小上限时无法改动它。
     * 于是让淘汰器只负责"绝不超过最大档位"这条兜底，真正的上限由每首歌结束后跑一次
     * 的 LRU 清理来落实——误差最多一首歌的大小（几 MB），换来的是改设置即时生效、
     * 且不需要重建播放器。
     */
    val hardCapBytes: Long = options.last()
}

/** 缓存设置与用量，直接给界面渲染。 */
data class CacheState(
    val enabled: Boolean = true,
    val maxBytes: Long = CacheLimits.defaultMaxBytes,
    val usedBytes: Long = 0L
) {
    val usageRatio: Float
        get() = if (maxBytes <= 0L) 0f else (usedBytes.toFloat() / maxBytes).coerceIn(0f, 1f)
}

/**
 * 播放缓存：播放过的音频会自动落到本机，断网时由 CacheDataSource 直接读缓存续播。
 *
 * 全 App 只有这一个 [SimpleCache] 实例（同一目录不能被两个 SimpleCache 同时打开），
 * 由 [PlaybackService] 在启动时通过 [acquireCache] 取用。
 */
@androidx.annotation.OptIn(UnstableApi::class)
class AudioCacheManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(
        // 缓存维护是"锦上添花"的后台活：任何意外都只能吞掉，
        // 绝不能顺着协程抛到主线程把正在放歌的 App 带崩。
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    private val lock = Any()

    private var cache: SimpleCache? = null
    private var trimJob: Job? = null

    private val _state = MutableStateFlow(
        CacheState(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            maxBytes = prefs.getLong(KEY_MAX_BYTES, CacheLimits.defaultMaxBytes)
                .coerceIn(CacheLimits.options.first(), CacheLimits.hardCapBytes)
        )
    )
    val state: StateFlow<CacheState> = _state.asStateFlow()

    /** 播放服务每准备一首歌都会问一次：关掉自动缓存后，下一首起直接走网络。 */
    val isEnabled: Boolean get() = _state.value.enabled

    // ---------------- 缓存实例 ----------------

    fun acquireCache(): SimpleCache = synchronized(lock) {
        cache ?: openCache().also { opened ->
            cache = opened
            // 上次退出时可能留下超出新上限的旧数据，开机先收一遍。
            scheduleTrim()
        }
    }

    private fun openCache(): SimpleCache {
        val dir = cacheDir()
        return runCatching { createCache(dir) }.getOrElse {
            // 索引损坏（比如进程在写缓存时被杀）会让播放服务直接起不来：
            // 清掉目录重开一次，宁可丢缓存也不能丢播放。
            runCatching { SimpleCache.delete(dir, StandaloneDatabaseProvider(appContext)) }
            createCache(dir)
        }
    }

    private fun createCache(dir: File): SimpleCache = SimpleCache(
        dir,
        LeastRecentlyUsedCacheEvictor(CacheLimits.hardCapBytes),
        StandaloneDatabaseProvider(appContext)
    )

    // ---------------- 设置 ----------------

    fun setEnabled(enabled: Boolean) {
        if (_state.value.enabled == enabled) return
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.update { it.copy(enabled = enabled) }
    }

    fun setMaxBytes(bytes: Long) {
        val value = bytes.coerceIn(CacheLimits.options.first(), CacheLimits.hardCapBytes)
        if (_state.value.maxBytes == value) return
        prefs.edit().putLong(KEY_MAX_BYTES, value).apply()
        _state.update { it.copy(maxBytes = value) }
        scheduleTrim()
    }

    // ---------------- 用量 ----------------

    /** 刷新已用空间；界面出现或用户展开缓存卡片时调用。 */
    fun refreshUsage() {
        scope.launch {
            val used = runCatching { currentUsage() }.getOrDefault(0L)
            _state.update { it.copy(usedBytes = used) }
        }
    }

    /** 清空缓存。正在播放的那首会跳过，否则会把它从磁盘上删掉。 */
    fun clear() {
        scope.launch {
            val opened = cache
            val keep = PlaybackBridge.currentCacheKey
            if (opened != null) {
                runCatching { opened.keys.toList() }
                    .getOrDefault(emptyList())
                    .forEach { key ->
                        if (keep == null || key != keep) {
                            runCatching { opened.removeResource(key) }
                        }
                    }
            } else {
                runCatching { SimpleCache.delete(cacheDir(), StandaloneDatabaseProvider(appContext)) }
            }
            val used = runCatching { currentUsage() }.getOrDefault(0L)
            _state.update { it.copy(usedBytes = used) }
        }
    }

    // ---------------- 淘汰 ----------------

    /** 在后台把缓存收到用户设定的上限以内。换歌、改上限、服务启动时各跑一次。 */
    fun scheduleTrim() {
        trimJob?.cancel()
        trimJob = scope.launch {
            val opened = cache ?: return@launch
            val maxBytes = _state.value.maxBytes
            val keep = PlaybackBridge.currentCacheKey
            runCatching { trimTo(opened, maxBytes, keep) }
            val used = runCatching { currentUsage() }.getOrDefault(0L)
            _state.update { it.copy(usedBytes = used) }
        }
    }

    private fun trimTo(cache: SimpleCache, maxBytes: Long, keepKey: String?) {
        val keys = cache.keys
        if (keys.isEmpty()) return

        // 每首（每个 key）的总大小 + 最近一次访问时间
        val entries = ArrayList<Entry>(keys.size)
        var total = 0L
        for (key in keys) {
            var bytes = 0L
            var lastTouch = 0L
            for (span in cache.getCachedSpans(key)) {
                if (!span.isCached || span.length <= 0L) continue
                bytes += span.length
                if (span.lastTouchTimestamp > lastTouch) lastTouch = span.lastTouchTimestamp
            }
            if (bytes <= 0L) continue
            total += bytes
            entries.add(Entry(key, bytes, lastTouch))
        }
        if (total <= maxBytes) return

        entries.sortBy { it.lastTouch }
        for (entry in entries) {
            if (total <= maxBytes) break
            if (entry.key == keepKey) continue
            runCatching { cache.removeResource(entry.key) }
            total -= entry.bytes
        }
    }

    private data class Entry(val key: String, val bytes: Long, val lastTouch: Long)

    // ---------------- 目录 ----------------

    private fun currentUsage(): Long {
        val opened = cache
        val space = if (opened != null) runCatching { opened.cacheSpace }.getOrDefault(0L) else 0L
        // 服务没起来时 cacheSpace 拿不到，退化成直接量目录大小。
        return if (space > 0L) space else dirSize()
    }

    private fun dirSize(): Long {
        val dir = cacheDir()
        if (!dir.isDirectory) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun cacheDir(): File = File(appContext.cacheDir, DIR_NAME)

    private companion object {
        const val PREFS_NAME = "audio_cache"
        const val KEY_ENABLED = "enabled"
        const val KEY_MAX_BYTES = "max_bytes"
        const val DIR_NAME = "audio_cache"
    }
}
