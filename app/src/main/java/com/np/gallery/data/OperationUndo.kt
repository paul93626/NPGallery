package com.np.gallery.data

import android.net.Uri
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.MediaItem
import com.np.gallery.model.TrashBatchResult

/** 이동한 파일 1건: [item]은 이동 전 항목, [currentPath]는 이동 결과 경로. */
data class MovedFile(val item: MediaItem, val originalPath: String, val currentPath: String)

/** 이동한 폴더 1건. */
data class MovedFolder(val originalPath: String, val currentPath: String)

/** 폴더 복사 1건: 되돌리기는 [createdFiles]만 지우고 빈 폴더를 정리한다(복사 뒤 사용자가 넣은 파일은 남긴다). */
data class CopiedFolder(val sourcePath: String, val destPath: String, val createdFiles: List<String>)

/** 폴더 복사 결과. [successCount]는 기존 copyFolders()의 반환값과 같다. */
data class FolderCopyResult(val successCount: Int, val copies: List<CopiedFolder>)

/** 가장 최근 작업을 되돌리는 데 필요한 기록. 한 번에 하나만 보관한다. */
sealed class UndoRecord {
    abstract val count: Int

    data class Move(val files: List<MovedFile>, val folders: List<MovedFolder>) : UndoRecord() {
        override val count: Int get() = files.size + folders.size
    }

    data class Copy(val files: List<String>, val folders: List<CopiedFolder>) : UndoRecord() {
        override val count: Int get() = files.size + folders.size
    }

    /** 앱 휴지통(.np_gallery_trash)으로 옮긴 파일들의 휴지통 경로. */
    data class AppTrash(val trashPaths: List<String>) : UndoRecord() {
        override val count: Int get() = trashPaths.size
    }

    /** 시스템 휴지통(MediaStore IS_TRASHED)으로 보낸 Uri들. 복원은 사용자 승인 창을 거친다. */
    data class SystemTrash(val uris: List<Uri>) : UndoRecord() {
        override val count: Int get() = uris.size
    }
}

/** 작업 결과로부터 되돌리기 기록을 만든다. 성공한 항목만 담으며, 담을 것이 없으면 null. */
object UndoRecords {

    fun forMove(media: BatchOperationResult<MediaItem>?, folders: BatchOperationResult<String>?): UndoRecord.Move? {
        val files = media?.results.orEmpty().mapNotNull { r ->
            val target = r.targetPath
            // 원래 경로를 모르면 되돌릴 자리도 모른다
            if (r.isSuccess && target != null && r.item.fullPath.isNotBlank()) MovedFile(r.item, r.item.fullPath, target) else null
        }
        val dirs = folders?.results.orEmpty().mapNotNull { r ->
            val target = r.targetPath
            if (r.isSuccess && target != null) MovedFolder(r.item, target) else null
        }
        return if (files.isEmpty() && dirs.isEmpty()) null else UndoRecord.Move(files, dirs)
    }

    fun forCopy(media: BatchOperationResult<MediaItem>?, folders: FolderCopyResult?): UndoRecord.Copy? {
        val files = media?.results.orEmpty().mapNotNull { r -> r.targetPath.takeIf { r.isSuccess } }
        val dirs = folders?.copies.orEmpty()
        return if (files.isEmpty() && dirs.isEmpty()) null else UndoRecord.Copy(files, dirs)
    }

    fun forAppTrash(results: List<TrashBatchResult>): UndoRecord.AppTrash? {
        val paths = results.flatMap { batch -> batch.results.mapNotNull { r -> r.trashPath.takeIf { r.isSuccess } } }
        return if (paths.isEmpty()) null else UndoRecord.AppTrash(paths)
    }
}

/** 이동 되돌리기 계획: 현재 파일이 있고 원래 자리가 비어 있는 항목만 되돌린다. */
data class MoveBackPlan(
    val files: List<MovedFile>,
    val folders: List<MovedFolder>,
    /** 원래 자리에 이미 다른 파일/폴더가 생김 */
    val skippedOccupied: Int,
    /** 이동된 파일/폴더가 그 사이 사라짐 */
    val skippedMissing: Int
) {
    val skipped: Int get() = skippedOccupied + skippedMissing
}

fun planMoveBack(record: UndoRecord.Move, exists: (String) -> Boolean): MoveBackPlan {
    var occupied = 0
    var missing = 0
    fun keep(original: String, current: String): Boolean = when {
        !exists(current) -> { missing++; false }
        exists(original) -> { occupied++; false }
        else -> true
    }
    val files = record.files.filter { keep(it.originalPath, it.currentPath) }
    val folders = record.folders.filter { keep(it.originalPath, it.currentPath) }
    return MoveBackPlan(files, folders, occupied, missing)
}

/** 되돌리기 결과: [restored]개 되돌림, [skipped]개 건너뜀(자리 점유·파일 없음·실패). */
data class UndoOutcome(val restored: Int, val skipped: Int)
