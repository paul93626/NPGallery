package com.np.gallery.ui.screens

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.model.FolderNode
import com.np.gallery.model.MEDIA_COUNT_SEPARATOR
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
import com.np.gallery.ui.components.MediaThumbnailCell
import com.np.gallery.ui.components.GridListToggle
import com.np.gallery.ui.components.MediaListRow
import com.np.gallery.ui.components.MediaListScreen
import com.np.gallery.ui.components.dragSelect
import com.np.gallery.ui.components.rememberDragSelectState
import com.np.gallery.ui.components.VideoBadgeStyle
import com.np.gallery.ui.components.bounceClickable
import com.np.gallery.ui.components.bounceCombinedClickable
import java.io.File

/**
 * 파일관리자+ 스타일의 정통 폴더 Tree 구조 및 디렉토리 탐색기
 * - 사진 유무와 무관하게 실제 파일시스템(/storage/emulated/0)의 모든 디렉토리를 탐색
 * - 계층형 Tree 뷰(인덴트, 접기/펼치기) 및 디렉토리 브라우저 뷰 지원
 */
@Composable
fun FolderExplorerScreen(
    navController: NavController,
    vm: GalleryViewModel,
    pickerMode: Boolean = false,
    allowMultiple: Boolean = false,
    onPickItems: (List<MediaItem>) -> Unit = {}
) {
    val explorerViewType by vm.explorerViewType.collectAsStateWithLifecycle()
    val treeExpandedPaths by vm.treeExpandedPaths.collectAsStateWithLifecycle()
    val selectedTreeFolder by vm.selectedTreeFolder.collectAsStateWithLifecycle()
    val currentPath by vm.currentExplorerPath.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val hiddenVisible by vm.showHidden.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        // 뷰 모드에 따른 화면 렌더링 (상단 앱바 드롭다운 메뉴로 제어)
        if (explorerViewType == com.np.gallery.model.ExplorerViewType.TREE) {
            // 트리 모드일 때만 구독: 탐색기 모드에서 물리 폴더 트리 순회가 매번 돌지 않도록
            val flattenedTreeNodes by vm.flattenedTreeNodes.collectAsStateWithLifecycle()
            FolderTreeView(
                navController = navController,
                vm = vm,
                nodes = if (hiddenVisible) flattenedTreeNodes else flattenedTreeNodes.filter { vm.mayReadExplorer(File(it.absolutePath)) },
                expandedPaths = treeExpandedPaths,
                selectedFolder = selectedTreeFolder?.takeIf { hiddenVisible || vm.mayReadExplorer(File(it.absolutePath)) },
                columns = columns,
                pickerMode = pickerMode,
                allowMultiple = allowMultiple,
                onPickItems = onPickItems,
                onToggleExpand = { vm.toggleTreeFolder(it) },
                onSelectFolder = { vm.selectTreeFolder(it) }
            )
        } else {
            DirectoryBrowserView(
                navController = navController,
                vm = vm,
                currentPath = currentPath,
                columns = columns,
                pickerMode = pickerMode,
                allowMultiple = allowMultiple,
                onPickItems = onPickItems
            )
        }
    }
}

/**
 * 1. 파일관리자+ 스타일 폴더 Tree 구조 컴포저블
 */
