package com.np.gallery.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import coil.request.ImageRequest
import coil.request.repeatCount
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import android.os.Environment
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar

import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.repeatCount
import com.np.gallery.model.MediaItem
import com.np.gallery.model.SortOrder
import com.np.gallery.model.FolderSortOrder
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
import com.np.gallery.ui.components.bounceCombinedClickable
import com.np.gallery.ui.components.CreateFolderDialog
import com.np.gallery.ui.components.RenameFolderDialog
import com.np.gallery.ui.components.CreatePasswordDialog
import com.np.gallery.ui.components.MoveCopyDialog
import com.np.gallery.ui.components.ThemePickerDialog
import com.np.gallery.ui.components.TrashDialog
import com.np.gallery.ui.components.VerifyPasswordDialog
import java.util.Locale

// 재생 시간 포맷팅 헬퍼 (02:45 또는 1:02:45)
private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

// 갤러리 타임라인 & 그리드 화면
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    navController: NavController,
    vm: GalleryViewModel = viewModel(),
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    pickerMode: Boolean = false,
    allowMultiple: Boolean = false,
    onPickItems: (List<MediaItem>) -> Unit = {},
    onCancelPicker: () -> Unit = {}
) {
    val query by vm.query.collectAsState()
    val visibleItems by vm.visibleItems.collectAsState()
    val selection by vm.selection.collectAsState()
    val columns by vm.columns.collectAsState()
    val isLoading by vm.isLoading.collectAsState()
    val albumFilter by vm.albumFilter.collectAsState()
    val sortOrder by vm.sortOrder.collectAsState()
    val folderSortOrder by vm.folderSortOrder.collectAsState()
    val groupByDate by vm.groupByDate.collectAsState()
    val viewMode by vm.viewMode.collectAsState()
    val albums by vm.sortedAlbums.collectAsState()
    val mimeTypeFilter by vm.mimeTypeFilter.collectAsState()

    val context = LocalContext.current
    val selectedFolders by vm.selectedFolders.collectAsState()
    val clipboard by vm.clipboard.collectAsState()
    val totalSelectedCount = selection.size + selectedFolders.size
    val inSelection = totalSelectedCount > 0

    val showHidden by vm.showHidden.collectAsState()
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsState()
    val appBackgroundUri by vm.appBackgroundUri.collectAsState()
    val appBackgroundAlpha by vm.appBackgroundAlpha.collectAsState()
    val appBackgroundScale by vm.appBackgroundScale.collectAsState()
    val appBackgroundOffsetX by vm.appBackgroundOffsetX.collectAsState()
    val appBackgroundOffsetY by vm.appBackgroundOffsetY.collectAsState()
    val folderCardAlpha by vm.folderCardAlpha.collectAsState()
    var showSearchBar by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showColumnMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showViewModeMenu by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showRenameFolderDialog by remember { mutableStateOf(false) }
    var folderToRename by remember { mutableStateOf<java.io.File?>(null) }
    var showCreatePasswordDialog by remember { mutableStateOf(false) }
    var showVerifyPasswordDialog by remember { mutableStateOf(false) }
    var showBulkDeleteConfirmDialog by remember { mutableStateOf(false) }
    val trashEnabled by vm.trashEnabled.collectAsState()
    val trashRetentionDays by vm.trashRetentionDays.collectAsState()
    val trashItems by vm.trashItems.collectAsState()
    var showTrashDialog by remember { mutableStateOf(false) }
    var folderToManage by remember { mutableStateOf<com.np.gallery.model.Album?>(null) }
    val currentExplorerPath by vm.currentExplorerPath.collectAsState()
    val selectedTreeFolder by vm.selectedTreeFolder.collectAsState()
    val explorerViewType by vm.explorerViewType.collectAsState()
    var backPressedTime by remember { mutableLongStateOf(0L) }

    // 현재 사용자가 탐색/위치 중인 실제 물리 디렉토리
    val currentTargetDir = remember(currentExplorerPath, selectedTreeFolder, albumFilter, visibleItems, viewMode) {
        when {
            viewMode == com.np.gallery.model.ViewMode.EXPLORER && !currentExplorerPath.isNullOrBlank() -> {
                java.io.File(vm.getStorageRoot(), currentExplorerPath!!)
            }
            viewMode == com.np.gallery.model.ViewMode.EXPLORER && selectedTreeFolder != null -> {
                java.io.File(selectedTreeFolder!!.absolutePath)
            }
            albumFilter != null -> {
                visibleItems.firstOrNull()?.let { java.io.File(it.fullPath).parentFile }
                    ?: albumFilter!!.let { f -> if (f.startsWith("/")) java.io.File(f) else java.io.File(vm.getStorageRoot(), f) }
            }
            else -> vm.getStorageRoot()
        }
    }

    // 계층적 뒤로가기 처리: 다중 선택 해제 -> 클립보드 취소 -> 검색창 닫기 -> 앨범 필터 해제 -> 트리 선택 폴더 해제 -> 탐색기 상위 폴더 -> 피커 모드 취소 -> 폴더 홈으로 복귀 -> 2초 내 더블 백 종료 방지
    BackHandler {
        when {
            inSelection && !pickerMode -> vm.clearSelection()
            showSearchBar -> {
                showSearchBar = false
                vm.setQuery("")
            }
            albumFilter != null -> vm.setAlbumFilter(null)
            viewMode == com.np.gallery.model.ViewMode.EXPLORER && selectedTreeFolder != null -> {
                vm.selectTreeFolder(null)
            }
            viewMode == com.np.gallery.model.ViewMode.EXPLORER && explorerViewType == "browser" && currentExplorerPath != null -> {
                vm.navigateExplorerUp()
            }
            clipboard != null -> {
                vm.cancelClipboard()
                Toast.makeText(context, "이동/복사 작업이 취소되었습니다.", Toast.LENGTH_SHORT).show()
            }
            pickerMode -> {
                onCancelPicker()
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - backPressedTime < 2000L) {
                    (context as? android.app.Activity)?.finish()
                } else {
                    backPressedTime = now
                    Toast.makeText(context, "'뒤로' 버튼을 한 번 더 누르면 종료됩니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // QP Gallery 시그니처: 앱 내 커스텀 배경화면 및 투명도 오버레이 (GIF 애니메이션 루프 및 줌/팬 적용)
        if (appBackgroundUri != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val screenWidthPx = constraints.maxWidth.toFloat()
                val screenHeightPx = constraints.maxHeight.toFloat()
                val bgRequest = remember(appBackgroundUri) {
                    ImageRequest.Builder(context)
                        .data(appBackgroundUri)
                        .repeatCount(-1)
                        .crossfade(false)
                        .build()
                }

                AsyncImage(
                    model = bgRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = appBackgroundScale,
                            scaleY = appBackgroundScale,
                            translationX = appBackgroundOffsetX * screenWidthPx,
                            translationY = appBackgroundOffsetY * screenHeightPx
                        )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.background.copy(
                            alpha = (1f - appBackgroundAlpha).coerceIn(0f, 1f)
                        )
                    )
            )
        }

        Scaffold(
            containerColor = if (appBackgroundUri != null) Color.Transparent else MaterialTheme.colorScheme.background,
            topBar = {
            if (pickerMode) {
                // 외부 앱 연동 사진 선택 피커 모드 TopAppBar
                TopAppBar(
                    title = {
                        Column {
                            if (albumFilter != null) {
                                Text(
                                    text = vm.albumTitle(albumFilter) ?: "",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (allowMultiple) "항목 선택 (${selection.size})" else "사진 선택",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    text = if (allowMultiple) {
                                        if (selection.isEmpty()) "사진/동영상 선택" else "${selection.size}개 선택됨"
                                    } else {
                                        "사진/동영상 선택"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (albumFilter != null) {
                            IconButton(onClick = { vm.setAlbumFilter(null) }) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "폴더 나가기")
                            }
                        } else {
                            IconButton(onClick = onCancelPicker) {
                                Icon(Icons.Filled.Close, contentDescription = "취소")
                            }
                        }
                    },
                    actions = {
                        // 검색 버튼
                        IconButton(onClick = { showSearchBar = !showSearchBar }) {
                            Icon(Icons.Filled.Search, contentDescription = "검색")
                        }

                        if (allowMultiple) {
                            // 전체 선택
                            IconButton(onClick = { vm.selectAllVisible() }) {
                                Icon(Icons.Filled.SelectAll, contentDescription = "전체 선택")
                            }
                            if (selection.isNotEmpty()) {
                                // 선택 해제
                                IconButton(onClick = { vm.clearSelection() }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "선택 해제")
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
                                    Text("완료 (${selection.size})", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            } else if (inSelection) {
                // 다중 선택 모드 TopAppBar
                TopAppBar(
                    title = {
                        Text(
                            "${totalSelectedCount}개 선택",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { vm.clearSelection() }) {
                            Icon(Icons.Filled.Close, contentDescription = "선택 닫기")
                        }
                    },
                    actions = {
                        // 전체 선택
                        IconButton(onClick = { vm.selectAllVisible() }) {
                            Icon(Icons.Filled.SelectAll, contentDescription = "전체 선택")
                        }
                        // 새 폴더로 정리
                        IconButton(onClick = { showCreateFolderDialog = true }) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = "새 폴더 만들어 이동")
                        }
                        // 이동 (클립보드에 담고 자유 탐색 모드로 진입)
                        IconButton(onClick = {
                            if (vm.startMoveSelection()) {
                                Toast.makeText(context, "이동할 폴더로 이동한 후 상단의 [여기로 이동]을 누르세요.", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Filled.DriveFileMove, contentDescription = "이동")
                        }
                        // 복사 (클립보드에 담고 자유 탐색 모드로 진입)
                        IconButton(onClick = {
                            if (vm.startCopySelection()) {
                                Toast.makeText(context, "복사할 폴더로 이동한 후 상단의 [여기에 붙여넣기]를 누르세요.", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "복사")
                        }
                        // 일괄 공유
                        IconButton(onClick = {
                            // 탐색기/뷰어에서 고른 항목도 포함되도록 선택 목록 전체에서 가져옴
                            val picked = vm.getSelectedMediaItems()
                            val uris = ArrayList(picked.map { it.uri })
                            if (uris.isNotEmpty()) {
                                val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                    type = when {
                                        picked.all { !it.isVideo } -> "image/*"
                                        picked.all { it.isVideo } -> "video/*"
                                        else -> "*/*"
                                    }
                                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(send, "선택 항목 공유"))
                            }
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = "공유")
                        }
                        // 1개 미디어 선택 시: 사진이 든 폴더 또는 그 상위 폴더(사진이 없는 폴더 포함)의 대표 커버로 지정
                        if (selection.size == 1 && selectedFolders.isEmpty()) {
                            val selectedMedia = remember(selection) { vm.getSelectedMediaItems().firstOrNull() }
                            // 사진의 폴더 → 저장소 최상위 폴더까지 (저장소 루트 자체는 제외)
                            val coverTargets = remember(selectedMedia) {
                                val rootPath = vm.getStorageRoot().absolutePath
                                val start = selectedMedia?.fullPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it).parentFile }
                                generateSequence(start) { it.parentFile }
                                    .takeWhile { it.absolutePath.startsWith("$rootPath/") }
                                    .toList()
                            }
                            var showCoverMenu by remember { mutableStateOf(false) }
                            val applyCover: (java.io.File?) -> Unit = { dir ->
                                val media = selectedMedia
                                if (media != null) {
                                    vm.setCustomFolderCover(dir?.absolutePath ?: media.bucketName, media.uri.toString())
                                    vm.clearSelection()
                                    Toast.makeText(context, "'${dir?.name ?: media.bucketName}' 폴더의 대표 커버로 설정되었습니다.", Toast.LENGTH_SHORT).show()
                                }
                            }
                            Box {
                                IconButton(onClick = {
                                    if (coverTargets.size > 1) showCoverMenu = true else applyCover(coverTargets.firstOrNull())
                                }) {
                                    Icon(Icons.Filled.Wallpaper, contentDescription = "대표 커버로 설정")
                                }
                                DropdownMenu(
                                    expanded = showCoverMenu,
                                    onDismissRequest = { showCoverMenu = false }
                                ) {
                                    Text(
                                        "어느 폴더의 커버로 쓸까요?",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                    val rootPath = vm.getStorageRoot().absolutePath
                                    coverTargets.forEach { dir ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(dir.name, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        dir.absolutePath.removePrefix("$rootPath/"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
                                            onClick = {
                                                showCoverMenu = false
                                                applyCover(dir)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        // 1개 폴더 선택 시: 이름 변경 및 커버 복원
                        if (selectedFolders.size == 1 && selection.isEmpty()) {
                            val fPath = selectedFolders.first()
                            // 폴더 이름 변경 버튼
                            IconButton(onClick = {
                                val resolved = vm.resolveFolder(fPath)
                                if (resolved != null) {
                                    folderToRename = resolved
                                    showRenameFolderDialog = true
                                } else {
                                    Toast.makeText(context, "폴더 정보를 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = "폴더 이름 변경")
                            }

                            if (vm.hasCustomFolderCover(fPath)) {
                                IconButton(onClick = {
                                    vm.setCustomFolderCover(fPath, null)
                                    vm.clearSelection()
                                    Toast.makeText(context, "폴더 대표 커버가 기본값으로 복원되었습니다.", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "기본 커버로 복원")
                                }
                            }
                        }
                        // 일괄 삭제 (확인 팝업 노출)
                        IconButton(onClick = { showBulkDeleteConfirmDialog = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "삭제", tint = MaterialTheme.colorScheme.error)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            } else if (clipboard != null) {
                // 상단 바 기반 이동/복사 클립보드 액션바
                val clip = clipboard!!
                val isMove = clip.op == com.np.gallery.ui.ClipboardOp.MOVE
                val opName = if (isMove) "이동" else "복사"
                val destDisplayName = if (currentTargetDir == vm.getStorageRoot()) "내부 저장소" else currentTargetDir.name

                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "${clip.totalCount}개 항목 $opName 대기 중",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "현재 위치: $destDisplayName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            vm.cancelClipboard()
                            Toast.makeText(context, "$opName 작업이 취소되었습니다.", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "취소")
                        }
                    },
                    actions = {
                        // 새 폴더 만들기 (현재 위치 바로 아래에 새 폴더를 만들고 그 안으로 바로 이동/붙여넣기 가능!)
                        IconButton(onClick = { showCreateFolderDialog = true }) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = "새 폴더")
                        }
                        // 여기에 이동 / 여기에 붙여넣기 실행 버튼
                        Button(
                            onClick = {
                                if (currentTargetDir == vm.getStorageRoot()) {
                                    Toast.makeText(
                                        context,
                                        "최상위 저장소 루트에는 미디어를 직접 둘 수 없습니다. Pictures, DCIM 등의 대상 폴더 내부로 이동한 후 눌러주세요.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Button
                                }
                                vm.executePasteToCurrent(currentTargetDir) { count ->
                                    if (count > 0) {
                                        Toast.makeText(
                                            context,
                                            "${count}개 항목을 '$destDisplayName'(으)로 ${opName}했습니다.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "이미 해당 폴더에 존재하는 항목이거나 이동할 수 없습니다.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isMove) Icons.Filled.DriveFileMove else Icons.Filled.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isMove) "여기로 이동" else "여기에 붙여넣기")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
                    )
                )
            } else {
                // 평상시 TopAppBar
                TopAppBar(
                    title = {
                        if (albumFilter != null) {
                            Column {
                                Text(
                                    text = vm.albumTitle(albumFilter) ?: "갤러리",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${visibleItems.size}개의 미디어",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                text = "갤러리",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    },
                    navigationIcon = {
                        if (albumFilter != null) {
                            IconButton(onClick = { vm.setAlbumFilter(null) }) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "전체 갤러리로 이동")
                            }
                        }
                    },
                    actions = {
                        // 검색창 토글
                        IconButton(onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) vm.setQuery("")
                        }) {
                            Icon(Icons.Filled.Search, contentDescription = "검색")
                        }

                        // 날짜별 그룹핑 토글 버튼 (타임라인 또는 앨범 내부에서 유용)
                        if (viewMode == com.np.gallery.model.ViewMode.TIMELINE || albumFilter != null) {
                            IconButton(onClick = { vm.setGroupByDate(!groupByDate) }) {
                                Icon(
                                    Icons.Filled.CalendarMonth,
                                    contentDescription = "날짜별 그룹화 토글",
                                    tint = if (groupByDate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // 1. 보기 모드 드롭다운 메뉴 (폴더 / 모든 사진 / 폴더 Tree / 탐색기)
                        Box {
                            IconButton(onClick = { showViewModeMenu = true }) {
                                Icon(
                                    Icons.Filled.GridView,
                                    contentDescription = "보기 모드 선택 (폴더/모든사진/폴더Tree/탐색기)",
                                    tint = if (showViewModeMenu) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            DropdownMenu(
                                expanded = showViewModeMenu,
                                onDismissRequest = { showViewModeMenu = false }
                            ) {
                                val isFolders = viewMode == com.np.gallery.model.ViewMode.ALBUMS_GRID || viewMode == com.np.gallery.model.ViewMode.ALBUMS_LIST
                                val isTimeline = viewMode == com.np.gallery.model.ViewMode.TIMELINE
                                val isTree = viewMode == com.np.gallery.model.ViewMode.EXPLORER && explorerViewType == "tree"
                                val isExplorer = viewMode == com.np.gallery.model.ViewMode.EXPLORER && explorerViewType == "browser"

                                DropdownMenuItem(
                                    text = { Text("📁 폴더 ${if (isFolders) "✓" else ""}") },
                                    onClick = {
                                        vm.setAlbumFilter(null)
                                        vm.setViewMode(com.np.gallery.model.ViewMode.ALBUMS_GRID)
                                        showViewModeMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("🖼️ 모든 사진 ${if (isTimeline) "✓" else ""}") },
                                    onClick = {
                                        vm.setAlbumFilter(null)
                                        vm.setViewMode(com.np.gallery.model.ViewMode.TIMELINE)
                                        showViewModeMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("🌲 폴더 Tree ${if (isTree) "✓" else ""}") },
                                    onClick = {
                                        vm.setAlbumFilter(null)
                                        vm.setViewMode(com.np.gallery.model.ViewMode.EXPLORER)
                                        vm.setExplorerViewType("tree")
                                        showViewModeMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("🗂️ 탐색기 ${if (isExplorer) "✓" else ""}") },
                                    onClick = {
                                        vm.setAlbumFilter(null)
                                        vm.setViewMode(com.np.gallery.model.ViewMode.EXPLORER)
                                        vm.setExplorerViewType("browser")
                                        showViewModeMenu = false
                                    }
                                )
                            }
                        }

                        // 2. 2,3,4열 (열 수 조절) 기능 - 다른 아이콘(ViewColumn)으로 옆에 추가
                        Box {
                            // 탭: 2→3→…→6→2 순환, 길게 누르기: 열 수 선택 메뉴
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        role = androidx.compose.ui.semantics.Role.Button,
                                        onClickLabel = "다음 열 수로 전환",
                                        onLongClickLabel = "열 수 선택",
                                        onClick = { vm.setColumns(if (columns >= 6) 2 else columns + 1) },
                                        onLongClick = { showColumnMenu = true }
                                    )
                            ) {
                                Icon(
                                    Icons.Filled.ViewColumn,
                                    contentDescription = "열 수 변경 (현재 ${columns}열)",
                                    tint = if (showColumnMenu) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            DropdownMenu(
                                expanded = showColumnMenu,
                                onDismissRequest = { showColumnMenu = false }
                            ) {
                                (2..6).forEach { col ->
                                    DropdownMenuItem(
                                        text = { Text("${col}열 ${if (col == columns) "✓" else ""}") },
                                        onClick = {
                                            vm.setColumns(col)
                                            showColumnMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // QP 정렬 다이얼로그 버튼
                        IconButton(onClick = { showSortDialog = true }) {
                            Icon(Icons.Filled.Sort, contentDescription = "정렬")
                        }

                        // 오버플로우 메뉴 (⋮)
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "더보기")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("새 앨범 만들기") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showCreateFolderDialog = true
                                    }
                                )
                                if (albumFilter != null) {
                                    DropdownMenuItem(
                                        text = { Text("폴더 이름 변경") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null)
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            val resolved = vm.resolveFolder(albumFilter!!)
                                            if (resolved != null) {
                                                folderToRename = resolved
                                                showRenameFolderDialog = true
                                            } else {
                                                Toast.makeText(context, "폴더 정보를 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                                if (trashEnabled) {
                                    DropdownMenuItem(
                                        text = { Text("휴지통 (${trashItems.size})") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Delete, contentDescription = null)
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            showTrashDialog = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("즐겨찾기") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        navController.navigate("favorites")
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (showHidden) "숨김 파일/폴더 숨기기" else "숨김 파일/폴더 표시")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (showHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        if (showHidden) {
                                            vm.setShowHidden(false)
                                            Toast.makeText(context, "숨김 파일 및 폴더를 숨겼습니다.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            if (hasHiddenPassword) {
                                                showVerifyPasswordDialog = true
                                            } else {
                                                showCreatePasswordDialog = true
                                            }
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("설정") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Settings, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 검색창 애니메이션
            AnimatedVisibility(
                visible = showSearchBar,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { vm.setQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    placeholder = { Text("사진 및 동영상 검색") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "검색") },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "지우기")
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



            when {
                // 권한 없음 안내
                !hasPermission -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("미디어 접근 권한이 필요합니다", style = MaterialTheme.typography.titleMedium)
                            IconButton(
                                onClick = onRequestPermission,
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                Text("권한 요청", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                // 로딩 중
                isLoading && visibleItems.isEmpty() && albums.isEmpty() -> {
                    com.np.gallery.ui.components.SkeletonGrid(columns = columns)
                }
                else -> {
                    // SmoothUI 시안 B: 폴더 진입/퇴장 시 부드러운 줌-페이드 전환 트랜지션 (버벅임 해결)
                    AnimatedContent(
                        targetState = albumFilter,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                                .togetherWith(fadeOut(animationSpec = tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)))
                        },
                        label = "FolderTransition",
                        modifier = Modifier.fillMaxSize()
                    ) { currentFilter ->
                        when {
                            // 폴더 탐색기 (Explorer / Tree 모드)
                            currentFilter == null && viewMode == com.np.gallery.model.ViewMode.EXPLORER -> {
                                FolderExplorerScreen(
                                    navController = navController,
                                    vm = vm,
                                    pickerMode = pickerMode,
                                    allowMultiple = allowMultiple,
                                    onPickItems = onPickItems
                                )
                            }
                            // 폴더 그리드 모드
                            currentFilter == null && viewMode == com.np.gallery.model.ViewMode.ALBUMS_GRID -> {
                                AlbumsGridView(
                                    albums = albums,
                                    columns = columns,
                                    folderCardAlpha = folderCardAlpha,
                                    selectedFolders = selectedFolders,
                                    inSelectionMode = inSelection,
                                    onZoomColumns = { vm.setColumns(it) },
                                    onAlbumClick = { album ->
                                        if (pickerMode) {
                                            vm.setAlbumFilter(album.key)
                                        } else if (inSelection) {
                                            val key = album.folderPath.ifBlank { album.name }
                                            vm.toggleSelectFolder(key)
                                        } else {
                                            vm.setAlbumFilter(album.key)
                                        }
                                    },
                                    onAlbumLongClick = { album ->
                                        if (!pickerMode) {
                                            val key = album.folderPath.ifBlank { album.name }
                                            vm.toggleSelectFolder(key)
                                        }
                                    }
                                )
                            }
                            // 폴더 목록 모드
                            currentFilter == null && viewMode == com.np.gallery.model.ViewMode.ALBUMS_LIST -> {
                                AlbumsListView(
                                    albums = albums,
                                    folderCardAlpha = folderCardAlpha,
                                    selectedFolders = selectedFolders,
                                    inSelectionMode = inSelection,
                                    onAlbumClick = { album ->
                                        if (pickerMode) {
                                            vm.setAlbumFilter(album.key)
                                        } else if (inSelection) {
                                            val key = album.folderPath.ifBlank { album.name }
                                            vm.toggleSelectFolder(key)
                                        } else {
                                            vm.setAlbumFilter(album.key)
                                        }
                                    },
                                    onAlbumLongClick = { album ->
                                        if (!pickerMode) {
                                            val key = album.folderPath.ifBlank { album.name }
                                            vm.toggleSelectFolder(key)
                                        }
                                    }
                                )
                            }
                            // 미디어 없음
                            visibleItems.isEmpty() && !isLoading && (pickerMode || mimeTypeFilter == null) -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (query.isNotBlank()) "검색 결과가 없습니다" else "표시할 미디어가 없습니다",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            // 전체 사진 (타임라인 미디어 그리드) 또는 특정 앨범 진입 상태
                            else -> {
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
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        contentPadding = PaddingValues(bottom = 80.dp, top = 2.dp, start = 2.dp, end = 2.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.fillMaxSize()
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
                                                    TimelineHeader(dateLabel = dateLabel, count = groupList.size)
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
                        }
                    }
                }
            }
        }

        // QP 스타일 정렬 다이얼로그 (폴더 View vs 사진 View 분리)
        if (showSortDialog) {
            val isFolderView = albumFilter == null &&
                (viewMode == com.np.gallery.model.ViewMode.ALBUMS_GRID ||
                 viewMode == com.np.gallery.model.ViewMode.ALBUMS_LIST)
            AlertDialog(
                onDismissRequest = { showSortDialog = false },
                title = {
                    Text(
                        if (isFolderView) "폴더 정렬 기준" else "사진 정렬 기준",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        if (isFolderView) {
                            // 폴더 View 전용 정렬
                            FolderSortOrder.values().forEach { order ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.setFolderSort(order)
                                            showSortDialog = false
                                        }
                                        .padding(vertical = 8.dp)
                                ) {
                                    RadioButton(
                                        selected = (folderSortOrder == order),
                                        onClick = {
                                            vm.setFolderSort(order)
                                            showSortDialog = false
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(order.label, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        } else {
                            // 사진/타임라인 전용 정렬
                            com.np.gallery.model.SortOrder.values().forEach { order ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.setSort(order)
                                            showSortDialog = false
                                        }
                                        .padding(vertical = 8.dp)
                                ) {
                                    RadioButton(
                                        selected = (sortOrder == order),
                                        onClick = {
                                            vm.setSort(order)
                                            showSortDialog = false
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(order.label, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSortDialog = false }) {
                        Text("닫기")
                    }
                }
            )
        }

        // 폴더 숨김 / 숨김 해제 관리 다이얼로그 (.nomedia)
        if (folderToManage != null) {
            val album = folderToManage!!
            AlertDialog(
                onDismissRequest = { folderToManage = null },
                title = { Text(album.name, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        if (album.folderPath.isNotBlank()) {
                            Text(
                                text = "경로: ${album.folderPath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        if (album.isHidden) {
                            Text("현재 이 폴더는 숨겨져 있습니다.\n숨김을 해제하시겠습니까? (.nomedia 파일이 삭제되고 미디어가 다시 스캔됩니다)")
                        } else {
                            Text("이 폴더를 갤러리에서 숨기시겠습니까?\n폴더 내에 .nomedia 파일이 생성되어 갤러리 및 타 미디어 앱에서 제외됩니다.")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (album.isHidden) {
                            vm.unhideFolder(album.folderPath)
                        } else {
                            vm.hideFolder(album.folderPath)
                        }
                        folderToManage = null
                    }) {
                        Text(
                            text = if (album.isHidden) "숨김 해제" else "폴더 숨기기",
                            color = if (album.isHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { folderToManage = null }) {
                        Text("취소")
                    }
                }
            )
        }

        // 새 폴더(앨범) 만들기 다이얼로그 (현재 진입/탐색 중인 폴더 위치에 바로 생성)
        if (showCreateFolderDialog) {
            CreateFolderDialog(
                parentDir = currentTargetDir,
                selectedCount = totalSelectedCount,
                onDismissRequest = { showCreateFolderDialog = false },
                onConfirm = { createdDir, moveSelected ->
                    showCreateFolderDialog = false
                    vm.createNewAlbum(createdDir, moveSelected) { success ->
                        if (success) {
                            Toast.makeText(
                                context,
                                if (moveSelected && inSelection)
                                    "새 폴더 '${createdDir.name}' 생성 및 이동 완료"
                                else
                                    "새 폴더 '${createdDir.name}' 생성 완료",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, "폴더 생성에 실패했습니다.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }

        // 폴더 이름 변경 다이얼로그
        if (showRenameFolderDialog && folderToRename != null) {
            val targetFolder = folderToRename!!
            RenameFolderDialog(
                folder = targetFolder,
                onDismissRequest = {
                    showRenameFolderDialog = false
                    folderToRename = null
                },
                onConfirm = { newName ->
                    showRenameFolderDialog = false
                    val oldPath = targetFolder.absolutePath
                    val oldName = targetFolder.name
                    folderToRename = null
                    vm.renameFolder(oldPath, newName) { success, msg ->
                        if (success) {
                            Toast.makeText(context, "'$oldName' 폴더가 '$newName'(으)로 변경되었습니다.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }

        // 숨김 모드 비밀번호 최초 생성 다이얼로그
        if (showCreatePasswordDialog) {
            CreatePasswordDialog(
                onDismissRequest = { showCreatePasswordDialog = false },
                onPasswordCreated = { hash ->
                    vm.setHiddenPassword(hash)
                    vm.setShowHidden(true)
                    showCreatePasswordDialog = false
                    Toast.makeText(context, "비밀번호가 설정되었습니다. 숨김 파일이 표시됩니다.", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 숨김 모드 비밀번호 검증 다이얼로그
        if (showVerifyPasswordDialog) {
            VerifyPasswordDialog(
                correctHash = vm.getHiddenPasswordHash() ?: "",
                onUpgradeHash = vm::setHiddenPassword,
                onDismissRequest = { showVerifyPasswordDialog = false },
                onSuccess = {
                    vm.setShowHidden(true)
                    showVerifyPasswordDialog = false
                    Toast.makeText(context, "인증되었습니다. 숨김 파일이 표시됩니다.", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 선택 항목 일괄 삭제 확인 다이얼로그 (실수 삭제 방지 안전장치)
        if (showBulkDeleteConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showBulkDeleteConfirmDialog = false },
                title = {
                    Text(
                        if (trashEnabled) "휴지통으로 이동" else "영구 삭제 확인",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        if (trashEnabled) {
                            "선택한 ${totalSelectedCount}개의 항목을 휴지통으로 이동하시겠습니까?\n(${trashRetentionDays}일 동안 보관 후 자동으로 영구 삭제됩니다.)"
                        } else {
                            "선택한 ${totalSelectedCount}개의 미디어를 영구적으로 삭제하시겠습니까?\n이 작업은 되돌릴 수 없으며 기기에서 완전히 삭제됩니다."
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showBulkDeleteConfirmDialog = false
                            vm.requestDeleteSelected()
                            Toast.makeText(
                                context,
                                if (trashEnabled) "휴지통으로 이동되었습니다." else "영구 삭제되었습니다.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        Text(
                            if (trashEnabled) "휴지통 이동" else "영구 삭제",
                            color = if (trashEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDeleteConfirmDialog = false }) {
                        Text("취소")
                    }
                }
            )
        }

        // 휴지통 관리 다이얼로그
        if (showTrashDialog) {
            TrashDialog(
                vm = vm,
                onDismiss = { showTrashDialog = false }
            )
        }
    }

        // 플로팅 하단 보기 전환 바 (폴더 Tree는 상단 보기 모드 메뉴에 유지)
        if (hasPermission && !pickerMode && !inSelection && clipboard == null) {
            val isFolders = viewMode == com.np.gallery.model.ViewMode.ALBUMS_GRID || viewMode == com.np.gallery.model.ViewMode.ALBUMS_LIST
            com.np.gallery.ui.components.FloatingPillNav(
                tabs = listOf(
                    com.np.gallery.ui.components.PillTab("탐색기", Icons.Filled.FolderOpen, viewMode == com.np.gallery.model.ViewMode.EXPLORER) {
                        vm.setAlbumFilter(null)
                        vm.setViewMode(com.np.gallery.model.ViewMode.EXPLORER)
                    },
                    com.np.gallery.ui.components.PillTab("모든 사진", Icons.Filled.PhotoLibrary, viewMode == com.np.gallery.model.ViewMode.TIMELINE) {
                        vm.setAlbumFilter(null)
                        vm.setViewMode(com.np.gallery.model.ViewMode.TIMELINE)
                    },
                    com.np.gallery.ui.components.PillTab("폴더", Icons.Filled.GridView, isFolders) {
                        vm.setAlbumFilter(null)
                        if (!isFolders) vm.setViewMode(com.np.gallery.model.ViewMode.ALBUMS_GRID)
                    },
                    com.np.gallery.ui.components.PillTab("즐겨찾기", Icons.Filled.Favorite, false) {
                        navController.navigate("favorites")
                    }
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            )
        }
}
}


// 타임라인 스티키 헤더 컴포넌트
@Composable
private fun TimelineHeader(dateLabel: String, count: Int) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${count}장",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// 미디어 아이템 썸네일 카드 컴포넌트
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaItemCard(
    item: MediaItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                } else Modifier
            )
            .bounceCombinedClickable(
                scaleDown = 0.92f,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            ),
        shape = RoundedCornerShape(4.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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

            // 동영상 재생시간 및 비디오 아이콘 배지 (우측 하단)
            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "동영상",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        if (item.duration > 0) {
                            Text(
                                text = formatDuration(item.duration),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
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
                        .padding(6.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(),
                        exit = scaleOut() + fadeOut()
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "선택됨",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(22.dp)
                                .background(Color.White, CircleShape)
                        )
                    }
                    if (!isSelected) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                                .border(1.5.dp, Color.White, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

// 앨범 그리드 뷰 (동적 열 수 및 핀치 줌 지원)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumsGridView(
    albums: List<com.np.gallery.model.Album>,
    columns: Int,
    folderCardAlpha: Float = 0.65f,
    selectedFolders: Set<String> = emptySet(),
    inSelectionMode: Boolean = false,
    onZoomColumns: (Int) -> Unit,
    onAlbumClick: (com.np.gallery.model.Album) -> Unit,
    onAlbumLongClick: (com.np.gallery.model.Album) -> Unit
) {
    var accumulatedZoom by remember { mutableFloatStateOf(1f) }

    if (albums.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("앨범이 없습니다", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(columns) {
                    detectTransformGestures { _, _, zoom, _ ->
                        accumulatedZoom *= zoom
                        if (accumulatedZoom > 1.35f) {
                            if (columns > 2) onZoomColumns(columns - 1)
                            accumulatedZoom = 1f
                        } else if (accumulatedZoom < 0.75f) {
                            if (columns < 6) onZoomColumns(columns + 1)
                            accumulatedZoom = 1f
                        }
                    }
                }
        ) {
            val gridSpacing = if (columns >= 5) 4.dp else 8.dp
            val cardCorner = if (columns >= 5) 10.dp else 16.dp
            val inset = if (columns >= 5) 3.dp else 5.dp

            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp, start = gridSpacing, end = gridSpacing),
                verticalArrangement = Arrangement.spacedBy(gridSpacing),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                modifier = Modifier.fillMaxSize()
            ) {
            items(albums, key = { it.key }) { album ->
                val isSelected = (album.folderPath.isNotBlank() && album.folderPath in selectedFolders) || album.name in selectedFolders
                // 글래스 카드: 반투명 카드 + 안쪽 썸네일 + 우상단 개수 배지 (탐색기 FolderCard와 같은 스타일)
                androidx.compose.material3.Card(
                    border = androidx.compose.foundation.BorderStroke(
                        if (isSelected) 2.5.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardCorner))
                        .bounceCombinedClickable(
                            scaleDown = 0.92f,
                            onClick = { onAlbumClick(album) },
                            onLongClick = { onAlbumLongClick(album) }
                        ),
                    shape = RoundedCornerShape(cardCorner),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f * folderCardAlpha)
                    )
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(inset)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(cardCorner - inset))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                            ) {
                                if (album.coverUri != null) {
                                    val context = LocalContext.current
                                    val isCoverAnimated = com.np.gallery.ui.components.rememberIsAnimated(album.coverUri)
                                    val coverRequest = remember(album.coverUri, isCoverAnimated) {
                                        ImageRequest.Builder(context)
                                            .data(album.coverUri)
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
                                        contentDescription = album.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(alpha = folderCardAlpha)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(alpha = folderCardAlpha),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(if (columns >= 5) 32.dp else 48.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // 숨김 폴더 배지 표시
                                if (album.isHidden) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.75f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(if (columns >= 5) 3.dp else 6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.VisibilityOff,
                                                contentDescription = "숨김 폴더",
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            if (columns < 5) {
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = "숨김",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                // 개수 배지 (선택 모드에서는 체크 표시가 이 자리를 씀)
                                if (!inSelectionMode) {
                                    Text(
                                        text = "%,d".format(album.count),
                                        style = if (columns >= 5) MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp) else MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(if (columns >= 5) 3.dp else 6.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                            .padding(horizontal = if (columns >= 5) 4.dp else 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            AutoResizeText(
                                text = album.name,
                                style = (if (columns >= 5) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge).copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(
                                    start = 4.dp,
                                    end = 4.dp,
                                    top = if (columns >= 5) 3.dp else 5.dp,
                                    bottom = 1.dp
                                )
                            )
                        }

                        // 다중 선택 모드 체크박스 오버레이
                        if (inSelectionMode) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isSelected,
                                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(),
                                    exit = scaleOut() + fadeOut()
                                ) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "선택됨",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                }
                                if (!isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                                            .border(1.5.dp, Color.White, CircleShape)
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
}

// 앨범 리스트 뷰 (가로 목록 형태)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumsListView(
    albums: List<com.np.gallery.model.Album>,
    folderCardAlpha: Float = 0.65f,
    selectedFolders: Set<String> = emptySet(),
    inSelectionMode: Boolean = false,
    onAlbumClick: (com.np.gallery.model.Album) -> Unit,
    onAlbumLongClick: (com.np.gallery.model.Album) -> Unit
) {
    if (albums.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("앨범이 없습니다", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(albums, key = { it.key }) { album ->
                val isSelected = (album.folderPath.isNotBlank() && album.folderPath in selectedFolders) || album.name in selectedFolders
                androidx.compose.material3.Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                            else Modifier
                        )
                        .bounceCombinedClickable(
                            scaleDown = 0.93f,
                            onClick = { onAlbumClick(album) },
                            onLongClick = { onAlbumLongClick(album) }
                        ),
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = folderCardAlpha)
                    )
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 10.dp,
                                    top = 10.dp,
                                    bottom = 10.dp,
                                    end = if (inSelectionMode) 44.dp else 10.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                if (album.coverUri != null) {
                                    val context = LocalContext.current
                                    val isCoverAnimated = com.np.gallery.ui.components.rememberIsAnimated(album.coverUri)
                                    val coverRequest = remember(album.coverUri, isCoverAnimated) {
                                        ImageRequest.Builder(context)
                                            .data(album.coverUri)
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
                                        contentDescription = album.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(alpha = folderCardAlpha)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(alpha = folderCardAlpha),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(36.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (album.isHidden) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.75f),
                                        shape = RoundedCornerShape(bottomStart = 8.dp),
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.VisibilityOff,
                                                contentDescription = "숨김",
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp)
                            ) {
                                AutoResizeText(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                if (album.relativePath.isNotBlank()) {
                                    Text(
                                        text = album.relativePath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${album.count}개의 항목",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }

                        if (inSelectionMode) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 12.dp)
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isSelected,
                                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(),
                                    exit = scaleOut() + fadeOut()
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
        }
    }
}
