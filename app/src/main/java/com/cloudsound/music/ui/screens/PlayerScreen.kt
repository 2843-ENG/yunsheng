package com.cloudsound.music.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudsound.music.playback.PlayerUiState
import com.cloudsound.music.playback.RepeatMode
import com.cloudsound.music.playback.SleepMode
import com.cloudsound.music.playback.SleepTimerState
import com.cloudsound.music.ui.components.PlayPauseIcon
import com.cloudsound.music.ui.components.PlaylistCover
import com.cloudsound.music.ui.components.WaveformSeekBar
import com.cloudsound.music.ui.components.coverStyleFor
import com.cloudsound.music.ui.components.formatDuration
import com.cloudsound.music.ui.theme.Motion
import com.cloudsound.music.ui.theme.pressFeedback
import kotlin.math.roundToInt

/** 竖屏（含平板竖屏）时内容的最大宽度：再宽也不把控件拉成一条横跨全屏的长线。 */
private val ContentMaxWidth = 640.dp

/** 竖屏封面最大边长。平板上不让封面吃掉整个屏幕，给控件留出呼吸空间。 */
private val CoverMaxSize = 460.dp

/** 横屏左侧封面最大边长。 */
private val WideCoverMaxSize = 420.dp

/**
 * 播放页。
 *
 * 两种版式：
 * - 竖屏 / 平板竖屏：上下结构，封面占据剩余空间（用 weight 吃掉多余高度，永远不会把下面的控件挤成 0）；
 * - 横屏 / 平板横屏：左右双栏，封面在左、信息与控件在右 —— 横屏下竖直堆叠根本放不下，
 *   之前的版本就是因为硬堆叠把波形控件压到高度 0，直接闪退。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    sleepTimer: SleepTimerState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onSetSleepAfterTrack: (Boolean) -> Unit,
    onCancelSleepTimer: () -> Unit
) {
    val background = MaterialTheme.colorScheme.background
    val tint = coverStyleFor(state.title.hashCode()).first()
    var showSleepSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 拖动进度条时的目标位置：时间标签要跟着手指走，而不是等播放器回调。
    var scrubMs by remember { mutableStateOf<Long?>(null) }

    // 封面不再做常驻呼吸：只在暂停时轻轻收一点，播放时回到原尺寸。
    val coverScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.98f,
        animationSpec = Motion.gentle(),
        label = "coverScale"
    )

    val subtitle = when {
        sleepTimer.mode == SleepMode.MINUTES -> "定时 ${formatDuration(sleepTimer.remainingMs)}"
        sleepTimer.mode == SleepMode.AFTER_TRACK -> "播完本首停止"
        state.queueSize > 1 -> "队列 ${state.queueSize} 首"
        else -> "单曲播放"
    }

    // 播放页是盖在列表之上的一层浮层，背景必须完全不透明：
    // 用 lerp 把"16% 色相叠在底色上"算成一个实色，观感不变，底下的列表不会透上来。
    val topColor = lerp(background, tint, 0.16f)

    val actions = PlayerActions(
        onBack = onBack,
        onTogglePlay = onTogglePlay,
        onNext = onNext,
        onPrevious = onPrevious,
        onSeek = onSeek,
        onScrub = { scrubMs = it },
        onToggleShuffle = onToggleShuffle,
        onCycleRepeat = onCycleRepeat,
        onAddToPlaylist = onAddToPlaylist,
        onOpenSleepSheet = { showSleepSheet = true }
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topColor, background, background)))
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                // 横屏时状态栏在侧边、刘海也在侧边，用 safeDrawing 一次把四种安全区都让出来。
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth > maxHeight
            if (isWide) {
                WidePlayerContent(
                    state = state,
                    sleepTimer = sleepTimer,
                    subtitle = subtitle,
                    coverScale = coverScale,
                    scrubMs = scrubMs,
                    actions = actions
                )
            } else {
                PortraitPlayerContent(
                    state = state,
                    sleepTimer = sleepTimer,
                    subtitle = subtitle,
                    coverScale = coverScale,
                    scrubMs = scrubMs,
                    actions = actions
                )
            }
        }
    }

    if (showSleepSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSleepSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            SleepTimerSheet(
                sleepTimer = sleepTimer,
                onStartMinutes = {
                    onStartSleepTimer(it)
                    showSleepSheet = false
                },
                onSetAfterTrack = { enabled ->
                    onSetSleepAfterTrack(enabled)
                    if (enabled) showSleepSheet = false
                },
                onCancel = {
                    onCancelSleepTimer()
                    showSleepSheet = false
                }
            )
        }
    }
}

private class PlayerActions(
    val onBack: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onScrub: (Long?) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onOpenSleepSheet: () -> Unit
)

// ───────────────────────── 竖屏 ─────────────────────────

@Composable
private fun PortraitPlayerContent(
    state: PlayerUiState,
    sleepTimer: SleepTimerState,
    subtitle: String,
    coverScale: Float,
    scrubMs: Long?,
    actions: PlayerActions
) {
    Column(
        Modifier
            .widthIn(max = ContentMaxWidth)
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 24.dp)
    ) {
        PlayerTopBar(
            subtitle = subtitle,
            sleepActive = sleepTimer.isActive,
            actions = actions
        )

        // 封面只吃"剩余空间"：屏幕再矮也只是封面变小，不会把下面的控件挤没。
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val coverSize = minOf(maxWidth * 0.86f, maxHeight - 12.dp, CoverMaxSize)
                    .coerceAtLeast(0.dp)
                CoverBlock(state = state, size = coverSize, corner = 28.dp, scale = coverScale)
            }
        }

        Spacer(Modifier.height(22.dp))

        TrackTitle(
            state = state,
            horizontalAlignment = Alignment.CenterHorizontally,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(16.dp))

        SeekBlock(
            state = state,
            scrubMs = scrubMs,
            onSeek = actions.onSeek,
            onScrub = actions.onScrub
        )

        Spacer(Modifier.height(20.dp))

        TransportRow(
            state = state,
            actions = actions,
            playSize = 84.dp,
            iconSize = 34.dp,
            spacing = 28.dp
        )

        Spacer(Modifier.height(18.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SecondaryToolbar(state = state, actions = actions)
        }

        Spacer(Modifier.height(20.dp))
    }
}

// ───────────────────────── 横屏 / 平板横屏 ─────────────────────────

@Composable
private fun WidePlayerContent(
    state: PlayerUiState,
    sleepTimer: SleepTimerState,
    subtitle: String,
    coverScale: Float,
    scrubMs: Long?,
    actions: PlayerActions
) {
    Column(Modifier.fillMaxSize()) {
        PlayerTopBar(
            subtitle = subtitle,
            sleepActive = sleepTimer.isActive,
            actions = actions,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 36.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoxWithConstraints(
                Modifier
                    .weight(1.15f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                val coverSize = minOf(maxHeight - 16.dp, maxWidth * 0.9f, WideCoverMaxSize)
                    .coerceAtLeast(0.dp)
                CoverBlock(state = state, size = coverSize, corner = 24.dp, scale = coverScale)
            }

            // 右侧内容在矮屏（手机横屏）上可能放不下：给它一个可滚动的安全垫，
            // 内容少的时候仍然垂直居中，不会像以前那样把控件压成 0 高度。
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val viewportHeight = maxHeight
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = viewportHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 28.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    TrackTitle(
                        state = state,
                        horizontalAlignment = Alignment.Start,
                        textAlign = TextAlign.Start
                    )

                    Spacer(Modifier.height(18.dp))

                    SeekBlock(
                        state = state,
                        scrubMs = scrubMs,
                        onSeek = actions.onSeek,
                        onScrub = actions.onScrub
                    )

                    Spacer(Modifier.height(20.dp))

                    TransportRow(
                        state = state,
                        actions = actions,
                        playSize = 76.dp,
                        iconSize = 32.dp,
                        spacing = 26.dp
                    )

                    Spacer(Modifier.height(16.dp))

                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SecondaryToolbar(state = state, actions = actions)
                    }
                }
            }
        }
    }
}

// ───────────────────────── 组成部件 ─────────────────────────

@Composable
private fun PlayerTopBar(
    subtitle: String,
    sleepActive: Boolean,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = actions.onBack, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = "收起",
                modifier = Modifier.size(28.dp)
            )
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "正在播放",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
                )
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (sleepActive) primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            IconButton(onClick = actions.onOpenSleepSheet) {
                Icon(
                    Icons.Rounded.Timer,
                    contentDescription = "定时停止",
                    tint = if (sleepActive) primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (sleepActive) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(primary)
                )
            }
        }
    }
}

@Composable
private fun CoverBlock(
    state: PlayerUiState,
    size: Dp,
    corner: Dp,
    scale: Float
) {
    if (size <= 0.dp) return
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        // 封面下方的柔和投影，让封面有"悬浮"的感觉
        CoverShadow(corner = corner, modifier = Modifier.matchParentSize())
        PlaylistCover(
            coverUri = state.coverUri,
            seed = state.title.hashCode(),
            modifier = Modifier.fillMaxSize(),
            corner = corner,
            icon = Icons.Rounded.MusicNote,
            contentDescription = state.title
        )
    }
}

@Composable
private fun TrackTitle(
    state: PlayerUiState,
    horizontalAlignment: Alignment.Horizontal,
    textAlign: TextAlign
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = horizontalAlignment
    ) {
        Text(
            text = state.title.ifBlank { "还没有播放音乐" },
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = state.artist.ifBlank { "从歌曲或云音乐库中选择一首" },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    }
}

@Composable
private fun SeekBlock(
    state: PlayerUiState,
    scrubMs: Long?,
    onSeek: (Long) -> Unit,
    onScrub: (Long?) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        WaveformSeekBar(
            positionMs = scrubMs ?: state.positionMs,
            durationMs = state.durationMs,
            onSeek = onSeek,
            onScrub = onScrub,
            seed = state.title.hashCode(),
            active = state.isPlaying
        )
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                timeLabel(scrubMs ?: state.positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = if (scrubMs != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                if (state.durationMs > 0) formatDuration(state.durationMs) else "--:--",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TransportRow(
    state: PlayerUiState,
    actions: PlayerActions,
    playSize: Dp,
    iconSize: Dp,
    spacing: Dp
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .height(playSize + 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally)
    ) {
        IconButton(onClick = actions.onPrevious, modifier = Modifier.size(56.dp)) {
            Icon(
                Icons.Rounded.SkipPrevious,
                contentDescription = "上一首",
                modifier = Modifier.size(iconSize)
            )
        }

        val playButtonScale by animateFloatAsState(
            targetValue = if (state.isPlaying) 1f else 0.96f,
            animationSpec = Motion.standard(),
            label = "playButtonScale"
        )
        val playInteraction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(playSize)
                .pressFeedback(playInteraction, pressedScale = 0.94f)
                .graphicsLayer {
                    scaleX = playButtonScale
                    scaleY = playButtonScale
                }
                .shadow(14.dp, CircleShape)
                .clip(CircleShape)
                .background(primary),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = actions.onTogglePlay,
                interactionSource = playInteraction,
                modifier = Modifier.fillMaxSize()
            ) {
                PlayPauseIcon(
                    isPlaying = state.isPlaying,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(playSize * 0.46f)
                )
            }
        }

        IconButton(onClick = actions.onNext, modifier = Modifier.size(56.dp)) {
            Icon(
                Icons.Rounded.SkipNext,
                contentDescription = "下一首",
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * 次级控制：随机 / 循环 / 加入歌单。
 *
 * 以前这三个图标被摊到屏幕最左右两端，平板上距离远得像是三个不相关的按钮。
 * 现在收进一个胶囊工具条里居中摆放：一眼能看出是同一组控制，手指也不用横跨半个屏幕。
 */
