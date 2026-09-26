package com.np.gallery.ui.screens

import android.widget.Toast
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsState()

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
                text = if (hasHiddenPassword) "숨김 모드 PIN 설정됨" else "PIN 미설정",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (hasHiddenPassword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hasHiddenPassword)
                    "이 앱에서 숨김 모드를 켤 때마다 PIN 인증이 필요합니다. 파일 자체는 암호화되지 않아 파일 관리자·PC에서는 보일 수 있습니다."
                else
                    "PIN을 설정하면 이 앱에서 숨김 사진을 표시할 때 PIN을 묻습니다. 파일을 암호화하지는 않습니다.",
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
                Text("비밀번호 변경")
            }
            OutlinedButton(
                onClick = { onShowRemovePasswordDialog() },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("비밀번호 해제")
            }
        }
    } else {
        FilledTonalButton(
            onClick = { onShowCreatePasswordDialog() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("숨김 모드 비밀번호 생성")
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
    val trashEnabled by vm.trashEnabled.collectAsState()
    val trashRetentionDays by vm.trashRetentionDays.collectAsState()
    val trashItems by vm.trashItems.collectAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "휴지통 사용",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                "미디어 삭제 시 기기에서 바로 지우지 않고 휴지통에 보관합니다.",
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
            text = "휴지통 보관 기간",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "보관 기간이 지난 항목은 휴지통에서 자동으로 영구 삭제됩니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
        )

        listOf(
            1 to "1일",
            3 to "3일",
            7 to "7일 (권장)",
            30 to "30일"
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
                    text = "현재 휴지통 항목",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "${trashItems.size}개의 미디어가 보관 중입니다.",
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
                        Text("비우기")
                    }
                }
                FilledTonalButton(
                    onClick = { onShowTrashDialog() }
                ) {
                    Text("휴지통 열기")
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
        Text(
            text = "※ 휴지통이 꺼져 있을 때는 미디어 삭제 시 확인 창을 거친 후 복구할 수 없이 기기에서 즉시 영구 삭제됩니다.",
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
                    "모든 파일 관리 권한 (저장소)",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                )
                Text(
                    if (isAllFilesGranted) "허용됨 (폴더 이동/삭제/휴지통 원활히 작동)" else "권한 필요 (탭하여 설정에서 허용)",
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
