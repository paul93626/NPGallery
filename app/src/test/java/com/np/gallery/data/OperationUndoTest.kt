package com.np.gallery.data

import android.net.Uri
import com.np.gallery.model.BatchOperationResult
import com.np.gallery.model.ItemOpStatus
import com.np.gallery.model.ItemOperationResult
import com.np.gallery.model.MediaItem
import com.np.gallery.model.TrashBatchResult
import com.np.gallery.model.TrashItemResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

/** 되돌리기 기록(무엇을 남기나)과 이동 되돌리기 계획(무엇을 되돌리나)의 순수 로직. */
class OperationUndoTest {

    private fun item(path: String) = MediaItem(
        id = path.hashCode().toLong(),
        uri = mock(Uri::class.java),
        displayName = path.substringAfterLast('/'),
        dateTaken = 0L, width = 0, height = 0, size = 1L,
        bucketName = "b", mimeType = "image/jpeg", isVideo = false,
        fullPath = path
    )

    @Test
    fun forMove_recordsOnlySuccessfulItemsWithKnownOriginalPath() {
        val ok = item("/s/a.jpg")
        val failed = item("/s/b.jpg")
        val noPath = item("")
        val media = BatchOperationResult(
            listOf(
                ItemOperationResult(ok, ItemOpStatus.SUCCESS, targetPath = "/t/a_1.jpg"),
                ItemOperationResult(failed, ItemOpStatus.FAILED_TARGET_WRITE),
                ItemOperationResult(noPath, ItemOpStatus.SUCCESS, targetPath = "/t/x.jpg"),
                ItemOperationResult(item("/s/c.jpg"), ItemOpStatus.SKIPPED_SAME_LOCATION, targetPath = "/s/c.jpg")
            )
        )
        val folders = BatchOperationResult(
            listOf(
                ItemOperationResult("/s/Dir", ItemOpStatus.SUCCESS, targetPath = "/t/Dir_1"),
                ItemOperationResult("/s/Bad", ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION)
            )
        )

        val record = UndoRecords.forMove(media, folders)!!

        assertEquals(listOf(MovedFile(ok, "/s/a.jpg", "/t/a_1.jpg")), record.files)
        assertEquals(listOf(MovedFolder("/s/Dir", "/t/Dir_1")), record.folders)
        assertEquals(2, record.count)
    }

    @Test
    fun forMove_nothingSucceeded_isNull() {
        val media = BatchOperationResult(listOf(ItemOperationResult(item("/s/a.jpg"), ItemOpStatus.FAILED_VERIFICATION)))
        assertNull(UndoRecords.forMove(media, null))
        assertNull(UndoRecords.forMove(null, null))
    }

    @Test
    fun forCopy_recordsCreatedCopyPathsAndFolderCopies() {
        val media = BatchOperationResult(
            listOf(
                ItemOperationResult(item("/s/a.jpg"), ItemOpStatus.SUCCESS, targetPath = "/t/a.jpg"),
                // 등록 실패 사본은 재시도 대기열에 남으므로 되돌리기 대상이 아니다
                ItemOperationResult(item("/s/b.jpg"), ItemOpStatus.FAILED_MEDIASTORE_REGISTRATION, targetPath = "/t/b.jpg")
            )
        )
        val folderCopy = FolderCopyResult(1, listOf(CopiedFolder("/s/D", "/t/D_1", listOf("/t/D_1/x.jpg"))))

        val record = UndoRecords.forCopy(media, folderCopy)!!

        assertEquals(listOf("/t/a.jpg"), record.files)
        assertEquals(folderCopy.copies, record.folders)
        assertEquals(2, record.count)
    }

    @Test
    fun forAppTrash_collectsSuccessfulTrashPathsAcrossBatches() {
        val batches = listOf(
            TrashBatchResult(listOf(TrashItemResult(item("/s/a.jpg"), ItemOpStatus.SUCCESS, trashPath = "/trash/1"))),
            TrashBatchResult(
                listOf(
                    TrashItemResult(item("/s/b.jpg"), ItemOpStatus.SUCCESS, trashPath = "/trash/2"),
                    TrashItemResult(item("/s/c.jpg"), ItemOpStatus.FAILED_MANIFEST_SAVE),
                    TrashItemResult(item("/s/d.jpg"), ItemOpStatus.COPIED_BUT_SOURCE_NOT_DELETED, trashPath = "/trash/3")
                )
            )
        )
        assertEquals(listOf("/trash/1", "/trash/2"), UndoRecords.forAppTrash(batches)!!.trashPaths)
        assertNull(UndoRecords.forAppTrash(emptyList()))
    }

    @Test
    fun planMoveBack_skipsOccupiedAndMissing() {
        val free = MovedFile(item("/s/free.jpg"), "/s/free.jpg", "/t/free.jpg")
        val occupied = MovedFile(item("/s/occ.jpg"), "/s/occ.jpg", "/t/occ.jpg")
        val missing = MovedFile(item("/s/gone.jpg"), "/s/gone.jpg", "/t/gone.jpg")
        val folderFree = MovedFolder("/s/D", "/t/D")
        val folderOccupied = MovedFolder("/s/E", "/t/E")
        val existing = setOf("/t/free.jpg", "/t/occ.jpg", "/s/occ.jpg", "/t/D", "/t/E", "/s/E")

        val plan = planMoveBack(
            UndoRecord.Move(listOf(free, occupied, missing), listOf(folderFree, folderOccupied))
        ) { it in existing }

        assertEquals(listOf(free), plan.files)
        assertEquals(listOf(folderFree), plan.folders)
        assertEquals(2, plan.skippedOccupied)
        assertEquals(1, plan.skippedMissing)
        assertEquals(3, plan.skipped)
    }

    @Test
    fun recordCounts() {
        assertEquals(3, UndoRecord.AppTrash(listOf("a", "b", "c")).count)
        assertEquals(2, UndoRecord.SystemTrash(listOf(mock(Uri::class.java), mock(Uri::class.java))).count)
        assertTrue(UndoRecord.Copy(emptyList(), emptyList()).count == 0)
    }
}
