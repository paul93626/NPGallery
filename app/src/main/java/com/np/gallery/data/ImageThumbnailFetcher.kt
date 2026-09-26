package com.np.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 그리드 및 앨범 썸네일(is_thumbnail == true) 전용 Fetcher.
 * Android 10+ 시스템 썸네일(512px)을 받아 Coil DiskCache에 JPEG로 캐시한다.
 * 뷰어 화면의 원본 고해상도 로딩에는 관여하지 않는다.
 */
class ImageThumbnailFetcher(
    private val context: Context,
    private val data: Uri,
    private val diskCache: DiskCache?
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val cacheKey = "ithumb:$data"

        // 1. 디스크 캐시 적중
        ThumbnailSupport.read(diskCache, cacheKey)?.let { cached ->
            return@withContext DrawableResult(
                drawable = BitmapDrawable(context.resources, cached),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }

        // 2. 썸네일 추출 (Android 10+ 시스템 썸네일 또는 BitmapFactory 샘플링)
        val bitmap = loadThumbnail(context, data) ?: return@withContext null

        // 3. 캐시에 저장
        ThumbnailSupport.write(diskCache, cacheKey, bitmap)

        DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun loadThumbnail(context: Context, uri: Uri): Bitmap? {
        // Android 10+ ContentResolver.loadThumbnail (MediaProvider 캐시 사용)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val thumb = context.contentResolver.loadThumbnail(uri, Size(THUMB_SIZE, THUMB_SIZE), null)
                // null이면 아래 수동 디코딩으로 폴백 (일부 provider URI는 예외 없이 null을 돌려줌)
                if (thumb != null) return thumb
            } catch (_: Exception) {}
        }

        // 이전 버전 또는 실패 시 다운샘플링 디코딩
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            var sampleSize = 1
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxDim / (sampleSize * 2) >= THUMB_SIZE) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { actualStream ->
                BitmapFactory.decodeStream(actualStream, null, decodeOpts)
            }
        } catch (_: Exception) {
            null
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val isThumb = options.parameters.value("is_thumbnail") as? Boolean ?: false
            if (!isThumb) return null

            // 움직이는 이미지(GIF/애니메이션 WebP)는 정적 썸네일 캐시를 건너뛰어 애니메이션을 재생한다.
            // 그리드는 MIME을 파라미터로 넘기므로 IPC 없음. 커버처럼 MIME을 모를 때만 getType 조회.
            val mime = ThumbnailSupport.mimeTypeOf(context, data, options)
            if (mime?.contains("gif", ignoreCase = true) == true) return null
            if (mime?.contains("webp", ignoreCase = true) == true &&
                com.np.gallery.util.AnimatedImageHelper.isAnimated(context, data, mime, data.lastPathSegment)
            ) return null

            return ImageThumbnailFetcher(context, data, imageLoader.diskCache)
        }
    }

    private companion object {
        const val THUMB_SIZE = 512
    }
}
