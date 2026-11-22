package com.np.gallery.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOutQuint
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarData
import androidx.compose.ui.semantics.dismiss
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.np.gallery.R
import com.np.gallery.data.OperationKind
import com.np.gallery.data.OperationProgress
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.OperationSnackbar
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Baseline only: system accessibility timeout and focused/hovered controls take priority. */
private const val UNDO_SNACKBAR_MS = 4_000L

/**
 * 여러 항목 파일 작업의 진행 카드(작업명 · 진행 막대 · "12 / 340" · 취소)와
 * 결과 스낵바("N개 이동됨" + 되돌리기)를 화면 하단에 띄운다.
 * 진행 카드는 항목 수와 관계없이 300ms 넘게 걸리는 작업에 나타난다.
 */
@Composable
fun OperationFeedbackHost(vm: GalleryViewModel, modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val progress by vm.operationProgress.collectAsStateWithLifecycle()
    val snackbar by vm.operationSnackbar.collectAsStateWithLifecycle()
    val recentUndo by vm.recentUndo.collectAsStateWithLifecycle()
    val hostState = remember { SnackbarHostState() }

    val accessibility = LocalAccessibilityManager.current
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val holdTimeout by rememberUpdatedState(hovered || focused)
    val current = snackbar
    val message = current?.let { snackbarMessage(it) }
    val undoLabel = stringResource(R.string.core_op_undo)
    LaunchedEffect(current?.id) {
        if (current == null || message == null) return@LaunchedEffect
        val timeout = accessibility?.calculateRecommendedTimeoutMillis(
            originalTimeoutMillis = UNDO_SNACKBAR_MS,
            containsIcons = false, containsText = true, containsControls = current.canUndo
        ) ?: UNDO_SNACKBAR_MS
        val result = coroutineScope {
            val response = async {
                hostState.showSnackbar(
                    message = message,
                    actionLabel = if (current.canUndo) undoLabel else null,
                    withDismissAction = false, // 닫기 버튼은 ResultContent가 직접 그림
                    duration = SnackbarDuration.Indefinite
                )
            }
            var remaining = timeout
            while (!response.isCompleted && remaining > 0) {
                delay(100)
                if (!holdTimeout) remaining -= 100
            }
            if (!response.isCompleted) hostState.currentSnackbarData?.dismiss()
            response.await()
        }
        if (result == SnackbarResult.ActionPerformed) vm.undoLastOperation(current.id)
        else vm.dismissOperationSnackbar(current.id)
    }

    // 진행 카드와 결과 알림을 한 카드로: 카드는 크기만 바뀌고 안의 내용만 교체된다 (Stageshow dynamic-island).
    // SnackbarHostState는 그대로 써서 되돌리기 시간·접근성 시간 연장·포커스 중 유지 규칙을 유지한다.
    val data = hostState.currentSnackbarData
    val running = progress
    val target: FeedbackPhase? = when {
        running != null -> FeedbackPhase.Running(running)
        data != null -> FeedbackPhase.Result(data)
        else -> null
    }
    // 진행이 끝나고 결과가 뜨기까지의 1~2프레임 틈에 카드가 사라졌다 다시 나오지 않게 잠깐 기다린다
    var shown by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (target == null) delay(200)
        shown = target
    }
    // 사라지는 애니메이션 동안 마지막 내용을 유지
    val lastShown = remember { mutableStateOf<FeedbackPhase?>(null) }
    shown?.let { lastShown.value = it }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        if (snackbar == null && progress == null) recentUndo?.let { recent ->
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp) {
                TextButton(onClick = { vm.undoLastOperation(recent.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.recent_undo_until_next))
                }
            }
        }
        AnimatedVisibility(
            visible = shown != null,
            enter = if (reducedMotion) EnterTransition.None else
                fadeIn(tween(160)) + slideInVertically(tween(160)) { 8 },
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(120))
        ) {
            FeedbackCard(
                modifier = Modifier.onFocusChanged { focused = it.hasFocus }.focusGroup().hoverable(hover)
            ) {
                AnimatedContent(
                    targetState = lastShown.value,
                    contentKey = { phase ->
                        when (phase) {
                            is FeedbackPhase.Running -> "running"
                            is FeedbackPhase.Result -> phase.data
                            null -> null
                        }
                    },
                    transitionSpec = {
                        if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                        else (fadeIn(tween(240, delayMillis = 160)) +
                            scaleIn(tween(400, delayMillis = 160, easing = EaseOutQuint), initialScale = 0.88f))
                            .togetherWith(fadeOut(tween(120, easing = EaseIn)) + scaleOut(tween(140, easing = EaseIn), targetScale = 0.88f))
                            // 카드(Surface) 안에서 크기가 바뀌어 배경·그림자가 함께 따라온다
                            .using(SizeTransform { _, _ -> tween(300, easing = EaseOutQuint) })
                    },
                    label = "operationFeedback"
                ) { phase ->
                    when (phase) {
                        is FeedbackPhase.Running -> ProgressContent(phase.progress, onCancel = vm::cancelOperation)
                        is FeedbackPhase.Result -> ResultContent(phase.data)
                        null -> Unit
                    }
                }
            }
        }
    }
}

