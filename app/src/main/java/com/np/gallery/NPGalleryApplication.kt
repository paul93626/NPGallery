package com.np.gallery
 
import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache

// 앱 전역 Application: GIF 애니메이션 및 비디오 썸네일 프레임 추출 디코더 탑재
class NPGalleryApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        coil.Coil.setImageLoader(this)
        // 예전 버전이 cacheDir에 상한 없이 쌓던 썸네일 폴더 정리 (이제 Coil DiskCache 100MB 사용)
        Thread({ com.np.gallery.data.ThumbnailSupport.deleteLegacyThumbnailDirs(this) }, "np-cache-cleanup").apply {
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                // GIF 디코더 (Android 9+ ImageDecoderDecoder, 이하 GifDecoder)
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory(enforceMinimumFrameDelay = true))
                } else {
                    add(GifDecoder.Factory())
                }
                // 고품질 비디오 썸네일 Fetcher (Android 10+ loadThumbnail 및 1.0초 프레임 추출 & 디스크 캐시)
                add(com.np.gallery.data.VideoThumbnailFetcher.Factory(this@NPGalleryApplication))
                // 고속 이미지 썸네일 Fetcher (Android 10+ loadThumbnail 및 512px 디스크 캐시)
                add(com.np.gallery.data.ImageThumbnailFetcher.Factory(this@NPGalleryApplication))
                // 비디오 썸네일 프레임 디코더
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024) // 100MB
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
