package com.np.gallery.model

/**
 * NP Gallery 전역에서 일관되게 사용할 지원 이미지 및 비디오 확장자 정의
 */
object MediaConstants {
    val SUPPORTED_IMAGE_EXTENSIONS: Set<String> = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "dng"
    )

    val SUPPORTED_VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "mkv", "webm", "avi", "3gp", "mov", "m4v", "wmv", "flv", "ts"
    )

    val ALL_SUPPORTED_EXTENSIONS: Set<String> = SUPPORTED_IMAGE_EXTENSIONS + SUPPORTED_VIDEO_EXTENSIONS

    fun isImage(extension: String): Boolean = extension.lowercase() in SUPPORTED_IMAGE_EXTENSIONS

    fun isVideo(extension: String): Boolean = extension.lowercase() in SUPPORTED_VIDEO_EXTENSIONS

    fun isSupported(extension: String): Boolean = extension.lowercase() in ALL_SUPPORTED_EXTENSIONS

    fun getMimeType(extension: String): String {
        val ext = extension.lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "dng" -> "image/x-adobe-dng"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "mov" -> "video/quicktime"
            "wmv" -> "video/x-ms-wmv"
            "flv" -> "video/x-flv"
            "ts" -> "video/mp2t"
            else -> if (isVideo(ext)) "video/$ext" else "image/$ext"
        }
    }
}