private sealed interface FeedbackPhase {
    data class Running(val progress: OperationProgress) : FeedbackPhase
    data class Result(val data: SnackbarData) : FeedbackPhase
}

@Composable
private fun FeedbackCard(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
    ) { content() }
}

@Composable
private fun ResultContent(data: SnackbarData) {
    val closeLabel = stringResource(R.string.close)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss(label = closeLabel) { data.dismiss(); true }
            }
    ) {
        Text(
            text = data.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
        )
        data.visuals.actionLabel?.let { label ->
            TextButton(onClick = { data.performAction() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(label, fontWeight = FontWeight.SemiBold)
            }
        }
        IconButton(onClick = { data.dismiss() }) {
            Icon(Icons.Filled.Close, contentDescription = closeLabel)
        }
    }
}

@Composable
private fun ProgressContent(progress: OperationProgress, onCancel: () -> Unit) {
    run {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(progressLabel(progress.kind)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.core_op_progress_count, progress.done, progress.total),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                if (progress.total <= 1) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(
                    progress = { progress.fraction },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            TextButton(
                onClick = onCancel,
                enabled = !progress.cancelling,
                modifier = Modifier.heightIn(min = 48.dp).padding(start = 4.dp)
            ) {
                Text(stringResource(if (progress.cancelling) R.string.core_op_cancelling else R.string.core_op_cancel))
            }
        }
    }
}

private fun progressLabel(kind: OperationKind): Int = when (kind) {
    OperationKind.MOVE -> R.string.core_op_progress_move
    OperationKind.COPY -> R.string.core_op_progress_copy
    OperationKind.TRASH -> R.string.core_op_progress_trash
    OperationKind.RENAME -> R.string.core_op_progress_rename
    OperationKind.UNDO -> R.string.core_op_progress_undo
}

@Composable
private fun snackbarMessage(event: OperationSnackbar): String? = when (event.kind) {
    OperationKind.MOVE ->
        if (event.cancelled) stringResource(R.string.core_op_moved_partial, event.count, event.total)
        else stringResource(R.string.core_op_moved, event.count)
    OperationKind.COPY ->
        if (event.cancelled) stringResource(R.string.core_op_copied_partial, event.count, event.total)
        else stringResource(R.string.core_op_copied, event.count)
    OperationKind.TRASH ->
        if (event.cancelled) stringResource(R.string.core_op_trashed_partial, event.count, event.total)
        else stringResource(R.string.core_op_trashed, event.count)
    OperationKind.UNDO -> when {
        event.cancelled -> stringResource(R.string.core_op_undone_partial, event.count, event.total)
        event.skipped > 0 -> stringResource(R.string.core_op_undone_skipped, event.count, event.skipped)
        else -> stringResource(R.string.core_op_undone, event.count)
    }
    OperationKind.RENAME -> null // 이름 변경은 기존 토스트로 알린다
}

/** 전역 안내 스낵바: vm.messages를 받아 짧게 표시한다. MainActivity 루트에 하나만 둔다. */
@Composable
fun AppMessageHost(vm: GalleryViewModel, modifier: Modifier = Modifier) {
    val hostState = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.messages.collect { text ->
            hostState.currentSnackbarData?.dismiss()
            hostState.showSnackbar(message = text, duration = SnackbarDuration.Short)
        }
    }
    SnackbarHost(hostState, modifier)
}

