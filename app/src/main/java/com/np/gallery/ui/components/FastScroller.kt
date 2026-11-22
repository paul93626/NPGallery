package com.np.gallery.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// 그리드 오른쪽 가장자리 드래그 스크롤바. 항목이 화면 3개 분량보다 많을 때만 표시한다.
// 드래그 중에는 label()(화면 맨 위 미디어의 날짜)을 썸 왼쪽 말풍선으로 보여준다. null이면 말풍선 없음.
@Composable
fun FastScroller(
    gridState: LazyGridState,
    label: () -> String?,
    modifier: Modifier = Modifier
) {
    // layoutInfo는 스크롤 프레임마다 바뀌므로 derivedStateOf로 "길이 조건"이 바뀔 때만 재구성한다
    val longEnough by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            info.totalItemsCount > 0 && info.totalItemsCount > info.visibleItemsInfo.size * 3
        }
    }
    if (!longEnough) return

    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    var trackPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    val active = gridState.isScrollInProgress || dragging

    // 스크롤/드래그가 멈추고 1.2초 뒤에 숨김
    LaunchedEffect(active) {
        if (active) visible = true else { delay(1200); visible = false }
    }
    val fade by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(durationMillis = 250),
        label = "fastScrollerFade"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(24.dp)
            .alpha(fade)
            .onSizeChanged { trackPx = it.height }
            // 보일 때만 드래그를 받는다. 숨겨진 동안 오른쪽 띠에서 시작한 스와이프는 그리드 스크롤로 통과
            .pointerInput(visible) {
                if (!visible) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false }
                ) { change, _ ->
                    change.consume()
                    val fraction = (change.position.y / trackPx.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val target = (fraction * (gridState.layoutInfo.totalItemsCount - 1)).roundToInt()
                    scrollJob?.cancel()
                    scrollJob = scope.launch { gridState.scrollToItem(target) }
                }
            }
    ) {
        // 썸 행 (24dp 폭 = 터치 영역, 썸 자체는 6dp x 48dp)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset {
                    val first = gridState.firstVisibleItemIndex
                    val count = gridState.layoutInfo.totalItemsCount
                    val fraction = first.toFloat() / (count - 1).coerceAtLeast(1)
                    val travel = (trackPx - 48.dp.toPx()).coerceAtLeast(0f)
                    IntOffset(0, (fraction * travel).roundToInt())
                }
                .size(width = 24.dp, height = 48.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(width = 6.dp, height = 48.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
            )
            if (dragging) {
                label()?.let { text ->
                    Surface(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .wrapContentWidth(unbounded = true)
                            .offset(x = (-19).dp),
                        shape = RoundedCornerShape(8.dp),
                        tonalElevation = 3.dp
                    ) {
                        // 날짜가 바뀔 때만 위로 굴러가며 교체 (같은 날짜 안에서는 움직이지 않음)
                        androidx.compose.animation.AnimatedContent(
                            targetState = text,
                            transitionSpec = {
                                if (reduced) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                else (androidx.compose.animation.slideInVertically(tween(120)) { it / 2 } + androidx.compose.animation.fadeIn(tween(120)))
                                    .togetherWith(androidx.compose.animation.slideOutVertically(tween(120)) { -it / 2 } + androidx.compose.animation.fadeOut(tween(90)))
                            },
                            label = "scrollerDate"
                        ) { shown ->
                            Text(
                                shown,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
