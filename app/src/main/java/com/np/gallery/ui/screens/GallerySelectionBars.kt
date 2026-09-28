package com.np.gallery.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.np.gallery.R
import com.np.gallery.util.ExternalMediaHelper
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
    val moveHintMsg = stringResource(R.string.gallery_toast_move_hint)
    val copyHintMsg = stringResource(R.string.gallery_toast_copy_hint)
    val shareChooserTitle = stringResource(R.string.gallery_share_chooser_title)
    val folderNotFoundMsg = stringResource(R.string.gallery_toast_folder_not_found)
    val coverResetMsg = stringResource(R.string.gallery_toast_cover_reset)
    TopAppBar(
        title = {
            Text(
                stringResource(R.string.gallery_selected_count_short, totalSelectedCount),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        },
        navigationIcon = {
            IconButton(onClick = { vm.clearSelection() }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.gallery_cd_close_selection))
            }
        },
        actions = {
            // 전체 선택
            IconButton(onClick = { vm.selectAllVisible() }) {
                Icon(Icons.Filled.SelectAll, contentDescription = stringResource(R.string.select_all))
            }
            // 이동 (클립보드에 담고 자유 탐색 모드로 진입)
            IconButton(onClick = {
                if (vm.startMoveSelection()) {
                    Toast.makeText(context, moveHintMsg, Toast.LENGTH_SHORT).show()
                }
            }) {
                Icon(Icons.Filled.DriveFileMove, contentDescription = stringResource(R.string.gallery_move))
            }
            // 복사 (클립보드에 담고 자유 탐색 모드로 진입)
            IconButton(onClick = {
                if (vm.startCopySelection()) {
                    Toast.makeText(context, copyHintMsg, Toast.LENGTH_SHORT).show()
                }
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.gallery_copy))
            }
            // 일괄 공유
            IconButton(onClick = {
                // 탐색기/뷰어에서 고른 항목도 포함되도록 선택 목록 전체에서 가져옴
                val picked = vm.getSelectedMediaItems()
                if (picked.isNotEmpty()) {
                    try {
                        val uris = ArrayList(picked.map { ExternalMediaHelper.shareableUri(context, it) })
                        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                            type = when {
                                picked.all { !it.isVideo } -> "image/*"
                                picked.all { it.isVideo } -> "video/*"
                                else -> "*/*"
                            }
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, shareChooserTitle))
                    } catch (e: Exception) {
                        Toast.makeText(context, context.getString(R.string.viewer_share_failed, e.message), Toast.LENGTH_SHORT).show()
                    }
                }
            }) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share))
            }
            // 일괄 삭제 (확인 팝업 노출)
            IconButton(onClick = { state.showBulkDeleteConfirmDialog = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
            }
            // 가끔 쓰는 동작(새 폴더로 정리, 커버 지정, 폴더 이름 변경, 커버 복원)은 더보기 메뉴로 모은다.
            // 1개 선택일 때만 아이콘이 하나 더 붙어 제목("1개 선택")이 두 줄로 밀리던 문제를 막고, 아이콘 수를 항상 같게 유지
            val singleMedia = selection.size == 1 && selectedFolders.isEmpty()
            val singleFolderPath = if (selectedFolders.size == 1 && selection.isEmpty()) selectedFolders.first() else null
            val selectedMedia = remember(selection, singleMedia) { if (singleMedia) vm.getSelectedMediaItems().firstOrNull() else null }
            // 사진의 폴더 → 저장소 최상위 폴더까지 (저장소 루트 자체는 제외)
            val coverTargets = remember(selectedMedia) {
                val rootPath = vm.getStorageRoot().absolutePath
                val start = selectedMedia?.fullPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it).parentFile }
                generateSequence(start) { it.parentFile }
                    .takeWhile { it.absolutePath.startsWith("$rootPath/") }
                    .toList()
            }
            var showMoreMenu by remember { mutableStateOf(false) }
            var showCoverMenu by remember { mutableStateOf(false) }
            val applyCover: (java.io.File?) -> Unit = { dir ->
                val media = selectedMedia
                if (media != null) {
                    vm.setCustomFolderCover(dir?.absolutePath ?: media.bucketName, media.uri.toString())
                    vm.clearSelection()
                    Toast.makeText(context, context.getString(R.string.gallery_toast_cover_set, dir?.name ?: media.bucketName), Toast.LENGTH_SHORT).show()
                }
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.gallery_cd_more))
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.gallery_cd_new_folder_and_move)) },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                        onClick = {
                            showMoreMenu = false
                            state.showCreateFolderDialog = true
                        }
                    )
                    if (selectedMedia != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gallery_cd_set_cover)) },
                            leadingIcon = { Icon(Icons.Filled.Wallpaper, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                if (coverTargets.size > 1) showCoverMenu = true else applyCover(coverTargets.firstOrNull())
                            }
                        )
                    }
                    if (singleFolderPath != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gallery_rename_folder)) },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                val resolved = vm.resolveFolder(singleFolderPath)
                                if (resolved != null) {
                                    state.folderToRename = resolved
                                    state.showRenameFolderDialog = true
                                } else {
                                    Toast.makeText(context, folderNotFoundMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        if (vm.hasCustomFolderCover(singleFolderPath)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.gallery_cd_reset_cover)) },
                                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    vm.setCustomFolderCover(singleFolderPath, null)
                                    vm.clearSelection()
                                    Toast.makeText(context, coverResetMsg, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
                // 커버를 지정할 폴더가 여러 단계면(사진 폴더 ~ 상위 폴더) 고르는 메뉴
                    DropdownMenu(
                        expanded = showCoverMenu,
                        onDismissRequest = { showCoverMenu = false }
                    ) {
                        Text(
                            stringResource(R.string.gallery_cover_menu_title),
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
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = if (appBackgroundUri != null) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = READABLE_SURFACE_ALPHA) else MaterialTheme.colorScheme.surfaceVariant
        )
    )
}

