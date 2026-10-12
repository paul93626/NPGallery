package com.np.gallery.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.np.gallery.R
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.theme.ThemePalette
import kotlin.math.roundToInt

/**
 * 1. 일반 (General) - 테마 & 앱 내 배경화면 섹션 콘텐츠
 */
@Composable
internal fun GeneralSection(
    vm: GalleryViewModel,
    onShowDiyPaletteDialog: () -> Unit
) {
    val themePalette by vm.appearance.themePalette.collectAsStateWithLifecycle()
    val appBackgroundUri by vm.appearance.appBackgroundUri.collectAsStateWithLifecycle()
    val appBackgroundAlpha by vm.appearance.appBackgroundAlpha.collectAsStateWithLifecycle()
    val folderCardAlpha by vm.appearance.folderCardAlpha.collectAsStateWithLifecycle()
    val customPalettes by vm.appearance.customPalettes.collectAsStateWithLifecycle()
    val activeCustomPalette by vm.appearance.activeCustomPalette.collectAsStateWithLifecycle()
    val backgroundResetMessage = stringResource(R.string.settings_general_background_reset_toast)

    val reduceMotion by vm.appearance.reduceMotion.collectAsStateWithLifecycle()
    val opaque by vm.appearance.opaqueSurfaces.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.reduce_motion), modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = reduceMotion, onCheckedChange = vm.appearance::setReduceMotion)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.opaque_surfaces), modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = opaque, onCheckedChange = vm.appearance::setOpaqueSurfaces)
    }
    Text(stringResource(R.string.accessibility_visual_hint), style = MaterialTheme.typography.bodySmall)
    HorizontalDivider(Modifier.padding(vertical = 12.dp))

    Text(
        text = stringResource(R.string.settings_general_palette_title),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        text = stringResource(R.string.settings_general_palette_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
    )

    // 콤팩트 가로 스크롤 칩바 (10종 프리셋 + 커스텀 + DIY 추가)
    val isCustomActive = activeCustomPalette != null
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // 10종 프리셋 칩
        items(ThemePalette.values().filter { it != ThemePalette.SYSTEM_DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }) { palette ->
            val isSelected = !isCustomActive && palette == themePalette
            PaletteChip(
                previewPrimary = palette.previewPrimary,
                previewSecondary = palette.previewSecondary,
                previewBackground = palette.previewBackground,
                label = stringResource(palette.titleRes),
                isSelected = isSelected,
                onClick = { vm.appearance.setThemePalette(palette) }
            )
        }
        // 커스텀 DIY 팔레트 칩들
        items(customPalettes) { custom ->
            val isSelected = isCustomActive && activeCustomPalette?.id == custom.id
            PaletteChip(
                previewPrimary = custom.previewPrimary,
                previewSecondary = custom.previewSecondary,
                previewBackground = custom.previewBackground,
                label = custom.title,
                isSelected = isSelected,
                onClick = { vm.appearance.setCustomPalette(custom) },
                onLongClick = { vm.appearance.deleteCustomPalette(custom.id) }
            )
        }
        // "+ DIY" 추가 칩
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onShowDiyPaletteDialog() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.settings_general_cd_add_diy_palette),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "DIY",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    // 선택된 팔레트 상세 카드 (AnimatedVisibility 확장)
    val selectedPaletteTitle: String
    val selectedPaletteSubtitle: String
    if (isCustomActive && activeCustomPalette != null) {
        selectedPaletteTitle = activeCustomPalette!!.title
        selectedPaletteSubtitle = stringResource(R.string.settings_general_diy_palette_subtitle)
    } else {
        selectedPaletteTitle = stringResource(themePalette.titleRes)
        selectedPaletteSubtitle = stringResource(themePalette.subtitleRes)
    }
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 컬러 스와치
                val swatchPrimary = if (isCustomActive) activeCustomPalette!!.previewPrimary else themePalette.previewPrimary
                val swatchSecondary = if (isCustomActive) activeCustomPalette!!.previewSecondary else themePalette.previewSecondary
                val swatchBg = if (isCustomActive) activeCustomPalette!!.previewBackground else themePalette.previewBackground
                Row(horizontalArrangement = Arrangement.spacedBy((-5).dp)) {
                    Surface(shape = CircleShape, color = swatchPrimary, modifier = Modifier.size(22.dp)) {}
                    Surface(shape = CircleShape, color = swatchSecondary, modifier = Modifier.size(18.dp)) {}
                    Surface(shape = CircleShape, color = swatchBg, modifier = Modifier.size(14.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)) {}
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = selectedPaletteTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = selectedPaletteSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

    // QP Gallery 시그니처: 앱 내 커스텀 배경화면 설정
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Wallpaper,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.settings_general_app_background_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
    }

    Text(
        text = stringResource(R.string.settings_general_app_background_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
    )

    if (appBackgroundUri != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = appBackgroundUri,
                contentDescription = stringResource(R.string.settings_general_cd_background_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_general_overlay_alpha, (appBackgroundAlpha * 100).roundToInt()),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Slider(
                    value = appBackgroundAlpha,
                    onValueChange = { vm.appearance.setAppBackgroundAlpha(it) },
                    valueRange = 0.05f..0.70f,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        OutlinedButton(
            onClick = {
                vm.appearance.clearAppBackground()
                vm.showMessage(backgroundResetMessage)
            },
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.settings_general_background_reset))
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        stringResource(R.string.settings_general_default_background_active),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        stringResource(R.string.settings_general_default_background_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )

    Text(
        text = stringResource(R.string.settings_general_folder_alpha_title),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        text = stringResource(R.string.settings_general_folder_alpha_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
    )

    val currentTransparency = ((1.0f - folderCardAlpha) * 100).roundToInt().coerceIn(0, 80)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.settings_general_transparency_value, currentTransparency),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.width(90.dp)
        )
        Slider(
            value = currentTransparency.toFloat(),
            onValueChange = { transVal ->
                val alpha = (1.0f - (transVal / 100f)).coerceIn(0.2f, 1.0f)
                vm.appearance.setFolderCardAlpha(alpha)
            },
            valueRange = 0f..80f,
            modifier = Modifier.weight(1f)
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.settings_general_transparency_min),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.settings_general_transparency_max),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

