package com.np.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import java.util.Locale

/** 동영상 배지 모양. 화면마다 기존 모양을 그대로 유지하기 위해 둘 다 둔다. */
enum class VideoBadgeStyle {
    /** 갤러리 타임라인/즐겨찾기: 검은 반투명 알약 + 흰 재생 아이콘 + 02:45 / 1:02:45 형식 */
    DarkPill,

    /** 폴더 탐색기: surface 반투명 칩 + primary 재생 아이콘 + mm:ss 형식 (시간 단위 없음) */
    SurfaceChip
}

/**
 * 미디어 썸네일 그리드 셀 (갤러리 타임라인 · 즐겨찾기 · 폴더 탐색기 공용).
 * 썸네일(애니메이션 이미지는 반복 재생) + 동영상 배지 + 다중 선택 체크 오버레이.
 * 기본값은 갤러리 화면 모양이고, 탐색기는 모서리/테두리/배지/햅틱을 파라미터로 바꿔 기존 모양을 유지한다.
 *
 * @param modifier 카드 수정자 체인의 맨 앞에 붙는다 (aspectRatio 이전).
 * @param hapticOnLongClick true면 롱클릭 시 셀이 직접 햅틱을 낸다. 호출부가 햅틱을 처리하면 false.
 * @param videoBadgeAboveSelection true면 동영상 배지를 선택 오버레이 위에 그린다 (선택 틴트가 배지를 덮지 않음).
 */
@Composable
fun MediaThumbnailCell(
    item: MediaItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 4.dp,
    selectedBorderWidth: Dp = 2.dp,
    elevation: CardElevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    hapticOnLongClick: Boolean = true,
    videoBadgeStyle: VideoBadgeStyle = VideoBadgeStyle.DarkPill,
    videoBadgeAboveSelection: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val longClick: () -> Unit = if (hapticOnLongClick) {
        {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClick()
        }
    } else {
        onLongClick
    }
    Card(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(cornerRadius))
            .then(
                if (isSelected) {
                    Modifier.border(selectedBorderWidth, MaterialTheme.colorScheme.primary, RoundedCornerShape(cornerRadius))
                } else Modifier
            )
            .bounceCombinedClickable(
                scaleDown = 0.92f,
                onClick = onClick,
                onLongClick = longClick
            ),
        shape = RoundedCornerShape(cornerRadius),
        elevation = elevation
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

            if (!videoBadgeAboveSelection) {
                ThumbnailVideoBadge(item, videoBadgeStyle)
            }

            // 다중 선택 모드 체크박스 오버레이
            if (inSelectionMode) {
                ThumbnailSelectionOverlay(isSelected)
            }

            if (videoBadgeAboveSelection) {
                ThumbnailVideoBadge(item, videoBadgeStyle)
            }
        }
    }
}

// 동영상 재생시간 및 비디오 아이콘 배지 (우측 하단)
@Composable
private fun BoxScope.ThumbnailVideoBadge(item: MediaItem, style: VideoBadgeStyle) {
    if (!item.isVideo) return
    when (style) {
        VideoBadgeStyle.DarkPill -> {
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
                        contentDescription = stringResource(R.string.gallery_cd_video),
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
        VideoBadgeStyle.SurfaceChip -> {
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

// 다중 선택 모드: 선택 틴트 + 우상단 체크 표시
@Composable
private fun BoxScope.ThumbnailSelectionOverlay(isSelected: Boolean) {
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
        AnimatedVisibility(
            visible = isSelected,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(),
            exit = scaleOut() + fadeOut()
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.gallery_cd_selected),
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
