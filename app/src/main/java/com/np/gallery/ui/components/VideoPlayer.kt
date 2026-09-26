package com.np.gallery.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.np.gallery.R
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * 동영상 화면 맞춤 모드
 */
@OptIn(UnstableApi::class)
enum class VideoFitMode(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val resizeMode: Int,
    val icon: ImageVector
) {
    FIT(R.string.viewer_fit_fit, R.string.viewer_fit_fit_desc, AspectRatioFrameLayout.RESIZE_MODE_FIT, Icons.Filled.FitScreen),
    FIT_WIDTH(R.string.viewer_fit_width, R.string.viewer_fit_width_desc, AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH, Icons.Filled.SwapHoriz),
    FIT_HEIGHT(R.string.viewer_fit_height, R.string.viewer_fit_height_desc, AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT, Icons.Filled.SwapVert),
    CROP(R.string.viewer_fit_crop, R.string.viewer_fit_crop_desc, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, Icons.Filled.CropFree),
    STRETCH(R.string.viewer_fit_stretch, R.string.viewer_fit_stretch_desc, AspectRatioFrameLayout.RESIZE_MODE_FILL, Icons.Filled.AspectRatio)
}

/**
 * 모던 비디오 플레이어 컴포넌트
 * - 1회 탭 시 상하단 바 및 오버레이 컨트롤 토글 (몰입 모드)
 * - 좌측 더블탭 시 10초 뒤로 탐색 + 리플 애니메이션
 * - 우측 더블탭 시 10초 앞으로 탐색 + 리플 애니메이션
 * - 화면 맞춤 (화면 맞춤, 가로 맞춤, 세로 맞춤, 화면 채우기, 화면 늘림)
 * - 핀치 줌 (1.0x ~ 5.0x) 및 자유 이동(Pan), 더블탭 리셋
 * - 배속 조절 (0.5x ~ 2.0x), 반복 재생(Loop), 음소거 토글, 탐색 슬라이더
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    uri: Uri,
    isCurrentPage: Boolean = true,
    isBarsVisible: Boolean = true,
    onToggleBars: () -> Unit = {},
    fitMode: VideoFitMode = VideoFitMode.FIT,
    onFitModeChange: (VideoFitMode) -> Unit = {},
    onScaleChange: (Float) -> Unit = {},
    autoPlay: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(0L) }
    var isUserSeeking by remember { mutableStateOf(false) }
    var seekProgress by remember { mutableFloatStateOf(0f) }

    // 부가 기능 상태: 배속, 반복 재생, 음소거
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var isLooping by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }

    // 비디오 실시간 부드러운 확대(1.0x ~ 5.0x) 및 위치 이동 상태
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // 더블탭 탐색 애니메이션 상태
    var showLeftSeekAnim by remember { mutableStateOf(false) }
    var showRightSeekAnim by remember { mutableStateOf(false) }

    // 페이지 전환 또는 화면 맞춤 변경 시 줌/오프셋 초기화
    LaunchedEffect(isCurrentPage, fitMode) {
        scale = 1f
        offset = Offset.Zero
        onScaleChange(1f)
    }

    LaunchedEffect(showLeftSeekAnim) {
        if (showLeftSeekAnim) {
            delay(600)
            showLeftSeekAnim = false
        }
    }

    LaunchedEffect(showRightSeekAnim) {
        if (showRightSeekAnim) {
            delay(600)
            showRightSeekAnim = false
        }
    }

    // ExoPlayer 리스너 등록
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    totalDuration = exoPlayer.duration.coerceAtLeast(0L)
                }
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    // 미디어 설정 및 현재 활성화된 페이지일 때만 재생 (프리패치 오디오 누출 방지)
    LaunchedEffect(uri, isCurrentPage) {
        if (!isCurrentPage) {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            exoPlayer.seekTo(0)
            scale = 1f
            offset = Offset.Zero
            onScaleChange(1f)
        } else {
            val mediaItem = MediaItem.fromUri(uri)
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = autoPlay
        }
    }

    // 재생 위치 실시간 갱신 루프
    LaunchedEffect(isPlaying, isUserSeeking) {
        while (isPlaying && !isUserSeeking) {
            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            totalDuration = exoPlayer.duration.coerceAtLeast(0L)
            delay(250)
        }
    }

    // 컨트롤 자동 숨김 타이머 (동영상 재생 중이고 컨트롤이 켜져 있을 때 4초 후 자동 숨김)
    LaunchedEffect(isBarsVisible, isPlaying, isUserSeeking) {
        if (isBarsVisible && isPlaying && !isUserSeeking) {
            delay(4000)
            onToggleBars()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isCurrentPage, fitMode) {
                detectTapGestures(
                    onTap = {
                        onToggleBars()
                    },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            // 확대 상태에서는 더블 탭 시 즉시 원래 1.0x 배율로 복귀
                            scale = 1f
                            offset = Offset.Zero
                            onScaleChange(1f)
                        } else {
                            val width = size.width
                            if (tapOffset.x < width * 0.35f) {
                                // 좌측 더블탭: 10초 뒤로 탐색
                                val target = (exoPlayer.currentPosition - 10000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                currentPosition = target
                                showLeftSeekAnim = true
                            } else if (tapOffset.x > width * 0.65f) {
                                // 우측 더블탭: 10초 앞으로 탐색
                                val maxDur = if (totalDuration > 0) totalDuration else exoPlayer.duration
                                val target = (exoPlayer.currentPosition + 10000L).coerceAtMost(maxDur)
                                exoPlayer.seekTo(target)
                                currentPosition = target
                                showRightSeekAnim = true
                            } else {
                                // 중앙 더블탭: 2.5x 확대 토글 (사진 뷰어와 동일)
                                scale = 2.5f
                                offset = Offset.Zero
                                onScaleChange(2.5f)
                            }
                        }
                    }
                )
            }
            .pointerInput(isCurrentPage, fitMode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val isMultiTouch = event.changes.size > 1
                        val isZoomed = scale > 1.05f

                        if (isMultiTouch || isZoomed) {
                            val canceled = event.changes.any { it.isConsumed }
                            if (!canceled) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val changed = zoomChange != 1f || (isZoomed && panChange != Offset.Zero)
                                if (changed) {
                                    val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                    scale = newScale
                                    if (newScale > 1.05f) {
                                        val maxOffsetX = (size.width * (newScale - 1f)) / 2f
                                        val maxOffsetY = (size.height * (newScale - 1f)) / 2f
                                        val rawOffset = offset + panChange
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
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // 1. ExoPlayer 렌더러 (graphicsLayer로 실시간 비디오 핀치 줌 및 자유 이동 적용)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = fitMode.resizeMode
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.resizeMode != fitMode.resizeMode) {
                        view.resizeMode = fitMode.resizeMode
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // 비디오 확대 배율 표시 및 리셋 칩 (상단 중앙)
        AnimatedVisibility(
            visible = scale > 1.05f,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 16.dp)
                .align(Alignment.TopCenter)
        ) {
            Surface(
                onClick = {
                    scale = 1f
                    offset = Offset.Zero
                    onScaleChange(1f)
                },
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.75f),
                contentColor = Color.White,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.ZoomIn,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.viewer_zoom_reset_hint, String.format(Locale.getDefault(), "%.1f", scale)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. 좌측 더블탭 리플 애니메이션 피드백 (10초 뒤로)
        AnimatedVisibility(
            visible = showLeftSeekAnim,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 36.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier.size(80.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.FastRewind,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.viewer_video_seek_seconds),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 3. 우측 더블탭 리플 애니메이션 피드백 (10초 앞으로)
        AnimatedVisibility(
            visible = showRightSeekAnim,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier.size(80.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.viewer_video_seek_seconds),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. 오버레이 컨트롤 UI (화면 탭 시 상하단 바와 완벽 연동)
        AnimatedVisibility(
            visible = isBarsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
            ) {
                // 중앙 컨트롤 (10초 뒤로 / 재생/일시정지 / 10초 앞으로)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // -10초 버튼
                    IconButton(
                        onClick = {
                            val target = (exoPlayer.currentPosition - 10000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            currentPosition = target
                            showLeftSeekAnim = true
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.FastRewind,
                            contentDescription = stringResource(R.string.viewer_video_rewind_10),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    // 중앙 대형 재생/일시정지 버튼
                    IconButton(
                        onClick = {
                            if (isPlaying) {
                                exoPlayer.pause()
                            } else {
                                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                    exoPlayer.seekTo(0)
                                }
                                exoPlayer.play()
                            }
                        },
                        modifier = Modifier
                            .size(72.dp)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) stringResource(R.string.viewer_video_pause) else stringResource(R.string.viewer_video_play),
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    // +10초 버튼
                    IconButton(
                        onClick = {
                            val maxDur = if (totalDuration > 0) totalDuration else exoPlayer.duration
                            val target = (exoPlayer.currentPosition + 10000L).coerceAtMost(maxDur)
                            exoPlayer.seekTo(target)
                            currentPosition = target
                            showRightSeekAnim = true
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.FastForward,
                            contentDescription = stringResource(R.string.viewer_video_forward_10),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // 하단 비디오 플레이어 전용 툴바 및 시크바 (뷰어 하단 바 위쪽에 깔끔하게 배치)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 76.dp) // ViewerBottomBar와 겹치지 않도록 여백 확보
                        .padding(horizontal = 16.dp)
                ) {
                    // 상단 행: 시간 정보 및 부가 제어 (배속, 반복, 음소거)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val displayPos = if (isUserSeeking) {
                            (seekProgress * totalDuration).toLong()
                        } else {
                            currentPosition
                        }

                        // 재생 시간 (01:23 / 04:56)
                        Text(
                            text = "${formatTime(displayPos)} / ${formatTime(totalDuration)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )

                        // 우측 부가 컨트롤 (배속, 반복, 음소거)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. 배속 토글 버튼 (1.0x -> 1.25x -> 1.5x -> 2.0x -> 0.5x)
                            Surface(
                                onClick = {
                                    val nextSpeed = when (playbackSpeed) {
                                        1f -> 1.25f
                                        1.25f -> 1.5f
                                        1.5f -> 2f
                                        2f -> 0.5f
                                        else -> 1f
                                    }
                                    playbackSpeed = nextSpeed
                                    exoPlayer.setPlaybackSpeed(nextSpeed)
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }

                            // 2. 반복 재생 토글
                            IconButton(
                                onClick = {
                                    isLooping = !isLooping
                                    exoPlayer.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLooping) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                    contentDescription = stringResource(R.string.viewer_video_repeat),
                                    tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // 3. 음소거 토글
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    exoPlayer.volume = if (isMuted) 0f else 1f
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                    contentDescription = stringResource(R.string.viewer_video_mute_toggle),
                                    tint = if (isMuted) MaterialTheme.colorScheme.error else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // 4. 화면 맞춤 버튼 (드롭다운 메뉴)
                            var showFitDropdown by remember { mutableStateOf(false) }
                            Box {
                                Surface(
                                    onClick = { showFitDropdown = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.55f),
                                    contentColor = Color.White
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(fitMode.icon, contentDescription = stringResource(R.string.viewer_fit_fit), modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = stringResource(fitMode.titleRes),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showFitDropdown,
                                    onDismissRequest = { showFitDropdown = false }
                                ) {
                                    VideoFitMode.values().forEach { mode ->
                                        val isSelected = mode == fitMode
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
                                                onFitModeChange(mode)
                                                showFitDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val progress = if (totalDuration > 0) {
                        if (isUserSeeking) seekProgress else (currentPosition.toFloat() / totalDuration).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    // 정밀 시크바 (슬라이더)
                    Slider(
                        value = progress,
                        onValueChange = { value ->
                            isUserSeeking = true
                            seekProgress = value
                        },
                        onValueChangeFinished = {
                            val newPos = (seekProgress * totalDuration).toLong()
                            exoPlayer.seekTo(newPos)
                            currentPosition = newPos
                            isUserSeeking = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    )
                }
            }
        }
    }
}

private fun formatTime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val totalSeconds = millis / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}
