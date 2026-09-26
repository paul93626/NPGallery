package com.np.gallery.model

import android.net.Uri

// 갤러리 미디어 1건 (이미지 / 비디오)
// @Immutable: Uri 필드 때문에 Compose가 불안정 타입으로 보고 그리드 셀을 매번 재구성하던 것을 막음 (값은 생성 후 바뀌지 않음)
@androidx.compose.runtime.Immutable
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val dateTaken: Long,
    val width: Int,
    val height: Int,
    val size: Long,
    val bucketName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val duration: Long = 0L, // 밀리초 (비디오)
    val orientation: Int = 0,
    val relativePath: String = "",
    val fullPath: String = "",
    val isHidden: Boolean = false
)

