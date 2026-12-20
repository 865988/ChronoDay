package com.chronoday.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * 将局部（筛选后）列表的新顺序无损合并回完整列表顺序中。
 */
fun mergeReorderedSubset(allIds: List<Long>, reorderedVisibleIds: List<Long>): List<Long> {
    if (reorderedVisibleIds.size <= 1) return allIds
    val visibleSet = reorderedVisibleIds.toSet()
    val iter = reorderedVisibleIds.iterator()
    return allIds.map { id ->
        if (id in visibleSet && iter.hasNext()) iter.next() else id
    }
}

class LongPressDragReorderState<T>(
    val lazyListState: LazyListState
) {
    var draggedKey by mutableStateOf<Long?>(null)
        internal set
    var dragOffsetY by mutableFloatStateOf(0f)
        internal set
    var workingItems by mutableStateOf<List<T>?>(null)
        internal set
    internal var pointerY by mutableFloatStateOf(0f)
    internal var hasDragged by mutableStateOf(false)
    internal var lastDragDir by mutableIntStateOf(0) // -1 = 向上拖, 1 = 向下拖, 0 = 未移动
    internal var didMove by mutableStateOf(false)

    val isDragging: Boolean get() = draggedKey != null

    internal fun reset() {
        draggedKey = null
        dragOffsetY = 0f
        workingItems = null
        pointerY = 0f
        hasDragged = false
        lastDragDir = 0
        didMove = false
    }
}

@Composable
fun <T> rememberLongPressDragReorderState(
    lazyListState: LazyListState
): LongPressDragReorderState<T> {
    return remember(lazyListState) { LongPressDragReorderState(lazyListState) }
}

/**
 * 为 LazyColumn 添加「长按后拖动排序」手势：
 * - 普通点按/子控件点击完全不受影响，绝不触发换位；
 * - 长按静止时不触发自动滚屏，仅当手指实际拖动并接近列表上下边缘且该方向仍可滚动时才平滑滚屏；
 * - 拖动经过同分组（置顶/非置顶）相邻项时实时平滑交换，松手后回调 [onCommitOrder] 持久化顺序。
 */
