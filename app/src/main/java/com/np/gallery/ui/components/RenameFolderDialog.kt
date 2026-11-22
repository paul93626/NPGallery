package com.np.gallery.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.np.gallery.R
import java.io.File

/**
 * 폴더(앨범) 이름 변경 다이얼로그
 */
@Composable
fun RenameFolderDialog(
    folder: File,
    onDismissRequest: () -> Unit,
    onConfirm: (newName: String) -> Unit
) {
    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = folder.name,
                selection = TextRange(0, folder.name.length)
            )
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val enterNameError = stringResource(R.string.gallery_error_enter_folder_name_rename)
    val invalidCharsError = stringResource(R.string.gallery_error_invalid_chars)
    val sameNameError = stringResource(R.string.gallery_error_same_name_exists)
    val shake = rememberErrorShake()

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                Icons.Filled.DriveFileRenameOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.gallery_rename_folder), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 현재 폴더 위치 및 이름 안내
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
                    Column {
                        Text(
                            text = stringResource(R.string.gallery_rename_current_name, folder.name),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val parentPath = folder.parentFile?.absolutePath ?: ""
                        if (parentPath.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.gallery_rename_location, parentPath),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = {
                        textFieldValue = it
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.gallery_new_folder_name)) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = { NameFieldMessage(errorMessage, stringResource(R.string.gallery_rename_folder_hint)) },
                    trailingIcon = {
                        if (textFieldValue.text.isNotEmpty()) {
                            IconButton(onClick = { textFieldValue = TextFieldValue("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.gallery_cd_clear))
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .errorShake(shake)
                        .focusRequester(focusRequester)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = textFieldValue.text.trim()
                    if (trimmed.isEmpty()) {
                        errorMessage = enterNameError
                        shake.play()
                        return@Button
                    }
                    if (trimmed == folder.name) {
                        onDismissRequest()
                        return@Button
                    }
                    val invalidChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
                    if (trimmed.any { it in invalidChars }) {
                        errorMessage = invalidCharsError
                        shake.play()
                        return@Button
                    }
                    val parent = folder.parentFile
                    if (parent != null && File(parent, trimmed).exists()) {
                        errorMessage = sameNameError
                        shake.play()
                        return@Button
                    }
                    onConfirm(trimmed)
                }
            ) {
                Text(stringResource(R.string.gallery_rename_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
