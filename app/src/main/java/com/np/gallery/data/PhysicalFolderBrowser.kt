package com.np.gallery.data

import android.net.Uri
import com.np.gallery.model.FolderNode
import com.np.gallery.model.MediaConstants
import com.np.gallery.model.MediaItem
import java.io.File

// =============================================================================================
// 파일관리자+ 스타일 실제 파일시스템 기반 폴더 트리 엔진 (MediaRepository가 위임)
// =============================================================================================
internal class PhysicalFolderBrowser(
    private val storageRoot: () -> File,
    private val isFolderHidden: (String) -> Boolean,
    private val customFolderCover: (String) -> String?,
    private val createdFolders: () -> Set<String> = { emptySet() }
) {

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
        val rootPath = storageRoot().absolutePath
        val mediaByDir = HashMap<String, MutableList<MediaItem>>(128)
        val dirsWithMedia = HashSet<String>(256)
        for (item in items) {
            val fp = item.fullPath
            val slash = fp.lastIndexOf(File.separatorChar)
            if (slash <= 0) continue
            val dirPath = fp.substring(0, slash)
            mediaByDir.getOrPut(dirPath) { mutableListOf() }.add(item)

            var p = dirPath
            while (p.length >= rootPath.length && p.startsWith(rootPath)) {
                if (!dirsWithMedia.add(p)) break // 이미 등록된 조상이면 그 위도 등록돼 있음
                val nextSlash = p.lastIndexOf(File.separatorChar)
                if (nextSlash <= 0) break
                p = p.substring(0, nextSlash)
            }
        }
        val index = FolderIndex(mediaByDir, dirsWithMedia)
        folderIndexCache = items to index
        return index
    }

    // 확장자를 먼저 보고, 미디어 확장자일 때만 stat(isFile) — FUSE에서 파일마다 stat하는 비용을 피함
    private fun hasMediaShallow(dir: File): Boolean {
        val names = dir.list() ?: return false
        for (name in names) {
            val ext = name.substringAfterLast('.', "").lowercase()
            if ((ext in MediaConstants.SUPPORTED_IMAGE_EXTENSIONS || ext in MediaConstants.SUPPORTED_VIDEO_EXTENSIONS) &&
                File(dir, name).isFile
            ) return true
        }
        return false
    }

    /**
     * 특정 부모 디렉토리의 하위 폴더 중 사진/동영상이 실제로 존재하는 폴더만 조회합니다.
     * 비어있는 폴더(Alarms, Documents 등)는 제외하여 사용자에게 의미 있는 폴더만 보여줍니다.
     */
    fun getPhysicalSubFolders(
        parentDir: File,
        showHidden: Boolean,
        items: List<MediaItem>
    ): List<FolderNode> {
        val root = storageRoot()
        val rootPath = root.absolutePath
        if (!showHidden && isFolderHidden(parentDir.absolutePath)) return emptyList()
        val files = parentDir.listFiles() ?: return emptyList()

        val supportedImg = MediaConstants.SUPPORTED_IMAGE_EXTENSIONS
        val supportedVid = MediaConstants.SUPPORTED_VIDEO_EXTENSIONS

        // 1. 디렉토리 인덱스는 같은 items 목록이면 재사용 (호출마다 전체 목록을 다시 훑지 않음)
        val index = folderIndexFor(items)
        val mediaByDir = index.mediaByDir
        val dirsWithMedia = index.dirsWithMedia

        // 2. 디렉토리 필터링: 미디어가 내부에 존재하거나 직접 사진/동영상을 포함하는 폴더(+앱에서 만든 빈 폴더)만 유지
        val created = createdFolders()
        val subDirs = files.filter { file ->
            !file.name.equals("Android", ignoreCase = true) &&
                !file.name.equals(".np_gallery_trash", ignoreCase = true) &&
                file.isDirectory &&
                (showHidden || !isFolderHidden(file.absolutePath)) &&
                (file.absolutePath in dirsWithMedia || file.absolutePath in created || hasMediaShallow(file))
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
                    (f.absolutePath in dirsWithMedia || f.absolutePath in created || hasMediaShallow(f))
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
            // effectiveMediaCount와 같은 집합에서 동영상만 센다 (사진 = 나머지)
            val effectiveVideoCount = if (visibleMediaInDir.isNotEmpty()) {
                visibleMediaInDir.count { it.isVideo }
            } else {
                childFiles?.sumOf { child -> mediaByDir[child.absolutePath]?.count { it.isVideo } ?: 0 } ?: 0
            }

            // 커버 썸네일:
            // 1순위: subDir 직접 미디어 중 최신
            // 2순위: 직하위 폴더 미디어 중 최신
            // 3순위: 미디어스토어 미인덱싱 폴더인 경우 1단계 얕은 디스크 파일 스캔
            val customCover = customFolderCover(subDir.absolutePath) ?: customFolderCover(relPath)
            val finalCoverUri = customCover?.let { Uri.parse(it) } ?: (visibleMediaInDir.maxByOrNull { it.dateTaken }?.uri
                ?: childCover
                ?: if (effectiveMediaCount == 0 && subDir.absolutePath !in dirsWithMedia) {
                    subDir.listFiles { f ->
                        val ext = f.extension.lowercase()
                        (ext in supportedImg || ext in supportedVid) &&
                            (isSubDirHidden || !f.name.startsWith(".")) && f.isFile
                    }?.maxByOrNull { it.lastModified() }?.let { Uri.fromFile(it) }
                } else null)

            FolderNode(
                path = relPath,
                name = subDir.name,
                parentPath = parentRelative.ifEmpty { null },
                absolutePath = subDir.absolutePath,
                coverUri = finalCoverUri,
                mediaCount = effectiveMediaCount,
                depth = depth,
                hasSubFolders = hasChildDirs,
                subFolderCount = childCount,
                subFolders = emptyList(),
                photoCount = effectiveMediaCount - effectiveVideoCount,
                videoCount = effectiveVideoCount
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
    ): List<FolderNode> {
        val root = storageRoot()
        val result = mutableListOf<FolderNode>()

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
        if (isDirHidden && !showHidden) return emptyList()

        val files = dir.listFiles() ?: return emptyList()
        val supportedImg = MediaConstants.SUPPORTED_IMAGE_EXTENSIONS
        val supportedVid = MediaConstants.SUPPORTED_VIDEO_EXTENSIONS

        val mediaFiles = files.filter { file ->
            val ext = file.extension.lowercase()
            (ext in supportedImg || ext in supportedVid) &&
                (showHidden || !file.name.startsWith(".")) && file.isFile
        }

        if (mediaFiles.isEmpty()) return emptyList()

        val indexedByPath = (folderIndexFor(items).mediaByDir[targetPath] ?: emptyList()).associateBy { it.fullPath }

        return mediaFiles.map { file ->
            indexedByPath[file.absolutePath]?.let { indexed ->
                indexed.copy(isHidden = indexed.isHidden || isDirHidden || file.name.startsWith("."))
            } ?: run {
                val ext = file.extension.lowercase()
                val isVid = ext in supportedVid
                MediaItem(
                    id = com.np.gallery.model.syntheticMediaId(file.absolutePath),
                    uri = Uri.fromFile(file),
                    displayName = file.name,
                    dateTaken = file.lastModified(),
                    dateModified = file.lastModified() / 1000,
                    width = 0,
                    height = 0,
                    size = file.length(),
                    bucketName = dir.name,
                    mimeType = if (isVid) "video/$ext" else "image/$ext",
                    isVideo = isVid,
                    orientation = 0,
                    fullPath = file.absolutePath,
                    relativePath = dir.name,
                    isHidden = isDirHidden || file.name.startsWith(".")
                )
            }
        }.sortedByDescending { it.dateTaken }
    }
}

