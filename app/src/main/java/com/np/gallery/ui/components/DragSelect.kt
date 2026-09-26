package com.np.gallery.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 드래그 범위 선택 결과 (Google 포토 방식).
 * 시작~현재 인덱스의 연속 구간을 [initialSelection]에 더하거나(선택) 빼서(해제) 돌려준다.
 * 매번 드래그 시작 시점의 선택에서 다시 계산하므로 되돌아가면 구간이 줄고, 기존 선택은 유지된다.
 * 인덱스는 목록 범위로 잘라낸다.
 */
fun dragSelectResult(
    orderedIds: List<Long>,
    startIndex: Int,
    currentIndex: Int,
    initialSelection: Set<Long>,
    deselect: Boolean
): Set<Long> {
    if (orderedIds.isEmpty()) return initialSelection
    val last = orderedIds.lastIndex
    val a = startIndex.coerceIn(0, last)
    val b = currentIndex.coerceIn(0, last)
    val range = orderedIds.subList(minOf(a, b), maxOf(a, b) + 1)
    return if (deselect) initialSelection - range.toSet() else initialSelection + range
}

/**
 * 가장자리 자동 스크롤 양(px/프레임). 위쪽 가장자리면 음수, 아래쪽이면 양수, 가장자리에 가까울수록 크다.
 * 그리드 밖으로 나가면 최대값.
 */
fun dragSelectAutoScrollDelta(
    pointerY: Float,
    viewportHeight: Float,
    thresholdPx: Float,
    maxSpeedPx: Float
): Float {
    if (thresholdPx <= 0f || viewportHeight <= 0f) return 0f
    // 그리드가 아주 낮으면 위/아래 영역이 겹치지 않게 절반으로 제한
    val t = minOf(thresholdPx, viewportHeight / 2f)
    return when {
        pointerY < t -> -maxSpeedPx * ((t - pointerY) / t).coerceIn(0f, 1f)
        pointerY > viewportHeight - t -> maxSpeedPx * ((pointerY - (viewportHeight - t)) / t).coerceIn(0f, 1f)
        else -> 0f
    }
}

/**
 * 드래그 선택 진행 상태. 포인터 코루틴에서만 읽고 쓰는 일반 필드라
 * 드래그 중 그리드가 불필요하게 재구성되지 않는다.
 */
@Stable
class DragSelectState internal constructor(
    internal val gridState: LazyGridState,
    private val scope: CoroutineScope
) {
    internal var enabled = false
    internal var orderedIds: List<Long> = emptyList()
    internal var indexById: Map<Long, Int> = emptyMap()
    internal var keyToId: (Any) -> Long? = { null }
    internal var currentSelection: () -> Set<Long> = { emptySet() }
    internal var onSelectionChange: (Set<Long>) -> Unit = {}
    internal var onRangeGrow: () -> Unit = {}
    internal var thresholdPx = 0f
    internal var maxSpeedPx = 0f

    private var startIndex = -1
    private var lastIndex = -1
    private var initial: Set<Long> = emptySet()
    private var deselect = false
    private var lastRangeSize = 1
    private var pointer: Offset? = null
    private var autoScrollDelta = 0f
    private var autoScrollJob: Job? = null

    /** 시작 셀을 벗어나 선택을 한 번 바꾼 뒤부터 true (그 전엔 셀의 롱클릭 처리를 방해하지 않음) */
    internal var active = false
        private set

    internal fun itemIdAt(pos: Offset): Long? {
        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            pos.x >= info.offset.x && pos.x < info.offset.x + info.size.width &&
                pos.y >= info.offset.y && pos.y < info.offset.y + info.size.height
        } ?: return null
        return keyToId(hit.key)
    }

    internal fun begin(startId: Long, selectionAtDown: Set<Long>, pos: Offset): Boolean {
        val idx = indexById[startId] ?: return false
        startIndex = idx
        lastIndex = idx
        initial = selectionAtDown
        // 이미 선택된 항목에서 시작하면 구간 해제
        deselect = startId in selectionAtDown
        lastRangeSize = 1
        active = false
        pointer = pos
        return true
    }

    internal fun update(pos: Offset, viewportHeight: Float) {
        if (startIndex < 0) return
        pointer = pos
        autoScrollDelta = dragSelectAutoScrollDelta(pos.y, viewportHeight, thresholdPx, maxSpeedPx)
        if (autoScrollDelta != 0f && autoScrollJob?.isActive != true) {
            autoScrollJob = scope.launch {
                while (autoScrollDelta != 0f && startIndex >= 0) {
                    gridState.scrollBy(autoScrollDelta)
                    withFrameNanos { }
                    // 손가락은 멈춰 있어도 아래 항목이 바뀌므로 다시 판정
                    refresh()
                }
            }
        }
        refresh()
    }

    private fun refresh() {
        val pos = pointer ?: return
        if (startIndex < 0) return
        val id = itemIdAt(pos) ?: return // 간격·헤더·폴더 위에서는 마지막 구간 유지
        val idx = indexById[id] ?: return
        if (idx == lastIndex) return
        if (!active && idx == startIndex) return
        active = true
        lastIndex = idx
        onSelectionChange(dragSelectResult(orderedIds, startIndex, idx, initial, deselect))
        val size = abs(idx - startIndex) + 1
        if (size > lastRangeSize) onRangeGrow()
        lastRangeSize = size
    }

    internal fun end() {
        startIndex = -1
        lastIndex = -1
        active = false
        pointer = null
        autoScrollDelta = 0f
        autoScrollJob?.cancel()
        autoScrollJob = null
    }
}

