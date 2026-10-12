package com.np.gallery.data

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import androidx.exifinterface.media.ExifInterface
import com.np.gallery.R
import com.np.gallery.model.Album
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.ExifHelper
import com.np.gallery.model.MediaConstants
import com.np.gallery.model.MediaDetails
import com.np.gallery.model.MediaItem
import com.np.gallery.model.SortOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// MediaStore 미디어(이미지/비디오) 조회/삭제 및 메타데이터, 즐겨찾기 담당
class MediaRepository(context: Context) {

    private val appContext = context.applicationContext ?: context
    private val pendingScanPrefs by lazy {
        try { appContext.getSharedPreferences(PREFS_PENDING_SCANS, Context.MODE_PRIVATE) } catch (_: Exception) { null }
    }
    private val memoryPendingScans = mutableSetOf<String>()

    internal var mediaScanner: (suspend (List<String>) -> Map<String, Uri?>)? = null
    internal var fileDeleteOverride: ((File) -> Boolean)? = null
    internal var folderRenameOverride: ((File, File) -> Boolean)? = null

    // 분리된 협력 객체: MediaStore 스캔/정리, 실제 파일시스템 폴더 탐색, 파일 작업(이동/복사/이름 변경/숨김)
    private val mediaStore = MediaStoreSync(appContext) { mediaScanner }
    private val physicalFolders = PhysicalFolderBrowser(::getStorageRoot, ::isFolderHidden, ::getCustomFolderCover, ::getCreatedFolders)
    private val fileOps = MediaFileOperations(this, appContext, mediaStore)

    fun getPendingScanPaths(): Set<String> {
        return try {
            pendingScanPrefs?.getStringSet(KEY_PENDING_SCAN_PATHS, emptySet()) ?: memoryPendingScans.toSet()
        } catch (_: Exception) {
            memoryPendingScans.toSet()
        }
    }

    private val pendingScanRetryCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun addPendingScanPath(path: String) {
        val ext = path.substringAfterLast('.', "").lowercase()
        if (ext !in com.np.gallery.model.MediaConstants.ALL_SUPPORTED_EXTENSIONS) {
            return
        }
        try {
            val current = getPendingScanPaths().toMutableSet()
            current.add(path)
            pendingScanPrefs?.edit()?.putStringSet(KEY_PENDING_SCAN_PATHS, current)?.apply()
            memoryPendingScans.add(path)
        } catch (_: Exception) {
            memoryPendingScans.add(path)
        }
    }

    fun removePendingScanPath(path: String) {
        pendingScanRetryCounts.remove(path)
        try {
            val current = getPendingScanPaths().toMutableSet()
            if (current.remove(path)) {
                pendingScanPrefs?.edit()?.putStringSet(KEY_PENDING_SCAN_PATHS, current)?.apply()
            }
            memoryPendingScans.remove(path)
        } catch (_: Exception) {
            memoryPendingScans.remove(path)
        }
    }

    suspend fun retryPendingScans(): Int = withContext(Dispatchers.IO) {
        val pending = getPendingScanPaths()
        if (pending.isEmpty()) return@withContext 0
        var resolved = 0
        for (path in pending) {
            val file = File(path)
            if (!file.exists()) {
                removePendingScanPath(path)
                continue
            }
            val ext = file.extension.lowercase()
            if (ext !in com.np.gallery.model.MediaConstants.ALL_SUPPORTED_EXTENSIONS) {
                removePendingScanPath(path)
                continue
            }
            val tries = (pendingScanRetryCounts[path] ?: 0) + 1
            pendingScanRetryCounts[path] = tries
            val uri = mediaStore.scanFileAwait(file.absolutePath)
            if (uri != null) {
                removePendingScanPath(path)
                resolved++
            } else if (tries >= 3) {
                // 최대 3회 재시도 실패 시 무한 루프 방지를 위해 펜딩에서 제거
                removePendingScanPath(path)
            }
        }
        resolved
    }

    // =============================================================================================
    // 1. 미디어 조회 (Images + Videos 결합)
    // =============================================================================================

