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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
                            text = "경로: ${album.folderPath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    if (album.isHidden) {
                        Text("현재 이 폴더는 숨겨져 있습니다.\n숨김을 해제하시겠습니까? (.nomedia 파일이 삭제되고 미디어가 다시 스캔됩니다)")
                    } else {
                        Text("이 폴더를 갤러리에서 숨기시겠습니까?\n폴더 내에 .nomedia 파일이 생성되어 갤러리 및 타 미디어 앱에서 제외됩니다.")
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
                        text = if (album.isHidden) "숨김 해제" else "폴더 숨기기",
                        color = if (album.isHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { state.folderToManage = null }) {
                    Text("취소")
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
                                "새 폴더 '${createdDir.name}' 생성 및 이동 완료"
                            else
                                "새 폴더 '${createdDir.name}' 생성 완료",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "폴더 생성에 실패했습니다.", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(context, "'$oldName' 폴더가 '$newName'(으)로 변경되었습니다.", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(context, "비밀번호가 설정되었습니다. 숨김 파일이 표시됩니다.", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(context, "인증되었습니다. 숨김 파일이 표시됩니다.", Toast.LENGTH_SHORT).show()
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
                if (isFolderView) "폴더 정렬 기준" else "사진 정렬 기준",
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
                            Text(order.label, style = MaterialTheme.typography.bodyLarge)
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
                            Text(order.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.showSortDialog = false }) {
                Text("닫기")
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
    AlertDialog(
        onDismissRequest = { state.showBulkDeleteConfirmDialog = false },
        title = {
            Text(
                if (trashEnabled) "휴지통으로 이동" else "영구 삭제 확인",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                if (trashEnabled) {
                    "선택한 ${totalSelectedCount}개의 항목을 휴지통으로 이동하시겠습니까?\n(${trashRetentionDays}일 동안 보관 후 자동으로 영구 삭제됩니다.)"
                } else {
                    "선택한 ${totalSelectedCount}개의 미디어를 영구적으로 삭제하시겠습니까?\n이 작업은 되돌릴 수 없으며 기기에서 완전히 삭제됩니다."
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
                        if (trashEnabled) "휴지통으로 이동되었습니다." else "영구 삭제되었습니다.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            ) {
                Text(
                    if (trashEnabled) "휴지통 이동" else "영구 삭제",
                    color = if (trashEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { state.showBulkDeleteConfirmDialog = false }) {
                Text("취소")
            }
        }
    )
}
