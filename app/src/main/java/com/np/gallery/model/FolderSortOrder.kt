package com.np.gallery.model

import androidx.annotation.StringRes
import com.np.gallery.R

/**
 * 폴더(앨범) 뷰 전용 정렬 기준 (사진 정렬과 독립적). 화면 표시 이름은 [labelRes] (strings.xml)
 */
enum class FolderSortOrder(@StringRes val labelRes: Int) {
    NAME(R.string.core_sort_name_asc),
    NAME_DESC(R.string.core_sort_name_desc),
    NEWEST(R.string.core_folder_sort_newest),
    COUNT_DESC(R.string.core_folder_sort_count_desc),
    COUNT_ASC(R.string.core_folder_sort_count_asc)
}
