package com.np.gallery.ui.screens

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.np.gallery.R
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
import com.np.gallery.ui.components.bounceCombinedClickable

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
    val folderCardAlpha by vm.folderCardAlpha.collectAsState()
    AlbumsGridView(
        albums = albums,
        columns = columns,
        folderCardAlpha = folderCardAlpha,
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
    val folderCardAlpha by vm.folderCardAlpha.collectAsState()
    AlbumsListView(
        albums = albums,
        folderCardAlpha = folderCardAlpha,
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

// 앨범 그리드 뷰 (동적 열 수 및 핀치 줌 지원)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumsGridView(
    albums: List<com.np.gallery.model.Album>,
    columns: Int,
    folderCardAlpha: Float = 0.65f,
    selectedFolders: Set<String> = emptySet(),
    inSelectionMode: Boolean = false,
    onZoomColumns: (Int) -> Unit,
    onAlbumClick: (com.np.gallery.model.Album) -> Unit,
    onAlbumLongClick: (com.np.gallery.model.Album) -> Unit
) {
    var accumulatedZoom by remember { mutableFloatStateOf(1f) }

    if (albums.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.empty_albums), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
            val cardCorner = if (columns >= 5) 10.dp else 16.dp
            val inset = if (columns >= 5) 3.dp else 5.dp

            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                contentPadding = PaddingValues(bottom = 80.dp, top = 8.dp, start = gridSpacing, end = gridSpacing),
                verticalArrangement = Arrangement.spacedBy(gridSpacing),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                modifier = Modifier.fillMaxSize()
            ) {
            items(albums, key = { it.key }) { album ->
                val isSelected = (album.folderPath.isNotBlank() && album.folderPath in selectedFolders) || album.name in selectedFolders
                // 글래스 카드: 반투명 카드 + 안쪽 썸네일 + 우상단 개수 배지 (탐색기 FolderCard와 같은 스타일)
                androidx.compose.material3.Card(
                    border = androidx.compose.foundation.BorderStroke(
                        if (isSelected) 2.5.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardCorner))
                        .bounceCombinedClickable(
                            scaleDown = 0.92f,
                            onClick = { onAlbumClick(album) },
                            onLongClick = { onAlbumLongClick(album) }
                        ),
                    shape = RoundedCornerShape(cardCorner),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f * folderCardAlpha)
                    )
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(inset)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(cardCorner - inset))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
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
                                            modifier = Modifier.size(if (columns >= 5) 32.dp else 48.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // 숨김 폴더 배지 표시
                                if (album.isHidden) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.75f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(if (columns >= 5) 3.dp else 6.dp)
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
                                            if (columns < 5) {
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

                                // 개수 배지 (선택 모드에서는 체크 표시가 이 자리를 씀)
                                if (!inSelectionMode) {
                                    Text(
                                        text = "%,d".format(album.count),
                                        style = if (columns >= 5) MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp) else MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(if (columns >= 5) 3.dp else 6.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                            .padding(horizontal = if (columns >= 5) 4.dp else 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            AutoResizeText(
                                text = album.name,
                                style = (if (columns >= 5) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge).copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(
                                    start = 4.dp,
                                    end = 4.dp,
                                    top = if (columns >= 5) 3.dp else 5.dp,
                                    bottom = 1.dp
                                )
                            )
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
    selectedFolders: Set<String> = emptySet(),
    inSelectionMode: Boolean = false,
    onAlbumClick: (com.np.gallery.model.Album) -> Unit,
    onAlbumLongClick: (com.np.gallery.model.Album) -> Unit
) {
    if (albums.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.empty_albums), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.gallery_item_count_long, album.count),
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
