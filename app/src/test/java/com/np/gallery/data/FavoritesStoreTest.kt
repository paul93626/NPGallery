package com.np.gallery.data

import android.content.SharedPreferences
import android.net.Uri
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.ItemOperationResult
import com.np.gallery.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class FavoritesStoreTest {

    /** putStringSet/getStringSet까지 실제로 저장하는 최소 SharedPreferences. */
    private class FakePrefs : SharedPreferences {
        val map = mutableMapOf<String, Any>()
        var stringSetWrites = 0
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = (map[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (map[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (map[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (map[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (map[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String?, value: String?) = apply { value?.let { map[key!!] = it } }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                stringSetWrites++
                values?.let { map[key!!] = it.toSet() }
            }
            override fun putInt(key: String?, value: Int) = apply { map[key!!] = value }
            override fun putLong(key: String?, value: Long) = apply { map[key!!] = value }
            override fun putFloat(key: String?, value: Float) = apply { map[key!!] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { map[key!!] = value }
            override fun remove(key: String?) = apply { map.remove(key) }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    private fun item(id: Long, path: String) = MediaItem(
        id = id,
        uri = mock(Uri::class.java),
        displayName = path.substringAfterLast('/'),
        dateTaken = 0L,
        width = 0,
        height = 0,
        size = 0L,
        bucketName = "b",
        mimeType = "image/jpeg",
        isVideo = false,
        fullPath = path
    )

    // --- 파일 이동 맵 ---

    @Test
    fun rewriteMovedPaths_replacesOnlyMovedEntries() {
        val favs = setOf("/s/A/1.jpg", "/s/A/2.jpg", "/s/B/3.jpg")
        val moves = mapOf("/s/A/1.jpg" to "/s/C/1.jpg", "/s/X/9.jpg" to "/s/C/9.jpg")

        val out = FavoritesStore.rewriteMovedPaths(favs, moves)

        assertEquals(setOf("/s/C/1.jpg", "/s/A/2.jpg", "/s/B/3.jpg"), out)
    }

    @Test
    fun rewriteMovedPaths_noMatch_returnsSameInstance() {
        val favs = setOf("/s/A/1.jpg")
        val out = FavoritesStore.rewriteMovedPaths(favs, mapOf("/s/Z/1.jpg" to "/s/C/1.jpg"))
        assertSame(favs, out)
    }

    @Test
    fun movedPathMap_keepsOnlySuccessfulMovesWithTargetAndPath() {
        val ok = item(1, "/s/A/1.jpg")
        val failed = item(2, "/s/A/2.jpg")
        val noTarget = item(3, "/s/A/3.jpg")
        val noPath = item(4, "")
        val result = BatchOperationResult(
            listOf(
                ItemOperationResult(ok, ItemOpStatus.SUCCESS, targetPath = "/s/C/1.jpg"),
                ItemOperationResult(failed, ItemOpStatus.FAILED_TARGET_WRITE, targetPath = "/s/C/2.jpg"),
                ItemOperationResult(noTarget, ItemOpStatus.SUCCESS, targetPath = null),
                ItemOperationResult(noPath, ItemOpStatus.SUCCESS, targetPath = "/s/C/4.jpg")
            )
        )

        assertEquals(mapOf("/s/A/1.jpg" to "/s/C/1.jpg"), FavoritesStore.movedPathMap(result))
    }

    // --- 폴더 경로 앞부분 변경 ---

    @Test
    fun rewriteFolderPrefix_renamesChildrenAndNestedChildren() {
        val favs = setOf("/s/Old/1.jpg", "/s/Old/sub/2.jpg", "/s/Other/3.jpg")

        val out = FavoritesStore.rewriteFolderPrefix(favs, "/s/Old", "/s/New")

        assertEquals(setOf("/s/New/1.jpg", "/s/New/sub/2.jpg", "/s/Other/3.jpg"), out)
    }

    @Test
    fun rewriteFolderPrefix_doesNotTouchSiblingWithSamePrefix() {
        // "/s/Old" 이름 변경이 "/s/Older/..."까지 바꾸면 안 된다
        val favs = setOf("/s/Older/1.jpg", "/s/Old/2.jpg")

        val out = FavoritesStore.rewriteFolderPrefix(favs, "/s/Old", "/s/New")

        assertEquals(setOf("/s/Older/1.jpg", "/s/New/2.jpg"), out)
    }

    @Test
    fun rewriteFolderPrefix_trailingSlashesAreNormalized() {
        val favs = setOf("/s/Old/1.jpg")
        val out = FavoritesStore.rewriteFolderPrefix(favs, "/s/Old/", "/s/New/")
        assertEquals(setOf("/s/New/1.jpg"), out)
    }

    @Test
    fun rewriteFolderPrefix_noMatch_returnsSameInstance() {
        val favs = setOf("/s/A/1.jpg")
        assertSame(favs, FavoritesStore.rewriteFolderPrefix(favs, "/s/B", "/s/C"))
    }

    // --- 저장소 동작 ---

    @Test
    fun toggle_persistsUnderFavoritePathsKey_andIgnoresBlankPath() {
        val prefs = FakePrefs()
        val store = FavoritesStore(prefs)

        store.toggle("/s/A/1.jpg")
        assertTrue(store.isFavorite("/s/A/1.jpg"))
        assertEquals(setOf("/s/A/1.jpg"), prefs.map[FavoritesStore.KEY_FAVORITE_PATHS])

        store.toggle("  ")
        assertFalse(store.isFavorite("  "))
        assertEquals(setOf("/s/A/1.jpg"), store.favorites.value)

        store.toggle("/s/A/1.jpg")
        assertFalse(store.isFavorite("/s/A/1.jpg"))
        assertEquals(emptySet<String>(), prefs.map[FavoritesStore.KEY_FAVORITE_PATHS])

        // 새 인스턴스가 저장된 값을 다시 읽는다
        store.toggle("/s/B/2.jpg")
        assertEquals(setOf("/s/B/2.jpg"), FavoritesStore(prefs).favorites.value)
    }

    @Test
    fun onFolderMoved_withoutMatch_doesNotWritePrefs() {
        val prefs = FakePrefs()
        val store = FavoritesStore(prefs)
        store.toggle("/s/A/1.jpg")
        val writes = prefs.stringSetWrites

        store.onFolderMoved("/s/B", "/s/C")
        assertEquals(writes, prefs.stringSetWrites)

        store.onFolderMoved("/s/A", "/s/C")
        assertEquals(writes + 1, prefs.stringSetWrites)
        assertEquals(setOf("/s/C/1.jpg"), store.favorites.value)
    }

    @Test
    fun onItemsMoved_rewritesMovedFavorite() {
        val prefs = FakePrefs()
        val store = FavoritesStore(prefs)
        store.toggle("/s/A/1.jpg")
        val result = BatchOperationResult(
            listOf(ItemOperationResult(item(1, "/s/A/1.jpg"), ItemOpStatus.SUCCESS, targetPath = "/s/C/1.jpg"))
        )

        store.onItemsMoved(result)

        assertEquals(setOf("/s/C/1.jpg"), store.favorites.value)
        assertEquals(setOf("/s/C/1.jpg"), prefs.map[FavoritesStore.KEY_FAVORITE_PATHS])
    }

    @Test
    fun migrateLegacyIds_convertsIdsAndOldHashIds_thenRemovesLegacyKey() {
        val prefs = FakePrefs()
        val byMediaStoreId = item(10, "/s/A/1.jpg")
        val byOldHash = item(99, "/s/A/2.jpg")
        val notFavorite = item(11, "/s/A/3.jpg")
        prefs.map[FavoritesStore.KEY_FAVORITES_LEGACY_IDS] =
            setOf("10", byOldHash.fullPath.hashCode().toLong().toString(), "not-a-number")
        val store = FavoritesStore(prefs)

        store.migrateLegacyIds(listOf(byMediaStoreId, byOldHash, notFavorite))

        assertEquals(setOf("/s/A/1.jpg", "/s/A/2.jpg"), store.favorites.value)
        assertEquals(setOf("/s/A/1.jpg", "/s/A/2.jpg"), prefs.map[FavoritesStore.KEY_FAVORITE_PATHS])
        assertNull(prefs.map[FavoritesStore.KEY_FAVORITES_LEGACY_IDS])

        // 두 번째 호출은 아무것도 하지 않는다 (1회)
        val writes = prefs.stringSetWrites
        store.migrateLegacyIds(listOf(notFavorite))
        assertEquals(writes, prefs.stringSetWrites)
    }
}
