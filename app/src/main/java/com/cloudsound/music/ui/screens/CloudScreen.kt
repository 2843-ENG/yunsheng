package com.cloudsound.music.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloudsound.music.data.DavEntry
import com.cloudsound.music.data.PlaylistWithCount
import com.cloudsound.music.data.ServerEntity
import com.cloudsound.music.playback.CacheLimits
import com.cloudsound.music.playback.CacheState
import com.cloudsound.music.ui.components.CoverArt
import com.cloudsound.music.ui.components.EmptyState
import com.cloudsound.music.ui.components.PillButton
import com.cloudsound.music.ui.components.PlaylistPickerDialog
import com.cloudsound.music.ui.components.formatBytes
import com.cloudsound.music.ui.state.CloudUiState
import com.cloudsound.music.ui.theme.Motion
import java.util.Locale

private sealed interface ImportRequest {
    data class Files(val entries: List<DavEntry>) : ImportRequest
    data class Folder(val entry: DavEntry) : ImportRequest
}

/**
 * 云音乐库：支持多台 WebDAV 服务器。未添加服务器时显示引导页，
 * 添加后可在顶部切换服务器，并浏览目录、批量导入歌曲。
 */
@Composable
fun CloudScreen(
    state: CloudUiState,
    playlists: List<PlaylistWithCount>,
    cacheState: CacheState,
    onAddServer: (String, String, String, String) -> Unit,
    onUpdateServer: (Long, String, String, String, String) -> Unit,
    onSelectServer: (Long) -> Unit,
    onDeleteServer: (Long) -> Unit,
    onTest: (String, String, String) -> Unit,
    onRefresh: () -> Unit,
    onGoUp: () -> Unit,
    onFolderClick: (DavEntry) -> Unit,
    onFilePlay: (DavEntry) -> Unit,
    onToggleSelection: (DavEntry) -> Unit,
    onEnterSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onExitSelection: () -> Unit,
    onImportFiles: (List<DavEntry>, Long?) -> Unit,
    onImportFolder: (DavEntry, Long?) -> Unit,
    onCreatePlaylistAndImport: (String, List<DavEntry>?, DavEntry?) -> Unit,
    onCancelImport: () -> Unit,
    onToggleCache: (Boolean) -> Unit,
    onSetCacheLimit: (Long) -> Unit,
    onClearCache: () -> Unit,
    onRefreshCache: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<ServerEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ServerEntity?>(null) }
    var pickerRequest by remember { mutableStateOf<ImportRequest?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        if (state.servers.isEmpty()) {
            ServerIntro(
                onAddServer = { showAddDialog = true },
                cacheState = cacheState,
                onToggleCache = onToggleCache,
                onSetCacheLimit = onSetCacheLimit,
                onClearCache = onClearCache,
                onRefreshCache = onRefreshCache
            )
        } else {
            BrowserPane(
                state = state,
                cacheState = cacheState,
                onRefresh = onRefresh,
                onGoUp = onGoUp,
                onFolderClick = onFolderClick,
                onFilePlay = onFilePlay,
                onToggleSelection = onToggleSelection,
                onEnterSelection = onEnterSelection,
                onSelectAll = onSelectAll,
                onExitSelection = onExitSelection,
                onAddServer = { showAddDialog = true },
                onEditServer = { editTarget = it },
                onDeleteServer = { deleteTarget = it },
                onSelectServer = onSelectServer,
                onImportSelectionToSongs = { onImportFiles(state.selectedEntries, null) },
                onImportSelectionToPlaylist = { pickerRequest = ImportRequest.Files(state.selectedEntries) },
                onImportFolderToSongs = { onImportFolder(it, null) },
                onImportFolderToPlaylist = { pickerRequest = ImportRequest.Folder(it) },
                onToggleCache = onToggleCache,
                onSetCacheLimit = onSetCacheLimit,
                onClearCache = onClearCache,
                onRefreshCache = onRefreshCache
            )
        }
    }

    if (showAddDialog) {
        ServerFormDialog(
            title = "添加 WebDAV 服务器",
            initialName = "",
            initialUrl = "",
            initialUser = "",
            initialPassword = "",
            testing = state.testing,
            testResult = state.testResult,
            testSucceeded = state.testSucceeded,
            onTest = onTest,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, url, user, password ->
                showAddDialog = false
                onAddServer(name, url, user, password)
            }
        )
    }

    editTarget?.let { server ->
        ServerFormDialog(
            title = "编辑服务器",
            initialName = server.name,
            initialUrl = server.url,
            initialUser = server.username,
            initialPassword = server.password,
            testing = state.testing,
            testResult = state.testResult,
            testSucceeded = state.testSucceeded,
            onTest = onTest,
            onDismiss = { editTarget = null },
            onConfirm = { name, url, user, password ->
                editTarget = null
                onUpdateServer(server.id, name, url, user, password)
            }
        )
    }

    deleteTarget?.let { server ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除服务器") },
            text = { Text("确定删除「${server.displayName}」吗？已导入的歌曲不会自动删除。") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    onDeleteServer(server.id)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            }
        )
    }

    pickerRequest?.let { request ->
        PlaylistPickerDialog(
            playlists = playlists,
            onDismiss = { pickerRequest = null },
            onPick = { playlistId ->
                pickerRequest = null
                when (request) {
                    is ImportRequest.Files -> onImportFiles(request.entries, playlistId)
                    is ImportRequest.Folder -> onImportFolder(request.entry, playlistId)
                }
            },
            onCreateNew = { name, _ ->
                pickerRequest = null
                when (request) {
                    is ImportRequest.Files -> onCreatePlaylistAndImport(name, request.entries, null)
                    is ImportRequest.Folder -> onCreatePlaylistAndImport(name, null, request.entry)
                }
            }
        )
    }

    if (state.isImporting) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("正在导入") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(state.importProgress.ifBlank { "处理中…" })
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                }
            },
            confirmButton = {
                TextButton(onClick = onCancelImport) { Text("取消") }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// 还没有服务器
// ---------------------------------------------------------------------------

@Composable
private fun ServerIntro(
    onAddServer: () -> Unit,
    cacheState: CacheState,
    onToggleCache: (Boolean) -> Unit,
    onSetCacheLimit: (Long) -> Unit,
    onClearCache: () -> Unit,
    onRefreshCache: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Text("云音乐库", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "连接 WebDAV，把云端音乐整理成自己的歌单。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(vertical = 36.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Cloud,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("还没有连接服务器", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "支持坚果云、Nextcloud、Alist 等标准 WebDAV 服务",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
                PillButton(
                    text = "添加 WebDAV 服务器",
                    icon = Icons.Rounded.Add,
                    onClick = onAddServer
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "可以添加多台服务器，在顶部随时切换。密码仅保存在本机应用私有目录中。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 还没连服务器时也把缓存设置放在这里：
        // 否则这一页只有一张"添加服务器"的引导卡，用户会以为缓存功能没做。
        Spacer(Modifier.height(26.dp))
        CacheCard(
            state = cacheState,
            onToggle = onToggleCache,
            onSelectLimit = onSetCacheLimit,
            onClear = onClearCache,
            onExpand = onRefreshCache,
            horizontalPadding = 0.dp
        )
        Spacer(Modifier.height(28.dp))
    }
}

// ---------------------------------------------------------------------------
// 文件浏览
// ---------------------------------------------------------------------------

@Composable
private fun BrowserPane(
    state: CloudUiState,
    cacheState: CacheState,
    onRefresh: () -> Unit,
    onGoUp: () -> Unit,
    onFolderClick: (DavEntry) -> Unit,
    onFilePlay: (DavEntry) -> Unit,
    onToggleSelection: (DavEntry) -> Unit,
    onEnterSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onExitSelection: () -> Unit,
    onAddServer: () -> Unit,
    onEditServer: (ServerEntity) -> Unit,
    onDeleteServer: (ServerEntity) -> Unit,
    onSelectServer: (Long) -> Unit,
    onImportSelectionToSongs: () -> Unit,
    onImportSelectionToPlaylist: () -> Unit,
    onImportFolderToSongs: (DavEntry) -> Unit,
    onImportFolderToPlaylist: (DavEntry) -> Unit,
    onToggleCache: (Boolean) -> Unit,
    onSetCacheLimit: (Long) -> Unit,
    onClearCache: () -> Unit,
    onRefreshCache: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val active = state.activeServer

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.canGoUp) {
                IconButton(onClick = onGoUp) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "上一级")
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.currentTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(active?.displayName, state.currentPath).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (state.audioFiles.isNotEmpty() && !state.selectionMode) {
                IconButton(onClick = onEnterSelection) {
                    Icon(
                        Icons.Rounded.Checklist,
                        contentDescription = "多选",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "刷新",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "更多",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("添加服务器") },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onAddServer()
                        }
                    )
                    active?.let { server ->
                        DropdownMenuItem(
                            text = { Text("编辑当前服务器") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditServer(server)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("删除当前服务器") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDeleteServer(server)
                            }
                        )
                    }
                }
            }
        }

        ServerChips(
            servers = state.servers,
            activeId = active?.id,
            onSelect = onSelectServer,
            onAdd = onAddServer,
            onEdit = onEditServer,
            onDelete = onDeleteServer
        )

        CacheCard(
            state = cacheState,
            onToggle = onToggleCache,
            onSelectLimit = onSetCacheLimit,
            onClear = onClearCache,
            onExpand = onRefreshCache
        )

        if (state.selectionMode) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onExitSelection) {
                    Icon(Icons.Rounded.Close, contentDescription = "取消选择", modifier = Modifier.size(20.dp))
                }
                Text(
                    "已选 ${state.selectedCount} 项",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onSelectAll) { Text("全选") }
            }
        }

        Box(Modifier.weight(1f)) {
            when {
                state.error != null && state.entries.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "加载失败",
                        description = state.error.orEmpty(),
                        actionLabel = "重试",
                        onAction = onRefresh
                    )
                }

                state.isLoading && state.entries.isEmpty() -> {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }

                state.entries.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = "这个文件夹是空的",
                        description = "换一个目录，或者检查服务器上的文件。"
                    )
                }

                else -> {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 20.dp)
                    ) {
                        items(state.entries, key = { it.url }) { entry ->
                            if (entry.isDirectory) {
                                FolderRow(
                                    entry = entry,
                                    onClick = { onFolderClick(entry) },
                                    onImportFolderToSongs = { onImportFolderToSongs(entry) },
                                    onImportFolderToPlaylist = { onImportFolderToPlaylist(entry) }
                                )
                            } else {
                                AudioRow(
                                    entry = entry,
                                    selectionMode = state.selectionMode,
                                    selected = entry.url in state.selection,
                                    onClick = {
                                        if (state.selectionMode) onToggleSelection(entry) else onFilePlay(entry)
                                    },
                                    onLongClick = { onToggleSelection(entry) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.selectionMode) {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PillButton(
                        text = "加入歌曲列表",
                        icon = Icons.Rounded.MusicNote,
                        filled = false,
                        enabled = state.selectedCount > 0,
                        onClick = onImportSelectionToSongs,
                        modifier = Modifier.weight(1f)
                    )
                    PillButton(
                        text = "加入歌单",
                        icon = Icons.Rounded.PlaylistAdd,
                        enabled = state.selectedCount > 0,
                        onClick = onImportSelectionToPlaylist,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerChips(
    servers: List<ServerEntity>,
    activeId: Long?,
    onSelect: (Long) -> Unit,
    onAdd: () -> Unit,
    onEdit: (ServerEntity) -> Unit,
    onDelete: (ServerEntity) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        servers.forEach { server ->
            ServerChip(
                server = server,
                selected = server.id == activeId,
                onSelect = { onSelect(server.id) },
                onEdit = { onEdit(server) },
                onDelete = { onDelete(server) }
            )
        }
        Row(
            Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onAdd)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "添加服务器",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                "添加",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerChip(
    server: ServerEntity,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val background = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val foreground = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Box {
        Row(
            Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(background)
                .combinedClickable(onClick = onSelect, onLongClick = { expanded = true })
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.Rounded.Cloud,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(15.dp)
            )
            Text(
                server.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = foreground,
                maxLines = 1
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("编辑") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("删除") },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    entry: DavEntry,
    onClick: () -> Unit,
    onImportFolderToSongs: () -> Unit,
    onImportFolderToPlaylist: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = null)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "文件夹",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { expanded = true }) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "更多",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text("整个文件夹加入歌曲列表") },
                    leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onImportFolderToSongs()
                    }
                )
                DropdownMenuItem(
                    text = { Text("整个文件夹加入歌单") },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onImportFolderToPlaylist()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioRow(
    entry: DavEntry,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CoverArt(
            seed = entry.name.hashCode(),
            modifier = Modifier.size(46.dp),
            corner = 13.dp
        )
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                listOf(
                    formatBytes(entry.sizeBytes),
                    entry.name.substringAfterLast('.', "").uppercase()
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onClick() })
        } else {
            IconButton(onClick = onClick) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "播放",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 离线缓存
// ---------------------------------------------------------------------------

/**
 * 离线缓存卡片：默认只占一行，点开才展开上限档位与清理入口。
 * 文件浏览页的主线是找歌，设置项常驻展开会一直挤占列表高度。
 */
@Composable
private fun CacheCard(
    state: CacheState,
    onToggle: (Boolean) -> Unit,
    onSelectLimit: (Long) -> Unit,
    onClear: () -> Unit,
    onExpand: () -> Unit,
    horizontalPadding: Dp = 14.dp
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val usedLabel = cacheSizeText(state.usedBytes)
    val limitLabel = cacheLimitText(state.maxBytes)
    val subtitle = if (state.enabled) {
        "播放时自动缓存 · 已用 $usedLabel / $limitLabel"
    } else {
        "已关闭 · 已用 $usedLabel"
    }

    LaunchedEffect(Unit) { onExpand() }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    expanded = !expanded
                    if (expanded) onExpand()
                }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text("离线缓存", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = Motion.enterSpec(Motion.NormalMs)) +
                fadeIn(animationSpec = Motion.enterSpec(Motion.ShortMs)),
            exit = shrinkVertically(animationSpec = Motion.exitSpec(Motion.ShortMs)) +
                fadeOut(animationSpec = Motion.exitSpec(Motion.FastMs))
        ) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自动缓存", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "播放过的音乐会留在本机，断网也能继续听",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.enabled, onCheckedChange = onToggle)
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "缓存上限",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CacheLimits.options.forEach { option ->
                        val selected = option == state.maxBytes
                        Box(
                            Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { onSelectLimit(option) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                cacheLimitText(option),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                val progress by animateFloatAsState(
                    targetValue = state.usageRatio,
                    animationSpec = Motion.standard(),
                    label = "cacheUsage"
                )
                // fillMaxWidth 不接受 0，空缓存时用一个亚像素宽度代替。
                val barFraction = progress.coerceIn(0.0001f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(barFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "已用 $usedLabel / $limitLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onClear,
                        enabled = state.usedBytes > 0L
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("清空缓存", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

private fun cacheSizeText(bytes: Long): String = if (bytes <= 0L) "0 MB" else formatBytes(bytes)

private fun cacheLimitText(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        val gb = mb / 1024.0
        if (gb % 1.0 == 0.0) "${gb.toInt()} GB" else String.format(Locale.getDefault(), "%.1f GB", gb)
    } else {
        "${mb.toInt()} MB"
    }
}

// ---------------------------------------------------------------------------
// 服务器表单
// ---------------------------------------------------------------------------

@Composable
private fun ServerFormDialog(
    title: String,
    initialName: String,
    initialUrl: String,
    initialUser: String,
    initialPassword: String,
    testing: Boolean,
    testResult: String?,
    testSucceeded: Boolean,
    onTest: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var user by remember(initialUser) { mutableStateOf(initialUser) }
    var password by remember(initialPassword) { mutableStateOf(initialPassword) }
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("服务器地址") },
                    placeholder = { Text("https://dav.example.com/music/") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称（可留空）") },
                    placeholder = { Text("例如：家里的 NAS") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("用户名（可留空）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示/隐藏密码",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                testResult?.let { result ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        result,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testSucceeded) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onTest(url, user, password) },
                    enabled = !testing && url.isNotBlank()
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Text("测试")
                    }
                }
                TextButton(
                    onClick = { onConfirm(name, url, user, password) },
                    enabled = url.isNotBlank()
                ) { Text("保存") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
