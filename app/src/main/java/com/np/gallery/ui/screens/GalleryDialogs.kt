package com.np.gallery.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.np.gallery.R
import com.np.gallery.model.FolderSortOrder
import com.np.gallery.model.MediaItem
import com.np.gallery.model.ViewMode
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.CreateFolderDialog
import com.np.gallery.ui.components.CreatePasswordDialog
import com.np.gallery.ui.components.RenameFolderDialog
import com.np.gallery.ui.components.TrashDialog
import com.np.gallery.ui.components.VerifyPasswordDialog

// GalleryScreen 다이얼로그 모음. 표시 여부는 GalleryScreenState, 다이얼로그 전용 값은 각 다이얼로그 안에서 구독한다.
@Composable
internal fun GalleryDialogs(
    vm: GalleryViewModel,
    state: GalleryScreenState,
    albumFilter: String?,
    viewMode: ViewMode,
    visibleItems: List<MediaItem>,
    totalSelectedCount: Int,
    inSelection: Boolean
) {
    val context = LocalContext.current

    // QP 스타일 정렬 다이얼로그 (폴더 View vs 사진 View 분리)
    if (state.showSortDialog) {
        val isFolderView = albumFilter == null &&
            (viewMode == ViewMode.ALBUMS_GRID ||
             viewMode == ViewMode.ALBUMS_LIST)
        GallerySortDialog(vm = vm, state = state, isFolderView = isFolderView)
    }

    // 폴더 숨김 / 숨김 해제 관리 다이얼로그 (.nomedia)
    if (state.folderToManage != null) {
        val album = state.folderToManage!!
        AlertDialog(
            onDismissRequest = { state.folderToManage = null },
            title = { Text(album.name, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    if (album.folderPath.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.info_path, album.folderPath),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    if (album.isHidden) {
                        Text(stringResource(R.string.gallery_unhide_folder_message))
                    } else {
                        Text(stringResource(R.string.gallery_hide_folder_message))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (album.isHidden) {
                        vm.unhideFolder(album.folderPath)
                    } else {
                        vm.hideFolder(album.folderPath)
                    }
                    state.folderToManage = null
                }) {
                    Text(
                        text = if (album.isHidden) stringResource(R.string.gallery_unhide) else stringResource(R.string.gallery_hide_folder),
                        color = if (album.isHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { state.folderToManage = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 새 폴더(앨범) 만들기 다이얼로그 (현재 진입/탐색 중인 폴더 위치에 바로 생성)
    if (state.showCreateFolderDialog) {
        val currentTargetDir = rememberGalleryTargetDir(vm, albumFilter, visibleItems, viewMode)
        CreateFolderDialog(
            parentDir = currentTargetDir,
            selectedCount = totalSelectedCount,
            onDismissRequest = { state.showCreateFolderDialog = false },
            onConfirm = { createdDir, moveSelected ->
                state.showCreateFolderDialog = false
                vm.createNewAlbum(createdDir, moveSelected) { success ->
                    if (success) {
                        Toast.makeText(
                            context,
                            if (moveSelected && inSelection)
                                context.getString(R.string.gallery_toast_folder_created_moved, createdDir.name)
                            else
                                context.getString(R.string.gallery_toast_folder_created, createdDir.name),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, context.getString(R.string.gallery_toast_folder_create_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // 폴더 이름 변경 다이얼로그
    if (state.showRenameFolderDialog && state.folderToRename != null) {
        val targetFolder = state.folderToRename!!
        RenameFolderDialog(
            folder = targetFolder,
            onDismissRequest = {
                state.showRenameFolderDialog = false
                state.folderToRename = null
            },
            onConfirm = { newName ->
                state.showRenameFolderDialog = false
                val oldPath = targetFolder.absolutePath
                val oldName = targetFolder.name
                state.folderToRename = null
                vm.renameFolder(oldPath, newName) { success, msg ->
                    if (success) {
                        Toast.makeText(context, context.getString(R.string.gallery_toast_folder_renamed, oldName, newName), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // 숨김 모드 비밀번호 최초 생성 다이얼로그
    if (state.showCreatePasswordDialog) {
        CreatePasswordDialog(
            onDismissRequest = { state.showCreatePasswordDialog = false },
            onPasswordCreated = { hash ->
                vm.setHiddenPassword(hash)
                vm.setShowHidden(true)
                state.showCreatePasswordDialog = false
                Toast.makeText(context, context.getString(R.string.gallery_toast_password_set), Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 숨김 모드 비밀번호 검증 다이얼로그
    if (state.showVerifyPasswordDialog) {
        VerifyPasswordDialog(
            correctHash = vm.getHiddenPasswordHash() ?: "",
            onUpgradeHash = vm::setHiddenPassword,
            onDismissRequest = { state.showVerifyPasswordDialog = false },
            onSuccess = {
                vm.setShowHidden(true)
                state.showVerifyPasswordDialog = false
                Toast.makeText(context, context.getString(R.string.gallery_toast_verified), Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 선택 항목 일괄 삭제 확인 다이얼로그 (실수 삭제 방지 안전장치)
    if (state.showBulkDeleteConfirmDialog) {
        GalleryBulkDeleteDialog(vm = vm, state = state, totalSelectedCount = totalSelectedCount)
    }

    // 휴지통 관리 다이얼로그
    if (state.showTrashDialog) {
        TrashDialog(
            vm = vm,
            onDismiss = { state.showTrashDialog = false }
        )
    }
}

// QP 스타일 정렬 다이얼로그 (정렬 기준 값은 여기서만 구독)
@Composable
private fun GallerySortDialog(vm: GalleryViewModel, state: GalleryScreenState, isFolderView: Boolean) {
    val sortOrder by vm.sortOrder.collectAsState()
    val folderSortOrder by vm.folderSortOrder.collectAsState()
    AlertDialog(
        onDismissRequest = { state.showSortDialog = false },
        title = {
            Text(
                if (isFolderView) stringResource(R.string.gallery_sort_folders_title) else stringResource(R.string.gallery_sort_photos_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                if (isFolderView) {
                    // 폴더 View 전용 정렬
                    FolderSortOrder.values().forEach { order ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.setFolderSort(order)
                                    state.showSortDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = (folderSortOrder == order),
                                onClick = {
                                    vm.setFolderSort(order)
                                    state.showSortDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(order.labelRes), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                } else {
                    // 사진/타임라인 전용 정렬
                    com.np.gallery.model.SortOrder.values().forEach { order ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.setSort(order)
                                    state.showSortDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = (sortOrder == order),
                                onClick = {
                                    vm.setSort(order)
                                    state.showSortDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(order.labelRes), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.showSortDialog = false }) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

// 선택 항목 일괄 삭제 확인 다이얼로그 (휴지통 설정 값은 여기서만 구독)
@Composable
private fun GalleryBulkDeleteDialog(vm: GalleryViewModel, state: GalleryScreenState, totalSelectedCount: Int) {
    val context = LocalContext.current
    val trashEnabled by vm.trashEnabled.collectAsState()
    val trashRetentionDays by vm.trashRetentionDays.collectAsState()
    val movedToTrashMsg = stringResource(R.string.gallery_toast_moved_to_trash)
    val deletedPermanentlyMsg = stringResource(R.string.gallery_toast_deleted_permanently)
    AlertDialog(
        onDismissRequest = { state.showBulkDeleteConfirmDialog = false },
        title = {
            Text(
                if (trashEnabled) stringResource(R.string.gallery_move_to_trash_title) else stringResource(R.string.gallery_delete_permanently_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                if (trashEnabled) {
                    stringResource(R.string.gallery_move_to_trash_message, totalSelectedCount, vm.effectiveTrashRetentionDays(trashRetentionDays))
                } else {
                    stringResource(R.string.gallery_delete_permanently_message, totalSelectedCount)
                }
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    state.showBulkDeleteConfirmDialog = false
                    vm.requestDeleteSelected()
                    Toast.makeText(
                        context,
                        if (trashEnabled) movedToTrashMsg else deletedPermanentlyMsg,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            ) {
                Text(
                    if (trashEnabled) stringResource(R.string.gallery_move_to_trash_button) else stringResource(R.string.gallery_delete_permanently_button),
                    color = if (trashEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { state.showBulkDeleteConfirmDialog = false }) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
