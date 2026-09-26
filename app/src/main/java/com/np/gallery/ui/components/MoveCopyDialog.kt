package com.np.gallery.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.np.gallery.R
import com.np.gallery.model.Album
import java.io.File

/**
 * 선택된 미디어 파일들을 다른 폴더로 이동하거나 복사하기 위한 대상 폴더 선택 다이얼로그
 */
@Composable
fun MoveCopyDialog(
    isMove: Boolean,
    selectedCount: Int,
    availableAlbums: List<Album>,
    storageRoot: File,
    onDismissRequest: () -> Unit,
    onConfirm: (targetDir: File) -> Unit
) {
    // 이동/복사 가능한 기본 추천 대상 폴더 목록 구성
    val defaultFolders = remember(storageRoot, availableAlbums) {
        val list = mutableListOf<File>()
        val dcim = File(storageRoot, "DCIM")
        val pictures = File(storageRoot, "Pictures")
        val download = File(storageRoot, "Download")
        val movies = File(storageRoot, "Movies")

        listOf(dcim, pictures, download, movies).forEach { if (it.exists()) list.add(it) }

        // 앨범 목록에서 유효한 폴더 추가
        availableAlbums.forEach { album ->
            if (album.folderPath.isNotBlank()) {
                val f = File(album.folderPath)
                if (f.exists() && f.isDirectory && !list.any { it.absolutePath == f.absolutePath }) {
                    list.add(f)
                }
            }
        }
        list
    }

    var selectedDir by remember { mutableStateOf<File?>(defaultFolders.firstOrNull()) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var extraCreatedFolders by remember { mutableStateOf<List<File>>(emptyList()) }

    val allFolders = remember(defaultFolders, extraCreatedFolders) {
        extraCreatedFolders + defaultFolders
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Column {
                Text(
                    text = if (isMove) stringResource(R.string.gallery_move_selected_title) else stringResource(R.string.gallery_copy_selected_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = stringResource(if (isMove) R.string.gallery_move_dialog_subtitle else R.string.gallery_copy_dialog_subtitle, selectedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 새 폴더 만들기 버튼
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showNewFolderDialog = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.gallery_new_folder_ellipsis),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.gallery_select_destination),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(allFolders, key = { it.absolutePath }) { folder ->
                        val isSelected = selectedDir?.absolutePath == folder.absolutePath
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { selectedDir = folder }
                                .padding(vertical = 4.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedDir = folder },
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = folder.parentFile?.name ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val target = selectedDir
                    if (target != null) {
                        onConfirm(target)
                    }
                },
                enabled = selectedDir != null
            ) {
                Text(
                    text = if (isMove) stringResource(R.string.gallery_move) else stringResource(R.string.gallery_copy),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        }
    )

    // 새 폴더 만들기 팝업
    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = {
                showNewFolderDialog = false
                newFolderName = ""
            },
            title = { Text(stringResource(R.string.gallery_create_new_folder_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.gallery_new_folder_under_pictures))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.gallery_folder_name)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotBlank()) {
                            val picturesDir = File(storageRoot, "Pictures")
                            val newDir = File(picturesDir, trimmed)
                            if (!newDir.exists()) newDir.mkdirs()
                            extraCreatedFolders = listOf(newDir) + extraCreatedFolders
                            selectedDir = newDir
                        }
                        showNewFolderDialog = false
                        newFolderName = ""
                    },
                    enabled = newFolderName.isNotBlank()
                ) {
                    Text(stringResource(R.string.gallery_create_short))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewFolderDialog = false
                    newFolderName = ""
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
