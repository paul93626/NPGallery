package com.np.gallery.ui.components

import android.app.WallpaperManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.np.gallery.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import coil.request.ImageRequest
import coil.request.repeatCount

/**
 * 바탕화면 적용 대상
 */
enum class WallpaperTarget(@StringRes val labelRes: Int, val flag: Int, @StringRes val descriptionRes: Int) {
    LOCK_SCREEN(R.string.viewer_wallpaper_target_lock, WallpaperManager.FLAG_LOCK, R.string.viewer_wallpaper_target_lock_desc),
    HOME_SCREEN(R.string.viewer_wallpaper_target_home, WallpaperManager.FLAG_SYSTEM, R.string.viewer_wallpaper_target_home_desc),
    BOTH(R.string.viewer_wallpaper_target_both, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK, R.string.viewer_wallpaper_target_both_desc),
    GALLERY_APP(R.string.viewer_wallpaper_target_app, -1, R.string.viewer_wallpaper_target_app_desc)
}

/**
 * 모던 Material 3 바탕화면 미리보기 및 설정 다이얼로그
 * - 실제 디바이스 화면 비율의 프레임에서 사진이 크롭되는 모습 미리보기
 * - 두 손가락 핀치 줌(확대/축소) 및 드래그 이동(팬)으로 원하는 구도 맞춤 조절
 * - GIF 애니메이션 배경화면 루프 재생 지원
 * - [잠금 화면] 선택 시: 디지털 시계, 한국어 날짜, 자물쇠 아이콘, 하단 앱 바로가기 오버레이
 * - [홈 화면] 선택 시: 상단 검색 위젯 및 하단 독(Dock) 앱 아이콘 오버레이로 가독성 사전 점검
 * - [갤러리 앱 배경] 선택 시: 앱 내 메인 갤러리 앨범 화면과의 조화 사전 점검 및 즉시 적용
 * - 백그라운드 스레드(Dispatchers.IO)에서 안전하고 매끄럽게 시스템 배경화면 적용
 */
