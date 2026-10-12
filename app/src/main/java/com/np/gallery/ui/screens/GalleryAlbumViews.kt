package com.np.gallery.ui.screens

import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.model.formatMediaCounts
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
import com.np.gallery.ui.components.bounceCombinedClickable
import java.util.Locale

// 앱 배경 이미지 위에 바로 그려지는 글자용 받침의 불투명도 (배경 사진과 대비 확보)
internal const val READABLE_SURFACE_ALPHA = 0.92f

// 사용자가 앱 배경 이미지를 지정했는지 (지정했을 때만 글자 받침을 깐다)
@Composable
internal fun rememberHasAppBackground(vm: GalleryViewModel): Boolean {
    val appBackgroundUri by vm.appearance.appBackgroundUri.collectAsStateWithLifecycle()
    return appBackgroundUri != null && !com.np.gallery.ui.components.LocalOpaqueSurfaces.current
}

// 배경 이미지 위 글자·헤더용 불투명 둥근 받침. enabled=false(배경 이미지 없음)면 아무것도 바꾸지 않는다.
@Composable
internal fun Modifier.readableOverBackground(enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        this
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = READABLE_SURFACE_ALPHA),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    }

// 폴더 장수 문구 ("사진 N · 동영상 M"). 언어가 바뀌면 다시 만든다.
@Composable
internal fun rememberMediaCountText(photoCount: Int, videoCount: Int): String {
    val resources = LocalContext.current.resources
    val configuration = LocalConfiguration.current
    return remember(photoCount, videoCount, configuration) {
        val locale = ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault()
        formatMediaCounts(
            photoCount = photoCount,
            videoCount = videoCount,
            photoLabel = { n, formatted -> resources.getQuantityString(R.plurals.gallery_count_photos, n, formatted) },
            videoLabel = { n, formatted -> resources.getQuantityString(R.plurals.gallery_count_videos, n, formatted) },
            locale = locale
        )
    }
}

/**
 * 폴더 카드 공용 모양 (앨범 그리드 + 탐색기 하위 폴더 카드).
 * 썸네일이 카드 전체를 채우고, 이름(최대 2줄)과 장수는 아래쪽 검은 그라데이션 스크림 위에 흰 글씨로 올린다.
 * 폴더 카드 투명도(folderCardAlpha)는 예전처럼 카드 바탕과 썸네일에 적용한다.
 */
