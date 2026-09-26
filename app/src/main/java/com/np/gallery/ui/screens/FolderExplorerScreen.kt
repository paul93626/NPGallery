package com.np.gallery.ui.screens

import android.os.Environment
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.model.FolderNode
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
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
    val explorerViewType by vm.explorerViewType.collectAsState()
    val treeExpandedPaths by vm.treeExpandedPaths.collectAsState()
    val selectedTreeFolder by vm.selectedTreeFolder.collectAsState()
    val currentPath by vm.currentExplorerPath.collectAsState()
    val columns by vm.columns.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        // 뷰 모드에 따른 화면 렌더링 (상단 앱바 드롭다운 메뉴로 제어)
        if (explorerViewType == "tree") {
            // 트리 모드일 때만 구독: 탐색기 모드에서 물리 폴더 트리 순회가 매번 돌지 않도록
            val flattenedTreeNodes by vm.flattenedTreeNodes.collectAsState()
            FolderTreeView(
                navController = navController,
                vm = vm,
                nodes = flattenedTreeNodes,
                expandedPaths = treeExpandedPaths,
                selectedFolder = selectedTreeFolder,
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
    val selection by vm.selection.collectAsState()
    val selectedFolders by vm.selectedFolders.collectAsState()
    val inSelectionMode = selection.isNotEmpty() || selectedFolders.isNotEmpty()
    val haptic = LocalHapticFeedback.current

    // 선택된 폴더 내 미디어 목록 비동기 로드
    var selectedMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    val allItems by vm.items.collectAsState()
    val explorerRefreshTrigger by vm.explorerRefreshTrigger.collectAsState()

    LaunchedEffect(selectedFolder, allItems, explorerRefreshTrigger) {
        if (selectedFolder != null) {
            withContext(Dispatchers.IO) {
                val file = File(selectedFolder.absolutePath)
                val media = if (file.exists()) vm.getMediaInPhysicalDir(file) else emptyList()
                vm.publishExplorerMedia(file, media)
                withContext(Dispatchers.Main) {
                    selectedMedia = media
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
                        .padding(horizontal = 14.dp, vertical = 6.dp),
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
                            text = "내부 저장소 (/storage/emulated/0)",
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
                            Icon(Icons.Filled.UnfoldLess, contentDescription = "모두 접기", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("모두 접기", fontSize = 11.sp)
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
                        Text("표시할 디렉토리가 없습니다", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                            text = "${selectedFolder.name} (${selectedMedia.size}개)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        // 전체화면 탐색기 열기
                        TextButton(
                            onClick = {
                                vm.setExplorerPath(selectedFolder.path)
                                vm.setExplorerViewType("browser")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("탐색기로 열기", fontSize = 11.sp)
                        }

                        // 닫기
                        IconButton(
                            onClick = { vm.selectTreeFolder(null) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "닫기", modifier = Modifier.size(16.dp))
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
                                "이 폴더에는 사진이나 동영상이 없습니다",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 88.dp, top = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(selectedMedia, key = { "tree_media_${it.id}" }) { item ->
                                    val isSelected = item.id in selection
                                    ExplorerMediaCard(
                                        item = item,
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
    onToggleExpand: () -> Unit,
    onClick: () -> Unit
) {
    val indentWidth = (node.depth * 18).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp))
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
                    contentDescription = if (isExpanded) "하위 폴더 접기" else "하위 폴더 펼치기",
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
                        text = "${node.mediaCount}장",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            node.subFolderCount > 0 -> {
                Text(
                    text = "폴더 ${node.subFolderCount}개",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            else -> {
                Text(
                    text = "비어있음",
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
    val currentFolderName = remember(currentPath, targetDir) {
        if (currentPath.isNullOrBlank()) "내부 저장소" else targetDir.name
    }

    var currentFolders by remember { mutableStateOf<List<FolderNode>>(emptyList()) }
    var currentMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loadedDir by remember { mutableStateOf<File?>(null) }

    val allItems by vm.items.collectAsState()
    val showHidden by vm.showHidden.collectAsState()
    val folderCardAlpha by vm.folderCardAlpha.collectAsState()
    val explorerRefreshTrigger by vm.explorerRefreshTrigger.collectAsState()
    val isLoading by vm.isLoading.collectAsState()

    LaunchedEffect(targetDir, allItems, showHidden, explorerRefreshTrigger, isLoading) {
        // 첫 MediaStore 로드가 끝나기 전에는 스캔하지 않음.
        // 예전에는 빈 목록으로 한 번, 로드 완료 후 또 한 번 — 시작 시 저장소 폴더를 두 번 훑었음.
        if (isLoading && allItems.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val folders = vm.getPhysicalSubFolders(targetDir)
            ensureActive()
            val media = vm.getMediaInPhysicalDir(targetDir)
            ensureActive()
            vm.publishExplorerMedia(targetDir, media)
            withContext(Dispatchers.Main) {
                currentFolders = folders
                currentMedia = media
                loadedDir = targetDir
            }
        }
    }

    var accumulatedZoom by remember { mutableFloatStateOf(1f) }
    val selection by vm.selection.collectAsState()
    val selectedFolders by vm.selectedFolders.collectAsState()
    val inSelectionMode = selection.isNotEmpty() || selectedFolders.isNotEmpty()
    val haptic = LocalHapticFeedback.current

    Column(modifier = Modifier.fillMaxSize()) {
        // 브레드크럼 경로 바
        ExplorerBreadcrumbBar(
            currentPath = currentPath,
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
                Text("이 폴더에 항목이 없습니다", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // 큰 제목 헤더: 현재 폴더 이름 + 요약 (경로는 위 브레드크럼이 담당)
                    item(span = { GridItemSpan(columns) }) {
                        val total = currentFolders.sumOf { it.mediaCount } + currentMedia.size
                        Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 6.dp)) {
                            Text(
                                text = currentFolderName,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (currentFolders.isNotEmpty()) append("폴더 ${currentFolders.size}개 · ")
                                    append("%,d장".format(total))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 하위 폴더 섹션 (사진 유무와 무관하게 모든 실제 폴더 표시)
                    if (currentFolders.isNotEmpty()) {
                        item(span = { GridItemSpan(columns) }) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "하위 폴더 (${currentFolders.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        items(currentFolders, key = { "folder_${it.absolutePath}" }) { folder ->
                            val isSelected = folder.absolutePath in selectedFolders
                            FolderCard(
                                folder = folder,
                                folderCardAlpha = folderCardAlpha,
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
                            Column(
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = if (currentFolders.isNotEmpty()) 16.dp else 8.dp,
                                    bottom = 4.dp
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "현재 폴더의 사진 (${currentMedia.size}개)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "위 하위 폴더 내부의 사진이 아닌, 현재 경로에 직접 위치한 사진들입니다.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(start = 24.dp, top = 2.dp)
                                )
                            }
                        }

                        items(currentMedia, key = { "media_${it.id}" }) { item ->
                            val isSelected = item.id in selection
                            ExplorerMediaCard(
                                item = item,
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
    onNavigateTo: (String?) -> Unit,
    onNavigateUp: () -> Unit
) {
    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentPath != null) {
                IconButton(onClick = onNavigateUp, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "상위 폴더",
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
                        text = "내부 저장소",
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

// 폴더 카드 (글래스 스타일: 반투명 카드 + 안쪽 썸네일 + 카드 하단 이름 + 우상단 장수 배지)
@Composable
private fun FolderCard(
    folder: FolderNode,
    folderCardAlpha: Float = 0.65f,
    isSelected: Boolean = false,
    inSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val shape = RoundedCornerShape(16.dp)
    val countLabel = when {
        folder.mediaCount > 0 -> "%,d".format(folder.mediaCount)
        folder.subFolderCount > 0 -> "폴더 ${folder.subFolderCount}"
        else -> "비어있음"
    }
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f * folderCardAlpha)
        ),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelected) 2.5.dp else 1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clip(shape)
            .bounceCombinedClickable(
                scaleDown = 0.92f,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().padding(5.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                ) {
                    if (folder.coverUri != null) {
                        val context = LocalContext.current
                        val isCoverAnimated = com.np.gallery.ui.components.rememberIsAnimated(folder.coverUri)
                        val coverRequest = remember(folder.coverUri, isCoverAnimated) {
                            ImageRequest.Builder(context)
                                .data(folder.coverUri)
                                .apply {
                                    if (isCoverAnimated) {
                                        repeatCount(-1)
                                    } else {
                                        setParameter("is_thumbnail", true)
                                    }
                                }
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = coverRequest,
                            contentDescription = folder.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(alpha = folderCardAlpha)
                        )
                    } else {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = null,
                            tint = if (folder.mediaCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .size(36.dp)
                                .align(Alignment.Center)
                        )
                    }

                    // 장수 배지 (선택 모드에서는 체크 표시가 이 자리를 씀)
                    if (!inSelectionMode) {
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                .padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
                AutoResizeText(
                    text = folder.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 5.dp, bottom = 1.dp)
                )
            }

            // 다중 선택 모드 체크박스 오버레이
            if (inSelectionMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            else Color.Transparent
                        )
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) + androidx.compose.animation.fadeIn(),
                        exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut()
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "선택됨",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(24.dp)
                                .background(Color.White, CircleShape)
                        )
                    }
                    if (!isSelected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                                .border(1.5.dp, Color.White, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

// 미디어 카드 (롱클릭 다중 선택 및 체크마크 오버레이 지원)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerMediaCard(
    item: MediaItem,
    isSelected: Boolean = false,
    inSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                } else Modifier
            )
            .bounceCombinedClickable(
                scaleDown = 0.92f,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val context = LocalContext.current
            val isAnimated by produceState(
                initialValue = com.np.gallery.util.AnimatedImageHelper.isFastAnimated(
                    mimeType = item.mimeType,
                    displayName = item.displayName,
                    fullPath = item.fullPath,
                    uri = item.uri
                ),
                key1 = item.id
            ) {
                if (!value) {
                    val isWebp = item.mimeType?.contains("webp", ignoreCase = true) == true ||
                            item.displayName.endsWith(".webp", ignoreCase = true) ||
                            item.fullPath.endsWith(".webp", ignoreCase = true)
                    if (isWebp) {
                        value = com.np.gallery.util.AnimatedImageHelper.isAnimatedAsync(
                            context = context,
                            uri = item.uri,
                            mimeType = item.mimeType,
                            displayName = item.displayName,
                            fullPath = item.fullPath
                        )
                    }
                }
            }
            val thumbRequest = remember(item.uri, isAnimated) {
                ImageRequest.Builder(context)
                    .data(item.uri)
                    .apply {
                        if (isAnimated) {
                            repeatCount(-1)
                        } else {
                            setParameter("is_thumbnail", true)
                            // 타입을 넘겨 fetcher가 썸네일마다 contentResolver.getType() IPC를 하지 않게 함
                            setParameter(com.np.gallery.data.ThumbnailParams.MIME_TYPE, item.mimeType)
                            setParameter(com.np.gallery.data.ThumbnailParams.IS_VIDEO, item.isVideo)
                            setParameter(com.np.gallery.data.ThumbnailParams.VERSION, com.np.gallery.data.ThumbnailParams.versionOf(item))
                        }
                    }
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = thumbRequest,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // 다중 선택 모드 체크박스 오버레이
            if (inSelectionMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) + androidx.compose.animation.fadeIn(),
                        exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut()
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "선택됨",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(22.dp)
                                .background(androidx.compose.ui.graphics.Color.White, CircleShape)
                        )
                    }
                    if (!isSelected) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f), CircleShape)
                                .border(1.5.dp, androidx.compose.ui.graphics.Color.White, CircleShape)
                        )
                    }
                }
            }

            // 비디오 표시 및 재생 시간 배지
            if (item.isVideo) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        if (item.duration > 0) {
                            val totalSec = item.duration / 1000
                            val min = totalSec / 60
                            val sec = totalSec % 60
                            Text(
                                text = "%02d:%02d".format(min, sec),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}
