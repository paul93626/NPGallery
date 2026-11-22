package com.np.gallery

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.np.gallery.ui.components.AppMessageHost
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.np.gallery.ui.GalleryViewModel
import com.np.gallery.ui.screens.GalleryScreen
import com.np.gallery.ui.screens.SettingsScreen
import com.np.gallery.ui.screens.ViewerScreen
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import com.np.gallery.ui.theme.NPTheme
import androidx.compose.ui.graphics.toArgb


import androidx.compose.material3.ColorScheme
import com.np.gallery.model.CustomPalette

class MainActivity : ComponentActivity() {
    private val _currentIntent = kotlinx.coroutines.flow.MutableStateFlow<android.content.Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        _currentIntent.value = intent
        // 지난번에 쓰던 테마 배경색으로 창을 먼저 칠해, 첫 Compose 프레임 전까지 색이 바뀌어 보이지 않게 한다
        val windowPrefs = getSharedPreferences(WINDOW_PREFS, MODE_PRIVATE)
        if (windowPrefs.contains(KEY_WINDOW_BG)) {
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowPrefs.getInt(KEY_WINDOW_BG, 0)))
        }
        setContent {
            val appIntent by _currentIntent.collectAsStateWithLifecycle()
            val vm: GalleryViewModel = viewModel()
            val themePalette by vm.appearance.themePalette.collectAsStateWithLifecycle()
            val darkTheme by vm.appearance.darkTheme.collectAsStateWithLifecycle()
            val amoledDark by vm.appearance.amoledDark.collectAsStateWithLifecycle()
            val reduceMotion by vm.appearance.reduceMotion.collectAsStateWithLifecycle()
            val opaque by vm.appearance.opaqueSurfaces.collectAsStateWithLifecycle()
            val activeCustomPalette by vm.appearance.activeCustomPalette.collectAsStateWithLifecycle()

            NPTheme(
                palette = themePalette,
                darkTheme = darkTheme,
                amoledDark = amoledDark,
                customColorScheme = activeCustomPalette?.toColorScheme()
            ) {
                val windowBg = androidx.compose.material3.MaterialTheme.colorScheme.background.toArgb()
                androidx.compose.runtime.SideEffect {
                    if (windowPrefs.getInt(KEY_WINDOW_BG, 0) != windowBg || !windowPrefs.contains(KEY_WINDOW_BG)) {
                        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowBg))
                        windowPrefs.edit().putInt(KEY_WINDOW_BG, windowBg).apply()
                    }
                }
                com.np.gallery.ui.components.UiAccessibilityProvider(reduceMotion, opaque) {
                    GalleryApp(vm = vm, intent = appIntent, onFinish = { finish() })
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        _currentIntent.value = intent
    }

    private companion object {
        const val WINDOW_PREFS = "np_gallery_window"
        const val KEY_WINDOW_BG = "window_background"
    }
}

