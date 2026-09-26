package com.np.gallery.model

// 정렬 순서
enum class SortOrder(val label: String) {
    NEWEST("최신순"),
    OLDEST("오래된순"),
    NAME("이름 오름차순 (A-Z)"),
    NAME_DESC("이름 내림차순 (Z-A)"),
    SIZE("크기 큰순"),
    SIZE_ASC("크기 작은순")
}

