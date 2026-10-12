package com.np.gallery.ui

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.np.gallery.R
import com.np.gallery.data.FavoritesStore
import com.np.gallery.data.MediaRepository
import com.np.gallery.data.OperationControl
import com.np.gallery.data.OperationKind
import com.np.gallery.data.OperationProgress
import com.np.gallery.data.PROGRESS_SHOW_DELAY_MS
import com.np.gallery.data.UndoOutcome
import com.np.gallery.data.UndoRecord
import com.np.gallery.data.UndoRecords
import com.np.gallery.data.countFilesInFolders
import com.np.gallery.data.planMoveBack
import com.np.gallery.data.shouldTrackProgress
import com.np.gallery.model.Album
import com.np.gallery.model.AlbumViewMode
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.MediaConstants
import com.np.gallery.model.MediaItem
import com.np.gallery.model.PendingDeleteOperation
import com.np.gallery.model.TrashBatchResult
import com.np.gallery.model.FolderSortOrder
import com.np.gallery.model.CustomPalette
import com.np.gallery.model.SortOrder
import com.np.gallery.model.sortedFor
import org.json.JSONArray
import org.json.JSONObject
import com.np.gallery.ui.theme.ThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ClipboardOp {
    MOVE, COPY
}

data class ClipboardState(
    val op: ClipboardOp,
    val mediaItems: List<MediaItem>,
    val folderPaths: List<String>
) {
    val totalCount: Int get() = mediaItems.size + folderPaths.size
}

/**
 * 작업 결과 스낵바 1회성 이벤트 (id로 구분).
 * [kind]가 MOVE/COPY/TRASH면 작업 결과("N개 이동됨" + 되돌리기), UNDO면 되돌리기 결과.
 * [cancelled]면 [total]개 중 [count]개만 처리하고 취소됨. [skipped]는 되돌리기에서 건너뛴 수.
 */
data class OperationSnackbar(
    val id: Long,
    val kind: OperationKind,
    val count: Int,
    val total: Int = count,
    val cancelled: Boolean = false,
    val skipped: Int = 0,
    val canUndo: Boolean = false
)

