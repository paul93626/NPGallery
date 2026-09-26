package com.np.gallery.model

/**
 * 폴더(앨범) 뷰 전용 정렬 기준 (사진 정렬과 독립적)
 */
enum class FolderSortOrder(val label: String) {
    NAME("이름 오름차순 (A-Z)"),
    NAME_DESC("이름 내림차순 (Z-A)"),
    NEWEST("최신사진 기준"),
    COUNT_DESC("항목 많은순"),
    COUNT_ASC("항목 적은순")
}
