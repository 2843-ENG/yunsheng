package com.cloudsound.music.data

import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** 根据请求地址找到对应服务器的账号，用于播放器的流式请求认证。 */
fun interface CredentialsProvider {
    fun credentialsFor(url: HttpUrl): WebDavConfig?
}

/** 为 WebDAV / 音频流请求自动补上对应服务器的 Basic 认证头。 */
class WebDavAuthInterceptor(private val provider: CredentialsProvider) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header("Authorization") != null) {
            return chain.proceed(request)
        }
        val config = provider.credentialsFor(request.url) ?: return chain.proceed(request)
        val builder = request.newBuilder().header("User-Agent", "CloudSound/1.0 (Android)")
        if (!config.isAnonymous) {
            builder.header("Authorization", Credentials.basic(config.username, config.password))
        }
        return chain.proceed(builder.build())
    }
}

/**
 * 极简 WebDAV 客户端：只实现本应用需要的 PROPFIND 列目录。
 * 所有方法都在 IO 线程执行，失败时抛出 [WebDavException]（消息可直接展示给用户）。
 */
class WebDavClient(private val client: OkHttpClient) {

    /** 当前生效的连接配置（用于给 PROPFIND 请求加认证头）。 */
    @Volatile
    var activeConfig: WebDavConfig? = null