    /**
     * 이미지와 비디오를 모두 쿼리하여 결합 후 지정된 정렬 순서로 반환합니다.
     * (최초 로딩 블로킹을 방지하기 위해 동기 pending scan은 분리됨)
     */
    suspend fun queryMedia(sort: SortOrder = SortOrder.NEWEST, showHidden: Boolean = false): List<MediaItem> = withContext(Dispatchers.IO) {
        ensureActive()
        clearFolderHiddenCache()
        val combined = queryAllMediaItems()
        val hiddenByDirectory = HashMap<String, Boolean>()
        val mappedCombined = ArrayList<MediaItem>(combined.size)
        for (item in combined) {
            ensureActive()
            val dirPath = getDirectoryPath(item)
            val directoryHidden = hiddenByDirectory.getOrPut(dirPath) {
                isFolderHidden(dirPath) || dirPath.split('/').any { it.startsWith(".") }
            }
            val hidden = item.isHidden || directoryHidden || item.displayName.startsWith(".")
            if (showHidden || !hidden) {
                mappedCombined.add(if (hidden == item.isHidden) item else item.copy(isHidden = hidden))
            }
        }

        val finalItems = if (showHidden) {
            val hiddenFolders = findHiddenFoldersOnDevice()
            val hiddenItems = scanHiddenFolders(hiddenFolders)
            val existingPaths = HashSet<String>(mappedCombined.size)
            for (m in mappedCombined) {
                ensureActive()
                if (m.fullPath.isNotBlank()) existingPaths.add(m.fullPath)
            }
            val resultList = ArrayList<MediaItem>(mappedCombined.size + hiddenItems.size)
            resultList.addAll(mappedCombined)
            for (h in hiddenItems) {
                ensureActive()
                if (h.fullPath.isBlank() || existingPaths.add(h.fullPath)) {
                    resultList.add(h)
                }
            }
            resultList
        } else {
            mappedCombined
        }

        ensureActive()
        when (sort) {
            SortOrder.NEWEST -> finalItems.sortedByDescending { it.dateTaken }
            SortOrder.OLDEST -> finalItems.sortedBy { it.dateTaken }
            SortOrder.NAME -> finalItems.sortedBy { it.displayName.lowercase() }
            SortOrder.NAME_DESC -> finalItems.sortedByDescending { it.displayName.lowercase() }
            SortOrder.SIZE -> finalItems.sortedByDescending { it.size }
            SortOrder.SIZE_ASC -> finalItems.sortedBy { it.size }
        }
    }

    /**
     * 기존 코드와의 하위 호환성을 위한 alias 메서드 (이미지 + 비디오 결합 조회)
     */
    suspend fun queryImages(sort: SortOrder, showHidden: Boolean = false): List<MediaItem> = queryMedia(sort, showHidden)


