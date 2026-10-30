package com.cloudsound.music.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 全 App 唯一的动效来源。
 *
 * 设计取向：**克制、轻量**——
 * - 时长短（110 / 160 / 200 / 240ms），没有一处超过 250ms；
 * - 位移幅度小（页面横滑只走 1/8 屏宽），不叠加多层整屏动画；
 * - 去掉所有回弹（dampingRatio ≥ 0.92），弹簧只做"稳稳落位"；
 * - 除播放页波形外不保留任何无限循环动画（呼吸、常驻抖动等）。
 *
 * 任何页面都不许再手写 tween/spring，一律从这里取，
 * 否则同一 App 里会出现几种互相打架的手感。
 */
object Motion {

    // ───────────────────────── 时长（毫秒）─────────────────────────

    /** 按压、颜色这类即时反馈。 */
    const val FastMs = 110

    /** 图标切换、小元素淡入淡出。 */
    const val ShortMs = 160

    /** 卡片、列表行、指示器位移。 */
    const val NormalMs = 200

    /** 整页入场。 */
    const val PageMs = 240

    /** 整页退场：刻意短于入场，避免两层页面同时可见时显得拖沓。 */
    const val PageExitMs = 170

    // ───────────────────────── 曲线 ─────────────────────────

    val Standard: Easing = FastOutSlowInEasing
    val Enter: Easing = LinearOutSlowInEasing
    val Exit: Easing = FastOutLinearInEasing
    val Linear: Easing = LinearEasing

    // ───────────────────────── 弹簧 ─────────────────────────

    /** 轻快且几乎不过冲：按压、按钮缩放。 */
    fun <T> quick(): SpringSpec<T> = spring(dampingRatio = 0.92f, stiffness = 800f)

    /** 标准：列表行、指示器、控制按钮。 */
    fun <T> standard(): SpringSpec<T> = spring(dampingRatio = 0.96f, stiffness = 460f)

    /** 舒缓：大块元素（封面等），临界阻尼，不过冲。 */
    fun <T> gentle(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 300f)

    // ───────────────────────── 补间 ─────────────────────────

    fun <T> spec(
        durationMs: Int = NormalMs,
        easing: Easing = Standard
    ): TweenSpec<T> = tween(durationMillis = durationMs, easing = easing)

    fun <T> enterSpec(durationMs: Int = NormalMs): TweenSpec<T> = spec(durationMs, Enter)

    fun <T> exitSpec(durationMs: Int = ShortMs): TweenSpec<T> = spec(durationMs, Exit)

    // ───────────────────────── 页面转场 ─────────────────────────

    /** 底部 tab 之间的横向切换：只走 1/8 屏宽，配一记短淡入。 */
    fun tabEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { it / 8 },
            animationSpec = spec(PageMs)
        ) + fadeIn(enterSpec(ShortMs))

    fun tabExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { -it / 8 },
            animationSpec = spec(PageExitMs)
        ) + fadeOut(exitSpec(FastMs))

    fun tabPopEnter(): EnterTransition =
        slideInHorizontally(
            initialOffsetX = { -it / 8 },
            animationSpec = spec(PageMs)
        ) + fadeIn(enterSpec(ShortMs))

    fun tabPopExit(): ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { it / 8 },
            animationSpec = spec(PageExitMs)
        ) + fadeOut(exitSpec(FastMs))

    /**
     * 播放页：整页从底部升起 / 落回底部。
     *
     * 刻意**不加淡入淡出**：这页本身完全不透明（自带整屏渐变背景），
     * 淡入只是让整屏多走一遍 alpha 合成，入场那 240ms 里等于每帧多贴一张全屏图层，
     * 是"滑上来时卡一下"的主要开销。纯位移既更顺，也更省。
     */
    fun sheetEnter(): EnterTransition =
        slideInVertically(
            initialOffsetY = { it },
            animationSpec = spec(PageMs)
        )

    fun sheetExit(): ExitTransition =
        slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spec(PageExitMs)
        )

    /** 迷你播放器：贴着底栏升起 / 落下。 */
    fun barEnter(): EnterTransition =
        slideInVertically(
            initialOffsetY = { it },
            animationSpec = spec(NormalMs)
        ) + fadeIn(enterSpec(ShortMs))

    fun barExit(): ExitTransition =
        slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spec(PageExitMs)
        ) + fadeOut(exitSpec(FastMs))

    // ───────────────────────── 列表 / 反馈 ─────────────────────────

    /** 列表错峰入场：每一项比前一项晚这么多毫秒。 */
    const val StaggerStepMs = 18

    /** 只让首屏可见的前几项做错峰入场，滚动时不再反复触发。 */
    const val StaggerMaxItems = 6

    /** 错峰入场的起始下移量（dp），刻意压得很小。 */
    const val StaggerOffsetDp = 8f

    /** 按压时默认的缩小比例。 */
    const val PressedScale = 0.97f
}

/**
 * 按压反馈：按下时轻微缩小，松手弹回。
 * 需要把同一个 [MutableInteractionSource] 交给 clickable / combinedClickable。
 */
@Composable
fun Modifier.pressFeedback(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = Motion.PressedScale
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = Motion.quick(),
        label = "pressFeedback"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 列表错峰入场：淡入 + 从下方轻微上浮。
 * 只在首屏的前 [Motion.StaggerMaxItems] 项生效，避免滚动时反复播放。
 */
@Composable
fun Modifier.staggeredEntry(
    index: Int?,
    initialOffsetY: Float = Motion.StaggerOffsetDp
): Modifier {
    if (index == null || index >= Motion.StaggerMaxItems) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) {
        delay(index * Motion.StaggerStepMs.toLong())
        progress.animateTo(1f, Motion.enterSpec(Motion.NormalMs))
    }
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * initialOffsetY.dp.toPx()
    }
}
