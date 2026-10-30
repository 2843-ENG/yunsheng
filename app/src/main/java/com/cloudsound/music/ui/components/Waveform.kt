package com.cloudsound.music.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.cloudsound.music.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** 波形起伏一个完整周期的时长（毫秒）：慢一点，才不吵。 */
private const val WaveformPeriodMs = 2600

/** 波形起伏的振幅比例。 */
private const val WaveformAmplitude = 0.06f

/** 单根波形柱占用的宽度（dp）。柱数按控件实际宽度自适应：手机 ~50 根，平板 ~120 根。 */
private const val BarStepDp = 9f
private const val MinBars = 36
private const val MaxBars = 140

/** 波形控件的高度。比进度条高，是为了手指好按、也好看。 */
private val WaveformHeight = 58.dp

/**
 * 参考稿里的波形进度条：由歌曲名生成稳定的波形，支持点按 / 拖动定位。
 *
 * 两个必须守住的边界（横屏闪退就是踩在这上面）：
 * 1. 控件高度可能被父布局压到 0（例如横屏时竖直排布放不下），此时**任何** coerceIn 的区间都可能是空的；
 * 2. 拖动过程中要能实时把目标时间抛给调用方，否则时间标签要等到松手才跳。
 */
@Composable
fun WaveformSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    seed: Int = 0,
    barCount: Int = 0,
    active: Boolean = false,
    onScrub: ((Long?) -> Unit)? = null
) {
    var preview by remember { mutableStateOf<Float?>(null) }

    // 保留的唯一一处常驻动画：波形随播放轻微起伏。
    // 周期拉长到 2.6s、振幅只有 6%，是"活着"而不是"在动"。
    // 注意这里不写 `by`：把读取动作留到 draw 里，暂停时就不读、也就不重绘。
    val infinite = rememberInfiniteTransition(label = "waveform")
    val phase = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = Motion.spec(durationMs = WaveformPeriodMs, easing = Motion.Linear),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveformPhase"
    )

    val rawProgress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = Motion.spec(durationMs = Motion.NormalMs, easing = Motion.Linear),
        label = "waveformAnimatedProgress"
    )
    val progress = preview ?: animatedProgress
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(WaveformHeight)
    ) {
        val bars = remember(barCount, maxWidth) {
            if (barCount > 0) {
                barCount
            } else {
                (maxWidth.value / BarStepDp).toInt().coerceIn(MinBars, MaxBars)
            }
        }

        val heights = remember(seed, bars) {
            val random = Random(seed)
            List(bars) { index ->
                val base = 0.28f + random.nextFloat() * 0.72f
                val envelope = 0.55f + 0.45f * sin(index / bars.toFloat() * PI).toFloat()
                (base * envelope).coerceIn(0.16f, 1f)
            }
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(durationMs, bars) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val width = size.width.toFloat()
                        // 宽度为 0（还没测量）或没有时长时，不进入拖动手势。
                        if (width <= 0f || durationMs <= 0L) return@awaitEachGesture
                        val fractionAt = { x: Float -> (x / width).coerceIn(0f, 1f) }
                        preview = fractionAt(down.position.x)
                        onScrub?.invoke((preview!! * durationMs).toLong())
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            preview = fractionAt(change.position.x)
                            onScrub?.invoke((preview!! * durationMs).toLong())
                            change.consume()
                        }
                        preview?.let { onSeek((it * durationMs).toLong()) }
                        preview = null
                        onScrub?.invoke(null)
                    }
                }
        ) {
            val width = size.width
            val height = size.height
            if (width <= 0f || height <= 0f) return@Canvas

            val gap = width / bars
            val barWidth = (gap * 0.44f).coerceAtLeast(1f)
            // 高度可能小到 4px 以下（极扁的横屏），此时下限必须跟着高度走，否则区间为空会崩。
            val minBarHeight = min(4f, height)
            val phaseValue = if (active) phase.value else 0f

            heights.forEachIndexed { index, heightFraction ->
                val wobble = if (active) {
                    1f + WaveformAmplitude * sin(phaseValue + index * 0.55f)
                } else {
                    1f
                }
                val barHeight = (height * heightFraction * wobble).coerceIn(minBarHeight, height)
                val left = index * gap + (gap - barWidth) / 2f
                val top = (height - barHeight) / 2f
                val played = (index + 0.5f) / bars <= progress
                drawRoundRect(
                    color = if (played) activeColor else inactiveColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}
