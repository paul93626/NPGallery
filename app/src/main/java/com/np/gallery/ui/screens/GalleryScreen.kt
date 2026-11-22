package com.np.gallery.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import com.np.gallery.model.ViewMode
import com.np.gallery.ui.ClipboardState
import com.np.gallery.ui.GalleryViewModel

/**
 * GalleryScreen 화면 로컬 UI 상태 (검색창·메뉴·다이얼로그 표시 여부).
 * 화면 최상위에서 한 번 remember 되므로 수명은 예전 개별 remember 변수와 같다.
 * 값을 읽는 쪽이 하위 컴포저블(상단 바, 다이얼로그 등)이라 토글해도 화면 전체가 다시 그려지지 않는다.
 */
@Stable
internal class GalleryScreenState {
    var showSearchBar by mutableStateOf(false)
    var showSortDialog by mutableStateOf(false)
    var showColumnMenu by mutableStateOf(false)
    var showOverflowMenu by mutableStateOf(false)
    var showViewModeMenu by mutableStateOf(false)
    var showCreateFolderDialog by mutableStateOf(false)
    var showRenameFolderDialog by mutableStateOf(false)
    var folderToRename by mutableStateOf<java.io.File?>(null)
    var showCreatePasswordDialog by mutableStateOf(false)
    var showVerifyPasswordDialog by mutableStateOf(false)
    var showBulkDeleteConfirmDialog by mutableStateOf(false)
    var showTrashDialog by mutableStateOf(false)
    var folderToManage by mutableStateOf<com.np.gallery.model.Album?>(null)
    var backPressedTime by mutableLongStateOf(0L)
}

