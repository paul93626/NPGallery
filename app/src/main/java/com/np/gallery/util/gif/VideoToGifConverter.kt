package com.np.gallery.util.gif

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import com.np.gallery.R
import com.np.gallery.model.GifResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * 동영상에서 고품질 GIF 움짤을 추출 및 인코딩하는 유틸리티
 */
object VideoToGifConverter {

    data class GifOptions(
        val startMs: Long,
        val durationMs: Long,
        val fps: Int = 10,
        val speed: Float = 1.0f,
        val targetWidth: Int = 400
    )

    data class VideoInfo(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val rotation: Int
    )

    data class ClampResult(
        val isValid: Boolean,
        val options: GifOptions,
        /** 사용자에게 보여줄 오류 메시지의 문자열 리소스 id (정상이면 null) */
        @StringRes val errorMessageRes: Int? = null
    )

    fun clampOptions(options: GifOptions, videoDurationMs: Long): ClampResult {
        if (videoDurationMs <= 0L) {
            return ClampResult(
                isValid = false,
                options = options,
                errorMessageRes = R.string.viewer_gif_error_invalid_duration
            )
        }

        val safeFps = if (options.fps <= 0) 10 else options.fps.coerceIn(1, 60)
        val safeSpeed = if (options.speed <= 0f) 1.0f else options.speed.coerceIn(0.1f, 5.0f)
        val safeTargetWidth = if (options.targetWidth <= 0) 400 else options.targetWidth.coerceIn(50, 1920)

        val safeStartMs = options.startMs.coerceIn(0L, maxOf(0L, videoDurationMs - 1L))
        val maxAvailableDuration = videoDurationMs - safeStartMs
        val requestedDuration = if (options.durationMs <= 0L) 1000L else options.durationMs
        val safeDurationMs = minOf(requestedDuration, maxAvailableDuration).coerceAtLeast(1L)

        return ClampResult(
            isValid = true,
            options = GifOptions(
                startMs = safeStartMs,
                durationMs = safeDurationMs,
                fps = safeFps,
                speed = safeSpeed,
                targetWidth = safeTargetWidth
            )
        )
    }

    fun getVideoInfo(context: Context, videoUri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, videoUri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            VideoInfo(duration, w, h, rotation)
        } catch (_: Exception) {
            VideoInfo(0L, 720, 1280, 0)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    /**
     * 프레임 비트맵을 영상의 실제 종횡비 및 회전 정보에 맞게 정렬하고 스케일링합니다.
     * MediaMetadataRetriever가 이미 회전된 프레임을 반환하는 경우(API 27+)와
     * 회전되지 않은 원본 프레임을 반환하는 경우를 모두 감지하여 왜곡과 중복 회전을 방지합니다.
     */
    fun adjustFrameOrientationAndScale(
        raw: Bitmap,
        rotation: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap {
        val targetIsPortrait = targetHeight > targetWidth
        val rawIsPortrait = raw.height > raw.width

        // 회전이 필요한지 판별:
        // 90도 또는 270도일 때: 타겟의 세로/가로 방향과 raw 비트맵의 방향이 다르면 아직 회전이 안 된 것이므로 회전 수행.
        // 이미 방향이 일치한다면 MediaMetadataRetriever가 이미 회전을 적용하여 반환한 것이므로 추가 회전 금지.
        val needsRotation = when (rotation) {
            90, 270 -> targetIsPortrait != rawIsPortrait
            180 -> true
            else -> false
        }

        val oriented = if (needsRotation) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated !== raw && !raw.isRecycled) {
                raw.recycle()
            }
            rotated
        } else {
            raw
        }

        val scaled = if (oriented.width != targetWidth || oriented.height != targetHeight) {
            val rescaled = Bitmap.createScaledBitmap(oriented, targetWidth, targetHeight, true)
            if (rescaled !== oriented && !oriented.isRecycled) {
                oriented.recycle()
            }
            rescaled
        } else {
            oriented
        }

        return scaled
    }

