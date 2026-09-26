package com.np.gallery.data

import android.content.ContentResolver
import android.content.Context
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

/**
 * 실제 파일로 검증하는 취소(다음 항목 전에 멈춤, 처리된 항목 유지, 반쪽 파일/폴더 없음)와 되돌리기 실행.
 */
class FileOperationCancelUndoTest {

    private lateinit var tempDir: File
    private lateinit var sourceDir: File
    private lateinit var targetDir: File
    private lateinit var repository: MediaRepository

    private fun mockUri(scheme: String, path: String): Uri {
        val uri = mock(Uri::class.java)
        `when`(uri.scheme).thenReturn(scheme)
        `when`(uri.path).thenReturn(path)
        `when`(uri.toString()).thenReturn("$scheme://$path")
        return uri
    }

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("np_ops_test").toFile()
        sourceDir = File(tempDir, "source").apply { mkdirs() }
        targetDir = File(tempDir, "target").apply { mkdirs() }

        val context = mock(Context::class.java)
        val resolver = mock(ContentResolver::class.java)
        `when`(context.applicationContext).thenReturn(context)
        `when`(context.contentResolver).thenReturn(resolver)
        `when`(context.getSharedPreferences(any(), any())).thenReturn(MediaRepositoryTest.FakeSharedPreferences())
        repository = MediaRepository(context)
        repository.mediaScanner = { paths -> paths.associateWith { mockUri("content", it) } }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun mediaFile(dir: File, name: String, content: String = "bytes of $name"): MediaItem {
        val f = File(dir, name).apply { writeText(content) }
        return MediaItem(
            id = f.absolutePath.hashCode().toLong(),
            uri = mockUri("file", f.absolutePath),
            displayName = f.name,
            dateTaken = 0L, width = 1, height = 1, size = f.length(),
            bucketName = dir.name, mimeType = "image/jpeg", isVideo = false,
            relativePath = dir.name, fullPath = f.absolutePath
        )
    }

    private fun noPartials() = tempDir.walkTopDown().none { it.name.endsWith(".partial") }

    // --- 취소 ---

    @Test
    fun moveMediaItems_cancelDuringThirdFile_finishesItAndStartsNoMore() = runBlocking {
        val items = (0 until 6).map { mediaFile(sourceDir, "p$it.jpg") }
        val control = OperationControl(items.size)
        // 세 번째 파일의 MediaStore 등록 단계(전송 중간)에 취소
        repository.mediaScanner = { paths ->
            if (paths.any { it.endsWith("p2.jpg") }) control.cancel()
            paths.associateWith { mockUri("content", it) }
        }

        val result = repository.moveMediaItems(items, targetDir, control)

        assertEquals(3, result.results.size)
        assertTrue(result.isAllSuccess)
        for (i in 0..2) {
            assertTrue(File(targetDir, "p$i.jpg").exists())
            assertFalse("처리 중이던 파일도 원본 삭제까지 끝나야 함", File(sourceDir, "p$i.jpg").exists())
        }
        for (i in 3..5) {
            assertTrue("시작하지 않은 파일은 원래 자리에", File(sourceDir, "p$i.jpg").exists())
            assertFalse(File(targetDir, "p$i.jpg").exists())
        }
        assertTrue(noPartials())
        assertTrue(control.stoppedEarly)
        assertEquals(3, control.doneCount)
    }

    @Test
    fun copyMediaItems_cancelAfterTwo_keepsTwoCopies() = runBlocking {
        val items = (0 until 5).map { mediaFile(sourceDir, "c$it.jpg") }
        lateinit var control: OperationControl
        control = OperationControl(items.size) { done, _ -> if (done == 2) control.cancel() }

        val result = repository.copyMediaItems(items, targetDir, control)

        assertEquals(2, result.successCount)
        assertEquals(2, targetDir.listFiles()!!.size)
        assertEquals(5, sourceDir.listFiles()!!.size)
        assertTrue(noPartials())
    }