    suspend fun list(
        url: String,
        depth: Int = 1,
        auth: WebDavConfig? = activeConfig
    ): List<DavEntry> = withContext(Dispatchers.IO) {
        val requestUrl = url.toHttpUrlOrNull()
            ?: throw WebDavException("服务器地址格式不正确")
        val builder = Request.Builder()
            .url(requestUrl)
            .method("PROPFIND", PROPFIND_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .header("Depth", depth.toString())
            .header("User-Agent", "CloudSound/1.0 (Android)")
        if (auth != null && !auth.isAnonymous) {
            builder.header("Authorization", Credentials.basic(auth.username, auth.password))
        }
        val request = builder.build()

        val response = try {
            client.newCall(request).execute()
        } catch (e: Exception) {
            throw WebDavException("无法连接服务器：${e.message ?: "网络异常"}", e)
        }

        response.use { resp ->
            if (resp.code == 401 || resp.code == 403) {
                throw WebDavException("认证失败（${resp.code}），请检查用户名和密码")
            }
            if (resp.code == 404) {
                throw WebDavException("路径不存在（404），请检查服务器地址")
            }
            if (!resp.isSuccessful) {
                throw WebDavException("服务器返回 HTTP ${resp.code}")
            }
            val xml = resp.body?.string().orEmpty()
            if (xml.isBlank()) return@withContext emptyList()

            val selfPath = Uri.decode(requestUrl.encodedPath).normalizePath()
            parseMultiStatus(xml).mapNotNull { raw ->
                raw.toEntry(requestUrl, selfPath, includeSelf = depth == 0)
            }.sortedWith(compareByDescending<DavEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    /** 测试连接，返回服务器根目录名称。 */
    suspend fun testConnection(config: WebDavConfig): String {
        val entries = list(normalizeServer(config.serverUrl), depth = 0, auth = config)
        return entries.firstOrNull()?.name?.takeIf { it.isNotBlank() && it != "/" } ?: "连接成功"
    }

    /**
     * 递归扫描文件夹内所有音频文件。
     * 为避免误操作超大目录，限制最多 800 个目录 / 8000 个文件。
     */
    suspend fun scanAudio(
        dirUrl: String,
        onProgress: (found: Int) -> Unit = {}
    ): List<DavEntry> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, DavEntry>()
        val queue = ArrayDeque<String>()
        queue.add(dirUrl)
        var visitedDirs = 0

        while (queue.isNotEmpty() && visitedDirs < MAX_DIRS && result.size < MAX_FILES) {
            val current = queue.removeFirst()
            visitedDirs++
            val entries = try {
                list(current, depth = 1)
            } catch (e: WebDavException) {
                if (visitedDirs == 1) throw e else continue
            }
            for (entry in entries) {
                when {
                    entry.isDirectory -> queue.add(entry.url.ensureDir())
                    entry.isAudio -> result[entry.url] = entry
                }
            }
            onProgress(result.size)
        }
        result.values.toList()
    }

    private fun RawEntry.toEntry(requestUrl: HttpUrl, selfPath: String, includeSelf: Boolean): DavEntry? {
        val rawHref = href?.trim().orEmpty()
        if (rawHref.isEmpty()) return null
        val resolved = try {
            requestUrl.resolve(rawHref)
        } catch (e: Exception) {
            null
        } ?: return null

        val decodedPath = Uri.decode(resolved.encodedPath)
        val isDir = isDirectory || resolved.encodedPath.endsWith("/")
        if (!includeSelf && decodedPath.normalizePath() == selfPath) return null

        val name = displayName?.takeIf { it.isNotBlank() }
            ?: decodedPath.trimEnd('/').substringAfterLast('/').ifBlank { "/" }

        val url = resolved.toString().let { if (isDir && !it.endsWith("/")) "$it/" else it }

        return DavEntry(
            name = name,
            url = url,
            path = if (isDir) decodedPath.ensurePathDir() else decodedPath,
            isDirectory = isDir,
            sizeBytes = size,
            lastModified = lastModified,
            mimeType = mimeType,
            isAudio = !isDir && AudioFormats.isAudio(name)
        )
    }

    private class RawEntry {
        var href: String? = null
        var displayName: String? = null
        var isDirectory = false
        var size: Long = -1L
        var lastModified: Long = 0L
        var mimeType: String? = null
    }

    private fun parseMultiStatus(xml: String): List<RawEntry> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        val result = mutableListOf<RawEntry>()
        var current: RawEntry? = null
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG || event == XmlPullParser.END_TAG) {
                val local = parser.name.substringAfter(':').lowercase()
                if (event == XmlPullParser.START_TAG && local == "response") {
                    current = RawEntry()
                } else if (current != null) {
                    if (event == XmlPullParser.START_TAG) {
                        when (local) {
                            "href" -> if (current.href == null) current.href = readText(parser)
                            "displayname" -> current.displayName = readText(parser)
                            "collection" -> current.isDirectory = true
                            "getcontentlength" -> current.size = readText(parser).toLongOrNull() ?: -1L
                            "getlastmodified" -> current.lastModified = parseDate(readText(parser))
                            "getcontenttype" -> current.mimeType = readText(parser)
                        }
                    } else if (local == "response") {
                        result.add(current)
                        current = null
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun readText(parser: XmlPullParser): String =
        runCatching { parser.nextText() }.getOrDefault("").trim()

    private fun parseDate(value: String): Long = runCatching {
        ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    }.getOrDefault(0L)

    companion object {
        private const val MAX_DIRS = 800
        private const val MAX_FILES = 8000

        private val PROPFIND_BODY = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:displayname/>
                <d:resourcetype/>
                <d:getcontentlength/>
                <d:getlastmodified/>
                <d:getcontenttype/>
              </d:prop>
            </d:propfind>
        """.trimIndent()

        /** 补全协议并保证以 "/" 结尾。 */
        fun normalizeServer(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) throw WebDavException("请填写服务器地址")
            val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val parsed = withScheme.toHttpUrlOrNull() ?: throw WebDavException("服务器地址格式不正确")
            return parsed.toString().let { if (it.endsWith("/")) it else "$it/" }
        }

        /** 服务器地址对应的目录路径，例如 https://host/dav/ -> /dav/ */
        fun basePath(serverUrl: String): String = runCatching {
            Uri.decode(normalizeServer(serverUrl).toHttpUrl().encodedPath).ensurePathDir()
        }.getOrDefault("/")

        /** 由解码后的路径拼出目录 URL。 */
        fun dirUrl(serverUrl: String, path: String): String {
            val base = normalizeServer(serverUrl).toHttpUrl()
            val segments = path.split('/').filter { it.isNotEmpty() }
            val encodedPath = if (segments.isEmpty()) {
                "/"
            } else {
                "/" + segments.joinToString("/") { Uri.encode(it) } + "/"
            }
            return base.newBuilder()
                .encodedPath(encodedPath)
                .query(null)
                .fragment(null)
                .build()
                .toString()
        }
    }
}

private fun String.ensureDir(): String = if (endsWith("/")) this else "$this/"
private fun String.ensurePathDir(): String = if (endsWith("/")) this else "$this/"
private fun String.normalizePath(): String = trimEnd('/').ifEmpty { "/" }
