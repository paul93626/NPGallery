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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.np.gallery.ui.GalleryViewModel
import java.util.Locale

/**
 * 2. 폴더별 (Folders) - 스캔 및 관리 섹션 콘텐츠
 */
@Composable
internal fun FoldersSection(vm: GalleryViewModel) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                vm.load()
                Toast.makeText(context, "미디어 라이브러리를 다시 스캔했습니다.", Toast.LENGTH_SHORT).show()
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
                "미디어 라이브러리 전체 새로고침",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                "기기 내 새로 추가되거나 삭제된 사진/동영상을 즉시 동기화합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

    Text(
        text = "폴더 숨김(.nomedia) 관리",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        text = "갤러리 또는 탐색기에서 폴더를 길게 누르면 해당 폴더를 숨기거나 숨김 해제할 수 있습니다. 숨겨진 폴더는 우측 상단 더보기(⋮) 메뉴에서 비밀번호 인증 후 확인할 수 있습니다.",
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
                "날짜별 그룹화",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                "전체 사진 및 앨범 내에서 '오늘', '어제', 월별 헤더로 그룹화합니다.",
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
        text = "동영상 재생 시간 배지",
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    )
    Text(
        text = "동영상 파일 썸네일 우측 하단에 재생 시간(예: 01:25)을 항상 표시합니다.",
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
        text = "사진 전환 간격",
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
    )
    Text(
        text = "미디어 뷰어에서 슬라이드쇼 실행 시 사진이 자동으로 전환되는 시간입니다.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp)
    )

    listOf(
        2 to "2초",
        3 to "3초 (권장 기본값)",
        5 to "5초"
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "디스크 캐시 사용량",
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
                "고속 로딩을 위한 이미지/동영상 썸네일 캐시입니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedButton(
            onClick = {
                vm.clearDiskCache {
                    onCacheCleared(vm.getDiskCacheSize())
                    Toast.makeText(context, "캐시가 깨끗이 비워졌습니다.", Toast.LENGTH_SHORT).show()
                }
            }
        ) {
            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("캐시 비우기")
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
                "QuickPic 철학을 계승한 초경량 오프라인 갤러리",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "• 100% 프라이버시 보호: 인터넷 통신 권한(INTERNET)이 전혀 없는 완전한 오프라인 전용 앱입니다. 사진이나 메타데이터가 외부 서버로 절대 전송되지 않습니다.\n\n" +
                "• 초경량 & 고성능: 64비트 네이티브 렌더링(arm64-v8a)과 메모리 캐싱으로 수천 장의 고용량 사진도 딜레이 없이 쾌적하게 탐색합니다.\n\n" +
                "• 강력한 폴더 트리: 실제 파일시스템 물리 디렉토리 계층 탐색(파일관리자+ 스타일)을 완벽 지원합니다.",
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