// 권한 + Scoped Storage 삭제 승인 + NavHost를 묶은 루트 컴포저블
@Composable
fun GalleryApp(
    vm: GalleryViewModel,
    intent: android.content.Intent? = null,
    onFinish: () -> Unit = {}
) {

    val context = LocalContext.current
    val reducedMotion = com.np.gallery.ui.components.LocalReducedMotion.current

    fun checkHasMediaPermission(ctx: android.content.Context): Boolean =
        com.np.gallery.util.PermissionHelper.hasMediaPermission(ctx)

    // Android 14+ READ_MEDIA_VISUAL_USER_SELECTED, API 33+ (IMAGES + VIDEO), API 32 이하 (READ_EXTERNAL_STORAGE)
    val permissions = remember {
        com.np.gallery.util.PermissionHelper.getRequiredPermissions()
    }

    var hasPermission by remember {
        mutableStateOf(checkHasMediaPermission(context))
    }

    var isFirstResume by remember { mutableStateOf(true) }
    var hadAllFilesPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.os.Environment.isExternalStorageManager()
            } else true
        )
    }

    val manageStorageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (android.os.Environment.isExternalStorageManager() && !hadAllFilesPermission) {
                hadAllFilesPermission = true
                if (hasPermission) vm.load()
                vm.refreshCurrentExplorer()
            }
        }
    }

    // '모든 파일 접근'이 없으면 미디어 권한을 받은 직후 한 번 안내하고('나중에' 가능),
    // 이후엔 이동/복사/이름변경/숨김처럼 실제로 필요한 기능을 누를 때 ViewModel이 다시 요청한다.
    val allFilesRequest by vm.allFilesAccessRequest.collectAsStateWithLifecycle()

    // 다중 권한 요청 launcher (RequestMultiplePermissions) - 부분 허용(일부 권한 허용)도 지원
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val anyGranted = com.np.gallery.util.PermissionHelper.isPermissionGrantedFromResult(results) {
            checkHasMediaPermission(context)
        }
        hasPermission = anyGranted
        // vm.load()는 LaunchedEffect(hasPermission)에서 단일 진입점으로 실행됨
    }

    // 최초 진입 시 권한 확인 및 요청 (단일 로드 진입점)
    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            vm.load()
            vm.requireAllFilesAccess(context.getString(R.string.core_feature_hidden_and_files))
        } else {
            permissionLauncher.launch(permissions)
        }
    }

    // 설정 화면 등에서 돌아왔을 때 권한 상태 실제 변경 여부 감지
    val protectedMode by vm.hasHiddenPassword.collectAsStateWithLifecycle()
    androidx.compose.runtime.SideEffect {
        val window = (context as? android.app.Activity)?.window
        if (protectedMode) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) vm.lockHidden()
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (isFirstResume) {
                    isFirstResume = false
                    return@LifecycleEventObserver
                }
                val currentPerm = checkHasMediaPermission(context)
                val currentAllFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.os.Environment.isExternalStorageManager()
                } else true

                val permChanged = (currentPerm != hasPermission)
                val allFilesChanged = (currentAllFiles != hadAllFilesPermission)

                if (permChanged) {
                    hasPermission = currentPerm
                }
                if (allFilesChanged) {
                    hadAllFilesPermission = currentAllFiles
                }

                if ((permChanged && currentPerm) || (allFilesChanged && currentAllFiles)) {
                    // 미디어 권한 변경은 LaunchedEffect가 처리. 설정 결과 콜백과도 중복하지 않는다.
                    if (!permChanged && hasPermission && allFilesChanged && currentAllFiles) vm.load()
                    vm.refreshCurrentExplorer()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Scoped Storage 삭제 승인용 PendingDeleteOperation 불변 스냅샷 처리 (P1-9)
    val pendingDeleteOp by vm.pendingDeleteOp.collectAsStateWithLifecycle()
    val deleteLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val op = pendingDeleteOp
        if (op != null) {
            if (result.resultCode == android.app.Activity.RESULT_OK) {
                vm.onDeleteConfirmed(op.id)
            } else {
                vm.onDeleteCancelled(op.id)
            }
        } else {
            vm.load()
            vm.refreshCurrentExplorer()
        }
    }

    LaunchedEffect(pendingDeleteOp) {
        val op = pendingDeleteOp
        val sender = op?.intentSender
        if (op != null && sender != null) {
            try {
                deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (_: Exception) {
                vm.onDeleteCancelled(op.id)
            }
        }
    }

    val featureNeedingAllFiles = allFilesRequest
    if (featureNeedingAllFiles != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.dismissAllFilesAccessRequest() },
            title = {
                Text(stringResource(R.string.core_all_files_access_title), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.core_all_files_access_message, featureNeedingAllFiles))
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        vm.dismissAllFilesAccessRequest()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                val manageIntent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                    data = android.net.Uri.parse("package:${context.packageName}")
                                }
                                manageStorageLauncher.launch(manageIntent)
                            } catch (e: Exception) {
                                val manageIntent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                manageStorageLauncher.launch(manageIntent)
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.core_go_to_settings), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { vm.dismissAllFilesAccessRequest() }) {
                    Text(stringResource(R.string.core_later))
                }
            }
        )
    }

    val isViewMode = remember(intent) {
        com.np.gallery.util.ExternalMediaHelper.isViewIntent(intent)
    }
    val isPickerMode = remember(intent) {
        com.np.gallery.util.ExternalMediaHelper.isPickerIntent(intent)
    }
    val allowMultiple = remember(intent) {
        intent?.getBooleanExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, false) ?: false
    }

    val allItems by vm.items.collectAsStateWithLifecycle()
    val externalMediaItem = remember(intent?.data, allItems) {
        val uri = intent?.data
        if (uri != null) {
            allItems.firstOrNull {
                it.uri == uri ||
                (it.fullPath.isNotBlank() && (it.fullPath == uri.path || (uri.scheme == "file" && it.fullPath == java.io.File(uri.path ?: "").absolutePath)))
            } ?: com.np.gallery.util.ExternalMediaHelper.createMediaItemFromUri(context, uri, intent.type)
        } else null
    }

    LaunchedEffect(isPickerMode, intent?.type) {
        if (isPickerMode) {
            vm.setMimeTypeFilter(intent?.type)
        } else {
            vm.setMimeTypeFilter(null)
        }
    }

    // 1. 외부 앱에서 사진/동영상 열기 요청(ACTION_VIEW) 시 뷰어 즉시 전체화면 실행
    if (isViewMode && externalMediaItem != null) {
        Box(Modifier.fillMaxSize()) {
            ViewerScreen(
                item = externalMediaItem,
                initialMediaId = externalMediaItem.id,
                onBack = onFinish,
                vm = vm
            )
            AppMessageHost(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
        }
        return
    }

    val navController = rememberNavController()
    val lockGeneration by vm.hiddenLockGeneration.collectAsStateWithLifecycle()
    LaunchedEffect(lockGeneration) {
        if (lockGeneration > 0) navController.popBackStack("gallery", false)
    }

    Box(Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = "gallery",
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. 갤러리 메인 화면 (폴더 그리드 / 타임라인 / 탐색기 통합)
        composable("gallery") {
            GalleryScreen(
                navController = navController,
                vm = vm,
                hasPermission = hasPermission,
                onRequestPermission = { permissionLauncher.launch(permissions) },
                pickerMode = isPickerMode,
                allowMultiple = allowMultiple,
                onPickItems = { pickedItems ->
                    val result = com.np.gallery.util.ExternalMediaHelper.createPickResultIntent(context, pickedItems)
                    (context as? android.app.Activity)?.apply {
                        setResult(android.app.Activity.RESULT_OK, result)
                        finish()
                    }
                },
                onCancelPicker = {
                    (context as? android.app.Activity)?.apply {
                        setResult(android.app.Activity.RESULT_CANCELED)
                        finish()
                    }
                }
            )
        }

        // 2. 설정 화면 (상단 ⋮ 메뉴에서 진입)
        composable("settings") {
            SettingsScreen(navController = navController, vm = vm)
        }

        // 3. 미디어 뷰어 (부드러운 스케일 및 페이드 트랜지션 애니메이션)
        composable(
            route = "viewer/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
            // 열 때 0.92→1로 커지며 300ms, 닫을 때 0.96으로 줄며 200ms 가속
            enterTransition = {
                if (reducedMotion) androidx.compose.animation.EnterTransition.None
                else fadeIn(tween(300, easing = com.np.gallery.ui.theme.EmphasizedDecel)) +
                    scaleIn(tween(300, easing = com.np.gallery.ui.theme.EmphasizedDecel), initialScale = 0.92f)
            },
            exitTransition = {
                if (reducedMotion) androidx.compose.animation.ExitTransition.None else fadeOut(animationSpec = tween(120))
            },
            popEnterTransition = {
                if (reducedMotion) androidx.compose.animation.EnterTransition.None else fadeIn(animationSpec = tween(180))
            },
            popExitTransition = {
                if (reducedMotion) androidx.compose.animation.ExitTransition.None
                else fadeOut(tween(200, easing = androidx.compose.animation.core.EaseIn)) +
                    scaleOut(tween(200, easing = androidx.compose.animation.core.EaseIn), targetScale = 0.96f)
            }
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: -1L
            ViewerScreen(
                initialMediaId = id,
                onBack = { navController.popBackStack() },
                vm = vm,
                pickerMode = isPickerMode,
                onPickItem = { pickedItem ->
                    val result = com.np.gallery.util.ExternalMediaHelper.createPickResultIntent(context, listOf(pickedItem))
                    (context as? android.app.Activity)?.apply {
                        setResult(android.app.Activity.RESULT_OK, result)
                        finish()
                    }
                }
            )
        }
    }
    AppMessageHost(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
    }
}




