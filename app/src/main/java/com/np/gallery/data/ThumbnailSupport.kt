package com.np.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import coil.disk.DiskCache
import coil.request.Options
import coil.size.Dimension
import com.np.gallery.model.MediaConstants
import java.io.File

/**
 * 썸네일 요청에 붙이는 Coil 파라미터 키.
 * 호출하는 쪽이 이미 MediaItem의 타입을 알고 있으므로 넘겨 주면
 * fetcher가 썸네일마다 contentResolver.getType()(MediaProvider IPC)을 부를 필요가 없다.
 */
object ThumbnailParams {
    const val MIME_TYPE = "np_mime_type"
    const val IS_VIDEO = "np_is_video"
    /** 파일이 바뀌었는지 구분하는 값 ("수정시각_크기"). 캐시 키에 들어가 편집·교체된 파일의 옛 썸네일이 보이지 않게 한다. */
    const val VERSION = "np_version"

    fun versionOf(item: com.np.gallery.model.MediaItem): String = "${item.dateModified}_${item.size}"
}

internal object ThumbnailSupport {

    /** Coil이 요청한 표시 크기에 맞춰 256 또는 512px. 5~6열 그리드에서 512px로 디코딩하던 낭비를 줄인다. */
    fun targetSize(options: Options): Int {
        val w = (options.size.width as? Dimension.Pixels)?.px ?: return 512
        val h = (options.size.height as? Dimension.Pixels)?.px ?: w
        return if (maxOf(w, h) <= 256) 256 else 512
    }

    /** 파라미터 → 파일 stat → MediaStore 조회 순. 그리드는 파라미터로 넘기므로 IPC 없음(폴더 커버 등만 조회). */
    fun versionOf(context: Context, uri: Uri, options: Options): String {
        (options.parameters.value(ThumbnailParams.VERSION) as? String)?.let { return it }
        return try {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val f = File(uri.path ?: "")
                if (f.exists()) "${f.lastModified() / 1000}_${f.length()}" else ""
            } else {
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.SIZE),
                    null, null, null
                )?.use { c -> if (c.moveToFirst()) "${c.getLong(0)}_${c.getLong(1)}" else "" } ?: ""
            }
        } catch (_: Exception) { "" }
    }

    /** 요청 파라미터 → MediaStore URI 경로 → 확장자 순으로 판별하고, 모두 모를 때만 IPC. */
    fun mimeTypeOf(context: Context, uri: Uri, options: Options): String? {
        (options.parameters.value(ThumbnailParams.MIME_TYPE) as? String)?.let { return it }
        return try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
    }

    fun isVideo(context: Context, uri: Uri, options: Options): Boolean {
        (options.parameters.value(ThumbnailParams.IS_VIDEO) as? Boolean)?.let { return it }
        (options.parameters.value(ThumbnailParams.MIME_TYPE) as? String)?.let { return it.startsWith("video/") }

        // content://media/external/video/media/123 · content://media/external/images/media/123
        if (uri.authority == MediaStore.AUTHORITY) {
            val segments = uri.pathSegments
            if ("video" in segments) return true
            if ("images" in segments) return false
        }
        val ext = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (ext.isNotEmpty() && MediaConstants.isSupported(ext)) return MediaConstants.isVideo(ext)

        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        return mime?.startsWith("video/") == true
    }

    /**
     * 앱이 만든 썸네일 JPEG는 Coil의 DiskCache(100MB 상한, LRU)에 저장한다.
     * 예전에는 cacheDir/image_thumbnails, video_thumbnails 에 상한 없이 쌓였다.
     */
    fun read(diskCache: DiskCache?, key: String): Bitmap? {
        val snapshot = try { diskCache?.openSnapshot(key) } catch (_: Exception) { null } ?: return null
        return snapshot.use {
            try { BitmapFactory.decodeFile(it.data.toFile().path) } catch (_: Exception) { null }
        }
    }

    fun write(diskCache: DiskCache?, key: String, bitmap: Bitmap) {
        val cache = diskCache ?: return
        val editor = try { cache.openEditor(key) } catch (_: Exception) { null } ?: return
        try {
            cache.fileSystem.write(editor.data) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream())
            }
            editor.commit()
        } catch (_: Exception) {
            try { editor.abort() } catch (_: Exception) {}
        }
    }

    /** 예전 버전이 만든 상한 없는 썸네일 폴더 정리 (앱 시작 후 백그라운드에서 1회). */
    fun deleteLegacyThumbnailDirs(context: Context) {
        for (name in listOf("image_thumbnails", "video_thumbnails")) {
            try {
                val dir = context.cacheDir.resolve(name)
                if (dir.exists()) dir.deleteRecursively()
            } catch (_: Exception) {}
        }
    }
}