@Composable
private fun SecondaryToolbar(
    state: PlayerUiState,
    actions: PlayerActions
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline,
            shape = shape
        )
    ) {
        Row(
            Modifier
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarItem(
                icon = Icons.Rounded.Shuffle,
                label = "随机",
                active = state.shuffle,
                onClick = actions.onToggleShuffle
            )
            ToolbarDivider()
            ToolbarItem(
                icon = if (state.repeatMode == RepeatMode.ONE) {
                    Icons.Rounded.RepeatOne
                } else {
                    Icons.Rounded.Repeat
                },
                label = "循环",
                active = state.repeatMode != RepeatMode.OFF,
                onClick = actions.onCycleRepeat
            )
            ToolbarDivider()
            ToolbarItem(
                icon = Icons.Rounded.PlaylistAdd,
                label = "加入歌单",
                active = false,
                enabled = state.songId != null,
                onClick = actions.onAddToPlaylist
            )
        }
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(18.dp)
            .background(MaterialTheme.colorScheme.outline)
    )
}

@Composable
private fun ToolbarItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .width(84.dp)
            .fillMaxHeight()
            .pressFeedback(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

/**
 * 封面下方的柔和投影。
 * 阴影一次性烘焙成位图（半分辨率 + BlurMaskFilter），每帧只贴一张图，
 * 不再用 Modifier.blur 的 RenderEffect —— 否则封面呼吸缩放时每帧都要重新模糊，必然掉帧。
 */
@Composable
private fun CoverShadow(
    corner: Dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { corner.toPx() }
    val minBlurPx = with(density) { 10.dp.toPx() }
    val maxBlurPx = with(density) { 30.dp.toPx() }

    Box(
        modifier.drawWithCache {
            if (size.width <= 0f || size.height <= 0f) {
                // 横屏极窄时封面可能被压到 0，别在这里创建位图。
                onDrawBehind { }
            } else {
                // 阴影跟着封面尺寸走：小封面上套一个 28dp 的大模糊会糊成一团。
                val blurPx = (size.minDimension * 0.07f).coerceIn(minBlurPx, maxBlurPx)
                val offsetY = blurPx * 0.7f
                val pad = blurPx * 2f
                val fullWidth = size.width + pad * 2f
                val fullHeight = size.height + pad * 2f + offsetY
                val scale = 0.5f
                val bitmapWidth = (fullWidth * scale).toInt().coerceAtLeast(1)
                val bitmapHeight = (fullHeight * scale).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bitmap)
                canvas.scale(scale, scale)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.BLACK
                    alpha = (0.32f * 255).toInt()
                    maskFilter = android.graphics.BlurMaskFilter(
                        blurPx,
                        android.graphics.BlurMaskFilter.Blur.NORMAL
                    )
                }
                canvas.drawRoundRect(
                    pad,
                    pad + offsetY,
                    pad + size.width,
                    pad + offsetY + size.height,
                    radiusPx,
                    radiusPx,
                    paint
                )
                val image = bitmap.asImageBitmap()
                onDrawBehind {
                    drawImage(
                        image = image,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(image.width, image.height),
                        dstOffset = IntOffset((-pad).roundToInt(), (-pad).roundToInt()),
                        dstSize = IntSize(fullWidth.roundToInt(), fullHeight.roundToInt())
                    )
                }
            }
        }
    )
}

/** 时间标签：0 位置显示 00:00，而不是"还没开始就 --:--"。 */
private fun timeLabel(ms: Long): String = if (ms <= 0L) "00:00" else formatDuration(ms)

@Composable
private fun SleepTimerSheet(
    sleepTimer: SleepTimerState,
    onStartMinutes: (Int) -> Unit,
    onSetAfterTrack: (Boolean) -> Unit,
    onCancel: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 28.dp)
    ) {
        Text("定时停止播放", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "到点自动暂停，适合睡前听歌",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 45, 60).forEach { minutes ->
                val selected = sleepTimer.mode == SleepMode.MINUTES && sleepTimer.totalMinutes == minutes
                Box(
                    Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { onStartMinutes(minutes) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$minutes 分钟",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("播完当前这首", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(
                    "当前歌曲结束后自动暂停",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = sleepTimer.mode == SleepMode.AFTER_TRACK,
                onCheckedChange = onSetAfterTrack
            )
        }

        if (sleepTimer.isActive) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = onCancel) { Text("关闭定时") }
            }
        }
    }
}
