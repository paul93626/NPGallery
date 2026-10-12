package com.np.gallery.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 목록 보기의 미디어 한 줄: 작은 썸네일 + 파일 이름 + 날짜 · 크기 · (동영상) 길이.
 * 썸네일을 만들 수 없는 파일도 이름으로 알아볼 수 있게 하는 것이 목적이라,
 * 썸네일이 안 나오면 종류 아이콘이 그대로 보인다.
 * 그리드 안에서 전체 폭(span)으로 배치해 드래그 선택·날짜 헤더·폴더 카드와 그대로 섞어 쓴다.
 */
@Composable
fun MediaListRow(
    item: MediaItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    hapticOnLongClick: Boolean = true
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val meta = remember(item.id, item.dateTaken, item.size, item.duration) {
        buildList {
            add(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(item.dateTaken)))
            if (item.size > 0) add(Formatter.formatShortFileSize(context, item.size))
        }
    }
    val durationText = if (item.isVideo) {
        if (item.duration > 0) formatDuration(item.duration) else stringResource(R.string.gallery_list_duration_unknown)
    } else null
    val metaText = (meta + listOfNotNull(durationText)).joinToString(" · ")

    Surface(
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.001f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .bounceCombinedClickable(
                scaleDown = 0.98f,
                onClick = onClick,
                onLongClick = {
                    if (hapticOnLongClick) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            if (inSelectionMode) {
                if (isSelected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = stringResource(R.string.gallery_cd_selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .padding(1.dp)
                            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }
            // 썸네일 칸: 종류 아이콘을 깔고 그 위에 썸네일. 썸네일이 실패하면 아이콘이 보인다.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(
                    if (item.isVideo) Icons.Filled.Movie else Icons.Filled.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                AsyncImage(
                    model = rememberThumbnailRequest(item),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 그리드 ↔ 목록 전환 버튼. 지금 목록이면 그리드 아이콘을, 그리드면 목록 아이콘을 보여 준다. */
@Composable
fun GridListToggle(isList: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onToggle, modifier = modifier.size(40.dp)) {
        Icon(
            if (isList) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
            contentDescription = stringResource(if (isList) R.string.gallery_view_as_grid else R.string.gallery_view_as_list),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/** 목록 보기 상태를 화면별로 따로 기억하기 위한 화면 키 */
object MediaListScreen {
    const val TIMELINE = "timeline"
    const val ALBUM = "album"
    const val EXPLORER = "explorer"
    const val FAVORITES = "favorites"
}
