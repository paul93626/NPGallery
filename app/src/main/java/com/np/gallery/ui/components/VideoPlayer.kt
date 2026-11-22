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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import kotlin.math.abs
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
    // 영상에서는 좌우 스와이프가 탐색이므로, 이전/다음 파일 이동은 이 버튼으로 한다 (null이면 버튼 숨김)
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    var userWantsPlayback by remember(uri) { mutableStateOf(autoPlay) }

    // 가로 드래그 탐색 상태: 드래그 중 표시할 목표 위치와 시작 위치
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubStartMs by remember { mutableLongStateOf(0L) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    var playbackFailed by remember(uri) { mutableStateOf(false) }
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

    // 연속 탐색 상태 (유튜브식): 방향(-1 뒤로, 1 앞으로, 0 없음)과 누적 ms.
    // 탭할 때마다 seekTick이 바뀌어 숨김 타이머가 처음부터 다시 시작되므로,
    // 연타해도 표시가 깜빡이며 반복되지 않고 한 번 떠 있는 채로 "20초", "30초"로 누적된다.
    var seekSide by remember { mutableIntStateOf(0) }
    var seekAccumMs by remember { mutableLongStateOf(0L) }
    var seekTick by remember { mutableIntStateOf(0) }

    fun seekBy(direction: Int) {
        val maxDur = if (totalDuration > 0) totalDuration else exoPlayer.duration.coerceAtLeast(0L)
        val target = (exoPlayer.currentPosition + direction * 10000L).coerceIn(0L, maxDur)
        exoPlayer.seekTo(target)
        currentPosition = target
        if (seekSide != direction) seekAccumMs = 0L
        seekSide = direction
        seekAccumMs += 10000L
        seekTick++
    }

    // 페이지 전환 또는 화면 맞춤 변경 시 줌/오프셋 초기화
    LaunchedEffect(isCurrentPage, fitMode) {
        scale = 1f
        offset = Offset.Zero
        onScaleChange(1f)
        seekSide = 0
        seekAccumMs = 0L
    }

    LaunchedEffect(seekTick) {
        if (seekTick > 0) {
            delay(700)
            seekSide = 0
            seekAccumMs = 0L
        }
    }

    // ExoPlayer 리스너 등록
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { playbackFailed = true }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
                    userWantsPlayback = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playbackFailed = false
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

    // Preparation is separate from visibility: pause/resume never reloads or seeks.
    LaunchedEffect(uri) {
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
    }
    LaunchedEffect(uri, isCurrentPage, resumed, userWantsPlayback) {
        exoPlayer.playWhenReady = isCurrentPage && resumed && userWantsPlayback
    }
    DisposableEffect(exoPlayer, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) exoPlayer.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 재생 위치 실시간 갱신 루프
    LaunchedEffect(isPlaying, isUserSeeking, isScrubbing) {
        while (isPlaying && !isUserSeeking && !isScrubbing) {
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
                // 탭 위치의 탐색 방향: 좌측 35% = -1, 우측 35% = 1, 중앙 = 0
                fun zoneOf(x: Float): Int = when {
                    x < size.width * 0.35f -> -1
                    x > size.width * 0.65f -> 1
                    else -> 0
                }
                detectTapGestures(
                    onPress = { pressOffset ->
                        // 연속 탐색 중에는 같은 쪽을 누를 때마다 즉시 10초씩 더한다.
                        // (더블탭 대기 없이 한 번 누를 때 한 번)
                        val zone = zoneOf(pressOffset.x)
                        if (seekSide != 0 && zone == seekSide && scale <= 1.05f) {
                            seekBy(zone)
                        }
                    },
                    onTap = { tapOffset ->
                        // 연속 탐색 중 같은 쪽 탭은 onPress에서 이미 처리됨: 컨트롤 토글하지 않음
                        val zone = zoneOf(tapOffset.x)
                        if (seekSide == 0 || zone != seekSide) onToggleBars()
                    },
                    onDoubleTap = { tapOffset ->
                        val zone = zoneOf(tapOffset.x)
                        if (seekSide != 0 && zone == seekSide) {
                            // 연속 탐색 중: 두 번째 탭도 onPress에서 이미 처리됨
                        } else if (scale > 1.05f) {
                            // 확대 상태에서는 더블 탭 시 즉시 원래 1.0x 배율로 복귀
                            scale = 1f
                            offset = Offset.Zero
                            onScaleChange(1f)
                        } else {
                            when (zone) {
                                -1, 1 -> seekBy(zone) // 좌/우 더블탭: 10초 탐색 시작
                                else -> {
                                    // 중앙 더블탭: 2.5x 확대 토글 (사진 뷰어와 동일)
                                    scale = 2.5f
                                    offset = Offset.Zero
                                    onScaleChange(2.5f)
                                }
                            }
                        }
                    }
                )
            }
            .pointerInput(isCurrentPage, fitMode) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    // 0 = 아직 판정 전, 1 = 가로 드래그 탐색 중, -1 = 탐색 아님(세로 드래그/멀티터치)
                    var dragMode = 0
                    var totalDrag = Offset.Zero
                    var lastSoughtMs = -1L
                    do {
                        val event = awaitPointerEvent()
                        val isMultiTouch = event.changes.size > 1
                        val isZoomed = scale > 1.05f
                        if (isMultiTouch && dragMode != 1) dragMode = -1

                        if (!isMultiTouch && !isZoomed && dragMode >= 0) {
                            val change = event.changes.first()
                            totalDrag += change.positionChange()
                            if (dragMode == 0) {
                                val slop = viewConfiguration.touchSlop
                                if (abs(totalDrag.x) > slop && abs(totalDrag.x) > abs(totalDrag.y) * 1.5f) {
                                    dragMode = 1
                                    scrubStartMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    scrubTargetMs = scrubStartMs
                                    isScrubbing = true
                                    // 드래그 중에는 가까운 키프레임으로 빠르게 미리보기
                                    exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                                } else if (abs(totalDrag.y) > slop) {
                                    dragMode = -1
                                }
                            }
                            if (dragMode == 1) {
                                val dur = if (totalDuration > 0) totalDuration else exoPlayer.duration.coerceAtLeast(0L)
                                // 화면 너비 전체를 끌면 영상 길이만큼(최소 10초, 최대 90초) 이동
                                val rangeMs = dur.coerceIn(10_000L, 90_000L).toFloat()
                                val msPerPx = rangeMs / size.width.coerceAtLeast(1)
                                scrubTargetMs = (scrubStartMs + (totalDrag.x * msPerPx).toLong()).coerceIn(0L, dur)
                                currentPosition = scrubTargetMs
                                if (lastSoughtMs < 0 || abs(scrubTargetMs - lastSoughtMs) >= 250L) {
                                    exoPlayer.seekTo(scrubTargetMs)
                                    lastSoughtMs = scrubTargetMs
                                }
                                // 소비해서 탭/더블탭 판정이 취소되게 함
                                event.changes.forEach { it.consume() }
                            }
                        } else if (isMultiTouch || isZoomed) {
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
                    if (dragMode == 1) {
                        // 손을 떼면 정확한 프레임으로 한 번 더 이동
                        exoPlayer.setSeekParameters(SeekParameters.DEFAULT)
                        exoPlayer.seekTo(scrubTargetMs)
                        currentPosition = scrubTargetMs
                        isScrubbing = false
                    }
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

        if (playbackFailed) {
            Column(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.85f)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.viewer_decode_failed), color = Color.White)
                androidx.compose.material3.Button(onClick = {
                    playbackFailed = false
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = isCurrentPage && resumed && userWantsPlayback
                }) { Text(stringResource(R.string.viewer_retry)) }
            }
        }

        // 비디오 확대 배율 표시 및 리셋 칩 (상단 중앙)
        AnimatedVisibility(
            visible = scale > 1.05f,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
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
            visible = seekSide == -1,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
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
                        text = stringResource(R.string.viewer_video_seek_seconds, (seekAccumMs / 1000L).toInt().coerceAtLeast(10)),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 3. 우측 더블탭 리플 애니메이션 피드백 (10초 앞으로)
        AnimatedVisibility(
            visible = seekSide == 1,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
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
                        text = stringResource(R.string.viewer_video_seek_seconds, (seekAccumMs / 1000L).toInt().coerceAtLeast(10)),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 가로 드래그 탐색 중: 목표 위치와 이동량 표시 (화면 중앙)
        if (isScrubbing) {
            val delta = scrubTargetMs - scrubStartMs
            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${formatTime(scrubTargetMs)} / ${formatTime(totalDuration)}",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = (if (delta < 0) "-" else "+") + formatTime(abs(delta)),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        // 4. 오버레이 컨트롤 UI (화면 탭 시 상하단 바와 완벽 연동)
        AnimatedVisibility(
            visible = isBarsVisible && !playbackFailed,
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
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 이전 파일 (영상에서는 스와이프 대신 이 버튼으로 넘김)
                    IconButton(
                        onClick = { onPrevious?.invoke() },
                        enabled = onPrevious != null,
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.viewer_video_previous_file),
                            tint = if (onPrevious != null) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // -10초 버튼
                    IconButton(
                        onClick = { seekBy(-1) },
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
                                userWantsPlayback = false
                                exoPlayer.pause()
                            } else {
                                if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                    exoPlayer.seekTo(0)
                                }
                                userWantsPlayback = true
                                if (isCurrentPage && resumed) exoPlayer.play()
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
                        onClick = { seekBy(1) },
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

                    // 다음 파일
                    IconButton(
                        onClick = { onNext?.invoke() },
                        enabled = onNext != null,
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.viewer_video_next_file),
                            tint = if (onNext != null) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(24.dp)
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

