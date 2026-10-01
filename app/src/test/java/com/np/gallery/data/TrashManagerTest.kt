package com.np.gallery.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.net.Uri
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.MediaItem
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import java.io.File
import java.util.UUID

class TrashManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var testBaseDir: File
    private lateinit var fakeContext: FakeTestContext
    private lateinit var trashManager: TrashManager

    class FakeTestContext(private val baseDir: File) : ContextWrapper(null) {
        private val inMemPrefs = object : SharedPreferences {
            private val map = mutableMapOf<String, Any>()
            override fun getAll(): MutableMap<String, *> = map
            override fun getString(key: String?, defValue: String?): String? = (map[key] as? String) ?: defValue
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = null
            override fun getInt(key: String?, defValue: Int): Int = (map[key] as? Int) ?: defValue
            override fun getLong(key: String?, defValue: Long): Long = (map[key] as? Long) ?: defValue
            override fun getFloat(key: String?, defValue: Float): Float = (map[key] as? Float) ?: defValue
            override fun getBoolean(key: String?, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
            override fun contains(key: String?): Boolean = map.containsKey(key)
            override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
                override fun putString(key: String?, value: String?) = apply { value?.let { map[key!!] = it } }
                override fun putStringSet(key: String?, values: MutableSet<String>?) = this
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

        override fun getFilesDir(): File = baseDir
        override fun getExternalFilesDir(type: String?): File = File(baseDir, "external").apply { mkdirs() }
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = inMemPrefs
    }

    private fun createMockUri(uriString: String): Uri {
        val u = mock(Uri::class.java)
        `when`(u.toString()).thenReturn(uriString)
        val scheme = if (uriString.contains("://")) uriString.substringBefore("://") else null
        `when`(u.scheme).thenReturn(scheme)
        val path = if (uriString.startsWith("file://")) uriString.removePrefix("file://") else uriString
        `when`(u.path).thenReturn(path)
        return u
    }

    @Before
    fun setup() {
        testBaseDir = tempFolder.newFolder("gallery_test")
        fakeContext = FakeTestContext(testBaseDir)
        trashManager = TrashManager(fakeContext)
    }

    /**
     * 시나리오 6: 100개의 동명 basename을 휴지통으로 이동해도 경로 충돌 없이 모두 독립적으로 보관됨
     */
    @Test
    fun test100SameBasenameCollisionFree() = runBlocking {
        val srcDir = tempFolder.newFolder("sources")
        val items = mutableListOf<MediaItem>()

        for (i in 1..100) {
            val file = File(srcDir, "photo_${i}.jpg")
            file.writeText("content of file $i")
            items.add(
                MediaItem(
                    id = i.toLong(),
                    uri = createMockUri("file://${file.absolutePath}"),
                    displayName = "same_photo.jpg",
                    dateTaken = System.currentTimeMillis(),
                    width = 100,
                    height = 100,
                    size = file.length(),
                    bucketName = "sources",
                    mimeType = "image/jpeg",
                    isVideo = false,
                    orientation = 0,
                    fullPath = file.absolutePath,
                    relativePath = "sources"
                )
            )
        }

        val result = trashManager.moveToTrash(items)
        assertEquals(100, result.successCount)
        assertEquals(0, result.failureCount)

        // 휴지통 내부 파일명들이 모두 중복 없이 고유한지 검증
        val trashPaths = result.results.mapNotNull { it.trashPath }.toSet()
        assertEquals(100, trashPaths.size)

        val manifestItems = trashManager.getTrashItems()
        assertEquals(100, manifestItems.size)

        // 고유 UUID 검증
        val uuids = manifestItems.map { it.uuid }.toSet()
        assertEquals(100, uuids.size)
    }

    /**
     * 시나리오 8: manifest 파일이 손상되었을 때 백업 파일(.bak)에서 정상 복구됨
     * 손상 시 자동으로 빈 목록으로 덮어쓰지 않음
     */
    @Test
    fun testManifestCorruptedRecoverFromBackup() = runBlocking {
        val item = TrashItem(
            id = 1L,
            originalPath = "/sdcard/photo1.jpg",
            trashPath = "/sdcard/.np_gallery_trash/photo1.jpg",
            displayName = "photo1.jpg",
            mimeType = "image/jpeg",
            isVideo = false,
            dateDeleted = System.currentTimeMillis(),
            size = 1024L,
            uuid = UUID.randomUUID().toString()
        )

        // 정상 저장하여 메타데이터 파일 생성
        val saved = trashManager.saveManifestLocked(listOf(item))
        assertTrue(saved)
        assertTrue(trashManager.metadataFile.exists())

        // 두 번째 저장으로 백업 파일(.bak) 생성
        val item2 = item.copy(id = 2L, uuid = UUID.randomUUID().toString(), displayName = "photo2.jpg")
        val saved2 = trashManager.saveManifestLocked(listOf(item, item2))
        assertTrue(saved2)
        assertTrue(trashManager.backupFile.exists())

        // 메인 manifest를 손상시킴
        trashManager.metadataFile.writeText("{ corrupted broken json !!! ")

        // loadManifestLocked 호출 시 백업에서 정상 복구되어야 함
        val recoveredItems = trashManager.loadManifestLocked()
        assertEquals(1, recoveredItems.size)
        assertEquals(item.uuid, recoveredItems[0].uuid)
    }

    /**
     * 시나리오 8-2: 메인과 백업 모두 손상되었을 때 빈 목록으로 덮어쓰지 않고 ManifestCorruptedException 발생
     */
    @Test
    fun testManifestBothCorruptedThrowsException() = runBlocking {
        trashManager.metadataFile.writeText("{ broken main }")
        trashManager.backupFile.writeText("{ broken backup }")

        try {
            trashManager.loadManifestLocked()
            fail("Expected ManifestCorruptedException but none was thrown")
        } catch (e: ManifestCorruptedException) {
            // 성공: 예외를 던져 빈 목록으로 덮어쓰는 재앙 방지
            assertTrue(e.message?.contains("corrupted") == true)
        }
    }

    /**
     * 시나리오 10: P0-2 - resolveSourceFile 실패 시 openInputStream() == null이면
     * MediaStore/원본 URI 삭제(resolver.delete)를 절대로 호출하지 않고 FAILED_SOURCE_NOT_FOUND 반환
     */
    @Test
    fun testOpenInputStreamNullPreservesSourceAndReturnsFailedSourceNotFound() = runBlocking {
        val deletedUris = mutableListOf<Uri>()
        trashManager.openInputStreamOverride = { null }
        trashManager.resolverDeleteOverride = { uri ->
            deletedUris.add(uri)
            1
        }

        // scheme이 content인 가상 URI 설정
        val contentUri = createMockUri("content://media/external/images/media/9999")

        val mediaItem = MediaItem(
            id = 9999L,
            uri = contentUri,
            displayName = "ghost_image.jpg",
            dateTaken = System.currentTimeMillis(),
            width = 0,
            height = 0,
            size = 1024L,
            bucketName = "Camera",
            mimeType = "image/jpeg",
            isVideo = false,
            orientation = 0,
            fullPath = "", // 빈 경로 -> resolveSourceFile 실패 유도
            relativePath = ""
        )

        val result = trashManager.moveToTrash(listOf(mediaItem))

        assertEquals(0, result.successCount)
        assertEquals(1, result.failureCount)
        assertEquals(ItemOpStatus.FAILED_SOURCE_NOT_FOUND, result.results[0].status)

        // resolver.delete가 호출되지 않았음을 검증
        assertEquals(0, deletedUris.size)
    }

    /**
     * 시나리오 12: 복원 대상 위치에 이미 동명 파일이 존재할 때
     * 기존 파일을 덮어쓰지 않고 번호를 붙여 안전하게 복원
     */
    @Test
    fun testRestoreWithCollisionPreservesExisting() = runBlocking {
        val destDir = tempFolder.newFolder("restore_dest")
        val existingFile = File(destDir, "image.jpg")
        existingFile.writeText("existing original data")

        val trashFile = File(trashManager.trashDir, "trash_image.jpg")
        trashFile.writeText("new restored data")

        val trashItem = TrashItem(
            id = 10L,
            originalPath = existingFile.absolutePath,
            trashPath = trashFile.absolutePath,
            displayName = "image.jpg",
            mimeType = "image/jpeg",
            isVideo = false,
            dateDeleted = System.currentTimeMillis(),
            size = trashFile.length(),
            uuid = UUID.randomUUID().toString()
        )
        trashManager.saveManifestLocked(listOf(trashItem))

        val restoredCount = trashManager.restoreFromTrash(listOf(trashItem))
        assertEquals(1, restoredCount)

        // 기존 파일이 원본 데이터 그대로 보존되었는지 확인
        assertTrue(existingFile.exists())
        assertEquals("existing original data", existingFile.readText())

        // 새 파일이 충돌 번호(image_1.jpg)로 생성되었는지 확인
        val numberedFile = File(destDir, "image_1.jpg")
        assertTrue(numberedFile.exists())
        assertEquals("new restored data", numberedFile.readText())

        // 휴지통 원본 파일은 정상 정리되었는지 확인
        assertFalse(trashFile.exists())

        // manifest에서 복원된 항목이 정상 제거되었는지 확인
        val remainingManifest = trashManager.getTrashItems()
        assertEquals(0, remainingManifest.size)
    }

    /**
     * 시나리오 7: N개 중 1개 항목 실패 시 실패 파일 보존 및 결과 확인
     */
    @Test
    fun testPartialFailurePreservesFailedItem() = runBlocking {
        val srcDir = tempFolder.newFolder("partial_test")
        val file1 = File(srcDir, "good.jpg").apply { writeText("good content") }
        val file2 = File(srcDir, "missing.jpg") // 물리 파일 미생성 -> FAILED_SOURCE_NOT_FOUND 유도

        val item1 = MediaItem(
            id = 1L,
            uri = createMockUri("file://${file1.absolutePath}"),
            displayName = "good.jpg",
            dateTaken = System.currentTimeMillis(),
            width = 0, height = 0,
            size = file1.length(),
            bucketName = "partial_test",
            mimeType = "image/jpeg",
            isVideo = false,
            orientation = 0,
            fullPath = file1.absolutePath,
            relativePath = "partial_test"
        )
        val item2 = MediaItem(
            id = 2L,
            uri = createMockUri("file://${file2.absolutePath}"),
            displayName = "missing.jpg",
            dateTaken = System.currentTimeMillis(),
            width = 0, height = 0,
            size = 100L,
            bucketName = "partial_test",
            mimeType = "image/jpeg",
            isVideo = false,
            orientation = 0,
            fullPath = file2.absolutePath,
            relativePath = "partial_test"
        )

        val result = trashManager.moveToTrash(listOf(item1, item2))
        assertEquals(1, result.successCount)
        assertEquals(1, result.failureCount)
        assertFalse(result.isAllSuccess)

        // good.jpg는 성공
        assertTrue(result.results[0].isSuccess)
        // missing.jpg는 실패
        assertFalse(result.results[1].isSuccess)
        assertEquals(
            "Status failure: ${result.results[1].errorMessage}",
            ItemOpStatus.FAILED_SOURCE_NOT_FOUND,
            result.results[1].status
        )

        // manifest에는 성공한 항목만 1개 저장됨
        val manifest = trashManager.getTrashItems()
        assertEquals(1, manifest.size)
        assertEquals(1L, manifest[0].id)
    }

    /**
     * 영구 삭제(deletePermanently) 테스트: 실제 물리 파일 삭제 성공 시에만 manifest에서 제거
     */
    @Test
    fun testDeletePermanentlyOnlyRemovesOnPhysicalDelete() = runBlocking {
        val trashFile = File(trashManager.trashDir, "to_delete.jpg").apply { writeText("to delete") }
        val trashItem = TrashItem(
            id = 50L,
            originalPath = "/dummy/to_delete.jpg",
            trashPath = trashFile.absolutePath,
            displayName = "to_delete.jpg",
            mimeType = "image/jpeg",
            isVideo = false,
            dateDeleted = System.currentTimeMillis(),
            size = trashFile.length(),
            uuid = UUID.randomUUID().toString()
        )
        trashManager.saveManifestLocked(listOf(trashItem))

        val deletedCount = trashManager.deletePermanently(listOf(trashItem))
        assertEquals(1, deletedCount)
        assertFalse(trashFile.exists())

        val remaining = trashManager.getTrashItems()
        assertEquals(0, remaining.size)
    }
    @Test
    fun preparedJournalRecoversCrashAfterRenameBeforeManifest() = runBlocking {
        val original = File(testBaseDir, "original.jpg").apply { writeText("fixture payload") }
        val target = File(trashManager.trashDir, "unique-crash.jpg")
        val entry = TrashItem(77, original.absolutePath, target.absolutePath, "original.jpg", "image/jpeg",
            false, System.currentTimeMillis(), original.length(), uuid = "crash-fixture")
        trashManager.writeMoveJournal(entry, "prepared")
        assertTrue(original.renameTo(target)) // Simulated process death immediately after this line.
        val fresh = TrashManager(fakeContext)
        val recovered = fresh.loadManifestLocked()
        assertEquals(listOf(entry.uuid), recovered.map { it.uuid })
        assertEquals("fixture payload", target.readText())
        assertFalse(fresh.moveJournal(entry.uuid).exists())
        assertEquals(1, fresh.loadManifestLocked().size) // Repeated recovery is idempotent.
    }

    @Test
    fun readyJournalPreservesOriginalAndAdoptsCompleteDuplicate() {
        val original = File(testBaseDir, "preserve.jpg").apply { writeText("original") }
        val target = File(trashManager.trashDir, "unique-copy.jpg").apply { writeText("original") }
        val entry = TrashItem(78, original.absolutePath, target.absolutePath, "preserve.jpg", "image/jpeg",
            false, 1L, target.length(), uuid = "copy-fixture")
        trashManager.writeMoveJournal(entry, "ready")
        val recovered = trashManager.loadManifestLocked()
        assertTrue(original.exists())
        assertEquals("original", original.readText())
        assertEquals(1, recovered.size)
        assertTrue(recovered.single().dateDeleted > entry.dateDeleted)
    }

    @Test
    fun preparedJournalDoesNotAdoptIncompleteCopyOrTouchSource() {
        val original = File(testBaseDir, "source.jpg").apply { writeText("complete original") }
        val target = File(trashManager.trashDir, "partial.jpg").apply { writeText("part") }
        val entry = TrashItem(79, original.absolutePath, target.absolutePath, "source.jpg", "image/jpeg",
            false, System.currentTimeMillis(), original.length(), uuid = "partial-fixture")
        trashManager.writeMoveJournal(entry, "prepared")
        assertTrue(trashManager.loadManifestLocked().isEmpty())
        assertEquals("complete original", original.readText())
        assertEquals("part", target.readText())
        assertTrue(trashManager.moveJournal(entry.uuid).exists())
    }

    @Test
    fun corruptedManifestDoesNotReturnFalseEmptyTrash() = runBlocking {
        trashManager.metadataFile.writeText("broken")
        trashManager.backupFile.writeText("broken too")
        try { trashManager.getTrashItems(); fail("must surface corruption") } catch (_: ManifestCorruptedException) { }
        assertEquals("broken", trashManager.metadataFile.readText())
    }

    @Test
    fun twoManagersSerializeMovesIntoTheSharedManifest() = runBlocking {
        val secondManager = TrashManager(fakeContext)
        val firstEntered = java.util.concurrent.CountDownLatch(1)
        val releaseFirst = java.util.concurrent.CountDownLatch(1)
        val secondEntered = java.util.concurrent.atomic.AtomicBoolean(false)
        val bytes = "shared-manifest fixture".toByteArray()
        trashManager.openInputStreamOverride = {
            firstEntered.countDown()
            check(releaseFirst.await(5, java.util.concurrent.TimeUnit.SECONDS))
            bytes.inputStream()
        }
        trashManager.resolverDeleteOverride = { 1 }
        secondManager.openInputStreamOverride = { secondEntered.set(true); bytes.inputStream() }
        secondManager.resolverDeleteOverride = { 1 }
        fun input(id: Long) = MediaItem(id, createMockUri("content://fixture/$id"), "$id.jpg", 0L,
            0, 0, bytes.size.toLong(), "fixture", "image/jpeg", false)
        val first = async(Dispatchers.IO) { trashManager.moveToTrash(listOf(input(901))) }
        check(firstEntered.await(5, java.util.concurrent.TimeUnit.SECONDS))
        val second = async(Dispatchers.IO) { secondManager.moveToTrash(listOf(input(902))) }
        try {
            delay(100)
            assertFalse("Second manager must not enter the shared transaction", secondEntered.get())
        } finally { releaseFirst.countDown() }
        assertEquals(1, first.await().successCount)
        assertEquals(1, second.await().successCount)
        assertEquals(setOf(901L, 902L), trashManager.loadManifestLocked().map { it.id }.toSet())
    }

}

