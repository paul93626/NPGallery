package com.np.gallery.ui.screens

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.FastScroller
import com.np.gallery.ui.components.MediaThumbnailCell
import com.np.gallery.ui.components.GridListToggle
import com.np.gallery.ui.components.MediaListRow
import com.np.gallery.ui.components.MediaListScreen
import com.np.gallery.ui.components.dragSelect
import com.np.gallery.ui.components.rememberDragSelectState

// 전체 사진 (타임라인 미디어 그리드) 또는 특정 앨범 진입 상태의 미디어 그리드
@Composable
internal fun GalleryMediaGrid(
    navController: NavController,
    vm: GalleryViewModel,
    columns: Int,
    visibleItems: List<MediaItem>,
    selection: Set<Long>,
    inSelection: Boolean,
    pickerMode: Boolean,
    allowMultiple: Boolean,
    onPickItems: (List<MediaItem>) -> Unit,
    listScreen: String = MediaListScreen.TIMELINE
) {
    val vmGroupByDate by vm.groupByDate.collectAsStateWithLifecycle()
    // 즐겨찾기는 전체 라이브러리 기준 timelineItems를 쓰지 않으므로 날짜 그룹핑 끔
    val groupByDate = vmGroupByDate && listScreen != MediaListScreen.FAVORITES
    val hasBackground = rememberHasAppBackground(vm)
    var accumulatedZoom by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 핀치 줌으로 열 수 동적 조절 (QuickPic 스타일)
            .pointerInput(columns) {
                detectTransformGestures { _, _, zoom, _ ->
                    accumulatedZoom *= zoom
                    if (accumulatedZoom > 1.35f) {
                        // 핀치 아웃: 줌인 -> 컬럼 수 감소 (최소 2열)
                        if (columns > 2) vm.setColumns(columns - 1)
                        accumulatedZoom = 1f
                    } else if (accumulatedZoom < 0.75f) {
                        // 핀치 인: 줌아웃 -> 컬럼 수 증가 (최대 6열)
                        if (columns < 6) vm.setColumns(columns + 1)
                        accumulatedZoom = 1f
                    }
                }
            }
    ) {
        // 타임라인을 실제로 볼 때만 구독 → 탐색기 모드 시작 시 날짜 그룹핑 계산을 하지 않음
        val timelineSnapshot by vm.timelineItems.collectAsStateWithLifecycle()
        val timelineHiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
        val timelineItems = if (timelineHiddenVisible) timelineSnapshot else
            timelineSnapshot.mapValues { (_, group) -> group.filterNot { it.isHidden } }.filterValues { it.isNotEmpty() }
        // 드래그 선택 범위는 화면에 보이는 미디어 순서 기준 (날짜 헤더 제외)
        val orderedIds = remember(groupByDate, timelineItems, visibleItems) {
            if (groupByDate) timelineItems.flatMap { (_, group) -> group.map { it.id } }
            else visibleItems.map { it.id }
        }
        val gridState = rememberLazyGridState()
        val dragSelectState = rememberDragSelectState(gridState)
        val listModeScreens by vm.listModeScreens.collectAsStateWithLifecycle()
        val isList = listScreen in listModeScreens
        // 목록 보기면 미디어 한 칸이 한 줄 전체를 차지한다 (그리드·드래그 선택·날짜 헤더 구조는 그대로)
        fun itemSpan(maxLineSpan: Int) = GridItemSpan(if (isList) maxLineSpan else 1)
        val onItemClick: (MediaItem) -> Unit = { item ->
            if (pickerMode) {
                if (allowMultiple) vm.toggleSelect(item.id) else onPickItems(listOf(item))
            } else if (inSelection) {
                vm.toggleSelect(item.id)
            } else {
                navController.navigate("viewer/${item.id}")
            }
        }
        val onItemLongClick: (MediaItem) -> Unit = { item ->
            if (pickerMode && !allowMultiple) navController.navigate("viewer/${item.id}")
            else vm.toggleSelect(item.id)
        }
        val mediaCell: @Composable (MediaItem) -> Unit = { item ->
            if (isList) {
                MediaListRow(
                    item = item,
                    isSelected = item.id in selection,
                    inSelectionMode = inSelection || (pickerMode && allowMultiple),
                    onClick = { onItemClick(item) },
                    onLongClick = { onItemLongClick(item) }
                )
            } else {
                MediaItemCard(
                    item = item,
                    isSelected = item.id in selection,
                    inSelectionMode = inSelection || (pickerMode && allowMultiple),
                    onClick = { onItemClick(item) },
                    onLongClick = { onItemLongClick(item) }
                )
            }
        }
        // 핀치로 열 수가 바뀌거나 항목이 추가·삭제될 때 칸이 새 자리로 미끄러져 감
        val placementReduced = com.np.gallery.ui.components.LocalReducedMotion.current
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(bottom = 80.dp, top = 2.dp, start = 2.dp, end = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxSize()
                .dragSelect(
                    state = dragSelectState,
                    orderedIds = orderedIds,
                    selection = { vm.selection.value },
                    onSelectionChange = vm::setSelection,
                    enabled = !pickerMode || allowMultiple
                )
        ) {
            // 그리드/목록 전환 (오른쪽 정렬)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f))
                    GridListToggle(
                        isList = isList,
                        onToggle = { vm.setListMode(listScreen, !isList) },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            }
            if (groupByDate) {
                // 날짜별 타임라인 그룹 헤더 및 아이템 렌더링
                timelineItems.forEach { (dateLabel, groupList) ->
                    // 그룹 헤더
                    item(
                        key = "header_$dateLabel",
                        span = { GridItemSpan(columns) }
                    ) {
                        Box(placement(placementReduced)) {
                            TimelineHeader(dateLabel = dateLabel, count = groupList.size, hasBackground = hasBackground)
                        }
                    }

                    // 그룹 내 사진/동영상 아이템 (목록 보기면 한 줄 전체 폭)
                    items(groupList, key = { it.id }, span = { itemSpan(maxLineSpan) }) { item ->
                        Box(placement(placementReduced)) { mediaCell(item) }
                    }
                }
            } else {
                // 일반 단일 그리드 렌더링
                items(visibleItems, key = { it.id }, span = { itemSpan(maxLineSpan) }) { item ->
                    Box(placement(placementReduced)) { mediaCell(item) }
                }
            }
        }
        // 드래그 스크롤바: 말풍선 날짜는 화면 맨 위 미디어 기준 (그룹핑 여부와 무관하게 timelineItems 사용)
        val labelById = remember(timelineItems) {
            HashMap<Long, String>().apply {
                timelineItems.forEach { (date, group) -> group.forEach { put(it.id, date) } }
            }
        }
        FastScroller(
            gridState = gridState,
            label = {
                val key = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key is Long }?.key as? Long
                key?.let { labelById[it] }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 8.dp, bottom = 96.dp)
        )
    }
}

