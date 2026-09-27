package com.np.gallery.model

import androidx.annotation.StringRes
import com.np.gallery.R

// 정렬 순서. 화면 표시 이름은 [labelRes] (strings.xml)
enum class SortOrder(@StringRes val labelRes: Int) {
    NEWEST(R.string.sort_newest),
    OLDEST(R.string.sort_oldest),
    NAME(R.string.core_sort_name_asc),
    NAME_DESC(R.string.core_sort_name_desc),
    SIZE(R.string.core_sort_size_desc),
    SIZE_ASC(R.string.core_sort_size_asc)
}


/** 미디어 목록을 [order]대로 정렬한다. 갤러리 목록과 탐색기 폴더 목록이 같은 규칙을 쓰도록 한 곳에 둔다. */
fun List<MediaItem>.sortedFor(order: SortOrder): List<MediaItem> = when (order) {
    SortOrder.NEWEST -> sortedByDescending { it.dateTaken }
    SortOrder.OLDEST -> sortedBy { it.dateTaken }
    SortOrder.NAME -> sortedBy { it.displayName.lowercase() }
    SortOrder.NAME_DESC -> sortedByDescending { it.displayName.lowercase() }
    SortOrder.SIZE -> sortedByDescending { it.size }
    SortOrder.SIZE_ASC -> sortedBy { it.size }
}
