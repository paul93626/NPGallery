package com.np.gallery.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.np.gallery.R

// 첫 로딩 동안 폴더 카드 자리를 미리 채우는 스켈레톤 (빈 화면·"항목 없음" 깜빡임 대신)
@Composable
fun SkeletonGrid(columns: Int, modifier: Modifier = Modifier) {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val reduced = LocalReducedMotion.current || !lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val pulse = if (reduced) 1f else {
        val animated by rememberInfiniteTransition(label = "skeleton").animateFloat(
            initialValue = 0.45f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "skeletonAlpha")
        animated
    }
    val tile = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false,
        modifier = modifier.fillMaxSize()
    ) {
        items(columns * 5) {
            Box(
                Modifier
                    .aspectRatio(0.84f)
                    .graphicsLayer { alpha = pulse }
                    .clip(RoundedCornerShape(16.dp))
                    .background(tile)
            )
        }
    }
}

// 전체 / 사진 / 동영상 필터 칩 (ViewModel의 mimeTypeFilter 재사용)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaTypeChips(selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        listOf(
            null to stringResource(R.string.gallery_filter_all),
            "image/*" to stringResource(R.string.photo),
            "video/*" to stringResource(R.string.gallery_filter_videos)
        ).forEach { (mime, label) ->
            FilterChip(
                selected = selected == mime,
                onClick = { onSelect(mime) },
                label = { Text(label) },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (LocalOpaqueSurfaces.current) 1f else 0.55f)
                )
            )
        }
    }
}

class PillTab(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

// 엄지 영역의 플로팅 알약형 보기 전환 바 (선택된 탭만 라벨 표시)
@Composable
fun FloatingPillNav(tabs: List<PillTab>, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (LocalOpaqueSurfaces.current) 1f else 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(5.dp)
        ) {
            tabs.forEach { tab ->
                val fg = if (tab.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (tab.selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable(role = Role.Tab, onClickLabel = tab.label, onClick = tab.onClick)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .animateContentSize()
                ) {
                    Icon(tab.icon, contentDescription = if (tab.selected) null else tab.label, tint = fg, modifier = Modifier.size(20.dp))
                    if (tab.selected) {
                        Text(tab.label, color = fg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

