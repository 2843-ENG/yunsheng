package com.cloudsound.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudsound.music.playback.PlayerUiState
import com.cloudsound.music.ui.theme.Ink
import com.cloudsound.music.ui.theme.Mist
import com.cloudsound.music.ui.theme.Motion
import com.cloudsound.music.ui.theme.PureWhite
import com.cloudsound.music.ui.theme.pressFeedback

private val MiniPlayerBleed = 48.dp

@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = Ink,
                    topLeft = Offset(0f, size.height - 1f),
                    size = Size(size.width, MiniPlayerBleed.toPx() + 1f)
                )
            }
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = Ink,
        shadowElevation = 0.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistCover(
                    coverUri = state.coverUri,
                    seed = state.title.hashCode(),
                    modifier = Modifier.size(46.dp),
                    corner = 14.dp,
                    icon = Icons.Rounded.MusicNote,
                    contentDescription = state.title
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.title.ifBlank { "未知曲目" },
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = state.artist.ifBlank { "未知艺术家" },
                        style = MaterialTheme.typography.bodySmall,
                        color = Mist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "下一首",
                        tint = PureWhite.copy(alpha = 0.85f),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                val playButtonScale by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1f else 0.96f,
                    animationSpec = Motion.standard(),
                    label = "miniPlayButtonScale"
                )
                val playInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(42.dp)
                        .pressFeedback(playInteraction, pressedScale = 0.92f)
                        .graphicsLayer {
                            scaleX = playButtonScale
                            scaleY = playButtonScale
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(PureWhite)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = LocalIndication.current,
                            onClick = onTogglePlay
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    PlayPauseIcon(
                        isPlaying = state.isPlaying,
                        tint = Ink,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