@Composable
fun <T> Modifier.longPressDragReorder(
    state: LongPressDragReorderState<T>,
    items: List<T>,
    keyOf: (T) -> Long,
    groupOf: (T) -> Boolean,
    onCommitOrder: (List<Long>) -> Unit
): Modifier {
    val view = LocalView.current
    val density = LocalDensity.current
    val edgeZonePx = remember(density) { with(density) { 56.dp.toPx() } }
    val dragStartSlopPx = remember(density) { with(density) { 6.dp.toPx() } }

    val latestItems by rememberUpdatedState(items)
    val latestKeyOf by rememberUpdatedState(keyOf)
    val latestGroupOf by rememberUpdatedState(groupOf)
    val latestCommit by rememberUpdatedState(onCommitOrder)

    fun trySwapIfNeeded(): Boolean {
        val activeKey = state.draggedKey ?: return false
        val list = state.workingItems ?: return false
        val visibleItems = state.lazyListState.layoutInfo.visibleItemsInfo
        val currentInfo = visibleItems.firstOrNull { it.key == activeKey } ?: return false
        val currentIndex = list.indexOfFirst { latestKeyOf(it) == activeKey }
        if (currentIndex < 0) return false
        val activeGroup = latestGroupOf(list[currentIndex])

        val draggedCenterY = currentInfo.offset + currentInfo.size / 2f + state.dragOffsetY
        val targetInfo = visibleItems.firstOrNull { info ->
            val candidateKey = info.key as? Long ?: return@firstOrNull false
            if (candidateKey == activeKey) return@firstOrNull false
            val candidateIdx = list.indexOfFirst { latestKeyOf(it) == candidateKey }
            if (candidateIdx < 0 || latestGroupOf(list[candidateIdx]) != activeGroup) {
                return@firstOrNull false
            }
            draggedCenterY >= info.offset && draggedCenterY <= info.offset + info.size
        } ?: return false

        val targetKey = targetInfo.key as Long
        val targetIndex = list.indexOfFirst { latestKeyOf(it) == targetKey }
        if (targetIndex >= 0 && targetIndex != currentIndex) {
            val mutable = list.toMutableList()
            val moved = mutable.removeAt(currentIndex)
            mutable.add(targetIndex, moved)
            state.workingItems = mutable
            state.dragOffsetY += (currentInfo.offset - targetInfo.offset).toFloat()
            state.didMove = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            return true
        }
        return false
    }

    // 仅在手指实际拖动并靠近列表上下边缘时平滑自动滚动
    LaunchedEffect(state.draggedKey) {
        while (state.draggedKey != null) {
            if (state.hasDragged) {
                val layoutInfo = state.lazyListState.layoutInfo
                val viewportTop = layoutInfo.viewportStartOffset.toFloat()
                val viewportBottom = layoutInfo.viewportEndOffset.toFloat()
                val fingerY = state.pointerY

                val scrollDelta = when {
                    fingerY < viewportTop + edgeZonePx &&
                        state.lastDragDir <= 0 &&
                        state.lazyListState.canScrollBackward -> -16f
                    fingerY > viewportBottom - edgeZonePx &&
                        state.lastDragDir >= 0 &&
                        state.lazyListState.canScrollForward -> 16f
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = state.lazyListState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        state.dragOffsetY += consumed
                        trySwapIfNeeded()
                    }
                }
            }
            delay(16L)
        }
    }

    return this.pointerInput(state.lazyListState) {
        var accumulatedDragAbsY = 0f
        detectDragGesturesAfterLongPress(
            onDragStart = { startOffset ->
                val currentList = latestItems
                if (currentList.size <= 1) return@detectDragGesturesAfterLongPress
                val keySet = currentList.map(latestKeyOf).toSet()
                val hit = state.lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    val k = info.key as? Long
                    k != null && k in keySet && startOffset.y.toInt() in info.offset..(info.offset + info.size)
                } ?: return@detectDragGesturesAfterLongPress
                val hitKey = hit.key as? Long ?: return@detectDragGesturesAfterLongPress
                accumulatedDragAbsY = 0f
                state.workingItems = currentList.toList()
                state.draggedKey = hitKey
                state.dragOffsetY = 0f
                state.pointerY = startOffset.y
                state.hasDragged = false
                state.lastDragDir = 0
                state.didMove = false
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            },
            onDrag = { change, dragAmount ->
                if (state.draggedKey == null) return@detectDragGesturesAfterLongPress
                change.consume()
                state.pointerY = change.position.y
                state.dragOffsetY += dragAmount.y
                accumulatedDragAbsY += abs(dragAmount.y)
                if (accumulatedDragAbsY >= dragStartSlopPx) {
                    state.hasDragged = true
                }
                if (dragAmount.y < -0.5f) {
                    state.lastDragDir = -1
                } else if (dragAmount.y > 0.5f) {
                    state.lastDragDir = 1
                }
                trySwapIfNeeded()
            },
            onDragEnd = {
                val moved = state.didMove
                val finalOrder = state.workingItems?.map(latestKeyOf)
                state.reset()
                if (moved && !finalOrder.isNullOrEmpty()) {
                    latestCommit(finalOrder)
                }
            },
            onDragCancel = {
                val moved = state.didMove
                val finalOrder = state.workingItems?.map(latestKeyOf)
                state.reset()
                if (moved && !finalOrder.isNullOrEmpty()) {
                    latestCommit(finalOrder)
                }
            }
        )
    }
}

/**
 * 为处于拖拽状态的卡片提供平滑位移、轻度放大与层级提升效果。
 */
fun Modifier.draggedItemVisual(isDragging: Boolean, dragOffsetY: Float): Modifier {
    if (!isDragging) return this
    return this
        .zIndex(10f)
        .graphicsLayer {
            translationY = dragOffsetY
            scaleX = 1.025f
            scaleY = 1.025f
            shadowElevation = 18f
            alpha = 0.96f
        }
}
