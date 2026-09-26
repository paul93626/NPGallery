package com.np.gallery.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.np.gallery.R
import com.np.gallery.ui.GalleryViewModel
import java.util.Locale

/**
 * 2. 폴더별 (Folders) - 스캔 및 관리 섹션 콘텐츠
 */
@Composable
internal fun FoldersSection(vm: GalleryViewModel) {
    val context = LocalContext.current
    val rescanMessage = stringResource(R.string.settings_folders_rescan_toast)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                vm.load()
                Toast.makeText(context, rescanMessage, Toast.LENGTH_SHORT).show()
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Refresh,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.settings_folders_refresh_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                stringResource(R.string.settings_folders_refresh_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

    Text(
        text = stringResource(R.string.settings_folders_nomedia_title),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        text = stringResource(R.string.settings_folders_nomedia_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/**
 * 3. 보기 (Display) - 표시 및 그룹화 섹션 콘텐츠
 */
@Composable
internal fun DisplaySection(vm: GalleryViewModel) {
    val groupByDate by vm.groupByDate.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.settings_display_group_by_date_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                stringResource(R.string.settings_display_group_by_date_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = groupByDate,
            onCheckedChange = { vm.setGroupByDate(it) }
        )
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

    Text(
        text = stringResource(R.string.settings_display_duration_badge_title),
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    )
    Text(
        text = stringResource(R.string.settings_display_duration_badge_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * 6. 슬라이드 쇼 (Slideshow) 섹션 콘텐츠
 */
@Composable
internal fun SlideshowSection(vm: GalleryViewModel) {
    val slideshowInterval by vm.slideshowIntervalSeconds.collectAsState()
    Text(
        text = stringResource(R.string.settings_slideshow_interval_title),
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    )
    Text(
        text = stringResource(R.string.settings_slideshow_interval_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp)
    )

    listOf(
        2 to stringResource(R.string.settings_slideshow_seconds, 2),
        3 to stringResource(R.string.settings_slideshow_seconds_recommended, 3),
        5 to stringResource(R.string.settings_slideshow_seconds, 5)
    ).forEach { (sec, label) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { vm.setSlideshowIntervalSeconds(sec) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = slideshowInterval == sec,
                onClick = { vm.setSlideshowIntervalSeconds(sec) }
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

/**
 * 6. 캐시 설정 (Cache) 섹션 콘텐츠
 */
@Composable
internal fun CacheSection(
    vm: GalleryViewModel,
    cacheSizeBytes: Long,
    onCacheCleared: (Long) -> Unit
) {
    val context = LocalContext.current
    val cacheClearedMessage = stringResource(R.string.settings_cache_cleared_toast)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.settings_cache_usage_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = formatFileSize(cacheSizeBytes),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            )
            Text(
                stringResource(R.string.settings_cache_usage_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedButton(
            onClick = {
                vm.clearDiskCache {
                    onCacheCleared(vm.getDiskCacheSize())
                    Toast.makeText(context, cacheClearedMessage, Toast.LENGTH_SHORT).show()
                }
            }
        ) {
            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.settings_cache_clear))
        }
    }
}

/**
 * 7. 업데이트 및 앱 정보 (About) 섹션 콘텐츠
 */
@Composable
internal fun AboutSection() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("NP", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                "NP Gallery v1.2.0",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                stringResource(R.string.settings_about_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.settings_about_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 20.sp
    )
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0.0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.1f KB", kb)
        else -> "$bytes B"
    }
}
