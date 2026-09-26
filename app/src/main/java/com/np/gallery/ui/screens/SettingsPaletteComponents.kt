package com.np.gallery.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.np.gallery.R
import com.np.gallery.model.CustomPalette
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 콤팩트 가로 스크롤 팔레트 칩
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PaletteChip(
    previewPrimary: Color,
    previewSecondary: Color,
    previewBackground: Color,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val borderWidth = if (isSelected) 2.dp else 1.dp
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // 3구 컬러 스와치 (Primary, Secondary, Background)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-4).dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = previewPrimary,
                    modifier = Modifier
                        .size(18.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                ) {}
                Surface(
                    shape = CircleShape,
                    color = previewSecondary,
                    modifier = Modifier
                        .size(14.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                ) {}
                Surface(
                    shape = CircleShape,
                    color = previewBackground,
                    modifier = Modifier
                        .size(11.dp)
                        .border(1.dp, Color.Gray.copy(alpha = 0.5f), CircleShape)
                ) {}
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * 원형 컬러휠 및 명도 슬라이더 컴포저블
 */
@Composable
private fun ColorWheelPicker(
    hue: Float,
    saturation: Float,
    value: Float,
    onHsvChanged: (h: Float, s: Float, v: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val hsvColors = remember {
        listOf(
            Color.Red, Color.Yellow, Color.Green,
            Color.Cyan, Color.Blue, Color.Magenta, Color.Red
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // 원형 컬러휠 Canvas
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(190.dp)
                .padding(6.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(value) {
                        fun updatePosition(pos: Offset) {
                            val cx = size.width.toFloat() / 2f
                            val cy = size.height.toFloat() / 2f
                            val radius = minOf(size.width, size.height).toFloat() / 2f
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat().coerceAtMost(radius)
                            val sat = (dist / radius).coerceIn(0f, 1f)
                            val angleRad = atan2(dy.toDouble(), dx.toDouble())
                            var deg = Math.toDegrees(angleRad).toFloat()
                            if (deg < 0f) deg += 360f
                            onHsvChanged(deg, sat, value)
                        }

                        detectTapGestures { offset ->
                            updatePosition(offset)
                        }
                    }
                    .pointerInput(value) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cx = size.width.toFloat() / 2f
                            val cy = size.height.toFloat() / 2f
                            val radius = minOf(size.width, size.height).toFloat() / 2f
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val dist = sqrt((dx * dx + dy * dy).toDouble()).toFloat().coerceAtMost(radius)
                            val sat = (dist / radius).coerceIn(0f, 1f)
                            val angleRad = atan2(dy.toDouble(), dx.toDouble())
                            var deg = Math.toDegrees(angleRad).toFloat()
                            if (deg < 0f) deg += 360f
                            onHsvChanged(deg, sat, value)
                        }
                    }
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension / 2f

                // 1. 색상(Hue) 스윕 그라디언트
                drawCircle(
                    brush = Brush.sweepGradient(hsvColors, center = Offset(cx, cy)),
                    radius = radius,
                    center = Offset(cx, cy)
                )

                // 2. 채도(Saturation) 방사형 그라디언트 (중심 흰색 -> 외곽 투명)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                        center = Offset(cx, cy),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )

                // 3. 명도(Value) 어두움 오버레이
                if (value < 1f) {
                    drawCircle(
                        color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 1f)),
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                }

                // 4. 외곽 테두리
                drawCircle(
                    color = Color.Gray.copy(alpha = 0.4f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // 5. 선택 인디케이터 (Indicator)
                val rad = Math.toRadians(hue.toDouble())
                val indicatorDist = radius * saturation
                val ix = cx + (cos(rad) * indicatorDist).toFloat()
                val iy = cy + (sin(rad) * indicatorDist).toFloat()
                val currentColor = CustomPalette.hsvToColor(hue, saturation, value)

                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(ix, iy),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = currentColor,
                    radius = 7.dp.toPx(),
                    center = Offset(ix, iy)
                )
            }
        }

        // 명도(밝기) 슬라이더
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Text(
                stringResource(R.string.settings_diy_brightness),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(32.dp)
            )
            Slider(
                value = value,
                onValueChange = { onHsvChanged(hue, saturation, it) },
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(36.dp)
            )
        }
    }
}

/**
 * DIY 커스텀 팔레트 생성 다이얼로그 (컬러휠 및 HEX 입력 완벽 지원)
 */
