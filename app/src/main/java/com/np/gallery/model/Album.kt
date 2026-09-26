package com.np.gallery.model

import android.net.Uri
import java.text.NumberFormat
import java.util.Locale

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
    val isHidden: Boolean = false,
    // count의 사진/동영상 내역 (photoCount + videoCount == count)
    val photoCount: Int = 0,
    val videoCount: Int = 0
) {
    // 앨범을 가리키는 고유 키. 이름은 폴더마다 겹칠 수 있으므로(Camera 등) 경로를 우선한다.
    // albumFilter 값과 목록 key로 사용.
    val key: String get() = folderPath.ifBlank { name }
}

/**
 * 폴더 장수 문구: 둘 다 있으면 "사진 N · 동영상 M", 한 종류만 있으면 그 종류만. 둘 다 0이면 빈 문자열.
 * 숫자는 [locale]의 천 단위 구분 기호로 만들어 라벨 함수에 넘긴다(라벨은 plurals 리소스, count는 수량 선택용).
 */
fun formatMediaCounts(
    photoCount: Int,
    videoCount: Int,
    photoLabel: (count: Int, formatted: String) -> String,
    videoLabel: (count: Int, formatted: String) -> String,
    locale: Locale = Locale.getDefault(),
    separator: String = MEDIA_COUNT_SEPARATOR
): String {
    val nf = NumberFormat.getIntegerInstance(locale)
    val parts = ArrayList<String>(2)
    if (photoCount > 0) parts.add(photoLabel(photoCount, nf.format(photoCount)))
    if (videoCount > 0) parts.add(videoLabel(videoCount, nf.format(videoCount)))
    return parts.joinToString(separator)
}

const val MEDIA_COUNT_SEPARATOR = " · "
