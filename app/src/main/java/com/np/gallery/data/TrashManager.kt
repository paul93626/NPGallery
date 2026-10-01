package com.np.gallery.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.MediaItem
import com.np.gallery.model.TrashBatchResult
import com.np.gallery.model.TrashItemResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/**
 * 휴지통 manifest 파싱/손상 예외
 */
class ManifestCorruptedException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * 휴지통 아이템 메타데이터 모델
 * - 고유 기본 식별자: uuid
 */
data class TrashItem(
    val id: Long,
    val originalPath: String,
    val trashPath: String,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val dateDeleted: Long,
    val size: Long,
    val uuid: String = UUID.randomUUID().toString(),
    // true면 Android 시스템 휴지통(MediaStore IS_TRASHED) 항목. trashPath에 content:// URI가 들어 있다.
    val isSystem: Boolean = false,
    // 시스템 휴지통 항목의 자동 삭제 시각(ms). 0이면 앱 보관 기간으로 계산
    val expiresAt: Long = 0L
)

/**
 * NP Gallery 휴지통 관리 매니저
 * - Scoped Storage 호환: 외부 저장소 내 숨김 디렉토리(.np_gallery_trash)에 파일 이동 보관
 * - 데이터 무결성 보장: 원자적 파일 생성, 충돌 방지 UUID, Mutex 직렬화, 백업/저널 복구
 * - 자동 만료 삭제: 보관 기간 경과 시 자동 영구 삭제 (물리 파일 삭제 성공 시에만 manifest 반영)
 * - 복원(Restore): 원래 위치로 파일 복원 (동명 충돌 방지) 및 MediaScanner 자동 재인덱싱
 * - 영구 삭제(Purge): 디스크에서 완전 삭제
 */
class TrashManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // 테스트용 오버라이드 훅 (테스트 경계 주입)
    internal var openInputStreamOverride: ((Uri) -> java.io.InputStream?)? = null
    internal var resolverDeleteOverride: ((Uri) -> Int)? = null

    // 휴지통 전용 숨김 디렉토리 (/sdcard/.np_gallery_trash 또는 앱 전용 외부 폴더)
    internal val trashDir: File
        get() {
            val externalTrash = try {
                val root = Environment.getExternalStorageDirectory()
                if (root != null) File(root, ".np_gallery_trash") else null
            } catch (_: Throwable) {
                null
            }
            val target = if (externalTrash != null && (externalTrash.exists() || externalTrash.mkdirs())) {
                externalTrash
            } else {
                val base = try { context.getExternalFilesDir(null) } catch (_: Throwable) { null } ?: context.filesDir
                val appTrash = File(base, "trash")
                if (!appTrash.exists()) appTrash.mkdirs()
                appTrash
            }
            val nomedia = File(target, ".nomedia")
            if (!nomedia.exists()) {
                try { nomedia.createNewFile() } catch (_: Throwable) {}
            }
            return target
        }

    // 휴지통 메타데이터 파일 및 백업 파일
    internal val metadataFile: File
        get() = File(context.filesDir, "trash_manifest.json")

    internal val backupFile: File
        get() = File(context.filesDir, "trash_manifest.bak")

    fun isTrashEnabled(): Boolean =
        prefs.getBoolean(KEY_TRASH_ENABLED, true)

    fun setTrashEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TRASH_ENABLED, enabled).apply()
    }

    fun getRetentionDays(): Int =
        prefs.getInt(KEY_RETENTION_DAYS, 7)

    fun setRetentionDays(days: Int) {
        prefs.edit().putInt(KEY_RETENTION_DAYS, days).apply()
    }

    /**
     * 현재 휴지통에 보관 중인 항목 목록 조회 (만료된 항목 자동 정리 포함)
     * 앱 휴지통(.np_gallery_trash) + Android 11+ 시스템 휴지통 항목을 합쳐 반환한다.
     */
    suspend fun getTrashItems(): List<TrashItem> = withContext(Dispatchers.IO) {
        val appItems = manifestMutex.withLock {
            try {
                cleanExpiredItemsLocked()
            } catch (_: Exception) {}
            loadManifestLocked() // Surface corruption instead of pretending the trash is empty.
        }
        appItems + querySystemTrash()
    }

    /**
     * Android 11+ 시스템 휴지통(MediaStore IS_TRASHED=1)에 있는 사진/동영상.
     * '모든 파일 접근' 권한이 없을 때 삭제하면 여기로 들어간다(MediaStore.createTrashRequest).
     */
    private fun querySystemTrash(): List<TrashItem> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return emptyList()
        val result = mutableListOf<TrashItem>()
        val tables = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true
        )
        for ((table, isVideo) in tables) {
            try {
                val args = android.os.Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                }
                context.contentResolver.query(
                    table,
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.MIME_TYPE,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DATE_EXPIRES,
                        MediaStore.MediaColumns.RELATIVE_PATH
                    ),
                    args,
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val uri = android.content.ContentUris.withAppendedId(table, id)
                        val name = c.getString(1) ?: "media_$id"
                        val expiresMs = if (c.isNull(4)) 0L else c.getLong(4) * 1000L
                        result += TrashItem(
                            id = id,
                            originalPath = (c.getString(5) ?: "") + name,
                            trashPath = uri.toString(),
                            displayName = name,
                            mimeType = c.getString(2) ?: if (isVideo) "video/*" else "image/*",
                            isVideo = isVideo,
                            // 시스템은 휴지통에 넣은 뒤 30일 후 만료로 기록한다
                            dateDeleted = if (expiresMs > 0) expiresMs - SYSTEM_TRASH_RETENTION_MS else System.currentTimeMillis(),
                            size = if (c.isNull(3)) 0L else c.getLong(3),
                            uuid = "system:$uri",
                            isSystem = true,
                            expiresAt = expiresMs
                        )
                    }
                }
            } catch (_: Exception) {}
        }
        return result.sortedByDescending { it.dateDeleted }
    }

    private fun resolveSourceFile(item: MediaItem): File? {
        if (item.fullPath.isNotBlank()) {
            val f = File(item.fullPath)
            if (f.exists() && f.isFile) return f
        }
        if (item.uri.scheme == "file") {
            val p = item.uri.path
            if (!p.isNullOrBlank()) {
                val f = File(p)
                if (f.exists() && f.isFile) return f
            }
        }
        if (item.uri.scheme == "content") {
            try {
                context.contentResolver.query(
                    item.uri,
                    arrayOf(MediaStore.MediaColumns.DATA),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (idx != -1 && !cursor.isNull(idx)) {
                            val dataPath = cursor.getString(idx)
                            if (!dataPath.isNullOrBlank()) {
                                val f = File(dataPath)
                                if (f.exists() && f.isFile) return f
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    /**
     * 미디어 파일들을 휴지통으로 이동합니다.
     * 항목별 상세 성공/실패 결과를 담은 TrashBatchResult를 반환합니다.
     * [control]이 취소되면 다음 파일을 시작하기 전에 멈춘다(시작하지 않은 항목은 결과에 없음, 처리된 항목은 manifest에 저장).
     */
    suspend fun moveToTrash(items: List<MediaItem>, control: OperationControl? = null): TrashBatchResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext TrashBatchResult(emptyList())

        manifestMutex.withLock {
            try { loadManifestLocked() }
            catch (_: Exception) {
                return@withContext TrashBatchResult(items.map {
                    TrashItemResult(it, ItemOpStatus.FAILED_MANIFEST_SAVE,
                        errorMessage = "Recovery metadata must be repaired before another move")
                })
            }
            val results = mutableListOf<TrashItemResult>()
            val successfullyMovedItems = mutableListOf<TrashItem>()
            val resolver = context.contentResolver
            if (!trashDir.exists()) trashDir.mkdirs()

            for (item in items.cancellable(control)) {
                val itemUuid = UUID.randomUUID().toString()
                val srcFile = resolveSourceFile(item)

                val rawName = when {
                    item.displayName.isNotBlank() -> item.displayName
                    srcFile != null && srcFile.name.isNotBlank() -> srcFile.name
                    else -> "media_${item.id}"
                }
                val cleanName = File(rawName).name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media_${item.id}" }

                // P0-3: 충돌 방지 고유 파일명 생성 및 createNewFile()을 통한 원자적 파일 점유
                var destFile: File
                var created: Boolean
                var attempts = 0
                do {
                    val uid = UUID.randomUUID().toString().take(8)
                    val trashFileName = "trash_${System.currentTimeMillis()}_${uid}_${cleanName}"
                    destFile = File(trashDir, trashFileName)
                    try {
                        created = destFile.createNewFile()
                    } catch (_: Exception) {
                        created = false
                    }
                    attempts++
                } while (!created && attempts < 20)

                if (!created) {
                    results.add(
                        TrashItemResult(
                            item = item,
                            status = ItemOpStatus.FAILED_TARGET_WRITE,
                            errorMessage = "Failed to create unique target file in trash"
                        )
                    )
                    continue
                }

                // Persist the exact unique destination BEFORE any source rename/delete.
                val pendingItem = TrashItem(
                    id = item.id, originalPath = srcFile?.absolutePath ?: item.fullPath.ifBlank { item.uri.toString() },
                    trashPath = destFile.absolutePath, displayName = item.displayName.ifBlank { cleanName },
                    mimeType = item.mimeType, isVideo = item.isVideo, dateDeleted = System.currentTimeMillis(),
                    size = srcFile?.length() ?: item.size, uuid = itemUuid
                )
                try { writeMoveJournal(pendingItem, "prepared") }
                catch (failure: Exception) {
                    destFile.delete() // Only the empty destination we just reserved; source untouched.
                    results.add(TrashItemResult(item, ItemOpStatus.FAILED_MANIFEST_SAVE,
                        errorMessage = "Could not prepare recovery journal; source unchanged"))
                    continue
                }

                if (srcFile != null && srcFile.exists()) {
                    // 1. 직접 파일 경로가 유효한 경우
                    val originalSize = srcFile.length()
                    val originalPath = srcFile.absolutePath

                    // destFile은 점유를 위해 0바이트로 생성되었으므로, renameTo로 원자적 교체 시도
                    var movedSuccessfully = false
                    try {
                        if (srcFile.renameTo(destFile)) {
                            movedSuccessfully = destFile.exists() && destFile.length() == originalSize
                        }
                    } catch (_: Exception) {
                        movedSuccessfully = false
                    }

                    if (!movedSuccessfully) {
                        // renameTo 실패 시 (cross-volume 등), 임시 파일 스트리밍 복사 후 검증
                        val tempFile = File(trashDir, ".tmp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}_${cleanName}.tmp")
                        try {
                            tempFile.createNewFile()
                            srcFile.inputStream().use { input ->
                                FileOutputStream(tempFile).use { output ->
                                    input.copyTo(output)
                                    output.flush()
                                    output.fd.sync()
                                }
                            }

                            if (tempFile.exists() && tempFile.length() == originalSize) {
                                // 대상 빈 파일 삭제 후 임시 파일을 대상 경로로 rename
                                if (destFile.exists()) destFile.delete()
                                if (tempFile.renameTo(destFile)) {
                                    writeMoveJournal(pendingItem.copy(size = destFile.length()), "ready")
                                    srcFile.setWritable(true)
                                    var deleted = srcFile.delete()
                                    if (!deleted) {
                                        deleted = try { resolver.delete(item.uri, null, null) > 0 } catch (_: Exception) { false }
                                    }
                                    if (!deleted && !srcFile.exists()) {
                                        deleted = true
                                    }

                                    if (deleted) {
                                        movedSuccessfully = true
                                    } else {
                                        results.add(
                                            TrashItemResult(
                                                item = item,
                                                status = ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED,
                                                trashPath = destFile.absolutePath,
                                                errorMessage = "Copied to trash but original source could not be deleted"
                                            )
                                        )
                                        continue
                                    }
                                } else {
                                    tempFile.delete()
                                    destFile.delete()
                                    results.add(
                                        TrashItemResult(
                                            item = item,
                                            status = ItemOpStatus.FAILED_TARGET_WRITE,
                                            errorMessage = "Failed to rename temp file to trash path"
                                        )
                                    )
                                    continue
                                }
                            } else {
                                tempFile.delete()
                                destFile.delete()
                                results.add(
                                    TrashItemResult(
                                        item = item,
                                        status = ItemOpStatus.FAILED_VERIFICATION,
                                        errorMessage = "Trash temp file verification failed"
                                    )
                                )
                                continue
                            }
                        } catch (e: Exception) {
                            if (tempFile.exists()) tempFile.delete()
                            if (destFile.exists()) destFile.delete()
                            results.add(
                                TrashItemResult(
                                    item = item,
                                    status = ItemOpStatus.FAILED_TARGET_WRITE,
                                    errorMessage = e.message ?: "Failed copying to trash"
                                )
                            )
                            continue
                        }
                    }

                    if (movedSuccessfully) {
                        // MediaStore 구 레코드 정리
                        try { resolver.delete(item.uri, null, null) } catch (_: Exception) {}
                        try {
                            resolver.delete(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                "${MediaStore.MediaColumns.DATA} = ?",
                                arrayOf(originalPath)
                            )
                        } catch (_: Exception) {}
                        try {
                            resolver.delete(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                "${MediaStore.MediaColumns.DATA} = ?",
                                arrayOf(originalPath)
                            )
                        } catch (_: Exception) {}

                        val trashItem = TrashItem(
                            id = item.id,
                            originalPath = originalPath,
                            trashPath = destFile.absolutePath,
                            displayName = item.displayName.ifBlank { srcFile.name },
                            mimeType = item.mimeType,
                            isVideo = item.isVideo,
                            dateDeleted = System.currentTimeMillis(),
                            size = destFile.length(),
                            uuid = itemUuid
                        )
                        successfullyMovedItems.add(trashItem)
                        results.add(TrashItemResult(item = item, status = ItemOpStatus.SUCCESS, trashPath = destFile.absolutePath))
                    } else {
                        if (destFile.exists()) destFile.delete()
                        results.add(
                            TrashItemResult(
                                item = item,
                                status = ItemOpStatus.FAILED_TARGET_WRITE,
                                errorMessage = "Failed to move file to trash"
                            )
                        )
                    }
                } else {
                    // P0-2: srcFile을 찾지 못함. content:// URI가 아니면 물리 파일이 없으므로 FAILED_SOURCE_NOT_FOUND 반환
                    if (item.uri.scheme != "content") {
                        if (destFile.exists()) destFile.delete()
                        results.add(
                            TrashItemResult(
                                item = item,
                                status = ItemOpStatus.FAILED_SOURCE_NOT_FOUND,
                                errorMessage = "Source file does not exist"
                            )
                        )
                        continue
                    }

                    val inputStream = try {
                        openInputStreamOverride?.invoke(item.uri) ?: resolver.openInputStream(item.uri)
                    } catch (_: Exception) {
                        null
                    }

                    if (inputStream == null) {
                        // 스트림 열기 실패: 원본과 MediaStore를 완전히 보존하고 FAILED_SOURCE_NOT_FOUND 반환
                        if (destFile.exists()) destFile.delete()
                        results.add(
                            TrashItemResult(
                                item = item,
                                status = ItemOpStatus.FAILED_SOURCE_NOT_FOUND,
                                errorMessage = "Source input stream is null or inaccessible"
                            )
                        )
                        continue
                    }

                    val tempFile = File(trashDir, ".tmp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}_${cleanName}.tmp")
                    try {
                        tempFile.createNewFile()
                        inputStream.use { input ->
                            FileOutputStream(tempFile).use { output ->
                                input.copyTo(output)
                                output.flush()
                                output.fd.sync()
                            }
                        }

                        val valid = tempFile.exists() && (if (item.size > 0) tempFile.length() == item.size else tempFile.length() >= 0)
                        if (!valid) {
                            tempFile.delete()
                            if (destFile.exists()) destFile.delete()
                            results.add(
                                TrashItemResult(
                                    item = item,
                                    status = ItemOpStatus.FAILED_VERIFICATION,
                                    errorMessage = "Content stream size verification failed"
                                )
                            )
                            continue
                        }

                        if (destFile.exists()) destFile.delete()
                        if (!tempFile.renameTo(destFile)) {
                            tempFile.delete()
                            results.add(
                                TrashItemResult(
                                    item = item,
                                    status = ItemOpStatus.FAILED_TARGET_WRITE,
                                    errorMessage = "Failed to rename temp file to trash path"
                                )
                            )
                            continue
                        }

                        // A complete durable destination is recorded before source deletion.
                        writeMoveJournal(pendingItem.copy(size = destFile.length()), "ready")
                        // 안전 복사 및 검증 완료 후 OS 삭제 요청
                        val deletedCount = try {
                            resolverDeleteOverride?.invoke(item.uri) ?: resolver.delete(item.uri, null, null)
                        } catch (e: Exception) {
                            0
                        }

                        if (deletedCount <= 0) {
                            results.add(
                                TrashItemResult(
                                    item = item,
                                    status = ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED,
                                    trashPath = destFile.absolutePath,
                                    errorMessage = "Content copied to trash but source URI deletion failed or was not permitted"
                                )
                            )
                            continue
                        }

                        val originalPath = item.fullPath.ifBlank { item.uri.toString() }
                        val trashItem = TrashItem(
                            id = item.id,
                            originalPath = originalPath,
                            trashPath = destFile.absolutePath,
                            displayName = item.displayName.ifBlank { cleanName },
                            mimeType = item.mimeType,
                            isVideo = item.isVideo,
                            dateDeleted = System.currentTimeMillis(),
                            size = destFile.length(),
                            uuid = itemUuid
                        )
                        successfullyMovedItems.add(trashItem)
                        results.add(TrashItemResult(item = item, status = ItemOpStatus.SUCCESS, trashPath = destFile.absolutePath))
                    } catch (e: Exception) {
                        if (tempFile.exists()) tempFile.delete()
                        if (destFile.exists()) destFile.delete()
                        results.add(
                            TrashItemResult(
                                item = item,
                                status = ItemOpStatus.FAILED_TARGET_WRITE,
                                errorMessage = e.message ?: "Failed copying content stream to trash"
                            )
                        )
                        continue
                    }
                }
            }

            // P0-4: Manifest 파일 저장 (원자적 교체 및 복구 저널)
            if (successfullyMovedItems.isNotEmpty()) {
                val currentList = try {
                    loadManifestLocked().toMutableList()
                } catch (e: Exception) {
                    null
                }

                if (currentList == null) {
                    writeRecoveryJournal(successfullyMovedItems)
                    for (i in results.indices) {
                        if (results[i].isSuccess) {
                            results[i] = results[i].copy(
                                status = ItemOpStatus.FAILED_MANIFEST_SAVE,
                                errorMessage = "Failed to load manifest safely; recovery journal written"
                            )
                        }
                    }
                } else {
                    currentList.addAll(successfullyMovedItems.filter { moved -> currentList.none { it.uuid == moved.uuid } })
                    val saved = saveManifestLocked(currentList)
                    if (saved) successfullyMovedItems.forEach { moveJournal(it.uuid).delete() }
                    if (!saved) {
                        writeRecoveryJournal(successfullyMovedItems)
                        for (i in results.indices) {
                            if (results[i].isSuccess) {
                                results[i] = results[i].copy(
                                    status = ItemOpStatus.FAILED_MANIFEST_SAVE,
                                    errorMessage = "Failed to save manifest; recovery journal written"
                                )
                            }
                        }
                    }
                }
            }

            TrashBatchResult(results)
        }
    }

    /**
     * 휴지통 항목들을 원래 위치로 복원합니다.
     * 실제 물리 파일 이동이 성공한 항목만 manifest에서 제거합니다.
     */
    suspend fun restoreFromTrash(items: List<TrashItem>, control: OperationControl? = null): Int = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0

        manifestMutex.withLock {
            val currentList = try {
                loadManifestLocked().toMutableList()
            } catch (_: Exception) {
                return@withContext 0
            }

            var restoredCount = 0
            val restoredPaths = mutableListOf<String>()

            for (item in items.cancellable(control)) {
                val trashFile = File(item.trashPath)
                if (!trashFile.exists()) {
                    currentList.removeAll { it.uuid == item.uuid }
                    continue
                }

                var destFile = File(item.originalPath)
                destFile.parentFile?.mkdirs()

                // 동명 파일 존재 시 접미사 번호 부착하여 덮어쓰기 방지
                if (destFile.exists()) {
                    val parent = destFile.parentFile ?: trashDir
                    val nameWithoutExt = destFile.nameWithoutExtension
                    val ext = destFile.extension
                    var counter = 1
                    while (destFile.exists()) {
                        val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                        destFile = File(parent, newName)
                        counter++
                    }
                }

                try {
                    var success = false
                    if (trashFile.renameTo(destFile)) {
                        success = destFile.exists() && (item.size <= 0 || destFile.length() == item.size)
                    }

                    if (!success) {
                        val tempDest = File(destFile.parentFile ?: trashDir, ".restore_${System.currentTimeMillis()}_${destFile.name}.tmp")
                        trashFile.inputStream().use { input ->
                            FileOutputStream(tempDest).use { output ->
                                input.copyTo(output)
                                output.flush()
                                output.fd.sync()
                            }
                        }
                        if (tempDest.exists() && (item.size <= 0 || tempDest.length() == item.size)) {
                            if (destFile.exists()) destFile.delete()
                            if (tempDest.renameTo(destFile)) {
                                trashFile.delete()
                                success = true
                            } else {
                                tempDest.delete()
                            }
                        } else {
                            tempDest.delete()
                        }
                    }

                    if (success) {
                        currentList.removeAll { it.uuid == item.uuid }
                        restoredPaths.add(destFile.absolutePath)
                        restoredCount++
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            if (restoredPaths.isNotEmpty()) {
                MediaScannerConnection.scanFile(context, restoredPaths.toTypedArray(), null, null)
            }

            saveManifestLocked(currentList)
            restoredCount
        }
    }

    /**
     * 되돌리기: [moveToTrash]가 돌려준 휴지통 경로(trashPath)로 manifest 항목을 찾아 원래 위치로 복원한다.
     * 그 사이 휴지통에서 사라진(영구 삭제·만료) 항목은 건너뛴다.
     */
    suspend fun restoreByTrashPaths(trashPaths: Collection<String>, control: OperationControl? = null): Int {
        if (trashPaths.isEmpty()) return 0
        val wanted = trashPaths.toSet()
        val items = withContext(Dispatchers.IO) {
            manifestMutex.withLock {
                try { loadManifestLocked() } catch (_: Exception) { emptyList() }
            }
        }.filter { it.trashPath in wanted }
        return restoreFromTrash(items, control)
    }

    /**
     * 선택한 휴지통 항목을 영구 삭제합니다.
     * 실제 물리 파일 삭제가 성공한 항목만 manifest에서 제거합니다.
     */
    suspend fun deletePermanently(items: List<TrashItem>): Int = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0

        manifestMutex.withLock {
            val currentList = try {
                loadManifestLocked().toMutableList()
            } catch (_: Exception) {
                return@withContext 0
            }

            var deletedCount = 0

            for (item in items) {
                val trashFile = File(item.trashPath)
                val physicallyDeleted = if (trashFile.exists()) {
                    trashFile.setWritable(true)
                    trashFile.delete() || !trashFile.exists()
                } else {
                    true
                }

                if (physicallyDeleted) {
                    currentList.removeAll { it.uuid == item.uuid }
                    deletedCount++
                }
            }

            saveManifestLocked(currentList)
            deletedCount
        }
    }

    /**
     * 휴지통을 완전히 비웁니다.
     * 실제 삭제 성공한 항목만 manifest에서 제거합니다.
     */
    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        manifestMutex.withLock {
            val currentList = try {
                loadManifestLocked().toMutableList()
            } catch (_: Exception) {
                return@withContext 0
            }

            var deletedCount = 0
            val iterator = currentList.iterator()
            while (iterator.hasNext()) {
                val item = iterator.next()
                val trashFile = File(item.trashPath)
                val physicallyDeleted = if (trashFile.exists()) {
                    trashFile.setWritable(true)
                    trashFile.delete() || !trashFile.exists()
                } else {
                    true
                }
                if (physicallyDeleted) {
                    iterator.remove()
                    deletedCount++
                }
            }

            // Unknown files and journals may be the only copy of an interrupted operation.
            // Empty Trash removes only indexed items, never a directory-wide sweep.

            saveManifestLocked(currentList)
            deletedCount
        }
    }

    /**
     * 보관 기간(retentionDays)이 지난 만료 항목들을 자동 영구 삭제합니다.
     */
    internal fun cleanExpiredItemsLocked() {
        val retentionDays = getRetentionDays()
        val cutoff = System.currentTimeMillis() - (retentionDays * 24L * 3600L * 1000L)
        val currentList = try {
            loadManifestLocked().toMutableList()
        } catch (_: Exception) {
            return
        }

        var changed = false
        val iterator = currentList.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item.dateDeleted < cutoff) {
                val file = File(item.trashPath)
                val physicallyDeleted = if (file.exists()) {
                    file.setWritable(true)
                    file.delete() || !file.exists()
                } else {
                    true
                }
                if (physicallyDeleted) {
                    iterator.remove()
                    changed = true
                }
            }
        }

        if (changed) {
            saveManifestLocked(currentList)
        }
    }

    internal fun parseManifestJson(jsonStr: String): List<TrashItem> {
        val array = JSONArray(jsonStr)
        val result = mutableListOf<TrashItem>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                TrashItem(
                    id = obj.optLong("id", 0L),
                    originalPath = obj.getString("originalPath"),
                    trashPath = obj.getString("trashPath"),
                    displayName = obj.getString("displayName"),
                    mimeType = obj.optString("mimeType", "image/jpeg"),
                    isVideo = obj.optBoolean("isVideo", false),
                    dateDeleted = obj.getLong("dateDeleted"),
                    size = obj.optLong("size", 0L),
                    uuid = obj.optString("uuid", UUID.randomUUID().toString())
                )
            )
        }
        return result
    }

    internal fun loadManifestLocked(): List<TrashItem> = recoverMoveJournals(loadBaseManifestLocked())

    private fun loadBaseManifestLocked(): List<TrashItem> {
        if (!metadataFile.exists()) {
            if (backupFile.exists()) {
                try {
                    val items = parseManifestJson(backupFile.readText())
                    try { backupFile.copyTo(metadataFile, overwrite = true) } catch (_: Exception) {}
                    return items
                } catch (e: Exception) {
                    throw ManifestCorruptedException("Main manifest missing and backup corrupted", e)
                }
            }
            return emptyList()
        }

        try {
            val jsonStr = metadataFile.readText()
            return parseManifestJson(jsonStr)
        } catch (mainError: Exception) {
            // 메인 파싱 실패: 백업에서 복구 시도
            if (backupFile.exists()) {
                try {
                    val backupItems = parseManifestJson(backupFile.readText())
                    try { backupFile.copyTo(metadataFile, overwrite = true) } catch (_: Exception) {}
                    return backupItems
                } catch (backupError: Exception) {
                    throw ManifestCorruptedException("Both main manifest and backup are corrupted", mainError)
                }
            }
            throw ManifestCorruptedException("Main manifest is corrupted and no backup exists", mainError)
        }
    }

    internal fun saveManifestLocked(items: List<TrashItem>): Boolean {
        val tempFile = File(context.filesDir, "trash_manifest.json.tmp")
        try {
            val array = JSONArray()
            for (item in items) {
                val obj = JSONObject().apply {
                    put("uuid", item.uuid)
                    put("id", item.id)
                    put("originalPath", item.originalPath)
                    put("trashPath", item.trashPath)
                    put("displayName", item.displayName)
                    put("mimeType", item.mimeType)
                    put("isVideo", item.isVideo)
                    put("dateDeleted", item.dateDeleted)
                    put("size", item.size)
                }
                array.put(obj)
            }
            val jsonStr = array.toString()

            FileOutputStream(tempFile).use { fos ->
                fos.write(jsonStr.toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                if (tempFile.exists()) tempFile.delete()
                return false
            }

            // 기존 정상 메타데이터 파일을 백업 파일로 보존
            if (metadataFile.exists()) {
                try {
                    metadataFile.copyTo(backupFile, overwrite = true)
                } catch (_: Exception) {}
            }

            // 임시 파일을 메타데이터 파일로 원자적 교체
            val renamed = if (metadataFile.exists()) {
                if (!tempFile.renameTo(metadataFile)) {
                    // Windows / 특정 파일시스템 대응: 기존 파일 삭제 후 교체
                    if (metadataFile.delete()) {
                        tempFile.renameTo(metadataFile)
                    } else {
                        false
                    }
                } else {
                    true
                }
            } else {
                tempFile.renameTo(metadataFile)
            }

            if (!renamed) {
                if (tempFile.exists()) tempFile.delete()
                return false
            }

            return true
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            return false
        }
    }

    internal fun moveJournal(uuid: String): File = File(context.filesDir, "trash_move_$uuid.json")

    private fun itemJson(item: TrashItem) = JSONObject().apply {
        put("uuid", item.uuid); put("id", item.id); put("originalPath", item.originalPath)
        put("trashPath", item.trashPath); put("displayName", item.displayName)
        put("mimeType", item.mimeType); put("isVideo", item.isVideo)
        put("dateDeleted", item.dateDeleted); put("size", item.size)
    }

    internal fun writeMoveJournal(item: TrashItem, phase: String) {
        require(phase == "prepared" || phase == "ready")
        val journal = moveJournal(item.uuid)
        val temporary = File(journal.parentFile, journal.name + ".tmp")
        val record = JSONObject().put("version", 1).put("phase", phase).put("item", itemJson(item))
        FileOutputStream(temporary).use { output ->
            output.write(record.toString().toByteArray(Charsets.UTF_8))
            output.flush(); output.fd.sync()
        }
        if (!temporary.renameTo(journal)) throw IOException("Could not commit move journal")
    }

    /** Recovery only adopts verified unique targets; it never deletes/overwrites an original. */
    private fun recoverMoveJournals(base: List<TrashItem>): List<TrashItem> {
        val recovered = base.toMutableList()
        val completed = mutableListOf<File>()
        var changed = false
        for (journal in context.filesDir.listFiles().orEmpty().filter {
            it.name.startsWith("trash_move_") && it.name.endsWith(".json")
        }) {
            val record = try { JSONObject(journal.readText()) }
                catch (failure: Exception) { throw ManifestCorruptedException("Recovery journal corrupted", failure) }
            if (record.optInt("version") != 1) throw ManifestCorruptedException("Unsupported recovery journal")
            val item = parseManifestJson(JSONArray().put(record.getJSONObject("item")).toString()).single()
            val destination = File(item.trashPath)
            if (destination.parentFile?.canonicalFile != trashDir.canonicalFile)
                throw ManifestCorruptedException("Recovery destination is outside trash")
            if (recovered.any { it.uuid == item.uuid }) { completed += journal; continue }
            val source = File(item.originalPath)
            val ready = record.getString("phase") == "ready"
            val renamed = !item.originalPath.startsWith("content:") && !source.exists()
            val exact = destination.isFile && destination.length() == item.size
            if (exact && (ready || renamed)) {
                // A recovered duplicate is retained even if the original still exists.
                // Fresh retention avoids immediately expiring a newly recovered file.
                recovered += item.copy(dateDeleted = System.currentTimeMillis())
                completed += journal
                changed = true
            }
            // Ambiguous/prepared data is preserved for review, never swept or auto-deleted.
        }
        // Earlier versions wrote a batch journal only after manifest failure. Adopt those too.
        for (journal in trashDir.listFiles().orEmpty().filter {
            it.name.startsWith("trash_journal_") && it.name.endsWith(".json")
        }) {
            val entries = try { parseManifestJson(journal.readText()) }
                catch (failure: Exception) { throw ManifestCorruptedException("Legacy recovery journal corrupted", failure) }
            var allRecovered = true
            for (item in entries) {
                if (recovered.any { it.uuid == item.uuid }) continue
                val file = File(item.trashPath)
                if (file.parentFile?.canonicalFile != trashDir.canonicalFile)
                    throw ManifestCorruptedException("Legacy recovery destination outside trash")
                if (file.isFile && file.length() == item.size) {
                    recovered += item.copy(dateDeleted = System.currentTimeMillis())
                    changed = true
                } else allRecovered = false
            }
            if (allRecovered) completed += journal
        }
        if (changed && !saveManifestLocked(recovered)) throw IOException("Could not persist recovered trash")
        completed.forEach { it.delete() }
        return recovered
    }

    private fun writeRecoveryJournal(items: List<TrashItem>) {
        try {
            val journalFile = File(trashDir, "trash_journal_${System.currentTimeMillis()}.json")
            val array = JSONArray()
            for (item in items) {
                val obj = JSONObject().apply {
                    put("uuid", item.uuid)
                    put("id", item.id)
                    put("originalPath", item.originalPath)
                    put("trashPath", item.trashPath)
                    put("displayName", item.displayName)
                    put("mimeType", item.mimeType)
                    put("isVideo", item.isVideo)
                    put("dateDeleted", item.dateDeleted)
                    put("size", item.size)
                }
                array.put(obj)
            }
            journalFile.writeText(array.toString())
        } catch (_: Exception) {}
    }

    companion object {
        // All activity/ViewModel managers share one manifest in this app process.
        // This is not a cross-process filesystem lock.
        private val manifestMutex = Mutex()
        private const val SYSTEM_TRASH_RETENTION_MS = 30L * 24L * 3600L * 1000L
        private const val PREFS_NAME = "np_gallery_trash_prefs"
        private const val KEY_TRASH_ENABLED = "trash_enabled"
        private const val KEY_RETENTION_DAYS = "trash_retention_days"
    }
}

