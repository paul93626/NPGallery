package com.np.gallery.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.np.gallery.R
import com.np.gallery.data.SearchMediaType
import com.np.gallery.data.SearchPeriod
import com.np.gallery.model.MediaItem
import com.np.gallery.model.ViewMode
import com.np.gallery.ui.ClipboardState
import com.np.gallery.ui.GalleryViewModel
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

// 상단 바: 피커 모드 / 다중 선택 / 이동·복사 대기 / 평상시 중 하나를 표시
@Composable
internal fun GalleryTopBar(
    navController: NavController,
    vm: GalleryViewModel,
    state: GalleryScreenState,
    pickerMode: Boolean,
    allowMultiple: Boolean,
    onCancelPicker: () -> Unit,
    albumFilter: String?,
    selection: Set<Long>,
    selectedFolders: Set<String>,
    clipboard: ClipboardState?,
    visibleItems: List<MediaItem>,
    viewMode: ViewMode,
    columns: Int,
    appBackgroundUri: String?
) {
    val totalSelectedCount = selection.size + selectedFolders.size
    val inSelection = totalSelectedCount > 0
    if (pickerMode) {
        GalleryPickerTopBar(
            vm = vm,
            state = state,
            albumFilter = albumFilter,
            allowMultiple = allowMultiple,
            selection = selection,
            onCancelPicker = onCancelPicker,
            appBackgroundUri = appBackgroundUri
        )
    } else if (inSelection) {
        GallerySelectionTopBar(
            vm = vm,
            state = state,
            selection = selection,
            selectedFolders = selectedFolders,
            totalSelectedCount = totalSelectedCount,
            appBackgroundUri = appBackgroundUri
        )
    } else if (clipboard != null) {
        GalleryClipboardTopBar(
            vm = vm,
            state = state,
            clip = clipboard,
            albumFilter = albumFilter,
            visibleItems = visibleItems,
            viewMode = viewMode
        )
    } else {
        GalleryDefaultTopBar(
            navController = navController,
            vm = vm,
            state = state,
            albumFilter = albumFilter,
            visibleItemCount = visibleItems.size,
            viewMode = viewMode,
            columns = columns,
            appBackgroundUri = appBackgroundUri
        )
    }
}

// 외부 앱 연동 사진 선택 피커 모드 TopAppBar
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryPickerTopBar(
    vm: GalleryViewModel,
    state: GalleryScreenState,
    albumFilter: String?,
    allowMultiple: Boolean,
    selection: Set<Long>,
    onCancelPicker: () -> Unit,
    appBackgroundUri: String?
) {
    TopAppBar(
        title = {
            Column {
                if (albumFilter != null) {
                    Text(
                        text = vm.albumTitle(albumFilter) ?: "",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (allowMultiple) stringResource(R.string.gallery_picker_select_items_count, selection.size) else stringResource(R.string.gallery_picker_select_photo),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = if (allowMultiple) {
                            if (selection.isEmpty()) stringResource(R.string.gallery_picker_select_media) else stringResource(R.string.selected_count, selection.size)
                        } else {
                            stringResource(R.string.gallery_picker_select_media)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        },
        navigationIcon = {
            if (albumFilter != null) {
                IconButton(onClick = { vm.setAlbumFilter(null) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.gallery_cd_exit_folder))
                }
            } else {
                IconButton(onClick = onCancelPicker) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                }
            }
        },
        actions = {
            // 검색 버튼
            IconButton(onClick = {
                state.showSearchBar = !state.showSearchBar
                if (!state.showSearchBar) {
                    vm.setQuery("")
                    vm.resetSearchFilter()
                }
            }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
            }

            if (allowMultiple) {
                // 전체 선택 (아이콘만으로는 뜻이 모호해서 글자 버튼으로)
                TextButton(onClick = { vm.selectAllVisible() }) {
                    Text(stringResource(R.string.select_all), fontWeight = FontWeight.SemiBold)
                }
                if (selection.isNotEmpty()) {
                    // 선택 해제
                    IconButton(onClick = { vm.clearSelection() }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.deselect))
                    }
                }
                // 완료는 화면 아래 고정 바(GalleryPickerBottomBar)에서
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = READABLE_SURFACE_ALPHA) else MaterialTheme.colorScheme.surfaceVariant
        )
    )
}