    suspend fun getPreviewFrame(context: Context, videoUri: Uri, timeMs: Long, targetWidth: Int = 360): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val timeUs = timeMs.coerceAtLeast(0L) * 1000L
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val videoW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val videoH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val isSwapped = rotation == 90 || rotation == 270
            val actualW = if (isSwapped) videoH else videoW
            val actualH = if (isSwapped) videoW else videoH
            val outWidth = targetWidth
            val outHeight = ((actualH.toFloat() / actualW.toFloat()) * outWidth).toInt().coerceAtLeast(1)

            val maxDim = maxOf(outWidth, outHeight)
            val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, maxDim, maxDim)
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            }

            if (rawBitmap != null) {
                adjustFrameOrientationAndScale(rawBitmap, rotation, outWidth, outHeight)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    suspend fun convert(
        context: Context,
        videoUri: Uri,
        options: GifOptions,
        onProgress: (current: Int, total: Int) -> Unit
    ): GifResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var tempFile: File? = null

        try {
            retriever.setDataSource(context, videoUri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val videoW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val videoH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0

            val clampedResult = clampOptions(options, duration)
            if (!clampedResult.isValid) {
                return@withContext GifResult.Failure(context.getString(clampedResult.errorMessageRes ?: R.string.viewer_gif_error_invalid_options))
            }
            val safeOptions = clampedResult.options
            val safeStartMs = safeOptions.startMs
            val safeDurationMs = safeOptions.durationMs
            val safeFps = safeOptions.fps
            val safeSpeed = safeOptions.speed
            val safeTargetWidth = safeOptions.targetWidth

            val isSwapped = rotation == 90 || rotation == 270
            val actualW = if (isSwapped) videoH else videoW
            val actualH = if (isSwapped) videoW else videoH

            val outWidth = safeTargetWidth
            val outHeight = ((actualH.toFloat() / actualW.toFloat()) * outWidth).toInt().coerceAtLeast(1)

            val frameIntervalMs = (1000L / safeFps).coerceAtLeast(33L)
            val totalFrames = ((safeDurationMs / frameIntervalMs).toInt()).coerceIn(1, 120)

            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val uniqueSuffix = UUID.randomUUID().toString().take(4)
            val finalFileName = "GIF_${timeStamp}_${uniqueSuffix}.gif"

            val tempFileName = "temp_GIF_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.gif"
            tempFile = File(context.cacheDir, tempFileName)

            val enc = AnimatedGifEncoder()
            enc.setQuality(10)
            enc.setRepeat(0)

            // 15 FPS 및 가변 배속에 대한 누적 딜레이(centisecond, 1cs = 10ms) 오차 보정
            val idealCsPerFrame = (100.0 / (safeFps * safeSpeed)).coerceAtLeast(2.0)
            var accumulatedDelayCs = 0
            var successFrames = 0

            val encodingSuccess = FileOutputStream(tempFile).use { os ->
                if (!enc.start(os)) {
                    return@withContext GifResult.Failure(context.getString(R.string.viewer_gif_error_encoder_init))
                }

                for (i in 0 until totalFrames) {
                    coroutineContext.ensureActive()

                    val frameTimeMs = safeStartMs + (i * frameIntervalMs)
                    val frameTimeUs = frameTimeMs * 1000L

                    var scaled: Bitmap? = null

                    try {
                        val maxDim = maxOf(outWidth, outHeight)
                        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST, maxDim, maxDim)
                        } else {
                            retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        }

                        if (raw == null) {
                            continue
                        }

                        scaled = adjustFrameOrientationAndScale(raw, rotation, outWidth, outHeight)

                        // 누적 오차를 반영한 프레임 딜레이 계산
                        val idealCumulativeCs = Math.round((successFrames + 1) * idealCsPerFrame).toInt()
                        val frameDelayCs = (idealCumulativeCs - accumulatedDelayCs).coerceAtLeast(2)
                        accumulatedDelayCs += frameDelayCs
                        enc.setDelayCentiseconds(frameDelayCs)

                        val added = enc.addFrame(scaled)
                        if (!added) {
                            return@withContext GifResult.Failure(context.getString(R.string.viewer_gif_error_frame_encode, i + 1))
                        }
                        successFrames++
                    } finally {
                        if (scaled != null && !scaled.isRecycled) {
                            scaled.recycle()
                        }
                    }

                    onProgress(i + 1, totalFrames)
                }

                if (successFrames == 0) {
                    return@withContext GifResult.Failure(context.getString(R.string.viewer_gif_error_no_frames))
                }

                val finishOk = enc.finish()
                if (!finishOk) {
                    return@withContext GifResult.Failure(context.getString(R.string.viewer_gif_error_encoder_finish))
                }
                os.flush()
                true
            }

            if (!encodingSuccess) {
                return@withContext GifResult.Failure(context.getString(R.string.viewer_gif_error_file_create))
            }

            val totalDurationMs = accumulatedDelayCs * 10L
            saveGifToMediaStore(
                context = context,
                sourceFile = tempFile,
                displayName = finalFileName,
                frameCount = successFrames,
                durationMs = totalDurationMs
            )
        } catch (e: CancellationException) {
            GifResult.Cancelled
        } catch (e: OutOfMemoryError) {
            GifResult.Failure(context.getString(R.string.viewer_gif_error_out_of_memory), e)
        } catch (e: Exception) {
            GifResult.Failure(
                context.getString(
                    R.string.viewer_gif_error_conversion,
                    e.message ?: context.getString(R.string.viewer_gif_error_unknown)
                ),
                e
            )
        } finally {
            tempFile?.let {
                if (it.exists()) {
                    try { it.delete() } catch (_: Exception) {}
                }
            }
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun saveGifToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        frameCount: Int,
        durationMs: Long
    ): GifResult {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return GifResult.Failure(context.getString(R.string.viewer_gif_error_temp_empty))
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
            put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GIF")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                val targetDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "GIF"
                )
                if (!targetDir.exists()) {
                    targetDir.mkdirs()
                }
                val targetFile = File(targetDir, displayName)
                put(MediaStore.Images.Media.DATA, targetFile.absolutePath)
            }
        }

        var uri: Uri? = null
        var isSuccess = false
        try {
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return GifResult.Failure(context.getString(R.string.viewer_gif_error_mediastore_insert))

            val outputStream = resolver.openOutputStream(uri)
                ?: return GifResult.Failure(context.getString(R.string.viewer_gif_error_mediastore_stream))

            outputStream.use { out ->
                sourceFile.inputStream().use { input ->
                    val copied = input.copyTo(out)
                    if (copied <= 0L || copied != sourceFile.length()) {
                        throw IOException(context.getString(R.string.viewer_gif_error_copy_mismatch, sourceFile.length(), copied))
                    }
                }
                out.flush()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val updateValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                val rowsUpdated = resolver.update(uri, updateValues, null, null)
                if (rowsUpdated <= 0) {
                    return GifResult.Failure(context.getString(R.string.viewer_gif_error_mediastore_pending))
                }
            } else {
                val targetDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "GIF"
                )
                val targetFile = File(targetDir, displayName)
                if (targetFile.exists()) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        arrayOf("image/gif"),
                        null
                    )
                }
            }

            isSuccess = true
            return GifResult.Success(
                uri = uri,
                frameCount = frameCount,
                durationMs = durationMs
            )
        } catch (e: Exception) {
            return GifResult.Failure(
                context.getString(
                    R.string.viewer_gif_error_save,
                    e.message ?: context.getString(R.string.viewer_gif_error_unknown)
                ),
                e
            )
        } finally {
            if (!isSuccess && uri != null) {
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Exception) {}
            }
        }
    }
}
