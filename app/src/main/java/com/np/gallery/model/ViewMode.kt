package com.np.gallery.model

import androidx.annotation.StringRes
import com.np.gallery.R

// 갤러리 홈 화면의 4대 보기 모드 (QuickPic 스타일)
// [label]은 기존 UI 호환용(한국어 고정), 화면 표시에는 [labelRes]를 쓴다.
enum class ViewMode(val label: String, @StringRes val labelRes: Int) {
    ALBUMS_GRID("폴더 그리드", R.string.core_view_mode_albums_grid),
    ALBUMS_LIST("폴더 목록", R.string.core_view_mode_albums_list),
    EXPLORER("폴더 탐색기", R.string.core_view_mode_explorer),
    TIMELINE("전체 사진", R.string.core_view_mode_timeline)
}