// 평상시 TopAppBar (보기 모드 · 열 수 · 정렬 · 더보기 메뉴)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun GalleryDefaultTopBar(
    navController: NavController,
    vm: GalleryViewModel,
    state: GalleryScreenState,
    albumFilter: String?,
    visibleItemCount: Int,
    viewMode: ViewMode,
    columns: Int,
    appBackgroundUri: String?
) {
    val groupByDate by vm.groupByDate.collectAsStateWithLifecycle()
    val explorerViewType by vm.explorerViewType.collectAsStateWithLifecycle()
    val trashEnabled by vm.trashEnabled.collectAsStateWithLifecycle()
    val trashItems by vm.trashItems.collectAsStateWithLifecycle()
    val showHidden by vm.showHidden.collectAsStateWithLifecycle()
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsStateWithLifecycle()
    val folderNotFoundMsg = stringResource(R.string.gallery_toast_folder_not_found)
    val hiddenItemsHiddenMsg = stringResource(R.string.gallery_toast_hidden_items_hidden)

    TopAppBar(
        title = {
            if (albumFilter != null) {
                Column {
                    Text(
                        text = vm.albumTitle(albumFilter) ?: stringResource(R.string.tab_gallery),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = pluralStringResource(R.plurals.gallery_media_count, visibleItemCount, visibleItemCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = stringResource(if (viewMode == ViewMode.FAVORITES) R.string.gallery_favorites else R.string.tab_gallery),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        navigationIcon = {
            if (albumFilter != null) {
                IconButton(onClick = { vm.setAlbumFilter(null) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.gallery_cd_back_to_all))
                }
            }
        },
        actions = {
            // 검색창 토글
            IconButton(onClick = {
                state.showSearchBar = !state.showSearchBar
                if (!state.showSearchBar) {
                    vm.setQuery("")
                    vm.resetSearchFilter()
                }
            }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
            }

            // 날짜별 그룹핑 토글 버튼 (타임라인 또는 앨범 내부에서 유용)
            if (viewMode == ViewMode.TIMELINE || albumFilter != null) {
                IconButton(onClick = { vm.setGroupByDate(!groupByDate) }) {
                    Icon(
                        Icons.Filled.CalendarMonth,
                        contentDescription = stringResource(R.string.gallery_cd_toggle_group_by_date),
                        tint = if (groupByDate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. 보기 모드 드롭다운 메뉴 (폴더 / 모든 사진 / 폴더 Tree / 탐색기)
            Box {
                IconButton(onClick = { state.showViewModeMenu = true }) {
                    Icon(
                        Icons.Filled.GridView,
                        contentDescription = stringResource(R.string.gallery_cd_view_mode),
                        tint = if (state.showViewModeMenu) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = state.showViewModeMenu,
                    onDismissRequest = { state.showViewModeMenu = false }
                ) {
                    val isFolders = viewMode == ViewMode.ALBUMS_GRID || viewMode == ViewMode.ALBUMS_LIST
                    val isTimeline = viewMode == ViewMode.TIMELINE
                    val isTree = viewMode == ViewMode.EXPLORER && explorerViewType == com.np.gallery.model.ExplorerViewType.TREE
                    val isExplorer = viewMode == ViewMode.EXPLORER && explorerViewType == com.np.gallery.model.ExplorerViewType.BROWSER

                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_folders)) },
                        trailingIcon = if (isFolders) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.ALBUMS_GRID)
                            state.showViewModeMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_all_photos)) },
                        trailingIcon = if (isTimeline) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.TIMELINE)
                            state.showViewModeMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_tree)) },
                        trailingIcon = if (isTree) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.EXPLORER)
                            vm.setExplorerViewType(com.np.gallery.model.ExplorerViewType.TREE)
                            state.showViewModeMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_explorer)) },
                        trailingIcon = if (isExplorer) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.EXPLORER)
                            vm.setExplorerViewType(com.np.gallery.model.ExplorerViewType.BROWSER)
                            state.showViewModeMenu = false
                        }
                    )
                }
            }

            // 2. 2,3,4열 (열 수 조절) 기능 - 다른 아이콘(ViewColumn)으로 옆에 추가
            Box {
                val nextColumnLabel = stringResource(R.string.gallery_cd_next_column_count)
                val chooseColumnLabel = stringResource(R.string.gallery_cd_choose_column_count)
                // 탭: 2→3→…→6→2 순환, 길게 누르기: 열 수 선택 메뉴
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClickLabel = nextColumnLabel,
                            onLongClickLabel = chooseColumnLabel,
                            onClick = { vm.setColumns(if (columns >= 6) 2 else columns + 1) },
                            onLongClick = { state.showColumnMenu = true }
                        )
                ) {
                    Icon(
                        Icons.Filled.ViewColumn,
                        contentDescription = stringResource(R.string.gallery_cd_change_columns, columns),
                        tint = if (state.showColumnMenu) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = state.showColumnMenu,
                    onDismissRequest = { state.showColumnMenu = false }
                ) {
                    (2..6).forEach { col ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gallery_column_menu_item, col)) },
                            trailingIcon = if (col == columns) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                            onClick = {
                                vm.setColumns(col)
                                state.showColumnMenu = false
                            }
                        )
                    }
                }
            }

            // QP 정렬 다이얼로그 버튼
            IconButton(onClick = { state.showSortDialog = true }) {
                Icon(Icons.Filled.Sort, contentDescription = stringResource(R.string.sort))
            }

            // 오버플로우 메뉴 (⋮)
            Box {
                IconButton(onClick = { state.showOverflowMenu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.gallery_cd_more))
                }
                DropdownMenu(
                    expanded = state.showOverflowMenu,
                    onDismissRequest = { state.showOverflowMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_menu_new_album)) },
                        leadingIcon = {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                        },
                        onClick = {
                            state.showOverflowMenu = false
                            state.showCreateFolderDialog = true
                        }
                    )
                    if (albumFilter != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gallery_rename_folder)) },
                            leadingIcon = {
                                Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null)
                            },
                            onClick = {
                                state.showOverflowMenu = false
                                val resolved = vm.resolveFolder(albumFilter)
                                if (resolved != null) {
                                    state.folderToRename = resolved
                                    state.showRenameFolderDialog = true
                                } else {
                                    vm.showMessage(folderNotFoundMsg)
                                }
                            }
                        )
                    }
                    if (trashEnabled) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gallery_menu_trash_count, trashItems.size)) },
                            leadingIcon = {
                                Icon(Icons.Filled.Delete, contentDescription = null)
                            },
                            onClick = {
                                state.showOverflowMenu = false
                                state.showTrashDialog = true
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_favorites)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            state.showOverflowMenu = false
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.FAVORITES)
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(if (showHidden) stringResource(R.string.gallery_menu_hide_hidden) else stringResource(R.string.gallery_menu_show_hidden))
                        },
                        leadingIcon = {
                            Icon(
                                if (showHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            state.showOverflowMenu = false
                            if (showHidden) {
                                vm.setShowHidden(false)
                                vm.showMessage(hiddenItemsHiddenMsg)
                            } else {
                                if (hasHiddenPassword) {
                                    state.showVerifyPasswordDialog = true
                                } else {
                                    state.showCreatePasswordDialog = true
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Settings, contentDescription = null)
                        },
                        onClick = {
                            state.showOverflowMenu = false
                            navController.navigate("settings")
                        }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            // 배경 이미지 위에서도 제목·개수가 읽히도록 불투명 표면 (배경 이미지가 없으면 예전 그대로)
            containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surface.copy(alpha = READABLE_SURFACE_ALPHA) else MaterialTheme.colorScheme.surface,
            scrolledContainerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surface.copy(alpha = READABLE_SURFACE_ALPHA) else MaterialTheme.colorScheme.surfaceContainer
        )
    )
}

