package com.bilimusic.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 拖动或框选时，手指靠近滚动区域上下边缘就按距离变速滚动。
 *
 * pointerY 与 viewport 必须使用同一坐标系（本项目的 boundsInRoot）。
 * scroll 返回 scrollBy 实际消费的像素；进入热区后每帧都回调 onScrollConsumed，
 * 调用方只按消费量调整拖拽偏移。滚到尽头时消费量为 0，不能仍按固定值偏移。
 */
@Composable
internal fun EdgeAutoScrollEffect(
    active: Boolean,
    pointerY: () -> Float?,
    viewport: () -> Rect,
    scroll: suspend (Float) -> Float,
    onScrollConsumed: (Float) -> Unit,
    zone: Dp = 56.dp,
    maxSpeed: Dp = 700.dp,
) {
    val density = LocalDensity.current
    val pointerState = rememberUpdatedState(pointerY)
    val viewportState = rememberUpdatedState(viewport)
    val scrollState = rememberUpdatedState(scroll)
    val consumedState = rememberUpdatedState(onScrollConsumed)

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        val zonePx = with(density) { zone.toPx() }
        val maxSpeedPx = with(density) { maxSpeed.toPx() }
        var previousFrame = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val dt = ((frame - previousFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
            previousFrame = frame
            val vp = viewportState.value()
            val y = pointerState.value() ?: continue
            val velocity = edgeAutoScrollVelocity(y, vp, zonePx, maxSpeedPx)
            if (velocity == 0f) continue
            val consumed = scrollState.value(velocity * dt)
            consumedState.value(consumed)
        }
    }
}

internal fun edgeAutoScrollSpeedPxPerSec(
    distanceToEdgePx: Float,
    zonePx: Float,
    maxSpeedPxPerSec: Float,
): Float {
    if (zonePx <= 0f || maxSpeedPxPerSec <= 0f) return 0f
    val depth = (1f - distanceToEdgePx / zonePx).coerceIn(0f, 1f)
    return maxSpeedPxPerSec * depth * depth
}

/** 正数向下滚（内容上移，看后面的项），负数向上滚；0 表示不在热区。 */
internal fun edgeAutoScrollVelocity(
    pointerY: Float,
    viewport: Rect,
    zonePx: Float,
    maxSpeedPxPerSec: Float,
): Float {
    if (viewport.height <= 0f || zonePx <= 0f) return 0f
    if (pointerY < viewport.top || pointerY > viewport.bottom) return 0f
    val distanceToTop = pointerY - viewport.top
    val distanceToBottom = viewport.bottom - pointerY
    return when {
        distanceToTop < zonePx -> -edgeAutoScrollSpeedPxPerSec(distanceToTop, zonePx, maxSpeedPxPerSec)
        distanceToBottom < zonePx -> edgeAutoScrollSpeedPxPerSec(distanceToBottom, zonePx, maxSpeedPxPerSec)
        else -> 0f
    }
}
