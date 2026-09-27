package com.np.gallery.data

import android.content.Context
import android.net.Uri
import com.np.gallery.R
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.CopyResult
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.ItemOperationResult
import com.np.gallery.model.MediaConstants
import com.np.gallery.model.MediaItem
import com.np.gallery.model.MoveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 파일/폴더 이동·복사·이름 변경과 .nomedia 숨김 처리 (MediaRepository가 위임).
 * 파일 한 건을 옮기거나 복사하는 절차는 모두 [safeTransferFile]을 거친다.
 */
internal class MediaFileOperations(
    private val repo: MediaRepository,
    private val appContext: Context,
    private val mediaStore: MediaStoreSync
) {

    private data class FileSnapshot(
        val relativePath: String,
        val sourceFile: File,
        val size: Long
    )

    // =============================================================================================
    // 숨김 / 숨김 해제 (.nomedia)
    // =============================================================================================

    fun hideFolder(folderPath: String): Boolean {
        if (folderPath.isBlank()) return false
        return try {
            val dir = java.io.File(folderPath)
            if (!dir.exists()) dir.mkdirs()
            val nomedia = java.io.File(dir, ".nomedia")
            if (!nomedia.exists()) {
                nomedia.createNewFile()
            }
            val cur = repo.getHiddenFolders().toMutableSet()
            cur.add(dir.absolutePath)
            repo.saveHiddenFolders(cur)
            repo.clearFolderHiddenCache()

            android.media.MediaScannerConnection.scanFile(
                appContext,
                arrayOf(nomedia.absolutePath, dir.absolutePath),
                null,
                null
            )
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun unhideFolder(folderPath: String): Boolean {
        if (folderPath.isBlank()) return false
        return try {
            val dir = java.io.File(folderPath)
            val nomedia = java.io.File(dir, ".nomedia")
            if (nomedia.exists()) {
                nomedia.delete()
            }
            val cur = repo.getHiddenFolders().toMutableSet()
            cur.remove(dir.absolutePath)
            repo.saveHiddenFolders(cur)
            repo.clearFolderHiddenCache()

            val filesToScan = dir.listFiles()?.map { it.absolutePath }?.toTypedArray() ?: arrayOf(dir.absolutePath)
            android.media.MediaScannerConnection.scanFile(
                appContext,
                filesToScan,
                null,
                null
            )
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // =============================================================================================
    // 미디어 파일 이동 / 복사
    // =============================================================================================

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 이동합니다.
     * [control]이 취소되면 다음 파일을 시작하기 전에 멈춘다. 시작하지 않은 항목은 결과에 들어가지 않는다.
     */
    suspend fun moveMediaItems(
        items: List<MediaItem>,
        targetDir: File,
        control: OperationControl? = null
    ): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<MoveResult>()

        for (item in items.cancellable(control)) {
            val srcFile = repo.resolveSourceFile(item)
            if (srcFile == null || !srcFile.exists()) {
                results.add(MoveResult(item, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Source file does not exist"))
                continue
            }

            val srcCanonical = try { srcFile.canonicalFile } catch (_: Exception) { srcFile.absoluteFile }
            val targetFileCandidate = File(targetDir, srcFile.name)
            val destCanonical = try { targetFileCandidate.canonicalFile } catch (_: Exception) { targetFileCandidate.absoluteFile }

            if (srcCanonical.path == destCanonical.path) {
                results.add(MoveResult(item, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path))
                continue
            }

            var destFile = File(targetDir, srcFile.name)
            val nameWithoutExt = srcFile.nameWithoutExtension
            val ext = srcFile.extension
            var counter = 1
            fun nextCandidate(): File {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                counter++
                return File(targetDir, newName)
            }
            while (destFile.exists() && (try { destFile.canonicalPath } catch (_: Exception) { destFile.absolutePath }) != srcCanonical.path) {
                destFile = nextCandidate()
            }

            if (try { destFile.canonicalPath } catch (_: Exception) { destFile.absolutePath } == srcCanonical.path) {
                results.add(MoveResult(item, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path))
                continue
            }

            results.add(moveSingleFile(item, srcFile, destFile) { nextCandidate() })
        }

        BatchOperationResult(results)
    }

    /**
     * 되돌리기: 이동했던 파일을 기록된 원래 경로(원래 파일명)로 되돌린다.
     * 호출 전에 [planMoveBack]으로 자리가 빈 항목만 걸러 둔다. 그 사이 자리가 차면 `_1` 접미사로 비켜 간다(덮어쓰지 않음).
     * 결과 항목의 fullPath는 이동 전 위치(=현재 경로), targetPath는 되돌린 경로라서 즐겨찾기 경로 갱신에 그대로 쓸 수 있다.
     */
    suspend fun moveFilesBack(entries: List<MovedFile>, control: OperationControl? = null): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MoveResult>()
        for (entry in entries.cancellable(control)) {
            val srcFile = File(entry.currentPath)
            val item = entry.item.copy(fullPath = srcFile.absolutePath)
            val original = File(entry.originalPath)
            val parent = original.parentFile
            if (!srcFile.exists() || parent == null) {
                results.add(MoveResult(item, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Moved file no longer exists"))
                continue
            }
            if (!parent.exists()) parent.mkdirs()
            val nameWithoutExt = original.nameWithoutExtension
            val ext = original.extension
            var counter = 1
            fun nextCandidate(): File {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                counter++
                return File(parent, newName)
            }
            var destFile = original
            while (destFile.exists()) destFile = nextCandidate()
            results.add(moveSingleFile(item, srcFile, destFile) { nextCandidate() })
        }
        BatchOperationResult(results)
    }

    /** 파일 1건을 [destFile]로 안전 이동(복사→검증→등록→원본 삭제)하고 결과를 돌려준다. */
    private suspend fun moveSingleFile(
        item: MediaItem,
        srcFile: File,
        destFile: File,
        nextCandidate: () -> File
    ): MoveResult {
        val oldUrisToDelete = mutableSetOf<Uri>()
        val outcome = safeTransferFile(
            openSource = { srcFile.inputStream() },
            destination = destFile,
            expectedLength = { srcFile.length() },
            verifyContent = true,
            sourceLastModified = srcFile.lastModified(),
            resolveFinalDestination = { tentative ->
                var d = tentative
                while (d.exists()) d = nextCandidate()
                d
            },
            register = { dest -> mediaStore.scanFileAwait(dest.absolutePath) },
            deleteSource = { newUri ->
                if (item.uri.scheme == "content" && item.uri != newUri) {
                    oldUrisToDelete.add(item.uri)
                }
                val queriedOldUri = mediaStore.queryMediaStoreUriForPath(srcFile.absolutePath)
                if (queriedOldUri != null && queriedOldUri != newUri) {
                    oldUrisToDelete.add(queriedOldUri)
                }

                srcFile.setWritable(true)
                var sourceDeleted = repo.fileDeleteOverride?.invoke(srcFile) ?: srcFile.delete()
                if (!sourceDeleted && oldUrisToDelete.isNotEmpty()) {
                    for (oldUri in oldUrisToDelete) {
                        try {
                            if (appContext.contentResolver.delete(oldUri, null, null) > 0) {
                                sourceDeleted = !srcFile.exists()
                                if (sourceDeleted) break
                            }
                        } catch (_: Exception) {}
                    }
                }
                sourceDeleted
            }
        )

        return when (outcome) {
            is SafeTransferOutcome.WriteFailed ->
                MoveResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = outcome.message)
            SafeTransferOutcome.VerificationFailed ->
                MoveResult(item, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Byte count or SHA-256 mismatch")
            SafeTransferOutcome.RenameFailed ->
                MoveResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to rename partial file to destination")
            is SafeTransferOutcome.RegistrationFailed -> {
                repo.addPendingScanPath(outcome.destination.absolutePath)
                MoveResult(item, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, targetPath = outcome.destination.absolutePath, errorMessage = "MediaStore scan timed out or failed; queued for retry")
            }
            is SafeTransferOutcome.SourceNotDeleted ->
                MoveResult(item, ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, targetPath = outcome.destination.absolutePath, errorMessage = "Target registered but source file could not be deleted")
            is SafeTransferOutcome.Success -> {
                for (oldUri in oldUrisToDelete) {
                    try {
                        appContext.contentResolver.delete(oldUri, null, null)
                    } catch (_: Exception) {}
                }
                mediaStore.deleteOldMediaStoreRecords(srcFile.absolutePath, excludeUri = outcome.uri)
                MoveResult(item, ItemOpStatus.SUCCESS, targetPath = outcome.destination.absolutePath)
            }
        }
    }

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 복사합니다.
     * [control]이 취소되면 다음 파일을 시작하기 전에 멈춘다.
     */
    suspend fun copyMediaItems(
        items: List<MediaItem>,
        targetDir: File,
        control: OperationControl? = null
    ): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<CopyResult>()

        for (item in items.cancellable(control)) {
            val srcFile = repo.resolveSourceFile(item)
            val inputStream = when {
                srcFile != null && srcFile.exists() -> try { srcFile.inputStream() } catch (_: Exception) { null }
                else -> try { appContext.contentResolver.openInputStream(item.uri) } catch (_: Exception) { null }
            }
            if (inputStream == null) {
                results.add(CopyResult(item, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Cannot open input stream for source"))
                continue
            }

            val baseName = item.displayName.ifBlank { srcFile?.name ?: "media_${item.id}" }
            var destFile = File(targetDir, baseName)
            val nameWithoutExt = destFile.nameWithoutExtension
            val ext = destFile.extension
            var counter = 1
            fun nextCandidate(): File {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                counter++
                return File(targetDir, newName)
            }
            while (destFile.exists()) {
                destFile = nextCandidate()
            }

            val outcome = safeTransferFile(
                openSource = { inputStream },
                destination = destFile,
                expectedLength = { bytesCopied ->
                    val expected = if (srcFile != null && srcFile.exists() && srcFile.length() > 0) srcFile.length() else if (item.size > 0) item.size else bytesCopied
                    if (expected > 0) expected else null
                },
                verifyContent = true,
                sourceLastModified = srcFile?.takeIf { it.exists() }?.lastModified()
                    ?: item.dateModified.takeIf { it > 0 }?.times(1000L),
                resolveFinalDestination = { tentative ->
                    var d = tentative
                    while (d.exists()) d = nextCandidate()
                    d
                },
                register = { dest -> mediaStore.scanFileAwait(dest.absolutePath) }
                // 복사이므로 원본 삭제 단계 없음
            )

            val result = when (outcome) {
                is SafeTransferOutcome.WriteFailed ->
                    CopyResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = outcome.message)
                SafeTransferOutcome.VerificationFailed ->
                    CopyResult(item, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Byte count or SHA-256 mismatch")
                SafeTransferOutcome.RenameFailed ->
                    CopyResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to rename partial file to destination")
                is SafeTransferOutcome.RegistrationFailed -> {
                    repo.addPendingScanPath(outcome.destination.absolutePath)
                    CopyResult(item, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, targetPath = outcome.destination.absolutePath, errorMessage = "MediaStore scan timed out or failed; queued for retry")
                }
                is SafeTransferOutcome.Success ->
                    CopyResult(item, ItemOpStatus.SUCCESS, targetPath = outcome.destination.absolutePath)
                // deleteSource를 넘기지 않았으므로 나오지 않는다
                is SafeTransferOutcome.SourceNotDeleted ->
                    CopyResult(item, ItemOpStatus.SUCCESS, targetPath = outcome.destination.absolutePath)
            }
            results.add(result)
        }

        BatchOperationResult(results)
    }

    /**
     * 되돌리기: 복사로 만든 파일([paths], 복사 결과의 targetPath)만 지우고 그 MediaStore 행을 정리한다.
     * @return 실제로 지운 수 (이미 없는 파일은 세지 않는다)
     */
    suspend fun deleteCreatedCopies(paths: List<String>, control: OperationControl? = null): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (path in paths.cancellable(control)) {
            if (deleteCreatedFile(File(path))) deleted++
        }
        deleted
    }

    /**
     * 되돌리기: 폴더 복사로 만든 파일만 지운 뒤 복사본 폴더 안의 빈 폴더를 정리한다.
     * 복사 뒤 사용자가 넣은 파일이 있으면 그 폴더는 남는다.
     * @return 복사본 폴더가 완전히 사라진 수
     */
    suspend fun deleteCopiedFolders(copies: List<CopiedFolder>, control: OperationControl? = null): Int = withContext(Dispatchers.IO) {
        var removed = 0
        for (copy in copies) {
            if (control?.isCancelled == true) break
            for (path in copy.createdFiles.cancellable(control)) {
                deleteCreatedFile(File(path))
            }
            val dest = File(copy.destPath)
            removeEmptyDirsBottomUp(dest)
            if (!dest.exists()) removed++
        }
        removed
    }

    private fun deleteCreatedFile(file: File): Boolean {
        val path = file.absolutePath
        if (!file.exists()) {
            mediaStore.deleteOldMediaStoreRecords(path)
            repo.removePendingScanPath(path)
            return false
        }
        file.setWritable(true)
        val deleted = (repo.fileDeleteOverride?.invoke(file) ?: file.delete()) || !file.exists()
        if (deleted) {
            mediaStore.deleteOldMediaStoreRecords(path)
            repo.removePendingScanPath(path)
        }
        return deleted
    }

    // =============================================================================================
    // 폴더 이동 / 복사 / 이름 변경
    // =============================================================================================

    private fun snapshotFiles(srcDir: File): List<FileSnapshot> =
        srcDir.walkTopDown()
            .filter { it.isFile }
            .map { file -> FileSnapshot(file.toRelativeString(srcDir), file, file.length()) }
            .toList()

    private enum class TreeCopyStatus { OK, COPY_FAILED, VERIFICATION_FAILED, CANCELLED }

    /**
     * 스냅샷의 파일을 [destDir] 아래로 한 개씩 [safeTransferFile]로 복사(크기 검증)한 뒤 전체 스냅샷을 다시 검증한다.
     * 실패하면 [destDir]를 통째로 지워 롤백한다. 원본은 건드리지 않는다.
     * [control]이 취소되면 다음 파일 전에 멈추고 역시 롤백한다(폴더는 통째로 옮기거나 안 옮기거나 — 반쪽 폴더를 남기지 않음).
     * MediaStore 등록과 원본 삭제는 폴더 단위로 한 번에 해야 하므로(일괄 스캔 → 전부 등록됐을 때만 원본 삭제) 호출부가 맡는다.
     */
    private suspend fun copyTreeVerified(
        snapshots: List<FileSnapshot>,
        destDir: File,
        createdFiles: MutableList<File>,
        control: OperationControl? = null
    ): TreeCopyStatus {
        if (!destDir.exists()) destDir.mkdirs()

        for (snap in snapshots) {
            if (control?.isCancelled == true) {
                destDir.deleteRecursively()
                return TreeCopyStatus.CANCELLED
            }
            val targetFile = File(destDir, snap.relativePath)
            targetFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

            val outcome = safeTransferFile(
                openSource = { snap.sourceFile.inputStream() },
                destination = targetFile,
                expectedLength = { snap.size },
                verifyContent = false,
                sourceLastModified = snap.sourceFile.lastModified()
            )
            if (outcome !is SafeTransferOutcome.Success) {
                destDir.deleteRecursively()
                return TreeCopyStatus.COPY_FAILED
            }
            createdFiles.add(targetFile)
            control?.advance()
        }

        val verificationPassed = snapshots.all { snap ->
            val tf = File(destDir, snap.relativePath)
            tf.exists() && tf.length() == snap.size
        }
        if (!verificationPassed) {
            destDir.deleteRecursively()
            return TreeCopyStatus.VERIFICATION_FAILED
        }
        return TreeCopyStatus.OK
    }

    private fun renameDirectory(srcDir: File, destDir: File): Boolean = try {
        repo.folderRenameOverride?.invoke(srcDir, destDir) ?: (srcDir.renameTo(destDir) && destDir.exists() && !srcDir.exists())
    } catch (_: Exception) {
        false
    }

    private fun allMediaRegistered(createdFiles: List<File>, scanResults: Map<String, Uri?>): Boolean =
        createdFiles
            .filter { it.extension.lowercase() in MediaConstants.ALL_SUPPORTED_EXTENSIONS }
            .all { file -> scanResults[file.absolutePath] != null }

    /** 동일 볼륨 rename인 경우: 등록 실패 항목은 pending에 등록하고 성공 항목만 구 레코드 정리 */
    private fun settleRenamedTree(snapshots: List<FileSnapshot>, destDir: File, scanResults: Map<String, Uri?>) {
        for ((filePath, uri) in scanResults) {
            if (uri == null) {
                repo.addPendingScanPath(filePath)
            }
        }
        for (snap in snapshots) {
            val targetPath = File(destDir, snap.relativePath).absolutePath
            if (scanResults[targetPath] != null) {
                mediaStore.deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
            }
        }
    }

    /**
     * 선택한 폴더들을 대상 디렉토리로 이동합니다.
     * [control]: 폴더 사이, 그리고 복사 폴백 중 파일 사이에서 취소를 확인한다. 복사 도중 취소된 폴더는 롤백되어
     * 원본 그대로 남고 결과에 들어가지 않는다(시작하지 않은 폴더와 같음).
     */
    suspend fun moveFolders(
        folderPaths: List<String>,
        targetDir: File,
        control: OperationControl? = null
    ): BatchOperationResult<String> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<ItemOperationResult<String>>()

        for (path in folderPaths) {
            if (control?.isCancelled == true) break
            val srcDir = File(path)
            if (!srcDir.exists() || !srcDir.isDirectory) {
                results.add(ItemOperationResult(path, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Source folder does not exist or is not a directory"))
                continue
            }

            val srcCanonical = try { srcDir.canonicalFile } catch (_: Exception) { srcDir.absoluteFile }
            val targetCanonical = try { targetDir.canonicalFile } catch (_: Exception) { targetDir.absoluteFile }

            if (srcCanonical.path == targetCanonical.path || targetCanonical.path.startsWith(srcCanonical.path + File.separator)) {
                results.add(ItemOperationResult(path, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path, errorMessage = "Cannot move folder into itself or same location"))
                continue
            }

            var destDir = File(targetDir, srcDir.name)
            val dirName = srcDir.name
            var counter = 1
            while (destDir.exists() && (try { destDir.canonicalPath } catch (_: Exception) { destDir.absolutePath }) != srcCanonical.path) {
                destDir = File(targetDir, "${dirName}_$counter")
                counter++
            }

            if (try { destDir.canonicalPath } catch (_: Exception) { destDir.absolutePath } == srcCanonical.path) {
                results.add(ItemOperationResult(path, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path))
                continue
            }

            moveOneFolder(path, srcDir, destDir, control)?.let { results.add(it) }
        }

        BatchOperationResult(results)
    }

    /**
     * 되돌리기: 이동했던 폴더를 기록된 원래 경로(원래 이름)로 되돌린다. 원래 자리가 차 있으면 건너뛴다(덮어쓰지 않음).
     * 결과 항목(item)은 되돌리기 전 경로, targetPath는 되돌린 경로.
     */
    suspend fun moveFoldersBack(entries: List<MovedFolder>, control: OperationControl? = null): BatchOperationResult<String> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ItemOperationResult<String>>()
        for (entry in entries) {
            if (control?.isCancelled == true) break
            val srcDir = File(entry.currentPath)
            val destDir = File(entry.originalPath)
            if (!srcDir.isDirectory) {
                results.add(ItemOperationResult(entry.currentPath, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Moved folder no longer exists"))
                continue
            }
            if (destDir.exists()) {
                results.add(ItemOperationResult(entry.currentPath, ItemOpStatus.SKIPPED_SAME_LOCATION, errorMessage = "Original location is occupied"))
                continue
            }
            destDir.parentFile?.let { if (!it.exists()) it.mkdirs() }
            moveOneFolder(entry.currentPath, srcDir, destDir, control)?.let { results.add(it) }
        }
        BatchOperationResult(results)
    }

    /** 폴더 1개를 [destDir](존재하지 않는 경로)로 옮긴다. 복사 폴백 중 취소되면 롤백 후 null. */
    private suspend fun moveOneFolder(
        path: String,
        srcDir: File,
        destDir: File,
        control: OperationControl?
    ): ItemOperationResult<String>? {
        val snapshots = snapshotFiles(srcDir)
        val movedByRename = renameDirectory(srcDir, destDir)
        val createdFiles = mutableListOf<File>()

        if (movedByRename) {
            destDir.walkTopDown().filter { it.isFile }.forEach { createdFiles.add(it) }
            control?.advance(snapshots.size)
        } else {
            val copyStatus = copyTreeVerified(snapshots, destDir, createdFiles, control)
            if (copyStatus == TreeCopyStatus.CANCELLED) return null
            if (copyStatus == TreeCopyStatus.COPY_FAILED) {
                return ItemOperationResult(path, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to copy all files during folder move")
            }
            if (copyStatus == TreeCopyStatus.VERIFICATION_FAILED) {
                return ItemOperationResult(path, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Snapshot verification failed after copying folder")
            }
        }

        val scanResults = mediaStore.scanFilesAwait(createdFiles.map { it.absolutePath })

        if (!movedByRename) {
            if (!allMediaRegistered(createdFiles, scanResults)) {
                // MediaStore 등록 실패 시 원본을 절대 삭제하지 않고 산출물 롤백
                destDir.deleteRecursively()
                return ItemOperationResult(path, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, errorMessage = "새 파일 MediaStore 등록에 실패하여 원본을 안전하게 보존하고 롤백했습니다.")
            }

            // 100% 등록 확인 후에만 구 레코드 정리 및 원본 삭제
            for (snap in snapshots) {
                mediaStore.deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
            }
            val srcDeleted = srcDir.deleteRecursively()
            if (!srcDeleted && srcDir.exists()) {
                return ItemOperationResult(path, ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, targetPath = destDir.absolutePath, errorMessage = "Folder copied and registered, but source folder could not be completely deleted")
            }
        } else {
            settleRenamedTree(snapshots, destDir, scanResults)
        }

        return ItemOperationResult(path, ItemOpStatus.SUCCESS, targetPath = destDir.absolutePath)
    }

    /**
     * 선택한 폴더들을 대상 디렉토리로 복사합니다.
     * 파일을 한 개씩 임시 파일로 복사한다(원본을 지우지 않으므로 등록·검증 단계는 없음).
     * 복사 중 실패하거나 [control]이 취소되면 그 폴더의 복사본을 지운다(새로 만든 고유 이름 폴더라 전부 이 작업의 산출물).
     */
    suspend fun copyFolders(
        folderPaths: List<String>,
        targetDir: File,
        control: OperationControl? = null
    ): FolderCopyResult = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        var successCount = 0
        val copies = mutableListOf<CopiedFolder>()
        val pathsToScan = mutableListOf<String>()

        for (path in folderPaths) {
            if (control?.isCancelled == true) break
            val srcDir = File(path)
            if (!srcDir.exists() || !srcDir.isDirectory) continue
            if (targetDir.absolutePath == srcDir.absolutePath || targetDir.absolutePath.startsWith(srcDir.absolutePath + File.separator)) {
                continue
            }

            var destDir = File(targetDir, srcDir.name)
            if (destDir.exists()) {
                var counter = 1
                while (destDir.exists()) {
                    destDir = File(targetDir, "${srcDir.name}_$counter")
                    counter++
                }
            }

            val created = copyTreePlain(srcDir, destDir, control) ?: continue
            successCount++
            copies.add(CopiedFolder(srcDir.absolutePath, destDir.absolutePath, created))
            destDir.walkTopDown().forEach { file ->
                pathsToScan.add(file.absolutePath)
            }
        }

        if (pathsToScan.isNotEmpty()) {
            mediaStore.scanFilesAwait(pathsToScan)
        }
        FolderCopyResult(successCount, copies)
    }

    /** [srcDir]를 [destDir]로 재귀 복사(빈 폴더 포함). 성공하면 만든 파일 경로 목록, 실패·취소면 롤백 후 null. */
    private suspend fun copyTreePlain(srcDir: File, destDir: File, control: OperationControl?): List<String>? {
        val created = mutableListOf<String>()
        try {
            for (src in srcDir.walkTopDown()) {
                val dest = File(destDir, src.toRelativeString(srcDir))
                if (src.isDirectory) {
                    if (!dest.exists() && !dest.mkdirs()) throw java.io.IOException("mkdirs failed: $dest")
                    continue
                }
                if (control?.isCancelled == true) {
                    destDir.deleteRecursively()
                    return null
                }
                dest.parentFile?.let { if (!it.exists()) it.mkdirs() }
                val outcome = safeTransferFile(
                    openSource = { src.inputStream() },
                    destination = dest,
                    expectedLength = { src.length() },
                    verifyContent = false
                )
                if (outcome !is SafeTransferOutcome.Success) throw java.io.IOException("copy failed: $src")
                created.add(outcome.destination.absolutePath)
                control?.advance()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            destDir.deleteRecursively()
            return null
        }
        return created
    }

    /**
     * 폴더의 이름을 변경합니다.
     * 파일시스템 이름 변경 -> MediaStore 구 경로 삭제 -> 새 경로 인덱싱 -> 커버 및 숨김 설정 마이그레이션
     */
    suspend fun renameFolder(folderPath: String, newName: String, control: OperationControl? = null): Result<String> = withContext(Dispatchers.IO) {
        val trimmedNewName = newName.trim()
        if (trimmedNewName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException(appContext.getString(R.string.core_rename_error_empty)))
        }
        val invalidChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
        if (trimmedNewName.any { it in invalidChars }) {
            return@withContext Result.failure(IllegalArgumentException(appContext.getString(R.string.core_rename_error_invalid_chars)))
        }

        val srcDir = File(folderPath)
        if (!srcDir.exists() || !srcDir.isDirectory) {
            return@withContext Result.failure(IllegalArgumentException(appContext.getString(R.string.core_rename_error_not_found)))
        }

        val root = repo.getStorageRoot()
        if (srcDir.absolutePath == root.absolutePath) {
            return@withContext Result.failure(IllegalArgumentException(appContext.getString(R.string.core_rename_error_root)))
        }

        val parent = srcDir.parentFile ?: return@withContext Result.failure(IllegalArgumentException(appContext.getString(R.string.core_rename_error_no_parent)))
        val destDir = File(parent, trimmedNewName)
        if (destDir.exists()) {
            return@withContext Result.failure(IllegalArgumentException(appContext.getString(R.string.core_rename_error_exists)))
        }

        val snapshots = snapshotFiles(srcDir)
        val renamed = renameDirectory(srcDir, destDir)
        val createdFiles = mutableListOf<File>()

        if (renamed) {
            destDir.walkTopDown().filter { it.isFile }.forEach { createdFiles.add(it) }
            control?.advance(snapshots.size)
            val scanResults = mediaStore.scanFilesAwait(createdFiles.map { it.absolutePath })
            settleRenamedTree(snapshots, destDir, scanResults)
        } else {
            val copyStatus = copyTreeVerified(snapshots, destDir, createdFiles, control)
            if (copyStatus == TreeCopyStatus.CANCELLED) {
                // 복사본은 롤백됐고 원본 폴더는 그대로
                return@withContext Result.failure(OperationCancelledException(appContext.getString(R.string.core_op_cancelled)))
            }
            if (copyStatus == TreeCopyStatus.COPY_FAILED) {
                return@withContext Result.failure(IllegalStateException(appContext.getString(R.string.core_rename_error_copy_failed)))
            }
            if (copyStatus == TreeCopyStatus.VERIFICATION_FAILED) {
                return@withContext Result.failure(IllegalStateException(appContext.getString(R.string.core_rename_error_verify_failed)))
            }

            val scanResults = mediaStore.scanFilesAwait(createdFiles.map { it.absolutePath })
            if (!allMediaRegistered(createdFiles, scanResults)) {
                // MediaStore 등록 실패 시 새 위치 산출물 롤백 및 원본 100% 보존
                destDir.deleteRecursively()
                return@withContext Result.failure(IllegalStateException(appContext.getString(R.string.core_rename_error_register_failed)))
            }

            srcDir.deleteRecursively()
            if (srcDir.exists()) {
                return@withContext Result.failure(IllegalStateException(appContext.getString(R.string.core_rename_error_source_not_deleted)))
            }

            for (snap in snapshots) {
                mediaStore.deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
            }
        }

        val oldNorm = srcDir.absolutePath.trimEnd('/').replace('\\', '/')
        val newNorm = destDir.absolutePath.trimEnd('/').replace('\\', '/')

        val coverPrefs = try { appContext.getSharedPreferences(MediaRepository.PREFS_CUSTOM_COVERS, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        if (coverPrefs != null && coverPrefs.contains(oldNorm)) {
            val coverUri = coverPrefs.getString(oldNorm, null)
            coverPrefs.edit().remove(oldNorm).putString(newNorm, coverUri).apply()
        }

        val hiddenPrefs = try { appContext.getSharedPreferences(MediaRepository.PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val hiddenSet = hiddenPrefs?.getStringSet(MediaRepository.KEY_HIDDEN, emptySet())?.toMutableSet()
        if (hiddenPrefs != null && hiddenSet != null && hiddenSet.remove(oldNorm)) {
            hiddenSet.add(newNorm)
            hiddenPrefs.edit().putStringSet(MediaRepository.KEY_HIDDEN, hiddenSet).apply()
        }

        Result.success(destDir.absolutePath)
    }
}
