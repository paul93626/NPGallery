package com.np.gallery.data

import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** 진행률/되돌리기 스낵바에 표시하는 작업 종류. */
enum class OperationKind { MOVE, COPY, TRASH, RENAME, UNDO }

/** 진행 중인 여러 항목 작업의 상태 (ViewModel이 StateFlow로 노출). */
data class OperationProgress(
    val kind: OperationKind,
    val done: Int,
    val total: Int,
    val cancelling: Boolean = false
) {
    val fraction: Float get() = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
}

/** 협조적 취소로 중단된 단일 작업(폴더 이름 변경 등)의 실패 사유. 코루틴 취소와 섞이지 않게 CancellationException이 아니다. */
class OperationCancelledException(message: String?) : Exception(message)

/**
 * 여러 항목 작업의 협조적 취소 토큰 + 진행 보고.
 *
 * 취소는 "다음 항목을 시작하기 전"에만 확인한다. 처리 중인 파일은 [safeTransferFile]의 모든 단계를 끝까지 거치므로
 * 반쯤 옮겨진 파일이 남지 않는다. (코루틴 Job 취소를 쓰지 않는 이유: 등록 대기 중에 끊기면 원본 삭제 여부가 불확실해진다)
 *
 * @param total 진행률 분모. 폴더 작업은 폴더 안 파일 수로 센다.
 * @param onProgress (처리한 수, 전체) — 작업 스레드(IO)에서 호출된다.
 */
class OperationControl(
    val total: Int,
    private val onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
) {
    private val cancelled = AtomicBoolean(false)
    private val done = AtomicInteger(0)

    val isCancelled: Boolean get() = cancelled.get()
    val doneCount: Int get() = done.get()

    /** 취소로 일부만 처리하고 끝났는지 (마지막 항목 처리 중에 취소를 눌렀으면 전부 처리된 것이라 false). */
    val stoppedEarly: Boolean get() = isCancelled && doneCount < total

    fun cancel() {
        cancelled.set(true)
    }

    /** 항목 [n]개 처리 완료(성공/실패 무관). */
    fun advance(n: Int = 1) {
        if (n > 0) onProgress(done.addAndGet(n), total)
    }
}

/**
 * 항목 반복을 취소 가능하게 감싼다. 루프 본문이 한 항목을 끝내고(continue 포함) 다음 hasNext()가 불릴 때
 * 진행을 1 올리고, 취소됐으면 다음 항목을 내주지 않는다. [control]이 null이면 원래 목록을 그대로 쓴다.
 */
internal fun <T> List<T>.cancellable(control: OperationControl?): Iterable<T> =
    if (control == null) this else Iterable { CancellableIterator(this, control) }

private class CancellableIterator<T>(
    private val list: List<T>,
    private val control: OperationControl
) : Iterator<T> {
    private var nextIndex = 0
    private var counted = 0

    override fun hasNext(): Boolean {
        if (counted < nextIndex) {
            control.advance(nextIndex - counted)
            counted = nextIndex
        }
        return nextIndex < list.size && !control.isCancelled
    }

    override fun next(): T {
        if (nextIndex >= list.size) throw NoSuchElementException()
        return list[nextIndex++]
    }
}

/** 깜빡임 방지: 이보다 적은 항목의 작업은 진행 카드를 띄우지 않는다. */
const val PROGRESS_MIN_ITEMS = 1

/** 깜빡임 방지: 이 시간 안에 끝나는 작업은 진행 카드를 띄우지 않는다. */
const val PROGRESS_SHOW_DELAY_MS = 300L

fun shouldTrackProgress(total: Int): Boolean = total >= PROGRESS_MIN_ITEMS

/** 폴더들 안의 파일 수 합계 (폴더 작업 진행률 분모). */
internal fun countFilesInFolders(folderPaths: List<String>): Int =
    folderPaths.sumOf { path ->
        val dir = File(path)
        if (dir.isDirectory) dir.walkTopDown().count { it.isFile } else 0
    }

/** [root] 아래의 빈 폴더를 아래에서 위로 지운다([root] 포함). 파일이 남은 폴더는 건드리지 않는다. */
internal fun removeEmptyDirsBottomUp(root: File) {
    if (!root.isDirectory) return
    root.listFiles()?.forEach { if (it.isDirectory) removeEmptyDirsBottomUp(it) }
    if (root.listFiles()?.isEmpty() == true) root.delete()
}