// 검색창 애니메이션 (검색어는 여기서만 구독 → 입력할 때마다 화면 전체가 다시 그려지지 않음)
@Composable
internal fun ColumnScope.GallerySearchBar(vm: GalleryViewModel, state: GalleryScreenState) {
    val query by vm.query.collectAsStateWithLifecycle()
    // 뒤로 가기(GalleryScreen) 등 어떤 경로로 닫혀도 필터가 남지 않게
    LaunchedEffect(state.showSearchBar) {
        if (!state.showSearchBar) vm.resetSearchFilter()
    }
    AnimatedVisibility(
        visible = state.showSearchBar,
        enter = expandVertically() + androidx.compose.animation.fadeIn(),
        exit = shrinkVertically() + androidx.compose.animation.fadeOut()
    ) {
        Column {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                placeholder = { Text(stringResource(R.string.gallery_search_placeholder)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.setQuery("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.gallery_cd_clear))
                        }
                    }
                },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            )
            SearchFilterChips(vm = vm, query = query)
        }
    }
}

// 검색창 아래 필터 칩 3줄: 종류 / 기간 / 폴더 + 결과 수·초기화 (검색창이 열려 있을 때만 구성됨)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchFilterChips(vm: GalleryViewModel, query: String) {
    val filter by vm.searchFilter.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    )

    // 1. 종류
    val typeDesc = stringResource(R.string.search_cd_type_filter)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .semantics { contentDescription = typeDesc }
    ) {
        listOf(
            SearchMediaType.ALL to R.string.search_type_all,
            SearchMediaType.PHOTO to R.string.search_type_photo,
            SearchMediaType.VIDEO to R.string.search_type_video
        ).forEach { (type, label) ->
            FilterChip(
                selected = filter.type == type,
                onClick = { vm.setSearchType(type) },
                label = { Text(stringResource(label)) },
                shape = CircleShape,
                colors = chipColors
            )
        }
    }

    // 2. 기간 (직접 선택은 날짜 범위 다이얼로그, 고른 뒤에는 칩에 범위 표시)
    val periodDesc = stringResource(R.string.search_cd_period_filter)
    // 피커 값은 UTC 자정이라 UTC로 포맷해야 날짜가 하루 밀리지 않는다
    val rangeFormat = remember { DateFormat.getDateInstance(DateFormat.SHORT).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .semantics { contentDescription = periodDesc }
    ) {
        listOf(
            SearchPeriod.ALL to R.string.search_period_all,
            SearchPeriod.TODAY to R.string.search_period_today,
            SearchPeriod.THIS_MONTH to R.string.search_period_this_month,
            SearchPeriod.THIS_YEAR to R.string.search_period_this_year
        ).forEach { (period, label) ->
            FilterChip(
                selected = filter.period == period,
                onClick = { vm.setSearchPeriod(period) },
                label = { Text(stringResource(label)) },
                shape = CircleShape,
                colors = chipColors
            )
        }
        val start = filter.customStartUtcMillis
        val customLabel = if (filter.period == SearchPeriod.CUSTOM && start != null) {
            stringResource(R.string.search_period_range, rangeFormat.format(Date(start)), rangeFormat.format(Date(filter.customEndUtcMillis ?: start)))
        } else {
            stringResource(R.string.search_period_custom)
        }
        FilterChip(
            selected = filter.period == SearchPeriod.CUSTOM,
            onClick = { showDatePicker = true },
            label = { Text(customLabel) },
            leadingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            shape = CircleShape,
            colors = chipColors
        )
    }

    // 3. 폴더 + 결과 수 / 초기화
    val folderPath = filter.folderPath
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        FilterChip(
            selected = folderPath != null,
            onClick = { showFolderPicker = true },
            label = {
                Text(
                    folderPath?.let { vm.albumTitle(it) } ?: stringResource(R.string.search_folder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            shape = CircleShape,
            colors = chipColors,
            modifier = Modifier.weight(1f, fill = false)
        )
        val filterActive = !filter.isDefault
        if (filterActive || query.isNotBlank()) {
            // 결과 수는 필터/검색 중일 때만 구독
            val resultsSnapshot by vm.visibleItems.collectAsStateWithLifecycle()
    val resultsHiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
    val results = if (resultsHiddenVisible) resultsSnapshot else resultsSnapshot.filterNot { it.isHidden }
            Text(
                pluralStringResource(R.plurals.search_result_count, results.size, results.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (filterActive) {
            TextButton(onClick = { vm.resetSearchFilter() }) {
                Text(stringResource(R.string.search_reset_filters))
            }
        }
    }

    if (showDatePicker) {
        SearchDateRangeDialog(
            initialStart = filter.customStartUtcMillis,
            initialEnd = filter.customEndUtcMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { s, e ->
                vm.setSearchCustomRange(s, e)
                showDatePicker = false
            }
        )
    }
    if (showFolderPicker) {
        SearchFolderDialog(
            vm = vm,
            selected = folderPath,
            onDismiss = { showFolderPicker = false },
            onSelect = {
                vm.setSearchFolder(it)
                showFolderPicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDateRangeDialog(
    initialStart: Long?,
    initialEnd: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long?) -> Unit
) {
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart,
        initialSelectedEndDateMillis = initialEnd
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedStartDateMillis?.let { onConfirm(it, pickerState.selectedEndDateMillis) } },
                enabled = pickerState.selectedStartDateMillis != null
            ) { Text(stringResource(R.string.search_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.search_cancel)) }
        }
    ) {
        DateRangePicker(
            state = pickerState,
            title = {
                Text(
                    stringResource(R.string.search_period_dialog_title),
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)
                )
            },
            modifier = Modifier.weight(1f)
        )
    }
}

// 미디어가 있는 폴더 목록 (Album.folderPath = 폴더 절대경로로 식별; 이름은 겹칠 수 있음)
@Composable
private fun SearchFolderDialog(
    vm: GalleryViewModel,
    selected: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    val albumsSnapshot by vm.albums.collectAsStateWithLifecycle()
    val albumsHiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
    val albums = if (albumsHiddenVisible) albumsSnapshot else albumsSnapshot.filterNot { it.isHidden }
    val folders = remember(albums) {
        albums.filter { it.folderPath.isNotBlank() && it.count > 0 }
            .distinctBy { it.folderPath }
            .sortedBy { it.name.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_folder_dialog_title)) },
        text = {
            if (folders.isEmpty()) {
                Text(stringResource(R.string.search_folder_empty))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(folders, key = { it.folderPath }) { album ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = album.folderPath == selected,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(album.folderPath) }
                                )
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = album.folderPath == selected, onClick = null)
                            Column(modifier = Modifier.padding(start = 12.dp)) {
                                Text(album.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    album.folderPath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.search_cancel)) }
        },
        dismissButton = {
            if (selected != null) {
                TextButton(onClick = { onSelect(null) }) { Text(stringResource(R.string.search_folder_clear)) }
            }
        }
    )
}

