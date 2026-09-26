package com.np.gallery.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.model.GifResult
import com.np.gallery.util.gif.VideoToGifConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 동영상에서 원하는 구간을 GIF 움짤로 추출하는 모던 다이얼로그
 */
@Composable
fun GifExtractDialog(
    videoUri: Uri,
    onDismissRequest: () -> Unit,
    onGifCreated: ((Uri) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var videoInfo by remember {
        mutableStateOf(VideoToGifConverter.VideoInfo(0L, 720, 1280, 0))
    }
    var isLoaded by remember { mutableStateOf(false) }

    // 옵션 상태
    var startMs by remember { mutableLongStateOf(0L) }
    var durationSec by remember { mutableIntStateOf(3) } // 1, 2, 3, 5초
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) } // 0.8x, 1.0x, 1.5x, 2.0x
    var targetWidth by remember { mutableIntStateOf(400) } // 320, 400, 480
    var fps by remember { mutableIntStateOf(10) } // 10, 15

    // 미리보기 프레임
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isFetchingPreview by remember { mutableStateOf(false) }

    // 변환 진행 상태 및 Job
    var isConverting by remember { mutableStateOf(false) }
    var convertJob by remember { mutableStateOf<Job?>(null) }
    var currentFrame by remember { mutableIntStateOf(0) }
    var totalFrames by remember { mutableIntStateOf(0) }
    var generatedGifUri by remember { mutableStateOf<Uri?>(null) }

    // 다이얼로그 취소/종료 핸들러
    val handleDismiss = {
        if (isConverting) {
            convertJob?.cancel()
        }
        onDismissRequest()
    }

    // 컴포지션 해제 시 진행 중인 Job 취소 및 Bitmap 리소스 정리
    DisposableEffect(Unit) {
        onDispose {
            convertJob?.cancel()
            previewBitmap?.let {
                if (!it.isRecycled) {
                    it.recycle()
                }
            }
            previewBitmap = null
        }
    }

    // 영상 정보 로드
    LaunchedEffect(videoUri) {
        withContext(Dispatchers.IO) {
            val info = VideoToGifConverter.getVideoInfo(context, videoUri)
            videoInfo = info
            isLoaded = true
        }
    }

    // 시작 시점 변경 시 미리보기 프레임 갱신 (기존 Bitmap 안전하게 recycle)
    LaunchedEffect(startMs, isLoaded) {
        if (isLoaded && !isConverting && generatedGifUri == null) {
            isFetchingPreview = true
            val bmp = VideoToGifConverter.getPreviewFrame(context, videoUri, startMs, targetWidth = 360)
            val oldBmp = previewBitmap
            previewBitmap = bmp
            if (oldBmp != null && oldBmp !== bmp && !oldBmp.isRecycled) {
                oldBmp.recycle()
            }
            isFetchingPreview = false
        }
    }

    val maxStartMs = remember(videoInfo.durationMs, durationSec) {
        maxOf(0L, videoInfo.durationMs - (durationSec * 1000L))
    }

    val canExtract = isLoaded && videoInfo.durationMs > 0L && !isConverting

    fun formatMs(ms: Long): String {
        val totalSec = ms / 1000
        val m = totalSec / 60
        val s = totalSec % 60
        val milli = (ms % 1000) / 100
        return String.format(Locale.getDefault(), "%02d:%02d.%d", m, s, milli)
    }

    Dialog(
        onDismissRequest = handleDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = !isConverting
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // 1. 헤더: 타이틀 & 닫기 버튼
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Animation,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.viewer_gif_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.viewer_gif_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = handleDismiss
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 스크롤 가능한 본문 영역
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 프레임 미리보기 또는 생성된 GIF 미리보기
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (generatedGifUri != null) {
                            // 생성 완료된 GIF 무한 루프 미리보기
                            val gifRequest = remember(generatedGifUri) {
                                ImageRequest.Builder(context)
                                    .data(generatedGifUri)
                                    .repeatCount(-1)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = gifRequest,
                                contentDescription = stringResource(R.string.viewer_gif_generated_cd),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap!!.asImageBitmap(),
                                contentDescription = stringResource(R.string.viewer_gif_start_frame_cd),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // 시작 시점 배지 (변환 전)
                        if (generatedGifUri == null && isLoaded && videoInfo.durationMs > 0L) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_gif_range, formatMs(startMs), formatMs(minOf(videoInfo.durationMs, startMs + durationSec * 1000L))),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (generatedGifUri == null) {
                        // 2. 시작 시점 슬라이더
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_gif_start_point),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${formatMs(startMs)} / ${formatMs(videoInfo.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Slider(
                                value = if (maxStartMs > 0) startMs.toFloat().coerceIn(0f, maxStartMs.toFloat()) else 0f,
                                onValueChange = { startMs = it.toLong() },
                                valueRange = 0f..maxOf(1f, maxStartMs.toFloat()),
                                enabled = !isConverting && maxStartMs > 0,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // 3. 움짤 길이 (1초, 2초, 3초, 5초)
                        Column {
                            Text(
                                text = stringResource(R.string.viewer_gif_length),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(1, 2, 3, 5).forEach { sec ->
                                    val isSelected = durationSec == sec
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            durationSec = sec
                                            if (startMs > maxOf(0L, videoInfo.durationMs - sec * 1000L)) {
                                                startMs = maxOf(0L, videoInfo.durationMs - sec * 1000L)
                                            }
                                        },
                                        label = { Text(stringResource(R.string.viewer_gif_seconds, sec), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                        enabled = !isConverting && isLoaded && videoInfo.durationMs > 0L,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 4. 재생 속도 (0.8x, 1.0x, 1.5x, 2.0x)
                        Column {
                            Text(
                                text = stringResource(R.string.viewer_gif_speed),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(0.8f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                                    val isSelected = speedMultiplier == spd
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { speedMultiplier = spd },
                                        label = {
                                            Text(
                                                if (spd == 1.0f) stringResource(R.string.viewer_gif_speed_normal) else "${spd}x",
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 11.sp
                                            )
                                        },
                                        enabled = !isConverting,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 5. 프레임 속도 & 품질/해상도
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.viewer_gif_fps),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(10, 15).forEach { f ->
                                        FilterChip(
                                            selected = fps == f,
                                            onClick = { fps = f },
                                            label = { Text("${f} FPS", fontSize = 11.sp) },
                                            enabled = !isConverting,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.viewer_gif_resolution),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(360, 480).forEach { w ->
                                        FilterChip(
                                            selected = targetWidth == w,
                                            onClick = { targetWidth = w },
                                            label = { Text("${w}p", fontSize = 11.sp) },
                                            enabled = !isConverting,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // 생성 완료 후 안내 카드
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.viewer_gif_saved_title),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.viewer_gif_saved_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 하단 진행률 또는 버튼 영역
                if (isConverting) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val progress = if (totalFrames > 0) currentFrame.toFloat() / totalFrames.toFloat() else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.viewer_gif_converting, currentFrame, totalFrames, (progress * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                convertJob?.cancel()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.viewer_gif_cancel_conversion))
                        }
                    }
                } else if (generatedGifUri != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/gif"
                                        putExtra(Intent.EXTRA_STREAM, generatedGifUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.viewer_gif_share_chooser)))
                                } catch (e: Exception) {
                                    Toast.makeText(context, context.getString(R.string.viewer_share_failed, e.message), Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.viewer_gif_share))
                        }

                        Button(
                            onClick = handleDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.viewer_gif_done))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = handleDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.cancel))
                        }

                        Button(
                            onClick = {
                                convertJob = scope.launch {
                                    isConverting = true
                                    currentFrame = 0
                                    totalFrames = 0
                                    try {
                                        val options = VideoToGifConverter.GifOptions(
                                            startMs = startMs,
                                            durationMs = durationSec * 1000L,
                                            fps = fps,
                                            speed = speedMultiplier,
                                            targetWidth = targetWidth
                                        )

                                        val result = VideoToGifConverter.convert(
                                            context = context,
                                            videoUri = videoUri,
                                            options = options,
                                            onProgress = { cur, tot ->
                                                currentFrame = cur
                                                totalFrames = tot
                                            }
                                        )

                                        when (result) {
                                            is GifResult.Success -> {
                                                // GIF 생성 완료 시 불필요해진 미리보기 비트맵 정리
                                                previewBitmap?.let {
                                                    if (!it.isRecycled) {
                                                        it.recycle()
                                                    }
                                                }
                                                previewBitmap = null

                                                generatedGifUri = result.uri
                                                Toast.makeText(context, context.getString(R.string.viewer_gif_saved_toast), Toast.LENGTH_SHORT).show()
                                                onGifCreated?.invoke(result.uri)
                                            }
                                            is GifResult.Failure -> {
                                                Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                                            }
                                            is GifResult.Cancelled -> {
                                                Toast.makeText(context, context.getString(R.string.viewer_gif_cancelled), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } finally {
                                        isConverting = false
                                        convertJob = null
                                    }
                                }
                            },
                            enabled = canExtract,
                            modifier = Modifier
                                .weight(1.5f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.viewer_gif_extract))
                        }
                    }
                }
            }
        }
    }
}
