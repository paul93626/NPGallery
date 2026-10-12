package com.np.gallery.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.np.gallery.R
import com.np.gallery.ui.GalleryViewModel

/**
 * 4. 보안 (Security) - 숨김 모드 비밀번호 섹션 콘텐츠
 */
@Composable
internal fun SecuritySection(
    vm: GalleryViewModel,
    onShowCreatePasswordDialog: () -> Unit,
    onShowChangePasswordDialog: () -> Unit,
    onShowRemovePasswordDialog: () -> Unit
) {
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsStateWithLifecycle()
    val hiddenVisible by vm.showHidden.collectAsStateWithLifecycle()
    Text(stringResource(R.string.hidden_boundary_hint), style = MaterialTheme.typography.bodySmall)
    if (hasHiddenPassword) {
        Text(stringResource(if (hiddenVisible) R.string.hidden_session_open else R.string.hidden_session_closed),
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp))
        if (hiddenVisible) OutlinedButton(onClick = vm::lockHidden) { Text(stringResource(R.string.hidden_lock_now)) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (hasHiddenPassword) Icons.Filled.Lock else Icons.Filled.LockOpen,
            contentDescription = null,
            tint = if (hasHiddenPassword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (hasHiddenPassword) R.string.settings_security_pin_set else R.string.settings_security_pin_not_set),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (hasHiddenPassword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hasHiddenPassword)
                    stringResource(R.string.settings_security_pin_set_desc)
                else
                    stringResource(R.string.settings_security_pin_not_set_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    if (hasHiddenPassword) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onShowChangePasswordDialog() },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_security_change_password))
            }
            OutlinedButton(
                onClick = { onShowRemovePasswordDialog() },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_security_remove_password))
            }
        }
    } else {
        FilledTonalButton(
            onClick = { onShowCreatePasswordDialog() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.settings_security_create_password))
        }
    }
}

/**
 * 5. 휴지통 (Recycle Bin) - 이동/보관/자동삭제 섹션 콘텐츠
 */
@Composable
internal fun TrashSection(
    vm: GalleryViewModel,
    onShowTrashDialog: () -> Unit,
    onShowEmptyTrashConfirmDialog: () -> Unit
) {
    val context = LocalContext.current
    val trashEnabled by vm.trashEnabled.collectAsStateWithLifecycle()
    val trashRetentionDays by vm.trashRetentionDays.collectAsStateWithLifecycle()
    val trashItems by vm.trashItems.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.settings_trash_enable_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                stringResource(R.string.settings_trash_enable_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = trashEnabled,
            onCheckedChange = { vm.setTrashEnabled(it) }
        )
    }

    if (trashEnabled) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

        Text(
            text = stringResource(R.string.settings_trash_retention_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.settings_trash_retention_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
        )

        listOf(
            1 to stringResource(R.string.settings_trash_retention_days, 1),
            3 to stringResource(R.string.settings_trash_retention_days, 3),
            7 to stringResource(R.string.settings_trash_retention_days_recommended, 7),
            30 to stringResource(R.string.settings_trash_retention_days, 30)
        ).forEach { (days, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.setTrashRetentionDays(days) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = trashRetentionDays == days,
                    onClick = { vm.setTrashRetentionDays(days) }
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_trash_current_items_title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = stringResource(R.string.settings_trash_current_items_desc, trashItems.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trashItems.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onShowEmptyTrashConfirmDialog() },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(stringResource(R.string.settings_trash_empty))
                    }
                }
                FilledTonalButton(
                    onClick = { onShowTrashDialog() }
                ) {
                    Text(stringResource(R.string.settings_trash_open))
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
        Text(
            text = stringResource(R.string.settings_trash_disabled_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        )
    }

    // 모든 파일 관리 권한 (저장소)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
        val isAllFilesGranted = android.os.Environment.isExternalStorageManager()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    try {
                        val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = android.net.Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        context.startActivity(intent)
                    }
                }
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_all_files_access_title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                )
                Text(
                    stringResource(if (isAllFilesGranted) R.string.settings_all_files_access_granted else R.string.settings_all_files_access_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAllFilesGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            Icon(
                imageVector = if (isAllFilesGranted) Icons.Default.CheckCircle else Icons.Default.Security,
                contentDescription = null,
                tint = if (isAllFilesGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

