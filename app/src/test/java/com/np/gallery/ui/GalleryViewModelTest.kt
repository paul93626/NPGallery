package com.np.gallery.ui

import android.app.Application
import android.content.ContentResolver
import android.content.SharedPreferences
import androidx.lifecycle.viewModelScope
import com.np.gallery.model.PendingDeleteOperation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import java.io.File
import java.nio.file.Files

/**
 * 시나리오 9: 삭제 승인 취소 및 PendingDeleteOperation 스냅샷 관리 테스트
 * 시나리오 7: 비미디어 파일 보존 및 안전한 폴더 정리 테스트
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var tempDir: File
    private lateinit var mockApp: Application
    private lateinit var mockResolver: ContentResolver
    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var fakeSecurePrefs: FakeSharedPreferences
    private lateinit var viewModel: GalleryViewModel

    class FakeSharedPreferences : SharedPreferences {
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

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        tempDir = Files.createTempDirectory("gallery_vm_test").toFile()

        mockApp = mock(Application::class.java)
        mockResolver = mock(ContentResolver::class.java)
        fakePrefs = FakeSharedPreferences()
        fakeSecurePrefs = FakeSharedPreferences()

        `when`(mockApp.applicationContext).thenReturn(mockApp)
        `when`(mockApp.contentResolver).thenReturn(mockResolver)
        `when`(mockApp.getSharedPreferences(any(), any())).thenReturn(fakePrefs)
        `when`(mockApp.getSharedPreferences(org.mockito.kotlin.eq("np_gallery_secure"), any())).thenReturn(fakeSecurePrefs)

        `when`(mockApp.filesDir).thenReturn(tempDir)
        `when`(mockApp.getExternalFilesDir(anyOrNull())).thenReturn(tempDir)

        viewModel = GalleryViewModel(mockApp)
    }

    @After
    fun tearDown() {
        // viewModelScope에서 IO로 나간 작업(삭제 후 load/loadTrash 등)이 resetMain 뒤에 Main으로 돌아오면
        // "main looper is not available"이 다음 테스트의 runTest에 잡혀 무작위로 실패했다. 먼저 끝내고 정리한다.
        val vmJob = viewModel.viewModelScope.coroutineContext[kotlinx.coroutines.Job]
        vmJob?.cancel()
        val deadline = System.currentTimeMillis() + 3_000
        while (vmJob != null && vmJob.children.any { !it.isCompleted } && System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            Thread.sleep(10)
        }
        testDispatcher.scheduler.advanceUntilIdle()
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    /**
     * 시나리오 9: 삭제 승인 취소 테스트
     * PendingDeleteOperation 스냅샷 기반으로 사용자가 취소(onDeleteCancelled) 시
     * 이전 작업이 완전히 폐기되어 이후 다른 삭제 작업 승인 시 이전 폴더가 절대 삭제되지 않음
     */
    @Test
    fun deleteApprovalCancelled_discardsOperation_subsequentApprovalDoesNotDeletePreviousFolder() = runTest(testDispatcher) {
        val folder1 = File(tempDir, "folder_operation_1").apply { mkdirs() }
        val folder2 = File(tempDir, "folder_operation_2").apply { mkdirs() }

        // 작업 1 등록 (folder1 대상)
        val op1 = PendingDeleteOperation(
            id = "operation-uuid-1",
            folderPaths = listOf(folder1.absolutePath)
        )
        viewModel.setPendingDeleteOpForTesting(op1)
        assertEquals(op1, viewModel.pendingDeleteOp.value)
        assertTrue(viewModel.isDeleteInProgress.value)

        // 사용자가 작업 1 승인을 취소함 (onDeleteCancelled)
        viewModel.onDeleteCancelled(op1.id)
        advanceUntilIdle()

        // 스냅샷이 즉시 폐기되어 null이 되어야 함
        assertNull("Pending operation must be discarded immediately on cancel", viewModel.pendingDeleteOp.value)
        assertFalse("Delete in progress flag must be reset", viewModel.isDeleteInProgress.value)

        // 지연된 콜백 등으로 구 작업 ID에 대해 승인(onDeleteConfirmed)이 호출되더라도 아무 동작도 하지 않아야 함
        viewModel.onDeleteConfirmed(op1.id)
        advanceUntilIdle()
        assertTrue("folder1 must NOT be deleted by a cancelled operation confirmation", folder1.exists())

        // 이후 별도의 작업 2 등록 (folder2 대상)
        val op2 = PendingDeleteOperation(
            id = "operation-uuid-2",
            folderPaths = listOf(folder2.absolutePath)
        )
        viewModel.setPendingDeleteOpForTesting(op2)
        assertEquals(op2, viewModel.pendingDeleteOp.value)

        // 작업 2는 사용자가 승인함 (onDeleteConfirmed)
        viewModel.onDeleteConfirmed(op2.id)
        advanceUntilIdle()

        val deadline = System.currentTimeMillis() + 3000
        while ((viewModel.isDeleteInProgress.value || folder2.exists()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(25)
        }

        // 작업 2의 대상 폴더(folder2)는 삭제되었지만, 취소되었던 작업 1의 folder1은 절대 삭제되지 않고 보존되어야 함!
        assertFalse("folder2 should be deleted upon approval", folder2.exists())
        assertTrue("folder1 from cancelled operation 1 must NEVER be deleted upon approving operation 2", folder1.exists())
    }

    /**
     * 시나리오 9-2: 불일치하는 operationId로 취소/승인 시 현재 유효한 작업이 영향을 받지 않음
     */
    @Test
    fun deleteOperation_mismatchedId_doesNotAffectCurrentOperation() = runTest(testDispatcher) {
        val folder = File(tempDir, "safe_folder").apply { mkdirs() }
        val op = PendingDeleteOperation(
            id = "valid-op-id",
            folderPaths = listOf(folder.absolutePath)
        )
        viewModel.setPendingDeleteOpForTesting(op)

        // 잘못된 ID로 취소 시도 -> 무시되어야 함
        viewModel.onDeleteCancelled("wrong-op-id")
        assertNotNull("Current operation must not be discarded by wrong id", viewModel.pendingDeleteOp.value)

        // 잘못된 ID로 승인 시도 -> 무시되고 폴더가 삭제되지 않음
        viewModel.onDeleteConfirmed("wrong-op-id")
        advanceUntilIdle()
        assertTrue("Folder must remain untouched when mismatched id is confirmed", folder.exists())
        assertNotNull("Current operation must remain pending", viewModel.pendingDeleteOp.value)
    }

    /**
     * 시나리오 7 / P0-1: 비미디어 파일이 존재하는 폴더는 deleteEmptyDirectoriesBottomUp에서 삭제되지 않고 안전하게 보존됨
     */
    @Test
    fun deleteEmptyDirectoriesBottomUp_nonMediaFile_preservesFolderAndFile() {
        val folder = File(tempDir, "mixed_folder").apply { mkdirs() }
        val docFile = File(folder, "notes.txt").apply { writeText("important document") }

        viewModel.deleteEmptyDirectoriesBottomUp(folder)

        assertTrue("Folder containing non-media file must not be deleted", folder.exists())
        assertTrue("Non-media file must be preserved intact", docFile.exists())
    }

    /**
     * 시나리오 7 / P0-1: 완전히 빈 하위 폴더 계층만 아래에서 위로 제거됨
     */
    @Test
    fun deleteEmptyDirectoriesBottomUp_emptyHierarchy_deletesCleanly() {
        val parent = File(tempDir, "parent_folder").apply { mkdirs() }
        val child = File(parent, "child_folder").apply { mkdirs() }
        val grandChild = File(child, "grandchild_folder").apply { mkdirs() }

        viewModel.deleteEmptyDirectoriesBottomUp(parent)

        assertFalse("Grandchild folder should be deleted", grandChild.exists())
        assertFalse("Child folder should be deleted", child.exists())
        assertFalse("Parent folder should be deleted", parent.exists())
    }

    /**
     * 연속된 load() 호출 시 세대 기반 동시성 제어로 안전하게 완료되는지 검증
     */
    @Test
    fun load_concurrentCalls_onlyLatestUpdatesState() = runTest(testDispatcher) {
        // 연속으로 3회 load() 호출
        viewModel.load()
        viewModel.load()
        viewModel.load()

        advanceUntilIdle()

        val deadline = System.currentTimeMillis() + 3000
        while (viewModel.isLoading.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(25)
        }

        // 최종적으로 isLoading은 false여야 함
        assertFalse("isLoading must be false after all jobs finish", viewModel.isLoading.value)
    }
    @Test
    fun protectedVisibilityIsNotRestoredFromLegacyPreference() {
        fakeSecurePrefs.edit().putString(GalleryViewModel.KEY_HIDDEN_PASSWORD, "pin-hash").apply()
        fakePrefs.edit().putBoolean("show_hidden", true).apply()
        val reopened = GalleryViewModel(mockApp)
        try { assertFalse(reopened.showHidden.value) }
        finally { reopened.viewModelScope.coroutineContext[kotlinx.coroutines.Job]?.cancel() }
    }

    @Test
    fun settingPasswordRemovesPersistedVisibilityAndUnlockStaysInMemory() {
        fakePrefs.edit().putBoolean("show_hidden", true).apply()
        viewModel.setHiddenPassword("pin-hash")
        viewModel.setShowHidden(true)
        assertTrue(viewModel.showHidden.value)
        assertFalse(fakePrefs.contains("show_hidden"))
    }

    @Test
    fun lockingClearsSelectedTreeAndRejectsOldReader() {
        val dir = File(tempDir, ".private").apply { mkdirs() }
        viewModel.setHiddenPassword("pin-hash")
        viewModel.setShowHidden(true)
        viewModel.selectTreeFolder(com.np.gallery.model.FolderNode(".private", "private", absolutePath = dir.absolutePath))
        val generation = viewModel.hiddenLockGeneration.value
        assertNotNull(viewModel.selectedTreeFolder.value)
        viewModel.lockHidden()
        assertNull(viewModel.selectedTreeFolder.value)
        assertFalse(viewModel.showHidden.value)
        assertFalse(viewModel.mayReadExplorer(dir, generation))
        assertTrue(viewModel.explorerMediaCache.isEmpty())
    }

}