    @Test
    fun moveFolders_copyFallbackCancelled_rollsBackThatFolderAndKeepsSource() = runBlocking {
        val folder = File(sourceDir, "Album").apply { mkdirs() }
        (0 until 5).forEach { File(folder, "f$it.jpg").writeText("f$it") }
        repository.folderRenameOverride = { _, _ -> false } // 다른 볼륨처럼 복사 폴백을 강제
        lateinit var control: OperationControl
        control = OperationControl(5) { done, _ -> if (done == 2) control.cancel() }

        val result = repository.moveFolders(listOf(folder.absolutePath), targetDir, control)

        assertTrue("취소된 폴더는 시작하지 않은 것과 같다", result.results.isEmpty())
        assertFalse("반쪽 복사본은 롤백", File(targetDir, "Album").exists())
        assertEquals(5, folder.listFiles()!!.size)
        assertTrue(noPartials())
    }

    @Test
    fun moveFolders_cancelBetweenFolders_keepsFirstMoved() = runBlocking {
        val a = File(sourceDir, "A").apply { mkdirs(); File(this, "a.jpg").writeText("a") }
        val b = File(sourceDir, "B").apply { mkdirs(); File(this, "b.jpg").writeText("b") }
        lateinit var control: OperationControl
        control = OperationControl(2) { done, _ -> if (done >= 1) control.cancel() }

        val result = repository.moveFolders(listOf(a.absolutePath, b.absolutePath), targetDir, control)

        assertEquals(1, result.successCount)
        assertTrue(File(targetDir, "A/a.jpg").exists())
        assertTrue(File(sourceDir, "B/b.jpg").exists())
    }

    @Test
    fun copyFolders_cancelledMidFolder_leavesNoPartialCopy() = runBlocking {
        val folder = File(sourceDir, "Trip").apply { mkdirs() }
        (0 until 4).forEach { File(folder, "t$it.jpg").writeText("t$it") }
        lateinit var control: OperationControl
        control = OperationControl(4) { done, _ -> if (done == 1) control.cancel() }

        val result = repository.copyFoldersDetailed(listOf(folder.absolutePath), targetDir, control)

        assertEquals(0, result.successCount)
        assertFalse(File(targetDir, "Trip").exists())
        assertEquals(4, folder.listFiles()!!.size)
    }

    @Test
    fun copyFolders_withoutCancel_keepsOldCountAndRecordsCreatedFiles() = runBlocking {
        val folder = File(sourceDir, "Trip").apply { mkdirs() }
        File(folder, "sub").mkdirs()
        File(folder, "sub/x.jpg").writeText("x")
        File(folder, "note.txt").writeText("n")
        File(folder, "empty").mkdirs()

        assertEquals(1, repository.copyFolders(listOf(folder.absolutePath), targetDir))
        val detailed = repository.copyFoldersDetailed(listOf(folder.absolutePath), targetDir)

        val copy = detailed.copies.single()
        assertEquals(File(targetDir, "Trip_1").absolutePath, copy.destPath)
        assertEquals(2, copy.createdFiles.size)
        assertTrue(File(targetDir, "Trip_1/empty").isDirectory)
        assertEquals("x", File(targetDir, "Trip_1/sub/x.jpg").readText())
    }

    // --- 되돌리기 ---

    @Test
    fun undoMove_restoresOriginalNameEvenAfterCollisionRename_andFavoritesFollow() = runBlocking {
        File(targetDir, "photo.jpg").writeText("already there")
        val item = mediaFile(sourceDir, "photo.jpg", "mine")
        val moveResult = repository.moveMediaItems(listOf(item), targetDir)
        assertEquals(File(targetDir, "photo_1.jpg").absolutePath, moveResult.results.single().targetPath)

        val record = UndoRecords.forMove(moveResult, null)!!
        var favorites = FavoritesStore.rewriteMovedPaths(setOf(item.fullPath), FavoritesStore.movedPathMap(moveResult))
        assertEquals(setOf(File(targetDir, "photo_1.jpg").absolutePath), favorites)

        val plan = planMoveBack(record) { File(it).exists() }
        val back = repository.moveFilesBack(plan.files)
        favorites = FavoritesStore.rewriteMovedPaths(favorites, FavoritesStore.movedPathMap(back))

        assertTrue(back.isAllSuccess)
        assertEquals("mine", File(sourceDir, "photo.jpg").readText())
        assertFalse(File(targetDir, "photo_1.jpg").exists())
        assertEquals("already there", File(targetDir, "photo.jpg").readText())
        assertEquals(setOf(item.fullPath), favorites)
    }

