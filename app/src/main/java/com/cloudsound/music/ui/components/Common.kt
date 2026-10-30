package com.cloudsound.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.QueueMusic
import coil.compose.AsyncImage
import com.cloudsound.music.ui.theme.Ink
import com.cloudsound.music.ui.theme.Motion
import com.cloudsound.music.ui.theme.pressFeedback
import java.util.Locale
import kotlin.math.abs

/** 无专辑图时的占位封面：与参考稿一致的墨蓝 / 石板 / 雾灰 / 纸白四组。 */
private data class CoverStyle(val colors: List<Color>, val tint: Color)

private val coverStyles = listOf(
    CoverStyle(listOf(Color(0xFF262E3C), Color(0xFF0F131A)), Color(0xFFF2F4F8)),
    CoverStyle(listOf(Color(0xFF5D6779), Color(0xFF39414F)), Color(0xFFF2F4F8)),
    CoverStyle(listOf(Color(0xFFC3CAD5), Color(0xFF9DA6B4)), Color(0xFFFFFFFF)),
    CoverStyle(listOf(Color(0xFFEAEDF3), Color(0xFFD6DBE4)), Ink)
)

fun coverStyleFor(seed: Int): List<Color> = coverStyles[abs(seed) % coverStyles.size].colors

@Composable
fun PlaylistCover(
    coverUri: String?,
    seed: Int,
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
    icon: ImageVector = Icons.Rounded.QueueMusic,
    contentDescription: String? = null
) {
    // 渐变占位始终垫在底层，图片加载完成后直接盖上去。
    // 不用 SubcomposeAsyncImage：它会为 loading/error 各建一次子组合，
    // 图片在转场动画中途加载完时正好触发子组合重建，造成明显掉帧。
    Box(modifier) {
        CoverArt(
            seed = seed,
            modifier = Modifier.matchParentSize(),
            corner = corner,
            icon = icon
        )
        if (!coverUri.isNullOrBlank()) {
            AsyncImage(
                model = coverUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(corner))
            )
        }
    }
}

@Composable
fun CoverArt(
    seed: Int,
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
    icon: ImageVector = Icons.Rounded.MusicNote
) {
    val style = coverStyles[abs(seed) % coverStyles.size]
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(style.colors)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = style.tint.copy(alpha = 0.10f),
                radius = size.minDimension * 0.62f,
                center = Offset(size.width * 0.84f, size.height * 0.14f)
            )
            drawCircle(
                color = style.tint.copy(alpha = 0.07f),
                radius = size.minDimension * 0.44f,
                center = Offset(size.width * 0.12f, size.height * 0.98f)
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = style.tint.copy(alpha = 0.88f),
            modifier = Modifier.fillMaxSize(0.34f)
        )
    }
}

/**
 * 播放 / 暂停图标切换：新旧图标交叠淡入淡出，旧图标只淡出不缩放。
 * 播放页与迷你播放器共用同一份定义，两处手感才不会分叉。
 */
@Composable
fun PlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            (fadeIn(animationSpec = Motion.enterSpec(Motion.ShortMs)) +
                scaleIn(initialScale = 0.92f, animationSpec = Motion.enterSpec(Motion.ShortMs)))
                .togetherWith(fadeOut(animationSpec = Motion.exitSpec(Motion.FastMs)))
        },
        contentAlignment = Alignment.Center,
        label = "playPauseIcon"
    ) { playing ->
        Icon(
            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = contentDescription ?: if (playing) "暂停" else "播放",
            tint = tint,
            modifier = modifier
        )
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = true,
    enabled: Boolean = true
) {
    val background = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        filled -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val foreground = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        filled -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(44.dp)
            .pressFeedback(interaction, pressedScale = Motion.PressedScale)
            .clip(RoundedCornerShape(22.dp))
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = foreground)
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(2.dp))
            PillButton(text = actionLabel, onClick = onAction, filled = true)
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1 -> String.format(Locale.getDefault(), "%.1f GB", gb)
        mb >= 1 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        else -> String.format(Locale.getDefault(), "%.0f KB", kb)
    }
}
