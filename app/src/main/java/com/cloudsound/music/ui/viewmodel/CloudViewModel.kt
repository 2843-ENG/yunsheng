package com.cloudsound.music.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloudsound.music.data.DavEntry
import com.cloudsound.music.data.MusicRepository
import com.cloudsound.music.data.ServerEntity
import com.cloudsound.music.data.ServerRepository
import com.cloudsound.music.data.WebDavClient
import com.cloudsound.music.data.WebDavConfig
import com.cloudsound.music.data.WebDavException
import com.cloudsound.music.playback.AudioCacheManager
import com.cloudsound.music.playback.CacheState
import com.cloudsound.music.ui.state.CloudUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 云音乐库页面的业务逻辑：多服务器管理、目录浏览、多选、批量导入。
 * 不包含任何 UI 代码。
 */
class CloudViewModel(
    private val client: WebDavClient,
    private val repository: MusicRepository,
    private val serverRepository: ServerRepository,
    private val audioCache: AudioCacheManager
) : ViewModel() {

    private val _state = MutableStateFlow(CloudUiState())
    val state: StateFlow<CloudUiState> = _state.asStateFlow()

    /** 离线缓存的设置与用量，直接来自缓存管理器（全局唯一）。 */
    val cacheState: StateFlow<CacheState> = audioCache.state

    private val history = mutableListOf<String>()
    private var importJob: Job? = null

    init {
        viewModelScope.launch {
            serverRepository.servers.collect { list ->
                _state.update { current ->
                    current.copy(
                        servers = list,
                        activeServer = list.firstOrNull { it.id == current.activeServer?.id }
                            ?: current.activeServer
                    )
                }
            }
        }
        viewModelScope.launch {
            val list = serverRepository.listAll()
            val active = serverRepository.activeServerNow() ?: list.firstOrNull()
            if (active != null) {
                openSession(active)
            } else {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    // ---------------- 服务器管理 ----------------

    fun addServer(name: String, rawUrl: String, username: String, password: String) {
        val cfg = try {
            WebDavConfig(WebDavClient.normalizeServer(rawUrl), username.trim(), password)
        } catch (e: WebDavException) {
            _state.update { it.copy(error = e.message, testSucceeded = false, testResult = e.message) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, testResult = null) }
            try {
                val serverName = client.testConnection(cfg)
                val id = serverRepository.add(name, cfg.serverUrl, cfg.username, cfg.password)
                serverRepository.setActive(id)
                val server = serverRepository.listAll().first { it.id == id }
                openSession(server)
                _state.update {
                    it.copy(testSucceeded = true, testResult = "已连接：$serverName", error = null)
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "连接失败",
                        testSucceeded = false,
                        testResult = e.message ?: "连接失败"
                    )
                }
            }
        }
    }

    fun updateServer(
        id: Long,
        name: String,
        rawUrl: String,
        username: String,
        password: String
    ) {
        val cfg = try {
            WebDavConfig(WebDavClient.normalizeServer(rawUrl), username.trim(), password)
        } catch (e: WebDavException) {
            _state.update { it.copy(testSucceeded = false, testResult = e.message) }
            return
        }
        val existing = _state.value.servers.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, testResult = null) }
            try {
                client.testConnection(cfg)
                val updated = existing.copy(
                    name = name.trim().ifBlank { ServerRepository.labelFor(cfg.serverUrl) },
                    url = cfg.serverUrl,
                    username = cfg.username,
                    password = cfg.password
                )
                serverRepository.update(updated)
                if (existing.isActive) openSession(updated)
                _state.update { it.copy(testSucceeded = true, testResult = "已保存", isLoading = false) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "保存失败",
                        testSucceeded = false,
                        testResult = e.message ?: "保存失败"
                    )
                }
            }
        }
    }

    fun selectServer(id: Long) {
        if (id == _state.value.activeServer?.id) return
        viewModelScope.launch {
            val server = serverRepository.listAll().firstOrNull { it.id == id } ?: return@launch
            serverRepository.setActive(id)
            openSession(server)
        }
    }

    fun deleteServer(id: Long) {
        viewModelScope.launch {
            val wasActive = _state.value.activeServer?.id == id
            serverRepository.delete(id)
            val remaining = serverRepository.listAll()
            if (remaining.isEmpty()) {
                client.activeConfig = null
                _state.value = CloudUiState(servers = emptyList(), isLoading = false)
            } else if (wasActive) {
                val next = remaining.firstOrNull { it.isActive } ?: remaining.first()
                serverRepository.setActive(next.id)
                openSession(next)
            } else {
                _state.update { it.copy(servers = remaining) }
            }
        }
    }

    fun testConnection(rawUrl: String, username: String, password: String) {
        val cfg = try {
            WebDavConfig(WebDavClient.normalizeServer(rawUrl), username.trim(), password)
        } catch (e: WebDavException) {
            _state.update { it.copy(testSucceeded = false, testResult = e.message) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(testing = true, testResult = null) }
            try {
                val name = client.testConnection(cfg)
                _state.update { it.copy(testing = false, testSucceeded = true, testResult = "连接成功：$name") }
            } catch (e: Exception) {
                _state.update {
                    it.copy(testing = false, testSucceeded = false, testResult = e.message ?: "连接失败")
                }
            }
        }
    }

    private suspend fun openSession(server: ServerEntity) {
        client.activeConfig = serverRepository.configOf(server)
        history.clear()
        val basePath = WebDavClient.basePath(server.url)
        _state.update {
            it.copy(
                activeServer = server,
                currentPath = basePath,
                currentTitle = folderTitle(basePath),
                error = null,
                selection = emptySet(),
                selectionMode = false,
                testResult = null
            )
        }
        load(basePath)
    }

    // ---------------- 目录浏览 ----------------

    fun refresh() {
        viewModelScope.launch { load(_state.value.currentPath) }
    }

    fun enterFolder(entry: DavEntry) {
        if (!entry.isDirectory) return
        history.add(_state.value.currentPath)
        viewModelScope.launch { load(entry.path) }
    }

    fun goUp() {
        val server = _state.value.activeServer ?: return
        val base = WebDavClient.basePath(server.url)
        val current = _state.value.currentPath
        if (normalize(current) == normalize(base)) return
        val target = history.removeLastOrNull() ?: parentOf(current)
        viewModelScope.launch { load(if (normalize(target) == normalize(current)) base else target) }
    }

    private suspend fun load(path: String) {
        val server = _state.value.activeServer ?: return
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            val entries = client.list(WebDavClient.dirUrl(server.url, path), auth = serverRepository.configOf(server))
            val base = WebDavClient.basePath(server.url)
            _state.update {
                it.copy(
                    entries = entries,
                    currentPath = path,
                    currentTitle = folderTitle(path),
                    isLoading = false,
                    canGoUp = normalize(path) != normalize(base),
                    selection = emptySet(),
                    selectionMode = false
                )
            }
        } catch (e: WebDavException) {
            _state.update { it.copy(isLoading = false, error = e.message) }
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = e.message ?: "加载失败") }
        }
    }

    // ---------------- 选择 ----------------

    fun enterSelectionMode() {
        _state.update { it.copy(selectionMode = true) }
    }

    fun exitSelection() {
        _state.update { it.copy(selectionMode = false, selection = emptySet()) }
    }

    fun toggleSelection(entry: DavEntry) {
        if (entry.isDirectory) return
        _state.update {
            val selected = if (entry.url in it.selection) it.selection - entry.url else it.selection + entry.url
            it.copy(selection = selected, selectionMode = true)
        }
    }

    fun selectAll() {
        _state.update { it.copy(selection = it.audioFiles.map { file -> file.url }.toSet(), selectionMode = true) }
    }

    // ---------------- 导入 ----------------

    fun importFiles(entries: List<DavEntry>, playlistId: Long?) {
        val files = entries.filter { it.isAudio }
        if (files.isEmpty()) {
            _state.update { it.copy(message = "没有可导入的音乐文件") }
            return
        }
        importJob = viewModelScope.launch { performImport(files, playlistId) }
    }

    fun importFolder(entry: DavEntry, playlistId: Long?) {
        if (!entry.isDirectory) return
        importJob = viewModelScope.launch {
            _state.update { it.copy(isImporting = true, importProgress = "正在扫描「${entry.name}」…") }
            try {
                val files = client.scanAudio(entry.url) { found ->
                    _state.update { s -> s.copy(importProgress = "已找到 $found 首，继续扫描…") }
                }
                if (files.isEmpty()) {
                    _state.update { it.copy(isImporting = false, importProgress = "", message = "该文件夹中没有音乐文件") }
                    return@launch
                }
                _state.update { it.copy(importProgress = "正在导入 ${files.size} 首…") }
                val result = repository.importEntries(files, playlistId, currentServerId())
                _state.update {
                    it.copy(
                        isImporting = false,
                        importProgress = "",
                        message = result.summary,
                        selection = emptySet(),
                        selectionMode = false
                    )
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(isImporting = false, importProgress = "") }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isImporting = false, importProgress = "", message = "导入失败：${e.message}") }
            }
        }
    }

    fun createPlaylistAndImport(name: String, entries: List<DavEntry>? = null, folder: DavEntry? = null) {
        importJob = viewModelScope.launch {
            val playlistId = repository.createPlaylist(name)
            when {
                folder != null -> scanAndImport(folder, playlistId)
                entries != null -> performImport(entries.filter { it.isAudio }, playlistId)
                else -> _state.update { it.copy(message = "已创建歌单「${name.trim()}」") }
            }
        }
    }

    private suspend fun performImport(files: List<DavEntry>, playlistId: Long?) {
        _state.update { it.copy(isImporting = true, importProgress = "正在导入 ${files.size} 首…") }
        try {
            val result = repository.importEntries(files, playlistId, currentServerId())
            _state.update {
                it.copy(
                    isImporting = false,
                    importProgress = "",
                    message = result.summary,
                    selection = emptySet(),
                    selectionMode = false
                )
            }
        } catch (e: CancellationException) {
            _state.update { it.copy(isImporting = false, importProgress = "") }
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isImporting = false, importProgress = "", message = "导入失败：${e.message}") }
        }
    }

    private suspend fun scanAndImport(entry: DavEntry, playlistId: Long?) {
        _state.update { it.copy(isImporting = true, importProgress = "正在扫描「${entry.name}」…") }
        try {
            val files = client.scanAudio(entry.url) { found ->
                _state.update { s -> s.copy(importProgress = "已找到 $found 首，继续扫描…") }
            }
            if (files.isEmpty()) {
                _state.update { it.copy(isImporting = false, importProgress = "", message = "该文件夹中没有音乐文件") }
                return
            }
            _state.update { it.copy(importProgress = "正在导入 ${files.size} 首…") }
            val result = repository.importEntries(files, playlistId, currentServerId())
            _state.update { it.copy(isImporting = false, importProgress = "", message = result.summary) }
        } catch (e: CancellationException) {
            _state.update { it.copy(isImporting = false, importProgress = "") }
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isImporting = false, importProgress = "", message = "导入失败：${e.message}") }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
        importJob = null
        _state.update { it.copy(isImporting = false, importProgress = "") }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    // ---------------- 离线缓存 ----------------

    fun setCacheEnabled(enabled: Boolean) = audioCache.setEnabled(enabled)

    fun setCacheMaxBytes(bytes: Long) = audioCache.setMaxBytes(bytes)

    fun clearCache() = audioCache.clear()

    fun refreshCacheUsage() = audioCache.refreshUsage()

    private fun currentServerId(): Long = _state.value.activeServer?.id ?: 0L

    private fun folderTitle(path: String): String {
        val name = path.trimEnd('/').substringAfterLast('/')
        return name.ifBlank { "云音乐库" }
    }

    private fun normalize(path: String): String = path.trimEnd('/').ifEmpty { "/" }

    private fun parentOf(path: String): String {
        val trimmed = path.trimEnd('/')
        val index = trimmed.lastIndexOf('/')
        return if (index <= 0) "/" else trimmed.substring(0, index + 1)
    }
}
