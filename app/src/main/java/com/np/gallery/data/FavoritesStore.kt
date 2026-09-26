package com.np.gallery.data

import android.content.SharedPreferences
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 즐겨찾기 저장소: 파일 절대경로 Set을 [KEY_FAVORITE_PATHS]에 저장한다.
 *
 * 예전에는 MediaStore ID로 저장해서, 파일을 옮기면 새 ID가 발급돼 즐겨찾기가 사라졌다.
 * 경로로 저장하면 이동·이름변경 때 경로만 바꿔 주면 되고, 즉시 저장되므로 앱이 종료돼도 유지된다.
 */
class FavoritesStore(private val prefs: SharedPreferences) {

    private val _favorites = MutableStateFlow(load())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    fun isFavorite(path: String): Boolean = path.isNotBlank() && path in _favorites.value

    /** 경로가 비어 있으면 아무것도 하지 않는다. */
    fun toggle(path: String) {
        if (path.isBlank()) return
        mutate { cur -> if (path in cur) cur - path else cur + path }
    }

    /** 파일 이동 결과: 성공한 항목의 옛 경로를 새 경로로 바꾼다. */
    fun onItemsMoved(result: BatchOperationResult<MediaItem>) {
        val moves = movedPathMap(result)
        if (moves.isEmpty()) return
        mutate { cur -> rewriteMovedPaths(cur, moves) }
    }

    /** 폴더 단위 이동/이름변경: oldDir 아래 즐겨찾기 경로의 앞부분을 newDir로 바꾼다. */
    fun onFolderMoved(oldDir: String, newDir: String) {
        mutate { cur -> rewriteFolderPrefix(cur, oldDir, newDir) }
    }

    /** 예전 버전의 ID 기반 즐겨찾기를 첫 load() 결과로 경로 기반으로 옮긴다(1회). */
    fun migrateLegacyIds(items: List<MediaItem>) {
        val legacy = prefs.getStringSet(KEY_FAVORITES_LEGACY_IDS, null) ?: return
        val ids = legacy.mapNotNull { it.toLongOrNull() }.toSet()
        val paths = items.asSequence()
            .filter { it.fullPath.isNotBlank() }
            // MediaStore ID, 또는 MediaStore에 없는 파일에 예전에 쓰던 32비트 경로 해시 ID
            .filter { it.id in ids || it.fullPath.hashCode().toLong() in ids }
            .map { it.fullPath }
            .toSet()
        _favorites.update { cur -> (cur + paths).also { save(it) } }
        prefs.edit().remove(KEY_FAVORITES_LEGACY_IDS).apply()
    }

    // 바뀐 경우에만(새 Set 인스턴스) 저장한다
    private fun mutate(transform: (Set<String>) -> Set<String>) {
        _favorites.update { cur -> transform(cur).also { if (it !== cur) save(it) } }
    }

    private fun load(): Set<String> =
        prefs.getStringSet(KEY_FAVORITE_PATHS, emptySet())?.toSet() ?: emptySet()

    private fun save(favs: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITE_PATHS, favs).apply()
    }

    companion object {
        const val KEY_FAVORITE_PATHS = "favorite_paths"
        const val KEY_FAVORITES_LEGACY_IDS = "favorites" // 예전 ID 기반 (migrateLegacyIds에서 1회 변환 후 삭제)

        /** 이동 결과에서 성공한 항목의 (옛 경로 → 새 경로) 맵. */
        fun movedPathMap(result: BatchOperationResult<MediaItem>): Map<String, String> =
            result.results.mapNotNull { r ->
                val target = r.targetPath
                if (r.isSuccess && target != null && r.item.fullPath.isNotBlank()) r.item.fullPath to target else null
            }.toMap()

        /** [moves]에 있는 경로를 새 경로로 바꾼다. 해당 경로가 없으면 [paths] 자체를 그대로 돌려준다. */
        fun rewriteMovedPaths(paths: Set<String>, moves: Map<String, String>): Set<String> =
            if (paths.none { it in moves }) paths
            else paths.map { moves[it] ?: it }.toSet()

        /** oldDir 아래 경로의 앞부분을 newDir로 바꾼다. 해당 경로가 없으면 [paths] 자체를 그대로 돌려준다. */
        fun rewriteFolderPrefix(paths: Set<String>, oldDir: String, newDir: String): Set<String> {
            val oldPrefix = oldDir.trimEnd('/') + "/"
            val newPrefix = newDir.trimEnd('/') + "/"
            return if (paths.none { it.startsWith(oldPrefix) }) paths
            else paths.map { if (it.startsWith(oldPrefix)) newPrefix + it.removePrefix(oldPrefix) else it }.toSet()
        }
    }
}
