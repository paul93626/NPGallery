package com.np.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.collectAsState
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
import com.np.gallery.R
import com.np.gallery.data.OperationKind
import com.np.gallery.data.OperationProgress
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.OperationSnackbar
import kotlinx.coroutines.withTimeoutOrNull

/** 되돌리기 스낵바 표시 시간. SnackbarDuration.Short는 접근성 설정에 따라 늘어나서 직접 잰다. */
private const val UNDO_SNACKBAR_MS = 4_000L

/**
 * 여러 항목 파일 작업의 진행 카드(작업명 · 진행 막대 · "12 / 340" · 취소)와
 * 결과 스낵바("N개 이동됨" + 되돌리기)를 화면 하단에 띄운다.
 * 진행 카드는 5개 이상이고 300ms 넘게 걸리는 작업에만 나타난다(ViewModel이 거름).
 */
@Composable
fun OperationFeedbackHost(vm: GalleryViewModel, modifier: Modifier = Modifier) {
    val progress by vm.operationProgress.collectAsState()
    val snackbar by vm.operationSnackbar.collectAsState()
    val hostState = remember { SnackbarHostState() }

    val current = snackbar
    val message = current?.let { snackbarMessage(it) }
    val undoLabel = stringResource(R.string.core_op_undo)
    LaunchedEffect(current?.id) {
        if (current == null || message == null) return@LaunchedEffect
        // 시간이 지나면 showSnackbar 코루틴이 취소되며 스낵바도 닫힌다
        val result = withTimeoutOrNull(UNDO_SNACKBAR_MS) {
            hostState.showSnackbar(
                message = message,
                actionLabel = if (current.canUndo) undoLabel else null,
                duration = SnackbarDuration.Indefinite
            )
        }
        if (result == SnackbarResult.ActionPerformed) vm.undoLastOperation(current.id)
        else vm.dismissOperationSnackbar(current.id)
    }

    // 사라지는 애니메이션 동안 마지막 값을 유지
    val lastProgress = remember { mutableStateOf<OperationProgress?>(null) }
    if (progress != null) lastProgress.value = progress

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        SnackbarHost(hostState)
        AnimatedVisibility(
            visible = progress != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            lastProgress.value?.let { p -> OperationProgressCard(p, onCancel = vm::cancelOperation) }
        }
    }
}

@Composable
private fun OperationProgressCard(progress: OperationProgress, onCancel: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
    ) {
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
                LinearProgressIndicator(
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
