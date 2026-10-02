package com.np.gallery.util

import android.content.ClipData
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import java.io.File

object ExternalMediaHelper {

    /**
     * 외부 앱에 넘길 수 있는 Uri로 변환. file:// 을 그대로 넘기면 FileUriExposedException이 나므로
     * FileProvider content:// 로 바꾼다. 숨김(.nomedia) 폴더 항목은 MediaStore URI가 남아 있어도
     * 다른 앱이 열지 못하므로 실제 파일 경로로 FileProvider URI를 만든다.
     */
    fun shareableUri(context: Context, item: MediaItem): Uri {
        val path = when {
            item.uri.scheme == "file" -> item.uri.path
            item.isHidden && item.fullPath.isNotBlank() -> item.fullPath
            else -> null
        } ?: return item.uri
        return androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
    }

    /**
     * 외부 앱에서 사진/동영상 열기 요청(ACTION_VIEW)인지 판별
     */
    fun isViewIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val action = intent.action ?: return false
        return action == Intent.ACTION_VIEW && intent.data != null
    }

    /**
     * 외부 앱에서 사진/동영상 가져오기/첨부 요청(ACTION_GET_CONTENT 또는 ACTION_PICK)인지 판별
     */
    fun isPickerIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        val action = intent.action ?: return false
        return action == Intent.ACTION_GET_CONTENT || action == Intent.ACTION_PICK
    }

    /**
     * 외부 URI (content:// 또는 file://)로부터 MediaItem 객체 생성
     */
    fun createMediaItemFromUri(context: Context, uri: Uri, mimeType: String? = null): MediaItem {
        val externalMediaName: String? = context.getString(R.string.core_external_media) // mock Context는 null
        var displayName = externalMediaName ?: ""
        var size = 0L
        var mime = mimeType ?: try {
            context.contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        } ?: "image/jpeg"
        var dateTaken = System.currentTimeMillis()
        var fullPath = ""

        if (uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                displayName = file.name
                size = file.length()
                fullPath = file.absolutePath
                val lastMod = file.lastModified()
                if (lastMod > 0) dateTaken = lastMod
                val ext = file.extension.lowercase()
                mime = when (ext) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "png" -> "image/png"
                    "gif" -> "image/gif"
                    "webp" -> "image/webp"
                    "mp4" -> "video/mp4"
                    "mkv" -> "video/x-matroska"
                    "mov" -> "video/quicktime"
                    "webm" -> "video/webm"
                    else -> mime
                }
            }
        } else if (uri.scheme == "content") {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE
                    ),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            val name = cursor.getString(nameIdx)
                            if (!name.isNullOrBlank()) displayName = name
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
            } catch (_: Exception) {}

            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        MediaStore.MediaColumns.DATA,
                        MediaStore.MediaColumns.DATE_TAKEN,
                        MediaStore.MediaColumns.MIME_TYPE
                    ),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (dataIdx >= 0) {
                            val path = cursor.getString(dataIdx)
                            if (!path.isNullOrBlank()) fullPath = path
                        }
                        val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                        if (dateIdx >= 0) {
                            val d = cursor.getLong(dateIdx)
                            if (d > 0) dateTaken = d
                        }
                        val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                        if (mimeIdx >= 0) {
                            val m = cursor.getString(mimeIdx)
                            if (!m.isNullOrBlank()) mime = m
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        val isVideo = mime.startsWith("video/") ||
                displayName.endsWith(".mp4", ignoreCase = true) ||
                displayName.endsWith(".mkv", ignoreCase = true) ||
                displayName.endsWith(".mov", ignoreCase = true) ||
                displayName.endsWith(".webm", ignoreCase = true)

        val id = if (uri.scheme == "content" && uri.authority == "media") {
            try {
                ContentUris.parseId(uri)
            } catch (_: Exception) {
                -(System.currentTimeMillis() and 0x7FFFFFFF)
            }
        } else {
            -(System.currentTimeMillis() and 0x7FFFFFFF)
        }

        val bucketName = if (fullPath.isNotBlank()) {
            File(fullPath).parentFile?.name ?: "외부 미디어"
        } else {
            "외부 미디어"
        }

        return MediaItem(
            id = id,
            uri = uri,
            displayName = displayName,
            dateTaken = dateTaken,
            width = 0,
            height = 0,
            size = size,
            bucketName = bucketName,
            mimeType = mime,
            isVideo = isVideo,
            duration = 0L,
            orientation = 0,
            relativePath = "",
            fullPath = fullPath,
            isHidden = fullPath.split('/').any { it.startsWith(".") && it.length > 1 } ||
                fullPath.takeIf { it.isNotBlank() }?.let { path ->
                    generateSequence(File(path).parentFile) { it.parentFile }
                        .any { File(it, ".nomedia").exists() }
                } == true
        )
    }

    /**
     * 선택된 미디어 목록을 외부 앱에 전달하기 위한 결과 Intent 생성
     * 단일 선택: data 에 Uri 설정
     * 다중 선택: data 에 첫 번째 Uri 설정 + ClipData 에 모든 Uri 포함
     * 항상 FLAG_GRANT_READ_URI_PERMISSION 부여
     */
    fun createPickResultIntent(
        context: Context,
        selectedItems: List<MediaItem>,
        resultIntent: Intent = Intent()
    ): Intent {
        if (selectedItems.isEmpty()) return resultIntent

        val firstUri = selectedItems.first().uri
        resultIntent.data = firstUri

        if (selectedItems.size > 1) {
            val clipData = try {
                ClipData.newUri(context.contentResolver, "Selected Media", firstUri)
            } catch (_: Exception) {
                null
            }
            if (clipData != null) {
                for (i in 1 until selectedItems.size) {
                    clipData.addItem(ClipData.Item(selectedItems[i].uri))
                }
                resultIntent.clipData = clipData
            }
        }

        resultIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return resultIntent
    }
}