@Composable
private fun FolderTreeView(
    navController: NavController,
    vm: GalleryViewModel,
    nodes: List<FolderNode>,
    expandedPaths: Set<String>,
    selectedFolder: FolderNode?,
    columns: Int,
    pickerMode: Boolean = false,
    allowMultiple: Boolean = false,
    onPickItems: (List<MediaItem>) -> Unit = {},
    onToggleExpand: (String) -> Unit,
    onSelectFolder: (FolderNode) -> Unit
) {
    var accumulatedZoom by remember { mutableFloatStateOf(1f) }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val selectedFolders by vm.selectedFolders.collectAsStateWithLifecycle()
    val inSelectionMode = selection.isNotEmpty() || selectedFolders.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    val hasBackground = rememberHasAppBackground(vm)

    // 선택된 폴더 내 미디어 목록 비동기 로드
    var selectedMedia by remember(selectedFolder) { mutableStateOf<List<MediaItem>>(emptyList()) }
    val allItems by vm.items.collectAsStateWithLifecycle()
    val explorerRefreshTrigger by vm.explorerRefreshTrigger.collectAsStateWithLifecycle()
    val sortOrder by vm.sortOrder.collectAsStateWithLifecycle()

    LaunchedEffect(selectedFolder, allItems, explorerRefreshTrigger, sortOrder) {
        val generation = vm.hiddenLockGeneration.value
        if (selectedFolder != null) {
            withContext(Dispatchers.IO) {
                val file = File(selectedFolder.absolutePath)
                val media = if (file.exists()) vm.getMediaInPhysicalDir(file) else emptyList()
                vm.publishExplorerMedia(file, media, generation)
                withContext(Dispatchers.Main) {
                    if (vm.mayReadExplorer(file, generation)) selectedMedia = media else selectedMedia = emptyList()
                }
            }
        } else {
            selectedMedia = emptyList()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 폴더 트리 리스트 (상단 영역)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (selectedFolder != null) 0.55f else 1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = 88.dp)
        ) {
            // 루트 디렉토리 안내 헤더
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .readableOverBackground(hasBackground),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.SdStorage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.gallery_internal_storage_root),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (expandedPaths.isNotEmpty()) {
                        TextButton(
                            onClick = { vm.collapseAllTree() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.UnfoldLess, contentDescription = stringResource(R.string.gallery_collapse_all), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.gallery_collapse_all), fontSize = 11.sp)
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    color = DividerDefaults.color.copy(alpha = 0.4f)
                )
            }

            if (nodes.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(R.string.gallery_no_directories),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.readableOverBackground(hasBackground)
                        )
                    }
                }
            } else {
                items(nodes, key = { "tree_${it.absolutePath}" }) { node ->
                    val isExpanded = node.path in expandedPaths
                    val isSelected = selectedFolder?.absolutePath == node.absolutePath

                    FolderTreeNodeRow(
                        node = node,
                        isExpanded = isExpanded,
                        isSelected = isSelected,
                        hasBackground = hasBackground,
                        onToggleExpand = { onToggleExpand(node.path) },
                        onClick = {
                            onSelectFolder(node)
                            // 하위 폴더가 있으면 탭 시 접기/펼치기도 동시에 진행
                            if (node.hasSubFolders) {
                                onToggleExpand(node.path)
                            }
                        }
                    )
                }
            }
        }

        // 선택된 폴더의 미디어 미리보기 영역 (하단 패널)
        if (selectedFolder != null) {
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.45f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 패널 헤더
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .readableOverBackground(hasBackground),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.gallery_tree_panel_title, selectedFolder.name, selectedMedia.size),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        // 전체화면 탐색기 열기
                        TextButton(
                            onClick = {
                                vm.setExplorerPath(selectedFolder.path)
                                vm.setExplorerViewType(com.np.gallery.model.ExplorerViewType.BROWSER)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.gallery_open_in_explorer), fontSize = 11.sp)
                        }

                        // 닫기
                        IconButton(
                            onClick = { vm.selectTreeFolder(null) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), modifier = Modifier.size(16.dp))
                        }
                    }

                    // 미디어 그리드
                    if (selectedMedia.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.gallery_folder_no_media),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.readableOverBackground(hasBackground)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(columns) {
                                    detectTransformGestures { _, _, zoom, _ ->
                                        accumulatedZoom *= zoom
                                        if (accumulatedZoom > 1.35f) {
                                            if (columns > 2) vm.setColumns(columns - 1)
                                            accumulatedZoom = 1f
                                        } else if (accumulatedZoom < 0.75f) {
                                            if (columns < 6) vm.setColumns(columns + 1)
                                            accumulatedZoom = 1f
                                        }
                                    }
                                }
                        ) {
                            val treeGridState = rememberLazyGridState()
                            val treeDragState = rememberDragSelectState(treeGridState)
                            val treeListModes by vm.listModeScreens.collectAsStateWithLifecycle()
                            val treeIsList = MediaListScreen.EXPLORER in treeListModes
                            val treeOrderedIds = remember(selectedMedia) { selectedMedia.map { it.id } }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = treeGridState,
                                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 88.dp, top = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .dragSelect(
                                        state = treeDragState,
                                        orderedIds = treeOrderedIds,
                                        selection = { vm.selection.value },
                                        onSelectionChange = vm::setSelection,
                                        enabled = !pickerMode || allowMultiple,
                                        keyToId = { (it as? String)?.removePrefix("tree_media_")?.toLongOrNull() }
                                    )
                            ) {
                                // 그리드/목록 전환 (탐색기 화면 설정을 브라우저 보기와 공유)
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                        GridListToggle(
                                            isList = treeIsList,
                                            onToggle = { vm.setListMode(MediaListScreen.EXPLORER, !treeIsList) },
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                items(
                                    selectedMedia,
                                    key = { "tree_media_${it.id}" },
                                    span = { GridItemSpan(if (treeIsList) maxLineSpan else 1) }
                                ) { item ->
                                    val isSelected = item.id in selection
                                    ExplorerMediaEntry(
                                        item = item,
                                        isList = treeIsList,
                                        isSelected = isSelected,
                                        inSelectionMode = inSelectionMode || (pickerMode && allowMultiple),
                                        onClick = {
                                            if (pickerMode) {
                                                if (allowMultiple) {
                                                    vm.toggleSelect(item.id)
                                                } else {
                                                    onPickItems(listOf(item))
                                                }
                                            } else if (inSelectionMode) {
                                                vm.toggleSelect(item.id)
                                            } else {
                                                navController.navigate("viewer/${item.id}")
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            vm.toggleSelect(item.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 트리 노드 단일 행 컴포저블 (들여쓰기, 접기/펼치기 화살표, 폴더 아이콘, 항목 수)
 */
@Composable
private fun FolderTreeNodeRow(
    node: FolderNode,
    isExpanded: Boolean,
    isSelected: Boolean,
    hasBackground: Boolean = false,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit
) {
    val indentWidth = (node.depth * 18).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            // 배경 이미지 위에서는 행마다 불투명 받침을 깔아 폴더명이 읽히게 함
            .background(
                if (hasBackground) MaterialTheme.colorScheme.surface.copy(alpha = READABLE_SURFACE_ALPHA)
                else Color.Transparent
            )
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. 깊이에 따른 들여쓰기 공간
        if (node.depth > 0) {
            Spacer(modifier = Modifier.width(indentWidth))
        }

        // 2. 접기/펼치기 화살표 버튼 (하위 폴더가 있을 때만 표시)
        if (node.hasSubFolders) {
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight,
                    contentDescription = if (isExpanded) stringResource(R.string.gallery_cd_collapse_subfolders) else stringResource(R.string.gallery_cd_expand_subfolders),
                    tint = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            // 하위 폴더가 없는 리프 노드는 미세한 점으로 정렬 유지
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), CircleShape)
                )
            }
        }

        // 3. 폴더 아이콘
        val hasMedia = node.mediaCount > 0
        Icon(
            imageVector = if (isExpanded) Icons.Filled.FolderOpen else Icons.Filled.Folder,
            contentDescription = null,
            tint = if (hasMedia) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(8.dp))

        // 4. 폴더명
        AutoResizeText(
            text = node.name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected || hasMedia) FontWeight.Bold else FontWeight.Normal
            ),
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(6.dp))

        // 5. 항목 수 배지
        when {
            node.mediaCount > 0 -> {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = rememberMediaCountText(node.photoCount, node.videoCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            node.subFolderCount > 0 -> {
                Text(
                    text = stringResource(R.string.gallery_subfolder_count, node.subFolderCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            else -> {
                Text(
                    text = stringResource(R.string.gallery_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
    }
}

/**
 * 2. 디렉토리 탐색기 (브레드크럼 + 실제 하위 폴더 그리드 + 미디어 그리드)
 */
@Composable
private fun DirectoryBrowserView(
    navController: NavController,
    vm: GalleryViewModel,
    currentPath: String?,
    columns: Int,
    pickerMode: Boolean = false,
    allowMultiple: Boolean = false,
    onPickItems: (List<MediaItem>) -> Unit = {}
) {
    val root = vm.getStorageRoot()
    val targetDir = remember(currentPath) {
        if (currentPath.isNullOrBlank()) root else File(root, currentPath)
    }
    val internalStorageLabel = stringResource(R.string.gallery_internal_storage)
    val currentFolderName = remember(currentPath, targetDir, internalStorageLabel) {
        if (currentPath.isNullOrBlank()) internalStorageLabel else targetDir.name
    }

    val showHidden by vm.showHidden.collectAsStateWithLifecycle()
    val readerGeneration by vm.hiddenLockGeneration.collectAsStateWithLifecycle()
    var currentFolders by remember(targetDir, readerGeneration) { mutableStateOf<List<FolderNode>>(emptyList()) }
    var currentMedia by remember(targetDir, readerGeneration) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loadedDir by remember(targetDir, readerGeneration) { mutableStateOf<File?>(null) }

    val allItems by vm.items.collectAsStateWithLifecycle()
    val savedCardAlpha by vm.appearance.folderCardAlpha.collectAsStateWithLifecycle()
    val folderCardAlpha = if (com.np.gallery.ui.components.LocalOpaqueSurfaces.current) 1f else savedCardAlpha
    val explorerRefreshTrigger by vm.explorerRefreshTrigger.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val sortOrder by vm.sortOrder.collectAsStateWithLifecycle()

    LaunchedEffect(targetDir, allItems, showHidden, explorerRefreshTrigger, isLoading, sortOrder) {
        val generation = vm.hiddenLockGeneration.value
        // 첫 MediaStore 로드가 끝나기 전에는 스캔하지 않음.
        // 예전에는 빈 목록으로 한 번, 로드 완료 후 또 한 번 — 시작 시 저장소 폴더를 두 번 훑었음.
        if (isLoading && allItems.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val folders = vm.getPhysicalSubFolders(targetDir)
            ensureActive()
            val media = vm.getMediaInPhysicalDir(targetDir)
            ensureActive()
            vm.publishExplorerMedia(targetDir, media, generation)
            withContext(Dispatchers.Main) {
                if (vm.mayReadExplorer(targetDir, generation)) {
                    currentFolders = folders
                    currentMedia = media
                    loadedDir = targetDir
                } else {
                    currentFolders = emptyList()
                    currentMedia = emptyList()
                }
            }
        }
    }

    var accumulatedZoom by remember { mutableFloatStateOf(1f) }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val selectedFolders by vm.selectedFolders.collectAsStateWithLifecycle()
    val inSelectionMode = selection.isNotEmpty() || selectedFolders.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    val hasBackground = rememberHasAppBackground(vm)

    Column(modifier = Modifier.fillMaxSize()) {
        // 브레드크럼 경로 바
        ExplorerBreadcrumbBar(
            currentPath = currentPath,
            hasBackground = hasBackground,
            onNavigateTo = { vm.setExplorerPath(it) },
            onNavigateUp = { vm.navigateExplorerUp() }
        )

        if (currentFolders.isEmpty() && currentMedia.isEmpty() && loadedDir != targetDir) {
            com.np.gallery.ui.components.SkeletonGrid(columns = columns)
        } else if (currentFolders.isEmpty() && currentMedia.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.gallery_folder_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.readableOverBackground(hasBackground)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(columns) {
                        detectTransformGestures { _, _, zoom, _ ->
                            accumulatedZoom *= zoom
                            if (accumulatedZoom > 1.35f) {
                                if (columns > 2) vm.setColumns(columns - 1)
                                accumulatedZoom = 1f
                            } else if (accumulatedZoom < 0.75f) {
                                if (columns < 6) vm.setColumns(columns + 1)
                                accumulatedZoom = 1f
                            }
                        }
                    }
            ) {
                val gridState = rememberLazyGridState()
                val dragSelectState = rememberDragSelectState(gridState)
                val listModeScreens by vm.listModeScreens.collectAsStateWithLifecycle()
                val isList = MediaListScreen.EXPLORER in listModeScreens
                // 폴더 카드는 제외하고 파일만 드래그 선택 대상
                val mediaOrderedIds = remember(currentMedia) { currentMedia.map { it.id } }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragSelect(
                            state = dragSelectState,
                            orderedIds = mediaOrderedIds,
                            selection = { vm.selection.value },
                            onSelectionChange = vm::setSelection,
                            enabled = !pickerMode || allowMultiple,
                            keyToId = { (it as? String)?.takeIf { k -> k.startsWith("media_") }?.removePrefix("media_")?.toLongOrNull() }
                        )
                ) {
                    // 큰 제목 헤더: 현재 폴더 이름 + 요약 (경로는 위 브레드크럼이 담당)
                    item(span = { GridItemSpan(columns) }) {
                        val photoTotal = currentFolders.sumOf { it.photoCount } + currentMedia.count { !it.isVideo }
                        val videoTotal = currentFolders.sumOf { it.videoCount } + currentMedia.count { it.isVideo }
                        val mediaSummary = rememberMediaCountText(photoTotal, videoTotal)
                        val folderSummary = if (currentFolders.isNotEmpty()) {
                            stringResource(R.string.gallery_subfolder_count, currentFolders.size)
                        } else ""
                        Column(
                            modifier = Modifier
                                .padding(top = 2.dp, bottom = 6.dp)
                                .explorerHeaderBox(hasBackground)
                        ) {
                            Text(
                                text = currentFolderName,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOf(folderSummary, mediaSummary)
                                    .filter { it.isNotEmpty() }
                                    .joinToString(MEDIA_COUNT_SEPARATOR),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 하위 폴더 섹션 (사진 유무와 무관하게 모든 실제 폴더 표시)
                    if (currentFolders.isNotEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            ExplorerSectionHeader(
                                icon = Icons.Filled.Folder,
                                text = stringResource(R.string.gallery_explorer_section_subfolders, "%,d".format(currentFolders.size)),
                                hasBackground = hasBackground,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            )
                        }

                        items(currentFolders, key = { "folder_${it.absolutePath}" }) { folder ->
                            val isSelected = folder.absolutePath in selectedFolders
                            FolderCard(
                                folder = folder,
                                folderCardAlpha = folderCardAlpha,
                                compact = columns >= 5,
                                isSelected = isSelected,
                                inSelectionMode = if (pickerMode) false else inSelectionMode,
                                onClick = {
                                    if (pickerMode) {
                                        vm.setExplorerPath(folder.path)
                                    } else if (inSelectionMode) {
                                        vm.toggleSelectFolder(folder.absolutePath)
                                    } else {
                                        vm.setExplorerPath(folder.path)
                                    }
                                },
                                onLongClick = {
                                    if (!pickerMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        vm.toggleSelectFolder(folder.absolutePath)
                                    }
                                }
                            )
                        }
                    }

                    // 현재 폴더 직속 미디어 섹션 (현재 들어간 폴더에 직접 위치한 사진들)
                    if (currentMedia.isNotEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            ExplorerSectionHeader(
                                icon = Icons.Filled.FolderOpen,
                                text = stringResource(R.string.gallery_explorer_section_files, "%,d".format(currentMedia.size)),
                                hasBackground = hasBackground,
                                modifier = Modifier.padding(
                                    top = if (currentFolders.isNotEmpty()) 12.dp else 4.dp,
                                    bottom = 4.dp
                                ),
                                trailing = {
                                    GridListToggle(
                                        isList = isList,
                                        onToggle = { vm.setListMode(MediaListScreen.EXPLORER, !isList) },
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            )
                        }

                        items(
                            currentMedia,
                            key = { "media_${it.id}" },
                            span = { GridItemSpan(if (isList) maxLineSpan else 1) }
                        ) { item ->
                            val isSelected = item.id in selection
                            ExplorerMediaEntry(
                                item = item,
                                isList = isList,
                                isSelected = isSelected,
                                inSelectionMode = inSelectionMode || (pickerMode && allowMultiple),
                                onClick = {
                                    if (pickerMode) {
                                        if (allowMultiple) {
                                            vm.toggleSelect(item.id)
                                        } else {
                                            onPickItems(listOf(item))
                                        }
                                    } else if (inSelectionMode) {
                                        vm.toggleSelect(item.id)
                                    } else {
                                        navController.navigate("viewer/${item.id}")
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.toggleSelect(item.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// 브레드크럼 바 컴포넌트
@Composable
private fun ExplorerBreadcrumbBar(
    currentPath: String?,
    hasBackground: Boolean = false,
    onNavigateTo: (String?) -> Unit,
    onNavigateUp: () -> Unit
) {
    // 배경 이미지 위에서는 경로 글자가 사진에 묻히지 않게 불투명 둥근 받침을 깐다
    Surface(
        color = if (hasBackground) MaterialTheme.colorScheme.surface.copy(alpha = READABLE_SURFACE_ALPHA) else Color.Transparent,
        shape = if (hasBackground) RoundedCornerShape(12.dp) else androidx.compose.ui.graphics.RectangleShape,
        modifier = Modifier
            .fillMaxWidth()
            // 아래 그리드(좌우 8dp)와 같은 왼쪽 선에 맞춘다
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 루트 글자(자체 6dp)와 합쳐 제목·섹션 헤더와 같은 10dp 들여쓰기
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentPath != null) {
                IconButton(onClick = onNavigateUp, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.gallery_cd_parent_folder),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            LazyRow(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 루트 버튼
                item {
                    Text(
                        text = stringResource(R.string.gallery_internal_storage),
                        fontWeight = if (currentPath == null) FontWeight.Bold else FontWeight.Normal,
                        color = if (currentPath == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onNavigateTo(null) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                if (currentPath != null) {
                    val segments = currentPath.split('/').filter { it.isNotBlank() }
                    var accumulated = ""
                    segments.forEachIndexed { index, seg ->
                        accumulated = if (accumulated.isEmpty()) seg else "$accumulated/$seg"
                        val pathForSeg = accumulated
                        val isLast = index == segments.lastIndex

                        item {
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = seg,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onNavigateTo(pathForSeg) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// 폴더 카드 (공용 FolderCoverCard: 썸네일이 카드를 채우고 이름·장수는 하단 스크림 위)
@Composable
private fun FolderCard(
    folder: FolderNode,
    folderCardAlpha: Float = 0.65f,
    compact: Boolean = false,
    isSelected: Boolean = false,
    inSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val mediaCountText = rememberMediaCountText(folder.photoCount, folder.videoCount)
    val countText = when {
        folder.mediaCount > 0 -> mediaCountText
        folder.subFolderCount > 0 -> stringResource(R.string.gallery_folder_count_badge, folder.subFolderCount)
        else -> stringResource(R.string.gallery_empty)
    }
    FolderCoverCard(
        name = folder.name,
        coverUri = folder.coverUri,
        countText = countText,
        folderCardAlpha = folderCardAlpha,
        isHidden = false,
        isSelected = isSelected,
        inSelectionMode = inSelectionMode,
        compact = compact,
        onClick = onClick,
        onLongClick = onLongClick,
        placeholderTint = if (folder.mediaCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    )
}

// 탐색기 섹션 헤더 (하위 폴더 / 이 폴더의 파일): 아이콘 + 한 줄, 배경 이미지 위에서는 받침 위에

// 브레드크럼·폴더 제목·섹션 헤더가 같은 왼쪽 선(화면 8dp)과 같은 글자 들여쓰기(10dp)를 쓰도록 맞춘 상자.
// 받침은 전체 폭으로 깔고, 배경 이미지가 없을 때도 글자 위치가 같도록 들여쓰기만 남긴다.
@Composable
private fun Modifier.explorerHeaderBox(hasBackground: Boolean): Modifier =
    fillMaxWidth().then(
        if (hasBackground) Modifier.readableOverBackground(true)
        else Modifier.padding(horizontal = EXPLORER_TEXT_INSET, vertical = 6.dp)
    )

private val EXPLORER_TEXT_INSET = 10.dp

@Composable
private fun ExplorerSectionHeader(

    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    hasBackground: Boolean,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.explorerHeaderBox(hasBackground)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (trailing != null) Modifier.weight(1f) else Modifier
        )
        trailing?.invoke()
    }
}

// 탐색기 파일 한 칸: 목록 보기면 한 줄(MediaListRow), 아니면 썸네일 카드
@Composable
private fun ExplorerMediaEntry(
    item: MediaItem,
    isList: Boolean,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    if (isList) {
        MediaListRow(
            item = item,
            isSelected = isSelected,
            inSelectionMode = inSelectionMode,
            onClick = onClick,
            onLongClick = onLongClick,
            hapticOnLongClick = false
        )
    } else {
        ExplorerMediaCard(
            item = item,
            isSelected = isSelected,
            inSelectionMode = inSelectionMode,
            onClick = onClick,
            onLongClick = onLongClick
        )
    }
}

// 미디어 카드 (롱클릭 다중 선택 및 체크마크 오버레이 지원) — 공용 MediaThumbnailCell의 탐색기 모양
// 탐색기 모양: 8dp 모서리, 선택 테두리 2.5dp, 카드 기본 elevation, 배지는 선택 오버레이 위, 햅틱은 호출부가 처리
@Composable
private fun ExplorerMediaCard(
    item: MediaItem,
    isSelected: Boolean = false,
    inSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    MediaThumbnailCell(
        item = item,
        isSelected = isSelected,
        inSelectionMode = inSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 8.dp,
        selectedBorderWidth = 2.5.dp,
        elevation = CardDefaults.cardElevation(),
        hapticOnLongClick = false,
        videoBadgeStyle = VideoBadgeStyle.SurfaceChip,
        videoBadgeAboveSelection = true
    )
}