// 외부 앱 다중 선택 피커 하단 바: 선택 개수 + 완료.
// 완료는 예전 상단 바 완료 버튼과 같은 경로(선택 항목을 onPickItems로 전달)를 탄다.
@Composable
internal fun GalleryPickerBottomBar(
    vm: GalleryViewModel,
    selectedCount: Int,
    onPickItems: (List<MediaItem>) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.selected_count, selectedCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val selectedItems = vm.getSelectedMediaItems()
                    if (selectedItems.isNotEmpty()) {
                        onPickItems(selectedItems)
                    }
                },
                enabled = selectedCount > 0,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.gallery_picker_done), fontWeight = FontWeight.Bold)
            }
        }
    }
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
    val destDisplayName = if (currentTargetDir == vm.getStorageRoot()) stringResource(R.string.gallery_internal_storage) else currentTargetDir.name
    val cancelledMsg = stringResource(if (isMove) R.string.gallery_toast_move_cancelled else R.string.gallery_toast_copy_cancelled)
    val rootNotAllowedMsg = stringResource(R.string.gallery_toast_root_not_allowed)
    val pasteFailedMsg = stringResource(R.string.gallery_toast_paste_failed)

    TopAppBar(
        title = {
            Column {
                Text(
                    stringResource(if (isMove) R.string.gallery_clipboard_pending_move else R.string.gallery_clipboard_pending_copy, clip.totalCount),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    stringResource(R.string.gallery_clipboard_current_location, destDisplayName),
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
                Toast.makeText(context, cancelledMsg, Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
            }
        },
        actions = {
            // 새 폴더 만들기 (현재 위치 바로 아래에 새 폴더를 만들고 그 안으로 바로 이동/붙여넣기 가능!)
            IconButton(onClick = { state.showCreateFolderDialog = true }) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = stringResource(R.string.gallery_cd_new_folder))
            }
            // 여기에 이동 / 여기에 붙여넣기 실행 버튼
            Button(
                onClick = {
                    if (currentTargetDir == vm.getStorageRoot()) {
                        Toast.makeText(
                            context,
                            rootNotAllowedMsg,
                            Toast.LENGTH_LONG
                        ).show()
                        return@Button
                    }
                    vm.executePasteToCurrent(currentTargetDir) { count ->
                        // 성공은 OperationFeedbackHost의 "N개 이동됨 · 되돌리기" 스낵바가 알려 주므로 실패만 토스트
                        if (count <= 0) {
                            Toast.makeText(
                                context,
                                pasteFailedMsg,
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
                Text(if (isMove) stringResource(R.string.gallery_move_here) else stringResource(R.string.gallery_paste_here))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
        )
    )
}
