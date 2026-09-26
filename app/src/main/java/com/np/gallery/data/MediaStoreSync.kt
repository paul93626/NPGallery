package com.np.gallery.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * MediaStore 레코드 조회/정리와 MediaScanner 등록 대기.
 * [scannerOverride]가 값을 돌려주면(테스트) 실제 MediaScannerConnection 대신 그것을 쓴다.
 */
internal class MediaStoreSync(
    private val appContext: Context,
    private val scannerOverride: () -> (suspend (List<String>) -> Map<String, Uri?>)?
) {

    fun verifyMediaStoreUriExists(uri: Uri): Boolean {
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst() && cursor.count > 0
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun queryMediaStoreUriForPath(path: String): Uri? {
        for (tableUri in listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )) {
            try {
                appContext.contentResolver.query(
                    tableUri,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(path),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        if (idIdx != -1) {
                            val id = cursor.getLong(idIdx)
                            return ContentUris.withAppendedId(tableUri, id)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    fun deleteOldMediaStoreRecords(oldPath: String, excludeUri: Uri? = null) {
        for (tableUri in listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )) {
            try {
                appContext.contentResolver.query(
                    tableUri,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(oldPath),
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext()) {
                        if (idIdx != -1) {
                            val id = cursor.getLong(idIdx)
                            val uri = ContentUris.withAppendedId(tableUri, id)
                            if (uri != excludeUri) {
                                try {
                                    appContext.contentResolver.delete(uri, null, null)
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    suspend fun scanFileAwait(path: String, timeoutMs: Long = 3000L): Uri? {
        val file = File(path)
        if (!file.exists()) return null

        val customScanner = scannerOverride()
        if (customScanner != null) {
            return customScanner(listOf(file.absolutePath))[file.absolutePath]
        }

        var scannedUri: Uri? = null
        try {
            scannedUri = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Uri?> { cont ->
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(file.absolutePath),
                        null
                    ) { _, uri ->
                        if (cont.isActive) {
                            cont.resume(uri)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        if (scannedUri != null && verifyMediaStoreUriExists(scannedUri)) {
            return scannedUri
        }

        val queriedUri = queryMediaStoreUriForPath(file.absolutePath)
        if (queriedUri != null && verifyMediaStoreUriExists(queriedUri)) {
            return queriedUri
        }

        return null
    }

    suspend fun scanFilesAwait(paths: List<String>, timeoutMsPerFile: Long = 1000L, maxTimeoutMs: Long = 30000L): Map<String, Uri?> {
        if (paths.isEmpty()) return emptyMap()

        val customScanner = scannerOverride()
        if (customScanner != null) {
            return customScanner(paths)
        }

        val totalTimeout = (paths.size * timeoutMsPerFile).coerceIn(3000L, maxTimeoutMs)
        val scannedMap = java.util.concurrent.ConcurrentHashMap<String, Uri?>()

        try {
            withTimeoutOrNull(totalTimeout) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val remaining = AtomicInteger(paths.size)
                    MediaScannerConnection.scanFile(
                        appContext,
                        paths.toTypedArray(),
                        null
                    ) { path, uri ->
                        if (path != null) {
                            scannedMap[path] = uri
                        }
                        if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                            cont.resume(Unit)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        val finalMap = mutableMapOf<String, Uri?>()
        for (path in paths) {
            var uri = scannedMap[path]
            if (uri == null || !verifyMediaStoreUriExists(uri)) {
                uri = queryMediaStoreUriForPath(path)
            }
            finalMap[path] = uri
        }
        return finalMap
    }
}
