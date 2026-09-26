package com.np.gallery.util

import android.content.Context
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * GIF 및 애니메이션 WebP 등 움직이는 이미지 형식을 초고속으로 판별하는 유틸리티
 */
object AnimatedImageHelper {
    // 빠른 판별을 위한 LRU 메모리 캐시 (최대 2000개 URI/경로 결과 보관)
    private val animatedCache = LruCache<String, Boolean>(2000)

    /**
     * 메인 스레드에서 즉시 반환 가능한 초고속 판별 (디스크 I/O 절대 수행 안 함)
     * - GIF: 확장자/MIME으로 즉시 true
     * - WebP: 메모리 캐시에 존재할 때만 해당 캐시값 반환, 미캐시 시 false 반환
     */
    fun isFastAnimated(
        mimeType: String? = null,
        displayName: String? = null,
        fullPath: String? = null,
        uri: Uri? = null
    ): Boolean {
        val key = fullPath?.takeIf { it.isNotBlank() } ?: uri?.toString()
        if (key != null) {
            animatedCache.get(key)?.let { return it }
        }

        val isGif = mimeType?.contains("gif", ignoreCase = true) == true ||
                displayName?.endsWith(".gif", ignoreCase = true) == true ||
                fullPath?.endsWith(".gif", ignoreCase = true) == true ||
                uri?.toString()?.endsWith(".gif", ignoreCase = true) == true

        if (isGif) {
            if (key != null) animatedCache.put(key, true)
            return true
        }

        return false
    }

    /**
     * Dispatchers.IO에서 비동기로 WebP 헤더를 파싱하여 애니메이션 여부를 확인
     */
    suspend fun isAnimatedAsync(
        context: Context,
        uri: Uri,
        mimeType: String? = null,
        displayName: String? = null,
        fullPath: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val key = fullPath?.takeIf { it.isNotBlank() } ?: uri.toString()
        animatedCache.get(key)?.let { return@withContext it }

        // GIF 확인
        if (isFastAnimated(mimeType, displayName, fullPath, uri)) {
            return@withContext true
        }

        // WebP 확인
        val isWebp = mimeType?.contains("webp", ignoreCase = true) == true ||
                displayName?.endsWith(".webp", ignoreCase = true) == true ||
                fullPath?.endsWith(".webp", ignoreCase = true) == true ||
                uri.toString().endsWith(".webp", ignoreCase = true)

        if (isWebp) {
            val isAnim = checkWebpIsAnimated(context, uri, fullPath)
            animatedCache.put(key, isAnim)
            return@withContext isAnim
        }

        animatedCache.put(key, false)
        false
    }

    /**
     * 해당 미디어가 움직이는 애니메이션 이미지(GIF 또는 애니메이션 WebP)인지 판별 (기존 동기 호환용)
     */
    fun isAnimated(
        context: Context,
        uri: Uri,
        mimeType: String? = null,
        displayName: String? = null,
        fullPath: String? = null
    ): Boolean {
        val key = fullPath?.takeIf { it.isNotBlank() } ?: uri.toString()
        animatedCache.get(key)?.let { return it }

        // 1. GIF 파일 검사 (확장자, MIME 타입, 파일명)
        val isGif = mimeType?.contains("gif", ignoreCase = true) == true ||
                displayName?.endsWith(".gif", ignoreCase = true) == true ||
                fullPath?.endsWith(".gif", ignoreCase = true) == true ||
                uri.toString().endsWith(".gif", ignoreCase = true)

        if (isGif) {
            animatedCache.put(key, true)
            return true
        }

        // 2. WebP 파일 검사 -> 애니메이션 WebP 헤더(VP8X + Animation flag) 확인
        val isWebp = mimeType?.contains("webp", ignoreCase = true) == true ||
                displayName?.endsWith(".webp", ignoreCase = true) == true ||
                fullPath?.endsWith(".webp", ignoreCase = true) == true ||
                uri.toString().endsWith(".webp", ignoreCase = true)

        if (isWebp) {
            val isAnim = checkWebpIsAnimated(context, uri, fullPath)
            animatedCache.put(key, isAnim)
            return isAnim
        }

        animatedCache.put(key, false)
        return false
    }

    /**
     * WebP 파일 바이너리 헤더(첫 21바이트)를 직접 파싱하여 애니메이션 플래그 여부 확인
     * WebP 규격:
     * - 0..3: "RIFF"
     * - 4..7: File Size
     * - 8..11: "WEBP"
     * - 12..15: "VP8X" (애니메이션이 포함된 WebP는 규격상 첫 청크가 반드시 VP8X이어야 함)
     * - 16..19: Chunk Size (10)
     * - 20: Flags byte (bit 1 = 0x02 이면 Animation)
     */
    private fun checkWebpIsAnimated(context: Context, uri: Uri, fullPath: String?): Boolean {
        return try {
            val stream: InputStream? = if (!fullPath.isNullOrBlank()) {
                val file = File(fullPath)
                if (file.exists() && file.canRead()) {
                    FileInputStream(file)
                } else {
                    context.contentResolver.openInputStream(uri)
                }
            } else {
                context.contentResolver.openInputStream(uri)
            }

            stream?.use { input ->
                val header = ByteArray(21)
                var totalRead = 0
                while (totalRead < 21) {
                    val count = input.read(header, totalRead, 21 - totalRead)
                    if (count <= 0) break
                    totalRead += count
                }
                if (totalRead >= 21) {
                    val isRiff = header[0] == 'R'.code.toByte() &&
                            header[1] == 'I'.code.toByte() &&
                            header[2] == 'F'.code.toByte() &&
                            header[3] == 'F'.code.toByte()
                    val isWebp = header[8] == 'W'.code.toByte() &&
                            header[9] == 'E'.code.toByte() &&
                            header[10] == 'B'.code.toByte() &&
                            header[11] == 'P'.code.toByte()
                    val isVp8x = header[12] == 'V'.code.toByte() &&
                            header[13] == 'P'.code.toByte() &&
                            header[14] == '8'.code.toByte() &&
                            header[15] == 'X'.code.toByte()
                    val hasAnimFlag = (header[20].toInt() and 0x02) != 0

                    isRiff && isWebp && isVp8x && hasAnimFlag
                } else {
                    false
                }
            } ?: false
        } catch (_: Exception) {
            false
        }
    }
}