// 갤러리 화면 상태/액션 담당
class GalleryViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: MediaRepository = MediaRepository(application.applicationContext),
    private val loadDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    // 사용자에게 보이는 문구. 단위 테스트의 mock Application은 getString이 null을 돌려주므로 ""로 대체한다.
    // (getString은 @NonNull 선언이라, 결과를 String?으로 받아야 null 대비 분기가 실제로 남는다)
    private fun str(@StringRes id: Int, vararg args: Any): String {
        val s: String? = getApplication<Application>().getString(id, *args)
        return s ?: ""
    }

    private val prefs =
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    // 숨김 PIN 해시 전용 저장소. res/xml 백업 규칙에서 제외해 기기 백업(allowBackup)에 실리지 않게 한다.
    private val securePrefs =
        application.getSharedPreferences(PREFS_SECURE_NAME, Context.MODE_PRIVATE).also { secure ->
            // 예전 버전은 일반 설정 파일에 저장했음 → 1회 이동
            prefs.getString(KEY_HIDDEN_PASSWORD, null)?.let { old ->
                if (!secure.contains(KEY_HIDDEN_PASSWORD)) secure.edit().putString(KEY_HIDDEN_PASSWORD, old).apply()
                prefs.edit().remove(KEY_HIDDEN_PASSWORD).apply()
            }
        }
    private val trashManager = com.np.gallery.data.TrashManager(application.applicationContext)

    val trashEnabled = MutableStateFlow(trashManager.isTrashEnabled())
    val trashRetentionDays = MutableStateFlow(trashManager.getRetentionDays())
    private val _trashItems = MutableStateFlow<List<com.np.gallery.data.TrashItem>>(emptyList())
    val trashItems: StateFlow<List<com.np.gallery.data.TrashItem>> = _trashItems.asStateFlow()

    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items.asStateFlow()

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    // 검색어 / 앨범 필터 / 정렬 상태
    val query = MutableStateFlow("")
    val albumFilter = MutableStateFlow<String?>(null)
    val mimeTypeFilter = MutableStateFlow<String?>(null)

    fun setMimeTypeFilter(filter: String?) {
        mimeTypeFilter.value = filter
    }
    // 정렬 상태 & 숨김 파일 표시 상태
    val sortOrder = MutableStateFlow(loadSort())
    val showHidden = MutableStateFlow(loadShowHidden())
    private val hiddenAccessLock = Any()
    val hiddenLockGeneration = MutableStateFlow(0L)
    private var hiddenSessionJob: kotlinx.coroutines.Job? = null
    val hasHiddenPassword = MutableStateFlow(securePrefs.contains(KEY_HIDDEN_PASSWORD))

    // QP Gallery 시그니처: 앱 내 커스텀 배경화면 및 투명도 설정
    val appBackgroundUri = MutableStateFlow(prefs.getString(KEY_APP_BACKGROUND_URI, null))
    val appBackgroundAlpha = MutableStateFlow(prefs.getFloat(KEY_APP_BACKGROUND_ALPHA, 0.25f))
    val appBackgroundScale = MutableStateFlow(prefs.getFloat(KEY_APP_BG_SCALE, 1f))
    val appBackgroundOffsetX = MutableStateFlow(prefs.getFloat(KEY_APP_BG_OFFSET_X, 0f))
    val appBackgroundOffsetY = MutableStateFlow(prefs.getFloat(KEY_APP_BG_OFFSET_Y, 0f))
    val reduceMotion = MutableStateFlow(prefs.getBoolean("reduce_motion", false))
    val opaqueSurfaces = MutableStateFlow(prefs.getBoolean("opaque_surfaces", false))
    val folderCardAlpha = MutableStateFlow(prefs.getFloat(KEY_FOLDER_CARD_ALPHA, 1.0f))

    // 표시 설정 (영속화)
    val columns = MutableStateFlow(loadColumns())
    val themePalette = MutableStateFlow(loadThemePalette())
    val darkTheme = MutableStateFlow<Boolean?>(loadTheme())
    val amoledDark = MutableStateFlow(loadAmoledDark())
    val groupByDate = MutableStateFlow(loadGroupByDate())
    // 보기 모드 (폴더 그리드, 폴더 목록, 폴더 탐색기, 전체 타임라인)
    val viewMode = MutableStateFlow(loadViewMode())
    val albumViewMode = MutableStateFlow(loadAlbumViewMode())
    val slideshowIntervalSeconds = MutableStateFlow(loadSlideshowInterval())

    // 폴더 뷰 전용 정렬 기준 (사진 내부 정렬과 독립적)
    val folderSortOrder = MutableStateFlow(loadFolderSort())

    // 폴더 정렬이 반영된 앨범 목록 (derive from _albums + folderSortOrder)
    val sortedAlbums: StateFlow<List<Album>> = combine(
        _albums, folderSortOrder
    ) { albums, sort ->
        when (sort) {
            FolderSortOrder.NAME -> albums.sortedBy { it.name.lowercase() }
            FolderSortOrder.NAME_DESC -> albums.sortedByDescending { it.name.lowercase() }
            FolderSortOrder.NEWEST -> albums // albumsOf 에서 이미 최신 기준으로 정렬됨
            FolderSortOrder.COUNT_DESC -> albums.sortedByDescending { it.count }
            FolderSortOrder.COUNT_ASC -> albums.sortedBy { it.count }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // DIY 커스텀 팔레트 목록 및 현재 활성 커스텀 팔레트
    val customPalettes = MutableStateFlow(loadCustomPalettes())
    val activeCustomPalette = MutableStateFlow(loadActiveCustomPalette())

    // 계층형 폴더 트리
    private val _folderTree = MutableStateFlow<List<com.np.gallery.model.FolderNode>>(emptyList())
    val folderTree: StateFlow<List<com.np.gallery.model.FolderNode>> = _folderTree.asStateFlow()

    // 폴더 탐색기(Explorer) 현재 탐색 경로 (null이면 최상위 루트)
    val currentExplorerPath = MutableStateFlow<String?>(null)

    // 파일관리자+ 스타일 계층형 폴더 트리 상태
    val treeExpandedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedTreeFolder = MutableStateFlow<com.np.gallery.model.FolderNode?>(null)
    val explorerViewType = MutableStateFlow(loadExplorerViewType())

    // 파일시스템 기반 평탄화된 트리 노드 목록 (사진 유무와 무관한 실제 물리 폴더 계층)
    val flattenedTreeNodes: StateFlow<List<com.np.gallery.model.FolderNode>> = combine(
        _items, showHidden, treeExpandedPaths
    ) { items, hidden, expanded ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            repository.buildFlattenedTree(items, hidden, expanded)
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // 즐겨찾기 (파일 절대경로 Set) — 저장·이동 반영은 FavoritesStore가 담당
    private val favoritesStore = FavoritesStore(prefs)
    val favorites: StateFlow<Set<String>> = favoritesStore.favorites

    // 다중 선택 상태 (미디어 파일 및 폴더)
    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selection: StateFlow<Set<Long>> = _selection.asStateFlow()

    private val _selectedFolders = MutableStateFlow<Set<String>>(emptySet())
    val selectedFolders: StateFlow<Set<String>> = _selectedFolders.asStateFlow()

    // 탐색기(Explorer)에서 조회된 미디어 캐시 (선택/이동/삭제 시 ID 매핑 보장)
    val explorerMediaCache = java.util.concurrent.ConcurrentHashMap<Long, MediaItem>()

    // 탐색기 실시간 갱신 트리거 (파일 이동/삭제/커버 변경 시 탐색기 0ms 갱신 보장)
    val explorerRefreshTrigger = MutableStateFlow(0L)

    fun refreshCurrentExplorer() {
        explorerRefreshTrigger.value = System.currentTimeMillis()
    }

    // 클립보드 상태 (상단 바 이동/붙여넣기)
    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    // --- 여러 항목 작업의 진행률/취소 + 되돌리기 스낵바 (ui/components/OperationFeedbackHost가 표시) ---
    // 5개 미만이거나 300ms 안에 끝나는 작업은 null 그대로(깜빡임 방지)
    private val _operationProgress = MutableStateFlow<OperationProgress?>(null)
    val operationProgress: StateFlow<OperationProgress?> = _operationProgress.asStateFlow()

    val trashLoadFailed = MutableStateFlow(false)
    private val _operationSnackbar = MutableStateFlow<OperationSnackbar?>(null)
    val operationSnackbar: StateFlow<OperationSnackbar?> = _operationSnackbar.asStateFlow()
    private val _recentUndo = MutableStateFlow<OperationSnackbar?>(null)
    val recentUndo: StateFlow<OperationSnackbar?> = _recentUndo.asStateFlow()

    private val progressLock = Any()
    // 진행 카드를 차지한 작업. 동시에 두 번째 작업이 돌면 그 작업은 표시/취소 없이 조용히 진행한다.
    @Volatile private var activeControl: OperationControl? = null
    // 가장 최근 작업의 되돌리기 기록(하나만). 스낵바가 닫히거나 다른 작업이 시작되면 버린다.
    @Volatile private var lastUndo: UndoRecord? = null
    private val snackbarIds = AtomicLong(0L)
    // 시스템 휴지통은 사용자가 승인 창에서 확인해야 확정되므로, 승인될 때 스낵바를 띄우려고 (작업 id, Uri) 보관
    @Volatile private var pendingSystemTrash: Pair<String, List<Uri>>? = null

    // --- '모든 파일 접근'(MANAGE_EXTERNAL_STORAGE) 권한: 필요한 기능을 쓸 때만 요청 ---
    // 보기·공유·삭제·휴지통은 이 권한 없이 동작한다(Android 11+는 시스템 확인 창 사용).
    // 파일/폴더를 직접 옮기거나 이름을 바꾸거나 .nomedia를 만드는 기능만 이 권한이 필요하다.
    private val _allFilesAccessRequest = MutableStateFlow<String?>(null)
    val allFilesAccessRequest: StateFlow<String?> = _allFilesAccessRequest.asStateFlow()

    fun dismissAllFilesAccessRequest() {
        _allFilesAccessRequest.value = null
    }

    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** 권한이 없으면 안내 다이얼로그를 띄우고 false. [feature]는 다이얼로그에 표시할 기능 이름. */
    fun requireAllFilesAccess(feature: String): Boolean {
        if (hasAllFilesAccess()) return true
        _allFilesAccessRequest.value = feature
        return false
    }

    // 첫 load()가 끝나기 전까지 true: 첫 프레임에 빈 목록으로 탐색기를 계산·표시하는 일을 막음
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // P1-9: 삭제 승인 작업을 immutable snapshot으로 관리
    private val _pendingDeleteOp = MutableStateFlow<PendingDeleteOperation?>(null)
    val pendingDeleteOp: StateFlow<PendingDeleteOperation?> = _pendingDeleteOp.asStateFlow()

    // 하위 호환용 pendingDeleteSender
    val pendingDeleteSender: StateFlow<IntentSender?> = _pendingDeleteOp
        .map { it?.intentSender }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // 진행 중인 삭제 작업 가드 (동시/중복 요청 방지)
    private val _isDeleteInProgress = MutableStateFlow(false)
    val isDeleteInProgress: StateFlow<Boolean> = _isDeleteInProgress.asStateFlow()

    internal fun setPendingDeleteOpForTesting(op: PendingDeleteOperation?) {
        _pendingDeleteOp.value = op
        _isDeleteInProgress.value = (op != null)
    }

    fun onDeleteConfirmed(operationId: String) {
        val op = _pendingDeleteOp.value
        if (op == null || op.id != operationId) return
        _pendingDeleteOp.value = null // 즉시 폐기
        // 선택 항목을 시스템 휴지통으로 보낸 요청이 승인됨 → 되돌리기 스낵바
        val systemTrashed = pendingSystemTrash?.takeIf { it.first == operationId }?.second
        pendingSystemTrash = null
        if (systemTrashed != null && systemTrashed.isNotEmpty()) {
            postOperationResult(OperationKind.TRASH, UndoRecord.SystemTrash(systemTrashed), systemTrashed.size, systemTrashed.size, cancelled = false)
        }
        val folders = op.folderPaths
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // P0-1: 오직 모든 파일이 성공적으로 삭제/이동된 경우에만,
                // 그리고 실제로 비어 있는 디렉터리만 아래에서 위로 제거 (deleteRecursively 절대 금지!)
                for (fPath in folders) {
                    val dir = File(fPath)
                    if (dir.exists() && dir.isDirectory) {
                        deleteEmptyDirectoriesBottomUp(dir)
                    }
                }
            } finally {
                load()
                loadTrash()
                refreshCurrentExplorer()
                _isDeleteInProgress.value = false
            }
        }
        clearSelection()
    }

    fun onDeleteCancelled(operationId: String) {
        val op = _pendingDeleteOp.value
        if (op != null && op.id == operationId) {
            _pendingDeleteOp.value = null // 즉시 폐기
        }
        if (pendingSystemTrash?.first == operationId) pendingSystemTrash = null
        _isDeleteInProgress.value = false
        load()
        refreshCurrentExplorer()
    }

    fun consumeDeleteOperation(operationId: String) {
        val op = _pendingDeleteOp.value
        if (op != null && op.id == operationId) {
            _pendingDeleteOp.value = null
        }
        if (pendingSystemTrash?.first == operationId) pendingSystemTrash = null
        _isDeleteInProgress.value = false
    }

    fun onDeleteConfirmed() {
        val op = _pendingDeleteOp.value ?: return
        onDeleteConfirmed(op.id)
    }

    fun onDeleteCancelled() {
        val op = _pendingDeleteOp.value ?: return
        onDeleteCancelled(op.id)
    }

    fun consumeDeleteSender() {
        val op = _pendingDeleteOp.value
        if (op != null) {
            onDeleteCancelled(op.id)
        } else {
            _pendingDeleteOp.value = null
            _isDeleteInProgress.value = false
        }
    }

    // 폴더별 커스텀 대표 커버 설정/조회
    fun setCustomFolderCover(folderPath: String, coverUri: String?) {
        repository.setCustomFolderCover(folderPath, coverUri)
        load()
        refreshCurrentExplorer()
    }

    fun hasCustomFolderCover(folderPath: String): Boolean {
        return repository.hasCustomFolderCover(folderPath)
    }

    // 뷰어 전용 스코프 미디어 목록 (현재 열린 특정 폴더에 국한하여 스와이프 지원)
    val currentViewerItems = MutableStateFlow<List<MediaItem>?>(null)

    // 뷰어 진입 시 스와이프 범위 목록을 계산한다. 폴더를 직접 읽을 수 있어 IO에서 실행(메인 스레드 정지 방지).
    private val viewerGeneration = AtomicLong()

    suspend fun prepareViewer(initialMediaId: Long): List<MediaItem> {
        val generation = viewerGeneration.incrementAndGet()
        return withContext(Dispatchers.IO) {
        val result = run {
            val displayed = getCurrentlyDisplayedItems()
            if (displayed.any { it.id == initialMediaId }) return@run displayed

            // 현재 표시 목록에 없다면, 해당 미디어가 위치한 물리 폴더의 사진들로만 스코프 한정 (다른 폴더 미디어 노출 방지)
            val item = _items.value.find { it.id == initialMediaId } ?: explorerMediaCache[initialMediaId]
            val parent = item?.fullPath?.takeIf { it.isNotBlank() }?.let { File(it).parentFile }
            if (parent != null && parent.exists()) {
                val inDir = getMediaInPhysicalDir(parent)
                if (inDir.isNotEmpty()) return@run inDir
            }
            if (item != null) return@run listOf(item)
            visibleItems.value
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if (generation == viewerGeneration.get()) currentViewerItems.value = result
        result
        }
    }

    fun clearViewerItems() {
        viewerGeneration.incrementAndGet()
        currentViewerItems.value = null
    }

    // items + 검색어 + 앨범필터 + 정렬 + MIME타입필터 조합
    // _items가 어떤 정렬로 불러와졌는지 (load()가 _items와 함께 기록)
    @Volatile private var itemsSortOrder: SortOrder? = null

    val visibleItems: StateFlow<List<MediaItem>> = combine(
        _items, query, albumFilter, sortOrder, mimeTypeFilter
    ) { list, q, filter, sort, mimeReq ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            var out = list
            // 앨범 필터: Album.key(폴더 절대경로, 경로가 없으면 버킷명)로 매칭
            if (!filter.isNullOrEmpty()) {
                out = if (filter.startsWith("/")) {
                    out.filter { repository.getDirectoryPath(it) == filter }
                } else {
                    out.filter { it.bucketName.ifBlank { "기타" } == filter }
                }
            }
            // 검색어 필터 (파일명 기준)
            if (q.isNotBlank()) {
                out = out.filter { it.displayName.contains(q, ignoreCase = true) }
            }
            // MIME 타입 필터 (외부 앱 피커 모드 연동: image/*, video/* 등)
            val mime = mimeReq?.trim()?.lowercase()
            if (!mime.isNullOrBlank() && mime != "*/*") {
                if (mime == "image/*") {
                    out = out.filter { !it.isVideo }
                } else if (mime == "video/*") {
                    out = out.filter { it.isVideo }
                } else if (mime.startsWith("image/")) {
                    out = out.filter { !it.isVideo && it.mimeType.lowercase() == mime }
                } else if (mime.startsWith("video/")) {
                    out = out.filter { it.isVideo && it.mimeType.lowercase() == mime }
                }
            }
            // 정렬: queryMedia가 이미 같은 순서로 정렬해 두었고 필터는 순서를 유지하므로, 순서가 바뀐 경우에만 다시 정렬
            if (sort == itemsSortOrder) return@withContext out
            out.sortedFor(sort)
        }
    // 검색 필터: searchFilter는 아래(setQuery 옆)에 선언돼 아직 초기화 전이라 flow{}로 구독 시점까지 참조를 미룬다
    }.combine(kotlinx.coroutines.flow.flow { searchFilter.collect { emit(it) } }) { list, f -> filterBySearch(list, f) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // 타임라인 날짜별 그룹핑 (예: "오늘", "어제", "2024년 5월", "2024년 4월")
    val timelineItems: StateFlow<Map<String, List<MediaItem>>> = combine(
        visibleItems, groupByDate
    ) { list, isGrouped ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            if (!isGrouped) {
                if (list.isEmpty()) emptyMap() else mapOf(str(R.string.core_timeline_all) to list)
            } else {
                groupItemsByDate(list)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    // 즐겨찾기된 아이템 목록
    val favoriteItems: StateFlow<List<MediaItem>> = combine(
        _items, favoritesStore.favorites
    ) { allItems, favs ->
        if (favs.isEmpty()) emptyList() else allItems.filter { it.fullPath in favs }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        loadTrash()
        viewModelScope.launch(loadDispatcher) {
            // 첫 로드가 끝난 뒤에 재스캔: 시작 시 IO 경쟁과 진행 중인 첫 load() 취소·재시작을 피함
            _isLoading.first { !it }
            try {
                val resolved = repository.retryPendingScans()
                if (resolved > 0) {
                    load()
                }
            } catch (_: Exception) {}
        }
    }

    private var observerReloadJob: kotlinx.coroutines.Job? = null

    private val mediaStoreObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            // 첫 로드 전(권한 요청 중 등)에는 무시. 연속 변경은 한 번으로 묶는다.
            if (loadGeneration.get() == 0L) return
            observerReloadJob?.cancel()
            observerReloadJob = viewModelScope.launch {
                kotlinx.coroutines.delay(OBSERVER_DEBOUNCE_MS)
                load()
                refreshCurrentExplorer()
            }
        }
    }

    override fun onCleared() {
        try { getApplication<Application>().contentResolver.unregisterContentObserver(mediaStoreObserver) } catch (_: Exception) {}
        super.onCleared()
    }

    init {
        // 외부 앱(카메라·파일 관리자 등)이나 늦게 끝난 미디어스캐너의 변경을 받아 목록을 다시 읽는다.
        // 예전에는 이동·붙여넣기·이름변경 뒤 600ms 기다렸다가 한 번 더 load()하는 방식이었다.
        try {
            application.contentResolver.registerContentObserver(
                android.provider.MediaStore.Files.getContentUri("external"), true, mediaStoreObserver
            )
        } catch (_: Exception) {}
    }

    private var loadJob: kotlinx.coroutines.Job? = null
    private val loadGeneration = AtomicLong(0L)

    private data class MediaSnapshot(
        val items: List<MediaItem>,
        val albums: List<Album>,
        val tree: List<com.np.gallery.model.FolderNode>,
        val sort: SortOrder,
        val createdAt: Long = System.nanoTime()
    )

    private var publicSnapshot: MediaSnapshot? = null
    private var hiddenSnapshot: MediaSnapshot? = null

    private fun invalidateMediaSnapshots() = synchronized(hiddenAccessLock) {
        publicSnapshot = null
        hiddenSnapshot = null
    }

    private fun publishSnapshot(snapshot: MediaSnapshot) {
        itemsSortOrder = snapshot.sort
        _items.value = snapshot.items
        _albums.value = snapshot.albums
        _folderTree.value = snapshot.tree
    }

    // 전체 다시 읽기 (세대 번호 기반 동시성 제어로 stale 결과 및 조기 로딩 종료 방지)
    fun load(reuseCached: Boolean = false) = synchronized(hiddenAccessLock) loadRequest@{
        val currentGen = loadGeneration.incrementAndGet()
        val privacyGeneration = hiddenLockGeneration.value
        val currentShowHidden = showHidden.value
        loadJob?.cancel()
        val cached = if (reuseCached) {
            // .nomedia 파일 변경은 MediaStore 알림이 없으므로 숨김 목록은 짧게만 재사용한다.
            if (currentShowHidden) hiddenSnapshot?.takeIf {
                System.nanoTime() - it.createdAt < 30_000_000_000L
            } else publicSnapshot
        } else {
            invalidateMediaSnapshots()
            null
        }
        if (cached != null && (currentShowHidden || !hasHiddenPassword.value)) {
            publishSnapshot(cached)
            _isLoading.value = false
            return@loadRequest
        }
        _isLoading.value = true
        loadJob = viewModelScope.launch(loadDispatcher) {
            try {
                val currentSort = cached?.sort ?: sortOrder.value
                val result = if (cached != null) {
                    // PIN 잠금 뒤에는 외부 .nomedia 변경까지 확인한 일반 항목만 다시 게시한다.
                    repository.clearFolderHiddenCache()
                    val hiddenDirs = HashMap<String, Boolean>()
                    cached.items.filter { item ->
                        ensureActive()
                        val dir = repository.getDirectoryPath(item)
                        !item.isHidden && !item.displayName.startsWith(".") &&
                            !hiddenDirs.getOrPut(dir) { repository.isFolderHidden(dir) }
                    }
                } else repository.queryImages(currentSort, currentShowHidden)

                // 최신 세대 요청이고 현재 코루틴이 여전히 유효한 경우에만 상태 업데이트
                if (currentGen == loadGeneration.get() && isActive) {
                    val albums = repository.albumsOf(result, currentShowHidden)
                    val tree = repository.buildFolderTree(result)
                    val snapshot = MediaSnapshot(result, albums, tree, currentSort)
                    val visibleSnapshot = if (currentShowHidden) {
                        val visible = result.filterNot { it.isHidden }
                        MediaSnapshot(visible, repository.albumsOf(visible), repository.buildFolderTree(visible), currentSort)
                    } else snapshot
                    synchronized(hiddenAccessLock) {
                        if (com.np.gallery.data.PublicationGuard.permits(currentGen, loadGeneration.get(),
                                privacyGeneration, hiddenLockGeneration.value, currentShowHidden, showHidden.value, isActive)) {
                            favoritesStore.migrateLegacyIds(result)
                            publicSnapshot = visibleSnapshot
                            hiddenSnapshot = if (currentShowHidden) snapshot else null
                            publishSnapshot(snapshot)
                        }
                    }
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                // 이전 코루틴 취소 정상 무시
            } catch (e: Exception) {
                // 기타 예외 처리
            } finally {
                // 최신 세대 요청인 경우에만 로딩 상태를 false로 전환
                synchronized(hiddenAccessLock) {
                    if (currentGen == loadGeneration.get()) {
                        _isLoading.value = false
                    }
                }
            }
        }
    }


    fun setViewMode(mode: com.np.gallery.model.ViewMode) {
        clearSelection()
        viewMode.value = mode
        prefs.edit().putString(KEY_VIEW_MODE, mode.name).apply()
    }

    fun setExplorerPath(path: String?) {
        clearSelection()
        currentExplorerPath.value = path
    }

    fun navigateExplorerUp() {
        clearSelection()
        val current = currentExplorerPath.value ?: return
        if (!current.contains('/')) {
            currentExplorerPath.value = null
        } else {
            currentExplorerPath.value = current.substringBeforeLast('/')
        }
    }

    fun toggleTreeFolder(path: String) {
        val current = treeExpandedPaths.value.toMutableSet()
        if (current.contains(path)) {
            current.remove(path)
        } else {
            current.add(path)
        }
        treeExpandedPaths.value = current
    }

    fun selectTreeFolder(node: com.np.gallery.model.FolderNode?) {
        clearSelection()
        selectedTreeFolder.value = node?.takeIf { mayReadExplorer(File(it.absolutePath)) }
    }

    fun collapseAllTree() {
        treeExpandedPaths.value = emptySet()
    }

    fun setExplorerViewType(type: com.np.gallery.model.ExplorerViewType) {
        explorerViewType.value = type
        prefs.edit().putString(KEY_EXPLORER_VIEW_TYPE, type.prefValue).apply()
    }

    fun getStorageRoot(): File {
        return repository.getStorageRoot()
    }

    fun mayReadExplorer(dir: File, generation: Long = hiddenLockGeneration.value): Boolean =
        generation == hiddenLockGeneration.value && (showHidden.value || !repository.isFolderHidden(dir.absolutePath))

    fun getPhysicalSubFolders(parentDir: File): List<com.np.gallery.model.FolderNode> {
        val generation = hiddenLockGeneration.value
        if (!mayReadExplorer(parentDir, generation)) return emptyList()
        val result = repository.getPhysicalSubFolders(parentDir, showHidden.value, _items.value)
        return if (mayReadExplorer(parentDir, generation)) result else emptyList()
    }

    fun getMediaInPhysicalDir(dir: File): List<MediaItem> {
        val generation = hiddenLockGeneration.value
        val hidden = showHidden.value
        if (!mayReadExplorer(dir, generation)) return emptyList()
        val list = repository.getMediaInPhysicalDir(dir, _items.value, hidden).sortedFor(sortOrder.value)
        return synchronized(hiddenAccessLock) {
            if (!mayReadExplorer(dir, generation) || hidden != showHidden.value) emptyList()
            else list.also { items -> items.forEach { explorerMediaCache[it.id] = it } }
        }
    }

    private val explorerDisplayed = MutableStateFlow<Pair<String, List<MediaItem>>?>(null)

    fun publishExplorerMedia(dir: File, media: List<MediaItem>, generation: Long = hiddenLockGeneration.value) =
        synchronized(hiddenAccessLock) {
            if (mayReadExplorer(dir, generation) && (showHidden.value || media.none { it.isHidden }))
                explorerDisplayed.value = dir.absolutePath to media
        }

    fun setQuery(q: String) {
        query.value = q
    }

    // --- 검색 필터 (종류·기간·폴더): visibleItems 끝단에서 검색어와 AND로 적용. 검색창을 닫으면 초기화 ---
    private val _searchFilter = MutableStateFlow(com.np.gallery.data.SearchFilter.DEFAULT)
    val searchFilter: StateFlow<com.np.gallery.data.SearchFilter> = _searchFilter.asStateFlow()

    fun setSearchType(type: com.np.gallery.data.SearchMediaType) {
        _searchFilter.value = _searchFilter.value.copy(type = type)
    }

    // CUSTOM이 아닌 기간을 고르면 직접 선택한 날짜는 버린다
    fun setSearchPeriod(period: com.np.gallery.data.SearchPeriod) {
        _searchFilter.value = _searchFilter.value.copy(period = period, customStartUtcMillis = null, customEndUtcMillis = null)
    }

    /** DateRangePicker의 UTC 자정 millis 그대로 */
    fun setSearchCustomRange(startUtcMillis: Long, endUtcMillis: Long?) {
        _searchFilter.value = _searchFilter.value.copy(
            period = com.np.gallery.data.SearchPeriod.CUSTOM,
            customStartUtcMillis = startUtcMillis,
            customEndUtcMillis = endUtcMillis ?: startUtcMillis
        )
    }

    fun setSearchFolder(folderPath: String?) {
        _searchFilter.value = _searchFilter.value.copy(folderPath = folderPath)
    }

    fun resetSearchFilter() {
        _searchFilter.value = com.np.gallery.data.SearchFilter.DEFAULT
    }

    // 기본 필터면 목록을 그대로 통과(검색창이 닫혀 있을 때 비용 0)
    private suspend fun filterBySearch(list: List<MediaItem>, f: com.np.gallery.data.SearchFilter): List<MediaItem> =
        if (f.isDefault) list else withContext(Dispatchers.Default) {
            com.np.gallery.data.applySearchFilter(
                list, f, System.currentTimeMillis(), java.util.TimeZone.getDefault(), repository::getDirectoryPath
            )
        }

    fun setAlbumFilter(name: String?) {
        clearSelection()
        albumFilter.value = name
    }

    // albumFilter(Album.key) -> 화면 제목용 폴더 이름
    fun albumTitle(key: String?): String? =
        key?.let { if (it.startsWith("/")) it.trimEnd('/').substringAfterLast('/') else it }

    // 정렬 변경 + 저장 (목록 재조회 없이 visibleItems가 자동 반영)
    fun setSort(s: SortOrder) {
        sortOrder.value = s
        prefs.edit().putString(KEY_SORT, s.name).apply()
    }

    // 폴더 뷰 정렬 변경 + 저장
    fun setFolderSort(s: FolderSortOrder) {
        folderSortOrder.value = s
        prefs.edit().putString(KEY_FOLDER_SORT, s.name).apply()
    }

    // 커스텀 팔레트 활성화 (기존 ThemePalette 선택 해제)
    fun setCustomPalette(palette: CustomPalette) {
        activeCustomPalette.value = palette
        prefs.edit().putString(KEY_ACTIVE_CUSTOM_PALETTE, palette.id).apply()
    }

    // 커스텀 팔레트 비활성화 (일반 ThemePalette로 복귀)
    fun clearCustomPalette() {
        activeCustomPalette.value = null
        prefs.edit().remove(KEY_ACTIVE_CUSTOM_PALETTE).apply()
    }

    // 커스텀 팔레트 추가
    fun addCustomPalette(palette: CustomPalette) {
        val updated = customPalettes.value.toMutableList()
        updated.add(palette)
        customPalettes.value = updated
        saveCustomPalettes(updated)
        // 새로 추가된 팔레트 즉시 활성화
        setCustomPalette(palette)
    }

    // 커스텀 팔레트 삭제
    fun deleteCustomPalette(paletteId: String) {
        val updated = customPalettes.value.filter { it.id != paletteId }
        customPalettes.value = updated
        saveCustomPalettes(updated)
        if (activeCustomPalette.value?.id == paletteId) {
            clearCustomPalette()
        }
    }


    fun setColumns(c: Int) {
        val v = c.coerceIn(2, 6)
        columns.value = v
        prefs.edit().putInt(KEY_COLUMNS, v).apply()
    }

    // 목록 보기를 켠 화면 키 집합 (MediaListScreen.TIMELINE / ALBUM / EXPLORER). 화면마다 따로 기억한다.
    val listModeScreens = MutableStateFlow<Set<String>>(prefs.getStringSet(KEY_LIST_MODE_SCREENS, null)?.toSet() ?: emptySet())

    fun setListMode(screen: String, enabled: Boolean) {
        val next = if (enabled) listModeScreens.value + screen else listModeScreens.value - screen
        listModeScreens.value = next
        prefs.edit().putStringSet(KEY_LIST_MODE_SCREENS, next).apply()
    }

    fun setThemePalette(palette: ThemePalette) {
        themePalette.value = palette
        // 일반 팔레트 선택 시 커스텀 팔레트 비활성화
        clearCustomPalette()
        prefs.edit().putString(KEY_THEME_PALETTE, palette.id).apply()
        when {
            palette.isLightOnly -> {
                setTheme(false)
                setAmoledDark(false)
            }
            palette == ThemePalette.MIDNIGHT_DARK -> {
                setTheme(true)
                setAmoledDark(false)
            }
            palette == ThemePalette.AMOLED_BLACK -> {
                setTheme(true)
                setAmoledDark(true)
            }
        }
    }

    // null = 시스템 설정 따름
    fun setTheme(b: Boolean?) {
        darkTheme.value = b
        val e = prefs.edit()
        if (b == null) e.remove(KEY_THEME) else e.putBoolean(KEY_THEME, b)
        e.apply()
    }

    fun setAmoledDark(enabled: Boolean) {
        amoledDark.value = enabled
        prefs.edit().putBoolean(KEY_AMOLED_DARK, enabled).apply()
    }

    fun setGroupByDate(enabled: Boolean) {
        groupByDate.value = enabled
        prefs.edit().putBoolean(KEY_GROUP_BY_DATE, enabled).apply()
    }

    fun setAlbumViewMode(mode: AlbumViewMode) {
        albumViewMode.value = mode
        prefs.edit().putString(KEY_ALBUM_VIEW_MODE, mode.name).apply()
    }

    fun setReduceMotion(value: Boolean) {
        reduceMotion.value = value
        prefs.edit().putBoolean("reduce_motion", value).apply()
    }

    fun setOpaqueSurfaces(value: Boolean) {
        opaqueSurfaces.value = value
        prefs.edit().putBoolean("opaque_surfaces", value).apply()
    }

    fun setSlideshowIntervalSeconds(seconds: Int) {
        val valid = if (seconds in listOf(2, 3, 5)) seconds else 3
        slideshowIntervalSeconds.value = valid
        prefs.edit().putInt(KEY_SLIDESHOW_INTERVAL, valid).apply()
    }

    fun toggleShowHidden() {
        val next = !showHidden.value
        setShowHidden(next)
    }

    fun setShowHidden(show: Boolean) = synchronized(hiddenAccessLock) {
        if (!show && hasHiddenPassword.value && showHidden.value) { lockHidden(); return@synchronized }
        // .nomedia 폴더는 MediaStore에 없어 파일 시스템을 직접 훑어야 하므로 모든 파일 접근이 필요
        if (show) requireAllFilesAccess(str(R.string.core_feature_hidden_and_files))
        showHidden.value = show
        hiddenSessionJob?.cancel()
        if (show && hasHiddenPassword.value) hiddenSessionJob = viewModelScope.launch {
            kotlinx.coroutines.delay(3 * 60 * 1000L)
            lockHidden()
        }
        // A PIN unlock is process-only, never a persisted visibility preference.
        if (hasHiddenPassword.value) prefs.edit().remove(KEY_SHOW_HIDDEN).apply()
        else prefs.edit().putBoolean(KEY_SHOW_HIDDEN, show).apply()
        load(reuseCached = true)
        loadTrash()
    }

    /** Synchronously revoke private projections before any asynchronous reload. */
    fun lockHidden() = synchronized(hiddenAccessLock) {
        if (!hasHiddenPassword.value || !showHidden.value) return@synchronized
        showHidden.value = false
        hiddenSessionJob?.cancel()
        hiddenSessionJob = null
        prefs.edit().remove(KEY_SHOW_HIDDEN).apply()
        clearViewerItems()
        clearSelection()
        clearUndo()
        _clipboard.value = null
        query.value = ""
        albumFilter.value = null
        _searchFilter.value = com.np.gallery.data.SearchFilter.DEFAULT
        explorerMediaCache.clear()
        repository.clearFolderHiddenCache()
        currentExplorerPath.value = null
        selectedTreeFolder.value = null
        explorerDisplayed.value = null
        treeExpandedPaths.value = emptySet()
        hiddenSnapshot = null
        _items.value = emptyList()
        _trashItems.value = emptyList()
        _albums.value = emptyList()
        _folderTree.value = emptyList()
        hiddenLockGeneration.value += 1
        refreshCurrentExplorer()
        load(reuseCached = true)
    }

    fun getHiddenPasswordHash(): String? {
        return securePrefs.getString(KEY_HIDDEN_PASSWORD, null)
    }

    fun setHiddenPassword(hash: String) {
        securePrefs.edit().putString(KEY_HIDDEN_PASSWORD, hash).apply()
        hasHiddenPassword.value = true
        prefs.edit().remove(KEY_SHOW_HIDDEN).apply()
        if (showHidden.value) setShowHidden(true) else _trashItems.value = emptyList()
    }

    fun removeHiddenPassword() {
        securePrefs.edit().remove(KEY_HIDDEN_PASSWORD).apply()
        hasHiddenPassword.value = false
        loadTrash()
    }

    fun setAppBackground(
        uri: String?,
        alpha: Float = appBackgroundAlpha.value,
        scale: Float = appBackgroundScale.value,
        offsetX: Float = appBackgroundOffsetX.value,
        offsetY: Float = appBackgroundOffsetY.value
    ) {
        appBackgroundUri.value = uri
        appBackgroundAlpha.value = alpha
        appBackgroundScale.value = scale
        appBackgroundOffsetX.value = offsetX
        appBackgroundOffsetY.value = offsetY
        val e = prefs.edit()
        if (uri == null) {
            e.remove(KEY_APP_BACKGROUND_URI)
            e.remove(KEY_APP_BG_SCALE)
            e.remove(KEY_APP_BG_OFFSET_X)
            e.remove(KEY_APP_BG_OFFSET_Y)
        } else {
            e.putString(KEY_APP_BACKGROUND_URI, uri)
            e.putFloat(KEY_APP_BG_SCALE, scale)
            e.putFloat(KEY_APP_BG_OFFSET_X, offsetX)
            e.putFloat(KEY_APP_BG_OFFSET_Y, offsetY)
        }
        e.putFloat(KEY_APP_BACKGROUND_ALPHA, alpha)
        e.apply()
    }

    fun setAppBackgroundTransform(scale: Float, offsetX: Float, offsetY: Float) {
        appBackgroundScale.value = scale
        appBackgroundOffsetX.value = offsetX
        appBackgroundOffsetY.value = offsetY
        prefs.edit()
            .putFloat(KEY_APP_BG_SCALE, scale)
            .putFloat(KEY_APP_BG_OFFSET_X, offsetX)
            .putFloat(KEY_APP_BG_OFFSET_Y, offsetY)
            .apply()
    }

    fun setFolderCardAlpha(alpha: Float) {
        folderCardAlpha.value = alpha
        prefs.edit().putFloat(KEY_FOLDER_CARD_ALPHA, alpha).apply()
    }

    fun setAppBackgroundAlpha(alpha: Float) {
        appBackgroundAlpha.value = alpha
        prefs.edit().putFloat(KEY_APP_BACKGROUND_ALPHA, alpha).apply()
    }

    fun clearAppBackground() {
        setAppBackground(null, alpha = 0.25f, scale = 1f, offsetX = 0f, offsetY = 0f)
    }

    fun hideFolder(folderPath: String) {
        if (!requireAllFilesAccess(str(R.string.core_feature_hide_folder))) return
        viewModelScope.launch {
            repository.hideFolder(folderPath)
            load()
        }
    }

    fun unhideFolder(folderPath: String) {
        if (!requireAllFilesAccess(str(R.string.core_feature_unhide_folder))) return
        viewModelScope.launch {
            repository.unhideFolder(folderPath)
            load()
        }
    }


    private fun selectableId(id: Long): Boolean {
        if (!hasHiddenPassword.value || showHidden.value) return true
        val item = _items.value.firstOrNull { it.id == id } ?: explorerMediaCache[id]
        return item != null && !item.isHidden
    }

    fun toggleSelect(id: Long) {
        if (!selectableId(id)) return
        _selection.update { cur ->
            if (cur.contains(id)) cur - id else cur + id
        }
    }

    // 드래그 다중 선택: 계산된 선택 집합으로 통째로 교체
    fun setSelection(ids: Set<Long>) {
        _selection.value = ids.filter(::selectableId).toSet()
    }

    fun toggleSelectFolder(path: String) {
        val folder = resolveFolder(path)
        if (hasHiddenPassword.value && !showHidden.value && (folder == null || !mayReadExplorer(folder))) return
        _selectedFolders.update { cur ->
            if (cur.contains(path)) cur - path else cur + path
        }
    }

    fun isFolderSelected(path: String): Boolean = _selectedFolders.value.contains(path)

    fun clearSelection() {
        _selection.value = emptySet()
        _selectedFolders.value = emptySet()
    }

    // 주어진 경로 또는 버킷명으로부터 실제 폴더 File 객체를 해석합니다.
    fun resolveFolder(pathOrName: String): File? {
        val f = File(pathOrName)
        if (f.exists() && f.isDirectory) return f
        val album = _albums.value.find { it.name == pathOrName || it.folderPath == pathOrName }
        if (album != null && album.folderPath.isNotBlank()) {
            val af = File(album.folderPath)
            if (af.exists() && af.isDirectory) return af
        }
        val media = _items.value.find { it.bucketName == pathOrName }
        if (media != null && media.fullPath.isNotBlank()) {
            val parent = File(media.fullPath).parentFile
            if (parent != null && parent.exists() && parent.isDirectory) return parent
        }
        return null
    }

    // 폴더 이름 변경
    fun renameFolder(folderPath: String, newName: String, onResult: (Boolean, String) -> Unit) {
        if (!requireAllFilesAccess(str(R.string.core_feature_rename_folder))) return
        clearUndo()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // 같은 볼륨이면 rename 한 번이라 진행 카드가 뜨지 않고, 복사 폴백일 때만 파일 단위 진행·취소가 보인다
                val fileCount = withContext(Dispatchers.IO) { countFilesInFolders(listOf(folderPath)) }
                val result = runTracked(OperationKind.RENAME, fileCount) { control ->
                    repository.renameFolder(folderPath, newName, control)
                }
                result.fold(
                    onSuccess = { newPath ->
                        clearSelection()
                        val oldName = File(folderPath).name
                        val oldAbs = File(folderPath).absolutePath
                        when (albumFilter.value) {
                            oldAbs -> setAlbumFilter(newPath)
                            oldName -> setAlbumFilter(newName)
                        }
                        favoritesStore.onFolderMoved(oldAbs, newPath)
                        load()
                        refreshCurrentExplorer()
                        onResult(true, newPath)
                        // 미디어스캐너가 늦게 끝나도 mediaStoreObserver가 변경을 받아 다시 읽는다
                    },
                    onFailure = { err ->
                        onResult(false, err.message ?: str(R.string.core_rename_folder_failed))
                    }
                )
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun getSelectedMediaItems(): List<MediaItem> = synchronized(hiddenAccessLock) {
        val ids = _selection.value
        if (ids.isEmpty()) return@synchronized emptyList()
        val allKnown = mutableMapOf<Long, MediaItem>()
        _items.value.forEach { allKnown[it.id] = it }
        // explorerMediaCache에는 탐색기에서 표시된 모든 파일이 캐시됨
        explorerMediaCache.forEach { (k, v) -> allKnown[k] = v }
        currentViewerItems.value?.forEach { allKnown[it.id] = it }
        ids.mapNotNull { allKnown[it] }.filter { showHidden.value || !it.isHidden }
    }


    // 클립보드: 이동 대기 (권한이 없으면 false — 호출 측은 안내 토스트를 띄우지 않음)
    fun startMoveSelection(): Boolean {
        if (!requireAllFilesAccess(str(R.string.core_feature_move_files))) return false
        val selectedMedia = getSelectedMediaItems()
        val selectedDirs = _selectedFolders.value.toList()
        if (selectedMedia.isNotEmpty() || selectedDirs.isNotEmpty()) {
            _clipboard.value = ClipboardState(
                op = ClipboardOp.MOVE,
                mediaItems = selectedMedia,
                folderPaths = selectedDirs
            )
            clearSelection()
            return true
        }
        return false
    }

    // 클립보드: 복사 대기
    fun startCopySelection(): Boolean {
        if (!requireAllFilesAccess(str(R.string.core_feature_copy_files))) return false
        val selectedMedia = getSelectedMediaItems()
        val selectedDirs = _selectedFolders.value.toList()
        if (selectedMedia.isNotEmpty() || selectedDirs.isNotEmpty()) {
            _clipboard.value = ClipboardState(
                op = ClipboardOp.COPY,
                mediaItems = selectedMedia,
                folderPaths = selectedDirs
            )
            clearSelection()
            return true
        }
        return false
    }

    fun cancelClipboard() {
        _clipboard.value = null
    }

    // 현재 디렉토리에 붙여넣기(이동 또는 복사) 실행
    fun executePasteToCurrent(targetDir: File, onDone: (Int) -> Unit) {
        if (!requireAllFilesAccess(str(R.string.core_feature_paste))) return
        val state = _clipboard.value ?: run {
            onDone(0)
            return
        }
        clearUndo()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                var count = 0
                val isMove = state.op == ClipboardOp.MOVE
                // 이동은 이미 대상 폴더에 있는 항목을 뺀다 (복사는 같은 폴더에도 _1 사본을 만든다)
                val mediaTargets = if (!isMove) state.mediaItems else state.mediaItems.filter { item ->
                    val p = File(item.fullPath).parentFile
                    p == null || p.absolutePath != targetDir.absolutePath
                }
                val folderTargets = if (!isMove) state.folderPaths else state.folderPaths.filter { path ->
                    val f = File(path)
                    f.parentFile?.absolutePath != targetDir.absolutePath && f.absolutePath != targetDir.absolutePath
                }
                // 진행률 분모: 미디어 수 + 폴더 안 파일 수
                val folderFiles = if (folderTargets.isEmpty()) 0 else withContext(Dispatchers.IO) { countFilesInFolders(folderTargets) }
                val requested = mediaTargets.size + folderTargets.size
                var undo: UndoRecord? = null
                var stoppedEarly = false
                runTracked(if (isMove) OperationKind.MOVE else OperationKind.COPY, mediaTargets.size + folderFiles) { control ->
                    if (isMove) {
                        var moveResult: BatchOperationResult<MediaItem>? = null
                        var folderResult: BatchOperationResult<String>? = null
                        if (mediaTargets.isNotEmpty()) {
                            val r = repository.moveMediaItems(mediaTargets, targetDir, control)
                            moveResult = r
                            favoritesStore.onItemsMoved(r)
                            val movedCount = r.successCount
                            count += movedCount
                            if (movedCount > 0) {
                                val movedIds = r.successfulItems.map { it.id }.toSet()
                                val movedPaths = r.successfulItems.map { it.fullPath }.filter { it.isNotBlank() }.toSet()
                                _items.update { cur -> cur.filterNot { it.id in movedIds || it.fullPath in movedPaths } }
                                currentViewerItems.update { list -> list?.filterNot { it.id in movedIds || it.fullPath in movedPaths } }
                                movedIds.forEach { explorerMediaCache.remove(it) }
                            }
                        }
                        if (folderTargets.isNotEmpty() && !control.isCancelled) {
                            val fr = repository.moveFolders(folderTargets, targetDir, control)
                            folderResult = fr
                            for (r in fr.results) {
                                val target = r.targetPath
                                if (r.isSuccess && target != null) favoritesStore.onFolderMoved(File(r.item).absolutePath, target)
                            }
                            count += fr.successCount
                        }
                        undo = UndoRecords.forMove(moveResult, folderResult)
                    } else {
                        val copyResult = if (mediaTargets.isNotEmpty()) repository.copyMediaItems(mediaTargets, targetDir, control) else null
                        count += copyResult?.successCount ?: 0
                        val folderCopy = if (folderTargets.isNotEmpty() && !control.isCancelled) {
                            repository.copyFoldersDetailed(folderTargets, targetDir, control)
                        } else null
                        count += folderCopy?.successCount ?: 0
                        undo = UndoRecords.forCopy(copyResult, folderCopy)
                    }
                    stoppedEarly = control.stoppedEarly
                }
                postOperationResult(if (isMove) OperationKind.MOVE else OperationKind.COPY, undo, count, requested, stoppedEarly)
                _clipboard.value = null
                load()
                refreshCurrentExplorer()
                onDone(count)
                // 미디어스캐너 인덱싱이 늦게 끝나도 mediaStoreObserver가 변경을 받아 다시 읽는다
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * 현재 사용자가 화면에서 보고 있는 폴더/위치의 미디어 목록만 반환합니다.
     * - 앨범 상세 보기: 해당 앨범 미디어만
     * - 탐색기(브라우저): 현재 진입한 특정 폴더 직속 미디어만 (전체 갤러리 미디어 제외)
     * - 폴더 트리: 선택된 특정 트리 폴더 미디어만
     * - 타임라인(모든 사진): 전체 미디어
     */
    fun getCurrentlyDisplayedItems(): List<MediaItem> {
        val generation = hiddenLockGeneration.value
        val snapshot = displayedItemsSnapshot()
        return synchronized(hiddenAccessLock) {
            if (generation != hiddenLockGeneration.value) emptyList()
            else if (showHidden.value) snapshot else snapshot.filterNot { it.isHidden }
        }
    }

    private fun displayedItemsSnapshot(): List<MediaItem> {
        val filter = albumFilter.value
        if (!filter.isNullOrEmpty()) {
            return visibleItems.value
        }

        if (viewMode.value == com.np.gallery.model.ViewMode.EXPLORER) {
            val targetDir = if (explorerViewType.value == com.np.gallery.model.ExplorerViewType.TREE) {
                val node = selectedTreeFolder.value ?: return emptyList()
                File(node.absolutePath)
            } else {
                val root = getStorageRoot()
                val currentPath = currentExplorerPath.value
                if (currentPath.isNullOrBlank()) root else File(root, currentPath)
            }
            // 탐색기 화면이 이미 IO에서 읽어 둔 목록을 우선 사용 (메인 스레드에서 폴더를 다시 읽지 않음)
            explorerDisplayed.value?.let { (dir, media) ->
                if (dir == targetDir.absolutePath) return media
            }
            return getMediaInPhysicalDir(targetDir)
        }

        if (viewMode.value == com.np.gallery.model.ViewMode.TIMELINE) {
            return visibleItems.value
        }

        return emptyList()
    }

    // 현재 보고 있는 화면/폴더의 항목만 전체 선택 (다른 폴더 미디어 침범 원천 방지)
    fun selectAllVisible() {
        val displayed = getCurrentlyDisplayedItems()
        if (displayed.isEmpty()) return
        val displayedIds = displayed.map { it.id }.toSet()

        // 이미 현재 폴더 항목들이 모두 선택되어 있으면 선택 해제(토글), 아니면 현재 폴더 항목들만 선택
        if (_selection.value == displayedIds) {
            _selection.value = emptySet()
        } else {
            _selection.value = displayedIds
        }
    }

    // 선택 항목 삭제 (초고속 Optimistic UI 반영)
    fun requestDeleteSelected() {
        val ids = _selection.value
        val folderPaths = _selectedFolders.value.toList()
        if (ids.isEmpty() && folderPaths.isEmpty()) return
        if (_isDeleteInProgress.value || _pendingDeleteOp.value != null) return
        val targetItems = getSelectedMediaItems()
        clearUndo()
        invalidateMediaSnapshots()

        // 1. Optimistic UI: 화면에서 0ms 즉시 제거 & 선택 해제
        if (ids.isNotEmpty()) {
            val targetPaths = targetItems.map { it.fullPath }.filter { it.isNotBlank() }.toSet()
            _items.update { cur -> cur.filterNot { it.id in ids || (it.fullPath.isNotBlank() && it.fullPath in targetPaths) } }
            currentViewerItems.update { list -> list?.filterNot { it.id in ids || (it.fullPath.isNotBlank() && it.fullPath in targetPaths) } }
            ids.forEach { explorerMediaCache.remove(it) }
        }
        clearSelection()
        _albums.value = repository.albumsOf(_items.value, showHidden.value)
        _folderTree.value = repository.buildFolderTree(_items.value)
        refreshCurrentExplorer()

        // 2. 백그라운드 처리: 미디어 파일 및 폴더 삭제
        _isDeleteInProgress.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Environment.isExternalStorageManager()
                } else {
                    true
                }

                val allTargetItems = targetItems.toMutableList()
                val scopedStorageFolderUris = mutableListOf<Uri>()

                if (trashEnabled.value && useSystemTrash()) {
                    // '모든 파일 접근' 권한이 없는 Android 11+: 시스템 휴지통으로 보냄 (사용자 확인 창 1회)
                    for (path in folderPaths) {
                        val dir = File(path)
                        if (dir.exists() && dir.isDirectory) {
                            scopedStorageFolderUris.addAll(repository.queryMediaUrisInDirectory(dir.absolutePath))
                        }
                    }
                    val uris = (allTargetItems.map { it.uri }.filter { it.scheme == "content" } + scopedStorageFolderUris).distinct()
                    // MediaStore에 없는 파일(file:// 항목)은 이 권한 없이 휴지통으로 보낼 수 없다 → 조용히 되살아나지 않게 안내
                    if (allTargetItems.any { it.uri.scheme != "content" }) {
                        showToast(str(R.string.core_system_trash_unindexed))
                    }
                    val sender = repository.createTrashRequest(uris, trash = true)
                    if (sender != null) {
                        val trashOp = PendingDeleteOperation(
                            uris = uris,
                            folderPaths = folderPaths,
                            mediaItems = allTargetItems,
                            isTrash = true,
                            intentSender = sender
                        )
                        // 승인되면(onDeleteConfirmed) 되돌리기 스낵바를 띄운다
                        pendingSystemTrash = trashOp.id to uris
                        _pendingDeleteOp.value = trashOp
                        return@launch
                    }
                    load()
                    refreshCurrentExplorer()
                } else if (trashEnabled.value) {
                    var totalFailures = 0
                    // 폴더 안 미디어를 먼저 모아 전체 개수로 진행률을 낸다
                    val folderMedia = folderPaths.mapNotNull { path ->
                        val dir = File(path)
                        if (!dir.exists() || !dir.isDirectory) return@mapNotNull null
                        val files = dir.walkTopDown().filter { it.isFile && MediaConstants.isSupported(it.extension) }.toList()
                        dir to files.map { file ->
                            MediaItem(
                                id = com.np.gallery.model.syntheticMediaId(file.absolutePath),
                                uri = Uri.fromFile(file),
                                displayName = file.name,
                                dateTaken = file.lastModified(),
                                dateModified = file.lastModified() / 1000,
                                width = 0, height = 0,
                                size = file.length(),
                                bucketName = dir.name,
                                mimeType = MediaConstants.getMimeType(file.extension),
                                isVideo = MediaConstants.isVideo(file.extension),
                                orientation = 0,
                                fullPath = file.absolutePath,
                                relativePath = dir.name
                            )
                        }
                    }
                    val total = allTargetItems.size + folderMedia.sumOf { it.second.size }
                    val batches = mutableListOf<TrashBatchResult>()
                    var stoppedEarly = false
                    runTracked(OperationKind.TRASH, total) { control ->
                        for ((dir, mediaItems) in folderMedia) {
                            if (control.isCancelled) break
                            var allFolderFilesSucceeded = true
                            if (mediaItems.isNotEmpty()) {
                                val trashResult = trashManager.moveToTrash(mediaItems, control)
                                batches += trashResult
                                // 취소로 일부만 처리했으면 폴더는 남긴다
                                if (!trashResult.isAllSuccess || trashResult.results.size < mediaItems.size) {
                                    allFolderFilesSucceeded = false
                                    totalFailures += trashResult.failureCount
                                }
                            }
                            // P0-1: 모든 대상 파일의 휴지통 보관이 성공한 경우에만 비어 있는 디렉터리를 아래에서 위로 제거
                            // 미디어가 아닌 파일이 있으면 deleteEmptyDirectoriesBottomUp이 폴더를 삭제하지 않고 보존함
                            if (allFolderFilesSucceeded) {
                                deleteEmptyDirectoriesBottomUp(dir)
                            }
                        }

                        if (allTargetItems.isNotEmpty() && !control.isCancelled) {
                            val batchResult = trashManager.moveToTrash(allTargetItems, control)
                            batches += batchResult
                            if (!batchResult.isAllSuccess) {
                                totalFailures += batchResult.failureCount
                            }
                        }
                        stoppedEarly = control.stoppedEarly
                    }
                    postOperationResult(
                        OperationKind.TRASH,
                        UndoRecords.forAppTrash(batches),
                        batches.sumOf { it.successCount },
                        total,
                        stoppedEarly
                    )

                    if (totalFailures > 0) {
                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(
                                getApplication(),
                                str(R.string.core_trash_move_failed_count, totalFailures),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    loadTrash()
                    load()
                    refreshCurrentExplorer()
                } else {
                    // 영구 삭제 모드
                    if (hasAllFilesAccess) {
                        val resolver = getApplication<Application>().contentResolver
                        for (path in folderPaths) {
                            val dir = File(path)
                            if (dir.exists() && dir.isDirectory) {
                                val files = dir.walkTopDown().filter { it.isFile && MediaConstants.isSupported(it.extension) }.toList()
                                for (file in files) {
                                    try { file.setWritable(true); file.delete() } catch (_: Exception) {}
                                    try {
                                        resolver.delete(
                                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                            "${MediaStore.MediaColumns.DATA} = ?",
                                            arrayOf(file.absolutePath)
                                        )
                                    } catch (_: Exception) {}
                                    try {
                                        resolver.delete(
                                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                            "${MediaStore.MediaColumns.DATA} = ?",
                                            arrayOf(file.absolutePath)
                                        )
                                    } catch (_: Exception) {}
                                }
                                // 실제로 비어 있는 디렉터리만 아래에서 위로 안전하게 제거 (deleteRecursively 금지)
                                deleteEmptyDirectoriesBottomUp(dir)
                            }
                        }
                        if (allTargetItems.isNotEmpty()) {
                            repository.deleteMediaItems(allTargetItems)
                        }
                        load()
                        refreshCurrentExplorer()
                    } else {
                        // Scoped Storage: OS 삭제 다이얼로그 요청
                        for (path in folderPaths) {
                            val dir = File(path)
                            if (dir.exists() && dir.isDirectory) {
                                val urisInDir = repository.queryMediaUrisInDirectory(dir.absolutePath)
                                scopedStorageFolderUris.addAll(urisInDir)
                            }
                        }

                        val urisToDelete = (allTargetItems.map { it.uri } + scopedStorageFolderUris).distinct()
                        if (urisToDelete.isNotEmpty()) {
                            val intentSender = repository.delete(urisToDelete)
                            if (intentSender != null) {
                                val op = PendingDeleteOperation(
                                    uris = urisToDelete,
                                    folderPaths = folderPaths,
                                    mediaItems = allTargetItems,
                                    isTrash = false,
                                    intentSender = intentSender
                                )
                                _pendingDeleteOp.value = op
                                return@launch
                            } else {
                                for (p in folderPaths) {
                                    val dir = File(p)
                                    if (dir.exists() && dir.isDirectory) {
                                        deleteEmptyDirectoriesBottomUp(dir)
                                    }
                                }
                                load()
                                refreshCurrentExplorer()
                            }
                        } else {
                            // P1-9: URI 조회 결과가 비었다고 폴더를 임의로 직접 삭제하지 않음 (조회 실패와 실제 빈 폴더 구분)
                            for (p in folderPaths) {
                                val dir = File(p)
                                if (dir.exists() && dir.isDirectory) {
                                    val children = dir.listFiles()
                                    if (children != null && children.isEmpty()) {
                                        try { dir.delete() } catch (_: Exception) {}
                                    }
                                }
                            }
                            load()
                            refreshCurrentExplorer()
                        }
                    }
                }
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    val sender = e.userAction.actionIntent.intentSender
                    val op = PendingDeleteOperation(
                        uris = targetItems.map { it.uri },
                        folderPaths = folderPaths,
                        mediaItems = targetItems,
                        isTrash = false,
                        intentSender = sender
                    )
                    _pendingDeleteOp.value = op
                    return@launch
                } else {
                    load()
                    refreshCurrentExplorer()
                }
            } catch (e: Exception) {
                load()
                refreshCurrentExplorer()
            } finally {
                if (_pendingDeleteOp.value == null) {
                    _isDeleteInProgress.value = false
                }
            }
        }
    }

    // 선택 항목 다른 폴더로 이동
    fun moveSelectedItems(targetDir: java.io.File, onDone: (Int) -> Unit) {
        if (!requireAllFilesAccess(str(R.string.core_feature_move_files))) return
        val selectedMedia = getSelectedMediaItems()
        if (selectedMedia.isEmpty()) {
            onDone(0)
            return
        }
        clearUndo()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                var stoppedEarly = false
                val moveResult = runTracked(OperationKind.MOVE, selectedMedia.size) { control ->
                    repository.moveMediaItems(selectedMedia, targetDir, control).also { stoppedEarly = control.stoppedEarly }
                }
                favoritesStore.onItemsMoved(moveResult)
                val movedCount = moveResult.successCount
                val movedIds = moveResult.successfulItems.map { it.id }.toSet()
                _items.update { cur -> cur.filterNot { it.id in movedIds } }
                currentViewerItems.update { list -> list?.filterNot { it.id in movedIds } }
                movedIds.forEach { explorerMediaCache.remove(it) }
                _selection.update { cur -> cur - movedIds }
                postOperationResult(OperationKind.MOVE, UndoRecords.forMove(moveResult, null), movedCount, selectedMedia.size, stoppedEarly)
                load()
                onDone(movedCount)
            } finally {
                _isLoading.value = false
            }
        }
    }

    // 선택 항목 다른 폴더로 복사
    fun copySelectedItems(targetDir: java.io.File, onDone: (Int) -> Unit) {
        if (!requireAllFilesAccess(str(R.string.core_feature_copy_files))) return
        val selectedMedia = getSelectedMediaItems()
        if (selectedMedia.isEmpty()) {
            onDone(0)
            return
        }
        clearUndo()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                var stoppedEarly = false
                val copyResult = runTracked(OperationKind.COPY, selectedMedia.size) { control ->
                    repository.copyMediaItems(selectedMedia, targetDir, control).also { stoppedEarly = control.stoppedEarly }
                }
                clearSelection()
                postOperationResult(OperationKind.COPY, UndoRecords.forCopy(copyResult, null), copyResult.successCount, selectedMedia.size, stoppedEarly)
                load()
                onDone(copyResult.successCount)
            } finally {
                _isLoading.value = false
            }
        }
    }

    // 새 앨범(폴더) 생성 및 선택 항목 이동
    fun createNewAlbum(targetDir: File, moveSelected: Boolean, onDone: (Boolean) -> Unit) {
        if (!requireAllFilesAccess(str(if (moveSelected) R.string.core_feature_move_to_new_folder else R.string.core_feature_create_folder))) return
        if (moveSelected) clearUndo()
        viewModelScope.launch {
            _isLoading.value = true
            try {
                withContext(Dispatchers.IO) {
                    if (!targetDir.isDirectory && !targetDir.mkdirs()) throw java.io.IOException("mkdirs failed: $targetDir")
                    repository.addCreatedFolder(targetDir.absolutePath)
                }
                if (moveSelected && _selection.value.isNotEmpty()) {
                    val selectedMedia = getSelectedMediaItems()
                    if (selectedMedia.isNotEmpty()) {
                        var stoppedEarly = false
                        val moveResult = runTracked(OperationKind.MOVE, selectedMedia.size) { control ->
                            repository.moveMediaItems(selectedMedia, targetDir, control).also { stoppedEarly = control.stoppedEarly }
                        }
                        favoritesStore.onItemsMoved(moveResult)
                        val movedIds = moveResult.successfulItems.map { it.id }.toSet()
                        _items.update { cur -> cur.filterNot { it.id in movedIds } }
                        currentViewerItems.update { list -> list?.filterNot { it.id in movedIds } }
                        movedIds.forEach { explorerMediaCache.remove(it) }
                        _selection.update { cur -> cur - movedIds }
                        postOperationResult(OperationKind.MOVE, UndoRecords.forMove(moveResult, null), moveResult.successCount, selectedMedia.size, stoppedEarly)
                    }
                    if (_selection.value.isEmpty()) {
                        clearSelection()
                    }
                }
                load()
                refreshCurrentExplorer()
                onDone(true)
            } catch (e: Exception) {
                e.printStackTrace()
                onDone(false)
            } finally {
                _isLoading.value = false
            }
        }
    }

    // 디스크 캐시 용량 계산 (바이트)
    fun getDiskCacheSize(): Long {
        val context = getApplication<Application>()
        var totalSize = 0L
        totalSize += getFolderSize(context.cacheDir)
        context.externalCacheDir?.let {
            totalSize += getFolderSize(it)
        }
        return totalSize
    }

    private fun getFolderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var size = 0L
        dir.listFiles()?.forEach { file ->
            size += if (file.isDirectory) getFolderSize(file) else file.length()
        }
        return size
    }

    // 디스크 캐시 비우기
    fun clearDiskCache(onDone: () -> Unit) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val context = getApplication<Application>()
            try {
                context.cacheDir.listFiles()?.forEach { file ->
                    file.deleteRecursively()
                }
                context.externalCacheDir?.listFiles()?.forEach { file ->
                    file.deleteRecursively()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onDone()
            }
        }
    }

    // --- 즐겨찾기: 파일 절대경로로 저장 (FavoritesStore에 위임) ---
    fun toggleFavorite(item: MediaItem) {
        favoritesStore.toggle(item.fullPath)
    }

    fun isFavorite(item: MediaItem): Boolean = favoritesStore.isFavorite(item.fullPath)

    fun deleteSingle(id: Long) {
        val allKnown = mutableMapOf<Long, MediaItem>()
        _items.value.forEach { allKnown[it.id] = it }
        explorerMediaCache.forEach { (k, v) -> allKnown[k] = v }
        getCurrentlyDisplayedItems().forEach { allKnown[it.id] = it }
        currentViewerItems.value?.forEach { allKnown[it.id] = it }
        val item = allKnown[id] ?: return

        if (_isDeleteInProgress.value || _pendingDeleteOp.value != null) return
        clearUndo()
        invalidateMediaSnapshots()

        // 1. Optimistic UI: 화면에서 0ms 즉시 제거
        val path = item.fullPath
        _items.update { cur -> cur.filterNot { it.id == id || (path.isNotBlank() && it.fullPath == path) } }
        currentViewerItems.update { list -> list?.filterNot { it.id == id || (path.isNotBlank() && it.fullPath == path) } }
        explorerMediaCache.remove(id)
        _albums.value = repository.albumsOf(_items.value, showHidden.value)
        _folderTree.value = repository.buildFolderTree(_items.value)
        refreshCurrentExplorer()

        // 2. 백그라운드 처리: 휴지통 ON이면 휴지통 이동, OFF면 영구 삭제
        _isDeleteInProgress.value = true
        viewModelScope.launch {
            try {
                if (trashEnabled.value && useSystemTrash() && item.uri.scheme == "content") {
                    // '모든 파일 접근' 권한 없이 Android 11+ 시스템 휴지통 사용
                    val sender = repository.createTrashRequest(listOf(item.uri), trash = true)
                    if (sender != null) {
                        _pendingDeleteOp.value = PendingDeleteOperation(
                            uris = listOf(item.uri),
                            folderPaths = emptyList(),
                            mediaItems = listOf(item),
                            isTrash = true,
                            intentSender = sender
                        )
                        return@launch
                    }
                    load()
                    refreshCurrentExplorer()
                } else if (trashEnabled.value) {
                    val result = trashManager.moveToTrash(listOf(item))
                    if (result.isAllSuccess) {
                        loadTrash()
                    } else {
                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(getApplication(), str(R.string.core_trash_move_failed), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    load()
                    refreshCurrentExplorer()
                } else {
                    val intentSender = repository.deleteMediaItems(listOf(item))
                    if (intentSender != null) {
                        val op = PendingDeleteOperation(
                            uris = listOf(item.uri),
                            folderPaths = emptyList(),
                            mediaItems = listOf(item),
                            isTrash = false,
                            intentSender = intentSender
                        )
                        _pendingDeleteOp.value = op
                        return@launch
                    }
                    load()
                    refreshCurrentExplorer()
                }
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    val sender = e.userAction.actionIntent.intentSender
                    val op = PendingDeleteOperation(
                        uris = listOf(item.uri),
                        folderPaths = emptyList(),
                        mediaItems = listOf(item),
                        isTrash = false,
                        intentSender = sender
                    )
                    _pendingDeleteOp.value = op
                    return@launch
                } else {
                    load()
                    refreshCurrentExplorer()
                }
            } catch (e: Exception) {
                load()
                refreshCurrentExplorer()
            } finally {
                if (_pendingDeleteOp.value == null) {
                    _isDeleteInProgress.value = false
                }
            }
        }
    }

    // --- 휴지통(Trash) 관련 메서드 ---
    fun loadTrash() {
        if (hasHiddenPassword.value && !showHidden.value) { _trashItems.value = emptyList(); return }
        val generation = hiddenLockGeneration.value
        viewModelScope.launch {
            try {
                val loaded = trashManager.getTrashItems()
                if (generation != hiddenLockGeneration.value || (hasHiddenPassword.value && !showHidden.value)) return@launch
                _trashItems.value = loaded
                trashLoadFailed.value = false
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch (_: Exception) { trashLoadFailed.value = true }
        }
    }

    fun setTrashEnabled(enabled: Boolean) {
        trashManager.setTrashEnabled(enabled)
        trashEnabled.value = enabled
    }

    fun setTrashRetentionDays(days: Int) {
        trashManager.setRetentionDays(days)
        trashRetentionDays.value = days
    }

    fun restoreTrashItems(items: List<com.np.gallery.data.TrashItem>) {
        if (hasHiddenPassword.value && !showHidden.value) return
        val (systemItems, appItems) = items.partition { it.isSystem }
        viewModelScope.launch {
            if (appItems.isNotEmpty()) trashManager.restoreFromTrash(appItems)
            if (systemItems.isNotEmpty()) {
                requestSystemTrashAction(systemItems) { uris -> repository.createTrashRequest(uris, trash = false) }
            }
            loadTrash()
            load()
        }
    }

    fun deleteTrashItemsPermanently(items: List<com.np.gallery.data.TrashItem>) {
        if (hasHiddenPassword.value && !showHidden.value) return
        val (systemItems, appItems) = items.partition { it.isSystem }
        viewModelScope.launch {
            if (appItems.isNotEmpty()) trashManager.deletePermanently(appItems)
            if (systemItems.isNotEmpty()) {
                requestSystemTrashAction(systemItems) { uris -> repository.createDeleteRequest(uris) }
            }
            loadTrash()
        }
    }

    fun emptyTrash() {
        if (hasHiddenPassword.value && !showHidden.value) return
        val systemItems = _trashItems.value.filter { it.isSystem }
        viewModelScope.launch {
            trashManager.emptyTrash()
            if (systemItems.isNotEmpty()) {
                requestSystemTrashAction(systemItems) { uris -> repository.createDeleteRequest(uris) }
            }
            loadTrash()
        }
    }

    // 시스템 휴지통 항목 복원/영구삭제는 시스템 확인 창이 필요 → 기존 삭제 승인 흐름(pendingDeleteOp)으로 실행
    private fun requestSystemTrashAction(
        items: List<com.np.gallery.data.TrashItem>,
        createSender: (List<Uri>) -> IntentSender?
    ) {
        requestSystemApproval(items.map { Uri.parse(it.trashPath) }, createSender)
    }

    private fun requestSystemApproval(uris: List<Uri>, createSender: (List<Uri>) -> IntentSender?) {
        if (_isDeleteInProgress.value || _pendingDeleteOp.value != null) {
            showToast(str(R.string.core_retry_after_current_task))
            return
        }
        val sender = try { createSender(uris) } catch (_: Exception) { null }
        if (sender == null) {
            showToast(str(R.string.core_system_trash_failed))
            return
        }
        _isDeleteInProgress.value = true
        _pendingDeleteOp.value = PendingDeleteOperation(
            uris = uris,
            isTrash = true,
            intentSender = sender
        )
    }

    // =============================================================================================
    // 여러 항목 작업: 진행률/취소, 되돌리기
    // =============================================================================================

    /** 진행 중인 작업을 취소한다. 처리 중인 파일은 끝까지 안전하게 마치고, 다음 파일부터 시작하지 않는다. */
    fun cancelOperation() {
        val control = activeControl ?: return
        control.cancel()
        synchronized(progressLock) {
            if (activeControl === control) _operationProgress.update { it?.copy(cancelling = true) }
        }
    }

    /** Banner timeout does not remove the explicitly available recent action. */
    fun dismissOperationSnackbar(snackbarId: Long) {
        if (_operationSnackbar.value?.id != snackbarId) return
        _operationSnackbar.value = null
        // Timeout only dismisses the banner. The recent action remains until the next file operation.
    }

    /** 스낵바의 '되돌리기'. 가장 최근 작업만 되돌린다. */
    fun undoLastOperation(snackbarId: Long) {
        if (hasHiddenPassword.value && !showHidden.value) return
        if (_operationSnackbar.value?.id != snackbarId && _recentUndo.value?.id != snackbarId) return
        _recentUndo.value = null
        val record = lastUndo
        lastUndo = null
        _operationSnackbar.value = null
        if (record == null) return
        if (record is UndoRecord.SystemTrash) {
            // '모든 파일 접근' 없이 보낸 시스템 휴지통 → 복원도 시스템 승인 창을 거친다
            requestSystemApproval(record.uris) { uris -> repository.createTrashRequest(uris, trash = false) }
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val total = withContext(Dispatchers.IO) { undoWorkSize(record) }
                var stoppedEarly = false
                val outcome = runTracked(OperationKind.UNDO, total) { control ->
                    performUndo(record, control).also { stoppedEarly = control.stoppedEarly }
                }
                _operationSnackbar.value = OperationSnackbar(
                    id = snackbarIds.incrementAndGet(),
                    kind = OperationKind.UNDO,
                    count = outcome.restored,
                    total = record.count,
                    cancelled = stoppedEarly,
                    skipped = outcome.skipped
                )
                if (record is UndoRecord.AppTrash) loadTrash()
                load()
                refreshCurrentExplorer()
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun undoWorkSize(record: UndoRecord): Int = when (record) {
        is UndoRecord.Move -> record.files.size + countFilesInFolders(record.folders.map { it.currentPath })
        is UndoRecord.Copy -> record.files.size + record.folders.sumOf { it.createdFiles.size }
        else -> record.count
    }

    private suspend fun performUndo(record: UndoRecord, control: OperationControl): UndoOutcome = when (record) {
        is UndoRecord.Move -> {
            val plan = withContext(Dispatchers.IO) { planMoveBack(record) { File(it).exists() } }
            val fileResult = repository.moveFilesBack(plan.files, control)
            // 결과 항목 fullPath=이동 후 경로, targetPath=원래 경로 → 즐겨찾기가 원래 경로로 돌아온다
            favoritesStore.onItemsMoved(fileResult)
            val folderResult = if (plan.folders.isNotEmpty() && !control.isCancelled) repository.moveFoldersBack(plan.folders, control) else null
            folderResult?.results?.forEach { r ->
                val target = r.targetPath
                if (r.isSuccess && target != null) favoritesStore.onFolderMoved(File(r.item).absolutePath, target)
            }
            val restored = fileResult.successCount + (folderResult?.successCount ?: 0)
            val processed = fileResult.results.size + (folderResult?.results?.size ?: 0)
            UndoOutcome(restored, plan.skipped + (processed - restored))
        }
        is UndoRecord.Copy -> {
            val files = repository.deleteCreatedCopies(record.files, control)
            val folders = if (record.folders.isNotEmpty() && !control.isCancelled) repository.deleteCopiedFolders(record.folders, control) else 0
            val restored = files + folders
            UndoOutcome(restored, if (control.isCancelled) 0 else record.count - restored)
        }
        is UndoRecord.AppTrash -> {
            val restored = trashManager.restoreByTrashPaths(record.trashPaths, control)
            UndoOutcome(restored, if (control.isCancelled) 0 else record.count - restored)
        }
        is UndoRecord.SystemTrash -> UndoOutcome(0, record.count) // undoLastOperation에서 승인 흐름으로 처리
    }

    /** 새 작업이 시작되면 이전 작업의 되돌리기는 사라진다. */
    private fun clearUndo() {
        _recentUndo.value = null
        lastUndo = null
        _operationSnackbar.value = null
    }

    /** 작업 결과 스낵바를 띄우고 되돌리기 기록을 교체한다. 처리한 것이 없고 취소도 아니면 띄우지 않는다. */
    private fun postOperationResult(kind: OperationKind, record: UndoRecord?, count: Int, total: Int, cancelled: Boolean) {
        if (count <= 0 && !cancelled) return
        lastUndo = record
        _operationSnackbar.value = OperationSnackbar(
            id = snackbarIds.incrementAndGet(),
            kind = kind,
            count = count,
            total = total,
            cancelled = cancelled,
            canUndo = record != null
        )
        _recentUndo.value = _operationSnackbar.value?.takeIf { it.canUndo }
    }

    /**
     * [block]을 진행률·취소 가능한 작업으로 실행한다.
     * [PROGRESS_SHOW_DELAY_MS] 안에 끝나면 진행 카드를 띄우지 않는다. 단일 대용량 파일도 표시한다.
     * 이미 다른 작업이 진행 카드를 쓰고 있으면 이 작업은 표시 없이 진행한다.
     */
    private suspend fun <R> runTracked(kind: OperationKind, total: Int, block: suspend (OperationControl) -> R): R {
        val shown = java.util.concurrent.atomic.AtomicBoolean(false)
        var self: OperationControl? = null
        val control = OperationControl(total) { done, t ->
            val c = self
            if (c != null && shown.get()) publishProgress(c, OperationProgress(kind, done, t, c.isCancelled))
        }
        self = control
        val owns = synchronized(progressLock) {
            if (activeControl == null) { activeControl = control; true } else false
        }
        val showJob = if (owns && shouldTrackProgress(total)) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(PROGRESS_SHOW_DELAY_MS)
                shown.set(true)
                publishProgress(control, OperationProgress(kind, control.doneCount, total, control.isCancelled))
            }
        } else null
        try {
            return block(control)
        } finally {
            showJob?.cancel()
            if (owns) synchronized(progressLock) {
                activeControl = null
                _operationProgress.value = null
            }
        }
    }

    // 끝난 작업의 늦은 보고가 카드를 되살리지 않게 소유 작업일 때만 반영
    private fun publishProgress(control: OperationControl, progress: OperationProgress) {
        synchronized(progressLock) {
            if (activeControl === control) _operationProgress.value = progress
        }
    }

    // Android 11+에서 '모든 파일 접근' 권한이 없으면 앱 자체 휴지통 대신 시스템 휴지통을 쓴다.
    // (앱 휴지통은 원본 파일을 직접 옮겨야 해서 그 권한이 필요함)
    private fun useSystemTrash(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()

    /** 삭제 확인 창에 보여줄 보관 일수. 시스템 휴지통을 쓰면 설정값과 무관하게 시스템 기준(30일). */
    fun effectiveTrashRetentionDays(configuredDays: Int): Int =
        if (useSystemTrash()) SYSTEM_TRASH_RETENTION_DAYS else configuredDays

    private fun showToast(message: String) {
        viewModelScope.launch(Dispatchers.Main) {
            android.widget.Toast.makeText(getApplication(), message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun getPhotosForPicker(includeHidden: Boolean): List<MediaItem> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        repository.queryImages(sortOrder.value, includeHidden).filter { !it.isVideo }
    }

    fun isFolderHidden(folderPath: String): Boolean {
        return repository.isFolderHidden(folderPath)
    }

    fun getDirectoryPath(item: MediaItem): String {
        return repository.getDirectoryPath(item)
    }


    // --- 날짜 그룹화 헬퍼 ---
    private fun groupItemsByDate(items: List<MediaItem>): Map<String, List<MediaItem>> {
        val result = LinkedHashMap<String, MutableList<MediaItem>>()
        val nowCal = Calendar.getInstance()
        val itemCal = Calendar.getInstance()
        val yearMonthFormat = SimpleDateFormat(
            str(R.string.core_timeline_month_format),
            Locale.forLanguageTag(str(R.string.core_timeline_month_locale))
        )
        val todayLabel = str(R.string.core_timeline_today)
        val yesterdayLabel = str(R.string.core_timeline_yesterday)
        val monthCache = HashMap<Int, String>()

        for (item in items) {
            itemCal.timeInMillis = item.dateTaken
            val label = when {
                isSameDay(nowCal, itemCal) -> todayLabel
                isYesterday(nowCal, itemCal) -> yesterdayLabel
                else -> {
                    val key = itemCal.get(Calendar.YEAR) * 100 + itemCal.get(Calendar.MONTH)
                    monthCache.getOrPut(key) {
                        yearMonthFormat.format(Date(item.dateTaken))
                    }
                }
            }
            result.getOrPut(label) { mutableListOf() }.add(item)
        }
        return result
    }

    private fun isSameDay(c1: Calendar, c2: Calendar): Boolean {
        return c1.get(Calendar.ERA) == c2.get(Calendar.ERA) &&
                c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
                c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    private fun isYesterday(now: Calendar, target: Calendar): Boolean {
        val yesterday = Calendar.getInstance().apply {
            timeInMillis = now.timeInMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return isSameDay(yesterday, target)
    }

    // --- 영속화 로드 및 저장 ---


    private fun loadColumns(): Int =
        prefs.getInt(KEY_COLUMNS, 3).coerceIn(2, 6)

    private fun loadSort(): SortOrder = runCatching {
        SortOrder.valueOf(prefs.getString(KEY_SORT, SortOrder.NEWEST.name)!!)
    }.getOrDefault(SortOrder.NEWEST)

    private fun loadThemePalette(): ThemePalette {
        val id = prefs.getString(KEY_THEME_PALETTE, ThemePalette.FOREST_SAGE.id)
        return ThemePalette.fromId(id)
    }

    private fun loadTheme(): Boolean? =
        if (prefs.contains(KEY_THEME)) prefs.getBoolean(KEY_THEME, false) else null

    private fun loadAmoledDark(): Boolean =
        prefs.getBoolean(KEY_AMOLED_DARK, false)

    private fun loadViewMode(): com.np.gallery.model.ViewMode = runCatching {
        com.np.gallery.model.ViewMode.valueOf(prefs.getString(KEY_VIEW_MODE, com.np.gallery.model.ViewMode.EXPLORER.name)!!)
    }.getOrDefault(com.np.gallery.model.ViewMode.EXPLORER)

    private fun loadGroupByDate(): Boolean =
        prefs.getBoolean(KEY_GROUP_BY_DATE, true)

    private fun loadAlbumViewMode(): AlbumViewMode = runCatching {
        AlbumViewMode.valueOf(prefs.getString(KEY_ALBUM_VIEW_MODE, AlbumViewMode.GRID.name)!!)
    }.getOrDefault(AlbumViewMode.GRID)

    private fun loadSlideshowInterval(): Int =
        prefs.getInt(KEY_SLIDESHOW_INTERVAL, 3)

    private fun loadShowHidden(): Boolean =
        !securePrefs.contains(KEY_HIDDEN_PASSWORD) && prefs.getBoolean(KEY_SHOW_HIDDEN, false)

    private fun loadFolderSort(): FolderSortOrder = runCatching {
        FolderSortOrder.valueOf(prefs.getString(KEY_FOLDER_SORT, FolderSortOrder.NAME.name)!!)
    }.getOrDefault(FolderSortOrder.NAME)

    private fun loadCustomPalettes(): List<CustomPalette> {
        return try {
            val jsonStr = prefs.getString(KEY_CUSTOM_PALETTES, null) ?: return emptyList()
            val arr = JSONArray(jsonStr)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                CustomPalette(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    primaryColorHex = obj.getString("primary"),
                    secondaryColorHex = obj.getString("secondary"),
                    backgroundColorHex = obj.getString("background"),
                    isDark = obj.optBoolean("isDark", false)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveCustomPalettes(palettes: List<CustomPalette>) {
        val arr = JSONArray()
        palettes.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("title", p.title)
                put("primary", p.primaryColorHex)
                put("secondary", p.secondaryColorHex)
                put("background", p.backgroundColorHex)
                put("isDark", p.isDark)
            })
        }
        prefs.edit().putString(KEY_CUSTOM_PALETTES, arr.toString()).apply()
    }

    private fun loadActiveCustomPalette(): CustomPalette? {
        val activeId = prefs.getString(KEY_ACTIVE_CUSTOM_PALETTE, null) ?: return null
        return loadCustomPalettes().find { it.id == activeId }
    }

    internal fun deleteEmptyDirectoriesBottomUp(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                deleteEmptyDirectoriesBottomUp(child)
            }
        }
        val remaining = dir.listFiles()
        if (remaining != null && remaining.isEmpty()) {
            try { dir.delete() } catch (_: Exception) {}
        }
    }

    private fun loadExplorerViewType(): com.np.gallery.model.ExplorerViewType {
        return com.np.gallery.model.ExplorerViewType.fromPref(prefs.getString(KEY_EXPLORER_VIEW_TYPE, null))
    }

    companion object {
        private const val PREFS_NAME = "np_gallery_prefs"
        private const val OBSERVER_DEBOUNCE_MS = 700L
        private const val SYSTEM_TRASH_RETENTION_DAYS = 30 // Android MediaStore 휴지통 기본 만료
        private const val PREFS_SECURE_NAME = "np_gallery_secure" // res/xml/backup_rules.xml, data_extraction_rules.xml 에서 백업 제외
        private const val KEY_COLUMNS = "columns"
        private const val KEY_LIST_MODE_SCREENS = "list_mode_screens"
        private const val KEY_SORT = "sort"
        private const val KEY_FOLDER_SORT = "folder_sort"
        private const val KEY_SHOW_HIDDEN = "show_hidden"
        private const val KEY_THEME_PALETTE = "theme_palette"
        private const val KEY_THEME = "theme"
        private const val KEY_AMOLED_DARK = "amoled_dark"
        private const val KEY_GROUP_BY_DATE = "group_by_date"
        private const val KEY_ALBUM_VIEW_MODE = "album_view_mode"
        private const val KEY_VIEW_MODE = "view_mode"
        private const val KEY_SLIDESHOW_INTERVAL = "slideshow_interval"
        private const val KEY_CUSTOM_PALETTES = "custom_palettes"
        private const val KEY_ACTIVE_CUSTOM_PALETTE = "active_custom_palette"
        private const val KEY_EXPLORER_VIEW_TYPE = "explorer_view_type"
        const val KEY_APP_BACKGROUND_URI = "app_background_uri"
        const val KEY_APP_BACKGROUND_ALPHA = "app_background_alpha"
        const val KEY_APP_BG_SCALE = "app_bg_scale"
        const val KEY_APP_BG_OFFSET_X = "app_bg_offset_x"
        const val KEY_APP_BG_OFFSET_Y = "app_bg_offset_y"
        const val KEY_FOLDER_CARD_ALPHA = "folder_card_alpha"
        const val KEY_HIDDEN_PASSWORD = "hidden_password"
    }
}


