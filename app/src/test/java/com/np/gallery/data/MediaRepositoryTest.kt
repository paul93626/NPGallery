package com.np.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.MediaItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import java.io.File
import java.nio.file.Files

class MediaRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var sourceDir: File
    private lateinit var targetDir: File
    private lateinit var mockContext: Context
    private lateinit var mockResolver: ContentResolver
    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var repository: MediaRepository

    class FakeSharedPreferences : SharedPreferences {
        private val map = mutableMapOf<String, Any>()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = (map[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = (map[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (map[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (map[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (map[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String?, value: String?) = apply { value?.let { map[key!!] = it } }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { values?.let { map[key!!] = it } }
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

    private fun mockUri(scheme: String = "file", path: String = "/test"): Uri {
        val uri = mock(Uri::class.java)
        `when`(uri.scheme).thenReturn(scheme)
        `when`(uri.path).thenReturn(path)
        `when`(uri.toString()).thenReturn("$scheme://$path")
        return uri
    }

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("np_gallery_test").toFile()
        sourceDir = File(tempDir, "source").apply { mkdirs() }
        targetDir = File(tempDir, "target").apply { mkdirs() }

        mockContext = mock(Context::class.java)
        mockResolver = mock(ContentResolver::class.java)
        fakePrefs = FakeSharedPreferences()
        `when`(mockContext.applicationContext).thenReturn(mockContext)
        `when`(mockContext.contentResolver).thenReturn(mockResolver)
        `when`(mockContext.getSharedPreferences(any(), any())).thenReturn(fakePrefs)

        repository = MediaRepository(mockContext)
        // Default scanner returns mock URI for any path
        repository.mediaScanner = { paths ->
            paths.associateWith { mockUri("content", it) }
        }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun createMediaItem(file: File): MediaItem {
        return MediaItem(
            id = file.hashCode().toLong(),
            uri = mockUri("file", file.absolutePath),
            displayName = file.name,
            dateTaken = file.lastModified(),
            width = 100,
            height = 100,
            size = file.length(),
            bucketName = file.parentFile?.name ?: "test",
            mimeType = "image/jpeg",
            isVideo = false,
            duration = 0L,
            orientation = 0,
            relativePath = file.parentFile?.name ?: "",
            fullPath = file.absolutePath,
            isHidden = false
        )
    }

    // P1-5 Test 1: Single file normal move with verification, source deleted, target created, registered
    @Test
    fun moveMediaItems_normalMove_success() = runBlocking {
        val srcFile = File(sourceDir, "photo.jpg")
        srcFile.writeText("sample photo bytes for sha256 verification")
        val item = createMediaItem(srcFile)

        val result = repository.moveMediaItems(listOf(item), targetDir)

        assertEquals(1, result.results.size)
        val opResult = result.results.first()
        assertEquals(ItemOpStatus.SUCCESS, opResult.status)

        val destFile = File(targetDir, "photo.jpg")
        assertTrue("Destination file must exist", destFile.exists())
        assertEquals("sample photo bytes for sha256 verification", destFile.readText())
        assertFalse("Source file must be deleted", srcFile.exists())
    }

    // P1-5 Test 2: Moving to same location returns SKIPPED_SAME_LOCATION without deleting
    @Test
    fun moveMediaItems_sameLocation_skipped() = runBlocking {
        val srcFile = File(sourceDir, "same.jpg")
        srcFile.writeText("same location content")
        val item = createMediaItem(srcFile)

        val result = repository.moveMediaItems(listOf(item), sourceDir)

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.SKIPPED_SAME_LOCATION, result.results.first().status)
        assertTrue("Source file must remain untouched", srcFile.exists())
    }

    // P1-5 Test 3: Target write failure cleans up .partial and preserves source
    @Test
    fun moveMediaItems_targetWriteFailure_preservesSourceAndCleansPartial() = runBlocking {
        val srcFile = File(sourceDir, "fail_write.jpg")
        srcFile.writeText("important user data")
        val item = createMediaItem(srcFile)

        // Make an invalid target directory (e.g. a file blocking directory creation)
        val blockingFile = File(tempDir, "blocked_dir")
        blockingFile.createNewFile()

        val result = repository.moveMediaItems(listOf(item), File(blockingFile, "sub"))

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.FAILED_TARGET_WRITE, result.results.first().status)
        assertTrue("Source file must be preserved", srcFile.exists())

        // Ensure no .partial files left behind in tempDir
        val partialFiles = tempDir.walkTopDown().filter { it.name.endsWith(".partial") }.toList()
        assertTrue("No .partial files should remain", partialFiles.isEmpty())
    }

    // P1-5 Test 4: Collision resolution creates unique name and does not overwrite existing file
    @Test
    fun moveMediaItems_collisionResolution_createsUniqueName() = runBlocking {
        val existingTarget = File(targetDir, "photo.jpg")
        existingTarget.writeText("pre-existing file in target")

        val srcFile = File(sourceDir, "photo.jpg")
        srcFile.writeText("new file from source")
        val item = createMediaItem(srcFile)

        val result = repository.moveMediaItems(listOf(item), targetDir)

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.SUCCESS, result.results.first().status)

        // Existing file must be untouched
        assertEquals("pre-existing file in target", existingTarget.readText())

        // New file should be photo_1.jpg
        val newTarget = File(targetDir, "photo_1.jpg")
        assertTrue("Collision-resolved file must exist", newTarget.exists())
        assertEquals("new file from source", newTarget.readText())
        assertFalse("Source file must be deleted", srcFile.exists())
    }

    // P1-6 Test 5: Copy media items success
    @Test
    fun copyMediaItems_normalCopy_success() = runBlocking {
        val srcFile = File(sourceDir, "copy_me.jpg")
        srcFile.writeText("data to copy")
        val item = createMediaItem(srcFile)

        val result = repository.copyMediaItems(listOf(item), targetDir)

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.SUCCESS, result.results.first().status)

        val destFile = File(targetDir, "copy_me.jpg")
        assertTrue("Copied file must exist", destFile.exists())
        assertEquals("data to copy", destFile.readText())
        assertTrue("Original source file must remain intact", srcFile.exists())
    }

    // P1-6 Test 6: Copy media items with null/missing source fails explicitly
    @Test
    fun copyMediaItems_missingSource_failsExplicitly() = runBlocking {
        val nonExistent = File(sourceDir, "ghost.jpg")
        val item = createMediaItem(nonExistent)

        val result = repository.copyMediaItems(listOf(item), targetDir)

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.FAILED_SOURCE_NOT_FOUND, result.results.first().status)
        val destFile = File(targetDir, "ghost.jpg")
        assertFalse("No destination file should be created", destFile.exists())
    }

    // P1-7 Test 7: Move folders with snapshot verification
    @Test
    fun moveFolders_snapshotVerification_success() = runBlocking {
        val subFolder = File(sourceDir, "trip_photos").apply { mkdirs() }
        File(subFolder, "img1.jpg").writeText("image 1")
        File(subFolder, "img2.jpg").writeText("image 2")

        val result = repository.moveFolders(listOf(subFolder.absolutePath), targetDir)

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.SUCCESS, result.results.first().status)

        val movedFolder = File(targetDir, "trip_photos")
        assertTrue("Moved folder must exist", movedFolder.exists())
        assertTrue("File 1 must exist in moved folder", File(movedFolder, "img1.jpg").exists())
        assertTrue("File 2 must exist in moved folder", File(movedFolder, "img2.jpg").exists())
        assertFalse("Source folder must be removed after 100% verification", subFolder.exists())
    }

    // P1-7 Test 8: Move folder into same or child directory is skipped
    @Test
    fun moveFolders_sameOrChildDir_skipped() = runBlocking {
        val folder = File(sourceDir, "album").apply { mkdirs() }
        File(folder, "pic.jpg").writeText("pic")

        val result = repository.moveFolders(listOf(folder.absolutePath), sourceDir)

        assertEquals(1, result.results.size)
        assertEquals(ItemOpStatus.SKIPPED_SAME_LOCATION, result.results.first().status)
        assertTrue("Folder must remain untouched", folder.exists())
    }

    // P1-7 Test 9: Rename folder same-volume
    @Test
    fun renameFolder_sameVolume_success() = runBlocking {
        val folder = File(sourceDir, "old_name").apply { mkdirs() }
        File(folder, "photo.jpg").writeText("photo in folder")

        val renameResult = repository.renameFolder(folder.absolutePath, "new_name")

        assertTrue("Rename must succeed", renameResult.isSuccess)
        val renamedDir = File(sourceDir, "new_name")
        assertTrue("New directory must exist", renamedDir.exists())
        assertTrue("File in new directory must exist", File(renamedDir, "photo.jpg").exists())
        assertFalse("Old directory must not exist", folder.exists())
    }

    // P1-8 Test 10: Scanner timeout/failure queues for retry and preserves source file
    @Test
    fun moveMediaItems_scannerTimeout_queuesRetryAndPreservesSource() = runBlocking {
        val srcFile = File(sourceDir, "timeout_test.jpg")
        srcFile.writeText("precious memories")
        val item = createMediaItem(srcFile)

        // Simulate scanner timeout/failure (returns null URI)
        repository.mediaScanner = { _ -> emptyMap() }

        val result = repository.moveMediaItems(listOf(item), targetDir)

        assertEquals(1, result.results.size)
        val opResult = result.results.first()
        assertEquals(ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, opResult.status)

        val destFile = File(targetDir, "timeout_test.jpg")
        assertTrue("Destination file must be kept on disk", destFile.exists())
        assertTrue("Source file must NOT be deleted when MediaStore registration fails", srcFile.exists())

        // Must be queued in pending scans
        assertTrue("Path must be queued in pending scan paths", repository.getPendingScanPaths().contains(destFile.absolutePath))

        // When scanner comes back online and retry is triggered:
        repository.mediaScanner = { paths ->
            paths.associateWith { mockUri("content", it) }
        }
        val retried = repository.retryPendingScans()
        assertEquals(1, retried)
        assertFalse("Path must be cleared from pending scans after success", repository.getPendingScanPaths().contains(destFile.absolutePath))
    }

    // Scenario 3: Source delete failure preserves target, preserves source, returns COPIED_BUT_SOURCE_NOT_DELETED
    @Test
    fun moveMediaItems_sourceDeleteFailure_preservesTargetAndSource_returnsCopiedButSourceNotDeleted() = runBlocking {
        val srcFile = File(sourceDir, "keep_me.jpg")
        srcFile.writeText("critical user photo")
        val item = createMediaItem(srcFile)

        // Simulate source file deletion failure
        repository.fileDeleteOverride = { false }

        val result = repository.moveMediaItems(listOf(item), targetDir)

        assertEquals(1, result.results.size)
        val opResult = result.results.first()
        assertEquals(ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, opResult.status)

        val destFile = File(targetDir, "keep_me.jpg")
        assertTrue("Target destination file must be preserved", destFile.exists())
        assertEquals("critical user photo", destFile.readText())
        assertTrue("Source file must be preserved when deletion fails", srcFile.exists())
        assertEquals("critical user photo", srcFile.readText())
    }

    // 8대 과제 8: 점이 포함된 폴더명(예: Vacation.2024)이 파일로 오인되지 않는지 검증
    @Test
    fun isFolderHidden_folderWithDotInName_notTreatedAsFile() {
        val dotFolder = File(tempDir, "Vacation.2024").apply { mkdirs() }
        val isHidden = repository.isFolderHidden(dotFolder.absolutePath)
        assertFalse("Folder with dot in name should not be treated as a file or hidden", isHidden)
    }

    // 저장소 밖 경로는 상위 폴더(예: 사용자 홈의 '.config')를 보고 숨김으로 판정하지 않아야 함
    @Test
    fun isFolderHidden_doesNotWalkAboveStorageRoot() {
        val dotParent = File(tempDir, ".config").apply { mkdirs() }
        val child = File(dotParent, "photos").apply { mkdirs() }
        assertFalse(repository.isFolderHidden(child.absolutePath))
        // 폴더 자신이 숨김이면 여전히 숨김
        assertTrue(repository.isFolderHidden(dotParent.absolutePath))
    }

    private fun storageItem(id: Long, path: String) = MediaItem(
        id = id,
        uri = mockUri("content", "/external/images/media/$id"),
        displayName = path.substringAfterLast('/'),
        dateTaken = id,
        width = 1, height = 1, size = 1L,
        bucketName = path.substringBeforeLast('/').substringAfterLast('/'),
        mimeType = "image/jpeg",
        isVideo = false,
        fullPath = path
    )

    // 이름이 같은 다른 폴더(DCIM/Camera, Pictures/Camera)는 별도 앨범이어야 함
    @Test
    fun albumsOf_sameNameDifferentFolders_areSeparateAlbums() {
        val items = listOf(
            storageItem(1, "/storage/emulated/0/DCIM/Camera/a.jpg"),
            storageItem(2, "/storage/emulated/0/DCIM/Camera/b.jpg"),
            storageItem(3, "/storage/emulated/0/Pictures/Camera/c.jpg")
        )
        val albums = repository.albumsOf(items)
        assertEquals(2, albums.size)
        assertTrue(albums.all { it.name == "Camera" })
        assertEquals(setOf(2, 1), albums.map { it.count }.toSet())
        assertEquals(2, albums.map { it.key }.toSet().size)
    }

    // 8대 과제 4: 비미디어 파일은 pending scan 등록이 거부되는지 검증
    @Test
    fun addPendingScanPath_nonMediaFile_rejected() {
        val txtFile = File(tempDir, "notes.txt").apply { writeText("hello") }
        repository.addPendingScanPath(txtFile.absolutePath)
        assertFalse("Non-media file should not be added to pending scans", repository.getPendingScanPaths().contains(txtFile.absolutePath))

        val imgFile = File(tempDir, "photo.jpg").apply { writeText("image data") }
        repository.addPendingScanPath(imgFile.absolutePath)
        assertTrue("Supported image file should be added to pending scans", repository.getPendingScanPaths().contains(imgFile.absolutePath))
    }

    // 8대 과제 5: buildFolderTree 계층 구조 및 커버리지 정확성 검증
    @Test
    fun buildFolderTree_createsCorrectHierarchy() {
        val folder1 = File(tempDir, "Pictures/Sub1").apply { mkdirs() }
        val folder2 = File(tempDir, "Pictures/Sub2").apply { mkdirs() }
        val file1 = File(folder1, "pic1.jpg").apply { writeText("1") }
        val file2 = File(folder2, "pic2.jpg").apply { writeText("2") }

        val item1 = createMediaItem(file1).copy(relativePath = "Pictures/Sub1/")
        val item2 = createMediaItem(file2).copy(relativePath = "Pictures/Sub2/")

        val tree = repository.buildFolderTree(listOf(item1, item2))
        assertEquals(1, tree.size)
        val rootNode = tree.first()
        assertEquals("Pictures", rootNode.name)
        assertEquals(2, rootNode.subFolders.size)
    }

    // 8대 과제 6: moveFolders 시 MediaStore 등록 실패 시 원본 보존 및 롤백 검증
    @Test
    fun moveFolders_mediaStoreRegistrationFails_preservesSourceAndRollsBack() = runBlocking {
        val srcSubDir = File(sourceDir, "album1").apply { mkdirs() }
        val srcFile = File(srcSubDir, "photo1.jpg").apply { writeText("photo data") }

        // cross-volume 복사 검증 경로 시뮬레이션
        repository.folderRenameOverride = { _, _ -> false }
        // scanner returns null to simulate MediaStore registration failure
        repository.mediaScanner = { paths ->
            paths.associateWith { null }
        }

        val result = repository.moveFolders(listOf(srcSubDir.absolutePath), targetDir)

        val opResult = result.results.first()
        assertEquals(ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, opResult.status)

        // 원본 폴더와 파일이 100% 온전히 보존되어야 함
        assertTrue("Source directory must be preserved", srcSubDir.exists())
        assertTrue("Source file must be preserved", srcFile.exists())
        assertEquals("photo data", srcFile.readText())

        // 실패한 대상 폴더는 롤백(제거)되어야 함
        val destSubDir = File(targetDir, "album1")
        assertFalse("Destination directory should be rolled back", destSubDir.exists())
    }
}

