package com.np.gallery.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import com.np.gallery.model.ViewMode
import com.np.gallery.ui.ClipboardState
import com.np.gallery.ui.GalleryViewModel

// 상단 바: 피커 모드 / 다중 선택 / 이동·복사 대기 / 평상시 중 하나를 표시
@Composable
internal fun GalleryTopBar(
    navController: NavController,
    vm: GalleryViewModel,
    state: GalleryScreenState,
    pickerMode: Boolean,
    allowMultiple: Boolean,
    onPickItems: (List<MediaItem>) -> Unit,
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
            onPickItems = onPickItems,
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
    onPickItems: (List<MediaItem>) -> Unit,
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
                    Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.gallery_cd_exit_folder))
                }
            } else {
                IconButton(onClick = onCancelPicker) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                }
            }
        },
        actions = {
            // 검색 버튼
            IconButton(onClick = { state.showSearchBar = !state.showSearchBar }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
            }

            if (allowMultiple) {
                // 전체 선택
                IconButton(onClick = { vm.selectAllVisible() }) {
                    Icon(Icons.Filled.SelectAll, contentDescription = stringResource(R.string.select_all))
                }
                if (selection.isNotEmpty()) {
                    // 선택 해제
                    IconButton(onClick = { vm.clearSelection() }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.deselect))
                    }
                    // 완료 버튼
                    Button(
                        onClick = {
                            val selectedItems = vm.getSelectedMediaItems()
                            if (selectedItems.isNotEmpty()) {
                                onPickItems(selectedItems)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(stringResource(R.string.gallery_picker_done_count, selection.size), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceVariant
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
    val context = LocalContext.current
    val groupByDate by vm.groupByDate.collectAsState()
    val explorerViewType by vm.explorerViewType.collectAsState()
    val trashEnabled by vm.trashEnabled.collectAsState()
    val trashItems by vm.trashItems.collectAsState()
    val showHidden by vm.showHidden.collectAsState()
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsState()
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
                        text = stringResource(R.string.gallery_media_count, visibleItemCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.tab_gallery),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        navigationIcon = {
            if (albumFilter != null) {
                IconButton(onClick = { vm.setAlbumFilter(null) }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.gallery_cd_back_to_all))
                }
            }
        },
        actions = {
            // 검색창 토글
            IconButton(onClick = {
                state.showSearchBar = !state.showSearchBar
                if (!state.showSearchBar) vm.setQuery("")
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
                        text = { Text(stringResource(R.string.gallery_view_menu_folders, if (isFolders) "✓" else "")) },
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.ALBUMS_GRID)
                            state.showViewModeMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_all_photos, if (isTimeline) "✓" else "")) },
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.TIMELINE)
                            state.showViewModeMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_tree, if (isTree) "✓" else "")) },
                        onClick = {
                            vm.setAlbumFilter(null)
                            vm.setViewMode(ViewMode.EXPLORER)
                            vm.setExplorerViewType(com.np.gallery.model.ExplorerViewType.TREE)
                            state.showViewModeMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_view_menu_explorer, if (isExplorer) "✓" else "")) },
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
                            text = { Text(stringResource(R.string.gallery_column_menu_item, col, if (col == columns) "✓" else "")) },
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
                                    Toast.makeText(context, folderNotFoundMsg, Toast.LENGTH_SHORT).show()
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
                            navController.navigate("favorites")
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
                                Toast.makeText(context, hiddenItemsHiddenMsg, Toast.LENGTH_SHORT).show()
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
            containerColor = if (appBackgroundUri != null) Color.Transparent else MaterialTheme.colorScheme.surface,
            scrolledContainerColor = if (appBackgroundUri != null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer
        )
    )
}

// 검색창 애니메이션 (검색어는 여기서만 구독 → 입력할 때마다 화면 전체가 다시 그려지지 않음)
@Composable
internal fun ColumnScope.GallerySearchBar(vm: GalleryViewModel, state: GalleryScreenState) {
    val query by vm.query.collectAsState()
    AnimatedVisibility(
        visible = state.showSearchBar,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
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
    }
}
