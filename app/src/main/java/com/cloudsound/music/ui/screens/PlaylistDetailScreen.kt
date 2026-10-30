package com.cloudsound.music.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoPhotography
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cloudsound.music.data.CoverStorage
import com.cloudsound.music.data.Song
import com.cloudsound.music.playback.PlayerUiState
import com.cloudsound.music.ui.components.EmptyState
import com.cloudsound.music.ui.components.PillButton
import com.cloudsound.music.ui.components.PlaylistCover
import com.cloudsound.music.ui.components.SongRow
import com.cloudsound.music.ui.components.formatDuration
import com.cloudsound.music.ui.state.PlaylistDetailUiState

@Composable
fun PlaylistDetailScreen(
    state: PlaylistDetailUiState,
    playerState: PlayerUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onRemoveSong: (Long) -> Unit,
    onUpdateCover: (String?) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedPath = CoverStorage.saveImageToInternalStorage(context, uri)
            if (savedPath != null) {
                onUpdateCover(savedPath)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(
                "歌单",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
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
                        text = { Text(if (state.coverUri.isNullOrBlank()) "插入封面图片" else "更换封面图片") },
                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                    if (!state.coverUri.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = { Text("移除封面图片") },
                            leadingIcon = { Icon(Icons.Rounded.NoPhotography, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onUpdateCover(null)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("重命名歌单") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            showRename = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("删除歌单") },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            confirmDelete = true
                        }
                    )
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 可点击更换封面的封面卡片
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
            ) {
                PlaylistCover(
                    coverUri = state.coverUri,
                    seed = state.colorIndex,
                    modifier = Modifier.fillMaxSize(),
                    corner = 22.dp,
                    icon = Icons.Rounded.QueueMusic,
                    contentDescription = state.name
                )
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    "歌单 · ${state.songs.size} 首",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    state.name.ifBlank { "歌单" },
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.coverUri != null) "点击封面可更换图片" else "点击封面可插入图片",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PillButton(
                text = "播放全部",
                icon = Icons.Rounded.PlayArrow,
                onClick = { onPlaySongs(state.songs, 0) },
                modifier = Modifier.weight(1f)
            )
            PillButton(
                text = "随机播放",
                icon = Icons.Rounded.Shuffle,
                filled = false,
                onClick = { onPlaySongs(state.songs.shuffled(), 0) },
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)
        ) {
            itemsIndexed(state.songs, key = { _, song -> song.id }) { index, song ->
                SongRow(
                    title = song.title,
                    subtitle = listOfNotNull(
                        song.artist,
                        formatDuration(song.durationMs).takeIf { song.durationMs > 0 }
                    ).joinToString(" · ").ifBlank { "未知艺术家" },
                    index = index,
                    highlighted = playerState.songId == song.id,
                    onClick = { onPlaySongs(state.songs, index) },
                    trailing = { RemoveSongMenu(onRemove = { onRemoveSong(song.id) }) }
                )
            }

            if (state.songs.isEmpty() && !state.isLoading) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.MusicNote,
                        title = "歌单还是空的",
                        description = "在「歌曲」页长按选择歌曲，或用「云音乐库」把整个文件夹加入这个歌单。"
                    )
                }
            }
        }
    }

    if (showRename) {
        var name by remember { mutableStateOf(state.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("重命名歌单") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("歌单名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRename = false
                        onRename(name.trim())
                    },
                    enabled = name.isNotBlank()
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("取消") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除歌单") },
            text = { Text("确定删除「${state.name}」吗？歌曲本身不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun RemoveSongMenu(onRemove: () -> Unit) {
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
                text = { Text("从歌单移除") },
                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                onClick = {
                    expanded = false
                    onRemove()
                }
            )
        }
    }
}
