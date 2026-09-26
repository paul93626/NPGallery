package com.np.gallery.ui.screens

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.ChangePasswordDialog
import com.np.gallery.ui.components.CreatePasswordDialog
import com.np.gallery.ui.components.TrashDialog
import com.np.gallery.ui.components.VerifyPasswordDialog

/**
 * 설정 화면에서 조건부로 표시되는 모든 다이얼로그 모음
 * (휴지통, 휴지통 비우기 확인, 비밀번호 생성/변경/해제, DIY 팔레트)
 */
@Composable
internal fun SettingsDialogsHost(
    vm: GalleryViewModel,
    showTrashDialog: Boolean,
    onDismissTrashDialog: () -> Unit,
    showEmptyTrashConfirmDialog: Boolean,
    onDismissEmptyTrashConfirmDialog: () -> Unit,
    showCreatePasswordDialog: Boolean,
    onDismissCreatePasswordDialog: () -> Unit,
    showChangePasswordDialog: Boolean,
    onDismissChangePasswordDialog: () -> Unit,
    showRemovePasswordDialog: Boolean,
    onDismissRemovePasswordDialog: () -> Unit,
    showDiyPaletteDialog: Boolean,
    onDismissDiyPaletteDialog: () -> Unit
) {
    val context = LocalContext.current
    val trashItems by vm.trashItems.collectAsState()

    // 휴지통 전용 관리 다이얼로그
    if (showTrashDialog) {
        TrashDialog(
            vm = vm,
            onDismiss = onDismissTrashDialog
        )
    }

    // 휴지통 전체 비우기 확인 다이얼로그
    if (showEmptyTrashConfirmDialog) {
        AlertDialog(
            onDismissRequest = onDismissEmptyTrashConfirmDialog,
            title = { Text("휴지통 비우기", fontWeight = FontWeight.Bold) },
            text = {
                Text("휴지통에 보관된 ${trashItems.size}개의 항목을 영구적으로 삭제하시겠습니까?\n이 작업은 되돌릴 수 없습니다.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissEmptyTrashConfirmDialog()
                        vm.emptyTrash()
                        Toast.makeText(context, "휴지통을 모두 비웠습니다.", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("비우기", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissEmptyTrashConfirmDialog) {
                    Text("취소")
                }
            }
        )
    }

    // 비밀번호 생성 다이얼로그
    if (showCreatePasswordDialog) {
        CreatePasswordDialog(
            onDismissRequest = onDismissCreatePasswordDialog,
            onPasswordCreated = { hash ->
                vm.setHiddenPassword(hash)
                onDismissCreatePasswordDialog()
                Toast.makeText(context, "숨김 모드 비밀번호가 설정되었습니다.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 비밀번호 변경 다이얼로그
    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            correctHash = vm.getHiddenPasswordHash(),
            onDismissRequest = onDismissChangePasswordDialog,
            onPasswordChanged = { newHash ->
                vm.setHiddenPassword(newHash)
                onDismissChangePasswordDialog()
                Toast.makeText(context, "비밀번호가 성공적으로 변경되었습니다.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 비밀번호 해제 검증 다이얼로그
    if (showRemovePasswordDialog) {
        VerifyPasswordDialog(
            correctHash = vm.getHiddenPasswordHash() ?: "",
            onUpgradeHash = vm::setHiddenPassword,
            onDismissRequest = onDismissRemovePasswordDialog,
            onSuccess = {
                vm.removeHiddenPassword()
                onDismissRemovePasswordDialog()
                Toast.makeText(context, "숨김 모드 비밀번호가 해제되었습니다.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // DIY 커스텀 팔레트 생성 다이얼로그
    if (showDiyPaletteDialog) {
        DiyPaletteDialog(
            onDismiss = onDismissDiyPaletteDialog,
            onConfirm = { palette ->
                vm.addCustomPalette(palette)
                onDismissDiyPaletteDialog()
            }
        )
    }
}
