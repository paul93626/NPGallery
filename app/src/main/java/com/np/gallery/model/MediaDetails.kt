package com.np.gallery.model

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import com.np.gallery.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 파일 상세 및 Exif 정보를 담는 데이터 클래스
data class MediaDetails(
    val displayName: String,
    val fullPath: String,
    val fileSize: Long,
    val resolution: String,
    val dateTaken: Long,
    val mimeType: String,
    val cameraModel: String? = null,
    val cameraMake: String? = null,
    val aperture: String? = null,
    val exposureTime: String? = null,
    val iso: String? = null,
    val focalLength: String? = null,
    val orientation: Int = 0,
    // 하위 호환용 필드 (val stored property로 정의하여 스마트 캐스트 지원)
    val path: String = fullPath,
    val sizeBytes: Long = fileSize,
    val shutterSpeed: String? = exposureTime,
    val formattedSize: String = ExifHelper.formatFileSize(fileSize),
    val formattedDate: String = ExifHelper.formatDate(dateTaken)
)

object ExifHelper {

    fun formatFileSize(size: Long): String {
        return when {
            size >= 1024 * 1024 * 1024 -> "%.2f GB".format(size / (1024.0 * 1024.0 * 1024.0))
            size >= 1024 * 1024 -> "%.2f MB".format(size / (1024.0 * 1024.0))
            size >= 1024 -> "%.1f KB".format(size / 1024.0)
            else -> "$size B"
        }
    }

    fun formatDate(timestamp: Long): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
    }

    fun parseExposure(exposureTimeStr: String?): String? {
        val exposure = exposureTimeStr?.toDoubleOrNull() ?: return exposureTimeStr
        return if (exposure >= 1.0) {
            "%.1fs".format(exposure)
        } else if (exposure > 0) {
            val denominator = Math.round(1.0 / exposure)
            "1/${denominator}s"
        } else {
            exposureTimeStr
        }
    }

    suspend fun loadDetails(context: Context, item: MediaItem): MediaDetails = withContext(Dispatchers.IO) {
        var realPath = item.fullPath.ifBlank { item.uri.path ?: "" }
        var cameraModel: String? = null
        var cameraMake: String? = null
        var aperture: String? = null
        var exposureTime: String? = null
        var iso: String? = null
        var focalLength: String? = null
        var orientation = item.orientation
        var width = item.width
        var height = item.height

        if (!item.isVideo) {
            try {
                context.contentResolver.openInputStream(item.uri)?.use { stream: InputStream ->
                    val exif = ExifInterface(stream)
                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                    cameraMake = make
                    cameraModel = when {
                        !make.isNullOrBlank() && !model.isNullOrBlank() -> {
                            if (model.startsWith(make, ignoreCase = true)) model else "$make $model"
                        }
                        !model.isNullOrBlank() -> model
                        !make.isNullOrBlank() -> make
                        else -> null
                    }

                    val fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER)
                    if (!fNumber.isNullOrBlank()) {
                        aperture = "f/$fNumber"
                    }

                    val expTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
                    if (!expTime.isNullOrBlank()) {
                        exposureTime = parseExposure(expTime)
                    }

                    @Suppress("DEPRECATION")
                    val isoVal = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                        ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
                    if (!isoVal.isNullOrBlank()) {
                        iso = "ISO $isoVal"
                    }

                    val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
                    if (focal > 0.0) {
                        focalLength = "%.1f mm".format(focal)
                    }

                    val exifOrientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_UNDEFINED
                    )
                    if (exifOrientation != ExifInterface.ORIENTATION_UNDEFINED) {
                        orientation = when (exifOrientation) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    }

                    val exifW = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    val exifH = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    if (exifW > 0 && exifH > 0) {
                        width = exifW
                        height = exifH
                    }
                }
            } catch (_: Exception) {}
        }

        val res = if (width > 0 && height > 0) "$width × $height" else context.getString(R.string.core_resolution_unknown)

        MediaDetails(
            displayName = item.displayName,
            fullPath = realPath,
            fileSize = item.size,
            resolution = res,
            dateTaken = item.dateTaken,
            mimeType = item.mimeType,
            cameraModel = cameraModel,
            cameraMake = cameraMake,
            aperture = aperture,
            exposureTime = exposureTime,
            iso = iso,
            focalLength = focalLength,
            orientation = orientation
        )
    }
}
