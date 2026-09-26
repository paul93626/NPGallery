package com.np.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import java.io.File

/**
 * Android 10+ hardware-accelerated MediaStore loadThumbnail 및
 * MediaMetadataRetriever(1.0초 프레임) 기반 고품질 비디오 썸네일 Fetcher.
 * 0초 인트로 검은색/회색 단색 프레임을 방지하고 실제 영상 장면을 선명하게 로드하며,
 * 디스크 캐시(cacheDir/video_thumbnails)에 저장하여 초고속 재로딩을 지원합니다.
 */
class VideoThumbnailFetcher(
    private val context: Context,
    private val data: Uri,
    private val diskCache: coil.disk.DiskCache?
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val metaKey = try {
            if (data.scheme == ContentResolver.SCHEME_FILE || data.path?.startsWith("/") == true) {
                val f = File(data.path ?: "")
                if (f.exists()) "${f.lastModified()}_${f.length()}" else ""
            } else {
                context.contentResolver.query(
                    data,
                    arrayOf(MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val mod = cursor.getLong(0)
                        val size = cursor.getLong(1)
                        "${mod}_${size}"
                    } else ""
                } ?: ""
            }
        } catch (_: Exception) { "" }

        val cacheKey = "vthumb:${data}_$metaKey"

        // 1. 디스크 캐시(Coil DiskCache) 적중
        ThumbnailSupport.read(diskCache, cacheKey)?.let { cached ->
            return DrawableResult(
                drawable = BitmapDrawable(context.resources, cached),
                isSampled = false,
                dataSource = DataSource.DISK
            )
        }

        // 2. 캐시가 없으면 썸네일 추출
        val bitmap = loadVideoThumbnail(context, data) ?: return null

        // 3. 캐시에 저장
        ThumbnailSupport.write(diskCache, cacheKey, bitmap)

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = false,
            dataSource = DataSource.DISK
        )
    }

    private fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? {
        val targetMaxDimension = 512

        // 1. Android 10+ ContentResolver.loadThumbnail (시스템 캐시 고속 하드웨어 썸네일)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val size = Size(targetMaxDimension, targetMaxDimension)
                val thumb = context.contentResolver.loadThumbnail(uri, size, null)
                return downscaleIfNeeded(thumb, targetMaxDimension)
            } catch (_: Exception) {
            }
        }

        // 2. MediaMetadataRetriever (1.0초 지점 추출하여 인트로 블랙/회색 프레임 회피)
        try {
            val retriever = MediaMetadataRetriever()
            try {
                if (uri.scheme == ContentResolver.SCHEME_FILE || uri.path?.startsWith("/") == true) {
                    val path = uri.path ?: ""
                    if (File(path).exists()) {
                        retriever.setDataSource(path)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                } else {
                    retriever.setDataSource(context, uri)
                }

                // 1초 (1,000,000 마이크로초) 지점 프레임 우선 추출, 실패 시 0.5초 또는 첫 프레임
                val rawFrame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetMaxDimension, targetMaxDimension)
                        ?: retriever.getScaledFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetMaxDimension, targetMaxDimension)
                        ?: retriever.getScaledFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetMaxDimension, targetMaxDimension)
                        ?: retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } else {
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                }

                if (rawFrame != null) {
                    return downscaleIfNeeded(rawFrame, targetMaxDimension)
                }
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }

        // 3. 파일 경로가 있는 경우 레거시 ThumbnailUtils 폴백
        try {
            val path = uri.path
            if (!path.isNullOrBlank() && File(path).exists()) {
                @Suppress("DEPRECATION")
                val thumb = ThumbnailUtils.createVideoThumbnail(path, MediaStore.Images.Thumbnails.MINI_KIND)
                if (thumb != null) return downscaleIfNeeded(thumb, targetMaxDimension)
            }
        } catch (_: Exception) {
        }

        return null
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val maxEdge = maxOf(bitmap.width, bitmap.height)
        if (maxEdge <= maxDimension) return bitmap

        val scale = maxDimension.toFloat() / maxEdge
        val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)

        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        if (scaled != bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            // 모든 이미지 요청이 이 팩토리를 먼저 거치므로 IPC 없이 판별해야 한다(ThumbnailSupport 참고).
            if (ThumbnailSupport.isVideo(context, data, options)) {
                return VideoThumbnailFetcher(context, data, imageLoader.diskCache)
            }
            return null
        }
    }
}
