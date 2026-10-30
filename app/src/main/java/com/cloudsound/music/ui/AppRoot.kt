package com.cloudsound.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cloudsound.music.AppContainer
import com.cloudsound.music.data.toSongModel
import com.cloudsound.music.ui.components.MiniPlayer
import com.cloudsound.music.ui.components.PlaylistPickerDialog
import com.cloudsound.music.ui.theme.Motion
import com.cloudsound.music.ui.screens.CloudScreen
import com.cloudsound.music.ui.screens.PlayerScreen
import com.cloudsound.music.ui.screens.PlaylistDetailScreen
import com.cloudsound.music.ui.screens.PlaylistsScreen
import com.cloudsound.music.ui.screens.SongsScreen
import com.cloudsound.music.ui.viewmodel.CloudViewModel
import com.cloudsound.music.ui.viewmodel.LibraryViewModel
import com.cloudsound.music.ui.viewmodel.PlayerViewModel
import com.cloudsound.music.ui.viewmodel.PlaylistDetailViewModel
import com.cloudsound.music.ui.viewmodel.SimpleFactory

private data class TabItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val tabs = listOf(
    TabItem("songs", "歌曲", Icons.Rounded.LibraryMusic),
    TabItem("playlists", "歌单", Icons.Rounded.QueueMusic),
    TabItem("cloud", "云音乐库", Icons.Rounded.Cloud)
)

