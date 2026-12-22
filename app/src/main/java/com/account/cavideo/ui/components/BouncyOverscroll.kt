package com.account.cavideo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * iOS 风格的纵向弹性回弹容器。
 *
 * 拖动阶段同步更新位移（不使用异步 snapTo），松手时如果内容处于拉伸状态，
 * 会消费掉全部纵向速度，并用临界阻尼弹簧平滑回到 0，不会过冲或二次跳动。
 */
@Composable
fun BouncyOverscrollBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = remember { BouncyOverscrollState() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxOffset = with(density) { 220.dp.toPx() }
    val connection = remember(state, scope, maxOffset) {
        BouncyNestedScrollConnection(state, scope, maxOffset)
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Box(
            modifier = modifier
                .clipToBounds()
                .nestedScroll(connection)
                .graphicsLayer { translationY = state.offset },
        ) {
            content()
        }
    }
}

private class BouncyOverscrollState {
    var offset by mutableFloatStateOf(0f)
    var settleJob: Job? = null
    val animator = Animatable(0f)
}

private class BouncyNestedScrollConnection(
    private val state: BouncyOverscrollState,
    private val scope: CoroutineScope,
    private val maxOffset: Float,
) : NestedScrollConnection {

    private fun cancelSettle() {
        state.settleJob?.cancel()
        state.settleJob = null
    }

    private fun rubberBand(raw: Float): Float {
        val distance = abs(raw)
        val damped = maxOffset * (1f - 1f / (distance / maxOffset * 0.55f + 1f))
        return sign(raw) * damped
    }

    private fun inverseRubberBand(damped: Float): Float {
        val distance = abs(damped).coerceAtMost(maxOffset * 0.98f)
        val raw = distance / (0.55f * (1f - distance / maxOffset))
        return sign(damped) * raw
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        cancelSettle()
        val current = state.offset
        if (current == 0f || available.y == 0f) return Offset.Zero
        if (current > 0f && available.y < 0f) {
            val previousRaw = inverseRubberBand(current)
            val raw = previousRaw + available.y
            state.offset = if (raw <= 0f) 0f else rubberBand(raw)
            return Offset(0f, if (raw <= 0f) -previousRaw else available.y)
        }
        if (current < 0f && available.y > 0f) {
            val previousRaw = inverseRubberBand(current)
            val raw = previousRaw + available.y
            state.offset = if (raw >= 0f) 0f else rubberBand(raw)
            return Offset(0f, if (raw >= 0f) -previousRaw else available.y)
        }
        return Offset.Zero
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
        cancelSettle()
        val raw = inverseRubberBand(state.offset) + available.y
        state.offset = rubberBand(raw)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (abs(state.offset) > 0.5f) {
            startSettle()
            // 内容处于拉伸状态时吃掉全部纵向速度，避免列表继续惯性滑动造成跳动
            return available
        }
        if (state.offset != 0f) state.offset = 0f
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // 惯性滑动撞到边缘：只在尚未回弹时做一次轻微拉伸再归零，不叠加第二次动画
        if (state.settleJob?.isActive != true && abs(state.offset) <= 0.5f && abs(available.y) > 50f) {
            val kick = (available.y / 36f).coerceIn(-maxOffset * 0.28f, maxOffset * 0.28f)
            state.offset = kick
            startSettle()
        }
        return Velocity.Zero
    }

    private fun startSettle() {
        cancelSettle()
        state.settleJob = scope.launch {
            state.animator.snapTo(state.offset)
            state.animator.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) {
                state.offset = value
            }
            state.offset = 0f
        }
    }
}
