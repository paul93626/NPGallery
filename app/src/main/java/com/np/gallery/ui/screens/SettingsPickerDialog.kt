package com.np.gallery.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.np.gallery.R
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
import com.np.gallery.ui.components.VerifyPasswordDialog

/**
 * 인앱 사진 선택기용 폴더 데이터 클래스
 */
internal data class PickerFolder(
    val name: String,
    val coverUri: Uri?,
    val count: Int,
    val photos: List<MediaItem>,
    val isHidden: Boolean = false
)

/**
 * 인앱 사진 선택기 다이얼로그 (폴더/앨범별 구분 탐색 및 전체 사진 탐색, 숨김 폴더 접근 지원)
 * - 1단계: 2열 폴더(앨범) 카드 그리드 + 상단 필터 칩: [📁 폴더별], [🔒 숨김 폴더], [🖼️ 전체 사진]
 * - 2단계: 폴더 터치 시 해당 폴더 내부 사진만 3열 그리드로 표시 (상단 가로 스크롤 폴더 필터 칩 지원)
 * - 숨김 모드 잠금 해제: 상단 눈 아이콘(Visibility) 터치 또는 제목 터치 시 비밀번호(지문/PIN) 검증 후 해제
 */
@Composable
internal fun InAppPhotoPickerDialog(
    vm: GalleryViewModel,
    onSelectPhoto: (MediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsState()
    var showHiddenInPicker by remember { mutableStateOf(vm.showHidden.value) }
    var showVerifyPasswordDialog by remember { mutableStateOf(false) }
    var pickerPhotos by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoadingPhotos by remember { mutableStateOf(true) }

    LaunchedEffect(showHiddenInPicker) {
        isLoadingPhotos = true
        pickerPhotos = vm.getPhotosForPicker(showHiddenInPicker)
        isLoadingPhotos = false
    }

    // 앨범(폴더)별 그룹화 (Camera 폴더 우선, 사진 수 내림차순 정렬)
    val folderList = remember(pickerPhotos) {
        pickerPhotos.groupBy { it.bucketName.ifBlank { "기타" } }
            .map { (bucket, list) ->
                val sample = list.firstOrNull()
                val fPath = if (sample != null) vm.getDirectoryPath(sample) else ""
                val isHidden = list.all { it.isHidden } || vm.isFolderHidden(fPath) || list.any { it.isHidden && vm.isFolderHidden(vm.getDirectoryPath(it)) }
                val coverUri = if (isHidden) {
                    list.maxByOrNull { it.dateTaken }?.uri
                } else {
                    list.filter { !it.isHidden && !vm.isFolderHidden(vm.getDirectoryPath(it)) }.maxByOrNull { it.dateTaken }?.uri
                }
                val count = if (isHidden) list.size else list.count { !it.isHidden && !vm.isFolderHidden(vm.getDirectoryPath(it)) }
                PickerFolder(
                    name = bucket,
                    coverUri = coverUri,
                    count = count,
                    photos = if (isHidden) list else list.filter { !it.isHidden && !vm.isFolderHidden(vm.getDirectoryPath(it)) },
                    isHidden = isHidden
                )
            }
            .filter { it.count > 0 && it.coverUri != null }
            .sortedWith(
                compareByDescending<PickerFolder> { it.name.contains("Camera", ignoreCase = true) }
                    .thenByDescending { it.count }
            )
    }

    val regularFolderList = remember(folderList) {
        folderList.filter { !it.isHidden }
    }

    val hiddenFolderList = remember(folderList) {
        folderList.filter { it.isHidden }
    }

    // null = 폴더 목록 모드, "ALL" = 전체 사진 모드, 특정 폴더명 = 해당 폴더 사진 모드
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    // "FOLDERS" = 일반 폴더 목록, "HIDDEN" = 숨김 폴더 목록
    var folderFilterTab by remember { mutableStateOf("FOLDERS") }

    // 뒤로가기 제스처/버튼 처리: 폴더 사진을 보고 있을 때는 폴더 목록으로 복귀
    BackHandler(enabled = selectedFolder != null) {
        selectedFolder = null
    }

    val currentPhotos = remember(selectedFolder, pickerPhotos, folderList) {
        when (selectedFolder) {
            null -> emptyList()
            "ALL" -> pickerPhotos
            else -> folderList.find { it.name == selectedFolder }?.photos
                ?: pickerPhotos.filter { it.bucketName.ifBlank { "기타" } == selectedFolder }
        }
    }

    fun triggerHiddenUnlock() {
        if (!showHiddenInPicker) {
            if (hasHiddenPassword) {
                showVerifyPasswordDialog = true
            } else {
                showHiddenInPicker = true
                folderFilterTab = "HIDDEN"
                Toast.makeText(context, context.getString(R.string.settings_picker_hidden_shown_toast), Toast.LENGTH_SHORT).show()
            }
        } else {
            folderFilterTab = "HIDDEN"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                // 상단 헤더 (폴더 목록 모드 vs 폴더 내부 모드)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedFolder != null) {
                        IconButton(
                            onClick = { selectedFolder = null },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.settings_picker_cd_back_to_folders),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    // 헤더 제목 클릭 시에도 숨김 모드 잠금 해제 가능
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (selectedFolder == null) {
                                    triggerHiddenUnlock()
                                }
                            }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when (selectedFolder) {
                                    null -> stringResource(if (folderFilterTab == "HIDDEN") R.string.settings_picker_title_hidden else R.string.settings_picker_title)
                                    "ALL" -> stringResource(R.string.settings_picker_all_photos)
                                    else -> selectedFolder!!
                                },
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            if (showHiddenInPicker && selectedFolder == null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_picker_unhidden_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = when (selectedFolder) {
                                null -> if (folderFilterTab == "HIDDEN") {
                                    stringResource(R.string.settings_picker_hidden_folder_count, hiddenFolderList.size)
                                } else {
                                    stringResource(R.string.settings_picker_subtitle)
                                }
                                else -> stringResource(R.string.settings_picker_select_from_count, currentPhotos.size)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 숨김 폴더 보기 눈 아이콘 버튼
                    IconButton(
                        onClick = {
                            if (showHiddenInPicker) {
                                showHiddenInPicker = false
                                if (folderFilterTab == "HIDDEN") folderFilterTab = "FOLDERS"
                                Toast.makeText(context, context.getString(R.string.settings_picker_hidden_concealed_toast), Toast.LENGTH_SHORT).show()
                            } else {
                                triggerHiddenUnlock()
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (showHiddenInPicker) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(if (showHiddenInPicker) R.string.settings_picker_cd_conceal_hidden else R.string.settings_picker_cd_show_hidden),
                            tint = if (showHiddenInPicker) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (pickerPhotos.isEmpty() && !isLoadingPhotos) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(R.string.settings_picker_empty_gallery),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (selectedFolder == null) {
                    // ==========================================
                    // 1단계: 폴더(앨범) 카드 목록 보기 (2열 그리드)
                    // ==========================================
                    // 상단 필터 칩: [📁 폴더별], [🔒 숨김 폴더], [🖼️ 전체 사진]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = folderFilterTab == "FOLDERS",
                            onClick = { folderFilterTab = "FOLDERS" },
                            label = { Text(stringResource(R.string.settings_picker_chip_folders, regularFolderList.size)) }
                        )

                        // 숨김해제 된 상태일 때만 [🔒 숨김 폴더] 칩 노출
                        if (showHiddenInPicker) {
                            FilterChip(
                                selected = folderFilterTab == "HIDDEN",
                                onClick = { folderFilterTab = "HIDDEN" },
                                label = { Text(stringResource(R.string.settings_picker_chip_hidden, hiddenFolderList.size)) }
                            )
                        }

                        FilterChip(
                            selected = false,
                            onClick = { selectedFolder = "ALL" },
                            label = { Text(stringResource(R.string.settings_picker_chip_all_photos, pickerPhotos.size)) }
                        )
                    }

                    val displayedFolders = if (folderFilterTab == "HIDDEN") hiddenFolderList else regularFolderList

                    if (folderFilterTab == "HIDDEN" && hiddenFolderList.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Filled.VisibilityOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.settings_picker_hidden_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 일반 폴더 모드일 때 맨 앞: 전체 사진 보기 카드
                            if (folderFilterTab != "HIDDEN") {
                                item {
                                    PickerFolderCard(
                                        title = stringResource(R.string.settings_picker_all_photos),
                                        countText = stringResource(R.string.settings_picker_photo_count, pickerPhotos.size),
                                        coverUri = pickerPhotos.firstOrNull()?.uri,
                                        isAllPhotos = true,
                                        isHidden = false,
                                        onClick = { selectedFolder = "ALL" }
                                    )
                                }
                            }

                            // 각 폴더 카드
                            items(displayedFolders, key = { it.name }) { folder ->
                                PickerFolderCard(
                                    title = folder.name,
                                    countText = stringResource(R.string.settings_picker_photo_count, folder.count),
                                    coverUri = folder.coverUri,
                                    isAllPhotos = false,
                                    isHidden = folder.isHidden,
                                    onClick = { selectedFolder = folder.name }
                                )
                            }
                        }
                    }
                } else {
                    // ==========================================
                    // 2단계: 특정 폴더 내부 사진 그리드 (3열)
                    // ==========================================
                    // 상단 빠른 폴더 스위칭 가로 스크롤 칩
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = { selectedFolder = null },
                                label = { Text(stringResource(R.string.settings_picker_chip_folder_list)) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFolder == "ALL",
                                onClick = { selectedFolder = "ALL" },
                                label = { Text(stringResource(R.string.settings_picker_chip_all, pickerPhotos.size)) }
                            )
                        }
                        val listForChips = if (folderFilterTab == "HIDDEN") hiddenFolderList else folderList
                        items(listForChips, key = { it.name }) { folder ->
                            FilterChip(
                                selected = selectedFolder == folder.name,
                                onClick = { selectedFolder = folder.name },
                                label = { Text("${if (folder.isHidden) "🔒 " else ""}${folder.name} (${folder.count})") }
                            )
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(currentPhotos, key = { it.id }) { photo ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        0.5.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectPhoto(photo) }
                            ) {
                                AsyncImage(
                                    model = photo.uri,
                                    contentDescription = photo.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        }

        // 숨김 모드 잠금 해제를 위한 비밀번호 검증 다이얼로그
        if (showVerifyPasswordDialog) {
            VerifyPasswordDialog(
                correctHash = vm.getHiddenPasswordHash() ?: "",
                onUpgradeHash = vm::setHiddenPassword,
                onDismissRequest = { showVerifyPasswordDialog = false },
                onSuccess = {
                    showHiddenInPicker = true
                    folderFilterTab = "HIDDEN"
                    showVerifyPasswordDialog = false
                    Toast.makeText(context, context.getString(R.string.settings_picker_verified_toast), Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

/**
 * 인앱 사진 선택기 폴더(앨범) 카드 컴포넌트
 */
@Composable
private fun PickerFolderCard(
    title: String,
    countText: String,
    coverUri: Uri?,
    isAllPhotos: Boolean,
    isHidden: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isAllPhotos) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (coverUri != null) {
                    AsyncImage(
                        model = coverUri,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        )
                    }
                }

                if (isAllPhotos) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = "ALL",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // 숨김 폴더 배지 표시
                if (isHidden) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(bottomStart = 8.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                Icons.Filled.VisibilityOff,
                                contentDescription = stringResource(R.string.settings_picker_cd_hidden_folder),
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.settings_picker_hidden_badge),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                AutoResizeText(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