// 갤러리 타임라인 & 그리드 화면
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
    val visibleItemsSnapshot by vm.visibleItems.collectAsStateWithLifecycle()
    val visibleItemsHiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
    val visibleItems = if (visibleItemsHiddenVisible) visibleItemsSnapshot else visibleItemsSnapshot.filterNot { it.isHidden }
    val favoriteItemsSnapshot by vm.favoriteItems.collectAsStateWithLifecycle()
    val favoriteItems = if (visibleItemsHiddenVisible) favoriteItemsSnapshot else favoriteItemsSnapshot.filterNot { it.isHidden }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val columns by vm.columns.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val albumFilter by vm.albumFilter.collectAsStateWithLifecycle()
    val viewMode by vm.viewMode.collectAsStateWithLifecycle()
    val albumsSnapshot by vm.sortedAlbums.collectAsStateWithLifecycle()
    val albumsHiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
    val albums = if (albumsHiddenVisible) albumsSnapshot else albumsSnapshot.filterNot { it.isHidden }
    val mimeTypeFilter by vm.mimeTypeFilter.collectAsStateWithLifecycle()

    val selectedFolders by vm.selectedFolders.collectAsStateWithLifecycle()
    val clipboard by vm.clipboard.collectAsStateWithLifecycle()
    val totalSelectedCount = selection.size + selectedFolders.size
    val inSelection = totalSelectedCount > 0

    val savedBackgroundUri by vm.appearance.appBackgroundUri.collectAsStateWithLifecycle()
    val appBackgroundUri = savedBackgroundUri.takeUnless { com.np.gallery.ui.components.LocalOpaqueSurfaces.current }
    val state = remember { GalleryScreenState() }

    GalleryBackHandler(
        vm = vm,
        state = state,
        inSelection = inSelection,
        pickerMode = pickerMode,
        albumFilter = albumFilter,
        viewMode = viewMode,
        clipboard = clipboard,
        onCancelPicker = onCancelPicker
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // QP Gallery 시그니처: 앱 내 커스텀 배경화면 및 투명도 오버레이 (GIF 애니메이션 루프 및 줌/팬 적용)
        if (appBackgroundUri != null) {
            GalleryAppBackground(vm = vm, appBackgroundUri = appBackgroundUri)
        }

        Scaffold(
            containerColor = if (appBackgroundUri != null) Color.Transparent else MaterialTheme.colorScheme.background,
            topBar = {
                GalleryTopBar(
                    navController = navController,
                    vm = vm,
                    state = state,
                    pickerMode = pickerMode,
                    allowMultiple = allowMultiple,
                    onCancelPicker = onCancelPicker,
                    albumFilter = albumFilter,
                    selection = selection,
                    selectedFolders = selectedFolders,
                    clipboard = clipboard,
                    visibleItems = visibleItems,
                    viewMode = viewMode,
                    columns = columns,
                    appBackgroundUri = appBackgroundUri
                )
            },
            bottomBar = {
                // 외부 앱 다중 선택 피커: 선택 개수 + 완료 버튼을 내비게이션 영역 위에 고정
                if (pickerMode && allowMultiple) {
                    GalleryPickerBottomBar(
                        vm = vm,
                        selectedCount = selection.size,
                        onPickItems = onPickItems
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
                GallerySearchBar(vm = vm, state = state)

                // 권한 없음 / 로딩(스켈레톤) / 본문 사이를 300ms 겹쳐 전환 → 스켈레톤이 제자리에서 사진으로 바뀜
                val bodyPhase = when {
                    !hasPermission -> 0
                    isLoading && visibleItems.isEmpty() && albums.isEmpty() -> 1
                    else -> 2
                }
                androidx.compose.animation.Crossfade(
                    targetState = bodyPhase,
                    animationSpec = tween(if (com.np.gallery.ui.components.LocalReducedMotion.current) 0 else 300),
                    modifier = Modifier.fillMaxSize(),
                    label = "bodyPhase"
                ) { phase ->
                when {
                    // 권한 없음 안내
                    phase == 0 -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.readableOverBackground(appBackgroundUri != null)
                            ) {
                                Text(stringResource(R.string.gallery_permission_required), style = MaterialTheme.typography.titleMedium)
                                IconButton(
                                    onClick = onRequestPermission,
                                    modifier = Modifier.padding(top = 8.dp)
                                ) {
                                    Text(stringResource(R.string.gallery_request_permission), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    // 로딩 중
                    phase == 1 -> {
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
                                currentFilter == null && viewMode == ViewMode.EXPLORER -> {
                                    FolderExplorerScreen(
                                        navController = navController,
                                        vm = vm,
                                        pickerMode = pickerMode,
                                        allowMultiple = allowMultiple,
                                        onPickItems = onPickItems
                                    )
                                }
                                // 폴더 그리드 모드
                                currentFilter == null && viewMode == ViewMode.ALBUMS_GRID -> {
                                    GalleryAlbumsGrid(
                                        vm = vm,
                                        albums = albums,
                                        columns = columns,
                                        selectedFolders = selectedFolders,
                                        inSelection = inSelection,
                                        pickerMode = pickerMode
                                    )
                                }
                                // 폴더 목록 모드
                                currentFilter == null && viewMode == ViewMode.ALBUMS_LIST -> {
                                    GalleryAlbumsList(
                                        vm = vm,
                                        albums = albums,
                                        selectedFolders = selectedFolders,
                                        inSelection = inSelection,
                                        pickerMode = pickerMode
                                    )
                                }
                                // 즐겨찾기 보기 모드
                                currentFilter == null && viewMode == ViewMode.FAVORITES -> {
                                    if (favoriteItems.isEmpty()) FavoritesEmptyState(hasBackground = appBackgroundUri != null)
                                    else GalleryMediaGrid(
                                        navController = navController,
                                        vm = vm,
                                        columns = columns,
                                        visibleItems = favoriteItems,
                                        selection = selection,
                                        inSelection = inSelection,
                                        pickerMode = pickerMode,
                                        allowMultiple = allowMultiple,
                                        onPickItems = onPickItems,
                                        listScreen = com.np.gallery.ui.components.MediaListScreen.FAVORITES
                                    )
                                }
                                // 미디어 없음
                                visibleItems.isEmpty() && !isLoading && (pickerMode || mimeTypeFilter == null) -> {
                                    GalleryEmptyState(vm = vm)
                                }
                                // 전체 사진 (타임라인 미디어 그리드) 또는 특정 앨범 진입 상태
                                else -> {
                                    GalleryMediaGrid(
                                        navController = navController,
                                        vm = vm,
                                        columns = columns,
                                        visibleItems = visibleItems,
                                        selection = selection,
                                        inSelection = inSelection,
                                        pickerMode = pickerMode,
                                        allowMultiple = allowMultiple,
                                        onPickItems = onPickItems,
                                        listScreen = if (currentFilter == null) com.np.gallery.ui.components.MediaListScreen.TIMELINE
                                            else com.np.gallery.ui.components.MediaListScreen.ALBUM
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            // 정렬 / 폴더 관리 / 새 폴더 / 이름 변경 / 비밀번호 / 일괄 삭제 / 휴지통 다이얼로그
            GalleryDialogs(
                vm = vm,
                state = state,
                albumFilter = albumFilter,
                viewMode = viewMode,
                visibleItems = visibleItems,
                totalSelectedCount = totalSelectedCount,
                inSelection = inSelection
            )
        }

        // 플로팅 하단 보기 전환 바 (폴더 Tree는 상단 보기 모드 메뉴에 유지)
        if (hasPermission && !pickerMode && !inSelection && clipboard == null) {
            val isFolders = viewMode == ViewMode.ALBUMS_GRID || viewMode == ViewMode.ALBUMS_LIST
            com.np.gallery.ui.components.FloatingPillNav(
                tabs = listOf(
                    com.np.gallery.ui.components.PillTab(stringResource(R.string.gallery_tab_explorer), Icons.Filled.FolderOpen, viewMode == ViewMode.EXPLORER) {
                        vm.setAlbumFilter(null)
                        vm.setViewMode(ViewMode.EXPLORER)
                    },
                    com.np.gallery.ui.components.PillTab(stringResource(R.string.gallery_tab_all_photos), Icons.Filled.PhotoLibrary, viewMode == ViewMode.TIMELINE) {
                        vm.setAlbumFilter(null)
                        vm.setViewMode(ViewMode.TIMELINE)
                    },
                    com.np.gallery.ui.components.PillTab(stringResource(R.string.gallery_tab_folders), Icons.Filled.GridView, isFolders) {
                        vm.setAlbumFilter(null)
                        if (!isFolders) vm.setViewMode(ViewMode.ALBUMS_GRID)
                    },
                    com.np.gallery.ui.components.PillTab(stringResource(R.string.gallery_favorites), Icons.Filled.Favorite, viewMode == ViewMode.FAVORITES) {
                        vm.setAlbumFilter(null)
                        vm.setViewMode(ViewMode.FAVORITES)
                    }
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            )
        }

        // 파일 작업 진행률(취소) 카드와 "되돌리기" 스낵바 — 하단 보기 전환 바 위에 표시
        com.np.gallery.ui.components.OperationFeedbackHost(
            vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp)
        )
    }
}

// 현재 사용자가 탐색/위치 중인 실제 물리 디렉토리 (이동/복사 대기 바와 새 폴더 다이얼로그에서만 사용)
@Composable
internal fun rememberGalleryTargetDir(
    vm: GalleryViewModel,
    albumFilter: String?,
    visibleItems: List<MediaItem>,
    viewMode: ViewMode
): java.io.File {
    val currentExplorerPath by vm.currentExplorerPath.collectAsStateWithLifecycle()
    val selectedTreeFolder by vm.selectedTreeFolder.collectAsStateWithLifecycle()
    return remember(currentExplorerPath, selectedTreeFolder, albumFilter, visibleItems, viewMode) {
        when {
            viewMode == ViewMode.EXPLORER && !currentExplorerPath.isNullOrBlank() -> {
                java.io.File(vm.getStorageRoot(), currentExplorerPath!!)
            }
            viewMode == ViewMode.EXPLORER && selectedTreeFolder != null -> {
                java.io.File(selectedTreeFolder!!.absolutePath)
            }
            albumFilter != null -> {
                visibleItems.firstOrNull()?.let { java.io.File(it.fullPath).parentFile }
                    ?: albumFilter.let { f -> if (f.startsWith("/")) java.io.File(f) else java.io.File(vm.getStorageRoot(), f) }
            }
            else -> vm.getStorageRoot()
        }
    }
}

// 계층적 뒤로가기 처리: 다중 선택 해제 -> 클립보드 취소 -> 검색창 닫기 -> 앨범 필터 해제 -> 트리 선택 폴더 해제 -> 탐색기 상위 폴더 -> 피커 모드 취소 -> 폴더 홈으로 복귀 -> 2초 내 더블 백 종료 방지
@Composable
private fun GalleryBackHandler(
    vm: GalleryViewModel,
    state: GalleryScreenState,
    inSelection: Boolean,
    pickerMode: Boolean,
    albumFilter: String?,
    viewMode: ViewMode,
    clipboard: ClipboardState?,
    onCancelPicker: () -> Unit
) {
    val context = LocalContext.current
    val currentExplorerPath by vm.currentExplorerPath.collectAsStateWithLifecycle()
    val selectedTreeFolder by vm.selectedTreeFolder.collectAsStateWithLifecycle()
    val explorerViewType by vm.explorerViewType.collectAsStateWithLifecycle()
    val clipboardCancelledMsg = stringResource(R.string.gallery_toast_clipboard_cancelled)
    val pressBackAgainMsg = stringResource(R.string.gallery_toast_press_back_again)

    BackHandler {
        when {
            inSelection && !pickerMode -> vm.clearSelection()
            state.showSearchBar -> {
                state.showSearchBar = false
                vm.setQuery("")
            }
            albumFilter != null -> vm.setAlbumFilter(null)
            viewMode == ViewMode.FAVORITES -> vm.leaveFavorites()
            viewMode == ViewMode.EXPLORER && selectedTreeFolder != null -> {
                vm.selectTreeFolder(null)
            }
            viewMode == ViewMode.EXPLORER && explorerViewType == com.np.gallery.model.ExplorerViewType.BROWSER && currentExplorerPath != null -> {
                vm.navigateExplorerUp()
            }
            clipboard != null -> {
                vm.cancelClipboard()
                vm.showMessage(clipboardCancelledMsg)
            }
            pickerMode -> {
                onCancelPicker()
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - state.backPressedTime < 2000L) {
                    (context as? android.app.Activity)?.finish()
                } else {
                    state.backPressedTime = now
                    vm.showMessage(pressBackAgainMsg)
                }
            }
        }
    }
}

// 앱 내 커스텀 배경 이미지 + 투명도 오버레이. 배경 투명도/배율/위치 값은 여기서만 구독한다.
@Composable
private fun GalleryAppBackground(vm: GalleryViewModel, appBackgroundUri: String?) {
    val context = LocalContext.current
    val appBackgroundAlpha by vm.appearance.appBackgroundAlpha.collectAsStateWithLifecycle()
    val appBackgroundScale by vm.appearance.appBackgroundScale.collectAsStateWithLifecycle()
    val appBackgroundOffsetX by vm.appearance.appBackgroundOffsetX.collectAsStateWithLifecycle()
    val appBackgroundOffsetY by vm.appearance.appBackgroundOffsetY.collectAsStateWithLifecycle()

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