@Composable
fun WallpaperPreviewDialog(
    imageUri: Uri,
    onSetAppBackground: ((imageUri: Uri, scale: Float, offsetX: Float, offsetY: Float) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTarget by remember { mutableStateOf(WallpaperTarget.BOTH) }
    var isApplying by remember { mutableStateOf(false) }

    // 배경 사진 줌 / 팬 조절 상태
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var previewBoxWidthPx by remember { mutableFloatStateOf(1f) }
    var previewBoxHeightPx by remember { mutableFloatStateOf(1f) }

    // 현재 시간 및 날짜 포맷
    val currentTimeStr = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }
    // 날짜 패턴과 요일 표기 로캘을 같은 리소스 세트에서 가져와, 한국어 리소스에서는 기존 출력("M월 d일 EEEE", 한국어 요일)을 그대로 유지
    val datePattern = stringResource(R.string.viewer_wallpaper_date_pattern)
    val dateLocaleTag = stringResource(R.string.viewer_wallpaper_date_locale)
    val currentDateStr = remember(datePattern, dateLocaleTag) {
        SimpleDateFormat(datePattern, Locale.forLanguageTag(dateLocaleTag)).format(Date())
    }

    Dialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isApplying,
            dismissOnClickOutside = !isApplying
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.98f)
                .fillMaxHeight(0.96f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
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
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Wallpaper,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.viewer_wallpaper_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.viewer_wallpaper_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        enabled = !isApplying
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 2. 적용 대상 탭 (잠금화면 / 홈화면 / 둘 다 / 갤러리 앱 배경)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    WallpaperTarget.values().forEach { target ->
                        val isSelected = target == selectedTarget
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTarget = target },
                            label = {
                                Text(
                                    text = stringResource(target.labelRes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            enabled = !isApplying
                        )
                    }
                }

                // 줌 & 팬 가이드 안내 문구 + 리셋 버튼
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.viewer_wallpaper_zoom_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (scale != 1f || offset != Offset.Zero) {
                        Surface(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            },
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(start = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = stringResource(R.string.viewer_reset),
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.viewer_reset),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 3. 디바이스 시뮬레이션 프레임 (대형 화면 미리보기)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .shadow(8.dp, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        previewBoxWidthPx = constraints.maxWidth.toFloat()
                        previewBoxHeightPx = constraints.maxHeight.toFloat()

                        val previewImageRequest = remember(imageUri) {
                            ImageRequest.Builder(context)
                                .data(imageUri)
                                .repeatCount(-1)
                                .crossfade(false)
                                .build()
                        }

                        // 실제 배경 이미지 (Pinch Zoom & Pan Gestures)
                        AsyncImage(
                            model = previewImageRequest,
                            contentDescription = stringResource(R.string.viewer_wallpaper_preview_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(previewBoxWidthPx, previewBoxHeightPx) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                                        scale = newScale
                                        val maxOffsetX = (previewBoxWidthPx * (newScale - 1f)) / 2f
                                        val maxOffsetY = (previewBoxHeightPx * (newScale - 1f)) / 2f
                                        offset = Offset(
                                            x = (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                            y = (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                        )
                                    }
                                }
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }

                    // 줌/위치 조절 시 초기화 버튼 노출
                    if (scale > 1.05f || offset != Offset.Zero) {
                        Surface(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.7f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    Icons.Default.RestartAlt,
                                    contentDescription = stringResource(R.string.viewer_wallpaper_reset_position),
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.viewer_reset),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // 부드러운 상하단 비네팅 그라데이션 (시계/독 아이콘 시인성 확보)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.35f),
                                        Color.Transparent,
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.45f)
                                    )
                                )
                            )
                    )

                    // 상단 상태바 시뮬레이션
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentTimeStr,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }

                    // 모드별 화면 오버레이 전환
                    AnimatedContent(
                        targetState = selectedTarget,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "WallpaperPreviewOverlay",
                        modifier = Modifier.fillMaxSize()
                    ) { target ->
                        when (target) {
                            WallpaperTarget.LOCK_SCREEN, WallpaperTarget.BOTH -> {
                                // [잠금 화면 오버레이]
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // 중앙 상단: 자물쇠 & 대형 시계 & 날짜
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 40.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = currentTimeStr,
                                            style = TextStyle(
                                                fontSize = 44.sp,
                                                fontWeight = FontWeight.Light,
                                                color = Color.White,
                                                letterSpacing = (-1).sp,
                                                shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 2f), 8f)
                                            )
                                        )
                                        Text(
                                            text = currentDateStr,
                                            style = TextStyle(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White.copy(alpha = 0.9f),
                                                shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 4f)
                                            )
                                        )
                                    }

                                    // 하단: 잠금 해제 안내 및 바로가기 서클
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = stringResource(R.string.viewer_wallpaper_swipe_unlock),
                                            color = Color.White.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(bottom = 16.dp)
                                        )

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            LockShortcutCircle(Icons.Default.Call)
                                            LockShortcutCircle(Icons.Default.CameraAlt)
                                        }
                                    }
                                }
                            }
                            WallpaperTarget.HOME_SCREEN -> {
                                // [홈 화면 오버레이]
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // 상단: 검색 바 위젯
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 36.dp)
                                            .align(Alignment.TopCenter),
                                        shape = RoundedCornerShape(20.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.viewer_wallpaper_google_search), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                                        }
                                    }

                                    // 하단: 앱 독(Dock) 4개 아이콘
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            HomeDockIcon(Icons.Default.Call, stringResource(R.string.viewer_wallpaper_dock_phone), Color(0xFF4CAF50))
                                            HomeDockIcon(Icons.Default.Message, stringResource(R.string.viewer_wallpaper_dock_messages), Color(0xFF2196F3))
                                            HomeDockIcon(Icons.Default.Photo, stringResource(R.string.viewer_wallpaper_dock_gallery), Color(0xFFFF9800))
                                            HomeDockIcon(Icons.Default.CameraAlt, stringResource(R.string.viewer_wallpaper_dock_camera), Color(0xFFE91E63))
                                        }
                                    }
                                }
                            }
                            WallpaperTarget.GALLERY_APP -> {
                                // [갤러리 앱 배경 오버레이]
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // 갤러리 앱 탑바 시뮬레이션
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 28.dp)
                                            .align(Alignment.TopCenter),
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.45f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(stringResource(R.string.viewer_wallpaper_dock_gallery), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                                Icon(Icons.Default.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }

                                    // 갤러리 앨범 카드 2x2 시뮬레이션
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .align(Alignment.Center),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            SimulatedAlbumCard(title = "Camera", count = 128, modifier = Modifier.weight(1f))
                                            SimulatedAlbumCard(title = "Download", count = 45, modifier = Modifier.weight(1f))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            SimulatedAlbumCard(title = "Screenshots", count = 312, modifier = Modifier.weight(1f))
                                            SimulatedAlbumCard(title = "Instagram", count = 64, modifier = Modifier.weight(1f))
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.viewer_wallpaper_gallery_sim),
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 4. 하단 버튼 영역
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isApplying
                    ) {
                        Text(stringResource(R.string.cancel))
                    }

                    Button(
                        onClick = {
                            if (selectedTarget == WallpaperTarget.GALLERY_APP) {
                                val normX = if (previewBoxWidthPx > 0f) offset.x / previewBoxWidthPx else 0f
                                val normY = if (previewBoxHeightPx > 0f) offset.y / previewBoxHeightPx else 0f
                                onSetAppBackground?.invoke(imageUri, scale, normX, normY)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.viewer_wallpaper_app_set),
                                    Toast.LENGTH_SHORT
                                ).show()
                                onDismiss()
                                return@Button
                            }

                            isApplying = true
                            scope.launch {
                                val success = withContext(Dispatchers.IO) {
                                    try {
                                        val wm = WallpaperManager.getInstance(context)
                                        context.contentResolver.openInputStream(imageUri)?.use { stream ->
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                                wm.setStream(stream, null, true, selectedTarget.flag)
                                            } else {
                                                wm.setStream(stream)
                                            }
                                        }
                                        true
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                        false
                                    }
                                }

                                isApplying = false
                                if (success) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.viewer_wallpaper_set_for, context.getString(selectedTarget.labelRes)),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                } else {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.viewer_wallpaper_failed),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1.5f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isApplying,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.viewer_wallpaper_applying))
                        } else {
                            Icon(
                                Icons.Default.Wallpaper,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (selectedTarget == WallpaperTarget.GALLERY_APP) stringResource(R.string.viewer_wallpaper_apply_app) else stringResource(R.string.set_as_wallpaper),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockShortcutCircle(icon: ImageVector) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.22f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun HomeDockIcon(icon: ImageVector, label: String, badgeColor: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(44.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = badgeColor.copy(alpha = 0.85f),
            shadowElevation = 4.dp,
            modifier = Modifier.size(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = TextStyle(
                fontSize = 9.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium,
                shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 3f)
            )
        )
    }
}

@Composable
private fun SimulatedAlbumCard(title: String, count: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.55f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = modifier.height(64.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.viewer_wallpaper_album_count, count), color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp)
        }
    }
}
