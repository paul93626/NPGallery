package com.np.gallery.data

import android.net.Uri
import com.np.gallery.model.MediaItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File

/** 앱 휴지통: 취소 시 처리된 항목만 휴지통에 남고, 되돌리기는 기록된 휴지통 경로의 항목만 복원한다. */
class TrashCancelUndoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var trashManager: TrashManager
    private lateinit var srcDir: File

    @Before
    fun setup() {
        trashManager = TrashManager(TrashManagerTest.FakeTestContext(tempFolder.newFolder("base")))
        srcDir = tempFolder.newFolder("photos")
    }

    private fun item(name: String): MediaItem {
        val f = File(srcDir, name).apply { writeText("content $name") }
        val uri = mock(Uri::class.java)
        `when`(uri.scheme).thenReturn("file")
        `when`(uri.path).thenReturn(f.absolutePath)
        return MediaItem(
            id = f.absolutePath.hashCode().toLong(), uri = uri, displayName = name,
            dateTaken = 0L, width = 1, height = 1, size = f.length(),
            bucketName = "photos", mimeType = "image/jpeg", isVideo = false,
            fullPath = f.absolutePath
        )
    }

    @Test
    fun moveToTrash_cancelled_stopsBeforeNextAndSavesProcessedToManifest() = runBlocking {
        val items = (0 until 6).map { item("t$it.jpg") }
        lateinit var control: OperationControl
        control = OperationControl(items.size) { done, _ -> if (done == 2) control.cancel() }

        val result = trashManager.moveToTrash(items, control)

        assertEquals(2, result.results.size)
        assertTrue(result.isAllSuccess)
        assertFalse(File(srcDir, "t0.jpg").exists())
        assertFalse(File(srcDir, "t1.jpg").exists())
        (2 until 6).forEach { assertTrue(File(srcDir, "t$it.jpg").exists()) }
        assertEquals(2, trashManager.getTrashItems().size)
    }

    @Test
    fun restoreByTrashPaths_restoresOnlyRecordedItems() = runBlocking {
        val items = listOf(item("a.jpg"), item("b.jpg"), item("c.jpg"))
        val trashed = trashManager.moveToTrash(items)
        val record = UndoRecords.forAppTrash(listOf(trashed))!!
        assertEquals(3, record.count)

        // 가장 최근 작업의 일부만(a, b) 되돌리는 경우를 흉내 낸다
        val restored = trashManager.restoreByTrashPaths(record.trashPaths.take(2))

        assertEquals(2, restored)
        assertEquals("content a.jpg", File(srcDir, "a.jpg").readText())
        assertTrue(File(srcDir, "b.jpg").exists())
        assertFalse(File(srcDir, "c.jpg").exists())
        assertEquals(1, trashManager.getTrashItems().size)
    }

    @Test
    fun restoreByTrashPaths_missingFromTrash_restoresNothing() = runBlocking {
        val trashed = trashManager.moveToTrash(listOf(item("x.jpg")))
        trashManager.emptyTrash()

        assertEquals(0, trashManager.restoreByTrashPaths(UndoRecords.forAppTrash(listOf(trashed))!!.trashPaths))
        assertFalse(File(srcDir, "x.jpg").exists())
    }
}