@Composable
internal fun FolderCoverCard(
    name: String,
    coverUri: Uri?,
    countText: String,
    folderCardAlpha: Float,
    isHidden: Boolean,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholderTint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val cardCorner = if (compact) 10.dp else 16.dp
    val shape = RoundedCornerShape(cardCorner)
    androidx.compose.material3.Card(
        border = androidx.compose.foundation.BorderStroke(
            if (isSelected) 2.5.dp else 1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clip(shape)
            .bounceCombinedClickable(
                scaleDown = 0.92f,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f * folderCardAlpha)
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (coverUri != null) {
                val context = LocalContext.current
                val isCoverAnimated = com.np.gallery.ui.components.rememberIsAnimated(coverUri)
                val coverRequest = remember(coverUri, isCoverAnimated) {
                    ImageRequest.Builder(context)
                        .data(coverUri)
                        .apply {
                            if (isCoverAnimated) {
                                repeatCount(-1)
                            } else {
                                setParameter("is_thumbnail", true)
                            }
                        }
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = coverRequest,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(alpha = folderCardAlpha)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                        .graphicsLayer(alpha = folderCardAlpha),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(if (compact) 32.dp else 44.dp),
                        tint = placeholderTint
                    )
                }
            }

            // 하단 스크림 + 이름/장수 (사진 위에서 읽히도록 투명 -> 검정 72%)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
                    .padding(
                        start = if (compact) 5.dp else 8.dp,
                        end = if (compact) 5.dp else 8.dp,
                        top = if (compact) 12.dp else 20.dp,
                        bottom = if (compact) 4.dp else 7.dp
                    )
            ) {
                Text(
                    text = name,
                    style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge)
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (countText.isNotEmpty()) {
                    Text(
                        text = countText,
                        style = if (compact) MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp) else MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 숨김 폴더 배지
            if (isHidden) {
                Surface(
                    color = Color.Black.copy(alpha = 0.75f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (compact) 3.dp else 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(R.string.gallery_cd_hidden_folder),
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        if (!compact) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.gallery_hidden_badge),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 다중 선택 모드 체크박스 오버레이
            if (inSelectionMode) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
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
                    androidx.compose.animation.AnimatedVisibility(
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
        }
    }
}

// 폴더 그리드 모드 (폴더 카드 투명도는 여기서만 구독)
@Composable
internal fun GalleryAlbumsGrid(
    vm: GalleryViewModel,
    albums: List<com.np.gallery.model.Album>,
    columns: Int,
    selectedFolders: Set<String>,
    inSelection: Boolean,
    pickerMode: Boolean
) {
    val savedCardAlpha by vm.appearance.folderCardAlpha.collectAsStateWithLifecycle()
    val folderCardAlpha = if (com.np.gallery.ui.components.LocalOpaqueSurfaces.current) 1f else savedCardAlpha
    val hasBackground = rememberHasAppBackground(vm)
    AlbumsGridView(
        albums = albums,
        columns = columns,
        folderCardAlpha = folderCardAlpha,
        hasBackground = hasBackground,
        selectedFolders = selectedFolders,
        inSelectionMode = inSelection,
        onZoomColumns = { vm.setColumns(it) },
        onAlbumClick = { album ->
            if (pickerMode) {
                vm.setAlbumFilter(album.key)
            } else if (inSelection) {
                val key = album.folderPath.ifBlank { album.name }
                vm.toggleSelectFolder(key)
            } else {
                vm.setAlbumFilter(album.key)
            }
        },
        onAlbumLongClick = { album ->
            if (!pickerMode) {
                val key = album.folderPath.ifBlank { album.name }
                vm.toggleSelectFolder(key)
            }
        }
    )
}

// 폴더 목록 모드 (폴더 카드 투명도는 여기서만 구독)
@Composable
internal fun GalleryAlbumsList(
    vm: GalleryViewModel,
    albums: List<com.np.gallery.model.Album>,
    selectedFolders: Set<String>,
    inSelection: Boolean,
    pickerMode: Boolean
) {
    val savedCardAlpha by vm.appearance.folderCardAlpha.collectAsStateWithLifecycle()
    val folderCardAlpha = if (com.np.gallery.ui.components.LocalOpaqueSurfaces.current) 1f else savedCardAlpha
    val hasBackground = rememberHasAppBackground(vm)
    AlbumsListView(
        albums = albums,
        folderCardAlpha = folderCardAlpha,
        hasBackground = hasBackground,
        selectedFolders = selectedFolders,
        inSelectionMode = inSelection,
        onAlbumClick = { album ->
            if (pickerMode) {
                vm.setAlbumFilter(album.key)
            } else if (inSelection) {
                val key = album.folderPath.ifBlank { album.name }
                vm.toggleSelectFolder(key)
            } else {
                vm.setAlbumFilter(album.key)
            }
        },
        onAlbumLongClick = { album ->
            if (!pickerMode) {
                val key = album.folderPath.ifBlank { album.name }
                vm.toggleSelectFolder(key)
            }
        }
    )
}

// 폴더 목록이 비었을 때 안내 (배경 이미지가 있으면 받침 위에)
@Composable
private fun AlbumsEmptyState(hasBackground: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            stringResource(R.string.empty_albums),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.readableOverBackground(hasBackground)
        )
    }
}

// 앨범 그리드 뷰 (동적 열 수 및 핀치 줌 지원)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumsGridView(
    albums: List<com.np.gallery.model.Album>,
    columns: Int,
    folderCardAlpha: Float = 0.65f,
    hasBackground: Boolean = false,
    selectedFolders: Set<String> = emptySet(),
    inSelectionMode: Boolean = false,
    onZoomColumns: (Int) -> Unit,
    onAlbumClick: (com.np.gallery.model.Album) -> Unit,
    onAlbumLongClick: (com.np.gallery.model.Album) -> Unit
) {
    var accumulatedZoom by remember { mutableFloatStateOf(1f) }

    if (albums.isEmpty()) {
        AlbumsEmptyState(hasBackground)
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(columns) {
                    detectTransformGestures { _, _, zoom, _ ->
                        accumulatedZoom *= zoom
                        if (accumulatedZoom > 1.35f) {
                            if (columns > 2) onZoomColumns(columns - 1)
                            accumulatedZoom = 1f
                        } else if (accumulatedZoom < 0.75f) {
                            if (columns < 6) onZoomColumns(columns + 1)
                            accumulatedZoom = 1f
                        }
                    }
                }
        ) {
            val gridSpacing = if (columns >= 5) 4.dp else 8.dp

            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp, start = gridSpacing, end = gridSpacing),
                verticalArrangement = Arrangement.spacedBy(gridSpacing),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                modifier = Modifier.fillMaxSize()
            ) {
                items(albums, key = { it.key }) { album ->
                    val isSelected = (album.folderPath.isNotBlank() && album.folderPath in selectedFolders) || album.name in selectedFolders
                    FolderCoverCard(
                        name = album.name,
                        coverUri = album.coverUri,
                        countText = rememberMediaCountText(album.photoCount, album.videoCount),
                        folderCardAlpha = folderCardAlpha,
                        isHidden = album.isHidden,
                        isSelected = isSelected,
                        inSelectionMode = inSelectionMode,
                        compact = columns >= 5,
                        onClick = { onAlbumClick(album) },
                        onLongClick = { onAlbumLongClick(album) }
                    )
                }
            }
        }
    }
}