    @Test
    fun undoMove_originalLocationOccupied_isSkippedNotOverwritten() = runBlocking {
        val item = mediaFile(sourceDir, "a.jpg", "moved")
        val record = UndoRecords.forMove(repository.moveMediaItems(listOf(item), targetDir), null)!!
        File(sourceDir, "a.jpg").writeText("new file in the old spot")

        val plan = planMoveBack(record) { File(it).exists() }

        assertTrue(plan.files.isEmpty())
        assertEquals(1, plan.skippedOccupied)
        assertEquals("new file in the old spot", File(sourceDir, "a.jpg").readText())
        assertTrue(File(targetDir, "a.jpg").exists())
    }

    @Test
    fun undoCopy_deletesExactlyTheCreatedCopies() = runBlocking {
        File(targetDir, "a.jpg").writeText("pre-existing")
        val items = listOf(mediaFile(sourceDir, "a.jpg"), mediaFile(sourceDir, "b.jpg"))
        val record = UndoRecords.forCopy(repository.copyMediaItems(items, targetDir), null)!!
        assertEquals(setOf("a_1.jpg", "b.jpg").map { File(targetDir, it).absolutePath }.toSet(), record.files.toSet())

        val deleted = repository.deleteCreatedCopies(record.files)

        assertEquals(2, deleted)
        assertEquals(listOf("a.jpg"), targetDir.listFiles()!!.map { it.name })
        assertEquals("pre-existing", File(targetDir, "a.jpg").readText())
        assertEquals(2, sourceDir.listFiles()!!.size)
    }

    @Test
    fun undoFolderCopy_keepsFilesAddedAfterTheCopy() = runBlocking {
        val folder = File(sourceDir, "D").apply { mkdirs(); File(this, "x.jpg").writeText("x") }
        val other = File(sourceDir, "E").apply { mkdirs(); File(this, "y.jpg").writeText("y") }
        val copies = repository.copyFoldersDetailed(listOf(folder.absolutePath, other.absolutePath), targetDir).copies
        File(targetDir, "E/added-later.jpg").writeText("user")

        val removed = repository.deleteCopiedFolders(copies)

        assertEquals(1, removed)
        assertFalse(File(targetDir, "D").exists())
        assertTrue(File(targetDir, "E/added-later.jpg").exists())
        assertFalse(File(targetDir, "E/y.jpg").exists())
        assertTrue(File(sourceDir, "D/x.jpg").exists())
    }

    @Test
    fun undoFolderMove_movesFolderBackToOriginalName() = runBlocking {
        File(targetDir, "Album").mkdirs() // 충돌 → Album_1 로 이동됨
        val folder = File(sourceDir, "Album").apply { mkdirs(); File(this, "a.jpg").writeText("a") }
        val moved = repository.moveFolders(listOf(folder.absolutePath), targetDir)
        val record = UndoRecords.forMove(null, moved)!!
        assertEquals(File(targetDir, "Album_1").absolutePath, record.folders.single().currentPath)

        val back = repository.moveFoldersBack(planMoveBack(record) { File(it).exists() }.folders)

        assertEquals(1, back.successCount)
        assertEquals(folder.absolutePath, back.results.single().targetPath)
        assertTrue(File(sourceDir, "Album/a.jpg").exists())
        assertFalse(File(targetDir, "Album_1").exists())
    }

    @Test
    fun undoFolderMove_occupiedOriginal_isSkipped() = runBlocking {
        val folder = File(sourceDir, "F").apply { mkdirs(); File(this, "a.jpg").writeText("a") }
        val record = UndoRecords.forMove(null, repository.moveFolders(listOf(folder.absolutePath), targetDir))!!
        File(sourceDir, "F").mkdirs()

        val back = repository.moveFoldersBack(record.folders)

        assertEquals(0, back.successCount)
        assertEquals(ItemOpStatus.SKIPPED_SAME_LOCATION, back.results.single().status)
        assertTrue(File(targetDir, "F/a.jpg").exists())
    }
}
