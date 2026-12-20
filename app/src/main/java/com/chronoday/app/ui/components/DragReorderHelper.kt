package com.chronoday.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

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

    val isDragging: Boolean get() = draggedKey != null

    internal fun reset() {
        draggedKey = null
        dragOffsetY = 0f
        workingItems = null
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
 * - 长按后触发触觉反馈并抬起卡片，拖动经过同分组（置顶/非置顶）相邻项时实时平滑交换；
 * - 拖至列表顶部/底部边缘自动滚动，松手后回调 [onCommitOrder] 持久化顺序。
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
    val latestItems by rememberUpdatedState(items)
    val latestKeyOf by rememberUpdatedState(keyOf)
    val latestGroupOf by rememberUpdatedState(groupOf)
    val latestCommit by rememberUpdatedState(onCommitOrder)

    // 拖动至列表上下边缘时自动平滑滚动
    LaunchedEffect(state.draggedKey) {
        while (state.draggedKey != null) {
            val activeKey = state.draggedKey ?: break
            val layoutInfo = state.lazyListState.layoutInfo
            val activeInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
            if (activeInfo != null) {
                val viewportTop = layoutInfo.viewportStartOffset.toFloat()
                val viewportBottom = layoutInfo.viewportEndOffset.toFloat()
                val edgeZone = 140f
                val itemTop = activeInfo.offset + state.dragOffsetY
                val itemBottom = itemTop + activeInfo.size
                val scrollDelta = when {
                    itemTop < viewportTop + edgeZone -> -18f
                    itemBottom > viewportBottom - edgeZone -> 18f
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = state.lazyListState.scrollBy(scrollDelta)
                    if (consumed != 0f) {
                        state.dragOffsetY += consumed
                    }
                }
            }
            delay(16L)
        }
    }

    return this.pointerInput(state.lazyListState) {
        var didMove = false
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
                didMove = false
                state.workingItems = currentList.toList()
                state.draggedKey = hitKey
                state.dragOffsetY = 0f
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            },
            onDrag = { change, dragAmount ->
                val activeKey = state.draggedKey ?: return@detectDragGesturesAfterLongPress
                val list = state.workingItems ?: return@detectDragGesturesAfterLongPress
                change.consume()
                state.dragOffsetY += dragAmount.y

                val visibleItems = state.lazyListState.layoutInfo.visibleItemsInfo
                val currentInfo = visibleItems.firstOrNull { it.key == activeKey }
                    ?: return@detectDragGesturesAfterLongPress
                val currentIndex = list.indexOfFirst { latestKeyOf(it) == activeKey }
                if (currentIndex < 0) return@detectDragGesturesAfterLongPress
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
                }

                if (targetInfo != null) {
                    val targetKey = targetInfo.key as Long
                    val targetIndex = list.indexOfFirst { latestKeyOf(it) == targetKey }
                    if (targetIndex >= 0 && targetIndex != currentIndex) {
                        val mutable = list.toMutableList()
                        val moved = mutable.removeAt(currentIndex)
                        mutable.add(targetIndex, moved)
                        state.workingItems = mutable
                        state.dragOffsetY += (currentInfo.offset - targetInfo.offset).toFloat()
                        didMove = true
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            },
            onDragEnd = {
                val finalOrder = state.workingItems?.map(latestKeyOf)
                state.reset()
                if (didMove && !finalOrder.isNullOrEmpty()) {
                    latestCommit(finalOrder)
                }
            },
            onDragCancel = {
                val finalOrder = state.workingItems?.map(latestKeyOf)
                state.reset()
                if (didMove && !finalOrder.isNullOrEmpty()) {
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