// 앨범 리스트 뷰 (가로 목록 형태)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumsListView(
    albums: List<com.np.gallery.model.Album>,
    folderCardAlpha: Float = 0.65f,
    hasBackground: Boolean = false,
    selectedFolders: Set<String> = emptySet(),
    inSelectionMode: Boolean = false,
    onAlbumClick: (com.np.gallery.model.Album) -> Unit,
    onAlbumLongClick: (com.np.gallery.model.Album) -> Unit
) {
    if (albums.isEmpty()) {
        AlbumsEmptyState(hasBackground)
    } else {
        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(albums, key = { it.key }) { album ->
                val isSelected = (album.folderPath.isNotBlank() && album.folderPath in selectedFolders) || album.name in selectedFolders
                androidx.compose.material3.Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                            else Modifier
                        )
                        .bounceCombinedClickable(
                            scaleDown = 0.93f,
                            onClick = { onAlbumClick(album) },
                            onLongClick = { onAlbumLongClick(album) }
                        ),
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = folderCardAlpha)
                    )
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 10.dp,
                                    top = 10.dp,
                                    bottom = 10.dp,
                                    end = if (inSelectionMode) 44.dp else 10.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                if (album.coverUri != null) {
                                    val context = LocalContext.current
                                    val isCoverAnimated = com.np.gallery.ui.components.rememberIsAnimated(album.coverUri)
                                    val coverRequest = remember(album.coverUri, isCoverAnimated) {
                                        ImageRequest.Builder(context)
                                            .data(album.coverUri)
                                            .apply {
                                                if (isCoverAnimated) {
                                                    repeatCount(-1)
                                                } else {
                                                    setParameter("is_thumbnail", true)
                                                }
                                            }
                                            .crossfade(true)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = coverRequest,
                                        contentDescription = album.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(alpha = folderCardAlpha)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(alpha = folderCardAlpha),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(36.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (album.isHidden) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.75f),
                                        shape = RoundedCornerShape(bottomStart = 8.dp),
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.VisibilityOff,
                                                contentDescription = stringResource(R.string.gallery_hidden_badge),
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp)
                            ) {
                                AutoResizeText(
                                    text = album.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                if (album.relativePath.isNotBlank()) {
                                    Text(
                                        text = album.relativePath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = rememberMediaCountText(album.photoCount, album.videoCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }

                        if (inSelectionMode) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 12.dp)
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isSelected,
                                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) + fadeIn(),
                                    exit = scaleOut() + fadeOut()
                                ) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = stringResource(R.string.gallery_cd_selected),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                }
                                if (!isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                                            .border(1.5.dp, Color.White, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

