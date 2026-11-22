package com.np.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.np.gallery.R
import java.io.File

/**
 * 새 폴더(앨범) 생성 및 이미지 정리용 다이얼로그
 * - 현재 선택/진입한 폴더 내부에 바로 새 폴더명을 입력받아 생성합니다.
 */
@Composable
fun CreateFolderDialog(
    parentDir: File,
    selectedCount: Int = 0,
    onDismissRequest: () -> Unit,
    onConfirm: (createdDir: File, moveSelected: Boolean) -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    var moveSelectedItems by remember { mutableStateOf(selectedCount > 0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val enterNameError = stringResource(R.string.gallery_error_enter_folder_name)
    val folderExistsError = stringResource(R.string.gallery_error_folder_exists)
    val shake = rememberErrorShake()

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                Icons.Filled.CreateNewFolder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.gallery_create_folder_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 현재 진입한 폴더 위치 표시
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val locName = if (parentDir.name.isBlank()) stringResource(R.string.gallery_internal_storage) else parentDir.name
                    Column {
                        Text(
                            text = stringResource(R.string.gallery_create_location, locName),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = parentDir.absolutePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = folderName,
                    onValueChange = {
                        folderName = it
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.gallery_folder_name)) },
                    placeholder = { Text(stringResource(R.string.gallery_folder_name_placeholder)) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = { NameFieldMessage(errorMessage, stringResource(R.string.gallery_create_folder_hint)) },
                    modifier = Modifier.fillMaxWidth().errorShake(shake)
                )

                if (selectedCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { moveSelectedItems = !moveSelectedItems }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = moveSelectedItems,
                            onCheckedChange = { moveSelectedItems = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.gallery_create_folder_move_selected, selectedCount),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = folderName.trim()
                    if (clean.isBlank()) {
                        errorMessage = enterNameError
                        shake.play()
                        return@TextButton
                    }
                    val target = File(parentDir, clean)
                    if (target.exists()) {
                        errorMessage = folderExistsError
                        shake.play()
                        return@TextButton
                    }
                    onConfirm(target, moveSelectedItems)
                }
            ) {
                Text(stringResource(R.string.gallery_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
