package com.np.gallery.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.np.gallery.model.MediaItem
import com.np.gallery.model.ViewMode
import com.np.gallery.ui.ClipboardState
import com.np.gallery.ui.GalleryViewModel

// 다중 선택 모드 TopAppBar (선택 항목 액션 바)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GallerySelectionTopBar(
    vm: GalleryViewModel,
    state: GalleryScreenState,
    selection: Set<Long>,
    selectedFolders: Set<String>,
    totalSelectedCount: Int,
    appBackgroundUri: String?
) {
    val context = LocalContext.current
    TopAppBar(
        title = {
            Text(
                "${totalSelectedCount}개 선택",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        navigationIcon = {
            IconButton(onClick = { vm.clearSelection() }) {
                Icon(Icons.Filled.Close, contentDescription = "선택 닫기")
            }
        },
        actions = {
            // 전체 선택
            IconButton(onClick = { vm.selectAllVisible() }) {
                Icon(Icons.Filled.SelectAll, contentDescription = "전체 선택")
            }
            // 새 폴더로 정리
            IconButton(onClick = { state.showCreateFolderDialog = true }) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = "새 폴더 만들어 이동")
            }
            // 이동 (클립보드에 담고 자유 탐색 모드로 진입)
            IconButton(onClick = {
                if (vm.startMoveSelection()) {
                    Toast.makeText(context, "이동할 폴더로 이동한 후 상단의 [여기로 이동]을 누르세요.", Toast.LENGTH_SHORT).show()
                }
            }) {
                Icon(Icons.Filled.DriveFileMove, contentDescription = "이동")
            }
            // 복사 (클립보드에 담고 자유 탐색 모드로 진입)
            IconButton(onClick = {
                if (vm.startCopySelection()) {
                    Toast.makeText(context, "복사할 폴더로 이동한 후 상단의 [여기에 붙여넣기]를 누르세요.", Toast.LENGTH_SHORT).show()
                }
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "복사")
            }
            // 일괄 공유
            IconButton(onClick = {
                // 탐색기/뷰어에서 고른 항목도 포함되도록 선택 목록 전체에서 가져옴
                val picked = vm.getSelectedMediaItems()
                val uris = ArrayList(picked.map { it.uri })
                if (uris.isNotEmpty()) {
                    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = when {
                            picked.all { !it.isVideo } -> "image/*"
                            picked.all { it.isVideo } -> "video/*"
                            else -> "*/*"
                        }
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "선택 항목 공유"))
                }
            }) {
                Icon(Icons.Filled.Share, contentDescription = "공유")
            }
            // 1개 미디어 선택 시: 사진이 든 폴더 또는 그 상위 폴더(사진이 없는 폴더 포함)의 대표 커버로 지정
            if (selection.size == 1 && selectedFolders.isEmpty()) {
                val selectedMedia = remember(selection) { vm.getSelectedMediaItems().firstOrNull() }
                // 사진의 폴더 → 저장소 최상위 폴더까지 (저장소 루트 자체는 제외)
                val coverTargets = remember(selectedMedia) {
                    val rootPath = vm.getStorageRoot().absolutePath
                    val start = selectedMedia?.fullPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it).parentFile }
                    generateSequence(start) { it.parentFile }
                        .takeWhile { it.absolutePath.startsWith("$rootPath/") }
                        .toList()
                }
                var showCoverMenu by remember { mutableStateOf(false) }
                val applyCover: (java.io.File?) -> Unit = { dir ->
                    val media = selectedMedia
                    if (media != null) {
                        vm.setCustomFolderCover(dir?.absolutePath ?: media.bucketName, media.uri.toString())
                        vm.clearSelection()
                        Toast.makeText(context, "'${dir?.name ?: media.bucketName}' 폴더의 대표 커버로 설정되었습니다.", Toast.LENGTH_SHORT).show()
                    }
                }
                Box {
                    IconButton(onClick = {
                        if (coverTargets.size > 1) showCoverMenu = true else applyCover(coverTargets.firstOrNull())
                    }) {
                        Icon(Icons.Filled.Wallpaper, contentDescription = "대표 커버로 설정")
                    }
                    DropdownMenu(
                        expanded = showCoverMenu,
                        onDismissRequest = { showCoverMenu = false }
                    ) {
                        Text(
                            "어느 폴더의 커버로 쓸까요?",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        val rootPath = vm.getStorageRoot().absolutePath
                        coverTargets.forEach { dir ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(dir.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            dir.absolutePath.removePrefix("$rootPath/"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
                                onClick = {
                                    showCoverMenu = false
                                    applyCover(dir)
                                }
                            )
                        }
                    }
                }
            }
            // 1개 폴더 선택 시: 이름 변경 및 커버 복원
            if (selectedFolders.size == 1 && selection.isEmpty()) {
                val fPath = selectedFolders.first()
                // 폴더 이름 변경 버튼
                IconButton(onClick = {
                    val resolved = vm.resolveFolder(fPath)
                    if (resolved != null) {
                        state.folderToRename = resolved
                        state.showRenameFolderDialog = true
                    } else {
                        Toast.makeText(context, "폴더 정보를 찾을 수 없습니다.", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = "폴더 이름 변경")
                }

                if (vm.hasCustomFolderCover(fPath)) {
                    IconButton(onClick = {
                        vm.setCustomFolderCover(fPath, null)
                        vm.clearSelection()
                        Toast.makeText(context, "폴더 대표 커버가 기본값으로 복원되었습니다.", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "기본 커버로 복원")
                    }
                }
            }
            // 일괄 삭제 (확인 팝업 노출)
            IconButton(onClick = { state.showBulkDeleteConfirmDialog = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "삭제", tint = MaterialTheme.colorScheme.error)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceVariant
        )
    )
}

// 상단 바 기반 이동/복사 클립보드 액션바
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GalleryClipboardTopBar(
    vm: GalleryViewModel,
    state: GalleryScreenState,
    clip: ClipboardState,
    albumFilter: String?,
    visibleItems: List<MediaItem>,
    viewMode: ViewMode
) {
    val context = LocalContext.current
    val currentTargetDir = rememberGalleryTargetDir(vm, albumFilter, visibleItems, viewMode)
    val isMove = clip.op == com.np.gallery.ui.ClipboardOp.MOVE
    val opName = if (isMove) "이동" else "복사"
    val destDisplayName = if (currentTargetDir == vm.getStorageRoot()) "내부 저장소" else currentTargetDir.name

    TopAppBar(
        title = {
            Column {
                Text(
                    "${clip.totalCount}개 항목 $opName 대기 중",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    "현재 위치: $destDisplayName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = {
                vm.cancelClipboard()
                Toast.makeText(context, "$opName 작업이 취소되었습니다.", Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Filled.Close, contentDescription = "취소")
            }
        },
        actions = {
            // 새 폴더 만들기 (현재 위치 바로 아래에 새 폴더를 만들고 그 안으로 바로 이동/붙여넣기 가능!)
            IconButton(onClick = { state.showCreateFolderDialog = true }) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = "새 폴더")
            }
            // 여기에 이동 / 여기에 붙여넣기 실행 버튼
            Button(
                onClick = {
                    if (currentTargetDir == vm.getStorageRoot()) {
                        Toast.makeText(
                            context,
                            "최상위 저장소 루트에는 미디어를 직접 둘 수 없습니다. Pictures, DCIM 등의 대상 폴더 내부로 이동한 후 눌러주세요.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@Button
                    }
                    vm.executePasteToCurrent(currentTargetDir) { count ->
                        if (count > 0) {
                            Toast.makeText(
                                context,
                                "${count}개 항목을 '$destDisplayName'(으)로 ${opName}했습니다.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                "이미 해당 폴더에 존재하는 항목이거나 이동할 수 없습니다.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = if (isMove) Icons.Filled.DriveFileMove else Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isMove) "여기로 이동" else "여기에 붙여넣기")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
        )
    )
}
