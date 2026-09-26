package com.np.gallery.data

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import androidx.exifinterface.media.ExifInterface
import com.np.gallery.model.Album
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.CopyResult
import com.np.gallery.model.ExifHelper
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.ItemOperationResult
import com.np.gallery.model.MediaConstants
import com.np.gallery.model.MediaDetails
import com.np.gallery.model.MediaItem
import com.np.gallery.model.MoveResult
import com.np.gallery.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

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
            val uri = scanFileAwait(file.absolutePath)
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
        val imageList = queryImageItems()
        val videoList = queryVideoItems()
        val combined = ArrayList<MediaItem>(imageList.size + videoList.size).apply {
            addAll(imageList)
            addAll(videoList)
        }

        val finalItems = if (showHidden) {
            val hiddenFolders = findHiddenFoldersOnDevice()
            val hiddenItems = scanHiddenFolders(hiddenFolders)
            val mappedCombined = combined.map { item ->
                val dirPath = getDirectoryPath(item)
                if (item.isHidden || isFolderHidden(dirPath) || item.displayName.startsWith(".") || dirPath.split("/").any { it.startsWith(".") }) {
                    item.copy(isHidden = true)
                } else {
                    item
                }
            }
            val existingPaths = HashSet<String>(mappedCombined.size)
            for (m in mappedCombined) {
                if (m.fullPath.isNotBlank()) existingPaths.add(m.fullPath)
            }
            val resultList = ArrayList<MediaItem>(mappedCombined.size + hiddenItems.size)
            resultList.addAll(mappedCombined)
            for (h in hiddenItems) {
                if (h.fullPath.isBlank() || h.fullPath !in existingPaths) {
                    resultList.add(h)
                }
            }
            resultList
        } else {
            combined.filter { item ->
                val dirPath = getDirectoryPath(item)
                !item.isHidden && 
                    !item.displayName.startsWith(".") && 
                    !dirPath.split("/").any { it.startsWith(".") } && 
                    !isFolderHidden(dirPath)
            }
        }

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


    private fun queryImageItems(): List<MediaItem> {
        val projectionList = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.ORIENTATION,
            MediaStore.MediaColumns.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.MediaColumns.RELATIVE_PATH)
        }

        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val result = mutableListOf<MediaItem>()

        appContext.contentResolver.query(
            collection,
            projectionList.toTypedArray(),
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val takenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
            val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
            val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            val orientationCol = cursor.getColumnIndex(MediaStore.Images.Media.ORIENTATION)
            val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val dateTaken = when {
                    takenCol != -1 && !cursor.isNull(takenCol) -> cursor.getLong(takenCol)
                    addedCol != -1 && !cursor.isNull(addedCol) -> cursor.getLong(addedCol) * 1000L
                    else -> 0L
                }
                val mimeType = if (mimeCol != -1 && !cursor.isNull(mimeCol)) {
                    cursor.getString(mimeCol) ?: "image/*"
                } else {
                    "image/*"
                }
                val fullPath = if (dataCol != -1 && !cursor.isNull(dataCol)) {
                    cursor.getString(dataCol) ?: ""
                } else ""
                // 행마다 File.exists()를 호출하지 않음: Android 11+ FUSE에서 건당 stat 비용이 커서 콜드 스타트가 사진 수에 비례해 느려짐.
                // note: 이동 직후 등 MediaStore에 잠깐 남은 유령 행은 썸네일 로드 실패로만 드러남 — 문제되면 백그라운드 사후 검증 추가
                val relativePath = if (relativePathCol != -1 && !cursor.isNull(relativePathCol)) {
                    cursor.getString(relativePathCol) ?: ""
                } else ""
                val orientation = if (orientationCol != -1 && !cursor.isNull(orientationCol)) {
                    cursor.getInt(orientationCol)
                } else 0

                result += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    displayName = if (nameCol != -1 && !cursor.isNull(nameCol)) cursor.getString(nameCol) ?: "" else "",
                    dateTaken = dateTaken,
                    width = if (widthCol != -1 && !cursor.isNull(widthCol)) cursor.getInt(widthCol) else 0,
                    height = if (heightCol != -1 && !cursor.isNull(heightCol)) cursor.getInt(heightCol) else 0,
                    size = if (sizeCol != -1 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L,
                    bucketName = if (bucketCol != -1 && !cursor.isNull(bucketCol)) cursor.getString(bucketCol) ?: "" else "",
                    mimeType = mimeType,
                    isVideo = false,
                    duration = 0L,
                    orientation = orientation,
                    relativePath = relativePath,
                    fullPath = fullPath
                )
            }
        }
        return result
    }

    private fun queryVideoItems(): List<MediaItem> {
        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DURATION,
            MediaStore.MediaColumns.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.MediaColumns.RELATIVE_PATH)
            projectionList.add(MediaStore.Video.Media.ORIENTATION)
        }

        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val result = mutableListOf<MediaItem>()

        appContext.contentResolver.query(
            collection,
            projectionList.toTypedArray(),
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val takenCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
            val addedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            } else -1
            val orientationCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.ORIENTATION)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val dateTaken = when {
                    takenCol != -1 && !cursor.isNull(takenCol) -> cursor.getLong(takenCol)
                    addedCol != -1 && !cursor.isNull(addedCol) -> cursor.getLong(addedCol) * 1000L
                    else -> 0L
                }
                val mimeType = if (mimeCol != -1 && !cursor.isNull(mimeCol)) {
                    cursor.getString(mimeCol) ?: "video/*"
                } else {
                    "video/*"
                }
                val fullPath = if (dataCol != -1 && !cursor.isNull(dataCol)) {
                    cursor.getString(dataCol) ?: ""
                } else ""
                // 행마다 File.exists()를 호출하지 않음: Android 11+ FUSE에서 건당 stat 비용이 커서 콜드 스타트가 사진 수에 비례해 느려짐.
                // note: 이동 직후 등 MediaStore에 잠깐 남은 유령 행은 썸네일 로드 실패로만 드러남 — 문제되면 백그라운드 사후 검증 추가
                val relativePath = if (relativePathCol != -1 && !cursor.isNull(relativePathCol)) {
                    cursor.getString(relativePathCol) ?: ""
                } else ""
                val duration = if (durationCol != -1 && !cursor.isNull(durationCol)) {
                    cursor.getLong(durationCol)
                } else 0L
                val orientation = if (orientationCol != -1 && !cursor.isNull(orientationCol)) {
                    cursor.getInt(orientationCol)
                } else 0

                result += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    displayName = if (nameCol != -1 && !cursor.isNull(nameCol)) cursor.getString(nameCol) ?: "" else "",
                    dateTaken = dateTaken,
                    width = if (widthCol != -1 && !cursor.isNull(widthCol)) cursor.getInt(widthCol) else 0,
                    height = if (heightCol != -1 && !cursor.isNull(heightCol)) cursor.getInt(heightCol) else 0,
                    size = if (sizeCol != -1 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L,
                    bucketName = if (bucketCol != -1 && !cursor.isNull(bucketCol)) cursor.getString(bucketCol) ?: "" else "",
                    mimeType = mimeType,
                    isVideo = true,
                    duration = duration,
                    orientation = orientation,
                    relativePath = relativePath,
                    fullPath = fullPath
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
                val isHidden = list.all { it.isHidden } || isFolderHidden(fPath) || list.any { it.isHidden && isFolderHidden(getDirectoryPath(it)) }
                
                // 커버 썸네일: 일반 앨범은 절대 숨김 미디어를 대표 커버로 사용하지 않음
                val coverMedia = if (isHidden) {
                    list.maxByOrNull { it.dateTaken }
                } else {
                    list.filter { !it.isHidden && !isFolderHidden(getDirectoryPath(it)) }
                        .maxByOrNull { it.dateTaken }
                }

                val count = if (isHidden) {
                    list.size
                } else {
                    list.count { !it.isHidden && !isFolderHidden(getDirectoryPath(it)) }
                }

                val customCover = getCustomFolderCover(fPath) ?: getCustomFolderCover(bucket)
                val finalCoverUri = customCover?.let { Uri.parse(it) } ?: coverMedia?.uri

                Album(
                    name = bucket,
                    coverUri = finalCoverUri,
                    count = count,
                    relativePath = sample?.relativePath ?: "",
                    folderPath = fPath,
                    isHidden = isHidden
                )
            }
            .filter { it.count > 0 && it.coverUri != null }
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

            return com.np.gallery.model.FolderNode(
                path = path,
                name = name,
                parentPath = parent,
                coverUri = finalCover,
                mediaCount = if (isPathHidden) mediaInDir.size else eligibleMedia.size,
                subFolders = subNodes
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

    // 디렉토리 -> 미디어 목록 / 미디어를 품은 모든 조상 디렉토리 인덱스.
    // 탐색기가 폴더를 열 때마다 전체 목록(수천 건)을 다시 훑지 않도록 같은 items 인스턴스면 재사용한다.
    private class FolderIndex(
        val mediaByDir: Map<String, List<MediaItem>>,
        val dirsWithMedia: Set<String>
    )

    @Volatile
    private var folderIndexCache: Pair<List<MediaItem>, FolderIndex>? = null

    private fun folderIndexFor(items: List<MediaItem>): FolderIndex {
        folderIndexCache?.let { (source, index) -> if (source === items) return index }
        val rootPath = getStorageRoot().absolutePath
        val mediaByDir = HashMap<String, MutableList<MediaItem>>(128)
        val dirsWithMedia = HashSet<String>(256)
        for (item in items) {
            val fp = item.fullPath
            val slash = fp.lastIndexOf('/')
            if (slash <= 0) continue
            val dirPath = fp.substring(0, slash)
            mediaByDir.getOrPut(dirPath) { mutableListOf() }.add(item)

            var p = dirPath
            while (p.length >= rootPath.length && p.startsWith(rootPath)) {
                if (!dirsWithMedia.add(p)) break // 이미 등록된 조상이면 그 위도 등록돼 있음
                val nextSlash = p.lastIndexOf('/')
                if (nextSlash <= 0) break
                p = p.substring(0, nextSlash)
            }
        }
        val index = FolderIndex(mediaByDir, dirsWithMedia)
        folderIndexCache = items to index
        return index
    }

    /**
     * 특정 부모 디렉토리의 하위 폴더 중 사진/동영상이 실제로 존재하는 폴더만 조회합니다.
     * 비어있는 폴더(Alarms, Documents 등)는 제외하여 사용자에게 의미 있는 폴더만 보여줍니다.
     */
    fun getPhysicalSubFolders(
        parentDir: File,
        showHidden: Boolean,
        items: List<MediaItem>
    ): List<com.np.gallery.model.FolderNode> {
        val root = getStorageRoot()
        val rootPath = root.absolutePath
        val files = parentDir.listFiles() ?: return emptyList()

        val supportedImg = MediaConstants.SUPPORTED_IMAGE_EXTENSIONS
        val supportedVid = MediaConstants.SUPPORTED_VIDEO_EXTENSIONS

        // 1. 디렉토리 인덱스는 같은 items 목록이면 재사용 (호출마다 전체 목록을 다시 훑지 않음)
        val index = folderIndexFor(items)
        val mediaByDir = index.mediaByDir
        val dirsWithMedia = index.dirsWithMedia

        // 확장자를 먼저 보고, 미디어 확장자일 때만 stat(isFile) — FUSE에서 파일마다 stat하는 비용을 피함
        fun hasMediaShallow(dir: File): Boolean {
            val names = dir.list() ?: return false
            for (name in names) {
                val ext = name.substringAfterLast('.', "").lowercase()
                if ((ext in supportedImg || ext in supportedVid) && File(dir, name).isFile) return true
            }
            return false
        }

        // 2. 디렉토리 필터링: 미디어가 내부에 존재하거나 직접 사진/동영상을 포함하는 폴더만 유지
        val subDirs = files.filter { file ->
            !file.name.equals("Android", ignoreCase = true) &&
                !file.name.equals(".np_gallery_trash", ignoreCase = true) &&
                file.isDirectory &&
                (showHidden || !isFolderHidden(file.absolutePath)) &&
                (file.absolutePath in dirsWithMedia || hasMediaShallow(file))
        }.sortedBy { it.name.lowercase() }

        val parentRelative = if (parentDir.absolutePath == rootPath) {
            ""
        } else {
            parentDir.absolutePath.removePrefix("$rootPath/").trim('/')
        }

        val depth = if (parentRelative.isEmpty()) 0 else parentRelative.count { it == '/' } + 1

        return subDirs.map { subDir ->
            val isSubDirHidden = isFolderHidden(subDir.absolutePath)
            val relPath = if (parentRelative.isEmpty()) subDir.name else "$parentRelative/${subDir.name}"
            val mediaInDir = mediaByDir[subDir.absolutePath] ?: emptyList()

            // 하위 폴더 중 미디어를 포함한 폴더만 카운트
            val childFiles = subDir.listFiles { f ->
                !f.name.equals("Android", ignoreCase = true) &&
                    !f.name.equals(".np_gallery_trash", ignoreCase = true) &&
                    f.isDirectory &&
                    (showHidden || !isFolderHidden(f.absolutePath)) &&
                    (f.absolutePath in dirsWithMedia || hasMediaShallow(f))
            }
            val hasChildDirs = childFiles?.isNotEmpty() == true
            val childCount = childFiles?.size ?: 0

            val visibleMediaInDir = if (isSubDirHidden) {
                mediaInDir
            } else {
                mediaInDir.filter { !it.isHidden }
            }

            // 하위 디렉토리 커버 썸네일: childFiles에서 direct media를 mediaByDir에서 O(1) 조회
            val childCover = if (visibleMediaInDir.isEmpty() && hasChildDirs) {
                childFiles?.firstNotNullOfOrNull { child ->
                    mediaByDir[child.absolutePath]?.firstOrNull { isSubDirHidden || !it.isHidden }?.uri
                }
            } else null

            val effectiveMediaCount = if (visibleMediaInDir.isNotEmpty()) {
                visibleMediaInDir.size
            } else {
                childFiles?.sumOf { mediaByDir[it.absolutePath]?.size ?: 0 } ?: 0
            }

            // 커버 썸네일:
            // 1순위: subDir 직접 미디어 중 최신
            // 2순위: 직하위 폴더 미디어 중 최신
            // 3순위: 미디어스토어 미인덱싱 폴더인 경우 1단계 얕은 디스크 파일 스캔
            val customCover = getCustomFolderCover(subDir.absolutePath) ?: getCustomFolderCover(relPath)
            val finalCoverUri = customCover?.let { Uri.parse(it) } ?: (visibleMediaInDir.maxByOrNull { it.dateTaken }?.uri
                ?: childCover
                ?: if (effectiveMediaCount == 0 && subDir.absolutePath !in dirsWithMedia) {
                    subDir.listFiles { f ->
                        val ext = f.extension.lowercase()
                        (ext in supportedImg || ext in supportedVid) &&
                            (isSubDirHidden || !f.name.startsWith(".")) && f.isFile
                    }?.maxByOrNull { it.lastModified() }?.let { Uri.fromFile(it) }
                } else null)

            com.np.gallery.model.FolderNode(
                path = relPath,
                name = subDir.name,
                parentPath = parentRelative.ifEmpty { null },
                absolutePath = subDir.absolutePath,
                coverUri = finalCoverUri,
                mediaCount = effectiveMediaCount,
                depth = depth,
                hasSubFolders = hasChildDirs,
                subFolderCount = childCount,
                subFolders = emptyList()
            )
        }
    }

    /**
     * 펼쳐진 트리 경로 목록(expandedPaths)에 따라 계층적으로 평탄화된 트리 노드 리스트를 생성합니다.
     */
    fun buildFlattenedTree(
        items: List<MediaItem>,
        showHidden: Boolean,
        expandedPaths: Set<String>
    ): List<com.np.gallery.model.FolderNode> {
        val root = getStorageRoot()
        val result = mutableListOf<com.np.gallery.model.FolderNode>()

        fun traverse(dir: File, currentDepth: Int) {
            val subNodes = getPhysicalSubFolders(dir, showHidden, items)
            for (node in subNodes) {
                val isExpanded = node.path in expandedPaths
                result.add(node.copy(depth = currentDepth, subFolders = emptyList()))
                if (isExpanded && node.hasSubFolders) {
                    val childDir = File(node.absolutePath)
                    if (childDir.exists() && childDir.isDirectory) {
                        traverse(childDir, currentDepth + 1)
                    }
                }
            }
        }

        traverse(root, 0)
        return result
    }

    /**
     * 특정 물리 디렉토리 안의 사진 및 동영상 목록을 반환합니다.
     * 실제 물리 디렉토리의 파일들을 기준으로 하되, MediaStore에 인덱싱된 메타데이터를 매핑하여
     * 이동/삭제/추가 작업이 지연 없이 0ms 즉시 정확하게 반영되도록 보장합니다.
     */
    fun getMediaInPhysicalDir(
        dir: File,
        items: List<MediaItem>,
        showHidden: Boolean = false
    ): List<MediaItem> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val targetPath = dir.absolutePath
        val isDirHidden = isFolderHidden(targetPath)

        val files = dir.listFiles() ?: return emptyList()
        val supportedImg = MediaConstants.SUPPORTED_IMAGE_EXTENSIONS
        val supportedVid = MediaConstants.SUPPORTED_VIDEO_EXTENSIONS

        val mediaFiles = files.filter { file ->
            val ext = file.extension.lowercase()
            (ext in supportedImg || ext in supportedVid) &&
                (showHidden || isDirHidden || !file.name.startsWith(".")) && file.isFile
        }

        if (mediaFiles.isEmpty()) return emptyList()

        val indexedByPath = (folderIndexFor(items).mediaByDir[targetPath] ?: emptyList()).associateBy { it.fullPath }

        return mediaFiles.map { file ->
            indexedByPath[file.absolutePath] ?: run {
                val ext = file.extension.lowercase()
                val isVid = ext in supportedVid
                MediaItem(
                    id = file.absolutePath.hashCode().toLong(),
                    uri = Uri.fromFile(file),
                    displayName = file.name,
                    dateTaken = file.lastModified(),
                    width = 0,
                    height = 0,
                    size = file.length(),
                    bucketName = dir.name,
                    mimeType = if (isVid) "video/$ext" else "image/$ext",
                    isVideo = isVid,
                    orientation = 0,
                    fullPath = file.absolutePath,
                    relativePath = dir.name
                )
            }
        }.sortedByDescending { it.dateTaken }
    }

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

        val res = if (width > 0 && height > 0) "$width × $height" else "알 수 없음"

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
    private fun findHiddenFoldersOnDevice(): Set<String> {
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
            if (std.exists() && std.isDirectory) {
                candidateDirs.add(std)
            }
        }

        root.listFiles()?.filter { 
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
            try {
                baseDir.walkTopDown()
                    .maxDepth(4)
                    .onEnter { d ->
                        !d.name.equals("Android", ignoreCase = true) &&
                        !d.name.equals(".np_gallery_trash", ignoreCase = true)
                    }
                    .forEach { file ->
                        if (file.isDirectory) {
                            if (file.name.startsWith(".") || File(file, ".nomedia").exists()) {
                                hiddenDirs.add(file.absolutePath)
                            }
                        }
                    }
            } catch (e: Exception) {
                // Ignore IO / permission errors
            }
        }

        return hiddenDirs
    }

    private fun scanHiddenFolders(folders: Set<String>): List<MediaItem> {
        val results = mutableListOf<MediaItem>()
        val supportedImageExt = MediaConstants.SUPPORTED_IMAGE_EXTENSIONS
        val supportedVideoExt = MediaConstants.SUPPORTED_VIDEO_EXTENSIONS

        for (dirPath in folders) {
            val dir = java.io.File(dirPath)
            if (!dir.exists() || !dir.isDirectory) continue
            dir.walkTopDown().maxDepth(5).filter { it.isFile }.forEach { file ->
                val ext = file.extension.lowercase()
                val isImg = ext in supportedImageExt
                val isVid = ext in supportedVideoExt
                if (isImg || isVid) {
                    val uri = Uri.fromFile(file)
                    val bucket = if (file.parentFile != null && file.parentFile!!.absolutePath != dir.absolutePath) {
                        dir.name.ifBlank { file.parentFile!!.name }
                    } else {
                        dir.name.ifBlank { "숨김 폴더" }
                    }
                    results.add(
                        MediaItem(
                            id = file.absolutePath.hashCode().toLong(),
                            uri = uri,
                            displayName = file.name,
                            dateTaken = file.lastModified(),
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

    fun hideFolder(folderPath: String): Boolean {
        if (folderPath.isBlank()) return false
        return try {
            val dir = java.io.File(folderPath)
            if (!dir.exists()) dir.mkdirs()
            val nomedia = java.io.File(dir, ".nomedia")
            if (!nomedia.exists()) {
                nomedia.createNewFile()
            }
            val cur = getHiddenFolders().toMutableSet()
            cur.add(dir.absolutePath)
            saveHiddenFolders(cur)
            clearFolderHiddenCache()

            android.media.MediaScannerConnection.scanFile(
                appContext,
                arrayOf(nomedia.absolutePath, dir.absolutePath),
                null,
                null
            )
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun unhideFolder(folderPath: String): Boolean {
        if (folderPath.isBlank()) return false
        return try {
            val dir = java.io.File(folderPath)
            val nomedia = java.io.File(dir, ".nomedia")
            if (nomedia.exists()) {
                nomedia.delete()
            }
            val cur = getHiddenFolders().toMutableSet()
            cur.remove(dir.absolutePath)
            saveHiddenFolders(cur)
            clearFolderHiddenCache()

            val filesToScan = dir.listFiles()?.map { it.absolutePath }?.toTypedArray() ?: arrayOf(dir.absolutePath)
            android.media.MediaScannerConnection.scanFile(
                appContext,
                filesToScan,
                null,
                null
            )
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // 디렉토리 경로별 숨김 여부 메모리 캐시 (불필요한 중복 디스크 I/O 완전 제거)
    private val folderHiddenCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun clearFolderHiddenCache() {
        folderHiddenCache.clear()
    }

    fun isFolderHidden(folderPath: String): Boolean {
        if (folderPath.isBlank()) return false
        val cached = folderHiddenCache[folderPath]
        if (cached != null) return cached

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

    private fun resolveSourceFile(item: MediaItem): File? {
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

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun verifyMediaStoreUriExists(uri: Uri): Boolean {
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst() && cursor.count > 0
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun queryMediaStoreUriForPath(path: String): Uri? {
        for (tableUri in listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )) {
            try {
                appContext.contentResolver.query(
                    tableUri,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(path),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        if (idIdx != -1) {
                            val id = cursor.getLong(idIdx)
                            return ContentUris.withAppendedId(tableUri, id)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun deleteOldMediaStoreRecords(oldPath: String, excludeUri: Uri? = null) {
        for (tableUri in listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )) {
            try {
                appContext.contentResolver.query(
                    tableUri,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(oldPath),
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext()) {
                        if (idIdx != -1) {
                            val id = cursor.getLong(idIdx)
                            val uri = ContentUris.withAppendedId(tableUri, id)
                            if (uri != excludeUri) {
                                try {
                                    appContext.contentResolver.delete(uri, null, null)
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private suspend fun scanFileAwait(path: String, timeoutMs: Long = 3000L): Uri? {
        val file = File(path)
        if (!file.exists()) return null

        val customScanner = mediaScanner
        if (customScanner != null) {
            return customScanner(listOf(file.absolutePath))[file.absolutePath]
        }

        var scannedUri: Uri? = null
        try {
            scannedUri = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Uri?> { cont ->
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(file.absolutePath),
                        null
                    ) { _, uri ->
                        if (cont.isActive) {
                            cont.resume(uri)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        if (scannedUri != null && verifyMediaStoreUriExists(scannedUri)) {
            return scannedUri
        }

        val queriedUri = queryMediaStoreUriForPath(file.absolutePath)
        if (queriedUri != null && verifyMediaStoreUriExists(queriedUri)) {
            return queriedUri
        }

        return null
    }

    private suspend fun scanFilesAwait(paths: List<String>, timeoutMsPerFile: Long = 1000L, maxTimeoutMs: Long = 30000L): Map<String, Uri?> {
        if (paths.isEmpty()) return emptyMap()

        val customScanner = mediaScanner
        if (customScanner != null) {
            return customScanner(paths)
        }

        val totalTimeout = (paths.size * timeoutMsPerFile).coerceIn(3000L, maxTimeoutMs)
        val scannedMap = java.util.concurrent.ConcurrentHashMap<String, Uri?>()

        try {
            withTimeoutOrNull(totalTimeout) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val remaining = AtomicInteger(paths.size)
                    MediaScannerConnection.scanFile(
                        appContext,
                        paths.toTypedArray(),
                        null
                    ) { path, uri ->
                        if (path != null) {
                            scannedMap[path] = uri
                        }
                        if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                            cont.resume(Unit)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        val finalMap = mutableMapOf<String, Uri?>()
        for (path in paths) {
            var uri = scannedMap[path]
            if (uri == null || !verifyMediaStoreUriExists(uri)) {
                uri = queryMediaStoreUriForPath(path)
            }
            finalMap[path] = uri
        }
        return finalMap
    }

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 이동합니다.
     */
    suspend fun moveMediaItems(items: List<MediaItem>, targetDir: File): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<MoveResult>()

        for (item in items) {
            val srcFile = resolveSourceFile(item)
            if (srcFile == null || !srcFile.exists()) {
                results.add(MoveResult(item, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Source file does not exist"))
                continue
            }

            val srcCanonical = try { srcFile.canonicalFile } catch (_: Exception) { srcFile.absoluteFile }
            val targetFileCandidate = File(targetDir, srcFile.name)
            val destCanonical = try { targetFileCandidate.canonicalFile } catch (_: Exception) { targetFileCandidate.absoluteFile }

            if (srcCanonical.path == destCanonical.path) {
                results.add(MoveResult(item, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path))
                continue
            }

            var destFile = File(targetDir, srcFile.name)
            val nameWithoutExt = srcFile.nameWithoutExtension
            val ext = srcFile.extension
            var counter = 1
            while (destFile.exists() && (try { destFile.canonicalPath } catch (_: Exception) { destFile.absolutePath }) != srcCanonical.path) {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                destFile = File(targetDir, newName)
                counter++
            }

            if (try { destFile.canonicalPath } catch (_: Exception) { destFile.absolutePath } == srcCanonical.path) {
                results.add(MoveResult(item, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path))
                continue
            }

            val partialFile = File(targetDir, ".${destFile.name}.${UUID.randomUUID()}.partial")
            val srcDigest = MessageDigest.getInstance("SHA-256")
            var bytesCopied = 0L

            try {
                srcFile.inputStream().buffered().use { input ->
                    FileOutputStream(partialFile).buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            srcDigest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            bytesCopied += read
                        }
                        output.flush()
                    }
                }
            } catch (e: Exception) {
                partialFile.delete()
                results.add(MoveResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = e.message))
                continue
            }

            val srcHash = srcDigest.digest().joinToString("") { "%02x".format(it) }
            val destHash = try { calculateSha256(partialFile) } catch (_: Exception) { null }
            if (destHash == null || bytesCopied != partialFile.length() || bytesCopied != srcFile.length() || srcHash != destHash) {
                partialFile.delete()
                results.add(MoveResult(item, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Byte count or SHA-256 mismatch"))
                continue
            }

            while (destFile.exists()) {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                destFile = File(targetDir, newName)
                counter++
            }

            val renamed = partialFile.renameTo(destFile)
            if (!renamed) {
                partialFile.delete()
                results.add(MoveResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to rename partial file to destination"))
                continue
            }

            val newUri = scanFileAwait(destFile.absolutePath)
            if (newUri == null) {
                addPendingScanPath(destFile.absolutePath)
                results.add(MoveResult(item, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, targetPath = destFile.absolutePath, errorMessage = "MediaStore scan timed out or failed; queued for retry"))
                continue
            }

            val oldUrisToDelete = mutableSetOf<Uri>()
            if (item.uri.scheme == "content" && item.uri != newUri) {
                oldUrisToDelete.add(item.uri)
            }
            val queriedOldUri = queryMediaStoreUriForPath(srcFile.absolutePath)
            if (queriedOldUri != null && queriedOldUri != newUri) {
                oldUrisToDelete.add(queriedOldUri)
            }

            srcFile.setWritable(true)
            var sourceDeleted = fileDeleteOverride?.invoke(srcFile) ?: srcFile.delete()
            if (!sourceDeleted && oldUrisToDelete.isNotEmpty()) {
                for (oldUri in oldUrisToDelete) {
                    try {
                        if (appContext.contentResolver.delete(oldUri, null, null) > 0) {
                            sourceDeleted = !srcFile.exists()
                            if (sourceDeleted) break
                        }
                    } catch (_: Exception) {}
                }
            }

            if (!sourceDeleted) {
                results.add(MoveResult(item, ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, targetPath = destFile.absolutePath, errorMessage = "Target registered but source file could not be deleted"))
                continue
            }

            for (oldUri in oldUrisToDelete) {
                try {
                    appContext.contentResolver.delete(oldUri, null, null)
                } catch (_: Exception) {}
            }
            deleteOldMediaStoreRecords(srcFile.absolutePath, excludeUri = newUri)

            results.add(MoveResult(item, ItemOpStatus.SUCCESS, targetPath = destFile.absolutePath))
        }

        BatchOperationResult(results)
    }

    /**
     * 선택한 미디어 파일들을 대상 디렉토리로 복사합니다.
     */
    suspend fun copyMediaItems(items: List<MediaItem>, targetDir: File): BatchOperationResult<MediaItem> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<CopyResult>()

        for (item in items) {
            val srcFile = resolveSourceFile(item)
            val inputStream = when {
                srcFile != null && srcFile.exists() -> try { srcFile.inputStream() } catch (_: Exception) { null }
                else -> try { appContext.contentResolver.openInputStream(item.uri) } catch (_: Exception) { null }
            }
            if (inputStream == null) {
                results.add(CopyResult(item, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Cannot open input stream for source"))
                continue
            }

            val baseName = item.displayName.ifBlank { srcFile?.name ?: "media_${item.id}" }
            var destFile = File(targetDir, baseName)
            val nameWithoutExt = destFile.nameWithoutExtension
            val ext = destFile.extension
            var counter = 1
            while (destFile.exists()) {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                destFile = File(targetDir, newName)
                counter++
            }

            val partialFile = File(targetDir, ".${destFile.name}.${UUID.randomUUID()}.partial")
            val srcDigest = MessageDigest.getInstance("SHA-256")
            var bytesCopied = 0L

            try {
                inputStream.buffered().use { input ->
                    FileOutputStream(partialFile).buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            srcDigest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            bytesCopied += read
                        }
                        output.flush()
                    }
                }
            } catch (e: Exception) {
                partialFile.delete()
                results.add(CopyResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = e.message))
                continue
            }

            val srcHash = srcDigest.digest().joinToString("") { "%02x".format(it) }
            val destHash = try { calculateSha256(partialFile) } catch (_: Exception) { null }
            val expectedLength = if (srcFile != null && srcFile.exists() && srcFile.length() > 0) srcFile.length() else if (item.size > 0) item.size else bytesCopied

            if (destHash == null || bytesCopied != partialFile.length() || (expectedLength > 0 && bytesCopied != expectedLength) || srcHash != destHash) {
                partialFile.delete()
                results.add(CopyResult(item, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Byte count or SHA-256 mismatch"))
                continue
            }

            while (destFile.exists()) {
                val newName = if (ext.isNotEmpty()) "${nameWithoutExt}_$counter.$ext" else "${nameWithoutExt}_$counter"
                destFile = File(targetDir, newName)
                counter++
            }

            val renamed = partialFile.renameTo(destFile)
            if (!renamed) {
                partialFile.delete()
                results.add(CopyResult(item, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to rename partial file to destination"))
                continue
            }

            val newUri = scanFileAwait(destFile.absolutePath)
            if (newUri == null) {
                addPendingScanPath(destFile.absolutePath)
                results.add(CopyResult(item, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, targetPath = destFile.absolutePath, errorMessage = "MediaStore scan timed out or failed; queued for retry"))
                continue
            }

            results.add(CopyResult(item, ItemOpStatus.SUCCESS, targetPath = destFile.absolutePath))
        }

        BatchOperationResult(results)
    }

    private data class FileSnapshot(
        val relativePath: String,
        val sourceFile: File,
        val size: Long
    )

    /**
     * 선택한 폴더들을 대상 디렉토리로 이동합니다.
     */
    suspend fun moveFolders(folderPaths: List<String>, targetDir: File): BatchOperationResult<String> = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val results = mutableListOf<ItemOperationResult<String>>()

        for (path in folderPaths) {
            val srcDir = File(path)
            if (!srcDir.exists() || !srcDir.isDirectory) {
                results.add(ItemOperationResult(path, ItemOpStatus.FAILED_SOURCE_NOT_FOUND, errorMessage = "Source folder does not exist or is not a directory"))
                continue
            }

            val srcCanonical = try { srcDir.canonicalFile } catch (_: Exception) { srcDir.absoluteFile }
            val targetCanonical = try { targetDir.canonicalFile } catch (_: Exception) { targetDir.absoluteFile }

            if (srcCanonical.path == targetCanonical.path || targetCanonical.path.startsWith(srcCanonical.path + File.separator)) {
                results.add(ItemOperationResult(path, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path, errorMessage = "Cannot move folder into itself or same location"))
                continue
            }

            var destDir = File(targetDir, srcDir.name)
            val dirName = srcDir.name
            var counter = 1
            while (destDir.exists() && (try { destDir.canonicalPath } catch (_: Exception) { destDir.absolutePath }) != srcCanonical.path) {
                destDir = File(targetDir, "${dirName}_$counter")
                counter++
            }

            if (try { destDir.canonicalPath } catch (_: Exception) { destDir.absolutePath } == srcCanonical.path) {
                results.add(ItemOperationResult(path, ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = srcCanonical.path))
                continue
            }

            val snapshots = srcDir.walkTopDown()
                .filter { it.isFile }
                .map { file -> FileSnapshot(file.toRelativeString(srcDir), file, file.length()) }
                .toList()

            val movedByRename = try {
                folderRenameOverride?.invoke(srcDir, destDir) ?: (srcDir.renameTo(destDir) && destDir.exists() && !srcDir.exists())
            } catch (_: Exception) {
                false
            }

            val createdFiles = mutableListOf<File>()

            if (movedByRename) {
                destDir.walkTopDown().filter { it.isFile }.forEach { createdFiles.add(it) }
            } else {
                if (!destDir.exists()) destDir.mkdirs()
                var copyFailed = false

                for (snap in snapshots) {
                    val targetFile = File(destDir, snap.relativePath)
                    targetFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

                    val partialFile = File(targetFile.parentFile, ".${targetFile.name}.${UUID.randomUUID()}.partial")
                    var bytesWritten = 0L
                    val writeOk = try {
                        snap.sourceFile.inputStream().buffered().use { input ->
                            FileOutputStream(partialFile).buffered().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var read: Int
                                while (input.read(buffer).also { read = it } != -1) {
                                    output.write(buffer, 0, read)
                                    bytesWritten += read
                                }
                                output.flush()
                            }
                        }
                        true
                    } catch (_: Exception) {
                        partialFile.delete()
                        false
                    }

                    if (!writeOk || bytesWritten != snap.size || partialFile.length() != snap.size) {
                        partialFile.delete()
                        copyFailed = true
                        break
                    }

                    if (!partialFile.renameTo(targetFile)) {
                        partialFile.delete()
                        copyFailed = true
                        break
                    }

                    createdFiles.add(targetFile)
                }

                if (copyFailed) {
                    destDir.deleteRecursively()
                    results.add(ItemOperationResult(path, ItemOpStatus.FAILED_TARGET_WRITE, errorMessage = "Failed to copy all files during folder move"))
                    continue
                }

                val verificationPassed = snapshots.all { snap ->
                    val tf = File(destDir, snap.relativePath)
                    tf.exists() && tf.length() == snap.size
                }

                if (!verificationPassed) {
                    destDir.deleteRecursively()
                    results.add(ItemOperationResult(path, ItemOpStatus.FAILED_VERIFICATION, errorMessage = "Snapshot verification failed after copying folder"))
                    continue
                }
            }

            val scanResults = scanFilesAwait(createdFiles.map { it.absolutePath })
            val mediaCreatedFiles = createdFiles.filter {
                it.extension.lowercase() in com.np.gallery.model.MediaConstants.ALL_SUPPORTED_EXTENSIONS
            }
            val allMediaRegistered = mediaCreatedFiles.all { file ->
                scanResults[file.absolutePath] != null
            }

            if (!movedByRename) {
                if (!allMediaRegistered) {
                    // MediaStore 등록 실패 시 원본을 절대 삭제하지 않고 산출물 롤백
                    destDir.deleteRecursively()
                    results.add(ItemOperationResult(path, ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, errorMessage = "새 파일 MediaStore 등록에 실패하여 원본을 안전하게 보존하고 롤백했습니다."))
                    continue
                }

                // 100% 등록 확인 후에만 구 레코드 정리 및 원본 삭제
                for (snap in snapshots) {
                    deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
                }
                val srcDeleted = srcDir.deleteRecursively()
                if (!srcDeleted && srcDir.exists()) {
                    results.add(ItemOperationResult(path, ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, targetPath = destDir.absolutePath, errorMessage = "Folder copied and registered, but source folder could not be completely deleted"))
                    continue
                }
            } else {
                // 동일 볼륨 rename인 경우 등록 실패 항목은 pending에 등록하고 성공 항목만 구 레코드 정리
                for ((filePath, uri) in scanResults) {
                    if (uri == null) {
                        addPendingScanPath(filePath)
                    }
                }
                for (snap in snapshots) {
                    val targetPath = File(destDir, snap.relativePath).absolutePath
                    if (scanResults[targetPath] != null) {
                        deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
                    }
                }
            }

            results.add(ItemOperationResult(path, ItemOpStatus.SUCCESS, targetPath = destDir.absolutePath))
        }

        BatchOperationResult(results)
    }

    /**
     * 선택한 폴더들을 대상 디렉토리로 복사합니다.
     */
    suspend fun copyFolders(folderPaths: List<String>, targetDir: File): Int = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()
        var successCount = 0
        val pathsToScan = mutableListOf<String>()

        for (path in folderPaths) {
            val srcDir = File(path)
            if (!srcDir.exists() || !srcDir.isDirectory) continue
            if (targetDir.absolutePath == srcDir.absolutePath || targetDir.absolutePath.startsWith(srcDir.absolutePath + File.separator)) {
                continue
            }

            var destDir = File(targetDir, srcDir.name)
            if (destDir.exists()) {
                var counter = 1
                while (destDir.exists()) {
                    destDir = File(targetDir, "${srcDir.name}_$counter")
                    counter++
                }
            }

            val copied = try {
                srcDir.copyRecursively(destDir, overwrite = true)
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }

            if (copied) {
                successCount++
                destDir.walkTopDown().forEach { file ->
                    pathsToScan.add(file.absolutePath)
                }
            }
        }

        if (pathsToScan.isNotEmpty()) {
            scanFilesAwait(pathsToScan)
        }
        successCount
    }

    fun getHiddenFolders(): Set<String> {
        val p = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        return p?.getStringSet(KEY_HIDDEN, emptySet()) ?: emptySet()
    }

    fun saveHiddenFolders(paths: Set<String>) {
        val p = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        p?.edit()?.putStringSet(KEY_HIDDEN, paths)?.apply()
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
    suspend fun renameFolder(folderPath: String, newName: String): Result<String> = withContext(Dispatchers.IO) {
        val trimmedNewName = newName.trim()
        if (trimmedNewName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("폴더 이름을 입력해주세요."))
        }
        val invalidChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
        if (trimmedNewName.any { it in invalidChars }) {
            return@withContext Result.failure(IllegalArgumentException("폴더 이름에 특수문자(/, \\, :, *, ?, \", <, >, |)를 사용할 수 없습니다."))
        }

        val srcDir = File(folderPath)
        if (!srcDir.exists() || !srcDir.isDirectory) {
            return@withContext Result.failure(IllegalArgumentException("존재하지 않는 폴더입니다."))
        }

        val root = getStorageRoot()
        if (srcDir.absolutePath == root.absolutePath) {
            return@withContext Result.failure(IllegalArgumentException("최상위 저장소 루트의 이름은 변경할 수 없습니다."))
        }

        val parent = srcDir.parentFile ?: return@withContext Result.failure(IllegalArgumentException("상위 폴더를 찾을 수 없습니다."))
        val destDir = File(parent, trimmedNewName)
        if (destDir.exists()) {
            return@withContext Result.failure(IllegalArgumentException("이미 같은 이름의 폴더가 존재합니다."))
        }

        val snapshots = srcDir.walkTopDown()
            .filter { it.isFile }
            .map { FileSnapshot(it.toRelativeString(srcDir), it, it.length()) }
            .toList()

        val renamed = try {
            folderRenameOverride?.invoke(srcDir, destDir) ?: (srcDir.renameTo(destDir) && destDir.exists() && !srcDir.exists())
        } catch (_: Exception) {
            false
        }

        val createdFiles = mutableListOf<File>()

        if (renamed) {
            destDir.walkTopDown().filter { it.isFile }.forEach { createdFiles.add(it) }
            val scanResults = scanFilesAwait(createdFiles.map { it.absolutePath })
            for ((filePath, uri) in scanResults) {
                if (uri == null) {
                    addPendingScanPath(filePath)
                }
            }
            for (snap in snapshots) {
                val targetPath = File(destDir, snap.relativePath).absolutePath
                if (scanResults[targetPath] != null) {
                    deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
                }
            }
        } else {
            if (!destDir.exists()) destDir.mkdirs()
            var copyFailed = false

            for (snap in snapshots) {
                val targetFile = File(destDir, snap.relativePath)
                targetFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

                val partialFile = File(targetFile.parentFile, ".${targetFile.name}.${UUID.randomUUID()}.partial")
                var bytesWritten = 0L
                val writeOk = try {
                    snap.sourceFile.inputStream().buffered().use { input ->
                        FileOutputStream(partialFile).buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                output.write(buffer, 0, read)
                                bytesWritten += read
                            }
                            output.flush()
                        }
                    }
                    true
                } catch (_: Exception) {
                    partialFile.delete()
                    false
                }

                if (!writeOk || bytesWritten != snap.size || partialFile.length() != snap.size) {
                    partialFile.delete()
                    copyFailed = true
                    break
                }

                if (!partialFile.renameTo(targetFile)) {
                    partialFile.delete()
                    copyFailed = true
                    break
                }

                createdFiles.add(targetFile)
            }

            if (copyFailed) {
                destDir.deleteRecursively()
                return@withContext Result.failure(IllegalStateException("폴더 복사 중 오류가 발생하여 작업을 취소하고 원본을 보존했습니다."))
            }

            val allVerified = snapshots.all { snap ->
                val tf = File(destDir, snap.relativePath)
                tf.exists() && tf.length() == snap.size
            }

            if (!allVerified) {
                destDir.deleteRecursively()
                return@withContext Result.failure(IllegalStateException("복사된 파일 검증에 실패하여 작업을 취소하고 원본을 보존했습니다."))
            }

            val scanResults = scanFilesAwait(createdFiles.map { it.absolutePath })
            val mediaCreatedFiles = createdFiles.filter {
                it.extension.lowercase() in com.np.gallery.model.MediaConstants.ALL_SUPPORTED_EXTENSIONS
            }
            val allMediaRegistered = mediaCreatedFiles.all { file ->
                scanResults[file.absolutePath] != null
            }

            if (!allMediaRegistered) {
                // MediaStore 등록 실패 시 새 위치 산출물 롤백 및 원본 100% 보존
                destDir.deleteRecursively()
                return@withContext Result.failure(IllegalStateException("새 파일 MediaStore 등록에 실패하여 원본을 안전하게 보존하고 작업을 취소했습니다."))
            }

            srcDir.deleteRecursively()
            if (srcDir.exists()) {
                return@withContext Result.failure(IllegalStateException("새 위치로 복사 및 등록되었으나 원본 폴더 삭제에 실패했습니다."))
            }

            for (snap in snapshots) {
                deleteOldMediaStoreRecords(snap.sourceFile.absolutePath)
            }
        }

        val oldNorm = srcDir.absolutePath.trimEnd('/').replace('\\', '/')
        val newNorm = destDir.absolutePath.trimEnd('/').replace('\\', '/')

        val coverPrefs = try { appContext.getSharedPreferences(PREFS_CUSTOM_COVERS, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        if (coverPrefs != null && coverPrefs.contains(oldNorm)) {
            val coverUri = coverPrefs.getString(oldNorm, null)
            coverPrefs.edit().remove(oldNorm).putString(newNorm, coverUri).apply()
        }

        val hiddenPrefs = try { appContext.getSharedPreferences(PREFS_HIDDEN, Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val hiddenSet = hiddenPrefs?.getStringSet(KEY_HIDDEN, emptySet())?.toMutableSet()
        if (hiddenPrefs != null && hiddenSet != null && hiddenSet.remove(oldNorm)) {
            hiddenSet.add(newNorm)
            hiddenPrefs.edit().putStringSet(KEY_HIDDEN, hiddenSet).apply()
        }

        Result.success(destDir.absolutePath)
    }

    companion object {
        private const val PREFS_HIDDEN = "np_gallery_hidden_folders"
        private const val KEY_HIDDEN = "hidden_paths"
        private const val PREFS_CUSTOM_COVERS = "np_gallery_folder_covers"
        private const val PREFS_PENDING_SCANS = "np_gallery_pending_scans"
        private const val KEY_PENDING_SCAN_PATHS = "pending_scan_paths"
    }
}