// 미디어 없음 안내 (검색어는 여기서만 구독)
@Composable
internal fun GalleryEmptyState(vm: GalleryViewModel) {
    val query by vm.query.collectAsStateWithLifecycle()
    val searchFilter by vm.searchFilter.collectAsStateWithLifecycle()
    val hasBackground = rememberHasAppBackground(vm)
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (query.isNotBlank() || !searchFilter.isDefault) stringResource(R.string.no_search_results) else stringResource(R.string.gallery_no_media_to_show),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.readableOverBackground(hasBackground)
        )
    }
}

// 즐겨찾기 없음 안내
@Composable
internal fun FavoritesEmptyState(hasBackground: Boolean) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.readableOverBackground(hasBackground)
        ) {
            Icon(
                Icons.Filled.FavoriteBorder,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Text(
                stringResource(R.string.gallery_favorites_empty),
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.gallery_favorites_empty_hint),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

// 타임라인 스티키 헤더 컴포넌트 (배경 이미지가 있으면 불투명 둥근 받침 위에)
@Composable
private fun TimelineHeader(dateLabel: String, count: Int, hasBackground: Boolean = false) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        color = if (hasBackground) MaterialTheme.colorScheme.surface.copy(alpha = READABLE_SURFACE_ALPHA) else Color.Transparent,
        shape = if (hasBackground) RoundedCornerShape(12.dp) else RectangleShape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (hasBackground) Modifier.padding(horizontal = 10.dp, vertical = 6.dp) else Modifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = pluralStringResource(R.plurals.gallery_photo_count, count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// 미디어 아이템 썸네일 카드 컴포넌트 (갤러리·즐겨찾기 화면 모양: 공용 MediaThumbnailCell 기본값)
@Composable
fun MediaItemCard(
    item: MediaItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    MediaThumbnailCell(
        item = item,
        isSelected = isSelected,
        inSelectionMode = inSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick
    )
}


// 칸 위치 이동 애니메이션 (foundation 1.6: animateItem() 대신 animateItemPlacement)
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun androidx.compose.foundation.lazy.grid.LazyGridItemScope.placement(reduced: Boolean): Modifier =
    if (reduced) Modifier
    else Modifier.animateItemPlacement(
        androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.EaseOutQuint)
    )
