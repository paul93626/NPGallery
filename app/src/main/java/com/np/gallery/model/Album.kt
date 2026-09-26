package com.np.gallery.model

import android.net.Uri

enum class AlbumViewMode {
    GRID,
    LIST
}

// 앨범(폴더) 요약
@androidx.compose.runtime.Immutable
data class Album(
    val name: String,
    val coverUri: Uri?,
    val count: Int,
    val relativePath: String = "",
    val folderPath: String = "",
    val isHidden: Boolean = false
) {
    // 앨범을 가리키는 고유 키. 이름은 폴더마다 겹칠 수 있으므로(Camera 등) 경로를 우선한다.
    // albumFilter 값과 목록 key로 사용.
    val key: String get() = folderPath.ifBlank { name }
}
