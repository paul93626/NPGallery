package com.np.gallery.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.np.gallery.R
import com.np.gallery.ui.GalleryViewModel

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
 *
 * 각 섹션의 실제 콘텐츠는 Settings*Section.kt 파일에 분리되어 있습니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    vm: GalleryViewModel = viewModel()
) {
    val themePalette by vm.appearance.themePalette.collectAsStateWithLifecycle()
    val groupByDate by vm.groupByDate.collectAsStateWithLifecycle()
    val slideshowInterval by vm.slideshowIntervalSeconds.collectAsStateWithLifecycle()
    val hasHiddenPassword by vm.hasHiddenPassword.collectAsStateWithLifecycle()
    val trashEnabled by vm.trashEnabled.collectAsStateWithLifecycle()
    val trashRetentionDays by vm.trashRetentionDays.collectAsStateWithLifecycle()
    val trashItems by vm.trashItems.collectAsStateWithLifecycle()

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
                        stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_cd_back))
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
                title = stringResource(R.string.settings_section_general),
                subtitle = stringResource(R.string.settings_section_general_subtitle, stringResource(themePalette.titleRes)),
                isExpanded = expandedSections.contains("general"),
                onToggle = { toggleSection("general") }
            ) {
                GeneralSection(
                    vm = vm,
                    onShowDiyPaletteDialog = { showDiyPaletteDialog = true }
                )
            }

            // ==========================================
            // 2. 폴더별 (Folders) - 스캔 및 관리
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.FolderSpecial,
                title = stringResource(R.string.settings_section_folders),
                subtitle = stringResource(R.string.settings_section_folders_subtitle),
                isExpanded = expandedSections.contains("folders"),
                onToggle = { toggleSection("folders") }
            ) {
                FoldersSection(vm = vm)
            }

            // ==========================================
            // 3. 보기 (Display) - 표시 및 그룹화
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Visibility,
                title = stringResource(R.string.settings_section_display),
                subtitle = stringResource(
                    R.string.settings_section_display_subtitle,
                    stringResource(if (groupByDate) R.string.settings_on else R.string.settings_off)
                ),
                isExpanded = expandedSections.contains("display"),
                onToggle = { toggleSection("display") }
            ) {
                DisplaySection(vm = vm)
            }

            // ==========================================
            // 4. 보안 (Security) - 숨김 모드 비밀번호
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Security,
                title = stringResource(R.string.settings_section_security),
                subtitle = stringResource(if (hasHiddenPassword) R.string.settings_security_pin_set else R.string.settings_security_pin_not_set),
                isExpanded = expandedSections.contains("security"),
                onToggle = { toggleSection("security") }
            ) {
                SecuritySection(
                    vm = vm,
                    onShowCreatePasswordDialog = { showCreatePasswordDialog = true },
                    onShowChangePasswordDialog = { showChangePasswordDialog = true },
                    onShowRemovePasswordDialog = { showRemovePasswordDialog = true }
                )
            }

            // ==========================================
            // 5. 휴지통 (Recycle Bin) - 이동/보관/자동삭제
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Delete,
                title = stringResource(R.string.settings_section_trash),
                subtitle = if (trashEnabled) {
                    stringResource(R.string.settings_section_trash_subtitle_on, trashRetentionDays, trashItems.size)
                } else {
                    stringResource(R.string.settings_section_trash_subtitle_off)
                },
                isExpanded = expandedSections.contains("trash"),
                onToggle = { toggleSection("trash") }
            ) {
                TrashSection(
                    vm = vm,
                    onShowTrashDialog = { showTrashDialog = true },
                    onShowEmptyTrashConfirmDialog = { showEmptyTrashConfirmDialog = true }
                )
            }

            // ==========================================
            // 6. 슬라이드 쇼 (Slideshow)
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Slideshow,
                title = stringResource(R.string.settings_section_slideshow),
                subtitle = stringResource(R.string.settings_section_slideshow_subtitle, slideshowInterval),
                isExpanded = expandedSections.contains("slideshow"),
                onToggle = { toggleSection("slideshow") }
            ) {
                SlideshowSection(vm = vm)
            }

            // ==========================================
            // 6. 캐시 설정 (Cache)
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.CleaningServices,
                title = stringResource(R.string.settings_section_cache),
                subtitle = stringResource(R.string.settings_section_cache_subtitle, formatFileSize(cacheSizeBytes)),
                isExpanded = expandedSections.contains("cache"),
                onToggle = { toggleSection("cache") }
            ) {
                CacheSection(
                    vm = vm,
                    cacheSizeBytes = cacheSizeBytes,
                    onCacheCleared = { cacheSizeBytes = it }
                )
            }

            // ==========================================
            // 7. 업데이트 및 앱 정보 (About)
            // ==========================================
            ExpandableSettingsSection(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.settings_section_about),
                subtitle = stringResource(R.string.settings_section_about_subtitle),
                isExpanded = expandedSections.contains("about"),
                onToggle = { toggleSection("about") }
            ) {
                AboutSection()
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }

    // 조건부 다이얼로그 모음
    SettingsDialogsHost(
        vm = vm,
        showTrashDialog = showTrashDialog,
        onDismissTrashDialog = { showTrashDialog = false },
        showEmptyTrashConfirmDialog = showEmptyTrashConfirmDialog,
        onDismissEmptyTrashConfirmDialog = { showEmptyTrashConfirmDialog = false },
        showCreatePasswordDialog = showCreatePasswordDialog,
        onDismissCreatePasswordDialog = { showCreatePasswordDialog = false },
        showChangePasswordDialog = showChangePasswordDialog,
        onDismissChangePasswordDialog = { showChangePasswordDialog = false },
        showRemovePasswordDialog = showRemovePasswordDialog,
        onDismissRemovePasswordDialog = { showRemovePasswordDialog = false },
        showDiyPaletteDialog = showDiyPaletteDialog,
        onDismissDiyPaletteDialog = { showDiyPaletteDialog = false }
    )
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
                    contentDescription = stringResource(if (isExpanded) R.string.settings_cd_collapse else R.string.settings_cd_expand),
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
