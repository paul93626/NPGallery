package com.np.gallery.model

import androidx.annotation.StringRes
import com.np.gallery.R

/**
 * 폴더(앨범) 뷰 전용 정렬 기준 (사진 정렬과 독립적)
 * [label]은 기존 UI 호환용(한국어 고정), 화면 표시에는 [labelRes]를 쓴다.
 */
enum class FolderSortOrder(val label: String, @StringRes val labelRes: Int) {
    NAME("이름 오름차순 (A-Z)", R.string.core_sort_name_asc),
    NAME_DESC("이름 내림차순 (Z-A)", R.string.core_sort_name_desc),
    NEWEST("최신사진 기준", R.string.core_folder_sort_newest),
    COUNT_DESC("항목 많은순", R.string.core_folder_sort_count_desc),
    COUNT_ASC("항목 적은순", R.string.core_folder_sort_count_asc)
}