@Composable
internal fun DiyPaletteDialog(
    onDismiss: () -> Unit,
    onConfirm: (CustomPalette) -> Unit
) {
    val defaultTitle = stringResource(R.string.settings_diy_default_title)
    val fallbackTitle = stringResource(R.string.settings_diy_fallback_title)
    var title by remember { mutableStateOf(defaultTitle) }
    var primaryHex by remember { mutableStateOf("#2563EB") }
    var secondaryHex by remember { mutableStateOf("#38BDF8") }
    var bgHex by remember { mutableStateOf("#F0F7FF") }
    var isDark by remember { mutableStateOf(false) }

    // 0: 주요 색상(Primary), 1: 보조 색상(Secondary), 2: 배경 색상(Background)
    var selectedTargetTab by remember { mutableStateOf(0) }

    val currentHex = when (selectedTargetTab) {
        0 -> primaryHex
        1 -> secondaryHex
        else -> bgHex
    }

    var hsv by remember(selectedTargetTab) {
        val initialColor = CustomPalette.parseHexColor(currentHex)
        mutableStateOf(CustomPalette.colorToHsv(initialColor))
    }

    fun updateCurrentColorFromHsv(h: Float, s: Float, v: Float) {
        hsv = floatArrayOf(h, s, v)
        val newColor = CustomPalette.hsvToColor(h, s, v)
        val hex = CustomPalette.colorToHex(newColor)
        when (selectedTargetTab) {
            0 -> primaryHex = hex
            1 -> secondaryHex = hex
            2 -> {
                bgHex = hex
                val lum = CustomPalette.luminance(newColor)
                if (lum < 0.25f) isDark = true else if (lum > 0.75f) isDark = false
            }
        }
    }

    fun updateCurrentColorFromHex(input: String) {
        when (selectedTargetTab) {
            0 -> primaryHex = input
            1 -> secondaryHex = input
            2 -> {
                bgHex = input
                val c = CustomPalette.parseHexColor(input)
                val lum = CustomPalette.luminance(c)
                if (lum < 0.25f) isDark = true else if (lum > 0.75f) isDark = false
            }
        }
        val clean = input.trim()
        if ((clean.length == 7 && clean.startsWith("#")) || clean.length == 6) {
            try {
                val c = CustomPalette.parseHexColor(clean)
                hsv = CustomPalette.colorToHsv(c)
            } catch (_: Exception) {}
        }
    }

    val presetPrimaries = listOf("#2563EB", "#7C3AED", "#16A34A", "#EA580C", "#DB2777", "#D97706", "#0284C7", "#10B981")
    val presetSecondaries = listOf("#38BDF8", "#A78BFA", "#4ADE80", "#FB923C", "#F472B6", "#FBBF24", "#38BDF8", "#34D399")
    val presetBackgrounds = listOf("#FFFFFF", "#FAF7F2", "#F0F7FF", "#F8FAFC", "#0F172A", "#18181B", "#000000")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.settings_diy_dialog_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. 실시간 미리보기 카드
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = CustomPalette.parseHexColor(bgHex)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = CustomPalette.parseHexColor(primaryHex),
                                modifier = Modifier.size(24.dp)
                            ) {}
                            Surface(
                                shape = CircleShape,
                                color = CustomPalette.parseHexColor(secondaryHex),
                                modifier = Modifier.size(20.dp)
                            ) {}
                            Text(
                                text = title.ifBlank { stringResource(R.string.settings_diy_palette_name) },
                                fontWeight = FontWeight.Bold,
                                color = CustomPalette.parseHexColor(primaryHex)
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_diy_preview_desc),
                            fontSize = 12.sp,
                            color = if (isDark) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.7f)
                        )
                    }
                }

                // 2. 팔레트 이름 입력
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.settings_diy_palette_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 3. 색상 선택 대상 탭 (Primary / Secondary / Background)
                TabRow(selectedTabIndex = selectedTargetTab) {
                    Tab(
                        selected = selectedTargetTab == 0,
                        onClick = { selectedTargetTab = 0 },
                        text = { Text(stringResource(R.string.settings_diy_tab_primary), fontSize = 12.sp, fontWeight = if (selectedTargetTab == 0) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = selectedTargetTab == 1,
                        onClick = { selectedTargetTab = 1 },
                        text = { Text(stringResource(R.string.settings_diy_tab_secondary), fontSize = 12.sp, fontWeight = if (selectedTargetTab == 1) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = selectedTargetTab == 2,
                        onClick = { selectedTargetTab = 2 },
                        text = { Text(stringResource(R.string.settings_diy_tab_background), fontSize = 12.sp, fontWeight = if (selectedTargetTab == 2) FontWeight.Bold else FontWeight.Normal) }
                    )
                }

                // 4. HEX 코드 직접 입력 및 스와치 표시
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = currentHex,
                        onValueChange = { updateCurrentColorFromHex(it) },
                        label = { Text(stringResource(R.string.settings_diy_hex_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = CustomPalette.parseHexColor(currentHex),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(44.dp)
                    ) {}
                }

                // 5. 원형 컬러휠 (Color Wheel) 및 밝기 슬라이더
                Text(
                    stringResource(R.string.settings_diy_color_wheel_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                ColorWheelPicker(
                    hue = hsv[0],
                    saturation = hsv[1],
                    value = hsv[2],
                    onHsvChanged = { h, s, v ->
                        updateCurrentColorFromHsv(h, s, v)
                    }
                )

                // 6. 추천 프리셋 색상 (원터치 빠른 선택)
                Text(
                    stringResource(R.string.settings_diy_presets),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val currentPresets = when (selectedTargetTab) {
                    0 -> presetPrimaries
                    1 -> presetSecondaries
                    else -> presetBackgrounds
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    currentPresets.forEach { hex ->
                        Surface(
                            shape = CircleShape,
                            color = CustomPalette.parseHexColor(hex),
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { updateCurrentColorFromHex(hex) }
                                .border(
                                    if (currentHex.equals(hex, ignoreCase = true)) 2.dp else 0.5.dp,
                                    if (currentHex.equals(hex, ignoreCase = true)) MaterialTheme.colorScheme.primary else Color.Gray,
                                    CircleShape
                                )
                        ) {}
                    }
                }

                // 7. 다크 모드 스위치
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.settings_diy_dark_base_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.settings_diy_dark_base_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = isDark,
                        onCheckedChange = { isDark = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val newPalette = CustomPalette(
                        id = "diy_${UUID.randomUUID().toString().take(8)}",
                        title = title.ifBlank { fallbackTitle },
                        primaryColorHex = primaryHex.ifBlank { "#2563EB" },
                        secondaryColorHex = secondaryHex.ifBlank { "#38BDF8" },
                        backgroundColorHex = bgHex.ifBlank { "#F0F7FF" },
                        isDark = isDark
                    )
                    onConfirm(newPalette)
                }
            ) {
                Text(stringResource(R.string.settings_diy_add_palette), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
