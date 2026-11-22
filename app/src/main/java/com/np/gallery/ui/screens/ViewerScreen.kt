package com.np.gallery.ui.screens

import android.app.Activity
import android.app.WallpaperManager
import android.content.Intent
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.np.gallery.ui.components.VideoFitMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.util.ExternalMediaHelper
import com.np.gallery.model.ExifHelper
import com.np.gallery.model.MediaDetails
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.ExifDialog
import com.np.gallery.ui.components.GifExtractDialog
import com.np.gallery.ui.components.SlideshowDialog
import com.np.gallery.ui.components.VideoPlayer
import com.np.gallery.ui.components.WallpaperPreviewDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 사진 화면 맞춤 모드
 */
enum class ImageFitMode(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val contentScale: ContentScale,
    val icon: ImageVector
) {
    FIT(R.string.viewer_fit_fit, R.string.viewer_fit_fit_desc, ContentScale.Fit, Icons.Filled.FitScreen),
    FIT_WIDTH(R.string.viewer_fit_width, R.string.viewer_fit_width_desc, ContentScale.FillWidth, Icons.Filled.SwapHoriz),
    FIT_HEIGHT(R.string.viewer_fit_height, R.string.viewer_fit_height_desc, ContentScale.FillHeight, Icons.Filled.SwapVert),
    CROP(R.string.viewer_fit_crop, R.string.viewer_fit_crop_desc, ContentScale.Crop, Icons.Filled.CropFree),
    STRETCH(R.string.viewer_fit_stretch, R.string.viewer_fit_stretch_desc, ContentScale.FillBounds, Icons.Filled.AspectRatio),
    ORIGINAL(R.string.viewer_fit_original, R.string.viewer_fit_original_desc, ContentScale.None, Icons.Filled.ZoomIn)
}

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun ViewerScreen(
    item: MediaItem? = null,
    initialMediaId: Long = item?.id ?: -1L,
    onBack: () -> Unit,
    vm: GalleryViewModel = viewModel(),
    pickerMode: Boolean = false,
    onPickItem: ((MediaItem) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    // 스와이프 범위 목록은 IO에서 계산한다(폴더 읽기가 메인 스레드를 막지 않도록).
    // 준비되기 전에는 null → 아래에서 검은 화면을 잠깐 보여줌.
    var preparedItems by remember(initialMediaId) { mutableStateOf<List<MediaItem>?>(null) }
    var prepareAttempt by remember(initialMediaId) { mutableIntStateOf(0) }
    var prepareFailed by remember(initialMediaId) { mutableStateOf(false) }
    var prepareError by remember(initialMediaId) { mutableIntStateOf(R.string.viewer_prepare_failed) }
    var showPreparing by remember(initialMediaId) { mutableStateOf(false) }
    val allItems by vm.items.collectAsStateWithLifecycle()
    // 외부 앱에서 열면 목록 로드 전에 준비가 먼저 돌아 빈 목록이 나온다 → 로드 후 한 번 더 준비
    val externalListReady = item != null && allItems.isNotEmpty()
    LaunchedEffect(initialMediaId, prepareAttempt, externalListReady) {
        prepareFailed = false
        preparedItems = null
        try { preparedItems = vm.prepareViewer(initialMediaId) } catch (cancelled: CancellationException) { throw cancelled } catch (failure: Exception) {
            prepareError = if (failure is SecurityException) R.string.viewer_permission_lost else R.string.viewer_prepare_failed
            prepareFailed = true
        }
    }
    LaunchedEffect(initialMediaId, prepareAttempt, preparedItems, prepareFailed) {
        showPreparing = false
        if (preparedItems == null && !prepareFailed) { delay(300); showPreparing = true }
    }

    val currentViewerItems by vm.currentViewerItems.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val hiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
    val protectedMode by vm.hasHiddenPassword.collectAsStateWithLifecycle()
    val initialItem = item ?: preparedItems?.firstOrNull { it.id == initialMediaId }
    val hiddenBlocked = protectedMode && !hiddenVisible && initialItem?.let {
        it.isHidden || (item != null && it.fullPath.isBlank())
    } == true
    if (hiddenBlocked) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        vm.getHiddenPasswordHash()?.let { hash ->
            com.np.gallery.ui.components.VerifyPasswordDialog(
                correctHash = hash,
                onDismissRequest = { vm.clearViewerItems(); onBack() },
                onSuccess = { vm.setShowHidden(true) },
                onUpgradeHash = vm::setHiddenPassword
            )
        }
        return
    }
    val trashEnabled by vm.trashEnabled.collectAsStateWithLifecycle()
    val trashRetentionDays by vm.trashRetentionDays.collectAsStateWithLifecycle()

    // 뷰어에서 사용할 미디어 목록:
    // 현재 진입한 특정 폴더/화면 스코프의 미디어로 엄격히 한정 (다른 폴더 미디어 노출 방지)
    val preparedOrNull: List<MediaItem>? = remember(preparedItems, currentViewerItems, allItems, item) {
        when {
            // 외부 앱에서 연 파일이 갤러리 목록에 없으면 그 한 장만
            item != null && (allItems.isEmpty() || !allItems.any { it.id == item.id || it.uri == item.uri }) -> listOf(item)
            preparedItems == null -> null
            // 삭제 등으로 갱신된 목록(currentViewerItems)을 우선. 외부에서 연 파일은 목록에서 빠지지 않게 한다
            else -> (currentViewerItems ?: preparedItems.orEmpty()).let { list ->
                if (item != null && list.none { it.id == item.id || it.uri == item.uri }) listOf(item) else list
            }
        }
    }

    if (preparedOrNull == null) {
        BackHandler { vm.clearViewerItems(); onBack() }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            item?.let { preview ->
                AsyncImage(model = preview.uri, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit, alpha = 0.35f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (showPreparing && !prepareFailed) CircularProgressIndicator(color = Color.White)
                if (prepareFailed || showPreparing) Text(
                    stringResource(if (prepareFailed) prepareError else R.string.viewer_preparing), color = Color.White)
                item?.displayName?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color.White, maxLines = 2) }
                if (prepareFailed) Button(onClick = { prepareAttempt++ }) { Text(stringResource(R.string.viewer_retry)) }
                TextButton(onClick = { vm.clearViewerItems(); onBack() }) { Text(stringResource(R.string.viewer_back), color = Color.White) }
            }
        }
        return
    }
    val items: List<MediaItem> = if (protectedMode && !hiddenVisible)
        preparedOrNull.filterNot { it.isHidden } else preparedOrNull

    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) {
            vm.clearViewerItems()
            onBack()
        }
    }

    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.viewer_no_media), color = Color.White)
        }
        return
    }

    val initialIndex = remember(initialMediaId, items, item) {
        val found = items.indexOfFirst { it.id == initialMediaId || (item != null && it.uri == item.uri) }
        if (found >= 0) found else 0
    }

    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { items.size }
    )

    val safeIndex = pagerState.currentPage.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentItem = items.getOrNull(safeIndex) ?: items.first()

    // 화면 컨트롤 상태
    var isBarsVisible by remember { mutableStateOf(true) }

    // 몰입 모드: 바가 숨겨지면 상태/내비게이션 바도 숨기고, 뷰어를 떠날 때 항상 복원
    val hostView = LocalView.current
    DisposableEffect(isBarsVisible) {
        val controller = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, hostView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isBarsVisible) controller?.show(WindowInsetsCompat.Type.systemBars())
        else controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    var currentScale by remember { mutableFloatStateOf(1f) }
    val animatedRotation = remember { androidx.compose.animation.core.Animatable(0f) }
    val viewerReducedMotion = com.np.gallery.ui.components.LocalReducedMotion.current
    // 회전: 넘침 없이 320ms에 안착
    val rotationSpec = androidx.compose.animation.core.tween<Float>(
        if (viewerReducedMotion) 0 else 320, easing = com.np.gallery.ui.theme.EaseOutSettle
    )
    // 위·아래 막대: 12dp만 움직이며 페이드, 숨길 때가 더 빠름
    val barShift = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
    val barInSpec = androidx.compose.animation.core.tween<Float>(220, easing = androidx.compose.animation.core.EaseOutQuint)
    val barInSlide = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(220, easing = androidx.compose.animation.core.EaseOutQuint)
    val barOutSpec = androidx.compose.animation.core.tween<Float>(150, easing = androidx.compose.animation.core.EaseIn)
    val barOutSlide = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(150, easing = androidx.compose.animation.core.EaseIn)

    // 화면 맞춤 상태 (사진 및 동영상)
    var imageFitMode by remember { mutableStateOf(ImageFitMode.FIT) }
    var videoFitMode by remember { mutableStateOf(VideoFitMode.FIT) }

    // 화면 맞춤 변경 시 중앙 HUD 알림 배지 상태
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudIcon by remember { mutableStateOf<ImageVector?>(null) }

    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(1200)
            hudText = null
            hudIcon = null
        }
    }

    // 슬라이드쇼 상태
    val prefInterval by vm.slideshowIntervalSeconds.collectAsStateWithLifecycle()
    var isSlideshowActive by remember { mutableStateOf(false) }
    var slideshowInterval by remember(prefInterval) { mutableIntStateOf(prefInterval) }
    var slideshowRepeat by remember { mutableStateOf(true) }
    var showSlideshowDialog by remember { mutableStateOf(false) }

    // 다이얼로그 상태
    var showExifDialog by remember { mutableStateOf(false) }
    var exifDetails by remember { mutableStateOf<MediaDetails?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showGifExtractDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    // 페이지 전환 및 화면 맞춤 모드 변경 시 줌 및 회전 초기화
    LaunchedEffect(pagerState.currentPage, imageFitMode) {
        currentScale = 1f
        animatedRotation.snapTo(0f)
    }

    // 슬라이드쇼 타이머 동작
    LaunchedEffect(isSlideshowActive, pagerState.currentPage, slideshowInterval, slideshowRepeat, resumed) {
        if (isSlideshowActive && resumed && items.isNotEmpty()) {
            delay(slideshowInterval * 1000L)
            if (pagerState.currentPage < items.size - 1) {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            } else if (slideshowRepeat) {
                pagerState.animateScrollToPage(0)
            } else {
                isSlideshowActive = false
                vm.showMessage(context.getString(R.string.viewer_slideshow_finished))
            }
        }
    }

    // 뒤로가기 핸들러 (슬라이드쇼 중이면 슬라이드쇼 종료 우선)
    BackHandler {
        if (isSlideshowActive) {
            isSlideshowActive = false
        } else {
            vm.clearViewerItems()
            onBack()
        }
    }

    val isFavorite = currentItem.fullPath.isNotBlank() && currentItem.fullPath in favorites
    val dateText = remember(currentItem.dateTaken) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(currentItem.dateTaken))
    }

    // 중요: 줌 상태(scale > 1.05f)이거나 슬라이드쇼 중일 때만 페이징 스크롤 비활성화 (CROP/ORIGINAL 모드에서도 좌우 스와이프로 사진 이동 지원)
    // 영상에서는 좌우 스와이프가 재생 위치 탐색이므로 페이저 스와이프를 끈다 (이전/다음은 플레이어 버튼으로)
    val canUserScroll = currentScale <= 1.05f && !isSlideshowActive && !currentItem.isVideo

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 메인 수평 페이저
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = canUserScroll,
            beyondBoundsPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageItem = items[page]
            val isCurrentPage = (page == pagerState.settledPage && !pagerState.isScrollInProgress)

            if (pageItem.isVideo) {
                // 비디오 플레이어: 현재 페이지일 때만 오디오/비디오 재생
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    VideoPlayer(
                        uri = pageItem.uri,
                        isCurrentPage = isCurrentPage,
                        isBarsVisible = isBarsVisible,
                        onToggleBars = { isBarsVisible = !isBarsVisible },
                        fitMode = videoFitMode,
                        onFitModeChange = { newMode ->
                            videoFitMode = newMode
                            hudText = context.getString(newMode.titleRes)
                            hudIcon = newMode.icon
                        },
                        onScaleChange = { newScale ->
                            if (isCurrentPage) {
                                currentScale = newScale
                            }
                        },
                        onPrevious = if (page > 0) {
                            { coroutineScope.launch { pagerState.animateScrollToPage(page - 1) } }
                        } else null,
                        onNext = if (page < items.size - 1) {
                            { coroutineScope.launch { pagerState.animateScrollToPage(page + 1) } }
                        } else null,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                // 이미지 뷰어 (줌/팬/더블탭/두손가락 90도 자석 스냅 회전/화면맞춤 지원)
                ZoomableImageView(
                    item = pageItem,
                    isCurrentPage = isCurrentPage,
                    rotationDegrees = if (isCurrentPage) animatedRotation.value else 0f,
                    fitMode = imageFitMode,
                    onTap = {
                        isBarsVisible = !isBarsVisible
                    },
                    onScaleChange = { newScale ->
                        if (isCurrentPage) {
                            currentScale = newScale
                        }
                    },
                    onRotateGesture = { delta ->
                        if (isCurrentPage) {
                            coroutineScope.launch {
                                animatedRotation.snapTo(animatedRotation.value + delta)
                            }
                        }
                    },
                    onRotateEnd = {
                        if (isCurrentPage) {
                            coroutineScope.launch {
                                val current = animatedRotation.value
                                val target = kotlin.math.round(current / 90f) * 90f
                                animatedRotation.animateTo(
                                    targetValue = target,
                                    animationSpec = rotationSpec
                                )
                            }
                        }
                    }
                )
            }
        }

        // 슬라이드쇼 작동 중 표시 배지
        if (isSlideshowActive) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 16.dp)
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Slideshow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.viewer_slideshow_playing, slideshowInterval),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { isSlideshowActive = false },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = stringResource(R.string.viewer_stop),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 상단 탑바 (몰입 모드 토글)
        AnimatedVisibility(
            visible = isBarsVisible,
            enter = if (viewerReducedMotion) androidx.compose.animation.EnterTransition.None
                else fadeIn(barInSpec) + slideInVertically(barInSlide) { -barShift },
            exit = if (viewerReducedMotion) androidx.compose.animation.ExitTransition.None
                else fadeOut(barOutSpec) + slideOutVertically(barOutSlide) { -barShift },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = currentItem.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White
                        )
                        Text(
                            text = "${dateText}  (${pagerState.currentPage + 1}/${items.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        vm.clearViewerItems()
                        onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.viewer_back),
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (pickerMode && onPickItem != null) {
                        Button(
                            onClick = { onPickItem(currentItem) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(stringResource(R.string.select), fontWeight = FontWeight.Bold)
                        }
                    }
                    // 화면 맞춤 드롭다운 메뉴 (사진 및 동영상 대응)
                    var showFitMenu by remember { mutableStateOf(false) }
                    Box {
                        val currentIcon = if (currentItem.isVideo) videoFitMode.icon else imageFitMode.icon
                        IconButton(onClick = { showFitMenu = true }) {
                            Icon(
                                imageVector = currentIcon,
                                contentDescription = stringResource(R.string.viewer_fit_fit),
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showFitMenu,
                            onDismissRequest = { showFitMenu = false }
                        ) {
                            if (currentItem.isVideo) {
                                VideoFitMode.values().forEach { mode ->
                                    val isSelected = mode == videoFitMode
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    stringResource(mode.titleRes),
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (isSelected) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        "✓",
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                mode.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.Unspecified
                                            )
                                        },
                                        onClick = {
                                            videoFitMode = mode
                                            hudText = context.getString(mode.titleRes)
                                            hudIcon = mode.icon
                                            showFitMenu = false
                                        }
                                    )
                                }
                            } else {
                                ImageFitMode.values().forEach { mode ->
                                    val isSelected = mode == imageFitMode
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    stringResource(mode.titleRes),
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (isSelected) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        "✓",
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                mode.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.Unspecified
                                            )
                                        },
                                        onClick = {
                                            imageFitMode = mode
                                            hudText = context.getString(mode.titleRes)
                                            hudIcon = mode.icon
                                            showFitMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Exif 상세정보 아이콘
                    IconButton(onClick = {
                        coroutineScope.launch {
                            exifDetails = ExifHelper.loadDetails(context, currentItem)
                            showExifDialog = true
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = stringResource(R.string.info_title),
                            tint = Color.White
                        )
                    }

                    // 더보기 메뉴
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.viewer_more),
                            tint = Color.White
                        )
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.viewer_menu_fit)) },
                            leadingIcon = {
                                Icon(Icons.Filled.FitScreen, contentDescription = null)
                            },
                            onClick = {
                                showMoreMenu = false
                                showFitMenu = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (isSlideshowActive) stringResource(R.string.viewer_slideshow_stop) else stringResource(R.string.viewer_slideshow_start))
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isSlideshowActive) Icons.Default.Pause else Icons.Default.Slideshow,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                if (isSlideshowActive) {
                                    isSlideshowActive = false
                                } else {
                                    showSlideshowDialog = true
                                }
                            }
                        )
                        if (!currentItem.isVideo) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_set_app_background)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Wallpaper, contentDescription = null)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    vm.appearance.setAppBackground(currentItem.uri.toString())
                                    vm.showMessage(context.getString(R.string.viewer_app_background_set))
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.viewer_menu_make_gif)) },
                                leadingIcon = {
                                    Icon(Icons.Default.Animation, contentDescription = null)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showGifExtractDialog = true
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.viewer_menu_set_folder_cover)) },
                            leadingIcon = {
                                Icon(Icons.Default.Wallpaper, contentDescription = null)
                            },
                            onClick = {
                                showMoreMenu = false
                                val parentDir = if (currentItem.fullPath.isNotBlank()) {
                                    java.io.File(currentItem.fullPath).parentFile
                                } else null
                                val targetFolderPath = parentDir?.absolutePath ?: currentItem.bucketName
                                vm.setCustomFolderCover(targetFolderPath, currentItem.uri.toString())
                                val folderName = parentDir?.name ?: currentItem.bucketName
                                vm.showMessage(context.getString(R.string.viewer_folder_cover_set, folderName))
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.6f)
                ),
                modifier = Modifier.statusBarsPadding()
            )
        }

        // 하단 액션바 (몰입 모드 토글)
        AnimatedVisibility(
            visible = isBarsVisible,
            enter = if (viewerReducedMotion) androidx.compose.animation.EnterTransition.None
                else fadeIn(barInSpec) + slideInVertically(barInSlide) { barShift },
            exit = if (viewerReducedMotion) androidx.compose.animation.ExitTransition.None
                else fadeOut(barOutSpec) + slideOutVertically(barOutSlide) { barShift },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .navigationBarsPadding()
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. 즐겨찾기 토글
                    IconButton(onClick = {
                        if (currentItem.fullPath.isNotBlank()) {
                            vm.toggleFavorite(currentItem)
                        } else {
                            vm.showMessage(context.getString(R.string.viewer_favorite_external))
                        }
                    }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = stringResource(R.string.viewer_favorite),
                            tint = if (isFavorite) Color(0xFFFF4081) else Color.White
                        )
                    }

                    // 2. 90도 회전
                    IconButton(onClick = {
                        coroutineScope.launch {
                            val target = animatedRotation.targetValue + 90f  // 회전 중 다시 눌러도 90° 단위로 멈춤
                            animatedRotation.animateTo(
                                targetValue = target,
                                animationSpec = rotationSpec
                            )
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.RotateRight,
                            contentDescription = stringResource(R.string.viewer_rotate_90),
                            tint = Color.White
                        )
                    }


                    // 3. 공유
                    IconButton(onClick = {
                        try {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = currentItem.mimeType.ifBlank {
                                    if (currentItem.isVideo) "video/*" else "image/*"
                                }
                                putExtra(Intent.EXTRA_STREAM, ExternalMediaHelper.shareableUri(context, currentItem))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share)))
                        } catch (e: Exception) {
                            vm.showMessage(context.getString(R.string.viewer_share_failed, e.message))
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.share),
                            tint = Color.White
                        )
                    }

                    // 4. 편집 (외부 편집기 호출)
                    IconButton(onClick = {
                        try {
                            val editIntent = Intent(Intent.ACTION_EDIT).apply {
                                setDataAndType(ExternalMediaHelper.shareableUri(context, currentItem), currentItem.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(editIntent, context.getString(R.string.viewer_edit_chooser)))
                        } catch (e: Exception) {
                            vm.showMessage(context.getString(R.string.viewer_edit_no_app))
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.viewer_edit),
                            tint = Color.White
                        )
                    }

                    // 5. 삭제
                    IconButton(onClick = {
                        showDeleteConfirmDialog = true
                    }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete),
                            tint = Color.White
                        )
                    }

                    // 6. 배경화면 설정 (이미지인 경우) / GIF 움짤 추출 (동영상인 경우)
                    if (!currentItem.isVideo) {
                        IconButton(onClick = {
                            showWallpaperDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Default.Wallpaper,
                                contentDescription = stringResource(R.string.viewer_set_wallpaper),
                                tint = Color.White
                            )
                        }
                    } else {
                        IconButton(onClick = {
                            showGifExtractDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Default.Animation,
                                contentDescription = stringResource(R.string.viewer_gif_extract),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // 화면 맞춤 모드 변경 시 중앙 HUD 알림 배지
        AnimatedVisibility(
            visible = hudText != null,
            enter = if (viewerReducedMotion) androidx.compose.animation.EnterTransition.None
                else fadeIn(androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.EaseOutQuint)) +
                    scaleIn(androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.EaseOutQuint), initialScale = 0.85f),
            exit = if (viewerReducedMotion) androidx.compose.animation.ExitTransition.None
                else fadeOut(androidx.compose.animation.core.tween(120, easing = androidx.compose.animation.core.EaseIn)) +
                    scaleOut(androidx.compose.animation.core.tween(120, easing = androidx.compose.animation.core.EaseIn), targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hudIcon != null) {
                        Icon(
                            imageVector = hudIcon!!,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = hudText ?: "",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // Exif 다이얼로그
    if (showExifDialog && exifDetails != null) {
        ExifDialog(
            details = exifDetails!!,
            onDismissRequest = { showExifDialog = false }
        )
    }

    // 슬라이드쇼 설정 다이얼로그
    if (showSlideshowDialog) {
        SlideshowDialog(
            initialIntervalSeconds = slideshowInterval,
            initialRepeat = slideshowRepeat,
            onDismissRequest = { showSlideshowDialog = false },
            onStartSlideshow = { interval, repeat ->
                slideshowInterval = interval
                slideshowRepeat = repeat
                isSlideshowActive = true
                isBarsVisible = false
                showSlideshowDialog = false
            }
        )
    }

    // 모던 바탕화면 미리보기 및 설정 다이얼로그
    if (showWallpaperDialog) {
        WallpaperPreviewDialog(
            imageUri = currentItem.uri,
            onSetAppBackground = { uri, scale, ox, oy ->
                vm.appearance.setAppBackground(uri.toString(), scale = scale, offsetX = ox, offsetY = oy)
            },
            onDismiss = { showWallpaperDialog = false }
        )
    }

    // 동영상 GIF 움짤 추출 다이얼로그
    if (showGifExtractDialog && currentItem.isVideo) {
        GifExtractDialog(
            videoUri = currentItem.uri,
            onDismissRequest = { showGifExtractDialog = false },
            onGifCreated = {
                vm.load()
            }
        )
    }

    // 삭제 확인 다이얼로그 (휴지통 ON: 휴지통 이동 안내, OFF: 영구 삭제 확인)
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Text(
                    text = if (trashEnabled) stringResource(R.string.viewer_delete_title_trash) else stringResource(R.string.viewer_delete_title_permanent),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (trashEnabled) {
                        stringResource(R.string.viewer_delete_message_trash, currentItem.displayName, vm.effectiveTrashRetentionDays(trashRetentionDays))
                    } else {
                        stringResource(R.string.viewer_delete_message_permanent, currentItem.displayName)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        if (currentItem.id > 0) {
                            vm.deleteSingle(currentItem.id)
                            vm.showMessage(context.getString(if (trashEnabled) R.string.viewer_moved_to_trash else R.string.viewer_deleted_permanently))
                            if (items.size <= 1) {
                                onBack()
                            }
                        } else {
                            vm.showMessage(context.getString(R.string.viewer_delete_external))
                        }
                    }
                ) {
                    Text(
                        text = if (trashEnabled) stringResource(R.string.viewer_delete_title_trash) else stringResource(R.string.viewer_delete_permanent),
                        color = if (trashEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private enum class GestureIntent {
    UNDECIDED,
    ZOOM,
    ROTATE
}

// 줌, 팬, 더블탭, 두 손가락 회전 및 화면 맞춤 지원 이미지 뷰어 컴포저블
@Composable
private fun ZoomableImageView(
    item: MediaItem,
    isCurrentPage: Boolean,
    rotationDegrees: Float,
    fitMode: ImageFitMode = ImageFitMode.FIT,
    onTap: () -> Unit,
    onScaleChange: (Float) -> Unit,
    onRotateGesture: (Float) -> Unit,
    onRotateEnd: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val mayAnimate = isCurrentPage && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val reducedMotion = com.np.gallery.ui.components.LocalReducedMotion.current
    var drawable by remember(item.uri) { mutableStateOf<android.graphics.drawable.Animatable?>(null) }
    var decodeFailed by remember(item.uri) { mutableStateOf(false) }
    var retry by remember(item.uri) { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(drawable, mayAnimate) {
        if (mayAnimate) drawable?.start() else drawable?.stop()
        onDispose { drawable?.stop() }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoomScope = rememberCoroutineScope()
    var zoomJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // 페이지 전환 또는 화면 맞춤 모드 변경 시 상태 초기화
    LaunchedEffect(isCurrentPage, fitMode) {
        zoomJob?.cancel()
        scale = 1f
        offset = Offset.Zero
        onScaleChange(1f)
    }

    val isZoomed = scale > 1.05f
    val canPan = isZoomed

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isCurrentPage, fitMode) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        // 탭한 지점을 기준으로 280ms 감속하며 확대/복귀
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val s0 = scale
                        val o0 = offset
                        val zoomIn = s0 <= 1.05f
                        val s1 = if (zoomIn) 2.5f else 1f
                        val o1 = if (zoomIn) (center - tap) * (s1 - 1f) else Offset.Zero
                        zoomJob?.cancel()
                        if (reducedMotion) {
                            scale = s1; offset = o1; onScaleChange(s1)
                        } else zoomJob = zoomScope.launch {
                            androidx.compose.animation.core.animate(
                                0f, 1f,
                                animationSpec = androidx.compose.animation.core.tween(280, easing = androidx.compose.animation.core.EaseOutQuint)
                            ) { t, _ ->
                                scale = s0 + (s1 - s0) * t
                                offset = o0 + (o1 - o0) * t
                                onScaleChange(scale)
                            }
                        }
                    }
                )
            }
            .pointerInput(isCurrentPage, fitMode) {
                awaitEachGesture {
                    var gestureIntent = GestureIntent.UNDECIDED
                    var accumulatedZoom = 1f
                    var accumulatedRotation = 0f
                    var hasRotated = false

                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val isMultiTouch = event.changes.size > 1
                        // 더블탭 확대 애니메이션 중 손가락이 들어오면 애니메이션을 멈추고 손을 따른다
                        if (isMultiTouch || canPan) zoomJob?.cancel()

                        if (isMultiTouch || canPan) {
                            val canceled = event.changes.any { it.isConsumed }
                            if (!canceled) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val rotChange = event.calculateRotation()

                                if (isMultiTouch) {
                                    // 1. 초기 두 손가락 제스처 의도 결정 (줌 vs 회전 격리)
                                    if (gestureIntent == GestureIntent.UNDECIDED) {
                                        accumulatedZoom *= zoomChange
                                        accumulatedRotation += rotChange

                                        val zoomDiff = kotlin.math.abs(accumulatedZoom - 1f)
                                        val rotDiff = kotlin.math.abs(accumulatedRotation)

                                        // 줌 배율이 6% 이상 변하고 각도 변화가 8도 미만이면 -> ZOOM 모드로 잠금
                                        if (zoomDiff > 0.06f && rotDiff < 8f) {
                                            gestureIntent = GestureIntent.ZOOM
                                        } else if (rotDiff > 12f) {
                                            // 누적 회전각이 12도 이상 비틀어지면 -> ROTATE 모드로 잠금
                                            gestureIntent = GestureIntent.ROTATE
                                        }
                                    }

                                    // 2. 모드별 완전 격리 처리
                                    when (gestureIntent) {
                                        GestureIntent.ZOOM -> {
                                            // [확대 모드]: 회전 절대 차단! 오직 줌/팬만 수행 (회전 흔들림 완전 방지)
                                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                                scale = newScale
                                                if (newScale > 1.05f) {
                                                    // 핀치 줌 중 손가락 중심점 요동 감쇠(0.6f) 및 뷰포트 바운드 클램핑
                                                    val rawOffset = offset + panChange * 0.6f
                                                    val maxOffsetX = (size.width * (newScale - 1f)) / 2f
                                                    val maxOffsetY = (size.height * (newScale - 1f)) / 2f
                                                    offset = Offset(
                                                        x = rawOffset.x.coerceIn(-maxOffsetX, maxOffsetX),
                                                        y = rawOffset.y.coerceIn(-maxOffsetY, maxOffsetY)
                                                    )
                                                } else {
                                                    offset = Offset.Zero
                                                }
                                                onScaleChange(newScale)
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                        GestureIntent.ROTATE -> {
                                            // [회전 모드]: 배율 변화 절대 차단! 오직 두 손가락 회전 각도만 추종
                                            if (kotlin.math.abs(rotChange) > 0.1f) {
                                                hasRotated = true
                                                onRotateGesture(rotChange)
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                        GestureIntent.UNDECIDED -> {
                                            // 아직 의도가 명확하지 않은 미세 터치 구간: 이벤트 소비하여 의도치 않은 드래그 방지
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } else if (canPan) {
                                    // 한 손가락 드래그 (이미지가 확대되어 있을 때만 자유 이동)
                                    if (panChange != Offset.Zero) {
                                        val rawOffset = offset + panChange
                                        val maxOffsetX = (size.width * (scale - 1f)) / 2f
                                        val maxOffsetY = (size.height * (scale - 1f)) / 2f
                                        offset = Offset(
                                            x = rawOffset.x.coerceIn(-maxOffsetX, maxOffsetX),
                                            y = rawOffset.y.coerceIn(-maxOffsetY, maxOffsetY)
                                        )
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (hasRotated) {
                        onRotateEnd()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val context = LocalContext.current
        val isAnimated = com.np.gallery.ui.components.rememberIsAnimated(
            uri = item.uri,
            mimeType = item.mimeType,
            displayName = item.displayName,
            fullPath = item.fullPath
        )
        val imageRequest = remember(item.uri, isAnimated, retry, reducedMotion) {
            ImageRequest.Builder(context)
                .data(item.uri)
                .apply {
                    if (isAnimated) {
                        repeatCount(-1)
                    }
                }
                .crossfade(if (reducedMotion) 0 else 180)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = item.displayName,
            onSuccess = { state ->
                decodeFailed = false
                drawable = state.result.drawable as? android.graphics.drawable.Animatable
                if (!mayAnimate) drawable?.stop()
            },
            onError = { decodeFailed = true },
            contentScale = fitMode.contentScale,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                    rotationZ = rotationDegrees
                )
        )

        if (decodeFailed) {
            Column(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.85f)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.viewer_decode_failed), color = Color.White)
                Button(onClick = { decodeFailed = false; retry++ }) { Text(stringResource(R.string.viewer_retry)) }
            }
        }

        // 이미지 확대 상태 표시 및 탭하여 리셋 칩
        if (scale > 1.05f) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 70.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable {
                            scale = 1f
                            offset = Offset.Zero
                            onScaleChange(1f)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "🔍 " + stringResource(R.string.viewer_zoom_reset_hint, ((scale * 10).toInt() / 10f).toString()),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }
    }
}