@Composable
fun rememberDragSelectState(gridState: LazyGridState): DragSelectState {
    val scope = rememberCoroutineScope()
    return remember(gridState, scope) { DragSelectState(gridState, scope) }
}

/**
 * 미디어 그리드에 롱프레스 후 드래그 범위 선택을 붙인다. [state]를 만든 LazyVerticalGrid의 modifier에 적용.
 * 셀의 롱클릭(선택 모드 진입/토글)은 그대로 두고, 손을 떼지 않고 다른 셀로 움직이면 이어서 범위를 선택한다.
 * Initial 패스로 먼저 관찰만 하다가 범위 선택이 시작된 뒤에만 이벤트를 소비하므로 일반 스크롤·탭은 그대로 동작한다.
 *
 * @param orderedIds 미디어 표시 순서 (헤더·폴더 제외). 범위는 이 순서 기준.
 * @param selection 현재 선택 (누르는 순간 값을 드래그 시작 선택으로 쓴다)
 * @param keyToId 그리드 아이템 key → 미디어 id. 선택 대상이 아니면 null.
 */
@Composable
fun Modifier.dragSelect(
    state: DragSelectState,
    orderedIds: List<Long>,
    selection: () -> Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    enabled: Boolean = true,
    keyToId: (Any) -> Long? = { it as? Long }
): Modifier {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val indexById = remember(orderedIds) {
        HashMap<Long, Int>(orderedIds.size * 2).apply { orderedIds.forEachIndexed { i, id -> put(id, i) } }
    }
    SideEffect {
        state.enabled = enabled
        state.orderedIds = orderedIds
        state.indexById = indexById
        state.keyToId = keyToId
        state.currentSelection = selection
        state.onSelectionChange = onSelectionChange
        state.onRangeGrow = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        state.thresholdPx = with(density) { 64.dp.toPx() }
        state.maxSpeedPx = with(density) { 20.dp.toPx() }
    }
    return this.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!state.enabled) return@awaitEachGesture
            val startId = state.itemIdAt(down.position) ?: return@awaitEachGesture
            val selectionAtDown = state.currentSelection()
            // 롱프레스 대기: 떼거나, 슬롭 이상 움직이거나(=스크롤), 두 손가락이면 포기
            val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || ev.changes.count { it.pressed } > 1 ||
                        (c.position - down.position).getDistance() > viewConfiguration.touchSlop
                    ) break
                }
                true
            }
            if (cancelled != null) return@awaitEachGesture
            if (!state.begin(startId, selectionAtDown, down.position)) return@awaitEachGesture
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) {
                        if (state.active) c.consume()
                        break
                    }
                    state.update(c.position, size.height.toFloat())
                    // 범위 선택 중에는 셀·스크롤·핀치가 이 이벤트를 쓰지 않게 소비
                    if (state.active) ev.changes.forEach { it.consume() }
                }
            } finally {
                state.end()
            }
        }
    }
}