@Composable
fun AppRoot(container: AppContainer) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var playerPickerSongId by remember { mutableStateOf<Long?>(null) }
    // 播放页不再是导航目的地，而是一层盖在所有内容（含底栏）之上的整屏浮层。
    var showPlayer by rememberSaveable { mutableStateOf(false) }

    val libraryViewModel: LibraryViewModel = viewModel(
        factory = SimpleFactory { LibraryViewModel(container.repository) }
    )
    val cloudViewModel: CloudViewModel = viewModel(
        factory = SimpleFactory {
            CloudViewModel(
                container.webDavClient,
                container.repository,
                container.serverRepository,
                container.audioCache
            )
        }
    )
    val playerViewModel: PlayerViewModel = viewModel(
        factory = SimpleFactory {
            PlayerViewModel(container.playerConnection, container.repository)
        }
    )

    val songsState by libraryViewModel.songsState.collectAsStateWithLifecycle()
    val playlistsState by libraryViewModel.playlistsState.collectAsStateWithLifecycle()
    val cloudState by cloudViewModel.state.collectAsStateWithLifecycle()
    val cacheState by cloudViewModel.cacheState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val sleepTimer by playerViewModel.sleepTimer.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    BackHandler(enabled = showPlayer) { showPlayer = false }

    LaunchedEffect(Unit) {
        libraryViewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(cloudState.message) {
        cloudState.message?.let {
            snackbarHostState.showSnackbar(it)
            cloudViewModel.consumeMessage()
        }
    }
    LaunchedEffect(playerState.error) {
        playerState.error?.let {
            snackbarHostState.showSnackbar(it)
            playerViewModel.clearError()
        }
    }

    // 播放页必须画在 Scaffold 之上：Scaffold 的 bottomBar 是在内容之后绘制的，
    // 浮层放进 content 里会被底栏盖住，所以整页再包一层 Box。
    Box(Modifier.fillMaxSize()) {
        var bottomBarHeightPx by remember { mutableStateOf(0) }
        val bottomBarHeight = with(LocalDensity.current) { bottomBarHeightPx.toDp() }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { bottomBarHeightPx = it.height }
                ) {
                    // 打开播放页时迷你条**不再消失**：它决定 bottomBar 的高度，也就决定了
                    // NavHost 的底部内边距。一旦这里的高度变化，正在滑入的播放页会被重新测量，
                    // 表现为"弹一下"。现在播放页整屏盖在底栏之上，迷你条留在原地被盖住即可。
                    AnimatedVisibility(
                        visible = playerState.hasSong,
                        enter = Motion.barEnter(),
                        exit = Motion.barExit()
                    ) {
                        MiniPlayer(
                            state = playerState,
                            onOpen = { showPlayer = true },
                            onTogglePlay = playerViewModel::togglePlayPause,
                            onNext = playerViewModel::next
                        )
                    }
                    AppBottomBar(
                        currentRoute = currentRoute,
                        onSelect = { route -> navController.navigateToTab(route) }
                    )
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = "songs",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = padding.calculateBottomPadding()),
                enterTransition = { Motion.tabEnter() },
                exitTransition = { Motion.tabExit() },
                popEnterTransition = { Motion.tabPopEnter() },
                popExitTransition = { Motion.tabPopExit() }
            ) {
                composable("songs") {
                    SongsScreen(
                        state = songsState,
                        playlists = playlistsState.playlists,
                        playerState = playerState,
                        onQueryChange = libraryViewModel::setQuery,
                        onPlaySongs = { songs, index -> playerViewModel.play(songs, index) },
                        onShuffleAll = {
                            if (songsState.songs.isNotEmpty()) {
                                playerViewModel.play(songsState.songs.shuffled(), 0)
                            }
                        },
                        onToggleSelection = libraryViewModel::toggleSelection,
                        onSelectAll = libraryViewModel::selectAll,
                        onClearSelection = libraryViewModel::clearSelection,
                        onAddToPlaylist = libraryViewModel::addSongsToPlaylist,
                        onCreatePlaylist = { name, songs, cover ->
                            libraryViewModel.createPlaylistWithSongs(name, songs, cover)
                        },
                        onRemoveSongs = libraryViewModel::removeSongs,
                        onOpenCloud = { navController.navigateToTab("cloud") }
                    )
                }

                composable("playlists") {
                    PlaylistsScreen(
                        state = playlistsState,
                        onOpenPlaylist = { navController.navigate("playlist/$it") },
                        onCreate = { name, cover -> libraryViewModel.createPlaylist(name, cover) },
                        onRename = libraryViewModel::renamePlaylist,
                        onUpdateCover = libraryViewModel::updatePlaylistCover,
                        onDelete = libraryViewModel::deletePlaylist
                    )
                }

                composable("playlist/{playlistId}") { entry ->
                    val playlistId = entry.arguments?.getString("playlistId")?.toLongOrNull() ?: 0L
                    val detailViewModel: PlaylistDetailViewModel = viewModel(
                        key = "playlist-$playlistId",
                        factory = SimpleFactory { PlaylistDetailViewModel(container.repository, playlistId) }
                    )
                    val detailState by detailViewModel.state.collectAsStateWithLifecycle()

                    // 列表页已经知道这个歌单的名称/封面，先用它把首帧撑起来：
                    // 否则进入动画播到一半时数据库结果才到，标题、封面、歌曲列表同时跳变，看起来就是"卡一下"。
                    val knownPlaylist = playlistsState.playlists
                        .firstOrNull { it.playlist.id == playlistId }
                        ?.playlist
                    val shownState = if (detailState.isLoading && knownPlaylist != null) {
                        detailState.copy(
                            name = knownPlaylist.name,
                            colorIndex = knownPlaylist.colorIndex,
                            coverUri = knownPlaylist.coverUri
                        )
                    } else {
                        detailState
                    }

                    PlaylistDetailScreen(
                        state = shownState,
                        playerState = playerState,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, index -> playerViewModel.play(songs, index) },
                        onRemoveSong = detailViewModel::removeSong,
                        onUpdateCover = detailViewModel::updateCover,
                        onRename = detailViewModel::rename,
                        onDelete = { detailViewModel.delete { navController.popBackStack() } }
                    )
                }

                composable("cloud") {
                    CloudScreen(
                        state = cloudState,
                        playlists = playlistsState.playlists,
                        cacheState = cacheState,
                        onAddServer = cloudViewModel::addServer,
                        onUpdateServer = cloudViewModel::updateServer,
                        onSelectServer = cloudViewModel::selectServer,
                        onDeleteServer = cloudViewModel::deleteServer,
                        onTest = cloudViewModel::testConnection,
                        onRefresh = cloudViewModel::refresh,
                        onGoUp = cloudViewModel::goUp,
                        onFolderClick = cloudViewModel::enterFolder,
                        onFilePlay = { entry ->
                            playerViewModel.playSingle(entry.toSongModel(cloudState.activeServer?.id ?: 0L))
                        },
                        onToggleSelection = cloudViewModel::toggleSelection,
                        onEnterSelection = cloudViewModel::enterSelectionMode,
                        onSelectAll = cloudViewModel::selectAll,
                        onExitSelection = cloudViewModel::exitSelection,
                        onImportFiles = cloudViewModel::importFiles,
                        onImportFolder = cloudViewModel::importFolder,
                        onCreatePlaylistAndImport = cloudViewModel::createPlaylistAndImport,
                        onCancelImport = cloudViewModel::cancelImport,
                        onToggleCache = cloudViewModel::setCacheEnabled,
                        onSetCacheLimit = cloudViewModel::setCacheMaxBytes,
                        onClearCache = cloudViewModel::clearCache,
                        onRefreshCache = cloudViewModel::refreshCacheUsage
                    )
                }
            }
        }

        // 播放页：整屏浮层。它不参与 Scaffold 的底部内边距，
        // 高度自始至终是整屏高度，滑入过程中不会被重新测量 —— 这是"不弹"的关键。
        AnimatedVisibility(
            visible = showPlayer,
            enter = Motion.sheetEnter(),
            exit = Motion.sheetExit()
        ) {
            PlayerScreen(
                state = playerState,
                sleepTimer = sleepTimer,
                onBack = { showPlayer = false },
                onTogglePlay = playerViewModel::togglePlayPause,
                onNext = playerViewModel::next,
                onPrevious = playerViewModel::previous,
                onSeek = playerViewModel::seekTo,
                onToggleShuffle = playerViewModel::toggleShuffle,
                onCycleRepeat = playerViewModel::cycleRepeat,
                onAddToPlaylist = { playerPickerSongId = playerState.songId },
                onStartSleepTimer = playerViewModel::startSleepTimer,
                onSetSleepAfterTrack = playerViewModel::setSleepAfterCurrentTrack,
                onCancelSleepTimer = playerViewModel::cancelSleepTimer
            )
        }

        // 提示条放在最上层：播放页打开时它要能盖在播放页之上。
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (showPlayer) 0.dp else bottomBarHeight)
        )
    }

    playerPickerSongId?.let { songId ->
        PlaylistPickerDialog(
            playlists = playlistsState.playlists,
            onDismiss = { playerPickerSongId = null },
            onPick = { playlistId ->
                playerPickerSongId = null
                libraryViewModel.addSongsToPlaylist(setOf(songId), playlistId)
            },
            onCreateNew = { name, cover ->
                playerPickerSongId = null
                libraryViewModel.createPlaylistWithSongs(name, setOf(songId), cover)
            }
        )
    }
}

@Composable
private fun AppBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit
) {
    val rawIndex = tabs.indexOfFirst { it.route == currentRoute }
    val selectedIndex = rawIndex.coerceAtLeast(0)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(76.dp)
        ) {
            val tabWidth = maxWidth / tabs.size
            // 选中指示器在 tab 之间滑动，而不是原地淡入淡出
            val indicatorX by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = Motion.standard(),
                label = "tabIndicatorX"
            )
            val indicatorAlpha by animateFloatAsState(
                targetValue = if (rawIndex >= 0) 1f else 0f,
                animationSpec = Motion.spec(),
                label = "tabIndicatorAlpha"
            )
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .graphicsLayer { alpha = indicatorAlpha }
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == rawIndex
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 1f,
                        animationSpec = Motion.standard(),
                        label = "tabScale"
                    )
                    val iconOffset by animateDpAsState(
                        targetValue = if (selected) (-1).dp else 0.dp,
                        animationSpec = Motion.standard(),
                        label = "tabIconOffset"
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = Motion.spec(),
                        label = "tabLabelColor"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(tab.route) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            },
                            modifier = Modifier
                                .size(24.dp)
                                .offset(y = iconOffset)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = labelColor
                        )
                    }
                }
            }
        }
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
