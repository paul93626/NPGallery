package com.np.gallery.model

import androidx.annotation.StringRes
import com.np.gallery.R

// 갤러리 홈 화면의 4대 보기 모드 (QuickPic 스타일). 화면 표시 이름은 [labelRes] (strings.xml)
enum class ViewMode(@StringRes val labelRes: Int) {
    ALBUMS_GRID(R.string.core_view_mode_albums_grid),
    ALBUMS_LIST(R.string.core_view_mode_albums_list),
    EXPLORER(R.string.core_view_mode_explorer),
    TIMELINE(R.string.core_view_mode_timeline),
    FAVORITES(R.string.gallery_favorites)
}