    /**
     * MediaStore에서 사진·동영상을 읽는다.
     * Android 10+는 Files 컬렉션을 media_type 필터로 한 번만 조회하고,
     * 그 이전은 DURATION·ORIENTATION·DATE_TAKEN이 MediaColumns에 없어 Images/Video를 따로 조회한다.
     */
    internal suspend fun queryAllMediaItems(): List<MediaItem> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return queryMediaCollection(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?)",
                arrayOf(
                    MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
                    MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
                ),
                fixedIsVideo = null
            )
        }
        return queryMediaCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, null, fixedIsVideo = false) +
            queryMediaCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null, null, fixedIsVideo = true)
    }

    /** [fixedIsVideo]가 null이면 행마다 MEDIA_TYPE으로 사진/동영상을 판별한다(Files 컬렉션). */
    private suspend fun queryMediaCollection(
        collection: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
        fixedIsVideo: Boolean?
    ): List<MediaItem> {
        val context = currentCoroutineContext()
        context.ensureActive()
        val isQ = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        // Images/Video/Files 모두 같은 컬럼 이름("datetaken", "duration", "orientation" …)을 쓴다
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            @Suppress("DEPRECATION")
            add(MediaStore.MediaColumns.DATA)
            if (fixedIsVideo == null) add(MediaStore.Files.FileColumns.MEDIA_TYPE)
            if (fixedIsVideo != false) add(MediaStore.Video.Media.DURATION)
            // 동영상 ORIENTATION은 Android 10+에만 있음
            if (fixedIsVideo != true || isQ) add(MediaStore.Images.Media.ORIENTATION)
            if (isQ) add(MediaStore.MediaColumns.RELATIVE_PATH)
        }

        val result = ArrayList<MediaItem>()
        appContext.contentResolver.query(collection, projection.toTypedArray(), selection, selectionArgs, null)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val takenCol = c.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val modifiedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val widthCol = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightCol = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val bucketCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val mimeCol = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            @Suppress("DEPRECATION")
            val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)
            val typeCol = c.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val durationCol = c.getColumnIndex(MediaStore.Video.Media.DURATION)
            val orientationCol = c.getColumnIndex(MediaStore.Images.Media.ORIENTATION)
            val relativePathCol = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)

            fun str(i: Int): String? = if (i != -1 && !c.isNull(i)) c.getString(i) else null
            fun long(i: Int): Long? = if (i != -1 && !c.isNull(i)) c.getLong(i) else null
            fun int(i: Int): Int? = if (i != -1 && !c.isNull(i)) c.getInt(i) else null

            while (true) {
                context.ensureActive()
                if (!c.moveToNext()) break
                val id = c.getLong(idCol)
                val isVideo = fixedIsVideo ?: (int(typeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO)
                val base = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                // 행마다 File.exists()를 호출하지 않음: Android 11+ FUSE에서 건당 stat 비용이 커서 콜드 스타트가 사진 수에 비례해 느려짐.
                // note: 이동 직후 등 MediaStore에 잠깐 남은 유령 행은 썸네일 로드 실패로만 드러남 — 문제되면 백그라운드 사후 검증 추가
                result += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(base, id),
                    displayName = str(nameCol) ?: "",
                    // 촬영일이 없으면(스크린샷 등) 파일 수정 시각 -> 추가 시각 순으로 대체.
                    // DATE_ADDED를 먼저 쓰면 휴지통 복원·이동으로 다시 색인된 사진이 "방금 찍은 사진"처럼 맨 앞으로 옴
                    dateTaken = long(takenCol)?.takeIf { it > 0 }
                        ?: long(modifiedCol)?.takeIf { it > 0 }?.times(1000L)
                        ?: long(addedCol)?.times(1000L) ?: 0L,
                    width = int(widthCol) ?: 0,
                    height = int(heightCol) ?: 0,
                    size = long(sizeCol) ?: 0L,
                    bucketName = str(bucketCol) ?: "",
                    mimeType = str(mimeCol) ?: if (isVideo) "video/*" else "image/*",
                    isVideo = isVideo,
                    duration = if (isVideo) long(durationCol) ?: 0L else 0L,
                    orientation = int(orientationCol) ?: 0,
                    relativePath = str(relativePathCol) ?: "",
                    fullPath = str(dataCol) ?: "",
                    dateModified = long(modifiedCol) ?: 0L
                )
            }
        }
        return result
    }

    // =============================================================================================
    // 2. 앨범 목록 및 폴더 트리 (QuickPic Folder Explorer)
    // =============================================================================================

    /**
     * 버킷(폴더)별 앨범 목록을 생성합니다. (커버=최신 아이템, 이름순 정렬)
     */
    fun albumsOf(items: List<MediaItem>, showHidden: Boolean = false): List<Album> {
        // 폴더 이름(bucketName)이 아니라 실제 디렉토리 경로로 묶는다.
        // 이름으로 묶으면 DCIM/Camera 와 Pictures/Camera 처럼 다른 폴더가 한 앨범으로 합쳐졌음.
        val baseList = items.groupBy { getDirectoryPath(it).ifBlank { "bucket:" + it.bucketName.ifBlank { "기타" } } }
            .map { (_, list) ->
                val sample = list.firstOrNull()
                val bucket = sample?.bucketName?.ifBlank { null }
                    ?: sample?.let { getDirectoryPath(it).substringAfterLast('/').ifBlank { null } }
                    ?: "기타"
                val fPath = if (sample != null) getDirectoryPath(sample) else ""
                val isHidden = list.all { it.isHidden } || isFolderHidden(fPath)
                val countedMedia = if (isHidden) list else list.filter { !it.isHidden }
                
                // 커버 썸네일: 일반 앨범은 절대 숨김 미디어를 대표 커버로 사용하지 않음
                val coverMedia = countedMedia.maxByOrNull { it.dateTaken }
                val count = countedMedia.size
                val videoCount = countedMedia.count { it.isVideo }

                val customCover = getCustomFolderCover(fPath) ?: getCustomFolderCover(bucket)
                val finalCoverUri = customCover?.let { Uri.parse(it) } ?: coverMedia?.uri

                Album(
                    name = bucket,
                    coverUri = finalCoverUri,
                    count = count,
                    relativePath = sample?.relativePath ?: "",
                    folderPath = fPath,
                    isHidden = isHidden,
                    photoCount = count - videoCount,
                    videoCount = videoCount
                )
            }
            .filter { it.count > 0 && it.coverUri != null }
            .let { list ->
                // 앱에서 만든 빈 폴더도 미디어가 들어오기 전부터 앨범으로 보여준다
                val known = list.mapTo(HashSet()) { it.folderPath }
                list + getCreatedFolders().filter { it !in known }.map {
                    Album(name = File(it).name, coverUri = null, count = 0, folderPath = it, isHidden = isFolderHidden(it))
                }
            }
            .sortedBy { it.name.lowercase() }

        return if (showHidden) baseList else baseList.filter { !it.isHidden }
    }


    /**
     * 전체 미디어 목록으로부터 계층형 폴더 트리(루트 폴더 목록)를 구축합니다.
     */
    fun buildFolderTree(items: List<MediaItem>): List<com.np.gallery.model.FolderNode> {
        // 경로 정규화: "DCIM/Camera/" -> "DCIM/Camera"
        fun cleanPath(item: MediaItem): String {
            val rel = item.relativePath.trim('/').replace('\\', '/')
            if (rel.isNotBlank()) return rel
            val full = item.fullPath.replace('\\', '/')
            val slashIdx = full.lastIndexOf('/')
            if (slashIdx > 0) {
                val dir = full.substring(0, slashIdx)
                val storageIdx = dir.indexOf("/0/")
                return if (storageIdx != -1) dir.substring(storageIdx + 3) else dir
            }
            return item.bucketName.ifBlank { "기타" }
        }

        // 경로별 미디어 리스트 매핑
        val dirToItems = mutableMapOf<String, MutableList<MediaItem>>()
        for (item in items) {
            val p = cleanPath(item)
            dirToItems.getOrPut(p) { mutableListOf() }.add(item)
        }

        // 존재하는 모든 경로 및 중간 경로 수집
        val allPaths = mutableSetOf<String>()
        for (path in dirToItems.keys) {
            val segments = path.split('/').filter { it.isNotBlank() }
            var current = ""
            for (seg in segments) {
                current = if (current.isEmpty()) seg else "$current/$seg"
                allPaths.add(current)
            }
        }

        // parentPath -> 직계 childPath 목록 인덱스 맵 구축 (O(F))
        val childrenMap = mutableMapOf<String, MutableList<String>>()
        val rootPaths = mutableListOf<String>()
        for (path in allPaths) {
            val slashIdx = path.lastIndexOf('/')
            if (slashIdx == -1) {
                rootPaths.add(path)
            } else {
                val parent = path.substring(0, slashIdx)
                childrenMap.getOrPut(parent) { mutableListOf() }.add(path)
            }
        }
        rootPaths.sort()

        // 각 경로별 FolderNode 객체 구성
        fun makeNode(path: String): com.np.gallery.model.FolderNode {
            val name = path.substringAfterLast('/')
            val parent = if (path.contains('/')) path.substringBeforeLast('/') else null
            val isPathHidden = isFolderHidden(path)
            val mediaInDir = dirToItems[path] ?: emptyList()
            val eligibleMedia = if (isPathHidden) {
                mediaInDir
            } else {
                mediaInDir.filter { !it.isHidden }
            }
            val coverUri = eligibleMedia.maxByOrNull { it.dateTaken }?.uri
            val childPaths = childrenMap[path]?.sorted() ?: emptyList()
            val subNodes = childPaths.map { makeNode(it) }
            // 일반 노드는 하위 숨김 노드의 커버를 상속받지 않음
            val directCover = coverUri ?: subNodes.firstOrNull { child ->
                child.coverUri != null && (isPathHidden || !isFolderHidden(child.path))
            }?.coverUri

            val customCover = getCustomFolderCover(path) ?: getCustomFolderCover(name)
            val finalCover = customCover?.let { Uri.parse(it) } ?: directCover
            val countedMedia = if (isPathHidden) mediaInDir else eligibleMedia
            val videoCount = countedMedia.count { it.isVideo }

            return com.np.gallery.model.FolderNode(
                path = path,
                name = name,
                parentPath = parent,
                coverUri = finalCover,
                mediaCount = countedMedia.size,
                subFolders = subNodes,
                photoCount = countedMedia.size - videoCount,
                videoCount = videoCount
            )
        }

        return rootPaths.map { makeNode(it) }
    }

    /**
     * 특정 폴더 경로에 속한 미디어 아이템 목록을 반환합니다.
     */
    fun getItemsInFolder(items: List<MediaItem>, folderPath: String, recursive: Boolean = false): List<MediaItem> {
        val normalized = folderPath.trim('/').replace('\\', '/')
        return items.filter { item ->
            val rel = item.relativePath.trim('/').replace('\\', '/')
            val target = if (rel.isNotBlank()) rel else {
                val full = item.fullPath.replace('\\', '/')
                val slashIdx = full.lastIndexOf('/')
                if (slashIdx > 0) {
                    val dir = full.substring(0, slashIdx)
                    val sIdx = dir.indexOf("/0/")
                    if (sIdx != -1) dir.substring(sIdx + 3) else dir
                } else item.bucketName
            }
            if (recursive) {
                target == normalized || target.startsWith("$normalized/")
            } else {
                target == normalized
            }
        }
    }

    // =============================================================================================
    // 2-1. 파일관리자+ 스타일 실제 파일시스템 기반 폴더 트리 엔진
    // =============================================================================================

    fun getStorageRoot(): File {
        return try {
            Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0")
        } catch (_: Exception) {
            File("/storage/emulated/0")
        }
    }

    /**
     * 특정 부모 디렉토리의 하위 폴더 중 사진/동영상이 실제로 존재하는 폴더만 조회합니다.
     * 비어있는 폴더(Alarms, Documents 등)는 제외하여 사용자에게 의미 있는 폴더만 보여줍니다.
     */
    fun getPhysicalSubFolders(
        parentDir: File,
        showHidden: Boolean,
        items: List<MediaItem>
    ): List<com.np.gallery.model.FolderNode> = physicalFolders.getPhysicalSubFolders(parentDir, showHidden, items)

    /**
     * 펼쳐진 트리 경로 목록(expandedPaths)에 따라 계층적으로 평탄화된 트리 노드 리스트를 생성합니다.
     */
    fun buildFlattenedTree(
        items: List<MediaItem>,
        showHidden: Boolean,
        expandedPaths: Set<String>
    ): List<com.np.gallery.model.FolderNode> = physicalFolders.buildFlattenedTree(items, showHidden, expandedPaths)

    /**
     * 특정 물리 디렉토리 안의 사진 및 동영상 목록을 반환합니다.
     * 실제 물리 디렉토리의 파일들을 기준으로 하되, MediaStore에 인덱싱된 메타데이터를 매핑하여
     * 이동/삭제/추가 작업이 지연 없이 0ms 즉시 정확하게 반영되도록 보장합니다.
     */
    fun getMediaInPhysicalDir(
        dir: File,
        items: List<MediaItem>,
        showHidden: Boolean = false
    ): List<MediaItem> = physicalFolders.getMediaInPhysicalDir(dir, items, showHidden)

    // =============================================================================================
    // 3. Exif 메타데이터 추출
    // (즐겨찾기는 GalleryViewModel이 관리한다. 여기 있던 np_gallery_favorites 저장소는 쓰이지 않아 제거함)
    // =============================================================================================

    /**
     * androidx.exifinterface.media.ExifInterface를 사용하여 미디어의 상세 Exif 정보를 추출합니다.
     */
    suspend fun getMediaDetails(item: MediaItem): MediaDetails = withContext(Dispatchers.IO) {
        var cameraModel: String? = null
        var cameraMake: String? = null
        var aperture: String? = null
        var exposureTime: String? = null
        var iso: String? = null
        var focalLength: String? = null
        var orientation = item.orientation
        var width = item.width
        var height = item.height

        if (!item.isVideo) {
            try {
                appContext.contentResolver.openInputStream(item.uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                    cameraMake = make
                    cameraModel = when {
                        !make.isNullOrBlank() && !model.isNullOrBlank() -> {
                            if (model.startsWith(make, ignoreCase = true)) model else "$make $model"
                        }
                        !model.isNullOrBlank() -> model
                        !make.isNullOrBlank() -> make
                        else -> null
                    }

                    val fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER)
                    if (!fNumber.isNullOrBlank()) {
                        aperture = "f/$fNumber"
                    }

                    val expTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)
                    if (!expTime.isNullOrBlank()) {
                        exposureTime = ExifHelper.parseExposure(expTime)
                    }

                    @Suppress("DEPRECATION")
                    val isoVal = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                        ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
                    if (!isoVal.isNullOrBlank()) {
                        iso = "ISO $isoVal"
                    }

                    val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
                    if (focal > 0.0) {
                        focalLength = "%.1f mm".format(focal)
                    }

                    val exifOrientation = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_UNDEFINED
                    )
                    if (exifOrientation != ExifInterface.ORIENTATION_UNDEFINED) {
                        orientation = when (exifOrientation) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    }

                    val exifW = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    val exifH = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    if (exifW > 0 && exifH > 0) {
                        width = exifW
                        height = exifH
                    }
                }
            } catch (_: Exception) {
                // 비디오이거나 손상된 이미지 스트림 예외 무시
            }
        }

        val res = if (width > 0 && height > 0) "$width × $height" else appContext.getString(R.string.core_resolution_unknown)

        MediaDetails(
            displayName = item.displayName,
            fullPath = item.fullPath.ifBlank { item.uri.path ?: "" },
            fileSize = item.size,
            resolution = res,
            dateTaken = item.dateTaken,
            mimeType = item.mimeType,
            cameraModel = cameraModel,
            cameraMake = cameraMake,
            aperture = aperture,
            exposureTime = exposureTime,
            iso = iso,
            focalLength = focalLength,
            orientation = orientation
        )
    }

    // =============================================================================================
    // 5. 삭제 기능 (Scoped Storage & Android 11+ createDeleteRequest 대응)
    // =============================================================================================

    /**
     * 미디어 파일 목록 초고속 삭제를 수행합니다.
     * - MANAGE_EXTERNAL_STORAGE 권한이 있는 경우 시스템 팝업 없이 0ms 즉시 물리 파일 및 DB 레코드를 삭제합니다.
     * - 권한이 없는 일반 Scoped Storage 환경에서는 MediaStore.createDeleteRequest를 통한 IntentSender를 반환합니다.
     */
    suspend fun deleteMediaItems(items: List<MediaItem>): IntentSender? = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext null
        val resolver = appContext.contentResolver

        val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }

        if (hasAllFilesAccess) {
            for (item in items) {
                val file = resolveSourceFile(item)
                val absPath = file?.absolutePath ?: (if (item.fullPath.isNotBlank()) item.fullPath else item.uri.path ?: "")
                try {
                    if (file != null && file.exists()) {
                        file.setWritable(true)
                        file.delete()
                    }
                } catch (_: Exception) {}

                try { resolver.delete(item.uri, null, null) } catch (_: Exception) {}
                if (absPath.isNotBlank()) {
                    try {
                        resolver.delete(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            "${MediaStore.MediaColumns.DATA} = ?",
                            arrayOf(absPath)
                        )
                    } catch (_: Exception) {}
                    try {
                        resolver.delete(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            "${MediaStore.MediaColumns.DATA} = ?",
                            arrayOf(absPath)
                        )
                    } catch (_: Exception) {}
                }
            }
            return@withContext null
        }

        // Android 11+ 권한 없는 일반 Scoped Storage: createDeleteRequest 요청
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                return@withContext MediaStore.createDeleteRequest(resolver, items.map { it.uri }).intentSender
            } catch (e: Exception) {
                return@withContext null
            }
        } else {
            for (item in items) {
                try {
                    resolver.delete(item.uri, null, null)
                } catch (_: Exception) {}
            }
            return@withContext null
        }
    }

    /**
     * Uri 기반 삭제 (하위 호환)
     */
    suspend fun delete(uris: List<Uri>): IntentSender? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null
        val resolver = appContext.contentResolver

        val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }

        if (hasAllFilesAccess || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            for (uri in uris) {
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Exception) {}
            }
            return@withContext null
        }

        MediaStore.createDeleteRequest(resolver, uris).intentSender
    }

    /**
     * Android 11+ (API 30+) 전용 삭제 요청 IntentSender를 생성합니다.
     */
    fun createDeleteRequest(uris: List<Uri>): IntentSender? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            MediaStore.createDeleteRequest(appContext.contentResolver, uris).intentSender
        } else {
            null
        }
    }

    /**
     * Android 11+ 시스템 휴지통 요청 (trash=true: 휴지통으로, false: 복원).
     * '모든 파일 접근' 권한 없이도 사용자 확인 한 번으로 다른 앱이 만든 사진도 휴지통에 넣을 수 있다.
     * 시스템이 30일 뒤 자동 삭제한다.
     */
    fun createTrashRequest(uris: List<Uri>, trash: Boolean = true): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || uris.isEmpty()) return null
        return try {
            MediaStore.createTrashRequest(appContext.contentResolver, uris, trash).intentSender
        } catch (_: Exception) {
            null
        }
    }

    fun getDirectoryPath(item: MediaItem): String {
        val full = item.fullPath.replace('\\', '/')
        if (full.isNotBlank()) {
            val slashIdx = full.lastIndexOf('/')
            if (slashIdx > 0) return full.substring(0, slashIdx)
        }
        val rel = item.relativePath.trim('/').replace('\\', '/')
        if (rel.isNotBlank()) {
            return "${android.os.Environment.getExternalStorageDirectory().absolutePath}/$rel"
        }
        return ""
    }

    /**
     * 기기 내 실제 파일시스템에서 숨김 폴더(.nomedia 포함 또는 .으로 시작)를 자동 탐색합니다.
     */
    private suspend fun findHiddenFoldersOnDevice(): Set<String> {
        val context = currentCoroutineContext()
        context.ensureActive()
        val hiddenDirs = LinkedHashSet<String>()
        // 1. 앱 내부에서 명시적으로 숨긴 폴더들
        hiddenDirs.addAll(getHiddenFolders())

        // 2. 표준 저장소 디렉토리 및 루트 서브디렉토리 탐색
        val root = getStorageRoot()
        val candidateDirs = mutableListOf<File>()

        val standardDirs = listOf(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DCIM),
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS),
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
        ).filterNotNull()

        for (std in standardDirs) {
            context.ensureActive()
            if (std.exists() && std.isDirectory) {
                candidateDirs.add(std)
            }
        }

        root.listFiles()?.filter { 
            context.ensureActive()
            it.isDirectory && 
                !it.name.equals("Android", ignoreCase = true) &&
                !it.name.equals(".np_gallery_trash", ignoreCase = true)
        }?.forEach { dir ->
            if (candidateDirs.none { it.absolutePath == dir.absolutePath }) {
                candidateDirs.add(dir)
            }
        }

        // 각 후보 디렉토리를 최대 4단계까지 walk하여 .nomedia 파일이 있거나 이름이 .으로 시작하는 디렉토리 수집
        for (baseDir in candidateDirs) {
            context.ensureActive()
            try {
                baseDir.walkTopDown()
                    .maxDepth(4)
                    .onEnter { d ->
                        context.ensureActive()
                        !d.name.equals("Android", ignoreCase = true) &&
                        !d.name.equals(".np_gallery_trash", ignoreCase = true)
                    }
                    .forEach { file ->
                        context.ensureActive()
                        if (file.isDirectory) {
                            if (file.name.startsWith(".") || File(file, ".nomedia").exists()) {
                                hiddenDirs.add(file.absolutePath)
                            }
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Ignore IO / permission errors
            }
        }

        return hiddenDirs
    }

    internal suspend fun scanHiddenFolders(folders: Set<String>): List<MediaItem> {
        val context = currentCoroutineContext()
        val results = mutableListOf<MediaItem>()
        val visitedDirectories = HashMap<String, Int>()
        val visitedFiles = HashSet<String>()
        val supportedImageExt = MediaConstants.SUPPORTED_IMAGE_EXTENSIONS
        val supportedVideoExt = MediaConstants.SUPPORTED_VIDEO_EXTENSIONS

        // Deeper roots first: each nested root keeps its own five-level discovery budget.
        val roots = folders.map { path ->
            context.ensureActive()
            val dir = File(path)
            runCatching { dir.canonicalFile }.getOrDefault(dir.absoluteFile)
        }.distinctBy { it.path }.sortedByDescending { it.path.count { c -> c == File.separatorChar } }
        for (dir in roots) {
            context.ensureActive()
            if (!dir.exists() || !dir.isDirectory) continue
            dir.walkTopDown().maxDepth(5).onEnter { folder ->
                context.ensureActive()
                val path = runCatching { folder.canonicalPath }.getOrDefault(folder.absolutePath)
                val depth = if (folder == dir) 0 else folder.relativeTo(dir).path.count { it == File.separatorChar } + 1
                val remaining = 5 - depth
                if ((visitedDirectories[path] ?: -1) >= remaining) {
                    false
                } else {
                    visitedDirectories[path] = remaining
                    true
                }
            }.forEach { file ->
                context.ensureActive()
                val ext = file.extension.lowercase()
                val isImg = ext in supportedImageExt
                val isVid = ext in supportedVideoExt
                if (isImg || isVid) {
                    if (!file.isFile) return@forEach
                    val path = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (!visitedFiles.add(path)) return@forEach
                    val uri = Uri.fromFile(file)
                    val bucket = if (file.parentFile != null && file.parentFile!!.absolutePath != dir.absolutePath) {
                        dir.name.ifBlank { file.parentFile!!.name }
                    } else {
                        dir.name.ifBlank { "숨김 폴더" }
                    }
                    results.add(
                        MediaItem(
                            id = com.np.gallery.model.syntheticMediaId(file.absolutePath),
                            uri = uri,
                            displayName = file.name,
                            dateTaken = file.lastModified(),
                            dateModified = file.lastModified() / 1000,
                            width = 0,
                            height = 0,
                            size = file.length(),
                            bucketName = bucket,
                            mimeType = if (isVid) "video/$ext" else "image/$ext",
                            isVideo = isVid,
                            duration = 0L,
                            orientation = 0,
                            relativePath = file.parentFile?.name ?: dir.name,
                            fullPath = file.absolutePath,
                            isHidden = true
                        )
                    )
                }
            }
        }
        return results
    }

    fun hideFolder(folderPath: String): Boolean = fileOps.hideFolder(folderPath)

    fun unhideFolder(folderPath: String): Boolean = fileOps.unhideFolder(folderPath)


    // 디렉토리 경로별 숨김 여부 메모리 캐시 (불필요한 중복 디스크 I/O 완전 제거)
    private val folderHiddenCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun clearFolderHiddenCache() {
        folderHiddenCache.clear()
    }

    fun isFolderHidden(folderPath: String): Boolean {
        if (folderPath.isBlank()) return false
        folderHiddenCache[folderPath]?.let { return it }
        val canonical = runCatching { File(folderPath).canonicalPath }.getOrDefault(folderPath)
        if (canonical != folderPath && isFolderHidden(canonical)) {
            folderHiddenCache[folderPath] = true
            return true
        }

        // 만약 파일 경로가 전달된 경우에만 부모 폴더 경로를 추출하여 검사
        val normalizedPath = run {
            val fileObj = File(folderPath)
            if (fileObj.isDirectory) {
                folderPath
            } else if (fileObj.isFile) {
                fileObj.parent ?: folderPath
            } else {
                val ext = fileObj.extension.lowercase()
                if (ext.isNotEmpty() && ext in com.np.gallery.model.MediaConstants.ALL_SUPPORTED_EXTENSIONS) {
                    fileObj.parent ?: folderPath
                } else {
                    folderPath
                }
            }
        }
        val normalizedCached = folderHiddenCache[normalizedPath]
        if (normalizedCached != null) {
            folderHiddenCache[folderPath] = normalizedCached
            return normalizedCached
        }

        val hiddenSet = getHiddenFolders()
        val root = getStorageRoot().absolutePath
        var current: File? = File(normalizedPath)
        var hidden = false
        while (current != null) {
            val path = current.absolutePath
            val parentCached = folderHiddenCache[path]
            if (parentCached != null) {
                hidden = parentCached
                break
            }
            if (hiddenSet.contains(path) || 
                current.name.startsWith(".") || 
                File(current, ".nomedia").exists()) {
                hidden = true
                break
            }
            // 저장소(볼륨) 루트에서 멈춤: /storage/emulated/0, /storage/XXXX-XXXX 등.
            // 저장소 밖 경로는 자기 자신만 검사한다. 예전에는 파일시스템 루트까지 올라가서
            // '.config' 같은 무관한 상위 폴더 때문에 숨김으로 잘못 판정했음.
            val insideStorage = path.startsWith("/storage/") && path.count { it == '/' } > 2
            if (path == root || !insideStorage || current.parentFile == null) break
            current = current.parentFile
        }
        folderHiddenCache[normalizedPath] = hidden
        folderHiddenCache[folderPath] = hidden
        return hidden
    }

    internal fun resolveSourceFile(item: MediaItem): File? {
        if (item.fullPath.isNotBlank()) {
            val f = File(item.fullPath)
            if (f.exists()) return f
        }
        if (item.uri.scheme == "file") {
            val p = item.uri.path
            if (!p.isNullOrBlank()) {
                val f = File(p)
                if (f.exists()) return f
            }
        }
        if (item.uri.scheme == "content") {
            try {
                appContext.contentResolver.query(
                    item.uri,
                    arrayOf(MediaStore.MediaColumns.DATA),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (idx != -1 && !cursor.isNull(idx)) {
                            val dataPath = cursor.getString(idx)
                            if (!dataPath.isNullOrBlank()) {
                                val f = File(dataPath)
                                if (f.exists()) return f
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 이동합니다.
     * [control]: 진행 보고 + 협조적 취소(다음 파일 시작 전에 멈춤).
     */
    suspend fun moveMediaItems(items: List<MediaItem>, targetDir: File, control: OperationControl? = null): BatchOperationResult<MediaItem> =
        fileOps.moveMediaItems(items, targetDir, control)

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 복사합니다.
     */
    suspend fun copyMediaItems(items: List<MediaItem>, targetDir: File, control: OperationControl? = null): BatchOperationResult<MediaItem> =
        fileOps.copyMediaItems(items, targetDir, control)

    /**
     * 선택한 폴더들을 대상 디렉토리로 이동합니다.
     */
    suspend fun moveFolders(folderPaths: List<String>, targetDir: File, control: OperationControl? = null): BatchOperationResult<String> =
        fileOps.moveFolders(folderPaths, targetDir, control)

    /**
     * 선택한 폴더들을 대상 디렉토리로 복사합니다. 성공한 폴더 수를 돌려준다.
     */
    suspend fun copyFolders(folderPaths: List<String>, targetDir: File, control: OperationControl? = null): Int =
        fileOps.copyFolders(folderPaths, targetDir, control).successCount

    /** [copyFolders]와 같지만 되돌리기에 쓸 복사본 목록까지 돌려준다. */
    suspend fun copyFoldersDetailed(folderPaths: List<String>, targetDir: File, control: OperationControl? = null): FolderCopyResult =
        fileOps.copyFolders(folderPaths, targetDir, control)

    // --- 되돌리기(undo) ---

    /** 이동했던 파일을 원래 경로로 되돌린다([planMoveBack]으로 거른 항목). */
    suspend fun moveFilesBack(entries: List<MovedFile>, control: OperationControl? = null): BatchOperationResult<MediaItem> =
        fileOps.moveFilesBack(entries, control)

    /** 이동했던 폴더를 원래 경로로 되돌린다. */
    suspend fun moveFoldersBack(entries: List<MovedFolder>, control: OperationControl? = null): BatchOperationResult<String> =
        fileOps.moveFoldersBack(entries, control)

    /** 복사로 만든 파일만 지우고 MediaStore 행을 정리한다. */
    suspend fun deleteCreatedCopies(paths: List<String>, control: OperationControl? = null): Int =
        fileOps.deleteCreatedCopies(paths, control)

    /** 폴더 복사로 만든 파일만 지우고 빈 복사본 폴더를 정리한다. */
    suspend fun deleteCopiedFolders(copies: List<CopiedFolder>, control: OperationControl? = null): Int =
        fileOps.deleteCopiedFolders(copies, control)

    fun getHiddenFolders(): Set<String> {
        val p = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        return p?.getStringSet(KEY_HIDDEN, emptySet()) ?: emptySet()
    }

    fun saveHiddenFolders(paths: Set<String>) {
        val p = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        p?.edit()?.putStringSet(KEY_HIDDEN, paths)?.apply()
    }

    /** 앱에서 만든 폴더 중 아직 존재하는 것. 지워진 폴더는 여기서 정리한다. */
    fun getCreatedFolders(): Set<String> {
        val p = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val saved = p?.getStringSet(KEY_CREATED, emptySet()) ?: return emptySet()
        val alive = saved.filterTo(HashSet()) { File(it).isDirectory }
        if (alive.size != saved.size) p.edit().putStringSet(KEY_CREATED, alive).apply()
        return alive
    }

    fun addCreatedFolder(path: String) {
        val p = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        p?.edit()?.putStringSet(KEY_CREATED, getCreatedFolders() + File(path).absolutePath)?.apply()
    }

    // =============================================================================================
    // 폴더별 커스텀 대표 썸네일(커버) 관리
    // =============================================================================================
    fun setCustomFolderCover(folderPath: String, coverUri: String?) {
        val p = try { appContext.getSharedPreferences(PREFS_CUSTOM_COVERS, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val normalized = folderPath.trimEnd('/').replace('\\', '/')
        if (coverUri == null) {
            p?.edit()?.remove(normalized)?.apply()
        } else {
            p?.edit()?.putString(normalized, coverUri)?.apply()
        }
    }

    fun getCustomFolderCover(folderPath: String): String? {
        val p = try { appContext.getSharedPreferences(PREFS_CUSTOM_COVERS, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val normalized = folderPath.trimEnd('/').replace('\\', '/')
        return p?.getString(normalized, null)
    }

    fun hasCustomFolderCover(folderPath: String): Boolean {
        val p = try { appContext.getSharedPreferences(PREFS_CUSTOM_COVERS, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val normalized = folderPath.trimEnd('/').replace('\\', '/')
        return p?.contains(normalized) ?: false
    }

    /**
     * 특정 디렉토리 하위의 모든 미디어스토어 Uri 목록을 조회합니다 (Scoped Storage 삭제용)
     */
    fun queryMediaUrisInDirectory(dirPath: String): List<Uri> {
        val uris = mutableListOf<Uri>()
        val norm = dirPath.trimEnd('/').replace('\\', '/')
        for (tableUri in listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)) {
            try {
                appContext.contentResolver.query(
                    tableUri,
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA),
                    "${MediaStore.MediaColumns.DATA} LIKE ?",
                    arrayOf("$norm/%"),
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext()) {
                        if (idIdx != -1) {
                            val id = cursor.getLong(idIdx)
                            uris.add(ContentUris.withAppendedId(tableUri, id))
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return uris
    }

    /**
     * 폴더의 이름을 변경합니다.
     * 파일시스템 이름 변경 -> MediaStore 구 경로 삭제 -> 새 경로 인덱싱 -> 커버 및 숨김 설정 마이그레이션
     */
    suspend fun renameFolder(folderPath: String, newName: String, control: OperationControl? = null): Result<String> =
        fileOps.renameFolder(folderPath, newName, control)

    companion object {
        internal const val PREFS_HIDDEN = "np_gallery_hidden_folders"
        internal const val KEY_HIDDEN = "hidden_paths"
        private const val KEY_CREATED = "created_paths"
        internal const val PREFS_CUSTOM_COVERS = "np_gallery_folder_covers"
        private const val PREFS_PENDING_SCANS = "np_gallery_pending_scans"
        private const val KEY_PENDING_SCAN_PATHS = "pending_scan_paths"
    }
}

