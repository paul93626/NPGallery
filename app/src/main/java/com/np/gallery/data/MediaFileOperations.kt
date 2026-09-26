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
     */
    suspend fun moveMediaItems(items: List<MediaItem>, targetDir: File): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<MoveResult>()

        for (item in items) {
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

            val oldUrisToDelete = mutableSetOf<Uri>()
            val outcome = safeTransferFile(
                openSource = { srcFile.inputStream() },
                destination = destFile,
                expectedLength = { srcFile.length() },
                verifyContent = true,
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

            val result = when (outcome) {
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
            results.add(result)
        }

        BatchOperationResult(results)
    }

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 복사합니다.
     */
    suspend fun copyMediaItems(items: List<MediaItem>, targetDir: File): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<CopyResult>()

        for (item in items) {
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

    // =============================================================================================
    // 폴더 이동 / 복사 / 이름 변경
    // =============================================================================================

    private fun snapshotFiles(srcDir: File): List<FileSnapshot> =
        srcDir.walkTopDown()
            .filter { it.isFile }
            .map { file -> FileSnapshot(file.toRelativeString(srcDir), file, file.length()) }
            .toList()

    private enum class TreeCopyStatus { OK, COPY_FAILED, VERIFICATION_FAILED }

    /**
     * 스냅샷의 파일을 [destDir] 아래로 한 개씩 [safeTransferFile]로 복사(크기 검증)한 뒤 전체 스냅샷을 다시 검증한다.
     * 실패하면 [destDir]를 통째로 지워 롤백한다. 원본은 건드리지 않는다.
     * MediaStore 등록과 원본 삭제는 폴더 단위로 한 번에 해야 하므로(일괄 스캔 → 전부 등록됐을 때만 원본 삭제) 호출부가 맡는다.
     */
    private suspend fun copyTreeVerified(
        snapshots: List<FileSnapshot>,
        destDir: File,
        createdFiles: MutableList<File>
    ): TreeCopyStatus {
        if (!destDir.exists()) destDir.mkdirs()

        for (snap in snapshots) {
            val targetFile = File(destDir, snap.relativePath)
            targetFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

            val outcome = safeTransferFile(
                openSource = { snap.sourceFile.inputStream() },
                destination = targetFile,
                expectedLength = { snap.size },
                verifyContent = false
            )
            if (outcome !is SafeTransferOutcome.Success) {
                destDir.deleteRecursively()
                return TreeCopyStatus.COPY_FAILED
            }
            createdFiles.add(targetFile)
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
     */
    suspend fun moveFolders(folderPaths: List<String>, targetDir: File): BatchOperationResult<String> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<ItemOperationResult<String>>()

        for (path in folderPaths) {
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

            val snapshots = snapshotFiles(srcDir)
            val movedByRename = renameDirectory(srcDir, destDir)
            val createdFiles = mutableListOf<File>()

            if (movedByRename) {
                destDir.walkTopDown().filter { it.isFile }.forEach { createdFiles.add(it) }
            } else {
                val copyStatus = copyTreeVerified(snapshots, destDir, createdFiles)
                if (copyStatus == TreeCopyStatus.COPY_FAILED) {
                    results.add(ItemOperationResult(path, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to copy all files during folder move"))
                    continue
                }
                if (copyStatus == TreeCopyStatus.VERIFICATION_FAILED) {
                    results.add(ItemOperationResult(path, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Snapshot verification failed after copying folder"))
                    continue
                }
            }

            val scanResults = mediaStore.scanFilesAwait(createdFiles.map { it.absolutePath })

            if (!movedByRename) {
                if (!allMediaRegistered(createdFiles, scanResults)) {
                    // MediaStore 등록 실패 시 원본을 절대 삭제하지 않고 산출물 롤백
                    destDir.deleteRecursively()
                    results.add(ItemOperationResult(path, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, errorMessage = "새 파일 MediaStore 등록에 실패하여 원본을 안전하게 보존하고 롤백했습니다."))
                    continue
                }

                // 100% 등록 확인 후에만 구 레코드 정리 및 원본 삭제
                for (snap in snapshots) {
                    mediaStore.deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
                }
                val srcDeleted = srcDir.deleteRecursively()
                if (!srcDeleted && srcDir.exists()) {
                    results.add(ItemOperationResult(path, ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, targetPath = destDir.absolutePath, errorMessage = "Folder copied and registered, but source folder could not be completely deleted"))
                    continue
                }
            } else {
                settleRenamedTree(snapshots, destDir, scanResults)
            }

            results.add(ItemOperationResult(path, ItemOpStatus.SUCCESS, targetPath = destDir.absolutePath))
        }

        BatchOperationResult(results)
    }

    /**
     * 선택한 폴더들을 대상 디렉토리로 복사합니다.
     * (원본을 지우지 않는 단순 재귀 복사라 [safeTransferFile]을 쓰지 않는다)
     */
    suspend fun copyFolders(folderPaths: List<String>, targetDir: File): Int = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        var successCount = 0
        val pathsToScan = mutableListOf<String>()

        for (path in folderPaths) {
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

            val copied = try {
                srcDir.copyRecursively(destDir, overwrite = true)
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }

            if (copied) {
                successCount++
                destDir.walkTopDown().forEach { file ->
                    pathsToScan.add(file.absolutePath)
                }
            }
        }

        if (pathsToScan.isNotEmpty()) {
            mediaStore.scanFilesAwait(pathsToScan)
        }
        successCount
    }

    /**
     * 폴더의 이름을 변경합니다.
     * 파일시스템 이름 변경 -> MediaStore 구 경로 삭제 -> 새 경로 인덱싱 -> 커버 및 숨김 설정 마이그레이션
     */
    suspend fun renameFolder(folderPath: String, newName: String): Result<String> = withContext(Dispatchers.IO) {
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
            val scanResults = mediaStore.scanFilesAwait(createdFiles.map { it.absolutePath })
            settleRenamedTree(snapshots, destDir, scanResults)
        } else {
            val copyStatus = copyTreeVerified(snapshots, destDir, createdFiles)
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
