package com.np.gallery.model

/**
 * 폴더 탐색기 보기 종류. [prefValue]는 설정에 저장되는 값(예전 문자열 "browser"/"tree"와 호환).
 */
enum class ExplorerViewType(val prefValue: String) {
    BROWSER("browser"), // 디렉토리 탐색기 (기본)
    TREE("tree");       // 폴더 트리

    companion object {
        fun fromPref(value: String?): ExplorerViewType = entries.firstOrNull { it.prefValue == value } ?: BROWSER
    }
}
