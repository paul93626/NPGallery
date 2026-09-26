package com.np.gallery.model

import android.content.IntentSender
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * 미디어 파일/폴더 작업의 상태 코드
 */
enum class ItemOpStatus {
    SUCCESS,
    SKIPPED_SAME_LOCATION,
    COPIED_BUT_SOURCE_NOT_DELETED,
    FAILED_SOURCE_NOT_FOUND,
    FAILED_TARGET_WRITE,
    FAILED_VERIFICATION,
    FAILED_MEDIASTORE_REGISTRATION,
    FAILED_PERMISSION_DENIED,
    FAILED_MANIFEST_SAVE,
    FAILED_UNKNOWN
}

/**
 * 개별 항목 작업 결과
 */
data class ItemOperationResult<T>(
    val item: T,
    val status: ItemOpStatus,
    val targetPath: String? = null,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = status == ItemOpStatus.SUCCESS
}

/**
 * 배치 작업 결과
 */
data class BatchOperationResult<T>(
    val results: List<ItemOperationResult<T>>
) {
    val successCount: Int get() = results.count { it.isSuccess }
    val failureCount: Int get() = results.size - successCount
    val isAllSuccess: Boolean get() = results.isNotEmpty() && results.all { it.isSuccess }
    val failures: List<ItemOperationResult<T>> get() = results.filter { !it.isSuccess }
    val successfulItems: List<T> get() = results.filter { it.isSuccess }.map { it.item }
}

/**
 * 단일 미디어 이동 결과
 */
typealias MoveResult = ItemOperationResult<MediaItem>

/**
 * 단일 미디어 복사 결과
 */
typealias CopyResult = ItemOperationResult<MediaItem>

/**
 * 휴지통 단일 항목 결과
 */
data class TrashItemResult(
    val item: MediaItem,
    val status: ItemOpStatus,
    val trashPath: String? = null,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = status == ItemOpStatus.SUCCESS
}

/**
 * 휴지통 배치 작업 결과
 */
data class TrashBatchResult(
    val results: List<TrashItemResult>
) {
    val successCount: Int get() = results.count { it.isSuccess }
    val failureCount: Int get() = results.size - successCount
    val isAllSuccess: Boolean get() = results.isNotEmpty() && results.all { it.isSuccess }
    val failures: List<TrashItemResult> get() = results.filter { !it.isSuccess }
    val successfulItems: List<MediaItem> get() = results.filter { it.isSuccess }.map { it.item }
}

/**
 * 삭제 승인 작업을 immutable snapshot으로 관리하기 위한 모델 (P1-9)
 */
data class PendingDeleteOperation(
    val id: String = UUID.randomUUID().toString(),
    val uris: List<Uri> = emptyList(),
    val folderPaths: List<String> = emptyList(),
    val mediaItems: List<MediaItem> = emptyList(),
    val isTrash: Boolean = true,
    val timestamp: Long = System.currentTimeMillis(),
    val intentSender: IntentSender? = null
)
