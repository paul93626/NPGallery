package com.np.gallery.model

// 갤러리 홈 화면의 4대 보기 모드 (QuickPic 스타일)
enum class ViewMode(val label: String) {
    ALBUMS_GRID("폴더 그리드"),
    ALBUMS_LIST("폴더 목록"),
    EXPLORER("폴더 탐색기"),
    TIMELINE("전체 사진")
}
