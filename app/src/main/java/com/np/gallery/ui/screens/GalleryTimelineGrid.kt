package com.np.gallery.ui.screens

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.MediaThumbnailCell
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
    mimeTypeFilter: String?
) {
    val groupByDate by vm.groupByDate.collectAsState()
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
        val timelineItems by vm.timelineItems.collectAsState()
        // 드래그 선택 범위는 화면에 보이는 미디어 순서 기준 (날짜 헤더 제외)
        val orderedIds = remember(groupByDate, timelineItems, visibleItems) {
            if (groupByDate) timelineItems.flatMap { (_, group) -> group.map { it.id } }
            else visibleItems.map { it.id }
        }
        val gridState = rememberLazyGridState()
        val dragSelectState = rememberDragSelectState(gridState)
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
            // 전체 / 사진 / 동영상 필터 칩 (피커 모드는 요청 MIME을 그대로 유지)
            if (!pickerMode) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    com.np.gallery.ui.components.MediaTypeChips(
                        selected = mimeTypeFilter,
                        onSelect = { vm.setMimeTypeFilter(it) }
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
                        TimelineHeader(dateLabel = dateLabel, count = groupList.size, hasBackground = hasBackground)
                    }

                    // 그룹 내 사진/동영상 아이템
                    items(groupList, key = { it.id }) { item ->
                        MediaItemCard(
                            item = item,
                            isSelected = item.id in selection,
                            inSelectionMode = inSelection || (pickerMode && allowMultiple),
                            onClick = {
                                if (pickerMode) {
                                    if (allowMultiple) {
                                        vm.toggleSelect(item.id)
                                    } else {
                                        onPickItems(listOf(item))
                                    }
                                } else if (inSelection) {
                                    vm.toggleSelect(item.id)
                                } else {
                                    navController.navigate("viewer/${item.id}")
                                }
                            },
                            onLongClick = {
                                if (pickerMode) {
                                    if (allowMultiple) {
                                        vm.toggleSelect(item.id)
                                    } else {
                                        navController.navigate("viewer/${item.id}")
                                    }
                                } else {
                                    vm.toggleSelect(item.id)
                                }
                            }
                        )
                    }
                }
            } else {
                // 일반 단일 그리드 렌더링
                items(visibleItems, key = { it.id }) { item ->
                    MediaItemCard(
                        item = item,
                        isSelected = item.id in selection,
                        inSelectionMode = inSelection || (pickerMode && allowMultiple),
                        onClick = {
                            if (pickerMode) {
                                if (allowMultiple) {
                                    vm.toggleSelect(item.id)
                                } else {
                                    onPickItems(listOf(item))
                                }
                            } else if (inSelection) {
                                vm.toggleSelect(item.id)
                            } else {
                                navController.navigate("viewer/${item.id}")
                            }
                        },
                        onLongClick = {
                            if (pickerMode) {
                                if (allowMultiple) {
                                    vm.toggleSelect(item.id)
                                } else {
                                    navController.navigate("viewer/${item.id}")
                                }
                            } else {
                                vm.toggleSelect(item.id)
                            }
                        }
                    )
                }
            }
        }
    }
}

// 미디어 없음 안내 (검색어는 여기서만 구독)
@Composable
internal fun GalleryEmptyState(vm: GalleryViewModel) {
    val query by vm.query.collectAsState()
    val searchFilter by vm.searchFilter.collectAsState()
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
                text = stringResource(R.string.gallery_photo_count, count),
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
