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
    val isHidden: Boolean = false,
    val dateModified: Long = 0L // 초 단위 (MediaStore DATE_MODIFIED). 썸네일 캐시 키에 사용
)



/**
 * MediaStore에 없는 파일(숨김 폴더 스캔 등)의 ID. 경로의 64비트 FNV-1a 해시.
 * 예전 `path.hashCode()`(32비트)는 충돌할 수 있었고 절반은 음수라 뷰어에서 "외부 미디어"로 오인돼 삭제가 막혔다.
 * 2^62 이상 양수로 만들어 MediaStore ID(작은 양수) 및 외부 미디어 ID(음수)와 겹치지 않게 한다.
 */
fun syntheticMediaId(path: String): Long {
    var h = -0x340d631b7bdddcdbL // FNV offset basis 0xcbf29ce484222325
    for (c in path) {
        h = h xor c.code.toLong()
        h *= 0x100000001b3L
    }
    return (h and Long.MAX_VALUE) or (1L shl 62)
}
