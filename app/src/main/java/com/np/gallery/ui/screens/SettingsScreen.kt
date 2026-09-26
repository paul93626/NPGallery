package com.np.gallery.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.np.gallery.model.CustomPalette
import com.np.gallery.model.MediaItem
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.components.AutoResizeText
import com.np.gallery.ui.components.ChangePasswordDialog
import com.np.gallery.ui.components.CreatePasswordDialog
import com.np.gallery.ui.components.ThemePaletteCard
import com.np.gallery.ui.components.TrashDialog
import com.np.gallery.ui.components.VerifyPasswordDialog
import com.np.gallery.ui.components.WallpaperPreviewDialog
import com.np.gallery.ui.theme.ThemePalette
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Add
import java.util.UUID
import java.util.Locale
import kotlin.math.roundToInt

/**
 * QP Gallery(QuickPic) 아키텍처 기반 아코디언 드롭다운 설정 화면
 * 7대 기능 섹션 (터치 시 아래로 부드럽게 펼쳐짐):
 * 1. 일반 (테마 팔레트 10종, 갤러리 앱 내 커스텀 배경화면)
 * 2. 폴더별 (미디어 라이브러리 재스캔, 숨김 및 제외 폴더 관리)
 * 3. 보기 (날짜별 그룹화, 배지 표시)
 * 4. 보안 (숨김 모드 비밀번호 설정/변경/해제)
 * 5. 슬라이드 쇼 (재생 간격 설정)
 * 6. 캐시 설정 (썸네일/디스크 캐시 용량 확인 및 비우기)
 * 7. 이 프로그램은... (QuickPic 철학 계승, 오프라인 보안 및 64비트 아키텍처 안내)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    vm: GalleryViewModel = viewModel()
) {
    val context = LocalContext.current
    val themePalette by vm.themePalette.collectAsState()
    val groupByDate by vm.groupByDate.collectAsState()
    val slideshowInterval by vm.slideshowIntervalSeconds.collectAsState()
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsState()
    val trashEnabled by vm.trashEnabled.collectAsState()
    val trashRetentionDays by vm.trashRetentionDays.collectAsState()
    val trashItems by vm.trashItems.collectAsState()
    val appBackgroundUri by vm.appBackgroundUri.collectAsState()
    val appBackgroundAlpha by vm.appBackgroundAlpha.collectAsState()
    val folderCardAlpha by vm.folderCardAlpha.collectAsState()
    val allItems by vm.items.collectAsState()

    val customPalettes by vm.customPalettes.collectAsState()
    val activeCustomPalette by vm.activeCustomPalette.collectAsState()

    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    var showCreatePasswordDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showRemovePasswordDialog by remember { mutableStateOf(false) }
    var showTrashDialog by remember { mutableStateOf(false) }
    var showEmptyTrashConfirmDialog by remember { mutableStateOf(false) }
    var showDiyPaletteDialog by remember { mutableStateOf(false) }

    // 각 섹션의 펼침 상태 관리 (독립 토글)
    var expandedSections by remember { mutableStateOf(setOf<String>()) }
    fun toggleSection(id: String) {
        expandedSections = if (expandedSections.contains(id)) {
            expandedSections - id
        } else {
            expandedSections + id
        }
    }

    LaunchedEffect(Unit, expandedSections.contains("cache")) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val size = vm.getDiskCacheSize()
            cacheSizeBytes = size
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "설정",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로가기")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // ==========================================
            // 1. 일반 (General) - 테마 & 앱 내 배경화면
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Tune,
                title = "일반",
                subtitle = "${themePalette.title} • 갤러리 배경화면",
                isExpanded = expandedSections.contains("general"),
                onToggle = { toggleSection("general") }
            ) {
                Text(
                    text = "테마 팔레트",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "선택한 팔레트가 상단 상태바부터 앱 전체에 즉시 반영됩니다.",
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
                    items(ThemePalette.values().toList()) { palette ->
                        val isSelected = !isCustomActive && palette == themePalette
                        PaletteChip(
                            previewPrimary = palette.previewPrimary,
                            previewSecondary = palette.previewSecondary,
                            previewBackground = palette.previewBackground,
                            label = palette.title,
                            isSelected = isSelected,
                            onClick = { vm.setThemePalette(palette) }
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
                            onClick = { vm.setCustomPalette(custom) },
                            onLongClick = { vm.deleteCustomPalette(custom.id) }
                        )
                    }
                    // "+ DIY" 추가 칩
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { showDiyPaletteDialog = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "DIY 팔레트 추가",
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
                    selectedPaletteSubtitle = "DIY 커스텀 팔레트 • 길게 눌러 삭제"
                } else {
                    selectedPaletteTitle = themePalette.title
                    selectedPaletteSubtitle = themePalette.subtitle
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
                        text = "갤러리 앱 내 배경화면",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = "QuickPic의 인기 기능: 갤러리 메인 화면 뒷배경으로 표시할 커스텀 사진을 설정합니다.",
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
                            contentDescription = "배경화면 미리보기",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "투명도 오버레이: ${(appBackgroundAlpha * 100).roundToInt()}%",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Slider(
                                value = appBackgroundAlpha,
                                onValueChange = { vm.setAppBackgroundAlpha(it) },
                                valueRange = 0.05f..0.70f,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            vm.clearAppBackground()
                            Toast.makeText(context, "배경화면이 기본값으로 초기화되었습니다.", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("기본으로 돌리기")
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
                                    "현재 기본 배경화면 적용 중",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "사진 뷰어 메뉴의 [배경화면] 옵션에서 원하는 사진을 앱 배경으로 설정할 수 있습니다.",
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
                    text = "폴더 썸네일 투명도",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "갤러리 배경화면이 비치도록 폴더 썸네일(그리드 커버 사진)의 투명도를 조절합니다. 내리면 불투명(선명), 올리면 투명(배경 비침)해집니다.",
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
                        text = "투명도: ${currentTransparency}%",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.width(90.dp)
                    )
                    Slider(
                        value = currentTransparency.toFloat(),
                        onValueChange = { transVal ->
                            val alpha = (1.0f - (transVal / 100f)).coerceIn(0.2f, 1.0f)
                            vm.setFolderCardAlpha(alpha)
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
                        text = "0% (기본 • 불투명)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "80% (투명 • 배경 비침)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ==========================================
            // 2. 폴더별 (Folders) - 스캔 및 관리
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.FolderSpecial,
                title = "폴더별",
                subtitle = "미디어 라이브러리 새로고침 및 숨김 폴더",
                isExpanded = expandedSections.contains("folders"),
                onToggle = { toggleSection("folders") }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            vm.load()
                            Toast.makeText(context, "미디어 라이브러리를 다시 스캔했습니다.", Toast.LENGTH_SHORT).show()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "미디어 라이브러리 전체 새로고침",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            "기기 내 새로 추가되거나 삭제된 사진/동영상을 즉시 동기화합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Text(
                    text = "폴더 숨김(.nomedia) 관리",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "갤러리 또는 탐색기에서 폴더를 길게 누르면 해당 폴더를 숨기거나 숨김 해제할 수 있습니다. 숨겨진 폴더는 우측 상단 더보기(⋮) 메뉴에서 비밀번호 인증 후 확인할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // ==========================================
            // 3. 보기 (Display) - 표시 및 그룹화
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Visibility,
                title = "보기",
                subtitle = "날짜별 그룹화 (${if (groupByDate) "켜짐" else "꺼짐"})",
                isExpanded = expandedSections.contains("display"),
                onToggle = { toggleSection("display") }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "날짜별 그룹화",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            "전체 사진 및 앨범 내에서 '오늘', '어제', 월별 헤더로 그룹화합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = groupByDate,
                        onCheckedChange = { vm.setGroupByDate(it) }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Text(
                    text = "동영상 재생 시간 배지",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "동영상 파일 썸네일 우측 하단에 재생 시간(예: 01:25)을 항상 표시합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ==========================================
            // 4. 보안 (Security) - 숨김 모드 비밀번호
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Security,
                title = "보안",
                subtitle = if (hasHiddenPassword) "숨김 모드 PIN 설정됨" else "PIN 미설정",
                isExpanded = expandedSections.contains("security"),
                onToggle = { toggleSection("security") }
            ) {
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
                            onClick = { showChangePasswordDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("비밀번호 변경")
                        }
                        OutlinedButton(
                            onClick = { showRemovePasswordDialog = true },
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
                        onClick = { showCreatePasswordDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("숨김 모드 비밀번호 생성")
                    }
                }
            }

            // ==========================================
            // 5. 휴지통 (Recycle Bin) - 이동/보관/자동삭제
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Delete,
                title = "휴지통",
                subtitle = if (trashEnabled) "켜짐 (${trashRetentionDays}일 보관 • ${trashItems.size}개 항목)" else "꺼짐 (즉시 영구 삭제)",
                isExpanded = expandedSections.contains("trash"),
                onToggle = { toggleSection("trash") }
            ) {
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
                                    onClick = { showEmptyTrashConfirmDialog = true },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("비우기")
                                }
                            }
                            FilledTonalButton(
                                onClick = { showTrashDialog = true }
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

            // ==========================================
            // 6. 슬라이드 쇼 (Slideshow)
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Slideshow,
                title = "슬라이드 쇼",
                subtitle = "${slideshowInterval}초 간격 재생",
                isExpanded = expandedSections.contains("slideshow"),
                onToggle = { toggleSection("slideshow") }
            ) {
                Text(
                    text = "사진 전환 간격",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "미디어 뷰어에서 슬라이드쇼 실행 시 사진이 자동으로 전환되는 시간입니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                listOf(
                    2 to "2초",
                    3 to "3초 (권장 기본값)",
                    5 to "5초"
                ).forEach { (sec, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.setSlideshowIntervalSeconds(sec) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = slideshowInterval == sec,
                            onClick = { vm.setSlideshowIntervalSeconds(sec) }
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            // ==========================================
            // 6. 캐시 설정 (Cache)
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.CleaningServices,
                title = "캐시 설정",
                subtitle = "디스크 캐시: ${formatFileSize(cacheSizeBytes)}",
                isExpanded = expandedSections.contains("cache"),
                onToggle = { toggleSection("cache") }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "디스크 캐시 사용량",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = formatFileSize(cacheSizeBytes),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        )
                        Text(
                            "고속 로딩을 위한 이미지/동영상 썸네일 캐시입니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            vm.clearDiskCache {
                                cacheSizeBytes = vm.getDiskCacheSize()
                                Toast.makeText(context, "캐시가 깨끗이 비워졌습니다.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("캐시 비우기")
                    }
                }
            }

            // ==========================================
            // 7. 업데이트 및 앱 정보 (About)
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Info,
                title = "이 프로그램은...",
                subtitle = "NP Gallery v1.2.0 • 오프라인 전용 갤러리",
                isExpanded = expandedSections.contains("about"),
                onToggle = { toggleSection("about") }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("NP", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            "NP Gallery v1.2.0",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "QuickPic 철학을 계승한 초경량 오프라인 갤러리",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "• 100% 프라이버시 보호: 인터넷 통신 권한(INTERNET)이 전혀 없는 완전한 오프라인 전용 앱입니다. 사진이나 메타데이터가 외부 서버로 절대 전송되지 않습니다.\n\n" +
                            "• 초경량 & 고성능: 64비트 네이티브 렌더링(arm64-v8a)과 메모리 캐싱으로 수천 장의 고용량 사진도 딜레이 없이 쾌적하게 탐색합니다.\n\n" +
                            "• 강력한 폴더 트리: 실제 파일시스템 물리 디렉토리 계층 탐색(파일관리자+ 스타일)을 완벽 지원합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }

    // 휴지통 전용 관리 다이얼로그
    if (showTrashDialog) {
        TrashDialog(
            vm = vm,
            onDismiss = { showTrashDialog = false }
        )
    }

    // 휴지통 전체 비우기 확인 다이얼로그
    if (showEmptyTrashConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirmDialog = false },
            title = { Text("휴지통 비우기", fontWeight = FontWeight.Bold) },
            text = {
                Text("휴지통에 보관된 ${trashItems.size}개의 항목을 영구적으로 삭제하시겠습니까?\n이 작업은 되돌릴 수 없습니다.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashConfirmDialog = false
                        vm.emptyTrash()
                        Toast.makeText(context, "휴지통을 모두 비웠습니다.", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("비우기", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirmDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    // 비밀번호 생성 다이얼로그
    if (showCreatePasswordDialog) {
        CreatePasswordDialog(
            onDismissRequest = { showCreatePasswordDialog = false },
            onPasswordCreated = { hash ->
                vm.setHiddenPassword(hash)
                showCreatePasswordDialog = false
                Toast.makeText(context, "숨김 모드 비밀번호가 설정되었습니다.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 비밀번호 변경 다이얼로그
    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            correctHash = vm.getHiddenPasswordHash(),
            onDismissRequest = { showChangePasswordDialog = false },
            onPasswordChanged = { newHash ->
                vm.setHiddenPassword(newHash)
                showChangePasswordDialog = false
                Toast.makeText(context, "비밀번호가 성공적으로 변경되었습니다.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 비밀번호 해제 검증 다이얼로그
    if (showRemovePasswordDialog) {
        VerifyPasswordDialog(
            correctHash = vm.getHiddenPasswordHash() ?: "",
            onUpgradeHash = vm::setHiddenPassword,
            onDismissRequest = { showRemovePasswordDialog = false },
            onSuccess = {
                vm.removeHiddenPassword()
                showRemovePasswordDialog = false
                Toast.makeText(context, "숨김 모드 비밀번호가 해제되었습니다.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // DIY 커스텀 팔레트 생성 다이얼로그
    if (showDiyPaletteDialog) {
        DiyPaletteDialog(
            onDismiss = { showDiyPaletteDialog = false },
            onConfirm = { palette ->
                vm.addCustomPalette(palette)
                showDiyPaletteDialog = false
            }
        )
    }
}

/**
 * 터치 시 아래로 부드럽게 펼쳐지는 아코디언 설정 섹션 카드
 */
