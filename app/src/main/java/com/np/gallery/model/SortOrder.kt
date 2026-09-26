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
