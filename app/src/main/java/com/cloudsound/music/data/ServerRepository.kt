package com.cloudsound.music.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 多台 WebDAV 服务器的管理：增删改、切换当前服务器，
 * 以及按请求 URL 自动匹配对应服务器的账号（供播放器流式请求使用）。
 */
class ServerRepository(
    private val db: LibraryDatabase,
    private val legacyCredentials: CredentialsStore
) {

    private val dao = db.serverDao()

    @Volatile
    private var cache: List<ServerEntity> = emptyList()

    val servers: Flow<List<ServerEntity>> = dao.observeAll().onEach { cache = it }

    val activeServer: Flow<ServerEntity?> = dao.observeAll().map { list -> list.firstOrNull { it.isActive } }

    suspend fun refresh() {
        cache = dao.all()
    }

    suspend fun listAll(): List<ServerEntity> = dao.all()

    suspend fun activeServerNow(): ServerEntity? = dao.active()

    /** 首次升级时把旧的单服务器配置迁移进来。 */
    suspend fun ensureMigrated() {
        if (dao.count() > 0) return
        val old = legacyCredentials.load() ?: return
        val url = runCatching { WebDavClient.normalizeServer(old.serverUrl) }.getOrNull() ?: return
        dao.insert(
            ServerEntity(
                name = labelFor(url),
                url = url,
                username = old.username,
                password = old.password,
                isActive = true
            )
        )
        legacyCredentials.clear()
        cache = dao.all()
    }

    suspend fun add(name: String, url: String, username: String, password: String): Long {
        val normalized = WebDavClient.normalizeServer(url)
        val isFirst = dao.count() == 0
        val id = dao.insert(
            ServerEntity(
                name = name.trim().ifBlank { labelFor(normalized) },
                url = normalized,
                username = username.trim(),
                password = password,
                isActive = isFirst
            )
        )
        cache = dao.all()
        return id
    }

    suspend fun update(server: ServerEntity) {
        dao.update(server)
        cache = dao.all()
    }

    suspend fun delete(id: Long) {
        db.withTransaction {
            dao.delete(id)
            val remaining = dao.all()
            if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
                dao.markActive(remaining.first().id)
            }
        }
        cache = dao.all()
    }

    suspend fun setActive(id: Long) {
        db.withTransaction {
            dao.clearActive()
            dao.markActive(id)
        }
        cache = dao.all()
    }

    /**
     * 根据请求 URL 找到最匹配的服务器账号：
     * 先按 host + 路径前缀筛选，再取路径最长的那台。
     */
    fun credentialsFor(url: HttpUrl): WebDavConfig? {
        val hostMatches = cache.filter { hostOf(it.url).equals(url.host, ignoreCase = true) }
        if (hostMatches.isEmpty()) return null
        val pathMatches = hostMatches.filter { url.encodedPath.startsWith(basePathOf(it.url)) }
        val best = pathMatches.maxByOrNull { basePathOf(it.url).length } ?: hostMatches.first()
        return WebDavConfig(best.url, best.username, best.password)
    }

    fun configOf(server: ServerEntity): WebDavConfig =
        WebDavConfig(server.url, server.username, server.password)

    companion object {
        fun basePathOf(rawUrl: String): String = runCatching {
            val path = rawUrl.toHttpUrl().encodedPath
            if (path.isEmpty()) "/" else path
        }.getOrDefault("/")

        fun hostOf(rawUrl: String): String = runCatching { rawUrl.toHttpUrl().host }.getOrDefault("")

        /** 用域名作为服务器默认名称，例如 dav.jianguoyun.com。 */
        fun labelFor(rawUrl: String): String {
            val host = hostOf(rawUrl)
            if (host.isBlank()) return "WebDAV"
            val path = basePathOf(rawUrl).trim('/').substringAfterLast('/')
            return if (path.isBlank()) host else "$host/$path"
        }
    }
}
