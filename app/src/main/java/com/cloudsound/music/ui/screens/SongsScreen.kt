package com.cloudsound.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.cloudsound.music.data.PlaylistWithCount
import com.cloudsound.music.data.Song
import com.cloudsound.music.playback.PlayerUiState
import com.cloudsound.music.ui.components.EmptyState
import com.cloudsound.music.ui.components.PillButton
import com.cloudsound.music.ui.components.PlaylistPickerDialog
import com.cloudsound.music.ui.components.SongRow
import com.cloudsound.music.ui.components.formatDuration
import com.cloudsound.music.ui.state.SongsUiState

/**
 * 歌曲页（纯展示）：所有数据来自 [SongsUiState]，所有操作通过回调上抛。
 */
@Composable
fun SongsScreen(
    state: SongsUiState,
    playlists: List<PlaylistWithCount>,
    playerState: PlayerUiState,
    onQueryChange: (String) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffleAll: () -> Unit,
    onToggleSelection: (Long) -> Unit,
    onSelectAll: (Set<Long>) -> Unit,
    onClearSelection: () -> Unit,
    onAddToPlaylist: (Set<Long>, Long) -> Unit,
    onCreatePlaylist: (String, Set<Long>, String?) -> Unit,
    onRemoveSongs: (Set<Long>) -> Unit,
    onOpenCloud: () -> Unit
) {
    var pickerTargets by remember { mutableStateOf<Set<Long>?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (state.isSelecting) "已选 ${state.selection.size} 首" else "歌曲",
                    style = MaterialTheme.typography.headlineLarge
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (state.isSelecting) "点按歌曲继续选择" else "共 ${state.songs.size} 首 · 来自 WebDAV",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.isSelecting) {
                TextButton(onClick = { onSelectAll(state.visibleSongs.map { it.id }.toSet()) }) {
                    Text("全选")
                }
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Rounded.Close, contentDescription = "取消选择")
                }
            } else {
                IconButton(onClick = onOpenCloud) {
                    Icon(
                        Icons.Rounded.Cloud,
                        contentDescription = "云音乐库",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (state.songs.isNotEmpty()) {
            TextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        "搜索歌曲或艺术家",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .heightIn(min = 52.dp)
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillButton(
                    text = "播放全部",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = { onPlaySongs(state.visibleSongs, 0) },
                    modifier = Modifier.weight(1f)
                )
                PillButton(
                    text = "随机播放",
                    icon = Icons.Rounded.Shuffle,
                    filled = false,
                    onClick = onShuffleAll,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)
        ) {
            itemsIndexed(state.visibleSongs, key = { _, song -> song.id }) { index, song ->
                SongRow(
                    title = song.title,
                    subtitle = listOfNotNull(
                        song.artist,
                        formatDuration(song.durationMs).takeIf { song.durationMs > 0 }
                    ).joinToString(" · ").ifBlank { "未知艺术家" },
                    index = index,
                    highlighted = playerState.songId == song.id,
                    onClick = {
                        if (state.isSelecting) onToggleSelection(song.id) else onPlaySongs(state.visibleSongs, index)
                    },
                    onLongClick = { onToggleSelection(song.id) },
                    trailing = {
                        if (state.isSelecting) {
                            Checkbox(
                                checked = song.id in state.selection,
                                onCheckedChange = { onToggleSelection(song.id) }
                            )
                        } else {
                            SongMenu(
                                onAddToPlaylist = { pickerTargets = setOf(song.id) },
                                onRemove = { onRemoveSongs(setOf(song.id)) }
                            )
                        }
                    }
                )
            }

            if (state.songs.isEmpty() && !state.isLoading) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.MusicNote,
                        title = "歌曲列表还是空的",
                        description = "连接 WebDAV 后，在「云音乐库」里挑选歌曲或整个文件夹导入。",
                        actionLabel = "去云音乐库",
                        onAction = onOpenCloud
                    )
                }
            } else if (state.visibleSongs.isEmpty() && state.songs.isNotEmpty()) {
                item(key = "no-result") {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = "没有找到匹配的歌曲",
                        description = "换个关键词试试，或者清空搜索框。"
                    )
                }
            }
        }

        if (state.isSelecting) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 10.dp
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PillButton(
                        text = "加入歌单",
                        icon = Icons.Rounded.PlaylistAdd,
                        onClick = { pickerTargets = state.selection },
                        modifier = Modifier.weight(1f)
                    )
                    PillButton(
                        text = "移除",
                        icon = Icons.Rounded.DeleteOutline,
                        filled = false,
                        onClick = { confirmRemove = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    pickerTargets?.let { targets ->
        PlaylistPickerDialog(
            playlists = playlists,
            onDismiss = { pickerTargets = null },
            onPick = { playlistId ->
                pickerTargets = null
                onAddToPlaylist(targets, playlistId)
            },
            onCreateNew = { name, cover ->
                pickerTargets = null
                onCreatePlaylist(name, targets, cover)
            }
        )
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("从歌曲列表移除") },
            text = { Text("将移除选中的 ${state.selection.size} 首歌曲（不会删除云端文件），确定吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemoveSongs(state.selection)
                }) { Text("移除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SongMenu(
    onAddToPlaylist: () -> Unit,
    onRemove: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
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
                text = { Text("加入歌单") },
                leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                onClick = {
                    expanded = false
                    onAddToPlaylist()
                }
            )
            DropdownMenuItem(
                text = { Text("从歌曲列表移除") },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                onClick = {
                    expanded = false
                    onRemove()
                }
            )
        }
    }
}