@Composable
private fun ExpandableSettingsSection(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isExpanded) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isExpanded) 2.dp else 0.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val rotation by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    label = "expand_rotation"
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "접기" else "펼치기",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(rotation)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.padding(bottom = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    content()
                }
            }
        }
    }
}

/**
 * 인앱 사진 선택기용 폴더 데이터 클래스
 */
private data class PickerFolder(
    val name: String,
    val coverUri: Uri?,
    val count: Int,
    val photos: List<MediaItem>,
    val isHidden: Boolean = false
)

/**
 * 인앱 사진 선택기 다이얼로그 (폴더/앨범별 구분 탐색 및 전체 사진 탐색, 숨김 폴더 접근 지원)
 * - 1단계: 2열 폴더(앨범) 카드 그리드 + 상단 필터 칩: [📁 폴더별], [🔒 숨김 폴더], [🖼️ 전체 사진]
 * - 2단계: 폴더 터치 시 해당 폴더 내부 사진만 3열 그리드로 표시 (상단 가로 스크롤 폴더 필터 칩 지원)
 * - 숨김 모드 잠금 해제: 상단 눈 아이콘(Visibility) 터치 또는 제목 터치 시 비밀번호(지문/PIN) 검증 후 해제
 */
@Composable
private fun InAppPhotoPickerDialog(
    vm: GalleryViewModel,
    onSelectPhoto: (MediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsState()
    var showHiddenInPicker by remember { mutableStateOf(vm.showHidden.value) }
    var showVerifyPasswordDialog by remember { mutableStateOf(false) }
    var pickerPhotos by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoadingPhotos by remember { mutableStateOf(true) }

    LaunchedEffect(showHiddenInPicker) {
        isLoadingPhotos = true
        pickerPhotos = vm.getPhotosForPicker(showHiddenInPicker)
        isLoadingPhotos = false
    }

    // 앨범(폴더)별 그룹화 (Camera 폴더 우선, 사진 수 내림차순 정렬)
    val folderList = remember(pickerPhotos) {
        pickerPhotos.groupBy { it.bucketName.ifBlank { "기타" } }
            .map { (bucket, list) ->
                val sample = list.firstOrNull()
                val fPath = if (sample != null) vm.getDirectoryPath(sample) else ""
                val isHidden = list.all { it.isHidden } || vm.isFolderHidden(fPath) || list.any { it.isHidden && vm.isFolderHidden(vm.getDirectoryPath(it)) }
                val coverUri = if (isHidden) {
                    list.maxByOrNull { it.dateTaken }?.uri
                } else {
                    list.filter { !it.isHidden && !vm.isFolderHidden(vm.getDirectoryPath(it)) }.maxByOrNull { it.dateTaken }?.uri
                }
                val count = if (isHidden) list.size else list.count { !it.isHidden && !vm.isFolderHidden(vm.getDirectoryPath(it)) }
                PickerFolder(
                    name = bucket,
                    coverUri = coverUri,
                    count = count,
                    photos = if (isHidden) list else list.filter { !it.isHidden && !vm.isFolderHidden(vm.getDirectoryPath(it)) },
                    isHidden = isHidden
                )
            }
            .filter { it.count > 0 && it.coverUri != null }
            .sortedWith(
                compareByDescending<PickerFolder> { it.name.contains("Camera", ignoreCase = true) }
                    .thenByDescending { it.count }
            )
    }

    val regularFolderList = remember(folderList) {
        folderList.filter { !it.isHidden }
    }

    val hiddenFolderList = remember(folderList) {
        folderList.filter { it.isHidden }
    }

    // null = 폴더 목록 모드, "ALL" = 전체 사진 모드, 특정 폴더명 = 해당 폴더 사진 모드
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    // "FOLDERS" = 일반 폴더 목록, "HIDDEN" = 숨김 폴더 목록
    var folderFilterTab by remember { mutableStateOf("FOLDERS") }

    // 뒤로가기 제스처/버튼 처리: 폴더 사진을 보고 있을 때는 폴더 목록으로 복귀
    BackHandler(enabled = selectedFolder != null) {
        selectedFolder = null
    }

    val currentPhotos = remember(selectedFolder, pickerPhotos, folderList) {
        when (selectedFolder) {
            null -> emptyList()
            "ALL" -> pickerPhotos
            else -> folderList.find { it.name == selectedFolder }?.photos
                ?: pickerPhotos.filter { it.bucketName.ifBlank { "기타" } == selectedFolder }
        }
    }

    fun triggerHiddenUnlock() {
        if (!showHiddenInPicker) {
            if (hasHiddenPassword) {
                showVerifyPasswordDialog = true
            } else {
                showHiddenInPicker = true
                folderFilterTab = "HIDDEN"
                Toast.makeText(context, "숨김 폴더 및 사진이 표시됩니다.", Toast.LENGTH_SHORT).show()
            }
        } else {
            folderFilterTab = "HIDDEN"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                // 상단 헤더 (폴더 목록 모드 vs 폴더 내부 모드)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedFolder != null) {
                        IconButton(
                            onClick = { selectedFolder = null },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "폴더 목록으로 돌아가기",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    // 헤더 제목 클릭 시에도 숨김 모드 잠금 해제 가능
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (selectedFolder == null) {
                                    triggerHiddenUnlock()
                                }
                            }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when (selectedFolder) {
                                    null -> if (folderFilterTab == "HIDDEN") "숨김 폴더 사진 선택" else "배경 사진 선택"
                                    "ALL" -> "전체 사진"
                                    else -> selectedFolder!!
                                },
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            if (showHiddenInPicker && selectedFolder == null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "숨김 해제됨",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = when (selectedFolder) {
                                null -> if (folderFilterTab == "HIDDEN") "${hiddenFolderList.size}개의 숨김 폴더" else "폴더를 선택하거나 전체 사진에서 고를 수 있습니다."
                                else -> "${currentPhotos.size}장의 사진 중 선택"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 숨김 폴더 보기 눈 아이콘 버튼
                    IconButton(
                        onClick = {
                            if (showHiddenInPicker) {
                                showHiddenInPicker = false
                                if (folderFilterTab == "HIDDEN") folderFilterTab = "FOLDERS"
                                Toast.makeText(context, "숨김 파일을 숨겼습니다.", Toast.LENGTH_SHORT).show()
                            } else {
                                triggerHiddenUnlock()
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (showHiddenInPicker) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = if (showHiddenInPicker) "숨김 폴더 숨기기" else "숨김 폴더 표시",
                            tint = if (showHiddenInPicker) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "닫기")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (pickerPhotos.isEmpty() && !isLoadingPhotos) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "갤러리에 사진이 없습니다.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (selectedFolder == null) {
                    // ==========================================
                    // 1단계: 폴더(앨범) 카드 목록 보기 (2열 그리드)
                    // ==========================================
                    // 상단 필터 칩: [📁 폴더별], [🔒 숨김 폴더], [🖼️ 전체 사진]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = folderFilterTab == "FOLDERS",
                            onClick = { folderFilterTab = "FOLDERS" },
                            label = { Text("📁 폴더별 (${regularFolderList.size}개)") }
                        )

                        // 숨김해제 된 상태일 때만 [🔒 숨김 폴더] 칩 노출
                        if (showHiddenInPicker) {
                            FilterChip(
                                selected = folderFilterTab == "HIDDEN",
                                onClick = { folderFilterTab = "HIDDEN" },
                                label = { Text("🔒 숨김 폴더 (${hiddenFolderList.size}개)") }
                            )
                        }

                        FilterChip(
                            selected = false,
                            onClick = { selectedFolder = "ALL" },
                            label = { Text("🖼️ 전체 사진 (${pickerPhotos.size}장)") }
                        )
                    }

                    val displayedFolders = if (folderFilterTab == "HIDDEN") hiddenFolderList else regularFolderList

                    if (folderFilterTab == "HIDDEN" && hiddenFolderList.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Filled.VisibilityOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "숨김 폴더에 사진이 없습니다.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 일반 폴더 모드일 때 맨 앞: 전체 사진 보기 카드
                            if (folderFilterTab != "HIDDEN") {
                                item {
                                    PickerFolderCard(
                                        title = "전체 사진",
                                        countText = "${pickerPhotos.size}장",
                                        coverUri = pickerPhotos.firstOrNull()?.uri,
                                        isAllPhotos = true,
                                        isHidden = false,
                                        onClick = { selectedFolder = "ALL" }
                                    )
                                }
                            }

                            // 각 폴더 카드
                            items(displayedFolders, key = { it.name }) { folder ->
                                PickerFolderCard(
                                    title = folder.name,
                                    countText = "${folder.count}장",
                                    coverUri = folder.coverUri,
                                    isAllPhotos = false,
                                    isHidden = folder.isHidden,
                                    onClick = { selectedFolder = folder.name }
                                )
                            }
                        }
                    }
                } else {
                    // ==========================================
                    // 2단계: 특정 폴더 내부 사진 그리드 (3열)
                    // ==========================================
                    // 상단 빠른 폴더 스위칭 가로 스크롤 칩
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = { selectedFolder = null },
                                label = { Text("📁 폴더 목록") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedFolder == "ALL",
                                onClick = { selectedFolder = "ALL" },
                                label = { Text("전체 (${pickerPhotos.size})") }
                            )
                        }
                        val listForChips = if (folderFilterTab == "HIDDEN") hiddenFolderList else folderList
                        items(listForChips, key = { it.name }) { folder ->
                            FilterChip(
                                selected = selectedFolder == folder.name,
                                onClick = { selectedFolder = folder.name },
                                label = { Text("${if (folder.isHidden) "🔒 " else ""}${folder.name} (${folder.count})") }
                            )
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(currentPhotos, key = { it.id }) { photo ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        0.5.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectPhoto(photo) }
                            ) {
                                AsyncImage(
                                    model = photo.uri,
                                    contentDescription = photo.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text("닫기")
                    }
                }
            }
        }

        // 숨김 모드 잠금 해제를 위한 비밀번호 검증 다이얼로그
        if (showVerifyPasswordDialog) {
            VerifyPasswordDialog(
                correctHash = vm.getHiddenPasswordHash() ?: "",
                onUpgradeHash = vm::setHiddenPassword,
                onDismissRequest = { showVerifyPasswordDialog = false },
                onSuccess = {
                    showHiddenInPicker = true
                    folderFilterTab = "HIDDEN"
                    showVerifyPasswordDialog = false
                    Toast.makeText(context, "인증되었습니다. 숨김 폴더 및 사진이 표시됩니다.", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

/**
 * 인앱 사진 선택기 폴더(앨범) 카드 컴포넌트
 */
@Composable
private fun PickerFolderCard(
    title: String,
    countText: String,
    coverUri: Uri?,
    isAllPhotos: Boolean,
    isHidden: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isAllPhotos) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (coverUri != null) {
                    AsyncImage(
                        model = coverUri,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        )
                    }
                }

                if (isAllPhotos) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = "ALL",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // 숨김 폴더 배지 표시
                if (isHidden) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(bottomStart = 8.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                Icons.Filled.VisibilityOff,
                                contentDescription = "숨김 폴더",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "숨김",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                AutoResizeText(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0.0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.1f KB", kb)
        else -> "$bytes B"
    }
}

/**
 * 콤팩트 가로 스크롤 팔레트 칩
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaletteChip(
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
 * DIY 커스텀 팔레트 생성 다이얼로그
 */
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
                "밝기",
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
private fun DiyPaletteDialog(
    onDismiss: () -> Unit,
    onConfirm: (CustomPalette) -> Unit
) {
    var title by remember { mutableStateOf("나만의 테마") }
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
            Text("DIY 팔레트 만들기", fontWeight = FontWeight.Bold)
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
                                text = title.ifBlank { "팔레트 이름" },
                                fontWeight = FontWeight.Bold,
                                color = CustomPalette.parseHexColor(primaryHex)
                            )
                        }
                        Text(
                            text = "미리보기: 배경과 강조색이 이렇게 표시됩니다.",
                            fontSize = 12.sp,
                            color = if (isDark) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.7f)
                        )
                    }
                }

                // 2. 팔레트 이름 입력
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("팔레트 이름") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 3. 색상 선택 대상 탭 (Primary / Secondary / Background)
                TabRow(selectedTabIndex = selectedTargetTab) {
                    Tab(
                        selected = selectedTargetTab == 0,
                        onClick = { selectedTargetTab = 0 },
                        text = { Text("주요색(1차)", fontSize = 12.sp, fontWeight = if (selectedTargetTab == 0) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = selectedTargetTab == 1,
                        onClick = { selectedTargetTab = 1 },
                        text = { Text("보조색(2차)", fontSize = 12.sp, fontWeight = if (selectedTargetTab == 1) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = selectedTargetTab == 2,
                        onClick = { selectedTargetTab = 2 },
                        text = { Text("배경색", fontSize = 12.sp, fontWeight = if (selectedTargetTab == 2) FontWeight.Bold else FontWeight.Normal) }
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
                        label = { Text("HEX 색상 코드 (#RRGGBB)") },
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
                    "🎨 컬러휠 터치/드래그하여 색상 선택",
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
                    "추천 색상 바로가기",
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
                        Text("다크 테마 기반", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("어두운 텍스트 및 서피스 색상 적용", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        title = title.ifBlank { "DIY 팔레트" },
                        primaryColorHex = primaryHex.ifBlank { "#2563EB" },
                        secondaryColorHex = secondaryHex.ifBlank { "#38BDF8" },
                        backgroundColorHex = bgHex.ifBlank { "#F0F7FF" },
                        isDark = isDark
                    )
                    onConfirm(newPalette)
                }
            ) {
                Text("팔레트 추가", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}


