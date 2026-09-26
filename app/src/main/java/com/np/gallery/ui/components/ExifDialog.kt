package com.np.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Iso
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.np.gallery.R
import com.np.gallery.model.MediaDetails

@Composable
fun ExifDialog(
    details: MediaDetails,
    onDismissRequest: () -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // 다이얼로그 헤더
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.viewer_exif_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // 스크롤 내용
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 섹션 1: 파일 정보
                    Text(
                        text = stringResource(R.string.viewer_exif_basic),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )

                    ExifInfoRow(
                        icon = Icons.Default.Description,
                        label = stringResource(R.string.viewer_exif_file_name),
                        value = details.displayName
                    )

                    ExifInfoRow(
                        icon = Icons.Default.Folder,
                        label = stringResource(R.string.viewer_exif_path),
                        value = details.path
                    )

                    ExifInfoRow(
                        icon = Icons.Default.CalendarToday,
                        label = stringResource(R.string.viewer_exif_date_taken),
                        value = details.formattedDate
                    )

                    ExifInfoRow(
                        icon = Icons.Default.Image,
                        label = stringResource(R.string.viewer_exif_resolution),
                        value = details.resolution
                    )

                    ExifInfoRow(
                        icon = Icons.Default.ViewInAr,
                        label = stringResource(R.string.viewer_exif_file_size),
                        value = details.formattedSize
                    )

                    ExifInfoRow(
                        icon = Icons.Default.Description,
                        label = stringResource(R.string.viewer_exif_file_type),
                        value = details.mimeType
                    )

                    // 섹션 2: 카메라 & 촬영 정보 (있는 경우)
                    val hasCameraInfo = details.cameraModel != null ||
                            details.cameraMake != null ||
                            details.aperture != null ||
                            details.shutterSpeed != null ||
                            details.iso != null ||
                            details.focalLength != null

                    if (hasCameraInfo) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        Text(
                            text = stringResource(R.string.viewer_exif_camera_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )

                        val deviceText = listOfNotNull(details.cameraMake, details.cameraModel)
                            .distinct()
                            .joinToString(" ")
                        if (deviceText.isNotBlank()) {
                            ExifInfoRow(
                                icon = Icons.Default.CameraAlt,
                                label = stringResource(R.string.viewer_exif_device),
                                value = deviceText
                            )
                        }

                        val aperture = details.aperture
                        if (aperture != null) {
                            ExifInfoRow(
                                icon = Icons.Default.ShutterSpeed,
                                label = stringResource(R.string.viewer_exif_aperture),
                                value = aperture
                            )
                        }

                        val shutter = details.shutterSpeed
                        if (shutter != null) {
                            ExifInfoRow(
                                icon = Icons.Default.ShutterSpeed,
                                label = stringResource(R.string.viewer_exif_shutter),
                                value = shutter
                            )
                        }

                        val isoVal = details.iso
                        if (isoVal != null) {
                            ExifInfoRow(
                                icon = Icons.Default.Iso,
                                label = stringResource(R.string.viewer_exif_iso),
                                value = isoVal
                            )
                        }

                        val focal = details.focalLength
                        if (focal != null) {
                            ExifInfoRow(
                                icon = Icons.Default.Straighten,
                                label = stringResource(R.string.viewer_exif_focal),
                                value = focal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 하단 닫기 버튼
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    TextButton(onClick = onDismissRequest) {
                        Text(
                            text = stringResource(R.string.close),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExifInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
