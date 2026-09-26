package com.np.gallery.model

import androidx.annotation.StringRes
import com.np.gallery.R

// 정렬 순서. [label]은 기존 UI 호환용(한국어 고정), 화면 표시에는 [labelRes]를 쓴다.
enum class SortOrder(val label: String, @StringRes val labelRes: Int) {
    NEWEST("최신순", R.string.sort_newest),
    OLDEST("오래된순", R.string.sort_oldest),
    NAME("이름 오름차순 (A-Z)", R.string.core_sort_name_asc),
    NAME_DESC("이름 내림차순 (Z-A)", R.string.core_sort_name_desc),
    SIZE("크기 큰순", R.string.core_sort_size_desc),
    SIZE_ASC("크기 작은순", R.string.core_sort_size_asc)
}